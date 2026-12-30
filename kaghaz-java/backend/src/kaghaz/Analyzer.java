package kaghaz;

import java.util.*;
import java.util.regex.*;

/** Lightweight local text analysis: keywords, auto-category, sensitive flags, summary, Q&A, line diff. */
public final class Analyzer {
    private Analyzer() {}

    private static final Set<String> STOPWORDS = new HashSet<>(Arrays.asList(
        "this", "that", "with", "from", "have", "will", "shall", "your", "their", "there", "which", "would", "could",
        "should", "about", "into", "under", "after", "before", "between", "other", "such", "than", "then", "them",
        "they", "been", "were", "what", "when", "where", "whom", "while", "also", "each", "more", "most", "must",
        "might", "does", "done", "being", "here", "upon", "over", "only", "both", "same", "very", "document", "page",
        "file", "files", "section", "dated", "https", "http", "www", "com"
    ));

    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]{3,}");

    public static List<String> tokens(String text) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        Matcher m = WORD.matcher(text.toLowerCase(Locale.ROOT));
        while (m.find()) {
            String w = m.group();
            if (!STOPWORDS.contains(w) && !w.matches("^\\d+$")) out.add(w);
        }
        return out;
    }

    public static List<String> keywordTags(String text, int limit) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String word : tokens(text)) {
            if (word.codePointCount(0, word.length()) < 4) continue;
            counts.merge(word, 1, Integer::sum);
        }
        List<Map.Entry<String, Integer>> entries = new ArrayList<>(counts.entrySet());
        entries.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        List<String> tags = new ArrayList<>();
        for (Map.Entry<String, Integer> e : entries) {
            if (e.getValue() < 1) continue;
            tags.add(Support.mbSubstr(e.getKey(), 24));
            if (tags.size() >= limit) break;
        }
        return tags;
    }

    private static int substrCount(String haystack, String needle) {
        if (needle.isEmpty()) return 0;
        int count = 0, idx = 0;
        while ((idx = haystack.indexOf(needle, idx)) >= 0) { count++; idx += needle.length(); }
        return count;
    }

    public static String autoCategory(String title, String text, List<Map<String, Object>> categories) {
        if (categories == null || categories.isEmpty()) return null;
        String haystack = (title + "\n" + (text == null ? "" : text)).toLowerCase(Locale.ROOT);
        Map<String, List<String>> roots = new LinkedHashMap<>();
        roots.put("contract", Arrays.asList("contract", "agreement", "lease", "nda", "employment", "terms", "party", "parties", "signature", "termination"));
        roots.put("finance", Arrays.asList("invoice", "bill", "receipt", "financial", "tax", "budget", "salary", "payment", "balance", "ledger"));
        roots.put("report", Arrays.asList("report", "statement", "summary", "performance", "quarterly", "annual", "analysis", "findings"));
        roots.put("identity", Arrays.asList("identity", "passport", "cnic", "license", "card", "national", "citizen", "date of birth"));
        roots.put("policy", Arrays.asList("policy", "procedure", "guideline", "compliance", "onboarding", "safety", "code of conduct"));
        String best = null;
        int bestScore = 0;
        for (Map<String, Object> cat : categories) {
            String name = Support.str(cat, "name").toLowerCase(Locale.ROOT);
            int score = 0;
            for (Map.Entry<String, List<String>> e : roots.entrySet()) {
                if (name.contains(e.getKey())) for (String kw : e.getValue()) score += substrCount(haystack, kw);
            }
            for (String word : name.split("\\s+")) {
                if (word.codePointCount(0, word.length()) >= 4) score += substrCount(haystack, word) * 2;
            }
            if (score > bestScore) { bestScore = score; best = Support.str(cat, "key"); }
        }
        return bestScore >= 2 ? best : null;
    }

    private static final Pattern CNIC = Pattern.compile("\\b\\d{5}-\\d{7}-\\d\\b");
    private static final Pattern CARD = Pattern.compile("\\b(?:\\d[ -]?){13,19}\\b");
    private static final Pattern PASSPORT = Pattern.compile("\\b[A-Z]{2}\\d{7}\\b");
    private static final Pattern EMAIL = Pattern.compile("\\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}\\b");

    public static List<String> sensitiveFlags(String text) {
        List<String> flags = new ArrayList<>();
        if (text == null) return flags;
        if (CNIC.matcher(text).find()) flags.add("CNIC number");
        Matcher cm = CARD.matcher(text);
        while (cm.find()) {
            String digits = cm.group().replaceAll("\\D", "");
            if (digits.length() >= 13 && digits.length() <= 19 && luhn(digits)) { flags.add("Payment card number"); break; }
        }
        if (PASSPORT.matcher(text).find()) flags.add("Passport number");
        if (EMAIL.matcher(text).find()) flags.add("Email address");
        return new ArrayList<>(new LinkedHashSet<>(flags));
    }

    private static boolean luhn(String digits) {
        int sum = 0;
        boolean alt = false;
        for (int i = digits.length() - 1; i >= 0; i--) {
            int n = digits.charAt(i) - '0';
            if (alt) { n *= 2; if (n > 9) n -= 9; }
            sum += n;
            alt = !alt;
        }
        return sum % 10 == 0;
    }

    private static final Pattern SENTENCE_SPLIT = Pattern.compile("(?<=[.!?\\u06D4])\\s+");

    private static String[] splitSentences(String text) {
        return SENTENCE_SPLIT.split(text);
    }

    public static String summary(String text, int limit) {
        String t = text == null ? "" : text.replaceAll("\\s+", " ").trim();
        if (t.isEmpty()) return "";
        String[] sentences = splitSentences(t);
        List<String> picked = new ArrayList<>();
        int length = 0;
        for (String raw : sentences) {
            String sentence = raw.trim();
            if (sentence.isEmpty()) continue;
            int len = sentence.codePointCount(0, sentence.length());
            if (length + len > limit && !picked.isEmpty()) break;
            picked.add(sentence);
            length += len + 1;
            if (picked.size() >= 3) break;
        }
        String summary = String.join(" ", picked);
        int total = summary.codePointCount(0, summary.length());
        return total > limit ? Support.mbSubstr(summary, limit - 1) + "..." : summary;
    }

    public static Map<String, Object> ask(String text, String question) {
        String t = text == null ? "" : text.replaceAll("\\s+", " ").trim();
        Map<String, Object> out = new LinkedHashMap<>();
        if (t.isEmpty()) {
            out.put("answer", "This document has no searchable text yet. Install Tesseract or pdftotext, then upload a new version to enable Q&A.");
            out.put("snippets", new ArrayList<>());
            out.put("mode", "extractive");
            return out;
        }
        Set<String> qWords = new LinkedHashSet<>(tokens(question));
        if (qWords.isEmpty()) {
            out.put("answer", "Ask a question with a few specific words, such as \"When does the contract renew?\"");
            out.put("snippets", new ArrayList<>());
            out.put("mode", "extractive");
            return out;
        }
        String[] sentences = splitSentences(t);
        List<Map<String, Object>> scored = new ArrayList<>();
        for (int i = 0; i < sentences.length; i++) {
            String sentence = sentences[i];
            String lower = sentence.toLowerCase(Locale.ROOT);
            int score = 0;
            for (String word : qWords) {
                if (lower.contains(word)) score += 2;
                else if (word.codePointCount(0, word.length()) > 5 && lower.contains(Support.mbSubstr(word, 5))) score += 1;
            }
            if (score > 0) {
                double bonus = Math.min(1.0, sentence.codePointCount(0, sentence.length()) / 400.0);
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("index", (long) i);
                row.put("score", score + bonus);
                row.put("sentence", sentence.trim());
                scored.add(row);
            }
        }
        scored.sort((a, b) -> Double.compare(((Number) b.get("score")).doubleValue(), ((Number) a.get("score")).doubleValue()));
        List<Map<String, Object>> top = new ArrayList<>(scored.subList(0, Math.min(3, scored.size())));
        top.sort((a, b) -> Long.compare(((Number) a.get("index")).longValue(), ((Number) b.get("index")).longValue()));
        List<String> snippets = new ArrayList<>();
        for (Map<String, Object> row : top) snippets.add(Support.mbSubstr(Support.str(row, "sentence"), 420));
        if (snippets.isEmpty()) {
            out.put("answer", "I could not find that in this document. Try different words, or check another version.");
            out.put("snippets", new ArrayList<>());
            out.put("mode", "extractive");
            return out;
        }
        out.put("answer", String.join(" ", snippets));
        out.put("snippets", snippets);
        out.put("mode", "extractive");
        return out;
    }

    public static List<Map<String, Object>> diffLines(String oldText, String newText, int maxLines) {
        List<String> a = Support.splitLines(oldText == null ? "" : oldText.trim());
        List<String> b = Support.splitLines(newText == null ? "" : newText.trim());
        if (a.size() > maxLines) a = new ArrayList<>(a.subList(0, maxLines));
        if (b.size() > maxLines) b = new ArrayList<>(b.subList(0, maxLines));
        int n = a.size(), m = b.size();
        int[][] dp = new int[n + 1][m + 1];
        for (int i = n - 1; i >= 0; i--) {
            for (int j = m - 1; j >= 0; j--) {
                dp[i][j] = a.get(i).equals(b.get(j)) ? dp[i + 1][j + 1] + 1 : Math.max(dp[i + 1][j], dp[i][j + 1]);
            }
        }
        List<Map<String, Object>> out = new ArrayList<>();
        int i = 0, j = 0;
        while (i < n && j < m) {
            if (a.get(i).equals(b.get(j))) { out.add(Support.obj("type", "same", "text", a.get(i))); i++; j++; }
            else if (dp[i + 1][j] >= dp[i][j + 1]) { out.add(Support.obj("type", "del", "text", a.get(i))); i++; }
            else { out.add(Support.obj("type", "add", "text", b.get(j))); j++; }
        }
        while (i < n) out.add(Support.obj("type", "del", "text", a.get(i++)));
        while (j < m) out.add(Support.obj("type", "add", "text", b.get(j++)));
        return out;
    }
}
