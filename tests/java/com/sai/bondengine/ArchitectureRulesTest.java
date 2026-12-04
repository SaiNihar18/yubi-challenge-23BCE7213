package com.sai.bondengine;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Keeps the core engine pure: plain Java with no Spring, JDBC or Jackson. */
@Tag("invariant")
class ArchitectureRulesTest {

    private static final Path SOURCE_ROOT = Path.of("src", "main", "java", "com", "sai", "bondengine");

    private static final List<String> CORE_PACKAGES = List.of(
            "domain", "calendar", "daycount", "schedule", "pricing", "risk",
            "curve", "demand", "numeric", "error", "marketdata");

    private static final List<String> FORBIDDEN = List.of(
            "org.springframework.", "java.sql.", "javax.sql.", "com.fasterxml.");

    @Test
    @DisplayName("Core packages do not use Spring, JDBC or Jackson")
    void corePackagesArePure() {
        assertThat(SOURCE_ROOT).isDirectory();

        List<String> violations = CORE_PACKAGES.stream()
                .map(SOURCE_ROOT::resolve)
                .filter(Files::isDirectory)
                .flatMap(ArchitectureRulesTest::javaFiles)
                .flatMap(file -> forbiddenLines(readLines(file)).map(line -> file + ": " + line))
                .toList();

        assertThat(violations).isEmpty();
    }

    @Test
    @DisplayName("The purity check really detects a forbidden import")
    void detectorFindsForbiddenImports() {
        List<String> sample = List.of(
                "import java.time.LocalDate;",
                "import org.springframework.stereotype.Service;",
                "import java.sql.Connection;");

        assertThat(forbiddenLines(sample)).containsExactly(sample.get(1), sample.get(2));
    }

    private static Stream<String> forbiddenLines(List<String> lines) {
        return lines.stream().filter(line -> FORBIDDEN.stream().anyMatch(line::contains));
    }

    private static Stream<Path> javaFiles(Path directory) {
        try (Stream<Path> paths = Files.walk(directory)) {
            return paths.filter(path -> path.toString().endsWith(".java")).toList().stream();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<String> readLines(Path file) {
        try {
            return Files.readAllLines(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
