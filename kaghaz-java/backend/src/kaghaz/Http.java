package kaghaz;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Request and response objects plus a small multipart/form-data parser. */
public final class Http {
    private Http() {}

    public static final class UploadedFile {
        public String field, filename, contentType;
        public byte[] data;
    }

    public static final class Req {
        public String method, path;
        public Map<String, String> query = new LinkedHashMap<>();
        public Map<String, String> params = new LinkedHashMap<>();
        public Map<String, String> headers = new LinkedHashMap<>();
        public Ctx ctx = new Ctx();
        public byte[] rawBody;
        public Map<String, String> form = new LinkedHashMap<>();
        public Map<String, UploadedFile> files = new LinkedHashMap<>();
        public Map<String, Object> jsonBody;
        public boolean jsonParsed;

        public String q(String key) { return query.getOrDefault(key, ""); }

        public String q(String key, String def) {
            String v = query.get(key);
            return v == null ? def : v;
        }

        public String header(String name) { return headers.getOrDefault(name.toLowerCase(Locale.ROOT), ""); }

        public Map<String, Object> json() {
            if (!jsonParsed) {
                jsonParsed = true;
                if (rawBody == null || rawBody.length == 0 || new String(rawBody, StandardCharsets.UTF_8).trim().isEmpty()) {
                    jsonBody = new LinkedHashMap<>();
                } else {
                    Object parsed = Support.parseJson(new String(rawBody, StandardCharsets.UTF_8));
                    Map<String, Object> m = Support.asMap(parsed);
                    if (m == null) throw new ApiException("Request body must be valid JSON.", 400, "invalid_json");
                    jsonBody = m;
                }
            }
            return jsonBody;
        }
    }

    public static final class Resp {
        public int status = 200;
        public String contentType = "application/json; charset=utf-8";
        public byte[] body = new byte[0];
        public Map<String, String> headers = new LinkedHashMap<>();
        public boolean cacheNoStore = true;

        public static Resp json(Object data) {
            Resp r = new Resp();
            r.body = Support.toJson(data).getBytes(StandardCharsets.UTF_8);
            return r;
        }

        public static Resp json(Object data, int status) {
            Resp r = json(data);
            r.status = status;
            return r;
        }

        public static Resp bytes(byte[] data, String filename, String mime, boolean inline) {
            Resp r = new Resp();
            r.contentType = mime;
            r.body = data;
            String ascii = SimplePdf.ascii(filename).replaceAll("[^A-Za-z0-9._ -]+", "_");
            if (ascii.isEmpty()) ascii = "download";
            String encoded = java.net.URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");
            r.headers.put("Content-Disposition", (inline ? "inline" : "attachment") + "; filename=\"" + ascii + "\"; filename*=UTF-8''" + encoded);
            r.cacheNoStore = true;
            return r;
        }
    }

    public static Map<String, String> parseQuery(String raw) {
        Map<String, String> out = new LinkedHashMap<>();
        if (raw == null || raw.isEmpty()) return out;
        for (String pair : raw.split("&")) {
            if (pair.isEmpty()) continue;
            int i = pair.indexOf('=');
            String k = i >= 0 ? pair.substring(0, i) : pair;
            String v = i >= 0 ? pair.substring(i + 1) : "";
            out.put(urlDecode(k), urlDecode(v));
        }
        return out;
    }

    public static String urlDecode(String s) {
        try { return java.net.URLDecoder.decode(s, StandardCharsets.UTF_8); } catch (Exception e) { return s; }
    }

    /** Parses multipart/form-data into Req.form and Req.files. */
    public static void parseMultipart(Req req, String contentType) {
        String boundary = null;
        for (String part : contentType.split(";")) {
            part = part.trim();
            if (part.toLowerCase(Locale.ROOT).startsWith("boundary=")) {
                boundary = part.substring("boundary=".length());
                if (boundary.startsWith("\"") && boundary.endsWith("\"") && boundary.length() > 1) boundary = boundary.substring(1, boundary.length() - 1);
            }
        }
        if (boundary == null || req.rawBody == null) return;
        byte[] body = req.rawBody;
        byte[] delim = ("--" + boundary).getBytes(StandardCharsets.ISO_8859_1);
        List<int[]> positions = new ArrayList<>();
        int idx = 0;
        while (idx <= body.length - delim.length) {
            int found = indexOf(body, delim, idx);
            if (found < 0) break;
            positions.add(new int[]{found, found + delim.length});
            idx = found + delim.length;
        }
        for (int p = 0; p < positions.size(); p++) {
            int start = positions.get(p)[1];
            int end = p + 1 < positions.size() ? positions.get(p + 1)[0] : body.length;
            if (start + 2 <= body.length && body[start] == '-' && body[start + 1] == '-') break; // closing boundary
            if (start + 2 <= end && body[start] == '\r' && body[start + 1] == '\n') start += 2;
            if (end >= 2 && body[end - 2] == '\r' && body[end - 1] == '\n') end -= 2;
            if (end <= start) continue;
            byte[] part = Arrays.copyOfRange(body, start, end);
            int sep = indexOf(part, "\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1), 0);
            if (sep < 0) continue;
            String head = new String(part, 0, sep, StandardCharsets.UTF_8);
            byte[] content = Arrays.copyOfRange(part, sep + 4, part.length);
            String name = null, filename = null, ctype = "application/octet-stream";
            for (String line : head.split("\r\n")) {
                String lower = line.toLowerCase(Locale.ROOT);
                if (lower.startsWith("content-disposition:")) {
                    name = headerParam(line, "name");
                    filename = headerParam(line, "filename");
                } else if (lower.startsWith("content-type:")) {
                    ctype = line.substring("content-type:".length()).trim();
                }
            }
            if (name == null) continue;
            if (filename != null) {
                UploadedFile f = new UploadedFile();
                f.field = name;
                f.filename = filename;
                f.contentType = ctype;
                f.data = content;
                req.files.put(name, f);
            } else {
                req.form.put(name, new String(content, StandardCharsets.UTF_8));
            }
        }
    }

    private static String headerParam(String line, String key) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?i)" + java.util.regex.Pattern.quote(key) + "=\"([^\"]*)\"").matcher(line);
        if (m.find()) return m.group(1);
        return null;
    }

    private static int indexOf(byte[] hay, byte[] needle, int from) {
        outer:
        for (int i = from; i <= hay.length - needle.length; i++) {
            for (int j = 0; j < needle.length; j++) if (hay[i + j] != needle[j]) continue outer;
            return i;
        }
        return -1;
    }
}
