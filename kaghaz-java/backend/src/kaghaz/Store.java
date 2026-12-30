package kaghaz;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * Collection store (local JSON driver): one JSON file per collection under storage/data.
 * All reads and writes are synchronized so concurrent requests stay consistent.
 */
public final class Store {
    public static final List<String> COLLECTIONS = List.of(
        "users", "sessions", "otp_codes", "documents", "versions", "shares", "folders",
        "categories", "comments", "notifications", "audit_logs", "settings", "meta");

    public static final List<String> BACKUP_COLLECTIONS = List.of(
        "users", "documents", "versions", "shares", "folders", "categories", "comments",
        "notifications", "audit_logs", "settings", "meta");

    private static Store instance;

    private Store() {}

    public static synchronized Store get() {
        if (instance == null) instance = new Store();
        return instance;
    }

    public String driver() { return "local"; }

    private Path file(String collection) {
        return Config.storage("data").resolve(collection + ".json");
    }

    private void assertCollection(String collection) {
        if (!COLLECTIONS.contains(collection)) throw new RuntimeException("Unknown collection: " + collection);
    }

    public synchronized List<Map<String, Object>> all(String collection) {
        assertCollection(collection);
        Path f = file(collection);
        if (!Files.isRegularFile(f)) return new ArrayList<>();
        try {
            String raw = Files.readString(f, StandardCharsets.UTF_8);
            Object parsed = Support.parseJson(raw);
            List<Object> list = Support.asList(parsed);
            List<Map<String, Object>> out = new ArrayList<>();
            if (list != null) {
                for (Object o : list) {
                    Map<String, Object> m = Support.asMap(o);
                    if (m != null) out.add(new LinkedHashMap<>(m));
                }
            }
            return out;
        } catch (IOException e) {
            throw new RuntimeException("Cannot read collection file: " + collection, e);
        }
    }

    public synchronized Map<String, Object> get(String collection, String key) {
        if (key == null || key.isEmpty()) return null;
        for (Map<String, Object> item : all(collection)) {
            if (key.equals(Support.str(item, "key"))) return item;
        }
        return null;
    }

    public synchronized Map<String, Object> put(String collection, Map<String, Object> item) {
        assertCollection(collection);
        Object key = item.get("key");
        if (key == null || String.valueOf(key).isEmpty()) throw new RuntimeException("Items must have a key.");
        List<Map<String, Object>> items = all(collection);
        boolean replaced = false;
        for (int i = 0; i < items.size(); i++) {
            if (String.valueOf(key).equals(Support.str(items.get(i), "key"))) {
                items.set(i, item);
                replaced = true;
                break;
            }
        }
        if (!replaced) items.add(item);
        writeFile(collection, items);
        return item;
    }

    public synchronized void delete(String collection, String key) {
        assertCollection(collection);
        List<Map<String, Object>> items = all(collection);
        items.removeIf(row -> key.equals(Support.str(row, "key")));
        writeFile(collection, items);
    }

    public synchronized void replaceAll(String collection, List<Map<String, Object>> items) {
        assertCollection(collection);
        List<Map<String, Object>> clean = new ArrayList<>();
        for (Map<String, Object> item : items) {
            if (item != null && item.get("key") != null && !String.valueOf(item.get("key")).isEmpty()) clean.add(item);
        }
        writeFile(collection, clean);
    }

    private void writeFile(String collection, List<Map<String, Object>> items) {
        Path f = file(collection);
        try {
            Files.createDirectories(f.getParent());
            Path tmp = f.resolveSibling(f.getFileName() + ".tmp." + Support.hex(4));
            Files.writeString(tmp, Support.toPretty(new ArrayList<Object>(items)), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new RuntimeException("Cannot write collection: " + collection, e);
        }
    }
}
