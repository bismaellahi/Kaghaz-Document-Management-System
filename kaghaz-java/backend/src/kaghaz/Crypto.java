package kaghaz;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import org.mindrot.jbcrypt.BCrypt;

/** AES-256-GCM file encryption, JWT (HS256), password hashing (bcrypt), OTP hashes. */
public final class Crypto {
    private Crypto() {}

    private static final byte[] MAGIC = "KZ1".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] AAD = "kaghaz-dms-v1".getBytes(StandardCharsets.UTF_8);
    private static byte[] key;

    private static synchronized byte[] key() {
        if (key != null) return key;
        String configured = Config.get("APP_KEY").trim();
        if (!configured.isEmpty()) {
            byte[] raw = Base64.getDecoder().decode(configured);
            if (raw.length != 32) throw new RuntimeException("APP_KEY must be a base64-encoded 32-byte key.");
            return key = raw;
        }
        Path file = Config.storage("app.key");
        try {
            if (Files.isRegularFile(file)) {
                byte[] raw = Base64.getDecoder().decode(Files.readString(file).trim());
                if (raw.length != 32) throw new RuntimeException("storage/app.key is invalid.");
                return key = raw;
            }
            byte[] raw = new byte[32];
            Support.RANDOM.nextBytes(raw);
            Files.createDirectories(file.getParent());
            Files.writeString(file, Base64.getEncoder().encodeToString(raw), StandardCharsets.US_ASCII);
            return key = raw;
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("Cannot write the application encryption key.", e);
        }
    }

    public static byte[] encrypt(byte[] plaintext) {
        try {
            byte[] iv = new byte[12];
            Support.RANDOM.nextBytes(iv);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key(), "AES"), new GCMParameterSpec(128, iv));
            c.updateAAD(AAD);
            byte[] cipher = c.doFinal(plaintext);
            byte[] out = new byte[3 + 12 + cipher.length]; // cipher already includes the 16-byte tag
            System.arraycopy(MAGIC, 0, out, 0, 3);
            System.arraycopy(iv, 0, out, 3, 12);
            System.arraycopy(cipher, cipher.length - 16, out, 15, 16);
            System.arraycopy(cipher, 0, out, 31, cipher.length - 16);
            return out;
        } catch (Exception e) {
            throw new RuntimeException("File encryption failed.", e);
        }
    }

    public static byte[] decrypt(byte[] blob) {
        if (blob == null || blob.length < 31 || blob[0] != 'K' || blob[1] != 'Z' || blob[2] != '1') {
            throw new RuntimeException("Encrypted file has an unsupported format.");
        }
        try {
            try {
                return open(blob, blob.length);
            } catch (javax.crypto.AEADBadTagException e) {
                // Older builds wrote 16 extra zero bytes after the ciphertext. Read those files too.
                if (blob.length >= 47 && Arrays.equals(Arrays.copyOfRange(blob, blob.length - 16, blob.length), new byte[16])) {
                    return open(blob, blob.length - 16);
                }
                throw e;
            }
        } catch (Exception e) {
            throw new RuntimeException("File decryption failed. The file or key is damaged.", e);
        }
    }

    private static byte[] open(byte[] blob, int end) throws Exception {
        byte[] iv = Arrays.copyOfRange(blob, 3, 15);
        byte[] tag = Arrays.copyOfRange(blob, 15, 31);
        byte[] cipher = Arrays.copyOfRange(blob, 31, end);
        byte[] full = new byte[cipher.length + 16];
        System.arraycopy(cipher, 0, full, 0, cipher.length);
        System.arraycopy(tag, 0, full, cipher.length, 16);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key(), "AES"), new GCMParameterSpec(128, iv));
        c.updateAAD(AAD);
        return c.doFinal(full);
    }

    // ---- base64url --------------------------------------------------------
    public static String base64urlEncode(byte[] data) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(data);
    }

    public static byte[] base64urlDecode(String data) {
        int pad = data.length() % 4;
        if (pad != 0) data = data + "=".repeat(4 - pad);
        return Base64.getUrlDecoder().decode(data);
    }

    // ---- JWT --------------------------------------------------------------
    public static String jwtEncode(Map<String, Object> claims) {
        Map<String, Object> header = new LinkedHashMap<>();
        header.put("alg", "HS256");
        header.put("typ", "JWT");
        String h = base64urlEncode(Support.toJson(header).getBytes(StandardCharsets.UTF_8));
        String b = base64urlEncode(Support.toJson(claims).getBytes(StandardCharsets.UTF_8));
        String signing = h + "." + b;
        String sig = base64urlEncode(hmacSha256(signing.getBytes(StandardCharsets.UTF_8), key()));
        return signing + "." + sig;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> jwtDecode(String token) {
        String[] parts = token == null ? new String[0] : token.split("\\.");
        if (parts.length != 3) throw new ApiException("Invalid session token.", 401, "invalid_token");
        String expected = base64urlEncode(hmacSha256((parts[0] + "." + parts[1]).getBytes(StandardCharsets.UTF_8), key()));
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), parts[2].getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException("Invalid session token.", 401, "invalid_token");
        }
        Object header = Support.parseJson(new String(base64urlDecode(parts[0]), StandardCharsets.UTF_8));
        Object claims = Support.parseJson(new String(base64urlDecode(parts[1]), StandardCharsets.UTF_8));
        Map<String, Object> h = Support.asMap(header);
        Map<String, Object> c = Support.asMap(claims);
        if (h == null || !"HS256".equals(Support.str(h, "alg")) || c == null) {
            throw new ApiException("Invalid session token.", 401, "invalid_token");
        }
        if (!c.containsKey("exp") || Support.lng(c, "exp", 0) < Support.nowSec()) {
            throw new ApiException("Session expired. Please sign in again.", 401, "token_expired");
        }
        return c;
    }

    // ---- hashing ----------------------------------------------------------
    private static byte[] hmacSha256(byte[] data, byte[] k) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(k, "HmacSHA256"));
            return mac.doFinal(data);
        } catch (Exception e) {
            throw new RuntimeException("HMAC failed.", e);
        }
    }

    public static String sha256Hex(byte[] data) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(data);
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException("SHA-256 failed.", e);
        }
    }

    public static String hashPassword(String password) {
        return BCrypt.hashpw(password, BCrypt.gensalt(11));
    }

    public static boolean verifyPassword(String password, String hash) {
        if (password == null || hash == null || hash.isEmpty()) return false;
        try {
            String h = hash;
            if (h.startsWith("$2y$")) h = "$2a$" + h.substring(4);
            return BCrypt.checkpw(password, h);
        } catch (Exception e) {
            return false;
        }
    }

    public static String hashOtp(String purpose, String code) {
        return sha256Hex(hmacSha256((purpose + ":" + code).getBytes(StandardCharsets.UTF_8), key()));
    }

    public static boolean hashEquals(String a, String b) {
        if (a == null || b == null) return false;
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    public static String avatarColor(String seed) {
        String[] palette = {"#0f766e", "#b45309", "#4338ca", "#be123c", "#4d7c0f", "#7c3aed", "#0369a1", "#a16207"};
        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        crc.update((seed == null ? "" : seed).getBytes(StandardCharsets.UTF_8));
        long v = crc.getValue();
        // PHP crc32() returns a signed 32-bit int; the palette index uses abs().
        int signed = (int) v;
        long abs = Math.abs((long) signed);
        return palette[(int) (abs % palette.length)];
    }
}
