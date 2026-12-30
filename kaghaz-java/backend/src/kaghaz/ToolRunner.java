package kaghaz;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Locates and runs optional command-line tools (tesseract, pdftotext, clamscan). */
public final class ToolRunner {
    private ToolRunner() {}

    public static boolean available(String binary) {
        if (binary == null || binary.isEmpty()) return false;
        if (binary.contains("/") || binary.contains("\\")) {
            Path p = Paths.get(binary);
            return Files.isRegularFile(p) && Files.isExecutable(p);
        }
        String pathEnv = System.getenv("PATH");
        if (pathEnv == null) return false;
        for (String dir : pathEnv.split(File.pathSeparator)) {
            if (dir.isEmpty()) continue;
            Path p = Paths.get(dir, binary);
            if (Files.isRegularFile(p) && Files.isExecutable(p)) return true;
        }
        return false;
    }

    public static Map<String, Object> run(String... command) {
        Map<String, Object> out = new LinkedHashMap<>();
        try {
            ProcessBuilder pb = new ProcessBuilder(command);
            pb.redirectErrorStream(true);
            Process p = pb.start();
            String output = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            boolean done = p.waitFor(25, java.util.concurrent.TimeUnit.SECONDS);
            if (!done) p.destroyForcibly();
            out.put("code", (long) (done ? p.exitValue() : 124));
            out.put("output", output);
        } catch (Exception e) {
            out.put("code", 127L);
            out.put("output", "");
        }
        return out;
    }
}
