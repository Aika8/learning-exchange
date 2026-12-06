package app.journal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.Event;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** ADR-0040 inside a running process: an append that fails mid-line must not glue the next event onto that line. */
class AppendAfterFailureTest {

    private static final Clock AT = Clock.fixed(Instant.parse("2026-12-05T09:45:00Z"), ZoneOffset.UTC);

    @TempDir
    Path dir;

    /** Writes to the real file; while {@code full} is set, a write stops 5 bytes short of its end and fails. */
    private static final class Disk {
        boolean full;

        OutputStream open(Path file) throws IOException {
            OutputStream real = Files.newOutputStream(file, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            return new OutputStream() {
                @Override
                public void write(int b) throws IOException {
                    write(new byte[] {(byte) b}, 0, 1);
                }

                @Override
                public void write(byte[] b, int off, int len) throws IOException {
                    if (full) {
                        real.write(b, off, Math.max(0, len - 5)); // all but the end of the last line
                        real.flush();
                        throw new IOException("No space left on device");
                    }
                    real.write(b, off, len);
                }

                @Override
                public void flush() throws IOException {
                    real.flush();
                }

                @Override
                public void close() throws IOException {
                    real.close();
                }
            };
        }
    }

    private static Event opened(int i) {
        return new Event.AccountOpened(1_000L * i, "acc-" + i, "n");
    }

    @Test
    void theNextAppendStartsOnItsOwnLineAndARestartReadsEveryWholeEvent() throws Exception {
        Path file = dir.resolve("journal.jsonl");
        Disk disk = new Disk();
        FileJournal j = new FileJournal(file, AT, disk::open);
        j.append(List.of(opened(1)));
        j.append(List.of(opened(2)));

        disk.full = true;
        assertThrows(UncheckedIOException.class, () -> j.append(List.of(opened(3), opened(4))));
        String afterFailure = Files.readString(file, StandardCharsets.UTF_8);
        assertTrue(!afterFailure.endsWith("\n"), "the failed write left the file mid-line: " + afterFailure);

        disk.full = false;
        j.append(List.of(opened(5)));

        List<String> lines = Files.readString(file, StandardCharsets.UTF_8).lines().toList();
        assertEquals(3, lines.size(), "two whole events and the new one, each on its own line: " + lines);
        assertTrue(lines.get(2).startsWith("{\"type\":\"AccountOpened\""), lines.get(2));

        assertEquals(List.of(opened(1), opened(2), opened(5)), new FileJournal(file, AT).readAll());
        try (Stream<Path> s = Files.list(dir)) {
            List<Path> torn = s.filter(p -> p.getFileName().toString().startsWith("journal.jsonl.torn-")).toList();
            assertEquals(1, torn.size(), "the bytes of the failed batch are kept aside, not deleted");
        }
    }

    @Test
    void whileTheDiskStaysFullNothingIsGluedOn() throws Exception {
        Path file = dir.resolve("journal.jsonl");
        Disk disk = new Disk();
        FileJournal j = new FileJournal(file, AT, disk::open);
        j.append(List.of(opened(1)));

        disk.full = true;
        assertThrows(UncheckedIOException.class, () -> j.append(List.of(opened(2))));
        assertThrows(UncheckedIOException.class, () -> j.append(List.of(opened(3))));
        disk.full = false;
        j.append(List.of(opened(4)));

        assertEquals(List.of(opened(1), opened(4)), new FileJournal(file, AT).readAll());
    }
}
