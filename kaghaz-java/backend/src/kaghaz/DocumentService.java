package kaghaz;

import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** Core document, version, workflow, sharing and retention logic. */
public final class DocumentService {
    private DocumentService() {}

    public static Path filesDir() { return Config.storage("files"); }

    public static Path blobPath(String storedName) {
        if (storedName == null || !storedName.matches("^[A-Za-z0-9_.-]+\\.enc$") || storedName.contains("..")) {
            throw new RuntimeException("Invalid stored file name.");
        }
        return filesDir().resolve(storedName);
    }

    public static Map<String, Object> find(String id) {
        Map<String, Object> doc = Store.get().get("documents", id);
        if (doc == null) throw new ApiException("Document not found.", 404, "not_found");
        return doc;
    }

    public static Map<String, Object> version(String id) {
        Map<String, Object> v = Store.get().get("versions", id);
        if (v == null) throw new ApiException("Version not found.", 404, "not_found");
        return v;
    }

    public static long storageLimitFor(Map<String, Object> user) {
        Map<String, Object> settings = Support.settings();
        long bytes = Support.lng(user, "storage_limit_bytes", 0);
        return bytes > 0 ? bytes : Support.lng(settings, "default_storage_limit_mb", 102400) * 1024 * 1024;
    }

    public static long storageUsed(String userId) {
        long used = 0;
        for (Map<String, Object> doc : Store.get().all("documents")) {
            if (Support.str(doc, "owner_id").equals(userId)) {
                used += doc.containsKey("total_size") ? Support.lng(doc, "total_size", 0) : Support.lng(doc, "size", 0);
            }
        }
        return used;
    }

    public static String sharedPermission(String docId, String userId, List<Map<String, Object>> shares) {
        if (shares == null) shares = Store.get().all("shares");
        String found = null;
        for (Map<String, Object> share : shares) {
            if (Support.str(share, "document_id").equals(docId) && Support.str(share, "shared_with").equals(userId)) {
                found = "edit".equals(Support.str(share, "permission")) ? "edit" : "view";
                if ("edit".equals(found)) break;
            }
        }
        return found;
    }

    public static Map<String, Object> permissions(Map<String, Object> user, Map<String, Object> doc, List<Map<String, Object>> shares) {
        String role = Support.str(user, "role");
        if (role.isEmpty()) role = "user";
        boolean isAdmin = role.equals("admin");
        boolean isStaff = role.equals("staff");
        boolean isOwner = Support.str(doc, "owner_id").equals(Support.str(user, "key"));
        String share = isOwner ? null : sharedPermission(Support.str(doc, "key"), Support.str(user, "key"), shares);
        boolean deleted = doc.get("deleted_at") != null && !Support.str(doc, "deleted_at").isEmpty();
        boolean archived = doc.get("archived_at") != null && !Support.str(doc, "archived_at").isEmpty();
        boolean canView;
        if (deleted) canView = isOwner || isAdmin;
        else canView = isOwner || isAdmin || isStaff || share != null;
        boolean sharedEdit = "edit".equals(share);
        boolean canEdit = !deleted && (isOwner || isAdmin || sharedEdit);
        boolean lockedByOther = !Support.str(doc, "checked_out_by").isEmpty() && !Support.str(doc, "checked_out_by").equals(Support.str(user, "key"));
        boolean checkedOutByMe = !Support.str(doc, "checked_out_by").isEmpty() && Support.str(doc, "checked_out_by").equals(Support.str(user, "key"));

        Map<String, Object> p = new LinkedHashMap<>();
        p.put("is_owner", isOwner);
        p.put("is_admin", isAdmin);
        p.put("is_staff", isStaff);
        p.put("share_permission", share);
        p.put("can_view", canView);
        p.put("can_download", canView);
        p.put("can_edit", canEdit && !lockedByOther);
        p.put("can_edit_raw", canEdit);
        p.put("can_comment", !deleted && canView);
        p.put("can_delete", (isOwner || isAdmin) && !deleted);
        p.put("can_restore", (isOwner || isAdmin) && deleted);
        p.put("can_force_delete", isAdmin && deleted && !Support.boolVal(doc, "legal_hold"));
        p.put("can_approve", !deleted && (isAdmin || isStaff));
        p.put("can_publish", !deleted && (isAdmin || isStaff || canEdit));
        p.put("can_share", !deleted && (isOwner || isAdmin));
        p.put("can_checkout", canEdit);
        p.put("can_sign", canEdit && !deleted && !lockedByOther);
        p.put("can_manage_hold", isAdmin && !deleted);
        p.put("can_view_activity", isOwner || isAdmin || isStaff);
        p.put("deleted", deleted);
        p.put("archived", archived);
        p.put("locked_by_other", lockedByOther);
        p.put("checked_out_by_me", checkedOutByMe);
        p.put("shared_edit", sharedEdit);
        return p;
    }

    public static Map<String, Object> assertCanView(Map<String, Object> user, Map<String, Object> doc, List<Map<String, Object>> shares) {
        Map<String, Object> perm = permissions(user, doc, shares);
        if (!Support.boolVal(perm, "can_view")) throw new ApiException("Document not found.", 404, "not_found");
        return perm;
    }

    public static void assertUnlocked(Map<String, Object> user, Map<String, Object> doc, Map<String, Object> perm) {
        if (!Support.boolVal(perm, "can_edit_raw")) throw new ApiException("You do not have permission to edit this document.", 403, "forbidden");
        if (Support.boolVal(perm, "locked_by_other")) {
            Map<String, Object> holder = Store.get().get("users", Support.str(doc, "checked_out_by"));
            String name = holder == null || Support.str(holder, "name").isEmpty() ? "another user" : Support.str(holder, "name");
            throw new ApiException("This document is checked out by " + name + ". Ask them to check it in first.", 423, "locked", Support.obj("checked_out_by", name));
        }
    }

    public static String retentionUntil(String createdAt, Map<String, Object> category) {
        long months = category == null ? 0 : Support.lng(category, "retention_months", 0);
        if (months <= 0) return null;
        Instant base = Support.parseIso(createdAt);
        if (base == null) return null;
        // DateTimeImmutable("+N months") keeps the day of month and overflows into the next month.
        ZonedDateTime z = base.atZone(ZoneOffset.UTC);
        LocalDate d = z.toLocalDate();
        int totalMonths = d.getYear() * 12 + (d.getMonthValue() - 1) + (int) months;
        int year = Math.floorDiv(totalMonths, 12);
        int month = Math.floorMod(totalMonths, 12) + 1;
        LocalDate target = LocalDate.of(year, month, 1).plusDays(d.getDayOfMonth() - 1L);
        ZonedDateTime out = target.atTime(z.toLocalTime()).atZone(ZoneOffset.UTC);
        return DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC).format(out.toInstant());
    }

    public static void notify(String userId, String type, String title, String body, String link) {
        if (userId == null || userId.isEmpty()) return;
        Map<String, Object> n = new LinkedHashMap<>();
        n.put("key", Support.uid("ntf"));
        n.put("user_id", userId);
        n.put("type", type);
        n.put("title", Support.mbSubstr(title, 160));
        n.put("body", Support.mbSubstr(body, 600));
        n.put("link", link);
        n.put("read_at", null);
        n.put("created_at", Support.nowIso());
        Store.get().put("notifications", n);
    }

    public static void notifyApprovers(Map<String, Object> doc, String excludeUserId) {
        for (Map<String, Object> user : Store.get().all("users")) {
            String role = Support.str(user, "role");
            if ((role.equals("admin") || role.equals("staff")) && "active".equals(Support.str(user, "status"))
                && !Support.str(user, "key").equals(excludeUserId)) {
                String title = Support.str(doc, "title").isEmpty() ? "Document" : Support.str(doc, "title");
                notify(Support.str(user, "key"), "approval", "Document awaiting review", "\"" + title + "\" is ready for review.", Support.str(doc, "key"));
            }
        }
    }

    public static void notifyInterested(Map<String, Object> doc, String actorId, String type, String title, String body) {
        Set<String> recipients = new LinkedHashSet<>();
        recipients.add(Support.str(doc, "owner_id"));
        for (Map<String, Object> share : Store.get().all("shares")) {
            if (Support.str(share, "document_id").equals(Support.str(doc, "key"))) recipients.add(Support.str(share, "shared_with"));
        }
        for (String uid : recipients) {
            if (!uid.isEmpty() && !uid.equals(actorId)) notify(uid, type, title, body, Support.str(doc, "key"));
        }
    }

    public static Map<String, Object> createFromPath(Ctx ctx, Map<String, Object> actor, byte[] source, String originalName,
                                                     Map<String, Object> meta, Map<String, Object> options) {
        Store store = Store.get();
        Map<String, Object> settings = Support.settings();
        if (meta == null) meta = new LinkedHashMap<>();
        if (options == null) options = new LinkedHashMap<>();
        Map<String, Object> owner = options.get("owner") instanceof Map ? Support.asMap(options.get("owner")) : actor;
        boolean skipQuota = Support.boolVal(options, "skip_quota");
        boolean skipDuplicate = Support.boolVal(options, "skip_duplicate");

        FileInspector.Inspected info = FileInspector.inspect(source, originalName, settings);
        String docId = Support.uid("doc");
        String storedName = docId + "_v1.enc";
        Path blobPath = blobPath(storedName);
        boolean blobWritten = false;
        try {
            List<Map<String, Object>> documents = store.all("documents");
            if (!skipDuplicate) {
                for (Map<String, Object> other : documents) {
                    if (Support.str(other, "owner_id").equals(Support.str(owner, "key")) && Support.str(other, "deleted_at").isEmpty()
                        && Crypto.hashEquals(Support.str(other, "sha256"), info.sha256)) {
                        throw new ApiException("This file is already in your documents as \"" + Support.str(other, "title") + "\".", 409, "duplicate_file",
                            Support.obj("duplicate_of", Support.obj("id", Support.str(other, "key"), "title", Support.str(other, "title"))));
                    }
                }
            }
            String duplicateOther = null;
            for (Map<String, Object> other : documents) {
                if (!Support.str(other, "owner_id").equals(Support.str(owner, "key")) && Support.str(other, "deleted_at").isEmpty()
                    && Crypto.hashEquals(Support.str(other, "sha256"), info.sha256)) {
                    duplicateOther = Support.str(other, "key");
                    break;
                }
            }
            if (!skipQuota) assertQuota(owner, info.size);

            List<Map<String, Object>> categories = store.all("categories");
            Map<String, Map<String, Object>> catMap = new LinkedHashMap<>();
            for (Map<String, Object> cat : categories) catMap.put(Support.str(cat, "key"), cat);
            String categoryId = Support.cleanStr(meta.get("category_id"), 60);
            if (categoryId.isEmpty()) categoryId = null;
            if (categoryId != null && !catMap.containsKey(categoryId)) {
                throw new ApiException("Choose a valid category.", 422, "invalid_category", Support.obj("field", "category_id"));
            }
            String folderId = validateFolder(Support.cleanStr(meta.get("folder_id"), 60), Support.str(owner, "key"));

            String title = Support.cleanStr(meta.get("title"), 180);
            if (title.isEmpty()) title = Support.fileStem(info.originalName).isEmpty() ? info.originalName : Support.fileStem(info.originalName);
            String description = Support.cleanStr(meta.get("description"), 2000);
            String expiryDate = Support.validDate(meta.get("expiry_date"));
            List<String> tags = Support.parseTags(meta.get("tags"));
            boolean autoTag = meta.containsKey("auto_tag") ? Support.filterBool(meta.get("auto_tag")) : true;
            boolean autoCategorize = meta.containsKey("auto_categorize") ? Support.filterBool(meta.get("auto_categorize")) : true;

            Map<String, Object> ocr = Ocr.extract(info.ext, info.data);
            String text = Support.str(ocr, "text");
            if (autoTag) {
                List<String> merged = new ArrayList<>(new LinkedHashSet<>(tags));
                merged.addAll(Analyzer.keywordTags(title + " " + text, 4));
                tags = new ArrayList<>(new LinkedHashSet<>(merged));
                if (tags.size() > 12) tags = new ArrayList<>(tags.subList(0, 12));
            }
            if (categoryId == null && autoCategorize) categoryId = Analyzer.autoCategory(title, text, categories);
            List<String> sensitive = Analyzer.sensitiveFlags(title + "\n" + text);
            String summary = Analyzer.summary(text.isEmpty() ? description : text, 420);
            String createdAt = Support.nowIso();
            Map<String, Object> category = categoryId != null ? catMap.get(categoryId) : null;
            String retentionUntil = retentionUntil(createdAt, category);

            Files.createDirectories(filesDir());
            Files.write(blobPath, Crypto.encrypt(info.data));
            blobWritten = true;

            String versionId = Support.uid("ver");
            String status = Support.str(options, "status");
            if (status.isEmpty()) status = "draft";
            if (!List.of("draft", "review", "approved", "published", "rejected").contains(status)) status = "draft";

            Map<String, Object> doc = new LinkedHashMap<>();
            doc.put("key", docId);
            doc.put("title", title);
            doc.put("description", description);
            doc.put("owner_id", Support.str(owner, "key"));
            doc.put("category_id", categoryId);
            doc.put("folder_id", folderId);
            doc.put("tags", tags);
            doc.put("status", status);
            doc.put("approval_note", "");
            doc.put("approved_by", null);
            doc.put("approved_at", null);
            doc.put("published_at", status.equals("published") ? createdAt : null);
            doc.put("original_name", info.originalName);
            doc.put("stored_name", storedName);
            doc.put("mime", info.mime);
            doc.put("extension", info.ext);
            doc.put("size", info.size);
            doc.put("total_size", info.size);
            doc.put("sha256", info.sha256);
            doc.put("current_version", 1L);
            doc.put("version_count", 1L);
            doc.put("current_version_id", versionId);
            doc.put("ocr_text", text);
            doc.put("ocr_status", Support.str(ocr, "status"));
            doc.put("ocr_engine", Support.str(ocr, "engine"));
            doc.put("summary", summary);
            doc.put("sensitive_flags", new ArrayList<Object>(sensitive));
            doc.put("scan_status", info.scanStatus);
            doc.put("scan_detail", info.scanDetail);
            doc.put("duplicate_of", duplicateOther);
            doc.put("expiry_date", expiryDate);
            doc.put("retention_until", retentionUntil);
            doc.put("legal_hold", false);
            doc.put("legal_hold_reason", null);
            doc.put("legal_hold_at", null);
            doc.put("legal_hold_by", null);
            doc.put("checked_out_by", null);
            doc.put("checked_out_at", null);
            doc.put("esign", null);
            doc.put("deleted_at", null);
            doc.put("deleted_by", null);
            doc.put("archived_at", null);
            doc.put("created_at", createdAt);
            doc.put("updated_at", createdAt);

            Map<String, Object> version = new LinkedHashMap<>();
            version.put("key", versionId);
            version.put("document_id", docId);
            version.put("version_no", 1L);
            version.put("original_name", info.originalName);
            version.put("stored_name", storedName);
            version.put("mime", info.mime);
            version.put("extension", info.ext);
            version.put("size", info.size);
            version.put("sha256", info.sha256);
            version.put("uploaded_by", Support.str(actor, "key"));
            version.put("uploaded_by_name", Support.str(actor, "name").isEmpty() ? "System" : Support.str(actor, "name"));
            version.put("note", "Initial upload");
            version.put("ocr_text", text);
            version.put("ocr_status", Support.str(ocr, "status"));
            version.put("ocr_engine", Support.str(ocr, "engine"));
            version.put("scan_status", info.scanStatus);
            version.put("created_at", createdAt);

            store.put("documents", doc);
            store.put("versions", version);
            Audit.log(actor, "document.upload", "document", docId, Support.obj(
                "title", title, "owner_id", Support.str(owner, "key"), "filename", info.originalName,
                "size", info.size, "version", 1L, "scan", info.scanStatus), null, ctx.ip, ctx.userAgent);
            return doc;
        } catch (RuntimeException e) {
            if (blobWritten) try { Files.deleteIfExists(blobPath); } catch (Exception ignored) {}
            throw e;
        } catch (Exception e) {
            if (blobWritten) try { Files.deleteIfExists(blobPath); } catch (Exception ignored) {}
            throw new RuntimeException(e);
        }
    }

    public static void assertQuota(Map<String, Object> owner, long additionalBytes) {
        long limit = storageLimitFor(owner);
        long used = storageUsed(Support.str(owner, "key"));
        if (used + additionalBytes > limit) {
            throw new ApiException("Storage limit reached. Used " + fmtMb(used) + " of " + fmtMb(limit) + "; this file needs " + fmtMb(additionalBytes) + " more.",
                422, "storage_limit", Support.obj("used", used, "limit", limit, "required", used + additionalBytes));
        }
    }

    private static String fmtMb(long b) {
        return String.format(Locale.ROOT, "%.1f", b / 1048576.0) + " MB";
    }

    private static String validateFolder(String folderId, String ownerId) {
        if (folderId == null || folderId.isEmpty()) return null;
        Map<String, Object> folder = Store.get().get("folders", folderId);
        if (folder == null) throw new ApiException("Choose a valid folder.", 422, "invalid_folder", Support.obj("field", "folder_id"));
        String scope = Support.str(folder, "scope");
        if (scope.isEmpty()) scope = "personal";
        if (scope.equals("global") || Support.str(folder, "owner_id").equals(ownerId)) return folderId;
        throw new ApiException("Choose a valid folder.", 422, "invalid_folder", Support.obj("field", "folder_id"));
    }

    public static Map<String, Object> addVersion(Ctx ctx, Map<String, Object> actor, Map<String, Object> doc, byte[] source, String originalName, String note) {
        Store store = Store.get();
        Map<String, Object> settings = Support.settings();
        Map<String, Object> perm = permissions(actor, doc, null);
        if (!Support.str(doc, "deleted_at").isEmpty()) throw new ApiException("Restore this document before adding a new version.", 409, "deleted");
        assertUnlocked(actor, doc, perm);
        Map<String, Object> owner = store.get("users", Support.str(doc, "owner_id"));
        if (owner == null) owner = actor;

        FileInspector.Inspected info = FileInspector.inspect(source, originalName, settings);
        String newVersionId = Support.uid("ver");
        long newNo = Support.lng(doc, "version_count", 1) + 1;
        String storedName = Support.str(doc, "key") + "_v" + newNo + "_" + Support.hex(3) + ".enc";
        Path blobPath = blobPath(storedName);
        boolean blobWritten = false;
        try {
            for (Map<String, Object> other : store.all("documents")) {
                if (!Support.str(other, "key").equals(Support.str(doc, "key")) && Support.str(other, "owner_id").equals(Support.str(doc, "owner_id"))
                    && Support.str(other, "deleted_at").isEmpty() && Crypto.hashEquals(Support.str(other, "sha256"), info.sha256)) {
                    throw new ApiException("This file is already stored in \"" + Support.str(other, "title") + "\".", 409, "duplicate_file",
                        Support.obj("duplicate_of", Support.obj("id", Support.str(other, "key"), "title", Support.str(other, "title"))));
                }
            }
            assertQuota(owner, info.size);

            Map<String, Object> ocr = Ocr.extract(info.ext, info.data);
            String text = Support.str(ocr, "text");
            List<String> sensitive = Analyzer.sensitiveFlags(Support.str(doc, "title") + "\n" + text);
            String summary = Analyzer.summary(text.isEmpty() ? Support.str(doc, "description") : text, 420);
            List<String> tags = new ArrayList<>(Support.strList(doc, "tags"));
            for (String tag : Analyzer.keywordTags(Support.str(doc, "title") + " " + text, 2)) if (!tags.contains(tag)) tags.add(tag);
            if (tags.size() > 12) tags = new ArrayList<>(tags.subList(0, 12));

            Files.createDirectories(filesDir());
            Files.write(blobPath, Crypto.encrypt(info.data));
            blobWritten = true;

            String now = Support.nowIso();
            String oldStatus = Support.str(doc, "status");
            if (oldStatus.isEmpty()) oldStatus = "draft";
            String newStatus = (oldStatus.equals("approved") || oldStatus.equals("published")) ? "review" : (oldStatus.equals("rejected") ? "draft" : oldStatus);
            note = Support.cleanStr(note, 240);

            Map<String, Object> version = new LinkedHashMap<>();
            version.put("key", newVersionId);
            version.put("document_id", Support.str(doc, "key"));
            version.put("version_no", newNo);
            version.put("original_name", info.originalName);
            version.put("stored_name", storedName);
            version.put("mime", info.mime);
            version.put("extension", info.ext);
            version.put("size", info.size);
            version.put("sha256", info.sha256);
            version.put("uploaded_by", Support.str(actor, "key"));
            version.put("uploaded_by_name", Support.str(actor, "name").isEmpty() ? "System" : Support.str(actor, "name"));
            version.put("note", note.isEmpty() ? "New version" : note);
            version.put("ocr_text", text);
            version.put("ocr_status", Support.str(ocr, "status"));
            version.put("ocr_engine", Support.str(ocr, "engine"));
            version.put("scan_status", info.scanStatus);
            version.put("created_at", now);

            doc.put("original_name", info.originalName);
            doc.put("stored_name", storedName);
            doc.put("mime", info.mime);
            doc.put("extension", info.ext);
            doc.put("size", info.size);
            doc.put("sha256", info.sha256);
            doc.put("current_version", newNo);
            doc.put("version_count", newNo);
            doc.put("current_version_id", newVersionId);
            doc.put("total_size", Support.lng(doc, "total_size", 0) + info.size);
            doc.put("ocr_text", text);
            doc.put("ocr_status", Support.str(ocr, "status"));
            doc.put("ocr_engine", Support.str(ocr, "engine"));
            doc.put("summary", summary);
            doc.put("sensitive_flags", new ArrayList<Object>(sensitive));
            doc.put("scan_status", info.scanStatus);
            doc.put("scan_detail", info.scanDetail);
            doc.put("tags", tags);
            doc.put("status", newStatus);
            doc.put("esign", null);
            doc.put("updated_at", now);
            store.put("versions", version);
            Map<String, Object> updated = store.put("documents", doc);

            Audit.log(actor, "document.version_upload", "document", Support.str(doc, "key"), Support.obj(
                "title", Support.str(doc, "title"), "version", newNo, "filename", info.originalName,
                "size", info.size, "scan", info.scanStatus, "status", newStatus), null, ctx.ip, ctx.userAgent);
            if (!Support.str(doc, "owner_id").equals(Support.str(actor, "key"))) {
                notify(Support.str(doc, "owner_id"), "version", "New version added",
                    Support.str(actor, "name") + " added version " + newNo + " to \"" + Support.str(doc, "title") + "\".", Support.str(doc, "key"));
            }
            if (newStatus.equals("review") && !oldStatus.equals("review")) notifyApprovers(updated, Support.str(actor, "key"));
            return updated;
        } catch (RuntimeException e) {
            if (blobWritten) try { Files.deleteIfExists(blobPath); } catch (Exception ignored) {}
            throw e;
        } catch (Exception e) {
            if (blobWritten) try { Files.deleteIfExists(blobPath); } catch (Exception ignored) {}
            throw new RuntimeException(e);
        }
    }

    public static Map<String, Object> updateDetails(Ctx ctx, Map<String, Object> actor, Map<String, Object> doc, Map<String, Object> input) {
        Store store = Store.get();
        Map<String, Object> perm = permissions(actor, doc, null);
        if (!Support.str(doc, "deleted_at").isEmpty()) throw new ApiException("Restore this document before editing it.", 409, "deleted");
        assertUnlocked(actor, doc, perm);

        List<String> changed = new ArrayList<>();
        if (input.containsKey("title")) {
            String title = Support.cleanStr(input.get("title"), 180);
            if (title.isEmpty()) throw new ApiException("Title is required.", 422, "invalid_title", Support.obj("field", "title"));
            if (!title.equals(Support.str(doc, "title"))) { doc.put("title", title); changed.add("title"); }
        }
        if (input.containsKey("description")) {
            String desc = Support.cleanStr(input.get("description"), 2000);
            if (!desc.equals(Support.str(doc, "description"))) { doc.put("description", desc); changed.add("description"); }
        }
        if (input.containsKey("tags")) {
            List<String> tags = Support.parseTags(input.get("tags"));
            if (!tags.equals(Support.strList(doc, "tags"))) { doc.put("tags", tags); changed.add("tags"); }
        }
        if (input.containsKey("expiry_date")) {
            String expiry = Support.validDate(input.get("expiry_date"));
            if (!Objects.equals(expiry, Support.strOrNull(doc, "expiry_date"))) { doc.put("expiry_date", expiry); changed.add("expiry_date"); }
        }
        if (input.containsKey("category_id")) {
            String categoryId = Support.cleanStr(input.get("category_id"), 60);
            if (categoryId.isEmpty()) categoryId = null;
            Map<String, Object> category = null;
            if (categoryId != null) {
                category = store.get("categories", categoryId);
                if (category == null) throw new ApiException("Choose a valid category.", 422, "invalid_category", Support.obj("field", "category_id"));
            }
            if (!Objects.equals(categoryId, Support.strOrNull(doc, "category_id"))) {
                doc.put("category_id", categoryId);
                doc.put("retention_until", retentionUntil(Support.str(doc, "created_at"), category));
                changed.add("category");
            }
        }
        if (input.containsKey("folder_id")) {
            String folderId = validateFolder(Support.cleanStr(input.get("folder_id"), 60), Support.str(doc, "owner_id"));
            if (!Objects.equals(folderId, Support.strOrNull(doc, "folder_id"))) { doc.put("folder_id", folderId); changed.add("folder"); }
        }
        if (changed.isEmpty()) return doc;
        doc.put("updated_at", Support.nowIso());
        Map<String, Object> updated = store.put("documents", doc);
        Audit.log(actor, "document.edit", "document", Support.str(doc, "key"), Support.obj("title", Support.str(doc, "title"), "changed", changed), null, ctx.ip, ctx.userAgent);
        return updated;
    }

    public static Map<String, Object> workflow(Ctx ctx, Map<String, Object> actor, Map<String, Object> doc, String action, String note) {
        Store store = Store.get();
        Map<String, Object> perm = permissions(actor, doc, null);
        if (!Support.str(doc, "deleted_at").isEmpty()) throw new ApiException("Restore this document before changing its workflow.", 409, "deleted");
        action = action == null ? "" : action.trim().toLowerCase(Locale.ROOT);
        note = Support.cleanStr(note, 500);
        String old = Support.str(doc, "status");
        if (old.isEmpty()) old = "draft";
        String now = Support.nowIso();

        switch (action) {
            case "submit": {
                if (!Support.boolVal(perm, "can_edit_raw")) throw new ApiException("You do not have permission to submit this document.", 403, "forbidden");
                assertUnlocked(actor, doc, perm);
                if (!old.equals("draft") && !old.equals("rejected")) throw new ApiException("Only draft or rejected documents can be submitted for review.", 409, "invalid_status");
                doc.put("status", "review");
                doc.put("approval_note", "");
                doc.put("updated_at", now);
                Map<String, Object> updated = store.put("documents", doc);
                Audit.log(actor, "document.submit", "document", Support.str(doc, "key"), Support.obj("title", Support.str(doc, "title"), "from", old, "to", "review"), null, ctx.ip, ctx.userAgent);
                notifyApprovers(updated, Support.str(actor, "key"));
                return updated;
            }
            case "approve": {
                if (!Support.boolVal(perm, "can_approve")) throw new ApiException("Only staff or admins can approve documents.", 403, "forbidden");
                if (!old.equals("review")) throw new ApiException("Only documents in review can be approved.", 409, "invalid_status");
                doc.put("status", "approved");
                doc.put("approval_note", note);
                doc.put("approved_by", Support.str(actor, "key"));
                doc.put("approved_by_name", Support.str(actor, "name"));
                doc.put("approved_at", now);
                doc.put("updated_at", now);
                Map<String, Object> updated = store.put("documents", doc);
                Audit.log(actor, "document.approve", "document", Support.str(doc, "key"), Support.obj("title", Support.str(doc, "title"), "note", note), null, ctx.ip, ctx.userAgent);
                notifyInterested(updated, Support.str(actor, "key"), "approval", "Document approved", "\"" + Support.str(doc, "title") + "\" was approved by " + Support.str(actor, "name") + ".");
                return updated;
            }
            case "reject": {
                if (!Support.boolVal(perm, "can_approve")) throw new ApiException("Only staff or admins can reject documents.", 403, "forbidden");
                if (!old.equals("review")) throw new ApiException("Only documents in review can be rejected.", 409, "invalid_status");
                if (note.isEmpty()) throw new ApiException("Add a reason for rejecting the document.", 422, "note_required", Support.obj("field", "note"));
                doc.put("status", "rejected");
                doc.put("approval_note", note);
                doc.put("approved_by", Support.str(actor, "key"));
                doc.put("approved_by_name", Support.str(actor, "name"));
                doc.put("approved_at", now);
                doc.put("updated_at", now);
                Map<String, Object> updated = store.put("documents", doc);
                Audit.log(actor, "document.reject", "document", Support.str(doc, "key"), Support.obj("title", Support.str(doc, "title"), "note", note), null, ctx.ip, ctx.userAgent);
                notifyInterested(updated, Support.str(actor, "key"), "approval", "Document needs changes", "\"" + Support.str(doc, "title") + "\" was rejected by " + Support.str(actor, "name") + ": " + note);
                return updated;
            }
            case "publish": {
                if (!Support.boolVal(perm, "can_publish")) throw new ApiException("You do not have permission to publish this document.", 403, "forbidden");
                if (!old.equals("approved")) throw new ApiException("Only approved documents can be published.", 409, "invalid_status");
                doc.put("status", "published");
                doc.put("published_at", now);
                doc.put("updated_at", now);
                Map<String, Object> updated = store.put("documents", doc);
                Audit.log(actor, "document.publish", "document", Support.str(doc, "key"), Support.obj("title", Support.str(doc, "title")), null, ctx.ip, ctx.userAgent);
                notifyInterested(updated, Support.str(actor, "key"), "approval", "Document published", "\"" + Support.str(doc, "title") + "\" is now published.");
                return updated;
            }
            default:
                throw new ApiException("Unknown workflow action.", 422, "invalid_action");
        }
    }

    public static Map<String, Object> restoreVersion(Ctx ctx, Map<String, Object> actor, Map<String, Object> doc, String versionId) {
        Store store = Store.get();
        Map<String, Object> perm = permissions(actor, doc, null);
        if (!Support.str(doc, "deleted_at").isEmpty()) throw new ApiException("Restore this document before rolling back a version.", 409, "deleted");
        assertUnlocked(actor, doc, perm);
        Map<String, Object> target = store.get("versions", versionId);
        if (target == null || !Support.str(target, "document_id").equals(Support.str(doc, "key"))) throw new ApiException("Version not found.", 404, "not_found");
        if (Support.lng(target, "version_no", 1) == Support.lng(doc, "current_version", 1)) throw new ApiException("This is already the current version.", 409, "current_version");
        Path sourcePath = blobPath(Support.str(target, "stored_name"));
        if (!Files.isRegularFile(sourcePath)) throw new ApiException("The stored file for that version is missing.", 500, "file_missing");
        Map<String, Object> owner = store.get("users", Support.str(doc, "owner_id"));
        if (owner == null) owner = actor;
        assertQuota(owner, Support.lng(target, "size", 0));
        long newNo = Support.lng(doc, "version_count", 1) + 1;
        String newId = Support.uid("ver");
        String storedName = Support.str(doc, "key") + "_v" + newNo + "_" + Support.hex(3) + ".enc";
        Path dest = blobPath(storedName);
        try {
            Files.createDirectories(filesDir());
            Files.copy(sourcePath, dest, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            throw new ApiException("Could not create the rollback version.", 500, "storage_failed");
        }
        String now = Support.nowIso();
        try {
            Map<String, Object> version = new LinkedHashMap<>();
            version.put("key", newId);
            version.put("document_id", Support.str(doc, "key"));
            version.put("version_no", newNo);
            version.put("original_name", target.get("original_name"));
            version.put("stored_name", storedName);
            version.put("mime", target.get("mime"));
            version.put("extension", target.get("extension"));
            version.put("size", Support.lng(target, "size", 0));
            version.put("sha256", Support.str(target, "sha256"));
            version.put("uploaded_by", Support.str(actor, "key"));
            version.put("uploaded_by_name", Support.str(actor, "name").isEmpty() ? "System" : Support.str(actor, "name"));
            version.put("note", "Rollback to version " + Support.lng(target, "version_no", 1));
            version.put("ocr_text", Support.str(target, "ocr_text"));
            String ocrStatus = Support.str(target, "ocr_status");
            version.put("ocr_status", ocrStatus.isEmpty() ? "unavailable" : ocrStatus);
            String ocrEngine = Support.str(target, "ocr_engine");
            version.put("ocr_engine", ocrEngine.isEmpty() ? "none" : ocrEngine);
            String scanStatus = Support.str(target, "scan_status");
            version.put("scan_status", scanStatus.isEmpty() ? "basic_clean" : scanStatus);
            version.put("created_at", now);

            String oldStatus = Support.str(doc, "status");
            long oldVersionNo = Support.lng(doc, "current_version", 1);
            String newStatus = (oldStatus.equals("approved") || oldStatus.equals("published")) ? "review" : oldStatus;
            doc.put("original_name", target.get("original_name"));
            doc.put("stored_name", storedName);
            doc.put("mime", target.get("mime"));
            doc.put("extension", target.get("extension"));
            doc.put("size", Support.lng(target, "size", 0));
            doc.put("sha256", target.get("sha256"));
            doc.put("current_version", newNo);
            doc.put("version_count", newNo);
            doc.put("current_version_id", newId);
            doc.put("total_size", Support.lng(doc, "total_size", 0) + Support.lng(target, "size", 0));
            String ocrText = Support.str(target, "ocr_text");
            doc.put("ocr_text", ocrText);
            doc.put("ocr_status", ocrStatus.isEmpty() ? "unavailable" : ocrStatus);
            doc.put("ocr_engine", ocrEngine.isEmpty() ? "none" : ocrEngine);
            doc.put("summary", Analyzer.summary(ocrText.isEmpty() ? Support.str(doc, "description") : ocrText, 420));
            doc.put("sensitive_flags", new ArrayList<Object>(Analyzer.sensitiveFlags(Support.str(doc, "title") + "\n" + ocrText)));
            doc.put("scan_status", scanStatus.isEmpty() ? "basic_clean" : scanStatus);
            doc.put("scan_detail", target.containsKey("scan_detail") && target.get("scan_detail") != null ? target.get("scan_detail") : Support.str(doc, "scan_detail"));
            doc.put("status", newStatus);
            doc.put("esign", null);
            doc.put("updated_at", now);
            store.put("versions", version);
            Map<String, Object> updated = store.put("documents", doc);
            Audit.log(actor, "document.rollback", "document", Support.str(doc, "key"), Support.obj(
                "title", Support.str(doc, "title"), "from_version", oldVersionNo, "to_version", Support.lng(target, "version_no", 1), "new_version", newNo), null, ctx.ip, ctx.userAgent);
            if (newStatus.equals("review") && !oldStatus.equals("review")) notifyApprovers(updated, Support.str(actor, "key"));
            return updated;
        } catch (RuntimeException e) {
            try { Files.deleteIfExists(dest); } catch (Exception ignored) {}
            throw e;
        }
    }

    public static Map<String, Object> addComment(Ctx ctx, Map<String, Object> actor, Map<String, Object> doc, String body, Object page, String anchor) {
        Map<String, Object> perm = permissions(actor, doc, null);
        if (!Support.boolVal(perm, "can_comment")) throw new ApiException("You cannot comment on this document.", 403, "forbidden");
        body = Support.TAGS.matcher(body == null ? "" : body).replaceAll("").trim();
        body = Support.mbSubstr(body, 2000);
        if (body.isEmpty()) throw new ApiException("Write a comment first.", 422, "comment_required", Support.obj("field", "body"));
        Long pageNum = null;
        if (page != null && !String.valueOf(page).isEmpty()) {
            long p = Support.parseLong(String.valueOf(page), 0);
            if (p < 1 || p > 10000) throw new ApiException("Page number must be between 1 and 10000.", 422, "invalid_page");
            pageNum = p;
        }
        anchor = Support.cleanStr(anchor, 300);
        Map<String, Object> comment = new LinkedHashMap<>();
        comment.put("key", Support.uid("cmt"));
        comment.put("document_id", Support.str(doc, "key"));
        comment.put("user_id", Support.str(actor, "key"));
        comment.put("author_name", Support.str(actor, "name"));
        comment.put("body", body);
        comment.put("page", pageNum);
        comment.put("anchor_text", anchor);
        comment.put("created_at", Support.nowIso());
        Store.get().put("comments", comment);
        Audit.log(actor, "comment.add", "document", Support.str(doc, "key"), Support.obj("title", Support.str(doc, "title"), "comment_id", Support.str(comment, "key")), null, ctx.ip, ctx.userAgent);
        if (!Support.str(doc, "owner_id").equals(Support.str(actor, "key"))) {
            notify(Support.str(doc, "owner_id"), "comment", "New comment on your document",
                Support.str(actor, "name") + " commented on \"" + Support.str(doc, "title") + "\".", Support.str(doc, "key"));
        }
        for (Map<String, Object> share : Store.get().all("shares")) {
            if (Support.str(share, "document_id").equals(Support.str(doc, "key")) && "edit".equals(Support.str(share, "permission"))
                && !Support.str(share, "shared_with").equals(Support.str(actor, "key"))
                && !Support.str(share, "shared_with").equals(Support.str(doc, "owner_id"))) {
                notify(Support.str(share, "shared_with"), "comment", "New comment on a shared document",
                    Support.str(actor, "name") + " commented on \"" + Support.str(doc, "title") + "\".", Support.str(doc, "key"));
            }
        }
        return comment;
    }

    public static void deleteComment(Ctx ctx, Map<String, Object> actor, Map<String, Object> doc, String commentId) {
        Store store = Store.get();
        Map<String, Object> comment = store.get("comments", commentId);
        if (comment == null || !Support.str(comment, "document_id").equals(Support.str(doc, "key"))) throw new ApiException("Comment not found.", 404, "not_found");
        if (!Support.str(comment, "user_id").equals(Support.str(actor, "key")) && !"admin".equals(Support.str(actor, "role"))) {
            throw new ApiException("You can only delete your own comments.", 403, "forbidden");
        }
        store.delete("comments", commentId);
        Audit.log(actor, "comment.delete", "document", Support.str(doc, "key"), Support.obj("title", Support.str(doc, "title"), "comment_id", commentId), null, ctx.ip, ctx.userAgent);
    }

    public static Map<String, Object> checkout(Ctx ctx, Map<String, Object> actor, Map<String, Object> doc) {
        Store store = Store.get();
        Map<String, Object> perm = permissions(actor, doc, null);
        if (!Support.str(doc, "deleted_at").isEmpty()) throw new ApiException("Restore this document before checking it out.", 409, "deleted");
        if (!Support.boolVal(perm, "can_edit_raw")) throw new ApiException("You do not have permission to edit this document.", 403, "forbidden");
        if (!Support.str(doc, "checked_out_by").isEmpty()) {
            if (Support.str(doc, "checked_out_by").equals(Support.str(actor, "key"))) return doc;
            Map<String, Object> holder = store.get("users", Support.str(doc, "checked_out_by"));
            String name = holder == null ? "another user" : Support.str(holder, "name");
            throw new ApiException("Already checked out by " + name + ".", 409, "locked");
        }
        doc.put("checked_out_by", Support.str(actor, "key"));
        doc.put("checked_out_by_name", Support.str(actor, "name"));
        doc.put("checked_out_at", Support.nowIso());
        Map<String, Object> updated = store.put("documents", doc);
        Audit.log(actor, "document.checkout", "document", Support.str(doc, "key"), Support.obj("title", Support.str(doc, "title")), null, ctx.ip, ctx.userAgent);
        return updated;
    }

    public static Map<String, Object> checkin(Ctx ctx, Map<String, Object> actor, Map<String, Object> doc) {
        Store store = Store.get();
        if (Support.str(doc, "checked_out_by").isEmpty()) return doc;
        String holderId = Support.str(doc, "checked_out_by");
        boolean isHolder = holderId.equals(Support.str(actor, "key"));
        boolean isAdmin = "admin".equals(Support.str(actor, "role"));
        if (!isHolder && !isAdmin) throw new ApiException("Only the person who checked it out (or an admin) can check it in.", 403, "forbidden");
        doc.put("checked_out_by", null);
        doc.put("checked_out_by_name", null);
        doc.put("checked_out_at", null);
        Map<String, Object> updated = store.put("documents", doc);
        Audit.log(actor, "document.checkin", "document", Support.str(doc, "key"), Support.obj("title", Support.str(doc, "title"), "released_from", holderId, "forced", !isHolder), null, ctx.ip, ctx.userAgent);
        return updated;
    }

    public static Map<String, Object> shareDocument(Ctx ctx, Map<String, Object> actor, Map<String, Object> doc, String email, String permission) {
        Store store = Store.get();
        Map<String, Object> perm = permissions(actor, doc, null);
        if (!Support.boolVal(perm, "can_share")) throw new ApiException("Only the owner or an admin can share this document.", 403, "forbidden");
        if (!Support.str(doc, "deleted_at").isEmpty()) throw new ApiException("Restore this document before sharing it.", 409, "deleted");
        email = Support.normalizeEmail(email);
        permission = permission == null ? "" : permission.trim().toLowerCase(Locale.ROOT);
        if (!permission.equals("view") && !permission.equals("edit")) throw new ApiException("Permission must be view or edit.", 422, "invalid_permission");
        Map<String, Object> target = null;
        for (Map<String, Object> user : store.all("users")) {
            if (Support.normalizeEmail(Support.str(user, "email")).equals(email)) { target = user; break; }
        }
        if (target == null || !"active".equals(Support.str(target, "status"))) {
            throw new ApiException("No active user was found with that email.", 404, "user_not_found", Support.obj("field", "email"));
        }
        if (Support.str(target, "key").equals(Support.str(doc, "owner_id"))) throw new ApiException("The owner already has full access.", 422, "invalid_share");
        if (Support.str(target, "key").equals(Support.str(actor, "key")) && !Support.str(doc, "owner_id").equals(Support.str(actor, "key"))) {
            throw new ApiException("This document is already shared with you.", 422, "invalid_share");
        }
        Map<String, Object> existing = null;
        for (Map<String, Object> share : store.all("shares")) {
            if (Support.str(share, "document_id").equals(Support.str(doc, "key")) && Support.str(share, "shared_with").equals(Support.str(target, "key"))) {
                existing = share;
                break;
            }
        }
        if (existing != null) {
            if (permission.equals(Support.str(existing, "permission"))) return existing;
            existing.put("permission", permission);
            existing.put("updated_at", Support.nowIso());
            store.put("shares", existing);
            Audit.log(actor, "document.share_update", "document", Support.str(doc, "key"), Support.obj("title", Support.str(doc, "title"), "shared_with", email, "permission", permission), null, ctx.ip, ctx.userAgent);
            notify(Support.str(target, "key"), "share", "Sharing permission updated",
                Support.str(actor, "name") + " changed your access to \"" + Support.str(doc, "title") + "\" to " + permission + ".", Support.str(doc, "key"));
            return existing;
        }
        Map<String, Object> share = new LinkedHashMap<>();
        share.put("key", Support.uid("shr"));
        share.put("document_id", Support.str(doc, "key"));
        share.put("owner_id", Support.str(doc, "owner_id"));
        share.put("shared_with", Support.str(target, "key"));
        share.put("shared_with_email", Support.str(target, "email"));
        share.put("shared_with_name", Support.str(target, "name"));
        share.put("permission", permission);
        share.put("created_by", Support.str(actor, "key"));
        share.put("created_at", Support.nowIso());
        store.put("shares", share);
        Audit.log(actor, "document.share", "document", Support.str(doc, "key"), Support.obj("title", Support.str(doc, "title"), "shared_with", email, "permission", permission), null, ctx.ip, ctx.userAgent);
        notify(Support.str(target, "key"), "share", "A document was shared with you",
            Support.str(actor, "name") + " shared \"" + Support.str(doc, "title") + "\" with you (" + permission + " access).", Support.str(doc, "key"));
        return share;
    }

    public static void removeShare(Ctx ctx, Map<String, Object> actor, Map<String, Object> doc, String shareId) {
        Store store = Store.get();
        Map<String, Object> perm = permissions(actor, doc, null);
        if (!Support.boolVal(perm, "can_share")) throw new ApiException("Only the owner or an admin can change sharing.", 403, "forbidden");
        Map<String, Object> share = store.get("shares", shareId);
        if (share == null || !Support.str(share, "document_id").equals(Support.str(doc, "key"))) throw new ApiException("Share not found.", 404, "not_found");
        store.delete("shares", shareId);
        Audit.log(actor, "document.unshare", "document", Support.str(doc, "key"), Support.obj("title", Support.str(doc, "title"), "shared_with", Support.str(share, "shared_with_email")), null, ctx.ip, ctx.userAgent);
        notify(Support.str(share, "shared_with"), "share", "Document access removed", "Your access to \"" + Support.str(doc, "title") + "\" was removed.", null);
    }

    public static Map<String, Object> setLegalHold(Ctx ctx, Map<String, Object> actor, Map<String, Object> doc, boolean hold, String reason) {
        if (!"admin".equals(Support.str(actor, "role"))) throw new ApiException("Only admins can manage legal holds.", 403, "forbidden");
        Store store = Store.get();
        reason = Support.cleanStr(reason, 400);
        if (hold && reason.isEmpty()) throw new ApiException("Add a reason for the legal hold.", 422, "reason_required", Support.obj("field", "reason"));
        doc.put("legal_hold", hold);
        doc.put("legal_hold_reason", hold ? reason : null);
        doc.put("legal_hold_at", hold ? Support.nowIso() : null);
        doc.put("legal_hold_by", hold ? Support.str(actor, "name") : null);
        doc.put("updated_at", Support.nowIso());
        Map<String, Object> updated = store.put("documents", doc);
        Audit.log(actor, "document.legal_hold", "document", Support.str(doc, "key"), Support.obj("title", Support.str(doc, "title"), "enabled", hold, "reason", reason), null, ctx.ip, ctx.userAgent);
        if (hold) {
            notify(Support.str(doc, "owner_id"), "system", "Legal hold placed on a document",
                "An administrator placed \"" + Support.str(doc, "title") + "\" on legal hold. It cannot be deleted or purged until the hold is released.", Support.str(doc, "key"));
        }
        return updated;
    }

    public static Map<String, Object> esign(Ctx ctx, Map<String, Object> actor, Map<String, Object> doc, String name, boolean consent) {
        Map<String, Object> perm = permissions(actor, doc, null);
        if (!Support.boolVal(perm, "can_sign")) throw new ApiException("You cannot sign this document.", 403, "forbidden");
        if (!Support.str(doc, "deleted_at").isEmpty()) throw new ApiException("Restore this document before signing it.", 409, "deleted");
        String status = Support.str(doc, "status");
        if (!status.equals("approved") && !status.equals("published")) throw new ApiException("Only approved or published documents can be signed.", 409, "invalid_status");
        if (doc.get("esign") != null) throw new ApiException("This version is already signed. Upload a new version to sign again.", 409, "already_signed");
        if (!consent) throw new ApiException("Confirm that you agree to sign this document electronically.", 422, "consent_required");
        name = Support.cleanStr(name, 100);
        if (name.codePointCount(0, name.length()) < 2) throw new ApiException("Type your full name to sign.", 422, "name_required", Support.obj("field", "name"));
        String signedAt = Support.nowIso();
        String signatureHash = Crypto.sha256Hex(String.join("|", Support.str(doc, "sha256"), Support.str(doc, "current_version_id"), Support.str(actor, "key"), name, signedAt).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        Map<String, Object> esign = new LinkedHashMap<>();
        esign.put("signer_id", Support.str(actor, "key"));
        esign.put("signer_name", name);
        esign.put("signer_email", Support.str(actor, "email"));
        esign.put("signed_at", signedAt);
        esign.put("signature_hash", signatureHash);
        esign.put("version_no", Support.lng(doc, "current_version", 1));
        esign.put("document_sha256", Support.str(doc, "sha256"));
        esign.put("method", "electronic-signature");
        esign.put("ip", ctx.ip);
        doc.put("esign", esign);
        doc.put("updated_at", signedAt);
        Map<String, Object> updated = Store.get().put("documents", doc);
        Audit.log(actor, "document.esign", "document", Support.str(doc, "key"), Support.obj("title", Support.str(doc, "title"), "signer", name, "signature_hash", signatureHash, "version", Support.lng(doc, "current_version", 1)), null, ctx.ip, ctx.userAgent);
        return updated;
    }

    public static Map<String, Object> softDelete(Ctx ctx, Map<String, Object> actor, Map<String, Object> doc, String reason) {
        Store store = Store.get();
        Map<String, Object> perm = permissions(actor, doc, null);
        if (!Support.boolVal(perm, "can_delete")) throw new ApiException("Only the owner or an admin can delete this document.", 403, "forbidden");
        if (!Support.str(doc, "deleted_at").isEmpty()) throw new ApiException("This document is already in the trash.", 409, "already_deleted");
        if (Support.boolVal(doc, "legal_hold")) throw new ApiException("This document is on legal hold and cannot be deleted. Release the hold first.", 409, "legal_hold");
        String now = Support.nowIso();
        doc.put("deleted_at", now);
        doc.put("deleted_by", Support.str(actor, "key"));
        doc.put("deleted_by_name", Support.str(actor, "name"));
        doc.put("updated_at", now);
        Map<String, Object> updated = store.put("documents", doc);
        Audit.log(actor, "document.delete", "document", Support.str(doc, "key"), Support.obj("title", Support.str(doc, "title"), "reason", Support.cleanStr(reason, 200)), null, ctx.ip, ctx.userAgent);
        return updated;
    }

    public static Map<String, Object> restore(Ctx ctx, Map<String, Object> actor, Map<String, Object> doc) {
        Store store = Store.get();
        Map<String, Object> perm = permissions(actor, doc, null);
        if (!Support.boolVal(perm, "can_restore")) throw new ApiException("You do not have permission to restore this document.", 403, "forbidden");
        if (Support.str(doc, "deleted_at").isEmpty()) throw new ApiException("This document is not in the trash.", 409, "not_deleted");
        doc.put("deleted_at", null);
        doc.put("deleted_by", null);
        doc.put("deleted_by_name", null);
        doc.put("updated_at", Support.nowIso());
        Map<String, Object> updated = store.put("documents", doc);
        Audit.log(actor, "document.restore", "document", Support.str(doc, "key"), Support.obj("title", Support.str(doc, "title")), null, ctx.ip, ctx.userAgent);
        return updated;
    }

    public static void purgeDocument(Map<String, Object> doc, Map<String, Object> actor, boolean requireTrash, String action, String reason, String ip, String agent) {
        Store store = Store.get();
        if (Support.boolVal(doc, "legal_hold")) throw new ApiException("This document is on legal hold and cannot be permanently deleted.", 409, "legal_hold");
        if (requireTrash && Support.str(doc, "deleted_at").isEmpty()) throw new ApiException("Move the document to trash first.", 409, "not_in_trash");
        String docId = Support.str(doc, "key");
        List<Map<String, Object>> versions = new ArrayList<>();
        for (Map<String, Object> v : store.all("versions")) if (Support.str(v, "document_id").equals(docId)) versions.add(v);
        for (Map<String, Object> version : versions) {
            try { Files.deleteIfExists(blobPath(Support.str(version, "stored_name"))); } catch (Exception ignored) {}
        }
        for (Map<String, Object> version : versions) store.delete("versions", Support.str(version, "key"));
        for (Map<String, Object> share : store.all("shares")) if (Support.str(share, "document_id").equals(docId)) store.delete("shares", Support.str(share, "key"));
        for (Map<String, Object> comment : store.all("comments")) if (Support.str(comment, "document_id").equals(docId)) store.delete("comments", Support.str(comment, "key"));
        for (Map<String, Object> n : store.all("notifications")) if (Support.str(n, "link").equals(docId)) store.delete("notifications", Support.str(n, "key"));
        store.delete("documents", docId);
        Map<String, Object> auditActor = actor != null ? actor : Support.obj("key", "system", "name", "System");
        Audit.log(auditActor, action, "document", docId, Support.obj("title", Support.str(doc, "title"), "owner_id", Support.str(doc, "owner_id"),
            "size", Support.lng(doc, "total_size", 0), "versions", (long) versions.size(), "reason", reason), null, ip, agent);
    }
}
