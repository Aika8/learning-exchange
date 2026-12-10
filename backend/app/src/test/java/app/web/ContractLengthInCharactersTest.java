package app.web;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Length limits in the controllers come from {@code maxLength} in {@code api/openapi.yaml}, and JSON Schema's
 * {@code maxLength} counts characters (code points), not UTF-16 units: an emoji is one character but
 * {@code String.length()} counts it twice. So a limit is checked with {@code s.codePointCount(0, s.length()) > N},
 * never {@code s.length() > N}.
 */
class ContractLengthInCharactersTest {

    private static final Pattern UTF16_LIMIT = Pattern.compile("\\.length\\(\\)\\s*>\\s*\\d");

    @Test
    void controllersCompareLengthsInCharacters() throws IOException {
        Path dir = Path.of("backend/app/src/main/java/app/web");
        assertTrue(Files.isDirectory(dir), "not found: " + dir.toAbsolutePath());
        List<String> found = new ArrayList<>();
        try (Stream<Path> files = Files.walk(dir)) {
            for (Path f : files.filter(p -> p.toString().endsWith(".java")).sorted().toList()) {
                List<String> lines = Files.readAllLines(f);
                for (int i = 0; i < lines.size(); i++) {
                    if (UTF16_LIMIT.matcher(lines.get(i)).find()) {
                        found.add(f + ":" + (i + 1) + ": " + lines.get(i).strip());
                    }
                }
            }
        }
        assertTrue(found.isEmpty(), "use codePointCount for contract maxLength checks:\n" + String.join("\n", found));
    }
}
