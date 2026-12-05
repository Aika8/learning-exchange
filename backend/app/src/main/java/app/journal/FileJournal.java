package app.journal;

import application.Journal;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import engine.Event;
import java.io.BufferedWriter;
import java.io.IOException;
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
 */
public final class FileJournal implements Journal {

    private static final Logger log = LoggerFactory.getLogger(FileJournal.class);
    private static final DateTimeFormatter TORN_STAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);

    private final Path file;
    private final Clock clock;
    private final JsonMapper json = JsonMapper.builder().addMixIn(Event.class, EventMixin.class).build();
    private BufferedWriter out;

    public FileJournal(Path file) {
        this(file, Clock.systemUTC());
    }

    /** {@code clock} only names the {@code .torn-*} file; tests pass a fixed one. */
    public FileJournal(Path file, Clock clock) {
        this.file = file;
        this.clock = clock;
    }

    @Override
    public synchronized void append(List<Event> events) {
        try {
            if (out == null) {
                if (file.getParent() != null) {
                    Files.createDirectories(file.getParent());
                }
                boolean endsMidLine = endsWithoutNewline();
                out = Files.newBufferedWriter(file, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                if (endsMidLine) {
                    out.newLine(); // ADR-0040 rule 2: the next event starts on its own line
                }
            }
            for (Event e : events) {
                out.write(Upcasters.stamp(json.writerFor(Event.class).writeValueAsString(e)));
                out.newLine();
            }
            out.flush();
        } catch (IOException e) {
            throw new UncheckedIOException("journal append failed: " + file, e);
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
