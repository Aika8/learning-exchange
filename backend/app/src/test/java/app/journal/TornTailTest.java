package app.journal;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.Event;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** ADR-0040: a torn last line is moved aside on start; damage anywhere else still fails with its line number. */
class TornTailTest {

    private static final Clock AT = Clock.fixed(Instant.parse("2026-12-02T20:15:30Z"), ZoneOffset.UTC);

    @TempDir
    Path dir;

    private Path journalWith(int events) {
        Path file = dir.resolve("journal.jsonl");
        FileJournal j = new FileJournal(file, AT);
        for (int i = 1; i <= events; i++) {
            j.append(List.of(new Event.AccountOpened(1_000L * i, "acc-" + i, "n")));
        }
        return file;
    }

    private static String read(Path p) throws Exception {
        return Files.readString(p, StandardCharsets.UTF_8);
    }

    private List<Path> tornFiles() throws Exception {
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(p -> p.getFileName().toString().startsWith("journal.jsonl.torn-")).toList();
        }
    }

    @Test
    void aTornLastLineIsMovedAsideAndEveryWholeEventIsReplayed() throws Exception {
        Path file = journalWith(3);
        String whole = read(file);
        String lastLine = whole.lines().toList().get(2);
        String torn = lastLine.substring(0, lastLine.length() / 2);
        String twoLines = whole.substring(0, whole.length() - lastLine.length() - 1);
        Files.writeString(file, twoLines + torn, StandardCharsets.UTF_8);

        List<Event> events = new FileJournal(file, AT).readAll();

        assertEquals(List.of(new Event.AccountOpened(1_000L, "acc-1", "n"), new Event.AccountOpened(2_000L, "acc-2", "n")), events);
        assertEquals(twoLines, read(file), "the journal is cut back to just after the previous line's newline");
        assertEquals(List.of(dir.resolve("journal.jsonl.torn-20261202T201530Z")), tornFiles());
        assertEquals(torn, read(tornFiles().get(0)), "the torn bytes are kept, not deleted");
    }

    @Test
    void afterTheCutTheNextAppendStartsOnANewLineAndReplaysCleanly() throws Exception {
        Path file = journalWith(2);
        Files.writeString(file, read(file) + "{\"type\":\"AccountOpened\",\"ts\":3", StandardCharsets.UTF_8);

        FileJournal j = new FileJournal(file, AT);
        assertEquals(2, j.readAll().size());
        j.append(List.of(new Event.AccountOpened(9_000L, "acc-9", "n")));

        List<Event> again = new FileJournal(file, AT).readAll();
        assertEquals(3, again.size());
        assertEquals(new Event.AccountOpened(9_000L, "acc-9", "n"), again.get(2));
        assertTrue(read(file).endsWith("\n"));
    }

    @Test
    void aTornLineFollowedByBlankLinesIsStillTheLastLine() throws Exception {
        Path file = journalWith(1);
        String one = read(file);
        Files.writeString(file, one + "{\"type\":\"Acc\n\n", StandardCharsets.UTF_8);

        assertEquals(1, new FileJournal(file, AT).readAll().size());
        assertEquals(one, read(file));
        assertEquals("{\"type\":\"Acc\n\n", read(tornFiles().get(0)));
    }

    @Test
    void aWholeLastLineWithoutNewlineIsKeptAndTheNextEventGoesOnItsOwnLine() throws Exception {
        Path file = journalWith(2);
        String whole = read(file);
        Files.writeString(file, whole.substring(0, whole.length() - 1), StandardCharsets.UTF_8);

        FileJournal j = new FileJournal(file, AT);
        assertEquals(2, j.readAll().size());
        j.append(List.of(new Event.AccountOpened(3_000L, "acc-3", "n")));

        assertEquals(3, new FileJournal(file, AT).readAll().size());
        assertEquals(List.of(), tornFiles());
    }

    @Test
    void aBrokenMiddleLineStillFailsWithItsLineNumberAndChangesNothing() throws Exception {
        Path file = journalWith(3);
        List<String> lines = read(file).lines().toList();
        String damaged = lines.get(0) + "\n" + lines.get(1).substring(0, 10) + "\n" + lines.get(2) + "\n";
        Files.writeString(file, damaged, StandardCharsets.UTF_8);

        IllegalStateException e = assertThrows(IllegalStateException.class, () -> new FileJournal(file, AT).readAll());
        assertTrue(e.getMessage().contains("line 2"), e.getMessage());
        assertEquals(damaged, read(file));
        assertEquals(List.of(), tornFiles());
    }

    @Test
    void aWellFormedLastLineThatIsNotAnEventFailsLoudlyAndIsNotCut() throws Exception {
        Path file = journalWith(2);
        String content = read(file) + "{\"type\":\"NoSuchEvent\",\"ts\":1,\"v\":2}\n";
        Files.writeString(file, content, StandardCharsets.UTF_8);

        IllegalStateException e = assertThrows(IllegalStateException.class, () -> new FileJournal(file, AT).readAll());
        assertTrue(e.getMessage().contains("line 3"), e.getMessage());
        assertEquals(content, read(file));
        assertEquals(List.of(), tornFiles());
    }

    @Test
    void aLastLineFromANewerFormatFailsLoudlyAndIsNotCut() throws Exception {
        Path file = journalWith(1);
        String content = read(file) + "{\"type\":\"AccountOpened\",\"ts\":1,\"account\":\"x\",\"name\":\"n\",\"v\":99}\n";
        Files.writeString(file, content, StandardCharsets.UTF_8);

        IllegalStateException e = assertThrows(IllegalStateException.class, () -> new FileJournal(file, AT).readAll());
        assertTrue(e.getMessage().contains("line 2"), e.getMessage());
        assertEquals(content, read(file));
    }

    @Test
    void aSecondCutInTheSameSecondDoesNotOverwriteTheFirstTornFile() throws Exception {
        Path file = journalWith(1);
        String one = read(file);
        Files.writeString(file, one + "{\"first", StandardCharsets.UTF_8);
        new FileJournal(file, AT).readAll();
        Files.writeString(file, one + "{\"second", StandardCharsets.UTF_8);
        new FileJournal(file, AT).readAll();

        assertEquals(2, tornFiles().size());
        assertEquals("{\"first", read(dir.resolve("journal.jsonl.torn-20261202T201530Z")));
        assertEquals("{\"second", read(dir.resolve("journal.jsonl.torn-20261202T201530Z-2")));
    }

    private static byte[] withInvalidByteInLine(byte[] whole, int lineIndex) {
        byte[] b = whole.clone();
        int line = 0;
        for (int i = 0; i < b.length; i++) {
            if (line == lineIndex && b[i] == 'n' && b[i - 1] == '"' && b[i + 1] == '"') {
                b[i] = (byte) 0xC3; // a lone lead byte of a two-byte character: not valid UTF-8
                return b;
            }
            if (b[i] == '\n') {
                line++;
            }
        }
        throw new AssertionError("no \"n\" value on line " + lineIndex);
    }

    @Test
    void anInvalidUtf8ByteInAMiddleLineFailsWithItsLineNumberAndChangesNothing() throws Exception {
        Path file = journalWith(3);
        byte[] damaged = withInvalidByteInLine(Files.readAllBytes(file), 1);
        Files.write(file, damaged);

        IllegalStateException e = assertThrows(IllegalStateException.class, () -> new FileJournal(file, AT).readAll());

        assertTrue(e.getMessage().contains("journal line 2"), e.getMessage());
        assertArrayEquals(damaged, Files.readAllBytes(file));
        assertEquals(List.of(), tornFiles());
    }

    @Test
    void aLastLineCutInsideAMultiByteCharacterIsATornTail() throws Exception {
        Path file = journalWith(2);
        byte[] whole = Files.readAllBytes(file);
        byte[] damaged = withInvalidByteInLine(whole, 1);
        int lastLineStart = new String(whole, StandardCharsets.UTF_8).indexOf('\n') + 1;

        Files.write(file, damaged);
        List<Event> events = new FileJournal(file, AT).readAll();

        assertEquals(List.of(new Event.AccountOpened(1_000L, "acc-1", "n")), events);
        assertArrayEquals(Arrays.copyOf(whole, lastLineStart), Files.readAllBytes(file));
        assertEquals(1, tornFiles().size());
    }

    @Test
    void aRuntimeReadWhileThisJournalIsWritingNeverCutsTheFile() throws Exception {
        Path file = dir.resolve("journal.jsonl");
        FileJournal j = new FileJournal(file, AT);
        j.append(List.of(new Event.AccountOpened(1_000L, "acc-1", "n")));
        Files.writeString(file, "{\"type\":\"AccountOpened\",\"ts\":2", StandardCharsets.UTF_8, StandardOpenOption.APPEND);
        byte[] before = Files.readAllBytes(file);

        assertEquals(List.of(new Event.AccountOpened(1_000L, "acc-1", "n")), j.readAll());

        assertArrayEquals(before, Files.readAllBytes(file));
        assertEquals(List.of(), tornFiles());
    }
}

