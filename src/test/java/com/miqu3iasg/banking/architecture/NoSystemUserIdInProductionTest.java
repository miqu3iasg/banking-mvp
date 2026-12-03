package com.miqu3iasg.banking.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Architecture: no class in src/main may contain the constant SYSTEM_USER_ID nor the hardcoded UUID
 * 11111111-1111-1111-1111-111111111111. These symbols are test shortcuts that do not belong in
 * production code.
 */
class NoSystemUserIdInProductionTest {

    /** The Src Main. */
    private static final Path SRC_MAIN = Paths.get("src/main/java");

    /** The Forbidden Constant. */
    private static final String FORBIDDEN_CONSTANT = "SYSTEM_USER_ID";

    /** The Forbidden Uuid. */
    private static final String FORBIDDEN_UUID = "11111111-1111-1111-1111-111111111111";

    @Test
    void noSystemUserIdConstantInProductionSource() throws IOException {
        List<Path> violations = findViolations(SRC_MAIN, FORBIDDEN_CONSTANT);
        assertThat(violations)
                .describedAs("No file in src/main may declare SYSTEM_USER_ID")
                .isEmpty();
    }

    @Test
    void noHardcodedSystemUuidInProductionSource() throws IOException {
        List<Path> violations = findViolations(SRC_MAIN, FORBIDDEN_UUID);
        assertThat(violations)
                .describedAs("No file in src/main may contain the hardcoded UUID 1111...")
                .isEmpty();
    }

    private List<Path> findViolations(Path root, String pattern) throws IOException {
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(Files::isRegularFile)
                    .filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> containsPattern(p, pattern))
                    .toList();
        }
    }

    private boolean containsPattern(Path file, String pattern) {
        try {
            String content = Files.readString(file);

            return content.contains(pattern);
        } catch (IOException e) {
            return false;
        }
    }
}
