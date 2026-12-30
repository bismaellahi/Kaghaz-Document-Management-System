package kaghaz;

import com.google.gson.*;
import java.security.SecureRandom;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.regex.Pattern;

/** Small helpers used across the app (mirrors the PHP Support.php helpers). */
public final class Support {
    private Support() {}

    public static final SecureRandom RANDOM = new SecureRandom();
    public static final Gson GSON = new GsonBuilder().serializeNulls().disableHtmlEscaping().create();
    public static final Gson GSON_PRETTY = new GsonBuilder().serializeNulls().disableHtmlEscaping().setPrettyPrinting().create();

    private static final DateTimeFormatter ISO_MS = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC);

    // ---- typed accessors on JSON maps -------------------------------------
    @SuppressWarnings("unchecked")
    public static Map<String, Object> asMap(Object o) {
        return o instanceof Map ? (Map<String, Object>) o : null;
    }

    @SuppressWarnings("unchecked")
    public static List<Object> asList(Object o) {
        return o instanceof List ? (List<Object>) o : null;
    }

    public static String str(Map<String, Object> m, String key) {
        if (m == null) return "";
        Object v = m.get(key);
        if (v == null) return "";
        return String.valueOf(v);
    }

    public static String strOrNull(Map<String, Object> m, String key) {
        if (m == null) return null;
        Object v = m.get(key);
        return v == null ? null : String.valueOf(v);
    }

    public static long lng(Map<String, Object> m, String key, long def) {
        if (m == null) return def;
        Object v = m.get(key);
        if (v instanceof Number) return ((Number) v).longValue();
        if (v instanceof String) { try { return Long.parseLong(((String) v).trim()); } catch (Exception e) { return def; } }
        return def;
    }

    public static int integer(Map<String, Object> m, String key, int def) {
        return (int) lng(m, key, def);
    }

    public static boolean boolVal(Map<String, Object> m, String key) {
        if (m == null) return false;
        Object v = m.get(key);
        if (v == null) return false;
        if (v instanceof Boolean) return (Boolean) v;
        if (v instanceof Number) return ((Number) v).doubleValue() != 0;
        String s = String.valueOf(v).trim().toLowerCase();
        return s.equals("1") || s.equals("true") || s.equals("yes") || s.equals("on");
    }

    public static boolean filterBool(Object v) {
        if (v == null) return false;
        if (v instanceof Boolean) return (Boolean) v;
        if (v instanceof Number) return ((Number) v).doubleValue() != 0;
        String s = String.valueOf(v).trim().toLowerCase();
        return s.equals("1") || s.equals("true") || s.equals("yes") || s.equals("on");
    }

    @SuppressWarnings("unchecked")
    public static List<Object> listVal(Map<String, Object> m, String key) {
        if (m == null) return new ArrayList<>();
        Object v = m.get(key);
        if (v instanceof List) return (List<Object>) v;
        return new ArrayList<>();
    }

    public static List<String> strList(Map<String, Object> m, String key) {
        List<String> out = new ArrayList<>();
        for (Object o : listVal(m, key)) if (o != null) out.add(String.valueOf(o));
        return out;
    }

    public static Map<String, Object> mapVal(Map<String, Object> m, String key) {
        if (m == null) return null;
        return asMap(m.get(key));
    }

    // ---- JSON -------------------------------------------------------------
    public static Object parseJson(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try {
            Object parsed = JsonParser.parseString(raw);
            return normalize(parsed);
        } catch (Exception e) {
            return null;
        }
    }

    /** Gson reads numbers as Double. Convert integral doubles back to Long so stored data stays clean. */
    private static Object normalize(Object o) {
        if (o instanceof JsonObject) {
            Map<String, Object> out = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> e : ((JsonObject) o).entrySet()) out.put(e.getKey(), normalize(e.getValue()));
            return out;
        }
        if (o instanceof JsonArray) {
            List<Object> out = new ArrayList<>();
            for (JsonElement e : (JsonArray) o) out.add(normalize(e));
            return out;
        }
        if (o instanceof JsonPrimitive) {
            JsonPrimitive p = (JsonPrimitive) o;
            if (p.isBoolean()) return p.getAsBoolean();
            if (p.isNumber()) {
                double d = p.getAsDouble();
                if (d == Math.rint(d) && !Double.isInfinite(d) && Math.abs(d) < 9.0e15) return (long) d;
                return d;
            }
            return p.getAsString();
        }
        if (o instanceof JsonNull) return null;
        return o;
    }

    public static Map<String, Object> jsonObject(String raw) {
        Object o = parseJson(raw);
        Map<String, Object> m = asMap(o);
        if (m == null) throw new ApiException("Request body must be valid JSON.", 400, "invalid_json");
        return m;
    }

    public static String toJson(Object o) { return GSON.toJson(o); }

    public static String toPretty(Object o) { return GSON_PRETTY.toJson(o); }

    public static Map<String, Object> obj(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) m.put(String.valueOf(kv[i]), kv[i + 1]);
        return m;
    }

    public static List<Object> arr(Object... items) { return new ArrayList<>(Arrays.asList(items)); }

    // ---- time -------------------------------------------------------------
    public static String nowIso() { return nowIso(System.currentTimeMillis()); }

    public static String nowIso(long epochMillis) { return ISO_MS.format(Instant.ofEpochMilli(epochMillis)); }

    public static String isoAfterDays(int days) { return nowIso(System.currentTimeMillis() + days * 86400000L); }

    public static long nowSec() { return System.currentTimeMillis() / 1000L; }

    public static Instant parseIso(String s) {
        if (s == null || s.trim().isEmpty()) return null;
        try { return OffsetDateTime.parse(s).toInstant(); } catch (Exception e) { /* try others */ }
        try { return Instant.parse(s); } catch (Exception e) { /* try others */ }
        try { return LocalDateTime.parse(s.replace("Z", "")).toInstant(ZoneOffset.UTC); } catch (Exception e) { /* */ }
        try { return LocalDate.parse(s.substring(0, Math.min(10, s.length()))).atStartOfDay(ZoneOffset.UTC).toInstant(); } catch (Exception e) { /* */ }
        return null;
    }

    /** Unix seconds of an ISO timestamp, or 0. */
    public static long ts(String iso) {
        Instant i = parseIso(iso);
        return i == null ? 0 : i.getEpochSecond();
    }

    public static String utcDate(long epochMillis) {
        return LocalDate.ofInstant(Instant.ofEpochMilli(epochMillis), ZoneOffset.UTC).toString();
    }

    // ---- ids / strings ----------------------------------------------------
    public static String hex(int bytes) {
        byte[] b = new byte[bytes];
        RANDOM.nextBytes(b);
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format("%02x", x));
        return sb.toString();
    }

    public static String uid(String prefix) { return prefix + "_" + hex(9); }

    public static String randomCode(int digits) {
        int max = (int) Math.pow(10, digits) - 1;
        return String.format("%0" + digits + "d", RANDOM.nextInt(max + 1));
    }

    public static final Pattern TAGS = Pattern.compile("<[^>]*>");

    public static String cleanStr(Object value, int max) {
        String s = value == null ? "" : String.valueOf(value);
        s = TAGS.matcher(s).replaceAll("").trim();
        if (s.codePointCount(0, s.length()) > max) s = s.substring(0, s.offsetByCodePoints(0, max));
        return s;
    }

    public static String cleanStr(Map<String, Object> body, String key, int max) {
        return cleanStr(body == null ? null : body.get(key), max);
    }

    private static final Pattern EMAIL = Pattern.compile("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$");

    public static boolean isEmail(String email) {
        return email != null && email.length() <= 180 && EMAIL.matcher(email).matches();
    }

    public static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    public static void validatePassword(String password) {
        if (password == null) password = "";
        if (password.length() < 8) throw new ApiException("Password must be at least 8 characters.", 422, "weak_password", obj("field", "password"));
        if (password.length() > 200) throw new ApiException("Password is too long.", 422, "weak_password", obj("field", "password"));
        if (!password.matches(".*[A-Za-z].*") || !password.matches(".*\\d.*")) {
            throw new ApiException("Password must include at least one letter and one number.", 422, "weak_password", obj("field", "password"));
        }
    }

    private static final Pattern DATE_YMD = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$");

    public static String validDate(Object value) {
        String v = value == null ? "" : String.valueOf(value).trim();
        if (v.isEmpty()) return null;
        if (!DATE_YMD.matcher(v).matches()) throw new ApiException("Date must use the YYYY-MM-DD format.", 422, "invalid_date");
        try { LocalDate.parse(v); } catch (Exception e) { throw new ApiException("Date must use the YYYY-MM-DD format.", 422, "invalid_date"); }
        return v;
    }

    public static List<String> parseTags(Object tags) {
        List<Object> src = new ArrayList<>();
        if (tags instanceof List) src.addAll((List<?>) tags);
        else if (tags != null) src.addAll(Arrays.asList(String.valueOf(tags).split(",")));
        List<String> out = new ArrayList<>();
        for (Object t : src) {
            String tag = cleanStr(t, 30).toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
            if (!tag.isEmpty() && !out.contains(tag)) out.add(tag);
        }
        return out.size() > 12 ? new ArrayList<>(out.subList(0, 12)) : out;
    }

    /** Case-insensitive "contains": returns the index of needle in haystack (lower-cased) or -1. */
    public static int indexOfCi(String haystack, String needle) {
        if (needle == null || needle.isEmpty()) return 0;
        if (haystack == null) return -1;
        return haystack.toLowerCase(Locale.ROOT).indexOf(needle.toLowerCase(Locale.ROOT));
    }

    public static boolean containsCi(String haystack, String needle) { return indexOfCi(haystack, needle) >= 0; }

    public static List<String> splitLines(String s) {
        if (s == null) return new ArrayList<>();
        String[] parts = s.split("\\r\\n|\\r|\\n", -1);
        return new ArrayList<>(Arrays.asList(parts));
    }

    public static boolean endsWithIgnoreCase(String s, String suffix) {
        return s != null && suffix != null && s.toLowerCase(Locale.ROOT).endsWith(suffix.toLowerCase(Locale.ROOT));
    }

    public static String basename(String path) {
        String p = path.replace('\\', '/');
        int i = p.lastIndexOf('/');
        return i >= 0 ? p.substring(i + 1) : p;
    }

    public static String extOf(String name) {
        String base = basename(name);
        int i = base.lastIndexOf('.');
        return i >= 0 ? base.substring(i + 1).toLowerCase(Locale.ROOT) : "";
    }

    public static String fileStem(String name) {
        String base = basename(name);
        int i = base.lastIndexOf('.');
        return i > 0 ? base.substring(0, i) : base;
    }

    public static String mbSubstr(String s, int max) {
        if (s == null) return "";
        if (s.codePointCount(0, s.length()) <= max) return s;
        return s.substring(0, s.offsetByCodePoints(0, max));
    }

    public static String csvCell(Object value) {
        String s = value == null ? "" : String.valueOf(value);
        if (!s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0) s = "'" + s;
        return s;
    }

    public static String csvRow(List<String> cells) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) sb.append(',');
            String c = cells.get(i);
            if (c == null) c = "";
            if (c.contains(",") || c.contains("\"") || c.contains("\n") || c.contains("\r")) {
                sb.append('"').append(c.replace("\"", "\"\"")).append('"');
            } else sb.append(c);
        }
        return sb.append("\r\n").toString();
    }

    /** Default settings (mirrors PHP Settings::DEFAULTS). */
    public static Map<String, Object> defaultSettings() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("site_name", "Kaghaz DMS");
        m.put("allowed_extensions", arr("pdf", "docx", "png", "jpg", "jpeg", "webp"));
        m.put("assignable_extensions", arr("pdf", "docx", "png", "jpg", "jpeg", "webp", "txt", "md", "csv"));
        m.put("max_file_size_mb", 20L);
        m.put("default_storage_limit_mb", 102400L);
        m.put("force_2fa", true);
        m.put("session_idle_minutes", 30L);
        m.put("session_ttl_hours", 8L);
        m.put("max_failed_logins", 5L);
        m.put("lockout_minutes", 15L);
        m.put("auto_backup_enabled", true);
        m.put("backup_interval_hours", 24L);
        m.put("backup_keep", 7L);
        m.put("trash_retention_days", 30L);
        m.put("archive_purge_days", 365L);
        m.put("currency", "USD");
        m.put("storage_cost_per_gb", 0.12);
        return m;
    }

    public static Map<String, Object> settings() {
        Map<String, Object> row = Store.get().get("settings", "global");
        Map<String, Object> settings = defaultSettings();
        if (row != null) {
            for (String key : new ArrayList<>(settings.keySet())) {
                if (row.containsKey(key)) settings.put(key, row.get(key));
            }
        }
        settings.put("key", "global");
        return settings;
    }

    private static final Map<String, long[]> INT_LIMITS = Map.ofEntries(
        Map.entry("max_file_size_mb", new long[]{1, 200}),
        Map.entry("default_storage_limit_mb", new long[]{1, 10485760}),
        Map.entry("session_idle_minutes", new long[]{5, 1440}),
        Map.entry("session_ttl_hours", new long[]{1, 168}),
        Map.entry("max_failed_logins", new long[]{3, 20}),
        Map.entry("lockout_minutes", new long[]{1, 1440}),
        Map.entry("backup_interval_hours", new long[]{1, 720}),
        Map.entry("backup_keep", new long[]{1, 100}),
        Map.entry("trash_retention_days", new long[]{1, 3650}),
        Map.entry("archive_purge_days", new long[]{1, 3650})
    );

    public static Map<String, Object> saveSettings(Map<String, Object> values, Map<String, Object> actor) {
        Map<String, Object> current = settings();
        Map<String, Object> defaults = defaultSettings();
        List<String> changed = new ArrayList<>();
        for (String key : defaults.keySet()) {
            if (key.equals("assignable_extensions") || key.equals("site_name")) continue;
            if (!values.containsKey(key)) continue;
            Object value = values.get(key);
            Object def = defaults.get(key);
            if (key.equals("allowed_extensions")) {
                List<String> assignable = strList(defaults, "assignable_extensions");
                List<Object> raw = value instanceof List ? asList(value) : new ArrayList<>(Arrays.asList(String.valueOf(value).split(",")));
                List<String> list = new ArrayList<>();
                for (Object e : raw) {
                    String s = String.valueOf(e).trim().toLowerCase(Locale.ROOT);
                    if (s.startsWith(".")) s = s.substring(1);
                    if (assignable.contains(s) && !list.contains(s)) list.add(s);
                }
                if (list.isEmpty()) throw new ApiException("Keep at least one allowed file type.", 422, "invalid_settings");
                value = new ArrayList<Object>(list);
            } else if (key.equals("force_2fa") || key.equals("auto_backup_enabled")) {
                value = filterBool(value);
            } else if (def instanceof Long || def instanceof Integer) {
                long v = value instanceof Number ? ((Number) value).longValue() : parseLong(String.valueOf(value), 0);
                long[] lim = INT_LIMITS.get(key);
                if (lim != null) v = Math.max(lim[0], Math.min(lim[1], v));
                value = v;
            } else if (key.equals("storage_cost_per_gb")) {
                double v = value instanceof Number ? ((Number) value).doubleValue() : parseDouble(String.valueOf(value), 0);
                value = Math.max(0.0, Math.min(10000.0, v));
            } else if (key.equals("currency")) {
                String c = String.valueOf(value).replaceAll("[^A-Za-z]", "").toUpperCase(Locale.ROOT);
                if (c.length() > 3) c = c.substring(0, 3);
                value = c.isEmpty() ? "USD" : c;
            }
            if (!Objects.equals(current.get(key), value)) {
                changed.add(key);
                current.put(key, value);
            }
        }
        current.put("updated_at", nowIso());
        Store.get().put("settings", current);
        if (actor != null && !changed.isEmpty()) {
            Audit.log(actor, "admin.settings_update", "settings", "global", obj("changed", changed), null);
        }
        return settings();
    }

    public static long parseLong(String s, long def) {
        try { return (long) Double.parseDouble(s.trim()); } catch (Exception e) { return def; }
    }

    public static double parseDouble(String s, double def) {
        try { return Double.parseDouble(s.trim()); } catch (Exception e) { return def; }
    }

    public static Map<String, Object> meta(String key) { return Store.get().get("meta", key); }

    public static void putMeta(String key, Map<String, Object> data) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("key", key);
        m.putAll(data);
        Store.get().put("meta", m);
    }
}
