package kaghaz;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** REST handlers for admin: overview, users, settings, audit, backups, eDiscovery. */
public final class ApiAdmin {
    private ApiAdmin() {}

    private static Map<String, Object> presentAdminUser(Map<String, Object> u) {
        Map<String, Object> out = Auth.publicUser(u);
        String key = Support.str(u, "key");
        long limit = DocumentService.storageLimitFor(u);
        out.put("storage_used", DocumentService.storageUsed(key));
        out.put("storage_limit_bytes", limit);
        out.put("storage_limit_mb", Math.round(limit / 1048576.0));
        out.put("has_custom_limit", Support.lng(u, "storage_limit_bytes", 0) > 0);
        long docs = Store.get().all("documents").stream().filter(d -> Support.str(d, "owner_id").equals(key) && Support.str(d, "deleted_at").isEmpty()).count();
        out.put("docs_count", docs);
        return out;
    }

    // ---- overview ---------------------------------------------------------

    public static Http.Resp adminOverview(Http.Req req, String[] args) {
        Api.requireAdmin(req);
        Store store = Store.get();
        Map<String, Object> settings = Support.settings();
        List<Map<String, Object>> users = store.all("users");
        List<Map<String, Object>> docs = store.all("documents");
        List<Map<String, Object>> categories = store.all("categories");

        List<Map<String, Object>> activeDocs = new ArrayList<>();
        for (Map<String, Object> d : docs) if (Support.str(d, "deleted_at").isEmpty()) activeDocs.add(d);
        long storageUsed = 0;
        for (Map<String, Object> d : docs) storageUsed += Support.lng(d, "total_size", 0);
        long storageLimit = 0;
        for (Map<String, Object> u : users) storageLimit += DocumentService.storageLimitFor(u);
        long pending = activeDocs.stream().filter(d -> "review".equals(Support.str(d, "status"))).count();
        long archived = activeDocs.stream().filter(d -> !Support.str(d, "archived_at").isEmpty()).count();
        long trash = docs.size() - activeDocs.size();

        long nowMs = System.currentTimeMillis();
        List<String> labels = new ArrayList<>();
        Map<String, Long> uploadCounts = new LinkedHashMap<>();
        for (int i = 13; i >= 0; i--) {
            String day = Support.utcDate(nowMs - i * 86400000L);
            labels.add(day);
            uploadCounts.put(day, 0L);
        }
        for (Map<String, Object> d : docs) {
            String created = Support.str(d, "created_at");
            String day = created.length() > 10 ? created.substring(0, 10) : created;
            if (uploadCounts.containsKey(day)) uploadCounts.put(day, uploadCounts.get(day) + 1);
        }

        List<String> catLabels = new ArrayList<>(), catColors = new ArrayList<>();
        List<Long> catValues = new ArrayList<>();
        Set<String> knownCats = new HashSet<>();
        for (Map<String, Object> cat : categories) {
            knownCats.add(Support.str(cat, "key"));
            catLabels.add(Support.str(cat, "name"));
            catColors.add(Support.str(cat, "color").isEmpty() ? "#0f5132" : Support.str(cat, "color"));
            catValues.add(activeDocs.stream().filter(d -> Support.str(cat, "key").equals(Support.str(d, "category_id"))).count());
        }
        long uncategorized = activeDocs.stream().filter(d -> Support.str(d, "category_id").isEmpty() || !knownCats.contains(Support.str(d, "category_id"))).count();
        if (uncategorized > 0 || catLabels.isEmpty()) {
            catLabels.add("Uncategorized");
            catColors.add("#94a3b8");
            catValues.add(uncategorized);
        }

        List<String> statusLabels = List.of("Draft", "In review", "Approved", "Published", "Rejected");
        List<String> statusKeys = List.of("draft", "review", "approved", "published", "rejected");
        long[] statusValues = new long[statusKeys.size()];
        for (Map<String, Object> d : activeDocs) {
            String st = Support.str(d, "status");
            if (st.isEmpty()) st = "draft";
            int idx = statusKeys.indexOf(st);
            if (idx >= 0) statusValues[idx]++;
        }
        List<Long> statusValuesList = new ArrayList<>();
        for (long v : statusValues) statusValuesList.add(v);

        List<Map<String, Object>> byUser = new ArrayList<>();
        for (Map<String, Object> u : users) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("name", Support.str(u, "name"));
            row.put("value", DocumentService.storageUsed(Support.str(u, "key")));
            row.put("color", Support.str(u, "avatar_color").isEmpty() ? "#0f5132" : Support.str(u, "avatar_color"));
            byUser.add(row);
        }
        byUser.sort((a, b) -> Long.compare(Support.lng(b, "value", 0), Support.lng(a, "value", 0)));
        if (byUser.size() > 6) byUser = new ArrayList<>(byUser.subList(0, 6));
        List<Object> byUserNames = new ArrayList<>(), byUserValues = new ArrayList<>(), byUserColors = new ArrayList<>();
        for (Map<String, Object> r : byUser) { byUserNames.add(r.get("name")); byUserValues.add(r.get("value")); byUserColors.add(r.get("color")); }

        List<Map<String, Object>> logs = store.all("audit_logs");
        logs.sort((a, b) -> Support.str(b, "created_at").compareTo(Support.str(a, "created_at")));
        List<Object> recent = new ArrayList<>();
        for (int i = 0; i < Math.min(8, logs.size()); i++) recent.add(Audit.present(logs.get(i)));
        List<Map<String, Object>> backups = BackupService.list();
        long filesOnDisk = 0;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(DocumentService.filesDir(), "*.enc")) { for (Path ignored : ds) filesOnDisk++; } catch (Exception ignored) {}
        long admins = users.stream().filter(u -> "admin".equals(Support.str(u, "role"))).count();
        long staff = users.stream().filter(u -> "staff".equals(Support.str(u, "role"))).count();
        long activeUsers = users.stream().filter(u -> "active".equals(Support.str(u, "status"))).count();
        double cost = Math.round((storageUsed / 1073741824.0) * Support.parseDouble(String.valueOf(settings.get("storage_cost_per_gb")), 0.12) * 100.0) / 100.0;

        Map<String, Object> totals = new LinkedHashMap<>();
        totals.put("users", (long) users.size());
        totals.put("active_users", activeUsers);
        totals.put("admins", admins);
        totals.put("staff", staff);
        totals.put("docs", (long) activeDocs.size());
        totals.put("pending_approvals", pending);
        totals.put("trash", trash);
        totals.put("archived", archived);
        totals.put("storage_used", storageUsed);
        totals.put("storage_limit", storageLimit);
        totals.put("storage_files", filesOnDisk);
        totals.put("uploads_today", uploadCounts.getOrDefault(Support.utcDate(nowMs), 0L));
        totals.put("storage_cost_month", cost);
        totals.put("currency", settings.get("currency"));

        Map<String, Object> charts = new LinkedHashMap<>();
        charts.put("uploads_by_day", Support.obj("labels", labels, "values", new ArrayList<Object>(uploadCounts.values())));
        charts.put("by_category", Support.obj("labels", catLabels, "values", catValues, "colors", catColors));
        charts.put("by_status", Support.obj("labels", statusLabels, "values", statusValuesList));
        charts.put("storage_by_user", Support.obj("labels", byUserNames, "values", byUserValues, "colors", byUserColors));

        Map<String, Object> head = Support.meta("audit_head");
        Map<String, Object> system = new LinkedHashMap<>();
        system.put("data_driver", store.driver());
        system.put("deta_configured", !Config.get("DETA_PROJECT_KEY", "").isEmpty() && !Config.get("DETA_PROJECT_ID", "").isEmpty());
        system.put("engines", Ocr.engineStatus());
        system.put("backup_count", (long) backups.size());
        system.put("latest_backup", backups.isEmpty() ? null : backups.get(0));
        system.put("audit_head", head == null ? null : head.get("hash"));

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("totals", totals);
        data.put("charts", charts);
        data.put("recent_activity", recent);
        data.put("system", system);
        return Http.Resp.json(Support.obj("data", data));
    }

    // ---- users ------------------------------------------------------------

    public static Http.Resp adminListUsers(Http.Req req, String[] args) {
        Api.requireAdmin(req);
        String q = req.q("q").trim().toLowerCase(Locale.ROOT);
        String role = req.q("role").trim(), status = req.q("status").trim();
        List<Map<String, Object>> items = new ArrayList<>();
        for (Map<String, Object> user : Store.get().all("users")) {
            if (!role.isEmpty() && !role.equals(Support.str(user, "role"))) continue;
            if (!status.isEmpty() && !status.equals(Support.str(user, "status"))) continue;
            if (!q.isEmpty() && !(Support.str(user, "name") + " " + Support.str(user, "email")).toLowerCase(Locale.ROOT).contains(q)) continue;
            items.add(presentAdminUser(user));
        }
        items.sort((a, b) -> Support.str(b, "created_at").compareTo(Support.str(a, "created_at")));
        return Http.Resp.json(Support.obj("items", items, "total", (long) items.size(), "roles", List.of("admin", "staff", "user")));
    }

    public static Http.Resp adminCreateUser(Http.Req req, String[] args) {
        Map<String, Object> admin = Api.requireAdmin(req);
        Map<String, Object> body = req.json();
        String name = Support.cleanStr(body.get("name"), 80);
        String email = Support.normalizeEmail(Support.str(body, "email"));
        String password = Support.str(body, "password");
        String role = body.containsKey("role") ? Support.str(body, "role") : "user";
        String status = body.containsKey("status") ? Support.str(body, "status") : "active";
        if (name.codePointCount(0, name.length()) < 2) throw new ApiException("Enter the user's full name.", 422, "invalid_name", Support.obj("field", "name"));
        if (!Support.isEmail(email)) throw new ApiException("Enter a valid email address.", 422, "invalid_email", Support.obj("field", "email"));
        if (!List.of("admin", "staff", "user").contains(role)) throw new ApiException("Choose a valid role.", 422, "invalid_role", Support.obj("field", "role"));
        if (!List.of("active", "blocked").contains(status)) throw new ApiException("Choose a valid status.", 422, "invalid_status", Support.obj("field", "status"));
        Support.validatePassword(password);
        if (Auth.findUserByEmail(email) != null) throw new ApiException("An account with this email already exists.", 409, "email_taken", Support.obj("field", "email"));
        Map<String, Object> settings = Support.settings();
        long limitMb = Math.max(1, Math.min(10485760, body.containsKey("storage_limit_mb") ? Support.lng(body, "storage_limit_mb", Support.lng(settings, "default_storage_limit_mb", 102400)) : Support.lng(settings, "default_storage_limit_mb", 102400)));
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("key", Support.uid("usr"));
        user.put("name", name);
        user.put("email", email);
        user.put("password_hash", Crypto.hashPassword(password));
        user.put("role", role);
        user.put("status", status);
        user.put("timezone", "UTC");
        user.put("language", "en");
        user.put("twofa_enabled", true);
        user.put("storage_limit_bytes", limitMb * 1048576);
        user.put("failed_attempts", 0L);
        user.put("locked_until", null);
        user.put("avatar_color", Crypto.avatarColor(email));
        user.put("created_at", Support.nowIso());
        user.put("updated_at", Support.nowIso());
        user.put("last_login_at", null);
        Store.get().put("users", user);
        Audit.log(admin, "admin.user_create", "user", Support.str(user, "key"), Support.obj("email", email, "role", role, "storage_limit_mb", limitMb), null, req.ctx.ip, req.ctx.userAgent);
        return Http.Resp.json(Support.obj("message", "User account created.", "user", presentAdminUser(user)), 201);
    }

    public static Http.Resp adminUpdateUser(Http.Req req, String[] args) {
        Map<String, Object> admin = Api.requireAdmin(req);
        String id = args[0];
        Store store = Store.get();
        Map<String, Object> target = store.get("users", id);
        if (target == null) throw new ApiException("User not found.", 404, "not_found");
        Map<String, Object> body = req.json();
        List<String> changed = new ArrayList<>();
        long activeAdmins = store.all("users").stream().filter(u -> "admin".equals(Support.str(u, "role")) && "active".equals(Support.str(u, "status"))).count();
        boolean targetIsActiveAdmin = "admin".equals(Support.str(target, "role")) && "active".equals(Support.str(target, "status"));

        if (body.containsKey("name")) {
            String name = Support.cleanStr(body.get("name"), 80);
            if (name.codePointCount(0, name.length()) < 2) throw new ApiException("Enter the user's full name.", 422, "invalid_name", Support.obj("field", "name"));
            if (!name.equals(Support.str(target, "name"))) { target.put("name", name); changed.add("name"); }
        }
        if (body.containsKey("email")) {
            String email = Support.normalizeEmail(Support.str(body, "email"));
            if (!Support.isEmail(email)) throw new ApiException("Enter a valid email address.", 422, "invalid_email", Support.obj("field", "email"));
            Map<String, Object> existing = Auth.findUserByEmail(email);
            if (existing != null && !Support.str(existing, "key").equals(id)) throw new ApiException("An account with this email already exists.", 409, "email_taken", Support.obj("field", "email"));
            if (!email.equals(Support.normalizeEmail(Support.str(target, "email")))) {
                target.put("email", email);
                target.put("avatar_color", Crypto.avatarColor(email));
                changed.add("email");
            }
        }
        String newRole = Support.str(target, "role").isEmpty() ? "user" : Support.str(target, "role");
        String newStatus = Support.str(target, "status").isEmpty() ? "active" : Support.str(target, "status");
        if (body.containsKey("role")) {
            String role = Support.str(body, "role");
            if (!List.of("admin", "staff", "user").contains(role)) throw new ApiException("Choose a valid role.", 422, "invalid_role", Support.obj("field", "role"));
            newRole = role;
        }
        if (body.containsKey("status")) {
            String status = Support.str(body, "status");
            if (!List.of("active", "blocked").contains(status)) throw new ApiException("Choose a valid status.", 422, "invalid_status", Support.obj("field", "status"));
            newStatus = status;
        }
        boolean changingOwnAccess = id.equals(Support.str(admin, "key")) && (!newRole.equals(Support.str(target, "role")) || !newStatus.equals(Support.str(target, "status")));
        if (changingOwnAccess) throw new ApiException("You cannot change your own role or block your own account. Ask another admin to do it.", 422, "cannot_change_self");
        if (targetIsActiveAdmin && (!newRole.equals("admin") || !newStatus.equals("active")) && activeAdmins <= 1) {
            throw new ApiException("At least one active admin account is required.", 422, "last_admin");
        }
        if (!newRole.equals(Support.str(target, "role"))) { target.put("role", newRole); changed.add("role"); }
        if (!newStatus.equals(Support.str(target, "status"))) { target.put("status", newStatus); changed.add("status"); }
        if (body.containsKey("storage_limit_mb")) {
            long limitMb = Math.max(1, Math.min(10485760, Support.lng(body, "storage_limit_mb", 0)));
            if (limitMb * 1048576 != Support.lng(target, "storage_limit_bytes", 0)) { target.put("storage_limit_bytes", limitMb * 1048576); changed.add("storage_limit"); }
        }
        if (Support.filterBool(body.get("reset_totp")) && !Support.str(target, "totp_secret").isEmpty()) {
            if (id.equals(Support.str(admin, "key"))) throw new ApiException("Remove your own authenticator app from Profile & security.", 422, "cannot_change_self");
            target.remove("totp_secret");
            target.remove("totp_last_step");
            target.remove("backup_codes");
            Auth.revokeSessions(id, null);
            changed.add("totp_reset");
        }
        if (!changed.isEmpty()) {
            target.put("updated_at", Support.nowIso());
            store.put("users", target);
            if (newStatus.equals("blocked")) {
                Auth.revokeSessions(id, null);
                target.put("failed_attempts", 0L);
                target.put("locked_until", null);
                store.put("users", target);
            }
            Audit.log(admin, "admin.user_update", "user", id, Support.obj("email", Support.str(target, "email"), "changed", changed, "role", Support.str(target, "role"), "status", Support.str(target, "status")), null, req.ctx.ip, req.ctx.userAgent);
        }
        return Http.Resp.json(Support.obj("message", "User account updated.", "user", presentAdminUser(target)));
    }

    public static Http.Resp adminDeleteUser(Http.Req req, String[] args) {
        Map<String, Object> admin = Api.requireAdmin(req);
        String id = args[0];
        Store store = Store.get();
        Map<String, Object> target = store.get("users", id);
        if (target == null) throw new ApiException("User not found.", 404, "not_found");
        if (id.equals(Support.str(admin, "key"))) throw new ApiException("You cannot delete your own account here. Use Profile \u2192 Delete account.", 422, "cannot_delete_self");
        long activeAdmins = store.all("users").stream().filter(u -> "admin".equals(Support.str(u, "role")) && "active".equals(Support.str(u, "status"))).count();
        if ("admin".equals(Support.str(target, "role")) && "active".equals(Support.str(target, "status")) && activeAdmins <= 1) {
            throw new ApiException("At least one active admin account is required.", 422, "last_admin");
        }
        List<Map<String, Object>> owned = new ArrayList<>();
        for (Map<String, Object> d : store.all("documents")) if (Support.str(d, "owner_id").equals(id)) owned.add(d);
        for (Map<String, Object> doc : owned) if (Support.boolVal(doc, "legal_hold")) {
            throw new ApiException("This user owns documents under legal hold. Release the hold before deleting the account.", 409, "legal_hold");
        }
        for (Map<String, Object> doc : owned) DocumentService.purgeDocument(doc, admin, false, "admin.user_delete_document", "user_deleted", req.ctx.ip, req.ctx.userAgent);
        for (Map<String, Object> s : store.all("shares")) if (Support.str(s, "shared_with").equals(id)) store.delete("shares", Support.str(s, "key"));
        for (Map<String, Object> c : store.all("comments")) if (Support.str(c, "user_id").equals(id)) store.delete("comments", Support.str(c, "key"));
        for (Map<String, Object> n : store.all("notifications")) if (Support.str(n, "user_id").equals(id)) store.delete("notifications", Support.str(n, "key"));
        for (Map<String, Object> s : store.all("sessions")) if (Support.str(s, "user_id").equals(id)) store.delete("sessions", Support.str(s, "key"));
        for (Map<String, Object> o : store.all("otp_codes")) if (Support.str(o, "user_id").equals(id)) store.delete("otp_codes", Support.str(o, "key"));
        for (Map<String, Object> f : store.all("folders")) {
            String scope = Support.str(f, "scope");
            if ((scope.isEmpty() || scope.equals("personal")) && Support.str(f, "owner_id").equals(id)) store.delete("folders", Support.str(f, "key"));
        }
        Audit.log(admin, "admin.user_delete", "user", id, Support.obj("email", Support.str(target, "email"), "name", Support.str(target, "name"), "documents_purged", (long) owned.size()), null, req.ctx.ip, req.ctx.userAgent);
        store.delete("users", id);
        return Http.Resp.json(Support.obj("message", "User account and owned documents were deleted."));
    }

    // ---- settings ---------------------------------------------------------

    public static Http.Resp adminGetSettings(Http.Req req, String[] args) {
        Api.requireAdmin(req);
        List<Map<String, Object>> backups = BackupService.list();
        Map<String, Object> system = new LinkedHashMap<>();
        system.put("data_driver", Store.get().driver());
        system.put("deta_configured", !Config.get("DETA_PROJECT_KEY", "").isEmpty() && !Config.get("DETA_PROJECT_ID", "").isEmpty());
        system.put("deta_base_url", Config.get("DETA_BASE_URL", "https://database.deta.sh/v1"));
        system.put("engines", Ocr.engineStatus());
        system.put("upload_max_filesize", "64M");
        system.put("post_max_size", "72M");
        system.put("backup_dir_writable", Files.isWritable(BackupService.dir()));
        system.put("storage_dir_writable", Files.isWritable(Config.storage("files")));
        system.put("latest_backup", backups.isEmpty() ? null : backups.get(0));
        system.put("cron_command", "java -cp build/classes:kaghaz.jar kaghaz.Cron");
        system.put("php_version", "Java " + System.getProperty("java.version"));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("settings", Support.settings());
        data.put("assignable_extensions", Support.defaultSettings().get("assignable_extensions"));
        data.put("system", system);
        return Http.Resp.json(Support.obj("data", data));
    }

    public static Http.Resp adminUpdateSettings(Http.Req req, String[] args) {
        Map<String, Object> admin = Api.requireAdmin(req);
        Map<String, Object> settings = Support.saveSettings(req.json(), admin);
        return Http.Resp.json(Support.obj("message", "Settings saved.", "settings", settings));
    }

    // ---- audit ------------------------------------------------------------

    private static List<Map<String, Object>> auditFiltered(Http.Req req) {
        String q = req.q("q").trim().toLowerCase(Locale.ROOT);
        String action = req.q("action").trim();
        String actor = req.q("actor").trim().toLowerCase(Locale.ROOT);
        String entity = req.q("entity").trim();
        String from = req.q("from").trim(), to = req.q("to").trim();
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> log : Store.get().all("audit_logs")) {
            String created = Support.str(log, "created_at");
            String day = created.length() > 10 ? created.substring(0, 10) : created;
            if (!action.isEmpty() && !action.equals(Support.str(log, "action"))) continue;
            if (!from.isEmpty() && day.compareTo(from) < 0) continue;
            if (!to.isEmpty() && day.compareTo(to) > 0) continue;
            if (!actor.isEmpty() && !(Support.str(log, "actor_name") + " " + Support.str(log, "actor_id")).toLowerCase(Locale.ROOT).contains(actor)) continue;
            if (!entity.isEmpty() && !Support.str(log, "entity_id").equals(entity) && !Support.str(log, "entity_type").equals(entity)) continue;
            if (!q.isEmpty()) {
                String haystack = String.join(" ", Support.str(log, "actor_name"), Support.str(log, "actor_id"), Support.str(log, "action"),
                    Support.str(log, "entity_type"), Support.str(log, "entity_id"), Support.str(log, "details"), Support.str(log, "ip")).toLowerCase(Locale.ROOT);
                if (!haystack.contains(q)) continue;
            }
            out.add(log);
        }
        out.sort((a, b) -> Support.str(b, "created_at").compareTo(Support.str(a, "created_at")));
        return out;
    }

    public static Http.Resp adminAudit(Http.Req req, String[] args) {
        Api.requireAdmin(req);
        List<Map<String, Object>> logs = auditFiltered(req);
        int page = (int) Math.max(1, Support.parseLong(req.q("page", "1"), 1));
        int perPage = (int) Math.max(1, Math.min(100, Support.parseLong(req.q("per_page", "25"), 25)));
        int total = logs.size();
        int pages = Math.max(1, (int) Math.ceil(total / (double) perPage));
        if (page > pages) page = pages;
        int startIdx = (page - 1) * perPage;
        List<Map<String, Object>> slice = startIdx >= total ? new ArrayList<>() : logs.subList(startIdx, Math.min(total, startIdx + perPage));
        List<Object> items = new ArrayList<>();
        for (Map<String, Object> l : slice) items.add(Audit.present(l));
        TreeSet<String> actions = new TreeSet<>();
        for (Map<String, Object> l : Store.get().all("audit_logs")) actions.add(Support.str(l, "action"));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("items", items);
        out.put("total", (long) total);
        out.put("page", (long) page);
        out.put("per_page", (long) perPage);
        out.put("pages", (long) pages);
        out.put("actions", new ArrayList<>(actions));
        return Http.Resp.json(out);
    }

    public static Http.Resp adminAuditVerify(Http.Req req, String[] args) {
        Api.requireAdmin(req);
        Map<String, Object> result = Audit.verify();
        Map<String, Object> head = Support.meta("audit_head");
        result.put("head_hash", head == null ? null : head.get("hash"));
        result.put("verified_at", Support.nowIso());
        return Http.Resp.json(Support.obj("data", result));
    }

    public static Http.Resp adminAuditExport(Http.Req req, String[] args) {
        Map<String, Object> admin = Api.requireAdmin(req);
        String format = req.q("format", "csv").trim().toLowerCase(Locale.ROOT);
        if (!format.equals("csv") && !format.equals("pdf")) throw new ApiException("Export format must be csv or pdf.", 422, "invalid_format");
        Map<String, Object> filters = new LinkedHashMap<>();
        for (String key : new String[]{"q", "action", "actor", "entity", "from", "to"}) {
            String v = req.q(key).trim();
            if (!v.isEmpty()) filters.put(key, v);
        }
        Audit.log(admin, "audit.export", "audit_log", format, Support.obj("format", format, "filters", filters), null, req.ctx.ip, req.ctx.userAgent);
        List<Map<String, Object>> logs = auditFiltered(req);
        String stamp = java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(java.time.ZoneOffset.UTC).format(java.time.Instant.now());
        if (format.equals("csv")) {
            StringBuilder sb = new StringBuilder("\uFEFF");
            sb.append(Support.csvRow(List.of("ID", "Created at (UTC)", "Actor", "Actor ID", "Action", "Entity type", "Entity ID", "Details", "IP", "Hash", "Previous hash")));
            for (Map<String, Object> log : logs) {
                List<String> row = new ArrayList<>();
                for (String f : new String[]{"key", "created_at", "actor_name", "actor_id", "action", "entity_type", "entity_id", "details", "ip", "hash", "prev_hash"}) row.add(Support.csvCell(Support.str(log, f)));
                sb.append(Support.csvRow(row));
            }
            return Http.Resp.bytes(sb.toString().getBytes(StandardCharsets.UTF_8), "kaghaz-audit-" + stamp + ".csv", "text/csv; charset=utf-8", false);
        }
        List<String> lines = new ArrayList<>();
        lines.add("KAGHAZ DMS \u2014 AUDIT LOG EXPORT");
        lines.add("Generated: " + Support.nowIso() + "   |   Entries: " + logs.size() + "   |   Filters: " + (filters.isEmpty() ? "none" : Support.toJson(filters)));
        lines.add("Hash chain note: each row is part of a SHA-256 chain. Use \"Verify chain\" in the admin panel to check the live log.");
        lines.add("");
        lines.add(String.format("%-20s %-24s %-22s %-12s %-14s %s", "TIME (UTC)", "ACTOR", "ACTION", "ENTITY", "IP", "DETAILS"));
        lines.add("-".repeat(160));
        for (Map<String, Object> log : logs) {
            String created = Support.str(log, "created_at");
            if (created.length() > 19) created = created.substring(0, 19);
            String prefix = String.format("%-20s %-24s %-22s %-12s %-14s ", created, Support.mbSubstr(Support.str(log, "actor_name"), 23),
                Support.mbSubstr(Support.str(log, "action"), 21), Support.mbSubstr(Support.str(log, "entity_type") + ":" + Support.str(log, "entity_id"), 11),
                Support.mbSubstr(Support.str(log, "ip"), 13));
            List<String> chunks = SimplePdf.wrap(Support.str(log, "details"), 8.0, 300.0);
            lines.add(prefix + (chunks.isEmpty() ? "" : chunks.get(0)));
            for (int i = 1; i < Math.min(4, chunks.size()); i++) lines.add(" ".repeat(92) + chunks.get(i));
            lines.add(" ".repeat(92) + "hash " + Support.mbSubstr(Support.str(log, "hash"), 32) + "...");
        }
        if (logs.isEmpty()) lines.add("No audit entries match these filters.");
        List<List<String>> pages = new ArrayList<>();
        for (int i = 0; i < lines.size(); i += 46) pages.add(lines.subList(i, Math.min(lines.size(), i + 46)));
        byte[] pdf = SimplePdf.fromLines(pages, 8.0, 10.5, true);
        return Http.Resp.bytes(pdf, "kaghaz-audit-" + stamp + ".pdf", "application/pdf", false);
    }

    // ---- backups ----------------------------------------------------------

    public static Http.Resp adminBackups(Http.Req req, String[] args) {
        Api.requireAdmin(req);
        Map<String, Object> settings = Support.settings();
        Map<String, Object> schedule = new LinkedHashMap<>();
        schedule.put("enabled", Support.boolVal(settings, "auto_backup_enabled"));
        schedule.put("interval_hours", Support.lng(settings, "backup_interval_hours", 24));
        schedule.put("keep", Support.lng(settings, "backup_keep", 7));
        schedule.put("cron_command", "java -cp build/classes:kaghaz.jar kaghaz.Cron");
        schedule.put("latest", BackupService.latest());
        return Http.Resp.json(Support.obj("data", Support.obj("items", BackupService.list(), "schedule", schedule)));
    }

    public static Http.Resp adminCreateBackup(Http.Req req, String[] args) {
        Map<String, Object> admin = Api.requireAdmin(req);
        Map<String, Object> backup = BackupService.create(admin, "manual", req.ctx.ip, req.ctx.userAgent);
        return Http.Resp.json(Support.obj("message", "Backup created.", "backup", backup), 201);
    }

    public static Http.Resp adminRestoreBackup(Http.Req req, String[] args) {
        Map<String, Object> admin = Api.requireAdmin(req);
        Path tmp;
        Http.UploadedFile file = req.files.get("file");
        if (file == null) {
            Map<String, Object> body = req.json();
            String name = Support.str(body, "name").trim();
            if (name.isEmpty()) throw new ApiException("Choose a backup file to restore.", 422, "file_missing", Support.obj("field", "file"));
            tmp = BackupService.path(name);
        } else {
            tmp = Config.storage("tmp").resolve("restore-" + Support.hex(6) + ".zip");
            try { Files.write(tmp, file.data); } catch (Exception e) { throw new ApiException("Could not read the uploaded backup.", 500, "restore_failed"); }
        }
        try {
            return Http.Resp.json(BackupService.restore(tmp, admin, req.ctx));
        } finally {
            if (file != null) try { Files.deleteIfExists(tmp); } catch (Exception ignored) {}
        }
    }

    public static Http.Resp adminDownloadBackup(Http.Req req, String[] args) {
        Map<String, Object> admin = Api.requireAdmin(req);
        Path path = BackupService.path(args[0]);
        try {
            Audit.log(admin, "backup.download", "backup", path.getFileName().toString(), Support.obj("size", Files.size(path)), null, req.ctx.ip, req.ctx.userAgent);
            return Http.Resp.bytes(Files.readAllBytes(path), path.getFileName().toString(), "application/zip", false);
        } catch (Exception e) {
            throw new ApiException("Backup not found.", 404, "not_found");
        }
    }

    public static Http.Resp adminDeleteBackup(Http.Req req, String[] args) {
        Map<String, Object> admin = Api.requireAdmin(req);
        BackupService.delete(args[0], admin, req.ctx);
        return Http.Resp.json(Support.obj("message", "Backup deleted."));
    }

    // ---- eDiscovery -------------------------------------------------------

    private static List<Map<String, Object>> ediscoveryFiltered(Http.Req req) {
        String q = req.q("q").trim().toLowerCase(Locale.ROOT);
        List<String> terms = new ArrayList<>();
        if (!q.isEmpty()) for (String t : q.split("\\s+")) if (!t.isEmpty()) terms.add(t);
        String category = req.q("category").trim(), from = req.q("from").trim(), to = req.q("to").trim();
        String hold = req.q("legal_hold").trim(), status = req.q("status").trim();
        Store store = Store.get();
        Map<String, Map<String, Object>> users = new LinkedHashMap<>();
        for (Map<String, Object> u : store.all("users")) users.put(Support.str(u, "key"), u);
        Map<String, Map<String, Object>> cats = new LinkedHashMap<>();
        for (Map<String, Object> c : store.all("categories")) cats.put(Support.str(c, "key"), c);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> doc : store.all("documents")) {
            String created = Support.str(doc, "created_at");
            String day = created.length() > 10 ? created.substring(0, 10) : created;
            if (!category.isEmpty() && !category.equals(Support.str(doc, "category_id"))) continue;
            if (!from.isEmpty() && day.compareTo(from) < 0) continue;
            if (!to.isEmpty() && day.compareTo(to) > 0) continue;
            if (!hold.isEmpty() && Support.boolVal(doc, "legal_hold") != Support.filterBool(hold)) continue;
            if (!status.isEmpty() && !status.equals(Support.str(doc, "status"))) continue;
            if (!terms.isEmpty()) {
                Map<String, Object> owner = users.get(Support.str(doc, "owner_id"));
                Map<String, Object> cat = cats.get(Support.str(doc, "category_id"));
                String haystack = String.join(" ", Support.str(doc, "title"), Support.str(doc, "description"), Support.str(doc, "original_name"),
                    String.join(" ", Support.strList(doc, "tags")), Support.str(doc, "ocr_text"),
                    owner == null ? "" : Support.str(owner, "name"), owner == null ? "" : Support.str(owner, "email"),
                    cat == null ? "" : Support.str(cat, "name")).toLowerCase(Locale.ROOT);
                boolean allFound = true;
                for (String t : terms) if (!haystack.contains(t)) { allFound = false; break; }
                if (!allFound) continue;
            }
            out.add(doc);
        }
        out.sort((a, b) -> Support.str(b, "updated_at").compareTo(Support.str(a, "updated_at")));
        return out;
    }

    public static Http.Resp adminEdiscovery(Http.Req req, String[] args) {
        Map<String, Object> admin = Api.requireAdmin(req);
        List<Map<String, Object>> docs = ediscoveryFiltered(req);
        int limit = (int) Math.max(1, Math.min(200, Support.parseLong(req.q("limit", "100"), 100)));
        List<Map<String, Object>> slice = docs.subList(0, Math.min(limit, docs.size()));
        List<Map<String, Object>> shares = Store.get().all("shares");
        List<Object> items = new ArrayList<>();
        for (Map<String, Object> d : slice) items.add(ApiDocuments.presentDoc(d, admin, false, shares));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("items", items);
        out.put("total", (long) docs.size());
        out.put("returned", (long) slice.size());
        out.put("truncated", docs.size() > slice.size());
        return Http.Resp.json(out);
    }

    public static Http.Resp adminEdiscoveryExport(Http.Req req, String[] args) throws Exception {
        Map<String, Object> admin = Api.requireAdmin(req);
        List<Map<String, Object>> docs = ediscoveryFiltered(req);
        Map<String, Object> filters = new LinkedHashMap<>();
        for (String key : new String[]{"q", "category", "from", "to", "legal_hold", "status"}) {
            String v = req.q(key).trim();
            if (!v.isEmpty()) filters.put(key, v);
        }
        Store store = Store.get();
        Map<String, Map<String, Object>> users = new LinkedHashMap<>();
        for (Map<String, Object> u : store.all("users")) users.put(Support.str(u, "key"), u);
        Map<String, Map<String, Object>> cats = new LinkedHashMap<>();
        for (Map<String, Object> c : store.all("categories")) cats.put(Support.str(c, "key"), c);

        Map<String, byte[]> entries = new LinkedHashMap<>();
        StringBuilder csv = new StringBuilder();
        String[] columns = {"document_id", "title", "owner", "owner_email", "category", "folder_id", "status", "tags", "extension",
            "size_bytes", "current_version", "created_at", "updated_at", "expiry_date", "retention_until", "legal_hold",
            "deleted_at", "archived_at", "sha256", "esign_signer", "esign_signed_at", "exported_file"};
        csv.append(Support.csvRow(Arrays.asList(columns)));
        long fileCount = 0;
        for (Map<String, Object> doc : docs) {
            Map<String, Object> version = store.get("versions", Support.str(doc, "current_version_id"));
            String exportedName = "";
            if (version != null) {
                Path path = DocumentService.blobPath(Support.str(version, "stored_name"));
                if (Files.isRegularFile(path)) {
                    try {
                        byte[] plain = Crypto.decrypt(Files.readAllBytes(path));
                        exportedName = "files/" + Support.str(doc, "key") + "_v" + Support.lng(version, "version_no", 1) + "_" + Api.safeZipName(Support.str(version, "original_name"));
                        entries.put(exportedName, plain);
                        fileCount++;
                    } catch (Exception ignored) { exportedName = ""; }
                }
            }
            Map<String, Object> owner = users.get(Support.str(doc, "owner_id"));
            Map<String, Object> cat = cats.get(Support.str(doc, "category_id"));
            Map<String, Object> esign = Support.mapVal(doc, "esign");
            List<String> row = new ArrayList<>();
            row.add(Support.csvCell(Support.str(doc, "key")));
            row.add(Support.csvCell(Support.str(doc, "title")));
            row.add(Support.csvCell(owner == null ? "" : Support.str(owner, "name")));
            row.add(Support.csvCell(owner == null ? "" : Support.str(owner, "email")));
            row.add(Support.csvCell(cat == null ? "" : Support.str(cat, "name")));
            row.add(Support.csvCell(Support.str(doc, "folder_id")));
            row.add(Support.csvCell(Support.str(doc, "status")));
            row.add(Support.csvCell(String.join("; ", Support.strList(doc, "tags"))));
            row.add(Support.csvCell(Support.str(doc, "extension")));
            row.add(Support.csvCell(Support.lng(doc, "size", 0)));
            row.add(Support.csvCell(Support.lng(doc, "current_version", 1)));
            row.add(Support.csvCell(Support.str(doc, "created_at")));
            row.add(Support.csvCell(Support.str(doc, "updated_at")));
            row.add(Support.csvCell(Support.str(doc, "expiry_date")));
            row.add(Support.csvCell(Support.str(doc, "retention_until")));
            row.add(Support.csvCell(Support.boolVal(doc, "legal_hold") ? "yes" : "no"));
            row.add(Support.csvCell(Support.str(doc, "deleted_at")));
            row.add(Support.csvCell(Support.str(doc, "archived_at")));
            row.add(Support.csvCell(Support.str(doc, "sha256")));
            row.add(Support.csvCell(esign == null ? "" : Support.str(esign, "signer_name")));
            row.add(Support.csvCell(esign == null ? "" : Support.str(esign, "signed_at")));
            row.add(Support.csvCell(exportedName));
            csv.append(Support.csvRow(row));
        }
        entries.put("documents.csv", ("\uFEFF" + csv).getBytes(StandardCharsets.UTF_8));
        Map<String, Object> manifest = new LinkedHashMap<>();
        manifest.put("app", "kaghaz-dms");
        manifest.put("kind", "ediscovery-export");
        manifest.put("created_at", Support.nowIso());
        manifest.put("exported_by", Support.str(admin, "email"));
        manifest.put("filters", filters);
        manifest.put("documents", (long) docs.size());
        manifest.put("files", fileCount);
        manifest.put("includes_deleted", true);
        manifest.put("note", "Files are decrypted copies of the current version of each matched document. Handle under your legal-hold and privacy procedures.");
        entries.put("manifest.json", Support.toPretty(manifest).getBytes(StandardCharsets.UTF_8));
        entries.put("README.txt", ("Kaghaz DMS eDiscovery export\nCreated: " + Support.nowIso() + "\nDocuments: " + docs.size() + "\nFiles: " + fileCount
            + "\n\nSearch includes active, archived, and trashed documents. documents.csv lists metadata. The files/ folder contains decrypted copies of current versions.\n").getBytes(StandardCharsets.UTF_8));
        byte[] zip = Api.zipBytes(entries);
        Audit.log(admin, "ediscovery.export", "document", "collection", Support.obj("filters", filters, "documents", (long) docs.size(), "files", fileCount), null, req.ctx.ip, req.ctx.userAgent);
        String stamp = java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(java.time.ZoneOffset.UTC).format(java.time.Instant.now());
        return Http.Resp.bytes(zip, "kaghaz-ediscovery-" + stamp + ".zip", "application/zip", false);
    }
}
