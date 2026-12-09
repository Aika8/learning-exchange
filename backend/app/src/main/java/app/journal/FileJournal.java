package app.journal;

import application.Journal;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import engine.Event;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Journal adapter: one JSON object per line, appended and flushed per batch, read back in full on start.
 * Example line: {@code {"type":"OrderAccepted","ts":1763100000000,"orderId":7,...,"v":2}}; {@code v} is the
 * format version, and older lines are lifted by {@link Upcasters} on read.
 *
 * <p>Pattern: Adapter (driven side of Ports &amp; Adapters) for the {@link Journal} port; the engine's events stay free
 * of Jackson thanks to a mix-in. See docs/adr/0005-event-sourcing-journal.md.
 *
 * <p>Pattern: Append-only log with tail recovery — a crash can only tear the last line, so on start a last line that is
 * not one complete JSON value is moved to {@code <journal>.torn-<UTC time>} and cut off; damage anywhere else still
 * fails with its line number. A running instance whose append fails (a full disk) does the same before its next
 * append: what the failed batch left is moved aside, so the next event never glues onto a torn line. See
 * docs/adr/0040-journal-torn-tail.md.
 */
public final class FileJournal implements Journal {

    private static final Logger log = LoggerFactory.getLogger(FileJournal.class);
    private static final DateTimeFormatter TORN_STAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);

    private final Path file;
    private final Clock clock;
    private final JsonMapper json = JsonMapper.builder().addMixIn(Event.class, EventMixin.class).build();
    private final Opener opener;
    /** One event as one journal line, without the line break; tests pass one that fails mid-batch. */
    private final Function<Event, String> encode;
    private OutputStream raw;
    private BufferedWriter out;
    /** Set on the first open and never cleared: a dropped writer still means this instance is the live writer. */
    private boolean writing;
    /** The file size before the batch whose append failed, or -1; the next append cuts the file back to it. */
    private long failedFrom = -1;

    /** Opens the journal file for appending; tests pass one that fails mid-write, like a full disk. */
    @FunctionalInterface
    interface Opener {
        OutputStream open(Path file) throws IOException;
    }

    public FileJournal(Path file) {
        this(file, Clock.systemUTC());
    }

    /** {@code clock} only names the {@code .torn-*} file; tests pass a fixed one. */
    public FileJournal(Path file, Clock clock) {
        this(file, clock, FileJournal::openForAppend, null);
    }

    FileJournal(Path file, Clock clock, Opener opener) {
        this(file, clock, opener, null);
    }

    FileJournal(Path file, Clock clock, Function<Event, String> encode) {
        this(file, clock, FileJournal::openForAppend, encode);
    }

    private static OutputStream openForAppend(Path file) throws IOException {
        return Files.newOutputStream(file, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    private FileJournal(Path file, Clock clock, Opener opener, Function<Event, String> encode) {
        this.file = file;
        this.clock = clock;
        this.opener = opener;
        this.encode = encode != null ? encode : e -> Upcasters.stamp(json.writerFor(Event.class).writeValueAsString(e));
    }

    @Override
    public synchronized void append(List<Event> events) {
        // The whole batch is encoded before anything is written: an event that cannot be encoded leaves the file and
        // the writer untouched, so no part of the failed batch reaches the journal later (intent 02 invariant 4).
        StringBuilder batch = new StringBuilder();
        for (Event e : events) {
            batch.append(encode.apply(e)).append(System.lineSeparator()); // what BufferedWriter.newLine() writes
        }
        long before = -1;
        try {
            if (out == null) {
                if (file.getParent() != null) {
                    Files.createDirectories(file.getParent());
                }
                if (failedFrom >= 0) {
                    cutFailedBatch();
                }
            }
            before = Files.exists(file) ? Files.size(file) : 0;
            if (out == null) {
                boolean endsMidLine = endsWithoutNewline();
                writing = true;
                raw = opener.open(file);
                out = new BufferedWriter(new OutputStreamWriter(raw, StandardCharsets.UTF_8));
                if (endsMidLine) {
                    out.newLine(); // ADR-0040 rule 2: the next event starts on its own line
                }
            }
            out.write(batch.toString());
            out.flush();
        } catch (IOException e) {
            if (before >= 0 && failedFrom < 0) {
                failedFrom = before;
            }
            dropWriter();
            throw new UncheckedIOException("journal append failed: " + file, e);
        }
    }

    /**
     * After a failed write the file may end mid-line and the writer may still hold the failed batch. Close the raw
     * stream (not the writer, which would flush that batch again) and forget both, so the next append reopens the file.
     */
    private void dropWriter() {
        try {
            if (raw != null) {
                raw.close();
            }
        } catch (IOException | RuntimeException ignored) {
            // the append already failed with its own error
        }
        raw = null;
        out = null;
    }

    /**
     * Before the first append after a failed one: whatever that batch left in the file (a torn line, maybe whole events
     * before it) was never confirmed, so it is moved aside like a torn tail (ADR-0040 rule 1) and the file is cut back
     * to where that batch began. If this fails too (the disk is still full), the append fails and nothing is glued on.
     */
    private void cutFailedBatch() throws IOException {
        long size = Files.exists(file) ? Files.size(file) : 0;
        if (size > failedFrom) {
            byte[] tail = new byte[(int) (size - failedFrom)];
            try (FileChannel ch = FileChannel.open(file, StandardOpenOption.READ)) {
                ByteBuffer buf = ByteBuffer.wrap(tail);
                while (buf.hasRemaining() && ch.read(buf, failedFrom + buf.position()) >= 0) {
                    // read the whole tail
                }
            }
            Path torn = moveAsideAndTruncate(tail, failedFrom);
            log.warn("journal {}: moved {} bytes left by a failed append to {} and cut them off", file, tail.length, torn);
        }
        failedFrom = -1;
    }

    @Override
    public synchronized List<Event> readAll() {
        if (!Files.exists(file)) {
            return List.of();
        }
        try {
            byte[] bytes = Files.readAllBytes(file);
            List<int[]> lines = splitLines(bytes); // {start, end without the line break}
            int lastNonBlank = -1;
            for (int i = 0; i < lines.size(); i++) {
                String line = text(bytes, lines.get(i));
                if (line == null || !line.isBlank()) {
                    lastNonBlank = i;
                }
            }
            List<Event> events = new ArrayList<>();
            for (int i = 0; i <= lastNonBlank; i++) {
                String line = text(bytes, lines.get(i));
                if (line != null && line.isBlank()) {
                    continue;
                }
                if (line == null || !wellFormed(line)) {
                    if (i == lastNonBlank) {
                        if (!writing) {
                            cutTornTail(bytes, lines.get(i)[0], i + 1);
                        } else {
                            // this instance is writing: never truncate the live journal from a runtime read
                            log.warn("journal {}: line {} is unfinished; skipped on this read, file left as is", file, i + 1);
                        }
                        break;
                    }
                    throw new IllegalStateException("journal line " + (i + 1) + " is not readable JSON: " + file);
                }
                try {
                    events.add(json.readValue(Upcasters.upcast(line), Event.class));
                } catch (JacksonException | IllegalStateException e) {
                    throw new IllegalStateException("journal line " + (i + 1) + " cannot be read as an event: " + file
                            + " (" + e.getMessage() + ")", e);
                }
            }
            return events;
        } catch (IOException e) {
            throw new UncheckedIOException("journal read failed: " + file, e);
        }
    }

    /** "Torn" means exactly: the line is not valid UTF-8, or the JSON parser cannot read it as one complete JSON value (ADR-0040). */
    private boolean wellFormed(String line) {
        try {
            json.readTree(line);
            return true;
        } catch (JacksonException e) {
            return false;
        }
    }

    /** Moves the bytes from {@code from} to the end of the file aside, then truncates the journal to {@code from}. */
    private void cutTornTail(byte[] bytes, int from, int lineNumber) throws IOException {
        Path torn = moveAsideAndTruncate(Arrays.copyOfRange(bytes, from, bytes.length), from);
        log.warn("journal {}: line {} was torn by an unfinished write; moved {} bytes to {} and cut it off",
                file, lineNumber, bytes.length - from, torn);
    }

    /** Writes {@code tail} to a new {@code <journal>.torn-<UTC time>} file, then truncates the journal to {@code from}. */
    private Path moveAsideAndTruncate(byte[] tail, long from) throws IOException {
        String base = file.getFileName() + ".torn-" + TORN_STAMP.format(clock.instant());
        Path torn = file.resolveSibling(base);
        for (int n = 2; ; n++) {
            try {
                Files.write(torn, tail, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
                break;
            } catch (FileAlreadyExistsException e) {
                torn = file.resolveSibling(base + "-" + n);
            }
        }
        try (FileChannel ch = FileChannel.open(file, StandardOpenOption.WRITE)) {
            ch.truncate(from);
            ch.force(true);
        }
        return torn;
    }

    private boolean endsWithoutNewline() throws IOException {
        if (!Files.exists(file)) {
            return false;
        }
        try (FileChannel ch = FileChannel.open(file, StandardOpenOption.READ)) {
            long size = ch.size();
            if (size == 0) {
                return false;
            }
            ByteBuffer last = ByteBuffer.allocate(1);
            ch.read(last, size - 1);
            return last.get(0) != '\n';
        }
    }

    private static List<int[]> splitLines(byte[] bytes) {
        List<int[]> lines = new ArrayList<>();
        int start = 0;
        for (int i = 0; i < bytes.length; i++) {
            if (bytes[i] == '\n') {
                lines.add(new int[] {start, i});
                start = i + 1;
            }
        }
        if (start < bytes.length) {
            lines.add(new int[] {start, bytes.length});
        }
        return lines;
    }

    /**
     * The line as text, or {@code null} when its bytes are not valid UTF-8 — an unreadable line, like broken JSON
     * (a write cut inside a multi-byte character on the last line, damage anywhere else).
     */
    private static String text(byte[] bytes, int[] line) {
        int end = line[1];
        if (end > line[0] && bytes[end - 1] == '\r') {
            end--;
        }
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes, line[0], end - line[0]))
                    .toString();
        } catch (CharacterCodingException e) {
            return null;
        }
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.SIMPLE_NAME, property = "type")
    @JsonSubTypes({
            @JsonSubTypes.Type(Event.AccountOpened.class),
            @JsonSubTypes.Type(Event.FundsDeposited.class),
            @JsonSubTypes.Type(Event.OrderAccepted.class),
            @JsonSubTypes.Type(Event.TradeExecuted.class),
            @JsonSubTypes.Type(Event.OrderCancelled.class),
            @JsonSubTypes.Type(Event.OrderExpired.class),
            @JsonSubTypes.Type(Event.ClockChanged.class),
            @JsonSubTypes.Type(Event.ConditionalPlaced.class),
            @JsonSubTypes.Type(Event.ConditionalCancelled.class),
            @JsonSubTypes.Type(Event.ConditionalArmed.class),
            @JsonSubTypes.Type(Event.ConditionalTriggered.class),
            @JsonSubTypes.Type(Event.MarginPositionOpened.class),
            @JsonSubTypes.Type(Event.MarginCloseRequested.class),
            @JsonSubTypes.Type(Event.MarginStopOut.class),
            @JsonSubTypes.Type(Event.MarginPositionClosed.class),
            @JsonSubTypes.Type(Event.SavingsOpened.class),
            @JsonSubTypes.Type(Event.InterestAccrued.class),
            @JsonSubTypes.Type(Event.SavingsClosed.class),
            @JsonSubTypes.Type(Event.ConsensusPublished.class),
            @JsonSubTypes.Type(Event.EarningsReported.class),
            @JsonSubTypes.Type(Event.DividendAnnounced.class),
            @JsonSubTypes.Type(Event.InsiderTradeDisclosed.class),
            @JsonSubTypes.Type(Event.RateDecisionScheduled.class),
            @JsonSubTypes.Type(Event.RateDecided.class),
            @JsonSubTypes.Type(Event.MarketRegimeChanged.class),
            @JsonSubTypes.Type(Event.PaperPositionOpened.class),
            @JsonSubTypes.Type(Event.PaperPositionClosed.class),
            @JsonSubTypes.Type(Event.TradingStatusChanged.class),
            @JsonSubTypes.Type(Event.PayoutStarted.class),
            @JsonSubTypes.Type(Event.PayoutPaid.class),
            @JsonSubTypes.Type(Event.BondDefaulted.class),
            // M2c: new event types only; the line format stays v2 (ADR-0020)
            @JsonSubTypes.Type(Event.OrderAnnotated.class),
            @JsonSubTypes.Type(Event.DividendDeclared.class),
            @JsonSubTypes.Type(Event.DividendExDate.class),
            @JsonSubTypes.Type(Event.DividendEntitled.class),
            @JsonSubTypes.Type(Event.ReferencePriceAdjusted.class),
            @JsonSubTypes.Type(Event.DividendPaymentStarted.class),
            @JsonSubTypes.Type(Event.DividendPaid.class),
            @JsonSubTypes.Type(Event.FundFeeCharged.class)
    })
    @JsonIgnoreProperties(ignoreUnknown = true)
    abstract static class EventMixin {
    }
}
