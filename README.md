# Kaghaz DMS (Java + HTML/CSS/JavaScript)

Kaghaz DMS is a document management workspace with approvals, version history, encrypted storage,
sharing, comments, expiry reminders, retention, backups, audit trail and compliance tools.

This version replaces the original PHP backend with a **Java 21 backend** and a plain
**HTML/CSS/JavaScript frontend**. The existing `storage/` data (users, password hashes, encrypted files,
audit log hash chain, settings, backups) is fully compatible and stays usable.

## Project layout

```
backend/src/kaghaz/     Java backend (HTTP server, REST API, services)
public/                 Frontend: index.html (SPA shell), about.html, assets/css, assets/js, assets/vendor, photos
lib/                    Third-party jars (Gson 2.11.0, jBCrypt 0.4)
storage/                Data directory: data/*.json, files/*.enc, app.key, backups/, logs/
run.sh                  Compile (when needed) and start the server
.env.example            Configuration template
src_php/                Original PHP project, kept only for reference
```

## Requirements

- Java 21 (JDK) - `javac` and `java` must be available, or set `JAVA_BIN=/path/to/java`.
- No Maven, Gradle, or PHP needed. The HTTP server uses the JDK built-in `com.sun.net.httpserver`.

## Run

```bash
cp .env.example .env      # optional, run.sh does this on first start
./run.sh                  # starts on http://localhost:3004
PORT=8080 ./run.sh        # or pick a port
```

`run.sh` compiles `backend/src/kaghaz/*.java` into `build/classes` when the classes are missing or stale,
then starts `kaghaz.Main`. The app is served at `http://localhost:<port>/`, the static about page at `/about`.

### Environment variables (`.env`)

| Key | Default | Meaning |
| --- | --- | --- |
| `APP_ENV` | `local` | Environment name |
| `APP_DEBUG` | `true` | Shows one-time codes on screen, lists demo accounts on the sign-in page |
| `SEED_DEMO` | `true` | Seeds demo data when the store is empty |
| `APP_KEY` | empty | Base64 32-byte key; empty uses `storage/app.key` (existing key) |
| `MAIL_ENABLED` | `false` | Off = codes are written to `storage/logs/mail.log` |
| `SMTP_HOST/PORT/SECURE/USER/PASS` | | SMTP settings when mail is enabled |
| `TESSERACT_BIN`, `PDFTOTEXT_BIN`, `CLAMSCAN_BIN` | tool names | Optional OCR/PDF/antivirus tools |

## Demo accounts (`APP_DEBUG=true`)

| Role | Email | Password |
| --- | --- | --- |
| Admin | admin@kaghaz.local | Admin@12345 |
| Staff | staff@kaghaz.local | Staff@12345 |
| User | user@kaghaz.local | User@12345 |

Sign-in is two-step: password, then a 6-digit code (email code shown in debug mode, or authenticator app).

## Features

- Users, roles (admin/staff/user), profile, password change, two-factor (email code + TOTP + backup codes), profile data export
- Documents: upload (PDF, DOCX, PNG, JPG, WEBP), versions, rollback, version compare, rename, tags, auto-tagging, auto-category, summaries, Q&A, sensitive-data flags, malware scan, text extraction
- Approvals workflow (draft, review, approved, rejected, published), e-signature, legal hold, retention, expiry dates
- Sharing (view/edit), comments, checkout/checkin, activity timeline, search (title, tags, text), trash/restore/permanent delete
- Folders, categories, notifications, multi-language UI (English, Urdu, Arabic, Chinese)
- Admin: overview dashboard, user management, categories, settings, audit log with hash-chain verification, CSV/PDF audit export, backups (create/download/restore/delete), eDiscovery search and export

## Scheduled maintenance

The same jobs as the old `bin/cron.php` are in `kaghaz.Cron` (expiry reminders, retention archive/trash, trash purge, scheduled backups):

```bash
java -cp "build/classes:lib/gson-2.11.0.jar:lib/jbcrypt-0.4.jar" kaghaz.Cron
```

Run it from the project root, for example every hour with cron. It prints a JSON summary.

## API overview

All API routes are under `/api` and return JSON:

- `POST /api/auth/register|login|verify-otp|resend-otp|forgot-password|reset-password`, `POST /api/auth/logout`, `GET /api/auth/me`
- `GET /api/config`, `GET /api/meta`, `GET /api/stats/me`, `GET /api/about`
- `GET/POST /api/documents`, `GET/PUT/DELETE /api/documents/{id}` and sub-routes (`versions`, `comments`, `share`, `activity`, `checkout`, `checkin`, `workflow`, `sign`, `summary`, `ask`, `download`, `preview`, `restore`, `force`)
- `GET/POST/PUT/DELETE /api/folders`, `POST/PUT/DELETE /api/categories`, `GET /api/notifications`, `PUT /api/profile`, `POST /api/profile/password`, `GET /api/profile/export`
- `GET /api/admin/overview|users|settings|audit|audit/verify|audit/export|backups|ediscovery` and mutations
- `GET /health` for a quick status check

Authentication uses the `kaghaz_token` HttpOnly cookie (or `Authorization: Bearer <token>`).

## Data compatibility

The backend reads and writes the same files as the PHP version: `storage/data/*.json` (collections),
`storage/files/*.enc` (AES-256-GCM encrypted blobs with the existing `storage/app.key`), `storage/backups`,
and `storage/logs`. Existing bcrypt (`$2y$`) password hashes and the existing audit hash chain verify correctly.
