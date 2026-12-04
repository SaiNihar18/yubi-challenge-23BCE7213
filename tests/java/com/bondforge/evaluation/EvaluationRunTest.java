package com.bondforge.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import com.bondforge.BondForgeApplication;
import com.bondforge.testsupport.NoDatabase;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

/** The whole evaluate mode, as {@code make run} uses it, but without storing in a database. */
@Tag("integration")
class EvaluationRunTest {

    @TempDir
    Path folder;

    private int run(String dataDir, Path output) {
        ConfigurableApplicationContext context = BondForgeApplication.start(new String[] {
            "--app.mode=evaluate", "--app.persist-results=false", "--app.data-dir=" + dataDir,
            "--app.output-dir=" + output, "--" + NoDatabase.FLYWAY_OFF, "--" + NoDatabase.NO_CONNECT_AT_STARTUP,
            "--" + NoDatabase.URL});
        return SpringApplication.exit(context);
    }

    @Test
    @DisplayName("Evaluate mode writes the three result files and exits 0; a second run gives identical CSVs")
    void sampleRun() throws IOException {
        Path first = folder.resolve("first");
        Path second = folder.resolve("second");

        assertThat(run("data/sample", first)).isZero();
        assertThat(run("data/sample", second)).isZero();

        List<String> pricing = Files.readAllLines(first.resolve(ResultWriter.PRICING_FILE));
        assertThat(pricing).hasSize(31);
        assertThat(pricing.get(0)).isEqualTo(ResultWriter.PRICING_HEADER);
        assertThat(pricing.subList(1, 31)).allMatch(line -> line.contains(",OK,"));
        assertThat(Files.readAllLines(first.resolve(ResultWriter.DEMAND_FILE))).hasSize(4);
        assertThat(Files.readString(first.resolve(SummaryWriter.SUMMARY_FILE)))
                .contains("PASSED: all 30 results", "Quotes priced: 30", "## Time");
        for (String file : new String[] {ResultWriter.PRICING_FILE, ResultWriter.DEMAND_FILE}) {
            assertThat(Files.readAllBytes(second.resolve(file))).as(file).isEqualTo(Files.readAllBytes(first.resolve(file)));
        }
    }

    @Test
    @DisplayName("Edge data exits 0 and lists input errors; a missing folder exits 2")
    void edgeAndMissing() throws IOException {
        Path output = folder.resolve("edge");

        assertThat(run("data/edge_cases", output)).isZero();
        assertThat(Files.readString(output.resolve(SummaryWriter.SUMMARY_FILE))).contains("## Input errors",
                "bonds.csv:3:");
        assertThat(Files.readString(output.resolve(ResultWriter.PRICING_FILE))).contains(",ERROR,STALE_CURVE,");
        assertThat(run("data/no-such-folder", folder.resolve("missing"))).isEqualTo(2);
    }
}
