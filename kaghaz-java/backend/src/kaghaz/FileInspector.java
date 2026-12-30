package kaghaz;

import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;
import javax.imageio.ImageIO;

/** Validates uploads: extension allow-list, size limit, content checks (PDF, DOCX, images, text), malware scan. */
public final class FileInspector {
    private FileInspector() {}

    public static final Map<String, String> MIME_MAP = new LinkedHashMap<>();
    static {
        MIME_MAP.put("pdf", "application/pdf");
        MIME_MAP.put("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        MIME_MAP.put("png", "image/png");
        MIME_MAP.put("jpg", "image/jpeg");
        MIME_MAP.put("jpeg", "image/jpeg");
        MIME_MAP.put("webp", "image/webp");
        MIME_MAP.put("txt", "text/plain");
        MIME_MAP.put("md", "text/plain");
        MIME_MAP.put("csv", "text/csv");
    }

    public static final class Inspected {
        public String ext, mime, originalName, sha256, scanStatus, scanDetail;
        public byte[] data;
        public long size;
    }

    public static String safeName(String name) {
        if (name == null) name = "document";
        name = name.replace('\\', '/');
        name = Support.basename(name);
        name = name.replaceAll("[\\x00-\\x1F\\x7F\"<>:|?*]+", "");
        name = name.strip();
        while (name.startsWith(".") || name.startsWith(" ") || name.startsWith("\t")) name = name.substring(1);
        while (name.endsWith(".") || name.endsWith(" ") || name.endsWith("\t")) name = name.substring(0, name.length() - 1);
        if (name.isEmpty()) name = "document";
        return Support.mbSubstr(name, 160);
    }

    public static Inspected inspect(byte[] source, String originalName, Map<String, Object> settings) {
        if (source == null) throw new ApiException("The uploaded file is missing or unreadable.", 422, "file_missing");
        Inspected out = new Inspected();
        originalName = safeName(originalName);
        String ext = Support.extOf(originalName);
        List<String> allowed = new ArrayList<>();
        for (String e : Support.strList(settings, "allowed_extensions")) allowed.add(e.toLowerCase(Locale.ROOT));
        if (ext.isEmpty() || !allowed.contains(ext) || !MIME_MAP.containsKey(ext)) {
            throw new ApiException("This file type is not allowed. Allowed types: " + String.join(", ", allowed), 422, "file_type_not_allowed");
        }
        if (source.length <= 0) throw new ApiException("The file is empty.", 422, "empty_file");
        long maxBytes = Support.lng(settings, "max_file_size_mb", 20) * 1024 * 1024;
        if (source.length > maxBytes) throw new ApiException("File is too large. The limit is " + Support.lng(settings, "max_file_size_mb", 20) + " MB.", 413, "file_too_large");

        byte[] prepared;
        if (ext.equals("pdf")) {
            validatePdf(source);
            prepared = source;
        } else if (ext.equals("docx")) {
            validateDocx(source);
            prepared = source;
        } else if (ext.equals("png") || ext.equals("jpg") || ext.equals("jpeg") || ext.equals("webp")) {
            validateImage(source, ext);
            prepared = source;
        } else {
            validateText(source);
            prepared = source;
        }

        Map<String, Object> scan = MalwareScanner.scan(prepared);
        if ("infected".equals(Support.str(scan, "status"))) {
            throw new ApiException("The file failed the malware scan: " + Support.str(scan, "detail"), 422, "malware_detected", Support.obj("scan", Support.str(scan, "detail")));
        }
        if (prepared.length > maxBytes) throw new ApiException("File is too large. The limit is " + Support.lng(settings, "max_file_size_mb", 20) + " MB.", 413, "file_too_large");

        out.ext = ext;
        out.mime = MIME_MAP.get(ext);
        out.originalName = originalName;
        out.data = prepared;
        out.size = prepared.length;
        out.sha256 = Crypto.sha256Hex(prepared);
        out.scanStatus = Support.str(scan, "status");
        out.scanDetail = Support.str(scan, "detail");
        return out;
    }

    private static final Pattern PDF_UNSAFE = Pattern.compile("/(JavaScript|JS|Launch|EmbeddedFile)\\b");

    private static void validatePdf(byte[] data) {
        if (data.length < 5 || !(data[0] == '%' && data[1] == 'P' && data[2] == 'D' && data[3] == 'F' && data[4] == '-')) {
            throw new ApiException("The file is not a valid PDF.", 422, "invalid_file");
        }
        String raw = new String(data, StandardCharsets.ISO_8859_1);
        if (PDF_UNSAFE.matcher(raw).find()) {
            throw new ApiException("PDFs with JavaScript, launch actions, or embedded files are not allowed.", 422, "unsafe_content");
        }
    }

    private static final Pattern VBA = Pattern.compile("vbaProject\\.bin$", Pattern.CASE_INSENSITIVE);
    private static final Pattern UNSAFE_EXT = Pattern.compile("\\.(exe|dll|bat|cmd|ps1|js|vbs|scr|com|phtml|php)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern DOC_UNSAFE = Pattern.compile("<w:(altChunk|object|attachedTemplate)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern REL = Pattern.compile("<Relationship\\b[^>]*>", Pattern.CASE_INSENSITIVE);

    private static void validateDocx(byte[] data) {
        Set<String> names = new HashSet<>();
        String document = null, rels = null;
        try (ZipInputStream zin = new ZipInputStream(new ByteArrayInputStream(data))) {
            ZipEntry e;
            while ((e = zin.getNextEntry()) != null) {
                String name = e.getName();
                names.add(name);
                if (name.contains("..") || name.startsWith("/") || name.contains("\\")) {
                    throw new ApiException("The DOCX archive has an unsafe path.", 422, "unsafe_content");
                }
                if (VBA.matcher(name).find()) throw new ApiException("Macro-enabled Word documents are not allowed.", 422, "unsafe_content");
                if (UNSAFE_EXT.matcher(name).find()) throw new ApiException("The DOCX archive contains an unsafe embedded file.", 422, "unsafe_content");
                if (name.equals("word/document.xml") || name.equals("word/_rels/document.xml.rels")) {
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int r;
                    while ((r = zin.read(buf)) > 0) bos.write(buf, 0, r);
                    if (name.equals("word/document.xml")) document = bos.toString(StandardCharsets.UTF_8);
                    else rels = bos.toString(StandardCharsets.UTF_8);
                }
            }
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new ApiException("The file is not a valid DOCX document.", 422, "invalid_file");
        }
        if (!names.contains("[Content_Types].xml") || !names.contains("word/document.xml")) {
            throw new ApiException("The file is not a valid DOCX document.", 422, "invalid_file");
        }
        if (document != null && DOC_UNSAFE.matcher(document).find()) {
            throw new ApiException("DOCX files with embedded objects or external templates are not allowed.", 422, "unsafe_content");
        }
        if (rels != null) {
            Matcher m = REL.matcher(rels);
            while (m.find()) {
                String rel = m.group();
                if (rel.matches("(?is).*TargetMode=[\"']External[\"'].*") && !rel.toLowerCase(Locale.ROOT).contains("hyperlink")) {
                    throw new ApiException("DOCX files with external linked content are not allowed.", 422, "unsafe_content");
                }
            }
        }
    }

    private static void validateImage(byte[] data, String ext) {
        boolean ok;
        if (ext.equals("png")) ok = data.length > 8 && (data[0] & 0xff) == 0x89 && data[1] == 'P' && data[2] == 'N' && data[3] == 'G' && data[4] == 0x0D && data[5] == 0x0A && data[6] == 0x1A && data[7] == 0x0A;
        else if (ext.equals("jpg") || ext.equals("jpeg")) ok = data.length > 3 && (data[0] & 0xff) == 0xFF && (data[1] & 0xff) == 0xD8 && (data[2] & 0xff) == 0xFF;
        else ok = data.length > 12 && data[0] == 'R' && data[1] == 'I' && data[2] == 'F' && data[3] == 'F' && data[8] == 'W' && data[9] == 'E' && data[10] == 'B' && data[11] == 'P';
        if (!ok) throw new ApiException("The file is not a valid " + ext.toUpperCase(Locale.ROOT) + " image.", 422, "invalid_file");
        if (!ext.equals("webp")) {
            try {
                BufferedImage img = ImageIO.read(new ByteArrayInputStream(data));
                if (img == null) throw new ApiException("The image could not be decoded.", 422, "invalid_file");
                int w = img.getWidth(), h = img.getHeight();
                if (w < 1 || h < 1 || w > 12000 || h > 12000) throw new ApiException("The image dimensions are not supported.", 422, "invalid_file");
            } catch (ApiException e) {
                throw e;
            } catch (Exception e) {
                throw new ApiException("The image could not be decoded.", 422, "invalid_file");
            }
        }
    }

    private static void validateText(byte[] data) {
        for (byte b : data) if (b == 0) throw new ApiException("The text file contains binary data.", 422, "invalid_file");
        // Non-printable control characters other than tab/newline/CR suggest a binary file.
        int bad = 0;
        for (byte b : data) {
            int c = b & 0xff;
            if (c < 0x09 || (c > 0x0D && c < 0x20 && c != 0x1B)) bad++;
        }
        if (data.length > 0 && bad > data.length * 0.05) throw new ApiException("The file is not a plain text document.", 422, "invalid_file");
    }
}
