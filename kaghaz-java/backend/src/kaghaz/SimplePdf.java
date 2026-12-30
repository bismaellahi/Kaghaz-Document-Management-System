package kaghaz;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;

/** Tiny PDF writer for demo documents and audit exports (Helvetica, plain text lines). */
public final class SimplePdf {
    private SimplePdf() {}

    private static final class Line {
        String text; double size; double leading; double gap;
        Line(String text, double size, double leading, double gap) { this.text = text; this.size = size; this.leading = leading; this.gap = gap; }
    }

    public static byte[] fromText(String title, String body) {
        double w = 595.0, h = 842.0, margin = 56.0, titleSize = 18.0, bodySize = 11.0, bodyLeading = 16.0;
        List<Line> firstPage = new ArrayList<>();
        for (String line : wrap(title, 18.0, w - 2 * margin, titleSize)) firstPage.add(new Line(line, titleSize, 26.0, 0.0));
        firstPage.add(new Line("", 10.0, 14.0, 18.0));

        List<Line> bodyLines = new ArrayList<>();
        for (String paragraph : Support.splitLines(body == null ? "" : body)) {
            paragraph = paragraph.trim();
            if (paragraph.isEmpty()) { bodyLines.add(new Line("", bodySize, bodyLeading, 0.0)); continue; }
            for (String line : wrap(paragraph, w - 2 * margin, bodySize)) bodyLines.add(new Line(line, bodySize, bodyLeading, 0.0));
            bodyLines.add(new Line("", bodySize, 6.0, 0.0));
        }
        List<List<Line>> pages = new ArrayList<>();
        List<Line> page = new ArrayList<>(firstPage);
        double y = 0.0;
        for (Line line : page) y += line.leading + line.gap;
        double maxY = h - margin;
        for (Line line : bodyLines) {
            if (y + line.leading > maxY) { pages.add(page); page = new ArrayList<>(); y = margin; }
            y += line.leading + line.gap;
            page.add(line);
        }
        if (!page.isEmpty()) pages.add(page);
        return buildPages(pages, w, h, margin, margin);
    }

    public static byte[] fromLines(List<List<String>> inputPages, double fontSize, double leading, boolean landscape) {
        double w = landscape ? 842.0 : 595.0, h = landscape ? 595.0 : 842.0, margin = 30.0;
        List<List<Line>> pages = new ArrayList<>();
        for (List<String> pageLines : inputPages) {
            List<Line> built = new ArrayList<>();
            for (String line : pageLines) built.add(new Line(line == null ? "" : line, fontSize, leading, 0.0));
            if (!built.isEmpty()) pages.add(built);
        }
        if (pages.isEmpty()) {
            List<Line> one = new ArrayList<>();
            one.add(new Line("No data", fontSize, leading, 0.0));
            pages.add(one);
        }
        return buildPages(pages, w, h, margin, h - margin);
    }

    private static byte[] buildPages(List<List<Line>> pages, double w, double h, double marginX, double topMargin) {
        int pageCount = pages.size();
        TreeMap<Integer, String> objects = new TreeMap<>();
        StringBuilder kids = new StringBuilder();
        for (int i = 0; i < pageCount; i++) { if (i > 0) kids.append(' '); kids.append(4 + i * 2).append(" 0 R"); }
        objects.put(1, "<< /Type /Catalog /Pages 2 0 R >>");
        objects.put(2, "<< /Type /Pages /Kids [" + kids + "] /Count " + pageCount + " >>");
        objects.put(3, "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>");
        for (int i = 0; i < pageCount; i++) {
            int pageObj = 4 + i * 2, contentObj = 5 + i * 2;
            objects.put(pageObj, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 " + n(w) + " " + n(h) + "] /Resources << /Font << /F1 3 0 R >> >> /Contents " + contentObj + " 0 R >>");
            StringBuilder stream = new StringBuilder("BT\n");
            double y = h - (h > w ? 56.0 : marginX);
            double x = marginX;
            for (Line line : pages.get(i)) {
                y -= line.gap;
                double leading = Math.max(1.0, line.leading);
                stream.append("/F1 ").append(n(line.size)).append(" Tf\n");
                stream.append("1 0 0 1 ").append(n(x)).append(' ').append(n(Math.max(8.0, y - line.size))).append(" Tm\n");
                stream.append('(').append(escape(line.text)).append(") Tj\n");
                y -= leading;
            }
            stream.append("ET\n");
            byte[] bytes = stream.toString().getBytes(StandardCharsets.ISO_8859_1);
            objects.put(contentObj, "<< /Length " + bytes.length + " >>\nstream\n" + stream + "endstream");
        }
        StringBuilder pdf = new StringBuilder("%PDF-1.4\n%\u00e2\u00e3\u00cf\u00d3\n");
        int[] offsets = new int[objects.lastKey() + 1];
        // Build byte offsets in ISO-8859-1 space.
        java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
        writeAscii(buf, "%PDF-1.4\n%\u00e2\u00e3\u00cf\u00d3\n");
        for (Map.Entry<Integer, String> e : objects.entrySet()) {
            offsets[e.getKey()] = buf.size();
            writeAscii(buf, e.getKey() + " 0 obj\n" + e.getValue() + "\nendobj\n");
        }
        int xrefPos = buf.size();
        int max = objects.lastKey();
        StringBuilder tail = new StringBuilder("xref\n0 " + (max + 1) + "\n0000000000 65535 f \n");
        for (int i = 1; i <= max; i++) tail.append(String.format("%010d 00000 n \n", offsets[i]));
        tail.append("trailer\n<< /Size ").append(max + 1).append(" /Root 1 0 R >>\nstartxref\n").append(xrefPos).append("\n%%EOF\n");
        writeAscii(buf, tail.toString());
        return buf.toByteArray();
    }

    private static void writeAscii(java.io.ByteArrayOutputStream out, String s) {
        byte[] b = s.getBytes(StandardCharsets.ISO_8859_1);
        out.write(b, 0, b.length);
    }

    private static String n(double value) {
        String s = String.format(Locale.ROOT, "%.2f", value);
        s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
        return s.isEmpty() ? "0" : s;
    }

    public static String ascii(String text) {
        if (text == null) text = "";
        String t = Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        StringBuilder sb = new StringBuilder();
        for (char c : t.toCharArray()) sb.append(c >= 0x20 && c <= 0x7e ? c : (c == '\n' || c == '\t' || c == '\r' ? c : '?'));
        return sb.toString();
    }

    private static String escape(String text) {
        String t = ascii(text).replace('\r', ' ').replace('\n', ' ').replace('\t', ' ');
        return t.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)");
    }

    public static List<String> wrap(String text, double fontSize, double maxWidth) {
        return wrap(text, fontSize, maxWidth, null);
    }

    public static List<String> wrap(String text, double fontSize, double maxWidth, Double fixedSize) {
        double size = fixedSize != null ? fixedSize : fontSize;
        int maxChars = Math.max(10, (int) Math.floor(maxWidth / (size * 0.5)));
        List<String> lines = new ArrayList<>();
        String current = "";
        String trimmed = ascii(text).trim();
        if (trimmed.isEmpty()) return lines;
        for (String word : trimmed.split("\\s+")) {
            if (word.length() > maxChars) {
                if (!current.isEmpty()) { lines.add(current); current = ""; }
                for (int i = 0; i < word.length(); i += maxChars) lines.add(word.substring(i, Math.min(word.length(), i + maxChars)));
                continue;
            }
            if (current.isEmpty()) current = word;
            else if (current.length() + 1 + word.length() <= maxChars) current += " " + word;
            else { lines.add(current); current = word; }
        }
        if (!current.isEmpty()) lines.add(current);
        return lines;
    }
}
