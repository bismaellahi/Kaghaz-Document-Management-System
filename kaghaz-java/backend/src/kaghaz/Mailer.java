package kaghaz;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Base64;

/**
 * Mail delivery: every message is appended to storage/logs/mail.log.
 * In debug mode, codes for accounts without delivery are shown on screen (dev_otp).
 */
public final class Mailer {
    private Mailer() {}

    public static boolean delivers() {
        return !Config.get("SMTP_HOST").trim().isEmpty() || Config.bool("MAIL_ENABLED", false);
    }

    public static boolean showsCode(String to) {
        return Config.isDebug() && (!delivers() || Support.endsWithIgnoreCase(to, ".local"));
    }

    public static boolean send(String to, String subject, String body, String logBody) {
        String line = "[" + Support.nowIso() + "] To: " + to + " | Subject: " + subject + "\n" + (logBody != null ? logBody : body) + "\n" + "-".repeat(72) + "\n";
        try {
            Path log = Config.storage("logs/mail.log");
            Files.createDirectories(log.getParent());
            Files.writeString(log, line, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (Exception e) {
            System.err.println("[mail] " + e.getMessage());
        }
        if (Support.endsWithIgnoreCase(to, ".local")) return false;
        try {
            String host = Config.get("SMTP_HOST").trim();
            if (!host.isEmpty()) {
                Smtp.send(to, subject, body);
                return true;
            }
        } catch (Exception e) {
            System.err.println("[mail] " + e.getMessage());
        }
        return false;
    }

    public static boolean sendOtp(String to, String name, String code, String purpose) {
        String label = "reset".equals(purpose) ? "password reset" : "sign-in verification";
        String body = "Hello " + name + ",\n\nYour Kaghaz DMS code for " + label + " is: " + code
            + "\n\nThis code expires in 10 minutes. If you did not request it, ignore this email.\n";
        boolean show = showsCode(to);
        boolean sent = send(to, "Your Kaghaz DMS verification code", body, show ? null : body.replace(code, "******"));
        return sent || show;
    }

    public static void sendExpiryReminder(String to, String name, String title, String expiryDate) {
        String body = "Hello " + name + ",\n\nThe document \"" + title + "\" expires on " + expiryDate + ".\nPlease review it in Kaghaz DMS.\n";
        send(to, "Document expiry reminder: " + title, body, null);
    }

    /** Minimal SMTP client with STARTTLS/SSL and AUTH LOGIN (used only when SMTP_HOST is set). */
    static final class Smtp {
        static void send(String to, String subject, String body) throws Exception {
            String host = Config.get("SMTP_HOST").trim();
            int port = Config.integer("SMTP_PORT", 587);
            String secure = Config.get("SMTP_SECURE", "tls").toLowerCase();
            String user = Config.get("SMTP_USER", "");
            String pass = Config.get("SMTP_PASS", "");
            String from = Config.get("MAIL_FROM", user.isEmpty() ? "no-reply@kaghaz.local" : user);
            if (!Support.isEmail(to) || !Support.isEmail(from)) throw new RuntimeException("Invalid email address");
            if (!user.isEmpty() && secure.equals("none") && !host.equals("localhost") && !host.equals("127.0.0.1")) {
                throw new RuntimeException("Refusing to send the SMTP password without encryption.");
            }
            java.net.Socket sock = secure.equals("ssl") ? javax.net.ssl.SSLSocketFactory.getDefault().createSocket(host, port) : new java.net.Socket();
            try {
                if (!secure.equals("ssl")) sock.connect(new java.net.InetSocketAddress(host, port), 15000);
                sock.setSoTimeout(15000);
                java.io.BufferedReader in = new java.io.BufferedReader(new java.io.InputStreamReader(sock.getInputStream(), StandardCharsets.UTF_8));
                java.io.Writer out = new java.io.OutputStreamWriter(sock.getOutputStream(), StandardCharsets.UTF_8);
                expect(in, 220);
                cmd(in, out, "EHLO localhost", 250);
                if (secure.equals("tls")) {
                    cmd(in, out, "STARTTLS", 220);
                    javax.net.ssl.SSLSocket ssl = (javax.net.ssl.SSLSocket) ((javax.net.ssl.SSLSocketFactory) javax.net.ssl.SSLSocketFactory.getDefault())
                        .createSocket(sock, host, port, true);
                    ssl.startHandshake();
                    sock = ssl;
                    in = new java.io.BufferedReader(new java.io.InputStreamReader(sock.getInputStream(), StandardCharsets.UTF_8));
                    out = new java.io.OutputStreamWriter(sock.getOutputStream(), StandardCharsets.UTF_8);
                    cmd(in, out, "EHLO localhost", 250);
                }
                if (!user.isEmpty()) {
                    cmd(in, out, "AUTH LOGIN", 334);
                    cmd(in, out, Base64.getEncoder().encodeToString(user.getBytes(StandardCharsets.UTF_8)), 334);
                    cmd(in, out, Base64.getEncoder().encodeToString(pass.getBytes(StandardCharsets.UTF_8)), 235);
                }
                cmd(in, out, "MAIL FROM:<" + from + ">", 250);
                cmd(in, out, "RCPT TO:<" + to + ">", 250);
                cmd(in, out, "DATA", 354);
                String msg = "Date: " + java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME.withZone(java.time.ZoneOffset.UTC).format(java.time.Instant.now())
                    + "\r\nFrom: Kaghaz DMS <" + from + ">\r\nTo: <" + to + ">\r\nSubject: " + subject.replaceAll("[\\r\\n]", " ")
                    + "\r\nMIME-Version: 1.0\r\nContent-Type: text/plain; charset=UTF-8\r\n\r\n" + body.replace("\n", "\r\n").replace("\r\n.", "\r\n..") + "\r\n.\r\n";
                out.write(msg);
                out.flush();
                expect(in, 250);
                out.write("QUIT\r\n");
                out.flush();
            } finally {
                try { sock.close(); } catch (Exception ignored) {}
            }
        }

        private static void cmd(java.io.BufferedReader in, java.io.Writer out, String line, int expect) throws Exception {
            out.write(line + "\r\n");
            out.flush();
            expect(in, expect);
        }

        private static void expect(java.io.BufferedReader in, int code) throws Exception {
            String line;
            int c = -1;
            do {
                line = in.readLine();
                if (line == null) throw new RuntimeException("SMTP connection closed");
                c = Integer.parseInt(line.substring(0, 3));
            } while (line.length() > 3 && line.charAt(3) == '-');
            if (c != code) throw new RuntimeException("SMTP error: " + line);
        }
    }
}
