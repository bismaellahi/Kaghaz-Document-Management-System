package kaghaz;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

/** REST handlers for documents, versions, comments, sharing, workflow and previews. */
public final class ApiDocuments {
    private ApiDocuments() {}

    // ---- presenters -------------------------------------------------------

    public static Map<String, Object> presentDoc(Map<String, Object> doc, Map<String, Object> viewer, boolean detail, List<Map<String, Object>> shares) {
        Store store = Store.get();
        if (shares == null) shares = store.all("shares");
        Map<String, Object> owner = store.get("users", Support.str(doc, "owner_id"));
        Map<String, Object> category = !Support.str(doc, "category_id").isEmpty() ? store.get("categories", Support.str(doc, "category_id")) : null;
        Map<String, Object> folder = !Support.str(doc, "folder_id").isEmpty() ? store.get("folders", Support.str(doc, "folder_id")) : null;
        Map<String, Object> perm = DocumentService.permissions(viewer, doc, shares);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", Support.str(doc, "key"));
        out.put("title", Support.str(doc, "title"));
        out.put("description", Support.str(doc, "description"));
        out.put("owner_id", Support.str(doc, "owner_id"));
        out.put("owner_name", owner != null && !Support.str(owner, "name").isEmpty() ? owner.get("name") : "Former user");
        out.put("owner_avatar_color", owner != null && !Support.str(owner, "avatar_color").isEmpty() ? owner.get("avatar_color") : "#5d6b62");
        out.put("category_id", doc.get("category_id"));
        out.put("category_name", category == null ? null : category.get("name"));
        out.put("category_color", category == null ? null : category.get("color"));
        out.put("folder_id", doc.get("folder_id"));
        out.put("folder_name", folder == null ? null : folder.get("name"));
        out.put("tags", new ArrayList<Object>(Support.listVal(doc, "tags")));
        out.put("status", Support.str(doc, "status").isEmpty() ? "draft" : doc.get("status"));
        out.put("approval_note", Support.str(doc, "approval_note"));
        out.put("original_name", Support.str(doc, "original_name"));
        out.put("mime", Support.str(doc, "mime").isEmpty() ? "application/octet-stream" : doc.get("mime"));
        out.put("extension", Support.str(doc, "extension"));
        out.put("size", Support.lng(doc, "size", 0));
        out.put("total_size", Support.lng(doc, "total_size", 0));
        out.put("current_version", Support.lng(doc, "current_version", 1));
        out.put("version_count", Support.lng(doc, "version_count", 1));
        out.put("sha256", Support.str(doc, "sha256"));
        out.put("ocr_status", Support.str(doc, "ocr_status").isEmpty() ? "unavailable" : doc.get("ocr_status"));
        out.put("ocr_engine", Support.str(doc, "ocr_engine").isEmpty() ? "none" : doc.get("ocr_engine"));
        out.put("summary", Support.str(doc, "summary"));
        out.put("sensitive_flags", new ArrayList<Object>(Support.listVal(doc, "sensitive_flags")));
        out.put("scan_status", Support.str(doc, "scan_status").isEmpty() ? "basic_clean" : doc.get("scan_status"));
        out.put("expiry_date", doc.get("expiry_date"));
        out.put("retention_until", doc.get("retention_until"));
        out.put("legal_hold", Support.boolVal(doc, "legal_hold"));
        out.put("checked_out_by", doc.get("checked_out_by"));
        out.put("checked_out_by_name", doc.get("checked_out_by_name"));
        out.put("checked_out_at", doc.get("checked_out_at"));
        out.put("esign", doc.get("esign"));
        out.put("deleted_at", doc.get("deleted_at"));
        out.put("deleted_by_name", doc.get("deleted_by_name"));
        out.put("archived_at", doc.get("archived_at"));
        out.put("created_at", doc.get("created_at") == null ? "" : doc.get("created_at"));
        out.put("updated_at", doc.get("updated_at") == null ? "" : doc.get("updated_at"));
        out.put("published_at", doc.get("published_at"));
        out.put("duplicate_flag", !Support.str(doc, "duplicate_of").isEmpty());
        out.put("permissions", perm);
        if (detail) {
            out.put("ocr_text", Support.str(doc, "ocr_text"));
            out.put("owner_email", owner == null ? "" : Support.str(owner, "email"));
            out.put("approved_by_name", doc.get("approved_by_name"));
            out.put("approved_at", doc.get("approved_at"));
            out.put("legal_hold_reason", doc.get("legal_hold_reason"));
            out.put("legal_hold_at", doc.get("legal_hold_at"));
            out.put("legal_hold_by", doc.get("legal_hold_by"));
            out.put("scan_detail", Support.str(doc, "scan_detail"));
            boolean staff = Support.boolVal(perm, "is_admin") || Support.boolVal(perm, "is_staff");
            out.put("duplicate_of", staff ? doc.get("duplicate_of") : null);
        }
        return out;
    }

    static Map<String, Object> presentVersion(Map<String, Object> v) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", Support.str(v, "key"));
        out.put("version_no", Support.lng(v, "version_no", 1));
        out.put("original_name", Support.str(v, "original_name"));
        out.put("mime", Support.str(v, "mime"));
        out.put("extension", Support.str(v, "extension"));
        out.put("size", Support.lng(v, "size", 0));
        out.put("sha256", Support.str(v, "sha256"));
        out.put("uploaded_by", Support.str(v, "uploaded_by"));
        out.put("uploaded_by_name", Support.str(v, "uploaded_by_name").isEmpty() ? "Unknown" : v.get("uploaded_by_name"));
        out.put("note", Support.str(v, "note"));
        out.put("ocr_status", Support.str(v, "ocr_status").isEmpty() ? "unavailable" : v.get("ocr_status"));
        out.put("scan_status", Support.str(v, "scan_status").isEmpty() ? "basic_clean" : v.get("scan_status"));
        out.put("created_at", v.get("created_at") == null ? "" : v.get("created_at"));
        return out;
    }

    private static Map<String, Object> presentComment(Map<String, Object> c, Map<String, Object> viewer) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", Support.str(c, "key"));
        out.put("user_id", Support.str(c, "user_id"));
        out.put("author_name", Support.str(c, "author_name").isEmpty() ? "Unknown" : c.get("author_name"));
        out.put("body", Support.str(c, "body"));
        out.put("page", c.get("page") == null ? null : Support.lng(c, "page", 0));
        out.put("anchor_text", Support.str(c, "anchor_text"));
        out.put("created_at", c.get("created_at") == null ? "" : c.get("created_at"));
        out.put("can_delete", Support.str(c, "user_id").equals(Support.str(viewer, "key")) || "admin".equals(Support.str(viewer, "role")));
        return out;
    }

    private static Map<String, Object> presentShare(Map<String, Object> s) {
        Map<String, Object> target = Store.get().get("users", Support.str(s, "shared_with"));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", Support.str(s, "key"));
        out.put("user_id", Support.str(s, "shared_with"));
        String name = target != null && !Support.str(target, "name").isEmpty() ? Support.str(target, "name")
            : (!Support.str(s, "shared_with_name").isEmpty() ? Support.str(s, "shared_with_name") : "Unknown");
        out.put("name", name);
        String email = target != null && !Support.str(target, "email").isEmpty() ? Support.str(target, "email") : Support.str(s, "shared_with_email");
        out.put("email", email);
        out.put("avatar_color", target != null && !Support.str(target, "avatar_color").isEmpty() ? target.get("avatar_color") : "#5d6b62");
        out.put("permission", Support.str(s, "permission").isEmpty() ? "view" : s.get("permission"));
        out.put("created_at", s.get("created_at") == null ? "" : s.get("created_at"));
        return out;
    }

    static Map<String, Object> buildDocDetail(Map<String, Object> doc, Map<String, Object> user, List<Map<String, Object>> shares) {
        Store store = Store.get();
        if (shares == null) shares = store.all("shares");
        Map<String, Object> perm = DocumentService.assertCanView(user, doc, shares);
        String docId = Support.str(doc, "key");

        List<Map<String, Object>> versions = new ArrayList<>();
        for (Map<String, Object> v : store.all("versions")) if (Support.str(v, "document_id").equals(docId)) versions.add(v);
        versions.sort((a, b) -> Long.compare(Support.lng(b, "version_no", 0), Support.lng(a, "version_no", 0)));
        List<Map<String, Object>> comments = new ArrayList<>();
        for (Map<String, Object> c : store.all("comments")) if (Support.str(c, "document_id").equals(docId)) comments.add(c);
        comments.sort(Comparator.comparing(c -> Support.str(c, "created_at")));
        List<Map<String, Object>> shareRows = new ArrayList<>();
        for (Map<String, Object> s : shares) if (Support.str(s, "document_id").equals(docId)) shareRows.add(s);
        shareRows.sort(Comparator.comparing(s -> Support.str(s, "created_at")));

        boolean canSeeShares = Support.boolVal(perm, "can_share") || Support.boolVal(perm, "is_admin") || Support.boolVal(perm, "is_staff");
        List<Object> pv = new ArrayList<>(), pc = new ArrayList<>(), ps = new ArrayList<>(), pa = new ArrayList<>();
        for (Map<String, Object> v : versions) pv.add(presentVersion(v));
        for (Map<String, Object> c : comments) pc.add(presentComment(c, user));
        if (canSeeShares) for (Map<String, Object> s : shareRows) ps.add(presentShare(s));
        if (Support.boolVal(perm, "can_view_activity")) for (Map<String, Object> l : Audit.forEntity("document", docId, 60)) pa.add(Audit.present(l));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("document", presentDoc(doc, user, true, shares));
        out.put("permissions", perm);
        out.put("versions", pv);
        out.put("comments", pc);
        out.put("shares", ps);
        out.put("activity", pa);
        return out;
    }

    private static Http.Resp respondDoc(Map<String, Object> doc, Map<String, Object> user, String message) {
        return Http.Resp.json(Support.obj("message", message, "data", buildDocDetail(doc, user, null)));
    }

    private static Map<String, Object> docForUser(Http.Req req, String id) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        Map<String, Object> doc = DocumentService.find(id);
        DocumentService.assertCanView(user, doc, Store.get().all("shares"));
        return doc;
    }

    // ---- list -------------------------------------------------------------

    private static int naturalCompare(String a, String b) {
        a = a == null ? "" : a;
        b = b == null ? "" : b;
        int i = 0, j = 0;
        while (i < a.length() && j < b.length()) {
            char ca = a.charAt(i), cb = b.charAt(j);
            if (Character.isDigit(ca) && Character.isDigit(cb)) {
                int si = i, sj = j;
                while (i < a.length() && Character.isDigit(a.charAt(i))) i++;
                while (j < b.length() && Character.isDigit(b.charAt(j))) j++;
                String na = a.substring(si, i).replaceFirst("^0+(?!$)", ""), nb = b.substring(sj, j).replaceFirst("^0+(?!$)", "");
                if (na.length() != nb.length()) return Integer.compare(na.length(), nb.length());
                int c = na.compareTo(nb);
                if (c != 0) return c;
            } else {
                char la = Character.toLowerCase(ca), lb = Character.toLowerCase(cb);
                if (la != lb) return Character.compare(la, lb);
                i++;
                j++;
            }
        }
        return Integer.compare(a.length() - i, b.length() - j);
    }

    public static Http.Resp listDocuments(Http.Req req, String[] args) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        Store store = Store.get();
        List<Map<String, Object>> shares = store.all("shares");
        String scope = req.q("scope", "mine").trim().toLowerCase(Locale.ROOT);
        if (!List.of("mine", "shared", "trash", "all", "archived", "folder").contains(scope)) throw new ApiException("Invalid document scope.", 422, "invalid_scope");
        String role = Support.str(user, "role");
        boolean isAdmin = role.equals("admin"), isStaff = role.equals("staff");
        if (scope.equals("all") && !isAdmin && !isStaff) throw new ApiException("You do not have permission to view all documents.", 403, "forbidden");

        String q = req.q("q").trim().toLowerCase(Locale.ROOT);
        String category = req.q("category", req.q("category_id")).trim();
        String folder = req.q("folder", req.q("folder_id")).trim();
        String tag = req.q("tag").trim().toLowerCase(Locale.ROOT);
        String status = req.q("status").trim();
        String type = req.q("type").trim().toLowerCase(Locale.ROOT);
        String from = req.q("date_from", req.q("from")).trim();
        String to = req.q("date_to", req.q("to")).trim();
        String ownerFilter = req.q("owner").trim().toLowerCase(Locale.ROOT);
        String hold = req.q("legal_hold").trim();
        boolean includeArchived = Support.filterBool(req.q("include_archived", ""));
        String sortRaw = req.q("sort", "updated").trim();
        if (sortRaw.isEmpty()) sortRaw = "updated";
        final String sort = sortRaw;
        String order = req.q("order", "desc").trim().equalsIgnoreCase("asc") ? "asc" : "desc";
        int page = (int) Math.max(1, Support.parseLong(req.q("page", "1"), 1));
        int perPage = (int) Math.max(1, Math.min(60, Support.parseLong(req.q("per_page", "12"), 12)));
        List<String> terms = new ArrayList<>();
        if (!q.isEmpty()) for (String t : q.split("\\s+")) if (!t.isEmpty()) terms.add(t);

        Map<String, Map<String, Object>> catMap = new LinkedHashMap<>();
        for (Map<String, Object> c : store.all("categories")) catMap.put(Support.str(c, "key"), c);
        Map<String, Map<String, Object>> folderMap = new LinkedHashMap<>();
        for (Map<String, Object> f : store.all("folders")) folderMap.put(Support.str(f, "key"), f);
        Map<String, Map<String, Object>> userMap = new LinkedHashMap<>();
        for (Map<String, Object> u : store.all("users")) userMap.put(Support.str(u, "key"), u);

        List<Map<String, Object>> filtered = new ArrayList<>();
        for (Map<String, Object> doc : store.all("documents")) {
            Map<String, Object> perm = DocumentService.permissions(user, doc, shares);
            if (!Support.boolVal(perm, "can_view")) continue;
            boolean isOwner = Support.str(doc, "owner_id").equals(Support.str(user, "key"));
            boolean deleted = !Support.str(doc, "deleted_at").isEmpty();
            boolean archived = !Support.str(doc, "archived_at").isEmpty();
            switch (scope) {
                case "mine":
                    if (!isOwner || deleted || (!includeArchived && archived)) continue;
                    break;
                case "shared":
                    if (deleted || (!includeArchived && archived) || isOwner || Support.str(perm, "share_permission").isEmpty() && perm.get("share_permission") == null) continue;
                    break;
                case "trash":
                    if (!deleted) continue;
                    break;
                case "archived":
                    if (deleted || !archived || (!isOwner && !isAdmin && !isStaff)) continue;
                    break;
                case "folder":
                case "all":
                    if (deleted || (!includeArchived && archived)) continue;
                    break;
                default:
                    break;
            }
            if (!category.isEmpty() && !category.equals(Support.str(doc, "category_id"))) continue;
            if (!folder.isEmpty()) {
                if (folder.equals("none") || folder.equals("null")) { if (!Support.str(doc, "folder_id").isEmpty()) continue; }
                else if (!folder.equals(Support.str(doc, "folder_id"))) continue;
            }
            if (!tag.isEmpty()) {
                boolean found = false;
                for (String t : Support.strList(doc, "tags")) if (t.toLowerCase(Locale.ROOT).equals(tag)) { found = true; break; }
                if (!found) continue;
            }
            if (!status.isEmpty() && !status.equals(Support.str(doc, "status"))) continue;
            if (!type.isEmpty() && !type.equals(Support.str(doc, "extension"))) continue;
            String createdDay = Support.str(doc, "created_at");
            if (createdDay.length() > 10) createdDay = createdDay.substring(0, 10);
            if (!from.isEmpty() && createdDay.compareTo(from) < 0) continue;
            if (!to.isEmpty() && createdDay.compareTo(to) > 0) continue;
            if (!hold.isEmpty()) {
                boolean wantHold = Support.filterBool(hold);
                if (Support.boolVal(doc, "legal_hold") != wantHold) continue;
            }
            Map<String, Object> owner = userMap.get(Support.str(doc, "owner_id"));
            if (!ownerFilter.isEmpty()) {
                String on = owner == null ? "" : Support.str(owner, "name").toLowerCase(Locale.ROOT);
                String oe = owner == null ? "" : Support.str(owner, "email").toLowerCase(Locale.ROOT);
                if (!on.contains(ownerFilter) && !oe.contains(ownerFilter)) continue;
            }
            if (!terms.isEmpty()) {
                Map<String, Object> cat = catMap.get(Support.str(doc, "category_id"));
                Map<String, Object> fld = folderMap.get(Support.str(doc, "folder_id"));
                String haystack = String.join(" ",
                    Support.str(doc, "title"), Support.str(doc, "description"), Support.str(doc, "original_name"),
                    String.join(" ", Support.strList(doc, "tags")), Support.str(doc, "ocr_text"),
                    owner == null ? "" : Support.str(owner, "name"), owner == null ? "" : Support.str(owner, "email"),
                    cat == null ? "" : Support.str(cat, "name"), fld == null ? "" : Support.str(fld, "name")).toLowerCase(Locale.ROOT);
                boolean allFound = true;
                for (String term : terms) if (!haystack.contains(term)) { allFound = false; break; }
                if (!allFound) continue;
            }
            filtered.add(doc);
        }

        int dir = order.equals("asc") ? 1 : -1;
        filtered.sort((a, b) -> {
            switch (sort) {
                case "title": return dir * naturalCompare(Support.str(a, "title"), Support.str(b, "title"));
                case "created": return dir * Support.str(a, "created_at").compareTo(Support.str(b, "created_at"));
                case "size": return dir * Long.compare(Support.lng(a, "size", 0), Support.lng(b, "size", 0));
                case "expiry": {
                    String ea = Support.str(a, "expiry_date"); if (ea.isEmpty()) ea = "9999-12-31";
                    String eb = Support.str(b, "expiry_date"); if (eb.isEmpty()) eb = "9999-12-31";
                    return dir * ea.compareTo(eb);
                }
                default: return dir * Support.str(a, "updated_at").compareTo(Support.str(b, "updated_at"));
            }
        });

        int total = filtered.size();
        int pages = Math.max(1, (int) Math.ceil(total / (double) perPage));
        if (page > pages) page = pages;
        int startIdx = (page - 1) * perPage;
        List<Map<String, Object>> slice = startIdx >= total ? new ArrayList<>() : filtered.subList(startIdx, Math.min(total, startIdx + perPage));
        List<Object> items = new ArrayList<>();
        for (Map<String, Object> doc : slice) items.add(presentDoc(doc, user, false, shares));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("items", items);
        out.put("total", (long) total);
        out.put("page", (long) page);
        out.put("per_page", (long) perPage);
        out.put("pages", (long) pages);
        out.put("scope", scope);
        return Http.Resp.json(out);
    }

    // ---- upload / CRUD ----------------------------------------------------

    private static Map<String, Object> metaFromForm(Map<String, String> form) {
        Map<String, Object> meta = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : form.entrySet()) {
            String v = e.getValue();
            if (e.getKey().equals("tags")) {
                meta.put("tags", v);
            } else if (e.getKey().equals("auto_tag") || e.getKey().equals("auto_categorize")) {
                meta.put(e.getKey(), Support.filterBool(v));
            } else {
                meta.put(e.getKey(), v);
            }
        }
        return meta;
    }

    public static Http.Resp uploadDocument(Http.Req req, String[] args) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        Http.UploadedFile file = req.files.get("file");
        if (file == null) throw new ApiException("Choose a file to upload.", 422, "file_missing", Support.obj("field", "file"));
        Map<String, Object> doc = DocumentService.createFromPath(req.ctx, user, file.data, file.filename, metaFromForm(req.form), new LinkedHashMap<>());
        return respondDoc(doc, user, "Document uploaded as a draft.");
    }

    public static Http.Resp getDocument(Http.Req req, String[] args) {
        Map<String, Object> doc = docForUser(req, args[0]);
        Map<String, Object> user = Auth.requireUser(req.ctx);
        return Http.Resp.json(Support.obj("data", buildDocDetail(doc, user, null)));
    }

    public static Http.Resp updateDocument(Http.Req req, String[] args) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        Map<String, Object> doc = DocumentService.find(args[0]);
        Map<String, Object> updated = DocumentService.updateDetails(req.ctx, user, doc, req.json());
        return respondDoc(updated, user, "Document details saved.");
    }

    public static Http.Resp deleteDocument(Http.Req req, String[] args) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        Map<String, Object> doc = DocumentService.find(args[0]);
        Map<String, Object> body = req.json();
        Map<String, Object> updated = DocumentService.softDelete(req.ctx, user, doc, Support.str(body, "reason"));
        return respondDoc(updated, user, "Document moved to trash.");
    }

    public static Http.Resp restoreDocument(Http.Req req, String[] args) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        Map<String, Object> doc = DocumentService.find(args[0]);
        Map<String, Object> updated = DocumentService.restore(req.ctx, user, doc);
        return respondDoc(updated, user, "Document restored.");
    }

    public static Http.Resp forceDeleteDocument(Http.Req req, String[] args) {
        Map<String, Object> admin = Api.requireAdmin(req);
        Map<String, Object> doc = DocumentService.find(args[0]);
        DocumentService.purgeDocument(doc, admin, true, "document.purge", "manual", req.ctx.ip, req.ctx.userAgent);
        return Http.Resp.json(Support.obj("message", "Document permanently deleted.", "id", args[0]));
    }

    public static Http.Resp uploadVersion(Http.Req req, String[] args) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        Map<String, Object> doc = DocumentService.find(args[0]);
        Http.UploadedFile file = req.files.get("file");
        if (file == null) throw new ApiException("Choose a file first.", 422, "file_missing", Support.obj("field", "file"));
        Map<String, Object> updated = DocumentService.addVersion(req.ctx, user, doc, file.data, file.filename, req.form.getOrDefault("note", ""));
        return respondDoc(updated, user, "New version uploaded.");
    }

    public static Http.Resp rollbackVersion(Http.Req req, String[] args) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        Map<String, Object> doc = DocumentService.find(args[0]);
        Map<String, Object> updated = DocumentService.restoreVersion(req.ctx, user, doc, args[1]);
        return respondDoc(updated, user, "Version rolled back. A new version was created from the old file.");
    }

    public static Http.Resp compareVersions(Http.Req req, String[] args) {
        Map<String, Object> doc = docForUser(req, args[0]);
        Store store = Store.get();
        String fromId = req.q("from").trim(), toId = req.q("to").trim();
        Map<String, Object> from = store.get("versions", fromId), to = store.get("versions", toId);
        if (from == null || to == null || !Support.str(from, "document_id").equals(Support.str(doc, "key")) || !Support.str(to, "document_id").equals(Support.str(doc, "key"))) {
            throw new ApiException("Choose two versions of this document to compare.", 422, "invalid_version");
        }
        String oldText = Support.str(from, "ocr_text"), newText = Support.str(to, "ocr_text");
        boolean available = !oldText.trim().isEmpty() || !newText.trim().isEmpty();
        List<Map<String, Object>> diff = available ? Analyzer.diffLines(oldText, newText, 260) : new ArrayList<>();
        long added = diff.stream().filter(l -> "add".equals(Support.str(l, "type"))).count();
        long removed = diff.stream().filter(l -> "del".equals(Support.str(l, "type"))).count();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("document_id", Support.str(doc, "key"));
        data.put("from", presentVersion(from));
        data.put("to", presentVersion(to));
        data.put("text_available", available);
        data.put("diff", diff);
        data.put("added", added);
        data.put("removed", removed);
        data.put("message", available ? "" : "No extracted text is stored for these versions, so only file details can be compared.");
        return Http.Resp.json(Support.obj("data", data));
    }

    private static Http.Resp streamDocVersion(Http.Req req, String id, String vid, boolean inline) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        Map<String, Object> doc = docForUser(req, id);
        Map<String, Object> perm = DocumentService.permissions(user, doc, null);
        if (!Support.boolVal(perm, "can_download")) throw new ApiException("You do not have permission to download this document.", 403, "forbidden");
        String versionId = vid != null && !vid.isEmpty() ? vid : Support.str(doc, "current_version_id");
        Map<String, Object> version = Store.get().get("versions", versionId);
        if (version == null || !Support.str(version, "document_id").equals(Support.str(doc, "key"))) throw new ApiException("Version not found.", 404, "not_found");
        Path path = DocumentService.blobPath(Support.str(version, "stored_name"));
        if (!Files.isRegularFile(path)) throw new ApiException("The stored file is missing.", 500, "file_missing");
        byte[] raw;
        try { raw = Crypto.decrypt(Files.readAllBytes(path)); } catch (IOException e) { throw new ApiException("The stored file is missing.", 500, "file_missing"); }
        String ext = Support.str(version, "extension").toLowerCase(Locale.ROOT);
        String mime = Support.str(version, "mime").isEmpty() ? "application/octet-stream" : Support.str(version, "mime");
        String filename = Support.str(version, "original_name").isEmpty() ? "document." + ext : Support.str(version, "original_name");
        Audit.log(user, inline ? "document.preview" : "document.download", "document", Support.str(doc, "key"),
            Support.obj("title", Support.str(doc, "title"), "version", Support.lng(version, "version_no", 1), "filename", filename), null, req.ctx.ip, req.ctx.userAgent);
        if (inline) {
            if (List.of("pdf", "png", "jpg", "jpeg", "webp").contains(ext)) return Http.Resp.bytes(raw, filename, mime, true);
            String text = Support.str(version, "ocr_text");
            if (text.isEmpty() && List.of("txt", "md", "csv").contains(ext)) text = new String(raw, StandardCharsets.UTF_8);
            return Http.Resp.bytes((text.isEmpty() ? "Preview is not available for this file type. Download the file to open it." : text).getBytes(StandardCharsets.UTF_8), filename + ".txt", "text/plain; charset=utf-8", true);
        }
        return Http.Resp.bytes(raw, filename, mime, false);
    }

    public static Http.Resp downloadDocument(Http.Req req, String[] args) { return streamDocVersion(req, args[0], null, false); }
    public static Http.Resp previewDocument(Http.Req req, String[] args) { return streamDocVersion(req, args[0], null, true); }
    public static Http.Resp downloadVersion(Http.Req req, String[] args) { return streamDocVersion(req, args[0], args[1], false); }
    public static Http.Resp previewVersion(Http.Req req, String[] args) { return streamDocVersion(req, args[0], args[1], true); }

    public static Http.Resp workflowDocument(Http.Req req, String[] args) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        Map<String, Object> doc = DocumentService.find(args[0]);
        Map<String, Object> body = req.json();
        String action = Support.str(body, "action");
        Map<String, Object> updated = DocumentService.workflow(req.ctx, user, doc, action, Support.str(body, "note"));
        Map<String, String> messages = Map.of("submit", "Document submitted for review.", "approve", "Document approved.",
            "reject", "Document rejected with your note.", "publish", "Document published.");
        String msg = messages.getOrDefault(action.toLowerCase(Locale.ROOT), "Workflow updated.");
        return respondDoc(updated, user, msg);
    }

    public static Http.Resp addComment(Http.Req req, String[] args) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        Map<String, Object> doc = DocumentService.find(args[0]);
        DocumentService.assertCanView(user, doc, null);
        Map<String, Object> body = req.json();
        DocumentService.addComment(req.ctx, user, doc, Support.str(body, "body"), body.get("page"), Support.str(body, "anchor_text"));
        return respondDoc(DocumentService.find(args[0]), user, "Comment added.");
    }

    public static Http.Resp deleteComment(Http.Req req, String[] args) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        Map<String, Object> doc = DocumentService.find(args[0]);
        DocumentService.assertCanView(user, doc, null);
        DocumentService.deleteComment(req.ctx, user, doc, args[1]);
        return respondDoc(DocumentService.find(args[0]), user, "Comment deleted.");
    }

    public static Http.Resp checkoutDocument(Http.Req req, String[] args) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        Map<String, Object> updated = DocumentService.checkout(req.ctx, user, DocumentService.find(args[0]));
        return respondDoc(updated, user, "Document checked out. You can now edit it.");
    }

    public static Http.Resp checkinDocument(Http.Req req, String[] args) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        Map<String, Object> updated = DocumentService.checkin(req.ctx, user, DocumentService.find(args[0]));
        return respondDoc(updated, user, "Document checked in.");
    }

    public static Http.Resp shareDocument(Http.Req req, String[] args) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        Map<String, Object> doc = DocumentService.find(args[0]);
        Map<String, Object> body = req.json();
        DocumentService.shareDocument(req.ctx, user, doc, Support.str(body, "email"), body.containsKey("permission") ? Support.str(body, "permission") : "view");
        return respondDoc(DocumentService.find(args[0]), user, "Sharing updated.");
    }

    public static Http.Resp removeShare(Http.Req req, String[] args) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        Map<String, Object> doc = DocumentService.find(args[0]);
        DocumentService.removeShare(req.ctx, user, doc, args[1]);
        return respondDoc(DocumentService.find(args[0]), user, "Access removed.");
    }

    public static Http.Resp legalHoldDocument(Http.Req req, String[] args) {
        Map<String, Object> admin = Api.requireAdmin(req);
        Map<String, Object> doc = DocumentService.find(args[0]);
        Map<String, Object> body = req.json();
        boolean hold = Support.filterBool(body.get("hold"));
        Map<String, Object> updated = DocumentService.setLegalHold(req.ctx, admin, doc, hold, Support.str(body, "reason"));
        return respondDoc(updated, admin, hold ? "Legal hold applied." : "Legal hold released.");
    }

    public static Http.Resp esignDocument(Http.Req req, String[] args) {
        Map<String, Object> user = Auth.requireUser(req.ctx);
        Map<String, Object> doc = DocumentService.find(args[0]);
        Map<String, Object> body = req.json();
        Map<String, Object> updated = DocumentService.esign(req.ctx, user, doc, Support.str(body, "name"), Support.filterBool(body.get("consent")));
        return respondDoc(updated, user, "Document signed electronically.");
    }

    public static Http.Resp summaryDocument(Http.Req req, String[] args) {
        Map<String, Object> doc = docForUser(req, args[0]);
        String text = Support.str(doc, "ocr_text");
        String summary = Support.str(doc, "summary").trim();
        if (summary.isEmpty()) summary = Analyzer.summary(text.isEmpty() ? Support.str(doc, "description") : text, 420);
        long words = 0;
        if (!text.isEmpty()) {
            Matcher m = Pattern.compile("[\\p{L}\\p{N}]+").matcher(text);
            while (m.find()) words++;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("summary", summary.isEmpty() ? "Not enough text to summarize. Add a description or upload a text-based file." : summary);
        data.put("keywords", Analyzer.keywordTags(Support.str(doc, "title") + " " + text, 6));
        data.put("sensitive_flags", new ArrayList<Object>(Support.listVal(doc, "sensitive_flags")));
        data.put("word_count", words);
        data.put("ocr_status", Support.str(doc, "ocr_status").isEmpty() ? "unavailable" : doc.get("ocr_status"));
        data.put("mode", "extractive-local");
        return Http.Resp.json(Support.obj("data", data));
    }

    public static Http.Resp askDocument(Http.Req req, String[] args) {
        Map<String, Object> doc = docForUser(req, args[0]);
        Map<String, Object> body = req.json();
        String question = Support.cleanStr(body.get("question"), 500);
        if (question.codePointCount(0, question.length()) < 2) throw new ApiException("Type a question about the document.", 422, "question_required", Support.obj("field", "question"));
        Map<String, Object> answer = Analyzer.ask(Support.str(doc, "ocr_text"), question);
        answer.put("question", question);
        return Http.Resp.json(Support.obj("data", answer));
    }

    public static Http.Resp activityDocument(Http.Req req, String[] args) {
        Map<String, Object> doc = docForUser(req, args[0]);
        Map<String, Object> user = Auth.requireUser(req.ctx);
        Map<String, Object> perm = DocumentService.permissions(user, doc, null);
        if (!Support.boolVal(perm, "can_view_activity")) throw new ApiException("Activity is visible to the owner, staff, and admins.", 403, "forbidden");
        List<Object> items = new ArrayList<>();
        for (Map<String, Object> l : Audit.forEntity("document", Support.str(doc, "key"), 100)) items.add(Audit.present(l));
        return Http.Resp.json(Support.obj("items", items));
    }
}
