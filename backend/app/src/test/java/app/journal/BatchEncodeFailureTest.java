package app.journal;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import engine.Event;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Intent 02 invariant 4: a batch whose append fails while encoding leaves no part of itself in the journal. */
class BatchEncodeFailureTest {

    private static final Clock AT = Clock.fixed(Instant.parse("2026-12-09T08:00:00Z"), ZoneOffset.UTC);

    @TempDir
    Path dir;

    private static Event opened(int i) {
        return new Event.AccountOpened(1_000L * i, "acc-" + i, "n");
    }

    /** Today's encoder, except that while {@code failOn} is positive its {@code failOn}-th call throws. */
    private static final class Encoder {
        final Function<Event, String> real = e -> new FileJournalProbe().encode(e);
        int failOn;
        int calls;

        String encode(Event e) {
            if (failOn > 0 && ++calls == failOn) {
                throw new IllegalArgumentException("cannot encode " + e);
            }
            return real.apply(e);
        }
    }

    /** Encodes through a plain FileJournal so the test uses the production line format, not a copy of it. */
    private static final class FileJournalProbe {
        String encode(Event e) {
            try {
                Path tmp = Files.createTempFile("probe", ".jsonl");
                try {
                    new FileJournal(tmp).append(List.of(e));
                    return Files.readString(tmp).stripTrailing();
                } finally {
                    Files.deleteIfExists(tmp);
                }
            } catch (java.io.IOException ex) {
                throw new java.io.UncheckedIOException(ex);
            }
        }
    }

    @Test
    void aBatchThatFailsToEncodeWritesNothingNowOrOnTheNextAppend() throws Exception {
        Path file = dir.resolve("journal.jsonl");
        Encoder encoder = new Encoder();
        Function<Event, String> encode = encoder::encode;
        FileJournal j = new FileJournal(file, AT, encode);
        j.append(List.of(opened(1), opened(2)));
        byte[] before = Files.readAllBytes(file);

        encoder.failOn = 2;
        assertThrows(IllegalArgumentException.class, () -> j.append(List.of(opened(3), opened(4), opened(5))));
        assertArrayEquals(before, Files.readAllBytes(file), "the failed batch must not touch the file");

        encoder.failOn = 0;
        j.append(List.of(opened(6), opened(7)));

        assertEquals(List.of(opened(1), opened(2), opened(6), opened(7)), j.readAll());
        assertEquals(List.of(opened(1), opened(2), opened(6), opened(7)), new FileJournal(file, AT).readAll());
    }
}
