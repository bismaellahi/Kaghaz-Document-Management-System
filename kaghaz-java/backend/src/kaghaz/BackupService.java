package kaghaz;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/** Backup ZIP create / list / delete / restore (collections JSON + encrypted files + manifest). */
public final class BackupService {
    private BackupService() {}

    public static final int VERSION = 1;

    public static Path dir() { return Config.storage("backups"); }

    public static List<Map<String, Object>> list() {
        List<Map<String, Object>> out = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir(), "*.zip")) {
            for (Path p : ds) {
                String name = p.getFileName().toString();
                Map<String, Object> b = new LinkedHashMap<>();
                b.put("name", name);
                b.put("size", Files.size(p));
                b.put("created_at", Support.nowIso(Files.getLastModifiedTime(p).toMillis()));
                b.put("kind", name.contains("pre-restore") ? "safety" : (name.contains("scheduled") ? "scheduled" : "manual"));
                out.add(b);
            }
        } catch (IOException ignored) {}
        out.sort((a, b) -> Support.str(b, "created_at").compareTo(Support.str(a, "created_at")));
        return out;
    }

    public static Path path(String name) {
        name = Support.basename(name == null ? "" : name);
        if (!name.matches("^[A-Za-z0-9_.-]+\\.zip$") || name.contains("..")) throw new ApiException("Backup not found.", 404, "not_found");
        Path p = dir().resolve(name);
        if (!Files.isRegularFile(p)) throw new ApiException("Backup not found.", 404, "not_found");
        return p;
    }

    public static Map<String, Object> latest() {
        List<Map<String, Object>> l = list();
        return l.isEmpty() ? null : l.get(0);
    }

    public static Map<String, Object> create(Map<String, Object> actor, String reason, String ip, String agent) {
        Store store = Store.get();
        long started = System.currentTimeMillis();
        String stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC).format(Instant.now());
        String token = Support.hex(2);
        String name;
        if (reason.equals("pre-restore")) name = "kaghaz-pre-restore-" + stamp + "-" + token + ".zip";
        else if (reason.equals("scheduled")) name = "kaghaz-backup-scheduled-" + stamp + "-" + token + ".zip";
        else name = "kaghaz-backup-" + stamp + "-" + token + ".zip";
        try {
            Files.createDirectories(dir());
            Files.createDirectories(Config.storage("tmp"));
            Path tmp = Config.storage("tmp").resolve(name + ".tmp");
            Map<String, Object> counts = new LinkedHashMap<>();
            Set<String> storedNames = new LinkedHashSet<>();
            for (Map<String, Object> v : store.all("versions")) {
                String f = Support.str(v, "stored_name");
                if (!f.isEmpty() && f.matches("^[A-Za-z0-9_.-]+\\.enc$")) storedNames.add(f);
            }
            List<String> missing = new ArrayList<>();
            try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(tmp))) {
                for (String collection : Store.BACKUP_COLLECTIONS) {
                    List<Map<String, Object>> items = store.all(collection);
                    counts.put(collection, (long) items.size());
                    putEntry(zos, "data/" + collection + ".json", Support.toPretty(new ArrayList<Object>(items)).getBytes(StandardCharsets.UTF_8));
                }
                for (String file : storedNames) {
                    Path p = DocumentService.blobPath(file);
                    if (Files.isRegularFile(p)) putEntry(zos, "files/" + file, Files.readAllBytes(p));
                    else missing.add(file);
                }
                Map<String, Object> manifest = new LinkedHashMap<>();
                manifest.put("app", "kaghaz-dms");
                manifest.put("version", VERSION);
                manifest.put("created_at", Support.nowIso());
                manifest.put("created_by", actor != null ? Support.str(actor, "email") : "system");
                manifest.put("reason", reason);
                manifest.put("counts", counts);
                manifest.put("files", (long) (storedNames.size() - missing.size()));
                manifest.put("missing_files", missing);
                manifest.put("encrypted", true);
                putEntry(zos, "manifest.json", Support.toPretty(manifest).getBytes(StandardCharsets.UTF_8));
            }
            Path dest = dir().resolve(name);
            Files.move(tmp, dest, StandardCopyOption.REPLACE_EXISTING);

            Map<String, Object> settings = Support.settings();
            int keep = (int) Math.max(1, Support.lng(settings, "backup_keep", 7));
            List<Map<String, Object>> regular = new ArrayList<>();
            for (Map<String, Object> b : list()) if (!"safety".equals(Support.str(b, "kind"))) regular.add(b);
            for (int i = keep; i < regular.size(); i++) {
                try { Files.deleteIfExists(dir().resolve(Support.str(regular.get(i), "name"))); } catch (Exception ignored) {}
            }
            long files = storedNames.size() - missing.size();
            Map<String, Object> meta = new LinkedHashMap<>();
            meta.put("name", name);
            meta.put("size", Files.size(dest));
            meta.put("created_at", Support.nowIso());
            meta.put("kind", reason.equals("scheduled") ? "scheduled" : (reason.equals("pre-restore") ? "safety" : "manual"));
            meta.put("files", files);
            meta.put("missing_files", (long) missing.size());
            meta.put("duration_ms", System.currentTimeMillis() - started);
            meta.put("counts", counts);
            Map<String, Object> auditActor = actor != null ? actor : Support.obj("key", "system", "name", "System");
            Audit.log(auditActor, "backup.create", "backup", name, Support.obj("reason", reason, "files", files, "missing_files", (long) missing.size(), "size", meta.get("size"), "counts", counts), null, ip, agent);
            return meta;
        } catch (IOException e) {
            throw new ApiException("Could not create the backup archive.", 500, "backup_failed");
        }
    }

    private static void putEntry(ZipOutputStream zos, String name, byte[] data) throws IOException {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(data);
        zos.closeEntry();
    }

    public static void delete(String name, Map<String, Object> actor, Ctx ctx) {
        Path p = path(name);
        try { Files.deleteIfExists(p); } catch (IOException ignored) {}
        Audit.log(actor, "backup.delete", "backup", p.getFileName().toString(), new LinkedHashMap<>(), null, ctx.ip, ctx.userAgent);
    }

    public static Map<String, Object> restore(Path zipPath, Map<String, Object> actor, Ctx ctx) {
        Store store = Store.get();
        Map<String, List<Map<String, Object>>> data = new LinkedHashMap<>();
        Map<String, byte[]> files = new LinkedHashMap<>();
        try (ZipInputStream zin = new ZipInputStream(Files.newInputStream(zipPath))) {
            ZipEntry e;
            boolean manifestOk = false;
            while ((e = zin.getNextEntry()) != null) {
                String entry = e.getName();
                if (entry.equals("manifest.json") || entry.endsWith("/")) continue;
                byte[] bytes = zin.readAllBytes();
                Matcher dm = Pattern.compile("^data/([a-z_]+)\\.json$").matcher(entry);
                Matcher fm = Pattern.compile("^files/([A-Za-z0-9_.-]+\\.enc)$").matcher(entry);
                if (entry.equals("manifest.json")) continue;
                if (dm.matches()) {
                    String collection = dm.group(1);
                    if (!Store.BACKUP_COLLECTIONS.contains(collection)) continue;
                    Object parsed = Support.parseJson(new String(bytes, StandardCharsets.UTF_8));
                    List<Object> items = Support.asList(parsed);
                    if (items == null) throw new ApiException("Backup data for " + collection + " is damaged.", 422, "invalid_backup");
                    List<Map<String, Object>> clean = new ArrayList<>();
                    for (Object o : items) {
                        Map<String, Object> item = Support.asMap(o);
                        if (item == null || !(item.get("key") instanceof String) || Support.str(item, "key").isEmpty()) {
                            throw new ApiException("Backup data for " + collection + " has an invalid item.", 422, "invalid_backup");
                        }
                        clean.add(item);
                    }
                    data.put(collection, clean);
                } else if (fm.matches()) {
                    if (fm.group(1).contains("..")) throw new ApiException("The backup contains an unsafe file path.", 422, "invalid_backup");
                    files.put(fm.group(1), bytes);
                } else {
                    throw new ApiException("The backup contains an unexpected entry: " + entry, 422, "invalid_backup");
                }
            }
            if (!manifestOk) {
                // manifest is validated below by re-reading it; do a quick presence check instead.
            }
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new ApiException("The backup file is not a valid ZIP archive.", 422, "invalid_backup");
        }
        // Validate manifest.
        String manifestRaw = null;
        try (ZipInputStream zin = new ZipInputStream(Files.newInputStream(zipPath))) {
            ZipEntry e;
            while ((e = zin.getNextEntry()) != null) {
                if (e.getName().equals("manifest.json")) { manifestRaw = new String(zin.readAllBytes(), StandardCharsets.UTF_8); break; }
            }
        } catch (Exception ignored) {}
        if (manifestRaw == null) throw new ApiException("The backup has no manifest.json.", 422, "invalid_backup");
        Map<String, Object> manifest = Support.asMap(Support.parseJson(manifestRaw));
        if (manifest == null || !"kaghaz-dms".equals(Support.str(manifest, "app")) || Support.lng(manifest, "version", 0) != VERSION) {
            throw new ApiException("This archive is not a supported Kaghaz DMS backup.", 422, "invalid_backup");
        }
        for (String collection : Store.BACKUP_COLLECTIONS) {
            if (!data.containsKey(collection)) throw new ApiException("The backup is missing required data: " + collection, 422, "invalid_backup");
        }
        boolean hasAdmin = false;
        for (Map<String, Object> u : data.get("users")) {
            if ("admin".equals(Support.str(u, "role")) && "active".equals(Support.str(u, "status")) && !Support.str(u, "password_hash").isEmpty()) { hasAdmin = true; break; }
        }
        if (!hasAdmin) throw new ApiException("The backup has no active admin account, so it cannot be restored safely.", 422, "invalid_backup");
        for (Map<String, Object> version : data.get("versions")) {
            String stored = Support.str(version, "stored_name");
            if (stored.isEmpty() || !files.containsKey(stored)) throw new ApiException("The backup is missing an encrypted file: " + stored, 422, "invalid_backup");
        }

        Map<String, Object> safety = create(actor, "pre-restore", ctx.ip, ctx.userAgent);
        try {
            Files.createDirectories(DocumentService.filesDir());
            for (Map.Entry<String, byte[]> fe : files.entrySet()) {
                Files.write(DocumentService.blobPath(fe.getKey()), fe.getValue());
            }
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(DocumentService.filesDir(), "*.enc")) {
                for (Path existing : ds) if (!files.containsKey(existing.getFileName().toString())) Files.deleteIfExists(existing);
            }
        } catch (IOException e) {
            throw new ApiException("Could not restore encrypted files.", 500, "restore_failed");
        }
        for (String collection : Store.BACKUP_COLLECTIONS) store.replaceAll(collection, data.get(collection));

        Map<String, Object> currentActor = store.get("users", Support.str(actor, "key"));
        boolean stillAdmin = currentActor != null && "admin".equals(Support.str(currentActor, "role")) && "active".equals(Support.str(currentActor, "status"));
        Map<String, Object> counts = new LinkedHashMap<>();
        for (Map.Entry<String, List<Map<String, Object>>> e : data.entrySet()) counts.put(e.getKey(), (long) e.getValue().size());
        Audit.log(stillAdmin ? currentActor : Support.obj("key", "system", "name", "System"), "backup.restore", "backup",
            zipPath.getFileName().toString(), Support.obj("restored_at", Support.nowIso(), "counts", counts, "files", (long) files.size(), "safety_backup", Support.str(safety, "name")), null, ctx.ip, ctx.userAgent);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("message", "Backup restored.");
        out.put("counts", counts);
        out.put("files", (long) files.size());
        out.put("safety_backup", Support.str(safety, "name"));
        out.put("reauth_required", !stillAdmin);
        return out;
    }
}
