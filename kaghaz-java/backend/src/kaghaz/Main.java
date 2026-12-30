package kaghaz;

import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Java HTTP server: serves the SPA (HTML/CSS/JS) and the JSON REST API. */
public final class Main {
    private Main() {}

    private static Path publicDir;

    public static void main(String[] args) throws Exception {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : Config.integer("PORT", 3004);
        String portEnv = System.getenv("PORT");
        if (args.length == 0 && portEnv != null && !portEnv.isEmpty()) {
            try { port = Integer.parseInt(portEnv.trim()); } catch (Exception ignored) {}
        }
        Config.load(Paths.get("").toAbsolutePath());
        Config.ensureStorage();
        publicDir = Config.root("public");
        if (!Files.isDirectory(publicDir)) {
            System.err.println("public/ folder not found next to the server. Run from the project root.");
            System.exit(1);
        }
        Seeder.run();

        HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
        server.createContext("/", Main::handle);
        server.setExecutor(Executors.newFixedThreadPool(16));
        server.start();
        System.out.println("Kaghaz DMS (Java) is starting at http://localhost:" + port);
        System.out.println("Data driver: local JSON files in storage/data");
        Runtime.getRuntime().addShutdownHook(new Thread(() -> server.stop(0)));
    }

    private static void handle(HttpExchange ex) {
        try {
            String method = ex.getRequestMethod().toUpperCase(Locale.ROOT);
            URI uri = ex.getRequestURI();
            String rawPath = uri.getRawPath() == null ? "/" : uri.getRawPath();
            String path = normalizePath(rawPath);
            Map<String, String> query = Http.parseQuery(uri.getRawQuery());
            Headers reqHeaders = ex.getRequestHeaders();
            Headers respHeaders = ex.getResponseHeaders();

            if (path.equals("/health")) {
                Map<String, Object> out = new LinkedHashMap<>();
                out.put("status", "ok");
                out.put("app", "kaghaz-dms");
                out.put("version", "1.0.0");
                out.put("data_driver", Store.get().driver());
                out.put("time", Support.nowIso());
                send(ex, 200, "application/json; charset=utf-8", Support.toJson(out).getBytes(StandardCharsets.UTF_8), false);
                return;
            }

            if (path.equals("/api") || path.startsWith("/api/")) {
                Http.Req req = new Http.Req();
                req.method = method;
                req.path = path;
                req.query = query;
                for (Map.Entry<String, List<String>> e : reqHeaders.entrySet()) {
                    if (!e.getValue().isEmpty()) req.headers.put(e.getKey().toLowerCase(Locale.ROOT), e.getValue().get(0));
                }
                req.ctx.ip = ex.getRemoteAddress() == null ? "127.0.0.1" : ex.getRemoteAddress().getAddress().getHostAddress();
                String ua = req.header("user-agent");
                req.ctx.userAgent = ua.isEmpty() ? "unknown" : Support.mbSubstr(ua, 250);
                req.rawBody = ex.getRequestBody().readAllBytes();
                String ctype = req.header("content-type");
                if (ctype.toLowerCase(Locale.ROOT).startsWith("multipart/form-data")) {
                    Http.parseMultipart(req, ctype);
                }
                // Token: Bearer header or cookie
                String auth = req.header("authorization");
                if (auth.toLowerCase(Locale.ROOT).startsWith("bearer ")) req.ctx.token = auth.substring(7).trim();
                if (req.ctx.token == null || req.ctx.token.isEmpty()) {
                    String cookie = req.header("cookie");
                    if (!cookie.isEmpty()) {
                        for (String part : cookie.split(";")) {
                            String p = part.trim();
                            if (p.startsWith(Auth.COOKIE + "=")) { req.ctx.token = p.substring(Auth.COOKIE.length() + 1); break; }
                        }
                    }
                }
                Seeder.run();
                Http.Resp resp = Api.handle(req);
                for (String key : new String[]{"Content-Disposition", "Set-Cookie", "X-Content-Type-Options", "Referrer-Policy"}) {
                    if (resp.headers.containsKey(key)) respHeaders.set(key, resp.headers.get(key));
                }
                send(ex, resp.status, resp.contentType, resp.body, true);
                return;
            }

            if (method.equals("GET") && (path.equals("/about") || path.equals("/about.html") || path.equals("/about.php"))) {
                Path about = publicDir.resolve("about.html");
                if (Files.isRegularFile(about)) {
                    byte[] html = Files.readAllBytes(about);
                    respHeaders.set("X-Content-Type-Options", "nosniff");
                    respHeaders.set("X-Frame-Options", "SAMEORIGIN");
                    respHeaders.set("Content-Security-Policy", "default-src 'self'; img-src 'self' data:; style-src 'self' 'unsafe-inline'; script-src 'self'; font-src 'self' data:; connect-src 'self'; base-uri 'self'; form-action 'self'");
                    respHeaders.set("Cache-Control", "no-store, max-age=0");
                    send(ex, 200, "text/html; charset=utf-8", html, false);
                    return;
                }
            }

            if (method.equals("GET") && (path.startsWith("/assets/") || path.matches("^/pic[0-9]+\\.jpe?g$"))) {
                serveStatic(ex, path);
                return;
            }

            if (method.equals("GET") && path.equals("/favicon.ico")) {
                send(ex, 204, "image/x-icon", new byte[0], false);
                return;
            }

            // Single-page app shell for every other path.
            if (method.equals("GET")) {
                Path index = publicDir.resolve("index.html");
                if (!Files.isRegularFile(index)) {
                    send(ex, 404, "text/plain; charset=utf-8", "index.html not found".getBytes(StandardCharsets.UTF_8), false);
                    return;
                }
                Seeder.run();
                String html = Files.readString(index, StandardCharsets.UTF_8);
                String boot = Support.toJson(bootConfig()).replace("<", "\\u003c").replace(">", "\\u003e").replace("&", "\\u0026");
                String nonce = Base64.getEncoder().encodeToString(Support.hex(12).getBytes(StandardCharsets.UTF_8)).substring(0, 16);
                html = html.replace("__KAGHAZ_BOOT_JSON__", boot).replace("__NONCE__", nonce);
                respHeaders.set("X-Content-Type-Options", "nosniff");
                respHeaders.set("X-Frame-Options", "SAMEORIGIN");
                respHeaders.set("Referrer-Policy", "strict-origin-when-cross-origin");
                respHeaders.set("Permissions-Policy", "camera=(), microphone=(), geolocation=()");
                respHeaders.set("Content-Security-Policy", "default-src 'self'; img-src 'self' data: blob:; style-src 'self' 'unsafe-inline'; script-src 'self' 'nonce-" + nonce + "'; frame-src 'self'; font-src 'self' data:; connect-src 'self'; base-uri 'self'; form-action 'self'");
                respHeaders.set("Cache-Control", "no-store, max-age=0");
                send(ex, 200, "text/html; charset=utf-8", html.getBytes(StandardCharsets.UTF_8), false);
                return;
            }

            send(ex, 405, "application/json; charset=utf-8", Support.toJson(Support.obj("error", Support.obj("code", "method_not_allowed", "message", "Method not allowed."))).getBytes(StandardCharsets.UTF_8), true);
        } catch (Exception e) {
            System.err.println("[server] " + e);
            try {
                send(ex, 500, "application/json; charset=utf-8", Support.toJson(Support.obj("error", Support.obj("code", "server_error", "message", "The server could not complete this request."))).getBytes(StandardCharsets.UTF_8), true);
            } catch (Exception ignored) {}
        }
    }

    private static Map<String, Object> bootConfig() {
        Map<String, Object> settings = Support.settings();
        Map<String, Object> boot = new LinkedHashMap<>();
        boot.put("site_name", settings.get("site_name"));
        boot.put("debug", Config.isDebug());
        boot.put("data_driver", Store.get().driver());
        boot.put("languages", Api.languagesMap());
        List<Object> demo = new ArrayList<>();
        if (Config.isDebug() && Config.bool("SEED_DEMO", true)) {
            Map<String, Boolean> existing = new HashMap<>();
            for (Map<String, Object> u : Store.get().all("users")) existing.put(Support.normalizeEmail(Support.str(u, "email")), true);
            for (Map<String, Object> d : Seeder.DEMO_USERS) {
                if (existing.containsKey(Support.normalizeEmail(Support.str(d, "email")))) demo.add(d);
            }
        }
        List<Object> demoEmails = new ArrayList<>();
        for (Object d : demo) demoEmails.add(Support.asMap(d).get("email"));
        boot.put("demo", demo);
        boot.put("demo_emails", demoEmails);
        boot.put("base", "");
        return boot;
    }

    private static String normalizePath(String raw) {
        String p = Http.urlDecode(raw).replace('\\', '/');
        String[] parts = p.split("/");
        Deque<String> stack = new ArrayDeque<>();
        for (String part : parts) {
            if (part.isEmpty() || part.equals(".")) continue;
            if (part.equals("..")) { if (!stack.isEmpty()) stack.removeLast(); continue; }
            stack.addLast(part);
        }
        if (stack.isEmpty()) return "/";
        return "/" + String.join("/", stack);
    }

    private static void serveStatic(HttpExchange ex, String path) throws IOException {
        Path file = publicDir.resolve(path.substring(1)).normalize();
        if (!file.startsWith(publicDir) || !Files.isRegularFile(file)) {
            send(ex, 404, "text/plain; charset=utf-8", "Not found".getBytes(StandardCharsets.UTF_8), false);
            return;
        }
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        String mime = "application/octet-stream";
        if (name.endsWith(".css")) mime = "text/css; charset=utf-8";
        else if (name.endsWith(".js")) mime = "application/javascript; charset=utf-8";
        else if (name.endsWith(".html")) mime = "text/html; charset=utf-8";
        else if (name.endsWith(".json")) mime = "application/json; charset=utf-8";
        else if (name.endsWith(".png")) mime = "image/png";
        else if (name.endsWith(".jpg") || name.endsWith(".jpeg")) mime = "image/jpeg";
        else if (name.endsWith(".webp")) mime = "image/webp";
        else if (name.endsWith(".svg")) mime = "image/svg+xml";
        else if (name.endsWith(".txt") || name.endsWith(".map")) mime = "text/plain; charset=utf-8";
        byte[] data = Files.readAllBytes(file);
        ex.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        ex.getResponseHeaders().set("Cache-Control", "public, max-age=300");
        send(ex, 200, mime, data, false);
    }

    private static void send(HttpExchange ex, int status, String contentType, byte[] body, boolean noStore) throws IOException {
        Headers h = ex.getResponseHeaders();
        if (contentType != null) h.set("Content-Type", contentType);
        if (noStore) h.set("Cache-Control", "no-store");
        if (ex.getRequestMethod().equalsIgnoreCase("HEAD")) {
            h.set("Content-Length", String.valueOf(body.length));
            ex.sendResponseHeaders(status, -1);
            ex.close();
            return;
        }
        if (body.length == 0) {
            ex.sendResponseHeaders(status, -1);
            ex.close();
            return;
        }
        ex.sendResponseHeaders(status, body.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(body);
        }
    }
}
