package app.journal;

import application.Journal;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import engine.Event;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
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
 * fails with its line number. See docs/adr/0040-journal-torn-tail.md.
 *
 * <p>A failed append (an {@link IOException}, e.g. disk full) cuts the file back to its length before that batch,
 * closes the writer and reopens it on the next append, so a half-written line never ends up in the middle of the
 * journal. Known limit, not fixed here: the engine has already applied the batch when its append fails, so the
 * running exchange is ahead of its file until the next restart.
 */
public final class FileJournal implements Journal {

    private static final Logger log = LoggerFactory.getLogger(FileJournal.class);
    private static final DateTimeFormatter TORN_STAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);
    /** Same line break as {@code BufferedWriter.newLine()} wrote before; readers accept {@code \n} and {@code \r\n}. */
    private static final String NEWLINE = System.lineSeparator();

    private final Path file;
    private final Clock clock;
    private final JsonMapper json = JsonMapper.builder().addMixIn(Event.class, EventMixin.class).build();
    private final WriterOpener opener;
    private Writer out;

    /** Opens the journal file for appending; tests pass one that fails partway through a write. */
    @FunctionalInterface
    interface WriterOpener {
        Writer open(Path file) throws IOException;
    }

    public FileJournal(Path file) {
        this(file, Clock.systemUTC());
    }

    /** {@code clock} only names the {@code .torn-*} file; tests pass a fixed one. */
    public FileJournal(Path file, Clock clock) {
        this(file, clock, f -> Files.newBufferedWriter(f, StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                StandardOpenOption.APPEND));
    }

    FileJournal(Path file, Clock clock, WriterOpener opener) {
        this.file = file;
        this.clock = clock;
        this.opener = opener;
    }

    @Override
    public synchronized void append(List<Event> events) {
        long sizeBefore = -1; // unknown until measured: nothing was written yet
        try {
            if (out == null && file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            sizeBefore = Files.exists(file) ? Files.size(file) : 0;
            if (out == null) {
                boolean endsMidLine = endsWithoutNewline();
                out = opener.open(file);
                if (endsMidLine) {
                    out.write(NEWLINE); // ADR-0040 rule 2: the next event starts on its own line
                }
            }
            for (Event e : events) {
                out.write(Upcasters.stamp(json.writerFor(Event.class).writeValueAsString(e)));
                out.write(NEWLINE);
            }
            out.flush();
        } catch (IOException e) {
            UncheckedIOException failure = new UncheckedIOException("journal append failed: " + file, e);
            rollBack(sizeBefore, failure);
            throw failure;
        }
    }

    /**
     * After a failed append: drop the writer (the next append reopens it) and cut the file back to {@code size},
     * its length before the batch, so no part of the batch stays. A failure here is added to {@code failure}.
     */
    private void rollBack(long size, UncheckedIOException failure) {
        if (out != null) {
            try {
                out.close(); // may try to flush the rest of the batch; that is cut off below
            } catch (IOException e) {
                failure.addSuppressed(e);
            }
            out = null;
        }
        if (size < 0 || !Files.exists(file)) {
            return;
        }
        try (FileChannel ch = FileChannel.open(file, StandardOpenOption.WRITE)) {
            if (ch.size() > size) {
                ch.truncate(size);
                ch.force(true);
            }
        } catch (IOException e) {
            failure.addSuppressed(e);
        }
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
                        if (out == null) {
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
        String base = file.getFileName() + ".torn-" + TORN_STAMP.format(clock.instant());
        Path torn = file.resolveSibling(base);
        for (int n = 2; ; n++) {
            try {
                Files.write(torn, Arrays.copyOfRange(bytes, from, bytes.length), StandardOpenOption.CREATE_NEW,
                        StandardOpenOption.WRITE);
                break;
            } catch (FileAlreadyExistsException e) {
                torn = file.resolveSibling(base + "-" + n);
            }
        }
        try (FileChannel ch = FileChannel.open(file, StandardOpenOption.WRITE)) {
            ch.truncate(from);
            ch.force(true);
        }
        log.warn("journal {}: line {} was torn by an unfinished write; moved {} bytes to {} and cut it off",
                file, lineNumber, bytes.length - from, torn);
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
