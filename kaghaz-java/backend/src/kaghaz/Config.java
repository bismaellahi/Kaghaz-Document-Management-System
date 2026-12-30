package kaghaz;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Loads .env and holds paths. */
public final class Config {
    private static Path root = Paths.get("").toAbsolutePath();
    private static final Map<String, String> ENV = new HashMap<>();

    private Config() {}

    public static void load(Path projectRoot) {
        root = projectRoot.toAbsolutePath().normalize();
        Path file = root.resolve(".env");
        if (!Files.isRegularFile(file)) return;
        try {
            for (String raw : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String line = raw.trim();
                if (line.isEmpty() || line.startsWith("#") || !line.contains("=")) continue;
                int i = line.indexOf('=');
                String key = line.substring(0, i).trim();
                String value = line.substring(i + 1).trim();
                if (value.length() >= 2) {
                    char f = value.charAt(0), l = value.charAt(value.length() - 1);
                    if ((f == '"' && l == '"') || (f == '\'' && l == '\'')) value = value.substring(1, value.length() - 1);
                }
                ENV.put(key, value);
            }
        } catch (IOException e) {
            System.err.println("[config] " + e.getMessage());
        }
    }

    public static String get(String key, String def) {
        if (ENV.containsKey(key)) return ENV.get(key);
        String v = System.getenv(key);
        if (v != null) return v;
        return def;
    }

    public static String get(String key) { return get(key, ""); }

    public static boolean bool(String key, boolean def) {
        String v = get(key, String.valueOf(def));
        return v.equalsIgnoreCase("1") || v.equalsIgnoreCase("true") || v.equalsIgnoreCase("yes") || v.equalsIgnoreCase("on");
    }

    public static int integer(String key, int def) {
        try { return Integer.parseInt(get(key, String.valueOf(def)).trim()); } catch (Exception e) { return def; }
    }

    public static Path root() { return root; }

    public static Path root(String append) { return root.resolve(append); }

    public static Path storage(String append) { return root.resolve("storage").resolve(append); }

    public static boolean isProduction() { return get("APP_ENV", "local").equalsIgnoreCase("production"); }

    public static boolean isDebug() { return bool("APP_DEBUG", !isProduction()) && !isProduction(); }

    public static void ensureStorage() {
        for (String d : new String[]{"", "data", "files", "backups", "logs", "tmp"}) {
            try { Files.createDirectories(storage(d)); } catch (IOException ignored) {}
        }
    }
}
