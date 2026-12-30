package kaghaz;

import java.nio.file.*;
import java.util.*;

/**
 * Scheduled maintenance (same job as the old bin/cron.php):
 * expiry reminders, retention archive/trash, trash purge, scheduled backups.
 * Run: java -cp build/classes:kaghaz.jar:lib/* kaghaz.Cron
 */
public final class Cron {
    public static void main(String[] args) {
        Config.load(Paths.get("").toAbsolutePath());
        Config.ensureStorage();
        Seeder.run();
        Store store = Store.get();
        Map<String, Object> system = Support.obj("key", "system", "name", "System");
        Map<String, Object> settings = Support.settings();
        long now = Support.nowSec();
        long nowMs = now * 1000L;

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("started_at", Support.nowIso());
        summary.put("expiry_reminders", 0L);
        summary.put("archived", 0L);
        summary.put("trashed", 0L);
        summary.put("purged", 0L);
        summary.put("backup", null);
        List<String> errors = new ArrayList<>();

        // 1. Expiry reminders (14 days before expiry, at most one reminder every 3 days per document).
        try {
            Map<String, Object> meta = Support.meta("expiry_reminders");
            Map<String, Object> reminders = new LinkedHashMap<>();
            if (meta != null && meta.get("items") instanceof Map) reminders.putAll(Support.asMap(meta.get("items")));
            List<Map<String, Object>> shares = store.all("shares");
            long count = 0;
            for (Map<String, Object> doc : store.all("documents")) {
                if (!Support.str(doc, "deleted_at").isEmpty()) continue;
                String expiry = Support.str(doc, "expiry_date");
                if (expiry.isEmpty()) continue;
                long endMs = Support.ts(expiry + "T23:59:59Z") * 1000L;
                long daysLeft = (long) Math.floor((endMs - nowMs) / 86400000.0);
                if (daysLeft < 0 || daysLeft > 14) continue;
                String docKey = Support.str(doc, "key");
                Map<String, Object> marker = Support.asMap(reminders.get(docKey));
                long last = marker == null ? 0 : Support.ts(Support.str(marker, "notified_at"));
                if (last > 0 && now - last < 3 * 86400) continue;
                Map<String, Object> owner = store.get("users", Support.str(doc, "owner_id"));
                Set<String> recipients = new LinkedHashSet<>();
                recipients.add(Support.str(doc, "owner_id"));
                for (Map<String, Object> share : shares) if (Support.str(share, "document_id").equals(docKey)) recipients.add(Support.str(share, "shared_with"));
                for (String uid : recipients) {
                    Map<String, Object> person = store.get("users", uid);
                    if (person == null || !"active".equals(Support.str(person, "status"))) continue;
                    String when = daysLeft == 0 ? "today" : "in " + daysLeft + " day(s)";
                    DocumentService.notify(uid, "expiry", "Document expiry reminder", "\"" + Support.str(doc, "title") + "\" expires " + when + " (" + expiry + ").", docKey);
                    if (owner != null && uid.equals(Support.str(doc, "owner_id"))) {
                        Mailer.sendExpiryReminder(Support.str(person, "email"), Support.str(person, "name"), Support.str(doc, "title"), expiry);
                    }
                }
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("expiry_date", expiry);
                m.put("notified_at", Support.nowIso());
                reminders.put(docKey, m);
                Audit.log(system, "retention.expiry_reminder", "document", docKey, Support.obj("title", Support.str(doc, "title"), "expiry_date", expiry, "days_left", daysLeft), null, "cli", "cli");
                count++;
            }
            for (String docId : new ArrayList<>(reminders.keySet())) {
                Map<String, Object> marker = Support.asMap(reminders.get(docId));
                if (marker != null && now - Support.ts(Support.str(marker, "notified_at")) > 180 * 86400L) reminders.remove(docId);
            }
            Support.putMeta("expiry_reminders", Support.obj("items", reminders, "updated_at", Support.nowIso()));
            summary.put("expiry_reminders", count);
        } catch (Exception e) {
            errors.add("expiry: " + e.getMessage());
        }

        // 2. Retention schedule.
        try {
            long archivePurgeDays = Math.max(1, Support.lng(settings, "archive_purge_days", 365));
            long archived = 0, trashed = 0;
            for (Map<String, Object> doc : store.all("documents")) {
                if (!Support.str(doc, "deleted_at").isEmpty() || Support.boolVal(doc, "legal_hold")) continue;
                String retention = Support.str(doc, "retention_until");
                if (!retention.isEmpty() && Support.str(doc, "archived_at").isEmpty() && now > Support.ts(retention)) {
                    doc.put("archived_at", Support.nowIso());
                    doc.put("updated_at", Support.nowIso());
                    store.put("documents", doc);
                    Audit.log(system, "retention.archive", "document", Support.str(doc, "key"), Support.obj("title", Support.str(doc, "title"), "retention_until", retention), null, "cli", "cli");
                    DocumentService.notify(Support.str(doc, "owner_id"), "system", "Document archived by retention policy",
                        "\"" + Support.str(doc, "title") + "\" reached the end of its retention period and was archived.", Support.str(doc, "key"));
                    archived++;
                }
                String archivedAt = Support.str(doc, "archived_at");
                if (!archivedAt.isEmpty() && now > Support.ts(archivedAt) + archivePurgeDays * 86400) {
                    if (Support.boolVal(doc, "legal_hold")) continue;
                    doc.put("deleted_at", Support.nowIso());
                    doc.put("deleted_by", "system");
                    doc.put("deleted_by_name", "Retention policy");
                    doc.put("updated_at", Support.nowIso());
                    store.put("documents", doc);
                    Audit.log(system, "retention.trash", "document", Support.str(doc, "key"), Support.obj("title", Support.str(doc, "title"), "archived_at", archivedAt, "archive_purge_days", archivePurgeDays), null, "cli", "cli");
                    DocumentService.notify(Support.str(doc, "owner_id"), "system", "Archived document moved to trash",
                        "\"" + Support.str(doc, "title") + "\" was archived for " + archivePurgeDays + " days and is now in the trash.", Support.str(doc, "key"));
                    trashed++;
                }
            }
            summary.put("archived", archived);
            summary.put("trashed", trashed);
        } catch (Exception e) {
            errors.add("retention: " + e.getMessage());
        }

        // 3. Trash retention.
        try {
            long trashDays = Math.max(1, Support.lng(settings, "trash_retention_days", 30));
            long purged = 0;
            for (Map<String, Object> doc : store.all("documents")) {
                if (Support.str(doc, "deleted_at").isEmpty() || Support.boolVal(doc, "legal_hold")) continue;
                if (now > Support.ts(Support.str(doc, "deleted_at")) + trashDays * 86400) {
                    try {
                        DocumentService.purgeDocument(doc, system, true, "retention.purge", "trash_retention_expired", "cli", "cli");
                        purged++;
                    } catch (Exception e) {
                        errors.add("purge " + Support.str(doc, "key") + ": " + e.getMessage());
                    }
                }
            }
            summary.put("purged", purged);
        } catch (Exception e) {
            errors.add("trash: " + e.getMessage());
        }

        // 4. Scheduled backup.
        try {
            if (Support.boolVal(settings, "auto_backup_enabled")) {
                Map<String, Object> latest = BackupService.latest();
                long interval = Math.max(1, Support.lng(settings, "backup_interval_hours", 24)) * 3600;
                if (latest == null || now - Support.ts(Support.str(latest, "created_at")) >= interval) {
                    Map<String, Object> backup = BackupService.create(null, "scheduled", "cli", "cli");
                    summary.put("backup", Support.obj("name", backup.get("name"), "size", backup.get("size"), "files", backup.get("files")));
                }
            }
        } catch (Exception e) {
            errors.add("backup: " + e.getMessage());
        }

        summary.put("finished_at", Support.nowIso());
        summary.put("errors", errors);
        System.out.println(Support.toPretty(summary));
        System.exit(errors.isEmpty() ? 0 : 1);
    }
}
