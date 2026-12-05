package app.journal;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import engine.Event;
import java.io.FilterWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A failed append (disk full) leaves the file exactly as it was before that batch; the next append is whole. */
class FailedAppendTest {

    @TempDir
    Path dir;

    /** Passes {@code budget} characters to the file (flushed, as a disk would keep them), then fails like a full disk. */
    private static final class FailsAfter extends FilterWriter {
        private int budget;

        FailsAfter(Writer real, int budget) {
            super(real);
            this.budget = budget;
        }

        @Override
        public void write(int c) throws IOException {
            write(new char[] {(char) c}, 0, 1);
        }

        @Override
        public void write(String s, int off, int len) throws IOException {
            write(s.toCharArray(), off, len);
        }

        @Override
        public void write(char[] buf, int off, int len) throws IOException {
            if (len <= budget) {
                budget -= len;
                out.write(buf, off, len);
                return;
            }
            out.write(buf, off, budget);
            budget = 0;
            out.flush();
            throw new IOException("No space left on device");
        }
    }

    private static Writer real(Path file) throws IOException {
        return Files.newBufferedWriter(file, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    private static Event acc(int i) {
        return new Event.AccountOpened(1_000L * i, "acc-" + i, "n");
    }

    @Test
    void aFailedBatchIsCutOffAndTheNextAppendIsReadInFull() throws Exception {
        Path file = dir.resolve("journal.jsonl");
        new FileJournal(file).append(List.of(acc(1), acc(2)));
        byte[] before = Files.readAllBytes(file);

        List<Integer> opens = new ArrayList<>();
        FileJournal journal = new FileJournal(file, Clock.systemUTC(), f -> {
            opens.add(1);
            // first open: fail 30 characters into the batch (inside the second event's line); later opens work
            return opens.size() == 1 ? new FailsAfter(real(f), lineLength(3) + 30) : real(f);
        });

        UncheckedIOException e = assertThrows(UncheckedIOException.class,
                () -> journal.append(List.of(acc(3), acc(4), acc(5))));
        assertEquals("No space left on device", e.getCause().getMessage());
        assertArrayEquals(before, Files.readAllBytes(file), "the file is byte-for-byte what it was before the batch");

        journal.append(List.of(acc(6)));
        assertEquals(2, opens.size(), "the writer is reopened after the failure");
        assertEquals(List.of(acc(1), acc(2), acc(6)), new FileJournal(file).readAll());
    }

    @Test
    void aFailureOnTheFirstEverAppendLeavesAnEmptyFile() throws Exception {
        Path file = dir.resolve("sub/journal.jsonl");
        FileJournal journal = new FileJournal(file, Clock.systemUTC(), f -> new FailsAfter(real(f), 10));

        assertThrows(UncheckedIOException.class, () -> journal.append(List.of(acc(1))));
        assertEquals(0, Files.size(file));
        assertEquals(List.of(), new FileJournal(file).readAll());
    }

    /** Length of one event line as written (JSON + line break), measured on a scratch journal. */
    private int lineLength(int i) throws IOException {
        Path probe = dir.resolve("probe-" + i + ".jsonl");
        new FileJournal(probe).append(List.of(acc(i)));
        return Files.readString(probe, StandardCharsets.UTF_8).length();
    }
}
