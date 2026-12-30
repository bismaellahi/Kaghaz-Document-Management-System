package kaghaz;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

/** REST API router and handlers for auth, profile, folders, categories, notifications and metadata. */
public final class Api {
    private Api() {}

    private interface Handler { Http.Resp handle(Http.Req req, String[] args) throws Exception; }
    private interface SimpleHandler { Http.Resp handle(Http.Req req) throws Exception; }

    private static final List<Object[]> ROUTES = new ArrayList<>();

    private static void route(String method, String pattern, Handler h) {
        ROUTES.add(new Object[]{method, Pattern.compile("^" + pattern + "$"), h});
    }

    private static void route(String method, String pattern, SimpleHandler h) {
        ROUTES.add(new Object[]{method, Pattern.compile("^" + pattern + "$"), (Handler) (req, args) -> h.handle(req)});
    }

    static {
        route("POST", "/auth/register", Api::authRegister);
        route("POST", "/auth/login", Api::authLogin);
        route("POST", "/auth/verify-otp", Api::authVerifyOtp);
        route("POST", "/auth/resend-otp", Api::authResendOtp);
        route("POST", "/auth/forgot-password", Api::authForgotPassword);
        route("POST", "/auth/reset-password", Api::authResetPassword);
        route("GET", "/config", Api::publicConfig);
        route("GET", "/auth/me", Api::me);
        route("POST", "/auth/logout", Api::authLogout);
        route("GET", "/meta", Api::meta);
        route("GET", "/stats/me", Api::myStats);
        route("GET", "/about", Api::aboutData);
        route("PUT", "/profile", Api::updateProfile);
        route("POST", "/profile/password", Api::changePassword);
        route("POST", "/profile/totp/setup", Api::totpSetup);
        route("POST", "/profile/totp/enable", Api::totpEnable);
        route("POST", "/profile/totp/disable", Api::totpDisable);
        route("GET", "/profile/export", Api::exportProfile);
        route("DELETE", "/profile", Api::deleteProfile);
        route("GET", "/folders", Api::listFolders);
        route("POST", "/folders", Api::createFolder);
        route("PUT", "/folders/([A-Za-z0-9_]+)", Api::updateFolder);
        route("DELETE", "/folders/([A-Za-z0-9_]+)", Api::deleteFolder);
        route("POST", "/categories", Api::createCategory);
        route("PUT", "/categories/([A-Za-z0-9_]+)", Api::updateCategory);
        route("DELETE", "/categories/([A-Za-z0-9_]+)", Api::deleteCategory);
        route("GET", "/notifications", Api::listNotifications);
        route("POST", "/notifications/read-all", Api::markAllNotifications);
        route("POST", "/notifications/([A-Za-z0-9_]+)/read", Api::markNotification);

        // Documents
        route("GET", "/documents", ApiDocuments::listDocuments);
        route("POST", "/documents", ApiDocuments::uploadDocument);
        route("GET", "/documents/([A-Za-z0-9_]+)/versions/compare", ApiDocuments::compareVersions);
        route("GET", "/documents/([A-Za-z0-9_]+)/versions/([A-Za-z0-9_]+)/download", ApiDocuments::downloadVersion);
        route("GET", "/documents/([A-Za-z0-9_]+)/versions/([A-Za-z0-9_]+)/preview", ApiDocuments::previewVersion);
        route("POST", "/documents/([A-Za-z0-9_]+)/versions/([A-Za-z0-9_]+)/restore", ApiDocuments::rollbackVersion);
        route("POST", "/documents/([A-Za-z0-9_]+)/versions", ApiDocuments::uploadVersion);
        route("GET", "/documents/([A-Za-z0-9_]+)/download", ApiDocuments::downloadDocument);
        route("GET", "/documents/([A-Za-z0-9_]+)/preview", ApiDocuments::previewDocument);
        route("POST", "/documents/([A-Za-z0-9_]+)/restore", ApiDocuments::restoreDocument);
        route("DELETE", "/documents/([A-Za-z0-9_]+)/force", ApiDocuments::forceDeleteDocument);
        route("POST", "/documents/([A-Za-z0-9_]+)/workflow", ApiDocuments::workflowDocument);
        route("POST", "/documents/([A-Za-z0-9_]+)/comments", ApiDocuments::addComment);
        route("DELETE", "/documents/([A-Za-z0-9_]+)/comments/([A-Za-z0-9_]+)", ApiDocuments::deleteComment);
        route("POST", "/documents/([A-Za-z0-9_]+)/checkout", ApiDocuments::checkoutDocument);
        route("POST", "/documents/([A-Za-z0-9_]+)/checkin", ApiDocuments::checkinDocument);
        route("POST", "/documents/([A-Za-z0-9_]+)/share", ApiDocuments::shareDocument);
        route("DELETE", "/documents/([A-Za-z0-9_]+)/share/([A-Za-z0-9_]+)", ApiDocuments::removeShare);
        route("POST", "/documents/([A-Za-z0-9_]+)/legal-hold", ApiDocuments::legalHoldDocument);
        route("POST", "/documents/([A-Za-z0-9_]+)/esign", ApiDocuments::esignDocument);
        route("GET", "/documents/([A-Za-z0-9_]+)/summary", ApiDocuments::summaryDocument);
        route("POST", "/documents/([A-Za-z0-9_]+)/ask", ApiDocuments::askDocument);
        route("GET", "/documents/([A-Za-z0-9_]+)/activity", ApiDocuments::activityDocument);
        route("GET", "/documents/([A-Za-z0-9_]+)", ApiDocuments::getDocument);
        route("PUT", "/documents/([A-Za-z0-9_]+)", ApiDocuments::updateDocument);
        route("DELETE", "/documents/([A-Za-z0-9_]+)", ApiDocuments::deleteDocument);

        // Admin
        route("GET", "/admin/overview", ApiAdmin::adminOverview);
        route("GET", "/admin/users", ApiAdmin::adminListUsers);
        route("POST", "/admin/users", ApiAdmin::adminCreateUser);
        route("PUT", "/admin/users/([A-Za-z0-9_]+)", ApiAdmin::adminUpdateUser);
        route("DELETE", "/admin/users/([A-Za-z0-9_]+)", ApiAdmin::adminDeleteUser);
        route("GET", "/admin/settings", ApiAdmin::adminGetSettings);
        route("PUT", "/admin/settings", ApiAdmin::adminUpdateSettings);
        route("GET", "/admin/audit/verify", ApiAdmin::adminAuditVerify);
        route("GET", "/admin/audit/export", ApiAdmin::adminAuditExport);
        route("GET", "/admin/audit", ApiAdmin::adminAudit);
        route("GET", "/admin/backups", ApiAdmin::adminBackups);
        route("POST", "/admin/backups", ApiAdmin::adminCreateBackup);
        route("POST", "/admin/backups/restore", ApiAdmin::adminRestoreBackup);
        route("GET", "/admin/backups/([A-Za-z0-9_.-]+)/download", ApiAdmin::adminDownloadBackup);
        route("DELETE", "/admin/backups/([A-Za-z0-9_.-]+)", ApiAdmin::adminDeleteBackup);
        route("GET", "/admin/ediscovery", ApiAdmin::adminEdiscovery);
        route("GET", "/admin/ediscovery/export", ApiAdmin::adminEdiscoveryExport);
    }

    public static Http.Resp handle(Http.Req req) {
        Http.Resp resp;
        try {
            if (req.method.equals("OPTIONS")) {
                resp = new Http.Resp();
                resp.status = 204;
                resp.body = new byte[0];
            } else {
                String path = req.path.startsWith("/api") ? req.path.substring(4) : req.path;
                if (path.isEmpty()) path = "/";
                resp = dispatch(req, path);
            }
        } catch (ApiException e) {
            Map<String, Object> err = new LinkedHashMap<>();
            err.put("code", e.errorCode);
            err.put("message", e.getMessage());
            err.putAll(e.extra);
            resp = Http.Resp.json(Support.obj("error", err), e.status);
        } catch (Exception e) {
            System.err.println("[api] " + e.getClass().getName() + ": " + e.getMessage());
            e.printStackTrace();
            String msg = Config.isDebug() ? e.getMessage() : "The server could not complete this request. Try again.";
            resp = Http.Resp.json(Support.obj("error", Support.obj("code", "server_error", "message", msg)), 500);
        }
        if (req.ctx.setCookie != null) resp.headers.put("Set-Cookie", req.ctx.setCookie);
        resp.headers.put("X-Content-Type-Options", "nosniff");
        resp.headers.put("Referrer-Policy", "strict-origin-when-cross-origin");
        return resp;
    }

    private static Http.Resp dispatch(Http.Req req, String path) throws Exception {
        for (Object[] r : ROUTES) {
            if (!r[0].equals(req.method)) continue;
            Matcher m = ((Pattern) r[1]).matcher(path);
            if (m.matches()) {
                String[] args = new String[m.groupCount()];
                for (int i = 0; i < args.length; i++) args[i] = m.group(i + 1);
                @SuppressWarnings("unchecked")
                Handler h = (Handler) r[2];
                return h.handle(req, args);
            }
        }
        throw new ApiException("API route not found.", 404, "route_not_found");
    }

    // ---- shared helpers ---------------------------------------------------

    static Map<String, Object> requireAdmin(Http.Req req) { return Auth.requireRole(req.ctx, "admin"); }

    static String color(String value, String fallback) {
        return value != null && value.matches("^#[0-9a-fA-F]{6}$") ? value.toLowerCase(Locale.ROOT) : fallback;
    }

    static long countUnread(String userId) {
        long c = 0;
        for (Map<String, Object> n : Store.get().all("notifications")) {
            if (Support.str(n, "user_id").equals(userId) && Support.str(n, "read_at").isEmpty()) c++;
        }
        return c;
    }

    static String safeZipName(String name) {
        String s = SimplePdf.ascii(name).replaceAll("[^A-Za-z0-9._-]+", "_");
        while (s.startsWith(".") || s.startsWith("_")) s = s.substring(1);
        while (s.endsWith(".") || s.endsWith("_")) s = s.substring(0, s.length() - 1);
        return s.isEmpty() ? "file" : s;
    }

    static final List<String> LANGUAGES = List.of("en", "ur", "ar", "zh");

    static Map<String, Object> languagesMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("en", "English");
        m.put("ur", "\u0627\u0631\u062f\u0648");
        m.put("ar", "\u0627\u0644\u0639\u0631\u0628\u064a\u0629");
        m.put("zh", "\u4e2d\u6587");
        return m;
    }

    // ---- handlers ---------------------------------------------------------

    private static Http.Resp publicConfig(Http.Req req) {
        Map<String, Object> settings = Support.settings();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("site_name", settings.get("site_name"));
        out.put("version", "1.0.0");
        out.put("auth", Support.obj("twofa", true));
        out.put("upload", Support.obj("max_file_size_mb", settings.get("max_file_size_mb"), "allowed_extensions", settings.get("allowed_extensions")));
        out.put("data_driver", Store.get().driver());
        out.put("debug", Config.isDebug());
        out.put("languages", languagesMap());
        return Http.Resp.json(out);
    }

    private static Http.Resp authRegister(Http.Req req) {
        Map<String, Object> body = req.json();
        String name = Support.cleanStr(body.get("name"), 80);
        String email = Support.normalizeEmail(Support.str(body, "email"));
        String password = Support.str(body, "password");
        if (name.codePointCount(0, name.length()) < 2) throw new ApiException("Enter your full name.", 422, "invalid_name", Support.obj("field", "name"));
        if (!Support.isEmail(email)) throw new ApiException("Enter a valid email address.", 422, "invalid_email", Support.obj("field", "email"));
        Support.validatePassword(password);
        if (Auth.findUserByEmail(email) != null) throw new ApiException("An account with this email already exists.", 409, "email_taken", Support.obj("field", "email"));
        boolean isFirst = Store.get().all("users").isEmpty();
        Map<String, Object> settings = Support.settings();
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("key", Support.uid("usr"));
        user.put("name", name);
        user.put("email", email);
        user.put("password_hash", Crypto.hashPassword(password));
        user.put("role", isFirst ? "admin" : "user");
        user.put("status", "active");
        user.put("timezone", "UTC");
        user.put("language", "en");
        user.put("twofa_enabled", true);
        user.put("storage_limit_bytes", Support.lng(settings, "default_storage_limit_mb", 102400) * 1024 * 1024);
        user.put("failed_attempts", 0L);
        user.put("locked_until", null);
        user.put("avatar_color", Crypto.avatarColor(email));
        user.put("created_at", Support.nowIso());
        user.put("updated_at", Support.nowIso());
        user.put("last_login_at", null);
        Store.get().put("users", user);
        Audit.log(user, "auth.register", "user", Support.str(user, "key"), Support.obj("email", email, "role", user.get("role")), null, req.ctx.ip, req.ctx.userAgent);
        return Http.Resp.json(Support.obj("message", "Account created. Sign in to continue.", "user", Auth.publicUser(user)), 201);
    }

    private static Http.Resp authLogin(Http.Req req) {
        Map<String, Object> body = req.json();
        String email = Support.normalizeEmail(Support.str(body, "email"));
        String password = Support.str(body, "password");
        if (email.isEmpty() || password.isEmpty()) throw new ApiException("Enter your email and password.", 422, "missing_credentials");
        Map<String, Object> user = Auth.authenticatePassword(req.ctx, email, password);
        if (Auth.needsTwoFactor(user)) {
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("requires_2fa", true);
            out.putAll(Auth.issueLoginChallenge(req.ctx, user));
            return Http.Resp.json(out);
        }
        user.put("last_login_at", Support.nowIso());
        Store.get().put("users", user);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("requires_2fa", false);
        out.put("user", Auth.publicUser(user));
        out.putAll(Auth.completeLogin(req.ctx, user));
        return Http.Resp.json(out);
    }

    private static Http.Resp authVerifyOtp(Http.Req req) {
        Map<String, Object> body = req.json();
        String challenge = Support.str(body, "challenge");
        String otp = Support.str(body, "otp");
        if (challenge.isEmpty() || otp.isEmpty()) throw new ApiException("Enter the 6-digit code.", 422, "otp_required");
        Map<String, Object> user = Auth.verifyLoginOtp(req.ctx, challenge, otp);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("requires_2fa", false);
        out.put("user", Auth.publicUser(user));
        out.putAll(Auth.completeLogin(req.ctx, user));
        return Http.Resp.json(out);
    }

    private static Http.Resp authResendOtp(Http.Req req) {
        return Http.Resp.json(Auth.resendOtp(Support.str(req.json(), "challenge")));
    }

    private static Http.Resp authForgotPassword(Http.Req req) {
        String email = Support.normalizeEmail(Support.str(req.json(), "email"));
        if (!Support.isEmail(email)) throw new ApiException("Enter a valid email address.", 422, "invalid_email", Support.obj("field", "email"));
        return Http.Resp.json(Auth.forgotPassword(email));
    }

    private static Http.Resp authResetPassword(Http.Req req) {
        Map<String, Object> body = req.json();
        Auth.resetPassword(Support.str(body, "email"), Support.str(body, "otp"), Support.str(body, "password"));
        return Http.Resp.json(Support.obj("message", "Password changed. You can sign in with the new password now."));
    }

    private static Http.Resp authLogout(Http.Req req) {
        Auth.logout(req.ctx);
        return Http.Resp.json(Support.obj("message", "Signed out."));
    }

    private static Http.Resp me(Http.Req req) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        Map<String, Object> settings = Support.settings();
        long limit = DocumentService.storageLimitFor(user);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("user", Auth.publicUser(user));
        out.put("storage", Support.obj("used", DocumentService.storageUsed(Support.str(user, "key")), "limit", limit));
        out.put("unread", countUnread(Support.str(user, "key")));
        out.put("settings", Support.obj(
            "site_name", settings.get("site_name"),
            "force_2fa", settings.get("force_2fa"),
            "currency", settings.get("currency"),
            "storage_cost_per_gb", settings.get("storage_cost_per_gb"),
            "session_idle_minutes", settings.get("session_idle_minutes"),
            "allowed_extensions", settings.get("allowed_extensions"),
            "max_file_size_mb", settings.get("max_file_size_mb")));
        Map<String, Object> server = new LinkedHashMap<>();
        server.put("data_driver", Store.get().driver());
        server.put("deta_configured", !Config.get("DETA_PROJECT_KEY", "").isEmpty() && !Config.get("DETA_PROJECT_ID", "").isEmpty());
        server.put("debug", Config.isDebug());
        server.put("engines", Ocr.engineStatus());
        server.put("php_version", "Java " + System.getProperty("java.version"));
        out.put("server", server);
        return Http.Resp.json(out);
    }

    private static Http.Resp meta(Http.Req req) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        Map<String, Object> settings = Support.settings();
        Store store = Store.get();
        List<Map<String, Object>> shares = store.all("shares");
        List<Map<String, Object>> visible = new ArrayList<>();
        for (Map<String, Object> doc : store.all("documents")) {
            if (Support.str(doc, "deleted_at").isEmpty() && Support.boolVal(DocumentService.permissions(user, doc, shares), "can_view")) visible.add(doc);
        }
        List<Map<String, Object>> catOut = new ArrayList<>();
        for (Map<String, Object> cat : store.all("categories")) {
            long count = visible.stream().filter(d -> Support.str(cat, "key").equals(Support.str(d, "category_id"))).count();
            Map<String, Object> c = new LinkedHashMap<>();
            c.put("id", cat.get("key"));
            c.put("name", cat.get("name"));
            c.put("color", cat.get("color"));
            c.put("description", Support.str(cat, "description"));
            c.put("retention_months", Support.lng(cat, "retention_months", 0));
            c.put("document_count", count);
            catOut.add(c);
        }
        catOut.sort((a, b) -> Support.str(a, "name").compareToIgnoreCase(Support.str(b, "name")));

        List<Map<String, Object>> folderOut = new ArrayList<>();
        for (Map<String, Object> folder : store.all("folders")) {
            String scope = Support.str(folder, "scope");
            if (scope.isEmpty()) scope = "personal";
            if (!scope.equals("global") && !Support.str(folder, "owner_id").equals(Support.str(user, "key"))) continue;
            long count = visible.stream().filter(d -> Support.str(folder, "key").equals(Support.str(d, "folder_id"))).count();
            Map<String, Object> f = new LinkedHashMap<>();
            f.put("id", folder.get("key"));
            f.put("name", folder.get("name"));
            f.put("color", folder.containsKey("color") ? folder.get("color") : "#0f5132");
            f.put("scope", scope);
            f.put("owner_id", folder.get("owner_id"));
            f.put("document_count", count);
            f.put("created_at", folder.get("created_at"));
            folderOut.add(f);
        }
        folderOut.sort((a, b) -> {
            int ga = "global".equals(Support.str(a, "scope")) ? 0 : 1, gb = "global".equals(Support.str(b, "scope")) ? 0 : 1;
            if (ga != gb) return Integer.compare(ga, gb);
            return Support.str(a, "name").toLowerCase(Locale.ROOT).compareTo(Support.str(b, "name").toLowerCase(Locale.ROOT));
        });

        List<Map<String, Object>> people = new ArrayList<>();
        for (Map<String, Object> other : store.all("users")) {
            if (!"active".equals(Support.str(other, "status"))) continue;
            Map<String, Object> p = new LinkedHashMap<>();
            p.put("id", other.get("key"));
            p.put("name", other.get("name"));
            p.put("email", other.get("email"));
            p.put("avatar_color", Support.str(other, "avatar_color").isEmpty() ? Crypto.avatarColor(Support.str(other, "email")) : other.get("avatar_color"));
            people.add(p);
        }
        people.sort((a, b) -> Support.str(a, "name").compareToIgnoreCase(Support.str(b, "name")));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("categories", catOut);
        out.put("folders", folderOut);
        out.put("people", people);
        out.put("storage", Support.obj("used", DocumentService.storageUsed(Support.str(user, "key")), "limit", DocumentService.storageLimitFor(user)));
        out.put("unread", countUnread(Support.str(user, "key")));
        out.put("allowed_extensions", settings.get("allowed_extensions"));
        out.put("max_file_size_mb", settings.get("max_file_size_mb"));
        out.put("engines", Ocr.engineStatus());
        out.put("data_driver", store.driver());
        out.put("roles", List.of("admin", "staff", "user"));
        return Http.Resp.json(out);
    }

    private static Http.Resp myStats(Http.Req req) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        String userId = Support.str(user, "key");
        List<Map<String, Object>> shares = Store.get().all("shares");
        long mine = 0, shared = 0, inReview = 0, archived = 0, trash = 0;
        Map<String, Object> byStatus = new LinkedHashMap<>();
        for (String s : new String[]{"draft", "review", "approved", "published", "rejected"}) byStatus.put(s, 0L);
        Map<String, Long> byDay = new LinkedHashMap<>();
        long nowMs = System.currentTimeMillis();
        for (int i = 13; i >= 0; i--) byDay.put(Support.utcDate(nowMs - i * 86400000L), 0L);
        for (Map<String, Object> doc : Store.get().all("documents")) {
            boolean isOwner = Support.str(doc, "owner_id").equals(userId);
            if (isOwner) {
                if (!Support.str(doc, "deleted_at").isEmpty()) { trash++; continue; }
                if (!Support.str(doc, "archived_at").isEmpty()) archived++; else mine++;
                String status = Support.str(doc, "status");
                if (status.isEmpty()) status = "draft";
                byStatus.put(status, Support.lng(byStatus, status, 0) + 1);
                if (status.equals("review")) inReview++;
                String day = Support.str(doc, "created_at");
                if (day.length() >= 10) day = day.substring(0, 10);
                if (byDay.containsKey(day)) byDay.put(day, byDay.get(day) + 1);
            }
            if (Support.str(doc, "deleted_at").isEmpty() && !isOwner && DocumentService.sharedPermission(Support.str(doc, "key"), userId, shares) != null) shared++;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("mine", mine);
        out.put("shared", shared);
        out.put("in_review", inReview);
        out.put("archived", archived);
        out.put("trash", trash);
        out.put("storage_used", DocumentService.storageUsed(userId));
        out.put("storage_limit", DocumentService.storageLimitFor(user));
        out.put("uploads_by_day", Support.obj("labels", new ArrayList<>(byDay.keySet()), "values", new ArrayList<Object>(byDay.values())));
        out.put("by_status", byStatus);
        return Http.Resp.json(out);
    }

    // ---- About data (used by the SPA "About & Team" page and about.html) ----

    public static Map<String, Object> aboutDataMap() {
        Map<String, Object> settings = Support.settings();
        String siteName = Support.str(settings, "site_name");
        if (siteName.isEmpty()) siteName = "Kaghaz DMS";
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("project", Support.obj("name", siteName, "version", "1.0.0", "data_driver", Store.get().driver()));
        data.put("hero", Support.obj("title", "About & Team", "subtitle", siteName + " is a secure, practical document management workspace built by Software Engineering students as their Software Construction and Development course project."));
        data.put("stats", List.of(
            Support.obj("value", 4L, "label", "team members"),
            Support.obj("value", 4L, "label", "languages"),
            Support.obj("value", 3L, "label", "user roles"),
            Support.obj("value", 2L, "label", "sign-in steps")));
        data.put("features", List.of(
            Support.obj("title", "Encrypted files", "text", "Every uploaded version is encrypted with AES-256-GCM before it is saved.", "icon", "shield"),
            Support.obj("title", "Version history", "text", "Compare the text of two versions and roll back without losing anything.", "icon", "history"),
            Support.obj("title", "Search", "text", "Find documents by title, tags, owner or the text inside them.", "icon", "search"),
            Support.obj("title", "Sharing and comments", "text", "Give view or edit access and discuss a document in one place.", "icon", "users"),
            Support.obj("title", "Two-step sign-in", "text", "An email code or an authenticator app protects each account.", "icon", "key"),
            Support.obj("title", "Audit trail", "text", "Actions are recorded in a hash-chained log that can be verified.", "icon", "file")));
        data.put("workflow", List.of(
            Support.obj("title", "Draft", "text", "The owner uploads and prepares the document."),
            Support.obj("title", "Review", "text", "Staff approve it, or return it with a note."),
            Support.obj("title", "Approved", "text", "It can now be signed electronically."),
            Support.obj("title", "Published", "text", "The final version is ready to use.")));
        data.put("mission", Support.obj("title", "Our mission",
            "lede", "We built " + siteName + " to make document handling clear, safe, and useful for a real academic workspace.",
            "goals", List.of(
                Support.obj("title", "Secure", "text", "Protect every document with approvals, versions, and audit trails.", "icon", "shield", "tone", "blue"),
                Support.obj("title", "Organize", "text", "Keep files, folders, and records easy to find and manage.", "icon", "folder", "tone", "plum"),
                Support.obj("title", "Collaborate", "text", "Give students and staff one clear place to share work.", "icon", "users", "tone", "teal"))));
        data.put("instructor", Support.obj("name", "Madina Ali", "role", "Course instructor", "color", "#4f46e5", "photo", "", "department", "Software Engineering", "course", "Software Construction and Development", "semester", "5", "academic_year", "2026"));
        data.put("team", List.of(
            Support.obj("name", "Anas Khan", "roll", "24BSSW040", "role", "Team Leader", "color", "#059669", "photo", "pic1.jpeg"),
            Support.obj("name", "Hiba Afzal", "roll", "24BSSW084", "role", "Co-Leader", "color", "#d97706", "photo", "pic9.jpeg"),
            Support.obj("name", "Bisma Ellahi", "roll", "24BSSW058", "role", "UI/UX Designer", "color", "#7c3aed", "photo", "pic10.jpeg"),
            Support.obj("name", "Taha Ahmad Sidique", "roll", "24BSSW076", "role", "Planner", "color", "#4f46e5", "photo", "pic3.jpeg")));
        data.put("stack", List.of("Java 21", "HTML, CSS & Vanilla JavaScript", "Chart.js", "AES-256-GCM encryption", "JSON REST API", "Local JSON storage"));
        data.put("message", Support.obj("title", "Our message", "body", "Good systems make good work easier. " + siteName + " brings documents, approvals, and history together so a student workspace can feel as dependable as a professional one."));
        return data;
    }

    private static Http.Resp aboutData(Http.Req req) {
        return Http.Resp.json(aboutDataMap());
    }

    // ---- Profile ----------------------------------------------------------

    public static boolean validTimezone(String tz) {
        if (tz == null || tz.isEmpty()) return false;
        return java.time.ZoneId.getAvailableZoneIds().contains(tz) || tz.equals("UTC");
    }

    private static Http.Resp updateProfile(Http.Req req) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        Map<String, Object> body = req.json();
        Map<String, Object> settings = Support.settings();
        List<String> changed = new ArrayList<>();
        if (body.containsKey("name")) {
            String name = Support.cleanStr(body.get("name"), 80);
            if (name.codePointCount(0, name.length()) < 2) throw new ApiException("Enter your full name.", 422, "invalid_name", Support.obj("field", "name"));
            if (!name.equals(Support.str(user, "name"))) { user.put("name", name); changed.add("name"); }
        }
        if (body.containsKey("timezone")) {
            String tz = Support.str(body, "timezone").trim();
            if (!validTimezone(tz)) throw new ApiException("Choose a valid timezone.", 422, "invalid_timezone", Support.obj("field", "timezone"));
            String cur = Support.str(user, "timezone");
            if (cur.isEmpty()) cur = "UTC";
            if (!tz.equals(cur)) { user.put("timezone", tz); changed.add("timezone"); }
        }
        if (body.containsKey("language")) {
            String lang = Support.str(body, "language");
            if (!LANGUAGES.contains(lang)) throw new ApiException("Choose a supported language.", 422, "invalid_language", Support.obj("field", "language"));
            String cur = Support.str(user, "language");
            if (cur.isEmpty()) cur = "en";
            if (!lang.equals(cur)) { user.put("language", lang); changed.add("language"); }
        }
        if (body.containsKey("twofa_enabled")) {
            boolean wanted = Support.filterBool(body.get("twofa_enabled"));
            if (!wanted && Support.boolVal(settings, "force_2fa")) throw new ApiException("Two-factor authentication is required by your administrator.", 422, "twofa_required");
            boolean cur = !user.containsKey("twofa_enabled") || Support.boolVal(user, "twofa_enabled");
            if (wanted != cur) { user.put("twofa_enabled", wanted); changed.add("twofa_enabled"); }
        }
        if (!changed.isEmpty()) {
            user.put("updated_at", Support.nowIso());
            Store.get().put("users", user);
            Audit.log(user, "profile.update", "user", Support.str(user, "key"), Support.obj("changed", changed), null, req.ctx.ip, req.ctx.userAgent);
        }
        return Http.Resp.json(Support.obj("message", "Profile saved.", "user", Auth.publicUser(user)));
    }

    private static Http.Resp changePassword(Http.Req req) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        Map<String, Object> body = req.json();
        String current = Support.str(body, "current_password");
        String next = Support.str(body, "new_password");
        if (!Crypto.verifyPassword(current, Support.str(user, "password_hash"))) {
            throw new ApiException("Your current password is not correct.", 422, "wrong_password", Support.obj("field", "current_password"));
        }
        Support.validatePassword(next);
        if (current.equals(next)) throw new ApiException("Choose a password that is different from the current one.", 422, "same_password", Support.obj("field", "new_password"));
        user.put("password_hash", Crypto.hashPassword(next));
        user.put("updated_at", Support.nowIso());
        Store.get().put("users", user);
        Auth.revokeSessions(Support.str(user, "key"), Auth.currentSessionJti(req.ctx));
        Audit.log(user, "auth.password_change", "user", Support.str(user, "key"), Support.obj("other_sessions_revoked", true), null, req.ctx.ip, req.ctx.userAgent);
        return Http.Resp.json(Support.obj("message", "Password changed. Other sessions were signed out."));
    }

    private static Http.Resp totpSetup(Http.Req req) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        Map<String, Object> body = req.json();
        if (!Crypto.verifyPassword(Support.str(body, "password"), Support.str(user, "password_hash"))) {
            throw new ApiException("Your password is not correct.", 422, "wrong_password", Support.obj("field", "password"));
        }
        if (!Support.str(user, "totp_secret").isEmpty()) throw new ApiException("An authenticator app is already set up.", 409, "totp_exists");
        String secret = Totp.generateSecret();
        user.put("totp_pending", Base64.getEncoder().encodeToString(Crypto.encrypt(secret.getBytes(StandardCharsets.UTF_8))));
        user.put("totp_pending_at", Support.nowSec());
        Store.get().put("users", user);
        return Http.Resp.json(Support.obj("secret", secret, "uri", Totp.uri(secret, Support.str(user, "email"), Support.str(Support.settings(), "site_name"))));
    }

    private static Http.Resp totpEnable(Http.Req req) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        Map<String, Object> body = req.json();
        Auth.assertNotLocked(user);
        if (Support.str(user, "totp_pending").isEmpty() || Support.nowSec() - Support.lng(user, "totp_pending_at", 0) > 600) {
            throw new ApiException("Setup expired. Start again.", 422, "totp_setup_expired");
        }
        String secret = new String(Crypto.decrypt(Base64.getDecoder().decode(Support.str(user, "totp_pending"))), StandardCharsets.UTF_8);
        Long step = Totp.verify(secret, Support.str(body, "code").replaceAll("\\D", ""), 0);
        if (step == null) {
            Auth.registerCodeFailure(user);
            throw new ApiException("That code is not correct. Check the app and the time on your phone.", 422, "invalid_otp");
        }
        Map<String, Object> codes = Auth.newBackupCodes();
        user.put("totp_secret", user.get("totp_pending"));
        user.put("totp_last_step", step);
        user.put("backup_codes", codes.get("hashes"));
        user.put("otp_failed", 0L);
        user.remove("totp_pending");
        user.remove("totp_pending_at");
        user.put("updated_at", Support.nowIso());
        Store.get().put("users", user);
        Auth.revokeSessions(Support.str(user, "key"), Auth.currentSessionJti(req.ctx));
        Audit.log(user, "auth.totp_enabled", "user", Support.str(user, "key"), new LinkedHashMap<>(), null, req.ctx.ip, req.ctx.userAgent);
        return Http.Resp.json(Support.obj("message", "Authenticator app enabled.", "backup_codes", codes.get("plain")));
    }

    private static Http.Resp totpDisable(Http.Req req) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        Map<String, Object> body = req.json();
        Auth.assertNotLocked(user);
        if (Support.str(user, "totp_secret").isEmpty()) throw new ApiException("No authenticator app is set up.", 422, "totp_missing");
        if (!Crypto.verifyPassword(Support.str(body, "password"), Support.str(user, "password_hash"))) {
            throw new ApiException("Your password is not correct.", 422, "wrong_password", Support.obj("field", "password"));
        }
        if (!Auth.consumeSecondFactor(user, Support.str(body, "code"))) {
            Auth.registerCodeFailure(user);
            throw new ApiException("That code is not correct.", 422, "invalid_otp");
        }
        user.remove("totp_secret");
        user.remove("totp_last_step");
        user.remove("backup_codes");
        user.put("updated_at", Support.nowIso());
        Store.get().put("users", user);
        Audit.log(user, "auth.totp_disabled", "user", Support.str(user, "key"), new LinkedHashMap<>(), null, req.ctx.ip, req.ctx.userAgent);
        return Http.Resp.json(Support.obj("message", "Authenticator app removed. Email codes are used again."));
    }

    static byte[] zipBytes(Map<String, byte[]> entries) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (java.util.zip.ZipOutputStream zos = new java.util.zip.ZipOutputStream(bos)) {
            for (Map.Entry<String, byte[]> e : entries.entrySet()) {
                zos.putNextEntry(new java.util.zip.ZipEntry(e.getKey()));
                zos.write(e.getValue());
                zos.closeEntry();
            }
        }
        return bos.toByteArray();
    }

    private static Http.Resp exportProfile(Http.Req req) throws Exception {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        String userId = Support.str(user, "key");
        Audit.log(user, "profile.export", "user", userId, Support.obj("format", "zip"), null, req.ctx.ip, req.ctx.userAgent);
        Store store = Store.get();
        List<Map<String, Object>> docs = new ArrayList<>();
        for (Map<String, Object> d : store.all("documents")) if (Support.str(d, "owner_id").equals(userId)) docs.add(d);
        Set<String> docIds = new HashSet<>();
        for (Map<String, Object> d : docs) docIds.add(Support.str(d, "key"));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("exported_at", Support.nowIso());
        data.put("format", "Kaghaz DMS personal data export");
        data.put("profile", Auth.publicUser(user));
        List<Object> presented = new ArrayList<>();
        for (Map<String, Object> d : docs) presented.add(ApiDocuments.presentDoc(d, user, true, null));
        data.put("documents", presented);
        List<Map<String, Object>> versions = new ArrayList<>();
        for (Map<String, Object> v : store.all("versions")) if (docIds.contains(Support.str(v, "document_id"))) versions.add(v);
        data.put("versions", versions);
        List<Map<String, Object>> sharesGiven = new ArrayList<>(), sharesReceived = new ArrayList<>(), comments = new ArrayList<>(), notifications = new ArrayList<>(), activity = new ArrayList<>();
        for (Map<String, Object> s : store.all("shares")) {
            if (Support.str(s, "owner_id").equals(userId)) sharesGiven.add(s);
            if (Support.str(s, "shared_with").equals(userId)) sharesReceived.add(s);
        }
        for (Map<String, Object> c : store.all("comments")) if (Support.str(c, "user_id").equals(userId)) comments.add(c);
        for (Map<String, Object> n : store.all("notifications")) if (Support.str(n, "user_id").equals(userId)) notifications.add(n);
        for (Map<String, Object> l : store.all("audit_logs")) if (Support.str(l, "actor_id").equals(userId)) activity.add(l);
        data.put("shares_given", sharesGiven);
        data.put("shares_received", sharesReceived);
        data.put("comments", comments);
        data.put("notifications", notifications);
        data.put("activity", activity);

        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("data.json", Support.toPretty(data).getBytes(StandardCharsets.UTF_8));
        for (Map<String, Object> doc : docs) {
            Map<String, Object> version = store.get("versions", Support.str(doc, "current_version_id"));
            if (version == null) continue;
            Path path = DocumentService.blobPath(Support.str(version, "stored_name"));
            if (!Files.isRegularFile(path)) continue;
            try {
                byte[] plain = Crypto.decrypt(Files.readAllBytes(path));
                entries.put("files/" + Support.str(doc, "key") + "_v" + Support.lng(version, "version_no", 1) + "_" + safeZipName(Support.str(version, "original_name")), plain);
            } catch (Exception ignored) {}
        }
        entries.put("README.txt", ("This archive contains your Kaghaz DMS profile, document metadata, and current document files.\nExported at: " + Support.nowIso() + "\n").getBytes(StandardCharsets.UTF_8));
        byte[] zip = zipBytes(entries);
        String stamp = Support.utcDate(System.currentTimeMillis()).replace("-", "");
        return Http.Resp.bytes(zip, "kaghaz-data-export-" + stamp + ".zip", "application/zip", false);
    }

    private static Http.Resp deleteProfile(Http.Req req) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        Map<String, Object> body = req.json();
        String password = Support.str(body, "password");
        if (!Crypto.verifyPassword(password, Support.str(user, "password_hash"))) {
            throw new ApiException("Enter your current password to delete your account.", 422, "wrong_password", Support.obj("field", "password"));
        }
        Store store = Store.get();
        String userId = Support.str(user, "key");
        long activeAdmins = store.all("users").stream().filter(u -> "admin".equals(Support.str(u, "role")) && "active".equals(Support.str(u, "status"))).count();
        if ("admin".equals(Support.str(user, "role")) && activeAdmins <= 1) {
            throw new ApiException("You are the last active admin. Add another admin before deleting your account.", 422, "last_admin");
        }
        List<Map<String, Object>> owned = new ArrayList<>();
        for (Map<String, Object> d : store.all("documents")) if (Support.str(d, "owner_id").equals(userId)) owned.add(d);
        for (Map<String, Object> doc : owned) if (Support.boolVal(doc, "legal_hold")) {
            throw new ApiException("You own documents under legal hold. Ask an administrator to release the hold before deleting your account.", 409, "legal_hold");
        }
        for (Map<String, Object> doc : owned) DocumentService.purgeDocument(doc, user, false, "profile.delete_document", "right_to_be_forgotten", req.ctx.ip, req.ctx.userAgent);
        for (Map<String, Object> s : store.all("shares")) if (Support.str(s, "shared_with").equals(userId)) store.delete("shares", Support.str(s, "key"));
        for (Map<String, Object> c : store.all("comments")) if (Support.str(c, "user_id").equals(userId)) store.delete("comments", Support.str(c, "key"));
        for (Map<String, Object> n : store.all("notifications")) if (Support.str(n, "user_id").equals(userId)) store.delete("notifications", Support.str(n, "key"));
        for (Map<String, Object> s : store.all("sessions")) if (Support.str(s, "user_id").equals(userId)) store.delete("sessions", Support.str(s, "key"));
        for (Map<String, Object> o : store.all("otp_codes")) if (Support.str(o, "user_id").equals(userId)) store.delete("otp_codes", Support.str(o, "key"));
        for (Map<String, Object> f : store.all("folders")) {
            String scope = Support.str(f, "scope");
            if ((scope.isEmpty() || scope.equals("personal")) && Support.str(f, "owner_id").equals(userId)) store.delete("folders", Support.str(f, "key"));
        }
        Audit.log(user, "profile.delete", "user", userId, Support.obj("email", Support.str(user, "email"), "documents_deleted", (long) owned.size()), null, req.ctx.ip, req.ctx.userAgent);
        store.delete("users", userId);
        Auth.clearCookie(req.ctx);
        return Http.Resp.json(Support.obj("message", "Your account and personal documents were deleted."));
    }

    // ---- Folders ----------------------------------------------------------

    static Map<String, Object> presentFolder(Map<String, Object> folder) {
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("id", folder.get("key"));
        f.put("name", folder.get("name"));
        f.put("color", folder.containsKey("color") ? folder.get("color") : "#0f5132");
        String scope = Support.str(folder, "scope");
        f.put("scope", scope.isEmpty() ? "personal" : scope);
        f.put("owner_id", folder.get("owner_id"));
        f.put("created_at", folder.get("created_at"));
        return f;
    }

    private static Http.Resp listFolders(Http.Req req) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        Store store = Store.get();
        List<Map<String, Object>> shares = store.all("shares");
        List<Map<String, Object>> docs = store.all("documents");
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> folder : store.all("folders")) {
            String scope = Support.str(folder, "scope");
            if (scope.isEmpty()) scope = "personal";
            if (scope.equals("personal") && !Support.str(folder, "owner_id").equals(Support.str(user, "key"))) continue;
            long count = 0;
            for (Map<String, Object> doc : docs) {
                if (Support.str(folder, "key").equals(Support.str(doc, "folder_id")) && Support.str(doc, "deleted_at").isEmpty()
                    && Support.boolVal(DocumentService.permissions(user, doc, shares), "can_view")) count++;
            }
            Map<String, Object> f = presentFolder(folder);
            f.put("document_count", count);
            out.add(f);
        }
        out.sort((a, b) -> {
            int ga = "global".equals(Support.str(a, "scope")) ? 0 : 1, gb = "global".equals(Support.str(b, "scope")) ? 0 : 1;
            if (ga != gb) return Integer.compare(ga, gb);
            return Support.str(a, "name").toLowerCase(Locale.ROOT).compareTo(Support.str(b, "name").toLowerCase(Locale.ROOT));
        });
        return Http.Resp.json(Support.obj("items", out));
    }

    private static Http.Resp createFolder(Http.Req req) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        Map<String, Object> body = req.json();
        String name = Support.cleanStr(body.get("name"), 60);
        if (name.codePointCount(0, name.length()) < 2) throw new ApiException("Enter a folder name (at least 2 characters).", 422, "invalid_name", Support.obj("field", "name"));
        String scope = "global".equals(Support.str(body, "scope")) ? "global" : "personal";
        if (scope.equals("global") && !"admin".equals(Support.str(user, "role"))) throw new ApiException("Only admins can create shared folders.", 403, "forbidden");
        for (Map<String, Object> folder : Store.get().all("folders")) {
            String fs = Support.str(folder, "scope");
            if (fs.isEmpty()) fs = "personal";
            if (fs.equals(scope) && Support.str(folder, "owner_id").equals(scope.equals("personal") ? Support.str(user, "key") : "")
                && Support.str(folder, "name").equalsIgnoreCase(name)) {
                throw new ApiException("A folder with this name already exists.", 409, "folder_exists", Support.obj("field", "name"));
            }
        }
        Map<String, Object> folder = new LinkedHashMap<>();
        folder.put("key", Support.uid("fld"));
        folder.put("name", name);
        folder.put("color", color(Support.str(body, "color"), "#0f5132"));
        folder.put("scope", scope);
        folder.put("owner_id", scope.equals("global") ? null : Support.str(user, "key"));
        folder.put("created_by", Support.str(user, "key"));
        folder.put("created_at", Support.nowIso());
        folder.put("updated_at", Support.nowIso());
        Store.get().put("folders", folder);
        Audit.log(user, "folder.create", "folder", Support.str(folder, "key"), Support.obj("name", name, "scope", scope), null, req.ctx.ip, req.ctx.userAgent);
        return Http.Resp.json(Support.obj("message", "Folder created.", "folder", presentFolder(folder)), 201);
    }

    private static Http.Resp updateFolder(Http.Req req, String[] args) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        String id = args[0];
        Map<String, Object> folder = Store.get().get("folders", id);
        if (folder == null) throw new ApiException("Folder not found.", 404, "not_found");
        String scope = Support.str(folder, "scope");
        if (scope.isEmpty()) scope = "personal";
        if (scope.equals("global") && !"admin".equals(Support.str(user, "role"))) throw new ApiException("Only admins can edit shared folders.", 403, "forbidden");
        if (scope.equals("personal") && !Support.str(folder, "owner_id").equals(Support.str(user, "key")) && !"admin".equals(Support.str(user, "role"))) {
            throw new ApiException("Folder not found.", 404, "not_found");
        }
        Map<String, Object> body = req.json();
        String name = Support.cleanStr(body.containsKey("name") ? body.get("name") : folder.get("name"), 60);
        if (name.codePointCount(0, name.length()) < 2) throw new ApiException("Enter a folder name (at least 2 characters).", 422, "invalid_name", Support.obj("field", "name"));
        for (Map<String, Object> other : Store.get().all("folders")) {
            String os = Support.str(other, "scope");
            if (os.isEmpty()) os = "personal";
            if (!Support.str(other, "key").equals(id) && os.equals(scope) && Support.str(other, "owner_id").equals(Support.str(folder, "owner_id"))
                && Support.str(other, "name").equalsIgnoreCase(name)) {
                throw new ApiException("A folder with this name already exists.", 409, "folder_exists", Support.obj("field", "name"));
            }
        }
        folder.put("name", name);
        if (body.containsKey("color")) folder.put("color", color(Support.str(body, "color"), Support.str(folder, "color").isEmpty() ? "#0f5132" : Support.str(folder, "color")));
        folder.put("updated_at", Support.nowIso());
        Store.get().put("folders", folder);
        Audit.log(user, "folder.update", "folder", id, Support.obj("name", name), null, req.ctx.ip, req.ctx.userAgent);
        return Http.Resp.json(Support.obj("message", "Folder updated.", "folder", presentFolder(folder)));
    }

    private static Http.Resp deleteFolder(Http.Req req, String[] args) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        String id = args[0];
        Store store = Store.get();
        Map<String, Object> folder = store.get("folders", id);
        if (folder == null) throw new ApiException("Folder not found.", 404, "not_found");
        String scope = Support.str(folder, "scope");
        if (scope.isEmpty()) scope = "personal";
        if (scope.equals("global") && !"admin".equals(Support.str(user, "role"))) throw new ApiException("Only admins can delete shared folders.", 403, "forbidden");
        if (scope.equals("personal") && !Support.str(folder, "owner_id").equals(Support.str(user, "key")) && !"admin".equals(Support.str(user, "role"))) {
            throw new ApiException("Folder not found.", 404, "not_found");
        }
        long moved = 0;
        for (Map<String, Object> doc : store.all("documents")) {
            if (id.equals(Support.str(doc, "folder_id"))) { doc.put("folder_id", null); store.put("documents", doc); moved++; }
        }
        store.delete("folders", id);
        Audit.log(user, "folder.delete", "folder", id, Support.obj("name", Support.str(folder, "name"), "documents_unfiled", moved), null, req.ctx.ip, req.ctx.userAgent);
        return Http.Resp.json(Support.obj("message", moved > 0 ? "Folder deleted. " + moved + " document(s) were moved to No folder." : "Folder deleted."));
    }

    // ---- Categories (admin) -----------------------------------------------

    private static Http.Resp createCategory(Http.Req req) {
        Map<String, Object> admin = requireAdmin(req);
        Map<String, Object> body = req.json();
        String name = Support.cleanStr(body.get("name"), 60);
        if (name.codePointCount(0, name.length()) < 2) throw new ApiException("Enter a category name (at least 2 characters).", 422, "invalid_name", Support.obj("field", "name"));
        for (Map<String, Object> cat : Store.get().all("categories")) {
            if (Support.str(cat, "name").equalsIgnoreCase(name)) throw new ApiException("A category with this name already exists.", 409, "category_exists", Support.obj("field", "name"));
        }
        long months = Math.max(0, Math.min(1200, Support.lng(body, "retention_months", 0)));
        Map<String, Object> cat = new LinkedHashMap<>();
        cat.put("key", Support.uid("cat"));
        cat.put("name", name);
        cat.put("color", color(Support.str(body, "color"), "#0f5132"));
        cat.put("description", Support.cleanStr(body.get("description"), 240));
        cat.put("retention_months", months);
        cat.put("created_at", Support.nowIso());
        cat.put("updated_at", Support.nowIso());
        Store.get().put("categories", cat);
        Audit.log(admin, "admin.category_create", "category", Support.str(cat, "key"), Support.obj("name", name, "retention_months", months), null, req.ctx.ip, req.ctx.userAgent);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", cat.get("key"));
        out.putAll(cat);
        return Http.Resp.json(Support.obj("message", "Category created.", "category", out), 201);
    }

    private static Http.Resp updateCategory(Http.Req req, String[] args) {
        Map<String, Object> admin = requireAdmin(req);
        String id = args[0];
        Store store = Store.get();
        Map<String, Object> cat = store.get("categories", id);
        if (cat == null) throw new ApiException("Category not found.", 404, "not_found");
        Map<String, Object> body = req.json();
        String name = Support.cleanStr(body.containsKey("name") ? body.get("name") : cat.get("name"), 60);
        if (name.codePointCount(0, name.length()) < 2) throw new ApiException("Enter a category name (at least 2 characters).", 422, "invalid_name", Support.obj("field", "name"));
        for (Map<String, Object> other : store.all("categories")) {
            if (!Support.str(other, "key").equals(id) && Support.str(other, "name").equalsIgnoreCase(name)) {
                throw new ApiException("A category with this name already exists.", 409, "category_exists", Support.obj("field", "name"));
            }
        }
        cat.put("name", name);
        if (body.containsKey("color")) cat.put("color", color(Support.str(body, "color"), Support.str(cat, "color").isEmpty() ? "#0f5132" : Support.str(cat, "color")));
        if (body.containsKey("description")) cat.put("description", Support.cleanStr(body.get("description"), 240));
        if (body.containsKey("retention_months")) cat.put("retention_months", Math.max(0, Math.min(1200, Support.lng(body, "retention_months", 0))));
        cat.put("updated_at", Support.nowIso());
        store.put("categories", cat);
        long updated = 0;
        for (Map<String, Object> doc : store.all("documents")) {
            if (id.equals(Support.str(doc, "category_id"))) {
                String newRetention = DocumentService.retentionUntil(Support.str(doc, "created_at"), cat);
                if (!Objects.equals(newRetention, Support.strOrNull(doc, "retention_until"))) {
                    doc.put("retention_until", newRetention);
                    store.put("documents", doc);
                    updated++;
                }
            }
        }
        Audit.log(admin, "admin.category_update", "category", id, Support.obj("name", name, "retention_months", Support.lng(cat, "retention_months", 0), "documents_updated", updated), null, req.ctx.ip, req.ctx.userAgent);
        return Http.Resp.json(Support.obj("message", "Category updated.", "documents_updated", updated));
    }

    private static Http.Resp deleteCategory(Http.Req req, String[] args) {
        Map<String, Object> admin = requireAdmin(req);
        String id = args[0];
        Store store = Store.get();
        Map<String, Object> cat = store.get("categories", id);
        if (cat == null) throw new ApiException("Category not found.", 404, "not_found");
        long inUse = store.all("documents").stream().filter(d -> id.equals(Support.str(d, "category_id"))).count();
        if (inUse > 0) throw new ApiException("This category is used by " + inUse + " document(s). Reassign them before deleting it.", 409, "category_in_use", Support.obj("documents", inUse));
        store.delete("categories", id);
        Audit.log(admin, "admin.category_delete", "category", id, Support.obj("name", Support.str(cat, "name")), null, req.ctx.ip, req.ctx.userAgent);
        return Http.Resp.json(Support.obj("message", "Category deleted."));
    }

    // ---- Notifications ----------------------------------------------------

    private static Http.Resp listNotifications(Http.Req req) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        List<Map<String, Object>> items = new ArrayList<>();
        for (Map<String, Object> n : Store.get().all("notifications")) if (Support.str(n, "user_id").equals(Support.str(user, "key"))) items.add(n);
        items.sort((a, b) -> Support.str(b, "created_at").compareTo(Support.str(a, "created_at")));
        if (items.size() > 120) items = new ArrayList<>(items.subList(0, 120));
        List<Map<String, Object>> out = new ArrayList<>();
        long unread = 0;
        for (Map<String, Object> n : items) {
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("id", n.get("key"));
            o.put("type", Support.str(n, "type").isEmpty() ? "system" : n.get("type"));
            o.put("title", Support.str(n, "title"));
            o.put("body", Support.str(n, "body"));
            o.put("link", n.get("link"));
            o.put("read_at", n.get("read_at"));
            o.put("created_at", n.get("created_at"));
            if (Support.str(n, "read_at").isEmpty()) unread++;
            out.add(o);
        }
        return Http.Resp.json(Support.obj("items", out, "unread", unread));
    }

    private static Http.Resp markNotification(Http.Req req, String[] args) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        Map<String, Object> n = Store.get().get("notifications", args[0]);
        if (n == null || !Support.str(n, "user_id").equals(Support.str(user, "key"))) throw new ApiException("Notification not found.", 404, "not_found");
        if (Support.str(n, "read_at").isEmpty()) {
            n.put("read_at", Support.nowIso());
            Store.get().put("notifications", n);
        }
        return Http.Resp.json(Support.obj("message", "Notification marked as read.", "unread", countUnread(Support.str(user, "key"))));
    }

    private static Http.Resp markAllNotifications(Http.Req req) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        long count = 0;
        for (Map<String, Object> n : Store.get().all("notifications")) {
            if (Support.str(n, "user_id").equals(Support.str(user, "key")) && Support.str(n, "read_at").isEmpty()) {
                n.put("read_at", Support.nowIso());
                Store.get().put("notifications", n);
                count++;
            }
        }
        return Http.Resp.json(Support.obj("message", count + " notification(s) marked as read.", "unread", 0L, "updated", count));
    }
}
