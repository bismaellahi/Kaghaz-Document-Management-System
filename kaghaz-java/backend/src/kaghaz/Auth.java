package kaghaz;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Authentication: JWT sessions, password login, OTP / authenticator 2FA, password reset, lockout. */
public final class Auth {
    private Auth() {}

    public static final String COOKIE = "kaghaz_token";
    private static final int OTP_TTL = 600;
    private static final int OTP_MAX_ATTEMPTS = 5;
    private static final int OTP_LOCK_AFTER = 10;
    private static final int BACKUP_CODE_COUNT = 10;

    public static Map<String, Object> publicUser(Map<String, Object> u) {
        String key = Support.str(u, "key");
        String color = Support.str(u, "avatar_color");
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", key);
        out.put("name", Support.str(u, "name"));
        out.put("email", Support.str(u, "email"));
        String role = Support.str(u, "role");
        out.put("role", role.isEmpty() ? "user" : role);
        String status = Support.str(u, "status");
        out.put("status", status.isEmpty() ? "active" : status);
        String tz = Support.str(u, "timezone");
        out.put("timezone", tz.isEmpty() ? "UTC" : tz);
        String lang = Support.str(u, "language");
        out.put("language", lang.isEmpty() ? "en" : lang);
        out.put("twofa_enabled", u.containsKey("twofa_enabled") ? Support.boolVal(u, "twofa_enabled") : true);
        out.put("totp_enabled", !Support.str(u, "totp_secret").isEmpty());
        out.put("backup_codes_left", (long) Support.listVal(u, "backup_codes").size());
        out.put("storage_limit_bytes", Support.lng(u, "storage_limit_bytes", 0));
        out.put("created_at", u.get("created_at"));
        out.put("last_login_at", u.get("last_login_at"));
        out.put("avatar_color", color.isEmpty() ? Crypto.avatarColor(key) : color);
        return out;
    }

    private static void setCookie(Ctx ctx, String token, long expiresSec) {
        long maxAge = Math.max(0, expiresSec - Support.nowSec());
        ctx.setCookie = COOKIE + "=" + token + "; Expires=" + java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME
            .withZone(java.time.ZoneOffset.UTC).format(java.time.Instant.ofEpochSecond(expiresSec))
            + "; Max-Age=" + maxAge + "; Path=/; HttpOnly; SameSite=Lax";
    }

    public static void clearCookie(Ctx ctx) {
        ctx.setCookie = COOKIE + "=; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Max-Age=0; Path=/; HttpOnly; SameSite=Lax";
    }

    public static Map<String, Object> current(Ctx ctx) {
        if (ctx.resolved) return ctx.user;
        ctx.resolved = true;
        ctx.user = null;
        if (ctx.token == null || ctx.token.isEmpty()) return null;
        Map<String, Object> claims;
        try {
            claims = Crypto.jwtDecode(ctx.token);
            if (!"session".equals(Support.str(claims, "purpose")) || Support.str(claims, "jti").isEmpty() || Support.str(claims, "sub").isEmpty()) return null;
        } catch (ApiException e) {
            clearCookie(ctx);
            return null;
        }
        Store store = Store.get();
        Map<String, Object> session = store.get("sessions", Support.str(claims, "jti"));
        long now = Support.nowSec();
        if (session == null || !Support.str(session, "revoked_at").isEmpty() || Support.ts(Support.str(session, "expires_at")) <= now
            || !Support.str(session, "user_id").equals(Support.str(claims, "sub"))) {
            clearCookie(ctx);
            return null;
        }
        Map<String, Object> settings = Support.settings();
        long idleSeconds = Support.lng(settings, "session_idle_minutes", 30) * 60;
        long lastSeen = Support.ts(Support.str(session, "last_seen_at"));
        if (now - lastSeen > idleSeconds) {
            session.put("revoked_at", Support.nowIso());
            store.put("sessions", session);
            clearCookie(ctx);
            throw new ApiException("Session timed out after inactivity. Please sign in again.", 401, "token_expired");
        }
        Map<String, Object> user = store.get("users", Support.str(claims, "sub"));
        if (user == null) { clearCookie(ctx); return null; }
        if (!"active".equals(Support.str(user, "status"))) {
            clearCookie(ctx);
            throw new ApiException("Your account is blocked. Contact an administrator.", 403, "account_blocked");
        }
        if (now - lastSeen > 30) {
            session.put("last_seen_at", Support.nowIso());
            store.put("sessions", session);
        }
        ctx.user = user;
        ctx.currentUserSet = true;
        return user;
    }

    public static Map<String, Object> requireUser(Ctx ctx) {
        Map<String, Object> user = current(ctx);
        if (user == null) throw new ApiException("Please sign in to continue.", 401, "unauthenticated");
        return user;
    }

    public static Map<String, Object> requireRole(Ctx ctx, String... roles) {
        Map<String, Object> user = requireUser(ctx);
        String role = Support.str(user, "role");
        for (String r : roles) if (r.equals(role)) return user;
        throw new ApiException("You do not have permission to do that.", 403, "forbidden");
    }

    public static Map<String, Object> findUserByEmail(String email) {
        String target = Support.normalizeEmail(email);
        for (Map<String, Object> user : Store.get().all("users")) {
            if (Support.normalizeEmail(Support.str(user, "email")).equals(target)) return user;
        }
        return null;
    }

    public static Map<String, Object> completeLogin(Ctx ctx, Map<String, Object> user) {
        Store store = Store.get();
        Map<String, Object> settings = Support.settings();
        long now = Support.nowSec();
        long ttl = Support.lng(settings, "session_ttl_hours", 8) * 3600;
        String jti = Support.uid("ses");
        long expires = now + ttl;
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("sub", Support.str(user, "key"));
        claims.put("jti", jti);
        claims.put("purpose", "session");
        claims.put("iat", now);
        claims.put("exp", expires);
        String token = Crypto.jwtEncode(claims);
        Map<String, Object> session = new LinkedHashMap<>();
        session.put("key", jti);
        session.put("user_id", Support.str(user, "key"));
        session.put("created_at", Support.nowIso(now * 1000));
        session.put("last_seen_at", Support.nowIso(now * 1000));
        session.put("expires_at", Support.nowIso(expires * 1000));
        session.put("revoked_at", null);
        session.put("ip", ctx.ip);
        session.put("user_agent", ctx.userAgent);
        store.put("sessions", session);
        setCookie(ctx, token, expires);
        ctx.user = user;
        ctx.resolved = true;
        ctx.token = token;
        Audit.log(user, "auth.login", "user", Support.str(user, "key"), Support.obj("email", Support.str(user, "email")), null, ctx.ip, ctx.userAgent);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("token", token);
        out.put("expires_at", Support.nowIso(expires * 1000));
        return out;
    }

    public static Map<String, Object> authenticatePassword(Ctx ctx, String email, String password) {
        email = Support.normalizeEmail(email);
        Store store = Store.get();
        Map<String, Object> settings = Support.settings();
        Map<String, Object> user = findUserByEmail(email);
        if (user == null) {
            Audit.log(null, "auth.login_failed", "user", "", Support.obj("email", email, "reason", "unknown_account"), email, ctx.ip, ctx.userAgent);
            throw new ApiException("Email or password is incorrect.", 401, "invalid_credentials");
        }
        if (!"active".equals(Support.str(user, "status"))) {
            Audit.log(user, "auth.login_failed", "user", Support.str(user, "key"), Support.obj("reason", "blocked"), null, ctx.ip, ctx.userAgent);
            throw new ApiException("Your account is blocked. Contact an administrator.", 403, "account_blocked");
        }
        String lockedUntil = Support.strOrNull(user, "locked_until");
        long now = Support.nowSec();
        if (lockedUntil != null && Support.ts(lockedUntil) > now) {
            long minutes = Math.max(1, (long) Math.ceil((Support.ts(lockedUntil) - now) / 60.0));
            Audit.log(user, "auth.login_failed", "user", Support.str(user, "key"), Support.obj("reason", "locked"), null, ctx.ip, ctx.userAgent);
            throw new ApiException("Too many failed attempts. This account is locked for " + minutes + " more minute(s).", 423, "account_locked", Support.obj("locked_until", lockedUntil));
        }
        if (lockedUntil != null) {
            user.put("locked_until", null);
            user.put("failed_attempts", 0L);
        }
        if (!Crypto.verifyPassword(password, Support.str(user, "password_hash"))) {
            long attempts = Support.lng(user, "failed_attempts", 0) + 1;
            long max = Support.lng(settings, "max_failed_logins", 5);
            if (attempts >= max) {
                long lockMin = Support.lng(settings, "lockout_minutes", 15);
                user.put("locked_until", Support.nowIso(now * 1000 + lockMin * 60000));
                user.put("failed_attempts", 0L);
                store.put("users", user);
                Audit.log(user, "auth.account_locked", "user", Support.str(user, "key"), Support.obj("minutes", lockMin), null, ctx.ip, ctx.userAgent);
                throw new ApiException("Too many failed attempts. This account is locked for " + lockMin + " minute(s).", 423, "account_locked", Support.obj("locked_until", user.get("locked_until")));
            }
            user.put("failed_attempts", attempts);
            store.put("users", user);
            Audit.log(user, "auth.login_failed", "user", Support.str(user, "key"), Support.obj("reason", "bad_password", "attempt", attempts, "max", max), null, ctx.ip, ctx.userAgent);
            long left = max - attempts;
            throw new ApiException("Email or password is incorrect. " + left + " attempt(s) left before the account locks.", 401, "invalid_credentials", Support.obj("attempts_left", left));
        }
        user.put("failed_attempts", 0L);
        user.put("locked_until", null);
        store.put("users", user);
        return user;
    }

    public static boolean needsTwoFactor(Map<String, Object> user) {
        Map<String, Object> settings = Support.settings();
        return Support.boolVal(settings, "force_2fa") || Support.boolVal(user, "twofa_enabled") || !Support.str(user, "totp_secret").isEmpty();
    }

    public static void assertNotLocked(Map<String, Object> user) {
        String locked = Support.strOrNull(user, "locked_until");
        if (locked != null && Support.ts(locked) > Support.nowSec()) {
            throw new ApiException("Too many wrong codes. This account is locked for a while.", 423, "account_locked", Support.obj("locked_until", locked));
        }
    }

    public static void registerCodeFailure(Map<String, Object> user) {
        long failed = Support.lng(user, "otp_failed", 0) + 1;
        user.put("otp_failed", failed);
        if (failed >= OTP_LOCK_AFTER) {
            long minutes = Support.lng(Support.settings(), "lockout_minutes", 15);
            user.put("otp_failed", 0L);
            user.put("locked_until", Support.nowIso(System.currentTimeMillis() + minutes * 60000));
            Audit.log(user, "auth.account_locked", "user", Support.str(user, "key"), Support.obj("minutes", minutes, "reason", "bad_codes"), null);
        }
        Store.get().put("users", user);
    }

    /** Checks an authenticator code or a one-use backup code. Updates the in-memory user record on success. */
    public static boolean consumeSecondFactor(Map<String, Object> user, String code) {
        code = java.util.Arrays.stream((code == null ? "" : code).split("[\\s-]")).reduce("", String::concat).toUpperCase(Locale.ROOT);
        if (code.matches("^\\d{6}$")) {
            String secretB64 = Support.str(user, "totp_secret");
            if (secretB64.isEmpty()) return false;
            String secret = new String(Crypto.decrypt(Base64.getDecoder().decode(secretB64)), StandardCharsets.UTF_8);
            Long step = Totp.verify(secret, code, Support.lng(user, "totp_last_step", 0));
            if (step == null) return false;
            user.put("totp_last_step", step);
            return true;
        }
        String hash = Crypto.hashOtp("backup", code);
        List<Object> codes = Support.listVal(user, "backup_codes");
        for (int i = 0; i < codes.size(); i++) {
            if (Crypto.hashEquals(String.valueOf(codes.get(i)), hash)) {
                List<Object> next = new ArrayList<>(codes);
                next.remove(i);
                user.put("backup_codes", next);
                Audit.log(user, "auth.backup_code_used", "user", Support.str(user, "key"), Support.obj("left", (long) next.size()), null);
                return true;
            }
        }
        return false;
    }

    public static Map<String, Object> newBackupCodes() {
        List<String> plain = new ArrayList<>();
        List<Object> hashes = new ArrayList<>();
        for (int i = 0; i < BACKUP_CODE_COUNT; i++) {
            String raw = Support.hex(5).toUpperCase(Locale.ROOT);
            plain.add(raw.substring(0, 5) + "-" + raw.substring(5));
            hashes.add(Crypto.hashOtp("backup", raw));
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("plain", plain);
        out.put("hashes", hashes);
        return out;
    }

    public static Map<String, Object> issueLoginChallenge(Ctx ctx, Map<String, Object> user) {
        Store store = Store.get();
        String jti = Support.uid("otp");
        long now = Support.nowSec();
        String method = Support.str(user, "totp_secret").isEmpty() ? "email" : "totp";
        String code = Support.randomCode(6);
        Map<String, Object> rec = new LinkedHashMap<>();
        rec.put("key", jti);
        rec.put("user_id", Support.str(user, "key"));
        rec.put("email", Support.str(user, "email"));
        rec.put("purpose", "login");
        rec.put("code_hash", Crypto.hashOtp("login", code));
        rec.put("expires_at", Support.nowIso((now + OTP_TTL) * 1000));
        rec.put("attempts", 0L);
        rec.put("used_at", null);
        rec.put("created_at", Support.nowIso(now * 1000));
        store.put("otp_codes", rec);
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("sub", Support.str(user, "key"));
        claims.put("jti", jti);
        claims.put("purpose", "2fa");
        claims.put("iat", now);
        claims.put("exp", now + OTP_TTL);
        String challenge = Crypto.jwtEncode(claims);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("challenge", challenge);
        out.put("method", method);
        if (method.equals("totp")) return out;
        if (!Mailer.sendOtp(Support.str(user, "email"), Support.str(user, "name"), code, "login")) {
            throw new ApiException("The verification email could not be sent. Please contact your administrator.", 502, "mail_failed");
        }
        Audit.log(user, "auth.otp_sent", "user", Support.str(user, "key"), Support.obj("purpose", "login"), null, ctx.ip, ctx.userAgent);
        if (Mailer.showsCode(Support.str(user, "email"))) out.put("dev_otp", code);
        return out;
    }

    private static Map<String, Object> decodeChallenge(String challenge, String purpose) {
        Map<String, Object> claims;
        try {
            claims = Crypto.jwtDecode(challenge);
        } catch (ApiException e) {
            throw new ApiException("This verification code expired. Start again.", 401, "challenge_expired");
        }
        if (!purpose.equals(Support.str(claims, "purpose")) || Support.str(claims, "jti").isEmpty() || Support.str(claims, "sub").isEmpty()) {
            throw new ApiException("Invalid verification challenge.", 401, "invalid_challenge");
        }
        return claims;
    }

    public static Map<String, Object> resendOtp(String challenge) {
        Map<String, Object> claims = decodeChallenge(challenge, "2fa");
        Store store = Store.get();
        Map<String, Object> record = store.get("otp_codes", Support.str(claims, "jti"));
        if (record == null || record.get("used_at") != null) {
            throw new ApiException("This verification code expired. Start again.", 401, "challenge_expired");
        }
        Map<String, Object> user = store.get("users", Support.str(claims, "sub"));
        if (user == null || !"active".equals(Support.str(user, "status"))) {
            throw new ApiException("Account is not available.", 403, "forbidden");
        }
        assertNotLocked(user);
        if (!Support.str(user, "totp_secret").isEmpty()) {
            throw new ApiException("Use the code from your authenticator app.", 422, "totp_required");
        }
        String code = Support.randomCode(6);
        record.put("code_hash", Crypto.hashOtp("login", code));
        record.put("expires_at", Support.nowIso(System.currentTimeMillis() + OTP_TTL * 1000L));
        record.put("attempts", 0L);
        record.put("created_at", Support.nowIso());
        store.put("otp_codes", record);
        if (!Mailer.sendOtp(Support.str(user, "email"), Support.str(user, "name"), code, "login")) {
            throw new ApiException("The verification email could not be sent. Please contact your administrator.", 502, "mail_failed");
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("challenge", challenge);
        if (Mailer.showsCode(Support.str(user, "email"))) out.put("dev_otp", code);
        return out;
    }

    public static Map<String, Object> verifyLoginOtp(Ctx ctx, String challenge, String code) {
        Map<String, Object> claims = decodeChallenge(challenge, "2fa");
        Store store = Store.get();
        Map<String, Object> record = store.get("otp_codes", Support.str(claims, "jti"));
        if (record == null || !"login".equals(Support.str(record, "purpose")) || record.get("used_at") != null
            || Support.ts(Support.str(record, "expires_at")) < Support.nowSec()) {
            throw new ApiException("This code expired. Request a new one.", 401, "otp_expired");
        }
        if (Support.lng(record, "attempts", 0) >= OTP_MAX_ATTEMPTS) {
            throw new ApiException("Too many wrong codes. Request a new one.", 429, "otp_attempts");
        }
        Map<String, Object> user = store.get("users", Support.str(claims, "sub"));
        if (user == null || !"active".equals(Support.str(user, "status"))) {
            throw new ApiException("This account is not available.", 403, "account_blocked");
        }
        assertNotLocked(user);
        boolean valid;
        if (!Support.str(user, "totp_secret").isEmpty()) {
            valid = consumeSecondFactor(user, code);
        } else {
            String digits = (code == null ? "" : code).replaceAll("\\D", "");
            valid = digits.length() == 6 && Crypto.hashEquals(Support.str(record, "code_hash"), Crypto.hashOtp("login", digits));
        }
        if (!valid) {
            long attempts = Support.lng(record, "attempts", 0) + 1;
            record.put("attempts", attempts);
            store.put("otp_codes", record);
            registerCodeFailure(user);
            throw new ApiException("That code is not correct. Check it and try again.", 401, "invalid_otp", Support.obj("attempts_left", Math.max(0, OTP_MAX_ATTEMPTS - attempts)));
        }
        record.put("used_at", Support.nowIso());
        store.put("otp_codes", record);
        user.put("otp_failed", 0L);
        user.put("last_login_at", Support.nowIso());
        store.put("users", user);
        return user;
    }

    public static Map<String, Object> forgotPassword(String email) {
        email = Support.normalizeEmail(email);
        Map<String, Object> user = findUserByEmail(email);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("message", "If an active account uses that email, a reset code has been sent.");
        if (user == null || !"active".equals(Support.str(user, "status"))) return out;
        Store store = Store.get();
        long now = Support.nowSec();
        for (Map<String, Object> old : store.all("otp_codes")) {
            if (Support.str(old, "user_id").equals(Support.str(user, "key")) && "reset".equals(Support.str(old, "purpose")) && old.get("used_at") == null) {
                old.put("used_at", Support.nowIso());
                store.put("otp_codes", old);
            }
        }
        String code = Support.randomCode(6);
        Map<String, Object> rec = new LinkedHashMap<>();
        rec.put("key", Support.uid("rst"));
        rec.put("user_id", Support.str(user, "key"));
        rec.put("email", Support.str(user, "email"));
        rec.put("purpose", "reset");
        rec.put("code_hash", Crypto.hashOtp("reset", code));
        rec.put("expires_at", Support.nowIso((now + OTP_TTL) * 1000));
        rec.put("attempts", 0L);
        rec.put("used_at", null);
        rec.put("created_at", Support.nowIso(now * 1000));
        store.put("otp_codes", rec);
        Mailer.sendOtp(Support.str(user, "email"), Support.str(user, "name"), code, "reset");
        Audit.log(user, "auth.password_reset_requested", "user", Support.str(user, "key"), new LinkedHashMap<>(), null);
        if (Mailer.showsCode(Support.str(user, "email"))) out.put("dev_otp", code);
        return out;
    }

    public static void resetPassword(String email, String code, String newPassword) {
        Support.validatePassword(newPassword);
        email = Support.normalizeEmail(email);
        Map<String, Object> user = findUserByEmail(email);
        Store store = Store.get();
        List<Map<String, Object>> records = new ArrayList<>();
        if (user != null) {
            for (Map<String, Object> r : store.all("otp_codes")) {
                if (Support.str(r, "user_id").equals(Support.str(user, "key")) && "reset".equals(Support.str(r, "purpose")) && r.get("used_at") == null) records.add(r);
            }
        }
        records.sort((a, b) -> Support.str(b, "created_at").compareTo(Support.str(a, "created_at")));
        if (records.size() > 3) records = new ArrayList<>(records.subList(0, 3));
        String digits = (code == null ? "" : code).replaceAll("\\D", "");
        Map<String, Object> matched = null;
        Map<String, Object> latestActive = records.isEmpty() ? null : records.get(0);
        for (Map<String, Object> record : records) {
            if (Support.ts(Support.str(record, "expires_at")) < Support.nowSec() || Support.lng(record, "attempts", 0) >= OTP_MAX_ATTEMPTS) continue;
            if (digits.length() == 6 && Crypto.hashEquals(Support.str(record, "code_hash"), Crypto.hashOtp("reset", digits))) { matched = record; break; }
        }
        if (matched == null) {
            if (latestActive != null && Support.ts(Support.str(latestActive, "expires_at")) >= Support.nowSec()) {
                latestActive.put("attempts", Support.lng(latestActive, "attempts", 0) + 1);
                store.put("otp_codes", latestActive);
            }
            throw new ApiException("That reset code is invalid or expired. Request a new one.", 422, "invalid_reset_code");
        }
        matched.put("used_at", Support.nowIso());
        store.put("otp_codes", matched);
        user.put("password_hash", Crypto.hashPassword(newPassword));
        user.put("failed_attempts", 0L);
        user.put("locked_until", null);
        user.put("updated_at", Support.nowIso());
        store.put("users", user);
        revokeSessions(Support.str(user, "key"), null);
        Audit.log(user, "auth.password_reset", "user", Support.str(user, "key"), new LinkedHashMap<>(), null);
    }

    public static int revokeSessions(String userId, String exceptJti) {
        Store store = Store.get();
        int count = 0;
        for (Map<String, Object> session : store.all("sessions")) {
            if (Support.str(session, "user_id").equals(userId) && Support.str(session, "revoked_at").isEmpty()
                && (exceptJti == null || !Support.str(session, "key").equals(exceptJti))) {
                session.put("revoked_at", Support.nowIso());
                store.put("sessions", session);
                count++;
            }
        }
        return count;
    }

    public static String currentSessionJti(Ctx ctx) {
        if (ctx.token == null || ctx.token.isEmpty()) return null;
        try {
            Map<String, Object> claims = Crypto.jwtDecode(ctx.token);
            String jti = Support.str(claims, "jti");
            return jti.isEmpty() ? null : jti;
        } catch (Exception e) {
            return null;
        }
    }

    public static void logout(Ctx ctx) {
        String jti = currentSessionJti(ctx);
        if (jti != null) {
            Map<String, Object> session = Store.get().get("sessions", jti);
            if (session != null) {
                session.put("revoked_at", Support.nowIso());
                Store.get().put("sessions", session);
            }
        }
        Map<String, Object> user = ctx.user;
        if (user != null) Audit.log(user, "auth.logout", "user", Support.str(user, "key"), new LinkedHashMap<>(), null, ctx.ip, ctx.userAgent);
        clearCookie(ctx);
        ctx.user = null;
        ctx.resolved = true;
    }
}
