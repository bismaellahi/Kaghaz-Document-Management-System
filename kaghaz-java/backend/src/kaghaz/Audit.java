package kaghaz;

import java.util.*;

/** Append-only audit log with a SHA-256 hash chain (same format as the original app). */
public final class Audit {
    private Audit() {}

    public static Map<String, Object> log(Map<String, Object> actor, String action, String entityType, String entityId,
                                          Map<String, Object> details, String actorName) {
        return log(actor, action, entityType, entityId, details, actorName, null, null);
    }

    public static Map<String, Object> log(Map<String, Object> actor, String action, String entityType, String entityId,
                                          Map<String, Object> details, String actorName, String ip, String agent) {
        Store store = Store.get();
        Map<String, Object> head = store.get("meta", "audit_head");
        String prev = head == null ? "" : Support.str(head, "hash");
        if (prev.isEmpty()) prev = "0".repeat(64);
        String created = Support.nowIso();
        String actorId = actor == null ? "system" : Support.str(actor, "key");
        if (actorId.isEmpty()) actorId = "system";
        String name = actorName != null ? actorName : (actor == null ? "System" : Support.str(actor, "name"));
        if (name.isEmpty()) name = "System";
        String detailsJson = details == null ? "{}" : Support.toJson(details);
        String ipv = ip == null ? "127.0.0.1" : ip;
        String agentv = agent == null ? "unknown" : agent;

        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("key", Support.uid("log"));
        entry.put("actor_id", actorId);
        entry.put("actor_name", name);
        entry.put("action", action);
        entry.put("entity_type", entityType);
        entry.put("entity_id", entityId);
        entry.put("details", detailsJson);
        entry.put("ip", ipv);
        entry.put("user_agent", agentv);
        entry.put("prev_hash", prev);
        entry.put("hash", "");
        entry.put("created_at", created);
        entry.put("hash", hashEntry(entry));
        store.put("audit_logs", entry);
        Map<String, Object> headRow = new LinkedHashMap<>();
        headRow.put("key", "audit_head");
        headRow.put("hash", entry.get("hash"));
        headRow.put("updated_at", created);
        store.put("meta", headRow);
        return entry;
    }

    public static String hashEntry(Map<String, Object> e) {
        String canonical = String.join("|",
            Support.str(e, "prev_hash"), Support.str(e, "actor_id"), Support.str(e, "actor_name"),
            Support.str(e, "action"), Support.str(e, "entity_type"), Support.str(e, "entity_id"),
            Support.str(e, "details"), Support.str(e, "ip"), Support.str(e, "created_at"));
        return Crypto.sha256Hex(canonical.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    public static List<Map<String, Object>> allSorted() {
        List<Map<String, Object>> logs = Store.get().all("audit_logs");
        logs.sort(Comparator.comparing(l -> Support.str(l, "created_at")));
        return logs;
    }

    public static Map<String, Object> verify() {
        List<Map<String, Object>> logs = allSorted();
        String prev = "0".repeat(64);
        int count = 0;
        for (Map<String, Object> log : logs) {
            count++;
            if (!prev.equals(Support.str(log, "prev_hash")) || !Crypto.hashEquals(hashEntry(log), Support.str(log, "hash"))) {
                Map<String, Object> out = new LinkedHashMap<>();
                out.put("ok", false);
                out.put("count", (long) logs.size());
                out.put("broken_at", (long) count);
                out.put("broken_id", Support.str(log, "key"));
                out.put("broken_at_time", Support.str(log, "created_at"));
                return out;
            }
            prev = Support.str(log, "hash");
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", true);
        out.put("count", (long) logs.size());
        out.put("head_hash", prev);
        return out;
    }

    public static List<Map<String, Object>> forEntity(String entityType, String entityId, int limit) {
        List<Map<String, Object>> logs = new ArrayList<>();
        for (Map<String, Object> log : Store.get().all("audit_logs")) {
            if (entityType.equals(Support.str(log, "entity_type")) && entityId.equals(Support.str(log, "entity_id"))) logs.add(log);
        }
        logs.sort((a, b) -> Support.str(b, "created_at").compareTo(Support.str(a, "created_at")));
        return logs.size() > limit ? new ArrayList<>(logs.subList(0, limit)) : logs;
    }

    public static Map<String, Object> present(Map<String, Object> log) {
        Object decoded = Support.parseJson(Support.str(log, "details"));
        Map<String, Object> details = Support.asMap(decoded);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", Support.str(log, "key"));
        out.put("actor_id", Support.str(log, "actor_id"));
        String actor = Support.str(log, "actor_name");
        out.put("actor_name", actor.isEmpty() ? "System" : actor);
        out.put("action", Support.str(log, "action"));
        out.put("entity_type", Support.str(log, "entity_type"));
        out.put("entity_id", Support.str(log, "entity_id"));
        out.put("details", details != null ? details : new LinkedHashMap<>());
        out.put("ip", Support.str(log, "ip"));
        out.put("hash", Support.str(log, "hash"));
        out.put("prev_hash", Support.str(log, "prev_hash"));
        out.put("created_at", Support.str(log, "created_at"));
        return out;
    }
}
