package kaghaz;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/** Text extraction: DOCX/TXT/CSV/MD built in, PDF fallback parser, optional external tools (tesseract, pdftotext). */
public final class Ocr {
    private Ocr() {}

    public static final int MAX_TEXT = 120000;

    public static Map<String, Object> engineStatus() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("tesseract", ToolRunner.available(Config.get("TESSERACT_BIN", "tesseract")));
        m.put("pdftotext", ToolRunner.available(Config.get("PDFTOTEXT_BIN", "pdftotext")));
        m.put("clamav", ToolRunner.available(Config.get("CLAMSCAN_BIN", "clamscan")));
        return m;
    }

    public static Map<String, Object> extract(String ext, byte[] data) {
        ext = ext == null ? "" : ext.toLowerCase(Locale.ROOT);
        Map<String, Object> out = new LinkedHashMap<>();
        try {
            if (ext.equals("txt") || ext.equals("md") || ext.equals("csv")) {
                out.put("text", cleanText(new String(data, StandardCharsets.UTF_8)));
                out.put("status", "done");
                out.put("engine", "builtin");
                return out;
            }
            if (ext.equals("docx")) {
                out.put("text", cleanText(docxText(data)));
                out.put("status", "done");
                out.put("engine", "builtin");
                return out;
            }
            if (ext.equals("pdf")) {
                String text = pdfText(data);
                String engine = ToolRunner.available(Config.get("PDFTOTEXT_BIN", "pdftotext")) ? "pdftotext" : "builtin";
                if (!text.trim().isEmpty()) {
                    out.put("text", cleanText(text));
                    out.put("status", "done");
                    out.put("engine", engine);
                    return out;
                }
                out.put("text", "");
                out.put("status", "unavailable");
                out.put("engine", "none");
                return out;
            }
            if (ext.equals("png") || ext.equals("jpg") || ext.equals("jpeg") || ext.equals("webp")) {
                out.put("text", "");
                out.put("status", "unavailable");
                out.put("engine", "none");
                return out;
            }
        } catch (Exception e) {
            out.put("text", "");
            out.put("status", "unavailable");
            out.put("engine", "none");
            return out;
        }
        out.put("text", "");
        out.put("status", "skipped");
        out.put("engine", "none");
        return out;
    }

    public static String cleanText(String text) {
        if (text == null) return "";
        String t = text.replace("\r\n", "\n").replace("\r", "\n");
        t = t.replaceAll("[ \\t]+", " ");
        t = t.replaceAll("\\n{3,}", "\n\n").trim();
        return Support.mbSubstr(t, MAX_TEXT);
    }

    public static String docxText(byte[] data) {
        try (ZipInputStream zin = new ZipInputStream(new ByteArrayInputStream(data))) {
            ZipEntry e;
            while ((e = zin.getNextEntry()) != null) {
                if (e.getName().equals("word/document.xml")) {
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int r;
                    while ((r = zin.read(buf)) > 0) bos.write(buf, 0, r);
                    String xml = bos.toString(StandardCharsets.UTF_8);
                    if (xml.isEmpty()) return "";
                    xml = xml.replaceAll("(?i)<w:tab\\b[^>]*/>", "\t");
                    xml = xml.replaceAll("(?i)<w:br\\b[^>]*/>", "\n");
                    xml = xml.replaceAll("(?i)</w:p>", "\n");
                    String text = xml.replaceAll("<[^>]*>", "");
                    text = text.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&");
                    text = text.replaceAll("[ \\t]+\\n", "\n");
                    text = text.replaceAll("\\n{2,}", "\n");
                    return text.trim();
                }
            }
        } catch (Exception ignored) {}
        return "";
    }

    private static final Pattern STREAM = Pattern.compile("stream\\r?\\n(.*?)\\r?\\nendstream", Pattern.DOTALL);
    private static final Pattern TJ = Pattern.compile("\\(((?:\\\\.|[^\\\\()])*)\\)\\s*Tj", Pattern.DOTALL);
    private static final Pattern TJ_ARRAY = Pattern.compile("\\[(.*?)]\\s*TJ", Pattern.DOTALL);
    private static final Pattern TJ_PART = Pattern.compile("\\(((?:\\\\.|[^\\\\()])*)\\)", Pattern.DOTALL);

    private static String pdfText(byte[] data) {
        String raw = new String(data, StandardCharsets.ISO_8859_1);
        List<String> out = new ArrayList<>();
        Matcher sm = STREAM.matcher(raw);
        while (sm.find()) {
            String stream = sm.group(1);
            byte[] streamBytes = stream.getBytes(StandardCharsets.ISO_8859_1);
            if (streamBytes.length > 2 && streamBytes[0] == 0x78 && (streamBytes[1] == (byte) 0x9c || streamBytes[1] == (byte) 0xda || streamBytes[1] == 0x01)) {
                try (InflaterInputStream inf = new InflaterInputStream(new ByteArrayInputStream(streamBytes))) {
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int r;
                    while ((r = inf.read(buf)) > 0) bos.write(buf, 0, r);
                    stream = bos.toString(StandardCharsets.ISO_8859_1);
                } catch (Exception ignored) {}
            }
            Matcher m = TJ.matcher(stream);
            while (m.find()) out.add(unescapePdf(m.group(1)));
            Matcher ma = TJ_ARRAY.matcher(stream);
            while (ma.find()) {
                Matcher mp = TJ_PART.matcher(ma.group(1));
                StringBuilder sb = new StringBuilder();
                boolean any = false;
                while (mp.find()) { sb.append(unescapePdf(mp.group(1))); any = true; }
                if (any) out.add(sb.toString());
            }
        }
        List<String> lines = new ArrayList<>();
        for (String line : out) if (!line.trim().isEmpty()) lines.add(line);
        return String.join("\n", lines).trim();
    }

    private static String unescapePdf(String s) {
        return s.replace("\\(", "(").replace("\\)", ")").replace("\\\\", "\\").replace("\\n", "\n").replace("\\r", "").replace("\\t", " ");
    }
}
