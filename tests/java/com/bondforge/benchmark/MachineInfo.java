package com.bondforge.benchmark;

import com.sun.management.OperatingSystemMXBean;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Describes the machine a benchmark ran on. */
final class MachineInfo {

    private MachineInfo() {
    }

    static List<String> lines() {
        OperatingSystemMXBean os = (OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
        return List.of(
                "- CPU: " + cpuModel(),
                "- Logical cores: " + Runtime.getRuntime().availableProcessors(),
                "- RAM: " + Math.round(os.getTotalMemorySize() / 1e9) + " GB",
                "- OS: " + System.getProperty("os.name") + " " + System.getProperty("os.version") + " "
                        + System.getProperty("os.arch"),
                "- Java: " + System.getProperty("java.vm.name") + " " + System.getProperty("java.version"),
                "- JVM flags: " + jvmFlags(),
                "- Max heap: " + Runtime.getRuntime().maxMemory() / (1024 * 1024) + " MB");
    }

    private static String jvmFlags() {
        List<String> flags = ManagementFactory.getRuntimeMXBean().getInputArguments();
        return flags.isEmpty() ? "none (JVM defaults)" : String.join(" ", flags);
    }

    /** The processor name from /proc/cpuinfo (Linux) or the registry (Windows). */
    private static String cpuModel() {
        try {
            Path linux = Path.of("/proc/cpuinfo");
            if (Files.exists(linux)) {
                return Files.readAllLines(linux).stream()
                        .filter(line -> line.startsWith("model name"))
                        .map(line -> line.substring(line.indexOf(':') + 1).trim())
                        .findFirst().orElse("unknown");
            }
            Process query = new ProcessBuilder("reg", "query",
                    "HKLM\\HARDWARE\\DESCRIPTION\\System\\CentralProcessor\\0", "/v", "ProcessorNameString").start();
            String output = new String(query.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            int at = output.indexOf("REG_SZ");
            return at < 0 ? "unknown" : output.substring(at + "REG_SZ".length()).trim();
        } catch (IOException e) {
            return "unknown";
        }
    }
}
