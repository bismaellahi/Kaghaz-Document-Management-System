package kaghaz;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Time-based one-time codes (RFC 6238: SHA-1, 6 digits, 30 seconds). */
public final class Totp {
    private Totp() {}

    private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final int PERIOD = 30;

    public static String generateSecret() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 32; i++) sb.append(ALPHABET.charAt(Support.RANDOM.nextInt(32)));
        return sb.toString();
    }

    public static String code(String secret, long step) {
        StringBuilder bits = new StringBuilder();
        for (char ch : secret.toCharArray()) {
            int idx = ALPHABET.indexOf(ch);
            if (idx < 0) idx = 0;
            bits.append(String.format("%5s", Integer.toBinaryString(idx)).replace(' ', '0'));
        }
        byte[] key = new byte[bits.length() / 8];
        for (int i = 0; i < key.length; i++) {
            key[i] = (byte) Integer.parseInt(bits.substring(i * 8, i * 8 + 8), 2);
        }
        byte[] msg = new byte[8];
        for (int i = 7; i >= 0; i--) { msg[i] = (byte) (step & 0xff); step >>= 8; }
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(key, "HmacSHA1"));
            byte[] hash = mac.doFinal(msg);
            int offset = hash[19] & 0x0F;
            long number = ((hash[offset] & 0x7f) << 24) | ((hash[offset + 1] & 0xff) << 16)
                | ((hash[offset + 2] & 0xff) << 8) | (hash[offset + 3] & 0xff);
            return String.format("%06d", number % 1000000);
        } catch (Exception e) {
            throw new RuntimeException("TOTP failed.", e);
        }
    }

    /** Returns the matched time step (one step drift allowed), or null. Used steps are refused. */
    public static Long verify(String secret, String code, long lastStep) {
        long now = Support.nowSec() / PERIOD;
        for (long step = now - 1; step <= now + 1; step++) {
            if (step > lastStep && Crypto.hashEquals(code(secret, step), code)) return step;
        }
        return null;
    }

    public static String uri(String secret, String email, String issuer) {
        return "otpauth://totp/" + urlEncode(issuer) + ":" + urlEncode(email) + "?secret=" + secret + "&issuer=" + urlEncode(issuer);
    }

    private static String urlEncode(String s) {
        return java.net.URLEncoder.encode(s, java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20");
    }
}
