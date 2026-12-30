package kaghaz;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.zip.*;
import javax.imageio.ImageIO;

/** Creates demo users, categories, folders, documents and shares on first run (debug mode). */
public final class Seeder {
    private Seeder() {}

    public static final List<Map<String, Object>> DEMO_USERS = List.of(
        Support.obj("role", "admin", "name", "Maya Admin", "email", "admin@kaghaz.local", "password", "Admin@12345"),
        Support.obj("role", "staff", "name", "Omar Staff", "email", "staff@kaghaz.local", "password", "Staff@12345"),
        Support.obj("role", "user", "name", "Ayesha User", "email", "user@kaghaz.local", "password", "User@12345")
    );

    public static synchronized void run() {
        Store store = Store.get();
        if (store.get("settings", "global") == null) {
            Map<String, Object> s = new LinkedHashMap<>();
            s.put("key", "global");
            s.putAll(Support.defaultSettings());
            s.put("updated_at", Support.nowIso());
            store.put("settings", s);
        }
        applyStorage100Gb(store);
        if (!store.all("users").isEmpty()) return;
        if (!Config.bool("SEED_DEMO", true) || Config.isProduction()) return;
        try {
            seed();
        } catch (Exception e) {
            System.err.println("[seeder] failed: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private static void applyStorage100Gb(Store store) {
        try {
            if (Support.meta("storage_100gb") != null) return;
            long targetMb = 102400, targetBytes = targetMb * 1048576;
            Map<String, Object> settings = store.get("settings", "global");
            if (settings != null && Support.lng(settings, "default_storage_limit_mb", 0) < targetMb) {
                settings.put("default_storage_limit_mb", targetMb);
                settings.put("updated_at", Support.nowIso());
                store.put("settings", settings);
            }
            for (Map<String, Object> user : store.all("users")) {
                long bytes = Support.lng(user, "storage_limit_bytes", 0);
                if (bytes > 0 && bytes < targetBytes) { user.put("storage_limit_bytes", targetBytes); store.put("users", user); }
            }
            Support.putMeta("storage_100gb", Support.obj("applied_at", Support.nowIso(), "limit_mb", targetMb));
        } catch (Exception e) {
            System.err.println("[seeder] storage upgrade failed: " + e.getMessage());
        }
    }

    private static Map<String, Object> makeUser(Store store, long now, String key, String name, String email, String password, String role, int limitMb, int daysAgo, String timezone) {
        Map<String, Object> u = new LinkedHashMap<>();
        u.put("key", key);
        u.put("name", name);
        u.put("email", email);
        u.put("password_hash", Crypto.hashPassword(password));
        u.put("role", role);
        u.put("status", "active");
        u.put("timezone", timezone);
        u.put("language", "en");
        u.put("twofa_enabled", true);
        u.put("storage_limit_bytes", (long) limitMb * 1024 * 1024);
        u.put("failed_attempts", 0L);
        u.put("locked_until", null);
        u.put("avatar_color", Crypto.avatarColor(email));
        u.put("created_at", Support.nowIso((now - daysAgo * 86400L) * 1000));
        u.put("updated_at", Support.nowIso((now - daysAgo * 86400L) * 1000));
        u.put("last_login_at", Support.nowIso((now - 3600) * 1000));
        store.put("users", u);
        return u;
    }

    private static void seed() throws Exception {
        Store store = Store.get();
        Ctx ctx = new Ctx();
        ctx.ip = "cli";
        ctx.userAgent = "cli";
        long now = Support.nowSec();

        Map<String, Object> admin = makeUser(store, now, "usr_admin", "Maya Admin", "admin@kaghaz.local", "Admin@12345", "admin", 102400, 160, "UTC");
        Map<String, Object> staff = makeUser(store, now, "usr_staff", "Omar Staff", "staff@kaghaz.local", "Staff@12345", "staff", 102400, 120, "UTC");
        Map<String, Object> user = makeUser(store, now, "usr_user", "Ayesha User", "user@kaghaz.local", "User@12345", "user", 102400, 90, "Asia/Karachi");
        makeUser(store, now, "usr_ayesha", "Bilal Khan", "bilal@kaghaz.local", "Bilal@12345", "user", 102400, 60, "Asia/Karachi");

        // Categories
        Object[][] catDefs = {
            {"cat_contracts", "Contracts", "#1d4ed8", "Agreements, leases, and employment contracts.", 84L},
            {"cat_finance", "Finance", "#b45309", "Invoices, tax records, and financial statements.", 120L},
            {"cat_identity", "Identity", "#0f766e", "IDs, certificates, and registration documents.", 60L},
            {"cat_reports", "Reports", "#6d28d9", "Internal reports, proposals, and board packs.", 36L},
            {"cat_policies", "Policies", "#be123c", "Company policies, procedures, and guidelines.", 60L}
        };
        Map<String, Map<String, Object>> catMap = new LinkedHashMap<>();
        for (Object[] c : catDefs) {
            Map<String, Object> cat = new LinkedHashMap<>();
            cat.put("key", c[0]);
            cat.put("name", c[1]);
            cat.put("color", c[2]);
            cat.put("description", c[3]);
            cat.put("retention_months", c[4]);
            cat.put("created_at", Support.nowIso((now - 150 * 86400L) * 1000));
            cat.put("updated_at", Support.nowIso((now - 150 * 86400L) * 1000));
            store.put("categories", cat);
            catMap.put((String) c[0], cat);
        }

        // Folders
        Object[][] folderDefs = {
            {"fld_legal", "Legal", "#1d4ed8", "global", null},
            {"fld_records", "Company Records", "#0f766e", "global", null},
            {"fld_finance", "Finance", "#b45309", "global", null},
            {"fld_my_contracts", "My Contracts", "#1d4ed8", "personal", user.get("key")},
            {"fld_ids", "Personal IDs", "#0f766e", "personal", user.get("key")},
            {"fld_my_finance", "My Finance", "#b45309", "personal", user.get("key")}
        };
        for (Object[] f : folderDefs) {
            Map<String, Object> folder = new LinkedHashMap<>();
            folder.put("key", f[0]);
            folder.put("name", f[1]);
            folder.put("color", f[2]);
            folder.put("scope", f[3]);
            folder.put("owner_id", f[4]);
            folder.put("created_at", Support.nowIso((now - 80 * 86400L) * 1000));
            folder.put("updated_at", Support.nowIso((now - 80 * 86400L) * 1000));
            store.put("folders", folder);
        }

        String contractBody = "EMPLOYMENT CONTRACT\n\nThis Employment Contract is made between Kaghaz Technologies and Ayesha User.\n\n1. Position\nAyesha User is employed as Senior Records Officer. The role starts on 1 February 2026.\n\n2. Salary\nGross salary is PKR 285,000 per month, paid on the last working day of each month.\n\n3. Working hours\nNormal working hours are 40 hours per week. The employee may work remotely two days each week.\n\n4. Confidentiality\nThe employee must keep company records, client lists, and product plans confidential during and after employment.\n\n5. Leave\nAnnual leave is 24 working days per year. Sick leave follows company policy.\n\n6. Termination\nEither party may end this contract with 60 days written notice. The company may terminate immediately for serious misconduct.\n\n7. Renewal\nThis contract renews for one year unless either party gives notice before the expiry date.";
        String leaseBody = "OFFICE LEASE AGREEMENT\n\nThis Office Lease Agreement is made between Clifton Business Park (the Landlord) and Kaghaz Technologies (the Tenant).\n\n1. Premises\nSuite 402, Clifton Business Park, Karachi. The suite has 1,850 square feet of office space.\n\n2. Term\nThe lease starts on 1 March 2025 and ends on 28 February 2026. The tenant has one option to renew for twelve months.\n\n3. Rent\nMonthly rent is PKR 410,000, payable in advance on the first day of each month.\n\n4. Security deposit\nA refundable security deposit equal to two months rent is held by the landlord.\n\n5. Use of premises\nThe tenant may use the premises only for lawful software development and office administration.\n\n6. Maintenance\nThe landlord maintains the building structure, lifts, and common areas. The tenant maintains the interior and equipment.\n\n7. Notice\nEither party may end this lease with 90 days written notice before the end of the term.";
        String q4Body = "Q4 FINANCIAL REPORT 2025\n\nExecutive summary\nRevenue for the fourth quarter was PKR 94.6 million, up 18 percent from the third quarter. Operating costs grew by 6 percent. Net profit was PKR 21.3 million.\n\nRevenue by region\nPakistan contributed 61 percent of revenue. The Middle East contributed 24 percent. Europe contributed 15 percent from new subscription customers.\n\nCosts\nStaff costs increased due to eight new hires in engineering and customer success. Cloud hosting costs fell by 9 percent after the move to reserved capacity.\n\nCash position\nCash and short-term deposits total PKR 188 million at the end of December. The company has no long-term debt.\n\nOutlook\nManagement expects first quarter revenue between PKR 98 million and PKR 103 million. The main risks are currency movement and slower enterprise sales cycles.\n\nRecommendation\nThe board is asked to approve the 2026 budget and the proposed dividend policy.";
        String vendorBody = "VENDOR ONBOARDING POLICY\n\nPurpose\nThis policy explains how Kaghaz Technologies reviews and approves new vendors before they supply goods or services.\n\nScope\nThis policy applies to all employees who buy services, software, or equipment on behalf of the company.\n\n1. Vendor request\nA request must include the vendor legal name, tax registration number, bank details, and the business owner inside the company.\n\n2. Due diligence\nFinance checks company registration and bank details. Legal reviews the contract. Security reviews any vendor that will access company data or systems.\n\n3. Conflict of interest\nEmployees must declare any personal relationship with a vendor before the review starts.\n\n4. Approval limits\nPurchases below PKR 250,000 are approved by the department head. Higher amounts need approval from the Chief Operating Officer.\n\n5. Review cycle\nAll active vendors are reviewed every twelve months. High-risk vendors are reviewed every six months.\n\n6. Records\nSigned contracts and due diligence records are kept for six years.";
        String healthBody = "HEALTH AND SAFETY POLICY\n\n1. Policy statement\nKaghaz Technologies is committed to providing a safe and healthy workplace for employees, contractors, and visitors.\n\n2. Responsibilities\nManagers must ensure that risk assessments are completed for their teams. Every employee must report hazards and accidents on the same day.\n\n3. First aid\nEach office floor has a trained first-aider and a clearly marked first aid kit. The location is shown on the floor plan.\n\n4. Fire safety\nFire exits must stay clear at all times. Fire drills take place twice each year. Floor wardens help with evacuation.\n\n5. Display screen equipment\nEmployees who use a screen for most of the day are entitled to a workstation assessment and eye test support.\n\n6. Remote work\nEmployees working from home must keep a safe work area and report work-related injuries to their manager.\n\n7. Review\nThis policy is reviewed every year by the People and Operations team.";
        String msaBody = "MASTER SERVICES AGREEMENT\n\nThis Master Services Agreement is made between Kaghaz Technologies and Northstar Solutions.\n\n1. Services\nNorthstar Solutions will provide document migration, system configuration, and staff training as described in each statement of work.\n\n2. Term\nThis agreement starts on 1 January 2026 and continues for two years. It renews for one-year terms unless either party gives 60 days written notice.\n\n3. Fees\nFees are stated in each statement of work. Invoices are payable within 30 days of receipt. Late payments may be charged interest at 1 percent per month.\n\n4. Confidentiality\nEach party must protect the other party's confidential information and use it only for this agreement. This duty continues for five years after the agreement ends.\n\n5. Data protection\nThe supplier must encrypt client data at rest and in transit. The supplier must report any data breach within 24 hours.\n\n6. Liability\nEach party's total liability is limited to the fees paid in the twelve months before the claim. This limit does not apply to fraud or wilful misconduct.\n\n7. Governing law\nThis agreement is governed by the laws of England and Wales. The parties will first try to resolve disputes through good-faith negotiation.\n\n8. Renewal notice\nThe client must be notified 60 days before any renewal date.";
        String boardBody = "BOARD PERFORMANCE REPORT\n\nOperating review\nRevenue for the period reached PKR 181 million against a plan of PKR 172 million. Gross margin improved from 71 percent to 74 percent.\n\nCustomers\nNet revenue retention was 112 percent. The company added 34 new business customers and lost 4 accounts to competitors.\n\nProduct\nSearch quality and document preview received the highest customer satisfaction scores. Mobile upload speed remains a priority for the next quarter.\n\nPeople\nVoluntary staff turnover fell to 9 percent. Engagement scores increased by 7 points in the latest survey.\n\nRisks\nA large public-sector contract is delayed. Management is preparing a revised delivery plan and a cash forecast for the board.\n\nActions requested\nThe board is asked to note the report and approve the revised hiring plan.";
        String invoice1 = "INVOICE 1042\n\nFrom: Clifton Office Supplies\nTo: Kaghaz Technologies\nInvoice date: 4 December 2026\nDue date: 18 December 2026\n\n1. Ergonomic chairs (12 units) - PKR 264,000\n2. Standing desk converters (8 units) - PKR 96,000\n3. Delivery and installation - PKR 18,000\n\nSubtotal: PKR 378,000\nSales tax (17 percent): PKR 64,260\nTotal due: PKR 442,260\n\nPayment terms: Net 14 days. Bank details are shown on the attached remittance slip.";
        String invoice2 = "INVOICE 1043\n\nFrom: Secure Hosting Services\nTo: Kaghaz Technologies\nInvoice date: 9 December 2026\nDue date: 8 January 2027\n\n1. Production cloud hosting (December) - USD 1,840\n2. Backup storage in EU region - USD 220\n3. Support plan - USD 340\n\nSubtotal: USD 2,400\nTotal due: USD 2,400\n\nPayment terms: Net 30 days. This invoice is paid by international transfer.";
        String proposalBody = "PROJECT ATLAS PROPOSAL\n\nBackground\nKaghaz Technologies wants to replace shared folders with one managed document workspace. The new system must support approvals, audit trails, and secure sharing.\n\nObjectives\n1. Move 120,000 active documents into the new system by June 2027.\n2. Reduce average approval time from five days to two days.\n3. Give every team a clear view of document ownership and retention dates.\n\nScope\nPhase one covers finance, legal, and people teams. Phase two adds operations and regional offices.\n\nTimeline\nDiscovery takes three weeks. Configuration and migration take eight weeks. Pilot and training take four weeks. Go-live is planned for May 2027.\n\nBudget\nImplementation services are estimated at PKR 6.8 million. Annual licensing is estimated at PKR 2.1 million.\n\nSuccess measures\nAdoption above 85 percent within 60 days, zero critical audit findings, and 99.9 percent system availability.";
        String insuranceBody = "INSURANCE RENEWAL NOTICE\n\nPolicy: Commercial Property and Liability\nPolicy number: CPL-2025-8841\nInsurer: Indus Shield Insurance\nCurrent period: 1 January 2026 to 31 December 2026\n\nRenewal premium: PKR 1,450,000\nRenewal due date: 31 December 2026\n\nCovered locations\nSuite 402, Clifton Business Park, Karachi.\nWarehouse 7, Korangi Industrial Area, Karachi.\n\nSum insured\nOffice contents and equipment: PKR 38 million.\nPublic liability: PKR 25 million per event.\nBusiness interruption: PKR 12 million.\n\nTo renew, confirm the declared values and pay the premium before the due date. Cover stops if payment is late.";
        String taxBody = "TAX REGISTRATION CERTIFICATE\n\nTax Authority: Federal Board of Revenue\nTaxpayer: Kaghaz Technologies (Private) Limited\nRegistration number: REG-882134\nRegistration date: 12 March 2021\nStatus: Active\n\nThis certificate confirms that the taxpayer is registered for sales tax and income tax. The registration covers software development, document services, and related consulting.\n\nAny change to the business name, address, or ownership must be reported within 30 days.";
        String idBody = "NATIONAL IDENTITY CARD\n\nName: AYESHA USER\nID: 35202-1234567-8\nDate of Birth: 14-08-1994\nDate of Issue: 01-01-2024\nAuthority: NADRA";
        String taxPngBody = "TAX REGISTRATION CERTIFICATE\n\nTax Authority: Federal Board of Revenue\nTaxpayer: KAGHAZ TECHNOLOGIES\nRegistration: REG-882134\nDate: 12-03-2021\nStatus: ACTIVE";

        Map<String, Map<String, Object>> docs = new LinkedHashMap<>();
        docs.put("contract", addDoc(ctx, admin, catMap, user, "Employment Contract 2026", "pdf", contractBody, "cat_contracts", "fld_my_contracts", List.of("employment", "contract", "hr", "salary"), "approved", 12, 90, "Signed employment contract for the 2026 cycle.", "Standard terms confirmed by HR.", now));
        docs.put("lease", addDoc(ctx, admin, catMap, user, "Office Lease Agreement", "pdf", leaseBody, "cat_contracts", "fld_my_contracts", List.of("lease", "office", "renewal"), "published", 45, 21, "Clifton Business Park lease with a renewal option.", "", now));
        docs.put("q4", addDoc(ctx, admin, catMap, user, "Q4 Financial Report", "docx", q4Body, "cat_finance", "fld_my_finance", List.of("finance", "q4", "report"), "review", 5, null, "Fourth quarter results and 2026 outlook.", "", now));
        docs.put("vendor", addDoc(ctx, admin, catMap, user, "Vendor Onboarding Policy", "docx", vendorBody, "cat_policies", null, List.of("policy", "vendor", "onboarding"), "draft", 2, null, "Rules for reviewing and approving new vendors.", "", now));
        docs.put("idcard", addDoc(ctx, admin, catMap, user, "National Identity Card", "png", idBody, "cat_identity", "fld_ids", List.of("identity", "cnic", "scan"), "draft", 1, null, "Scanned copy of the national identity card.", "", now));
        docs.put("invoice1", addDoc(ctx, admin, catMap, user, "Invoice 1042 - Office Supplies", "pdf", invoice1, "cat_finance", "fld_my_finance", List.of("invoice", "office", "supplies"), "approved", 9, null, "Clifton Office Supplies invoice for chairs and desks.", "Matched to purchase order PO-2291.", now));
        docs.put("invoice2", addDoc(ctx, admin, catMap, user, "Invoice 1043 - Cloud Hosting", "pdf", invoice2, "cat_finance", "fld_my_finance", List.of("invoice", "hosting", "cloud"), "published", 7, null, "Secure Hosting Services invoice for December.", "", now));
        docs.put("atlas", addDoc(ctx, admin, catMap, user, "Project Atlas Proposal", "docx", proposalBody, "cat_reports", null, List.of("proposal", "atlas", "project"), "draft", 4, null, "Proposal for the new managed document workspace.", "", now));
        docs.put("health", addDoc(ctx, admin, catMap, user, "Health and Safety Policy", "pdf", healthBody, "cat_policies", "fld_records", List.of("policy", "safety", "compliance"), "published", 20, null, "Workplace health and safety commitments.", "", now));
        docs.put("msa", addDoc(ctx, admin, catMap, admin, "Master Services Agreement", "pdf", msaBody, "cat_contracts", "fld_legal", List.of("contract", "msa", "services"), "published", 30, 45, "Northstar Solutions master services agreement.", "", now));
        docs.put("board", addDoc(ctx, admin, catMap, staff, "Board Performance Report", "docx", boardBody, "cat_reports", "fld_records", List.of("report", "board", "performance"), "review", 1, null, "Operating review and actions for the board.", "", now));
        docs.put("insurance", addDoc(ctx, admin, catMap, admin, "Insurance Renewal Notice", "pdf", insuranceBody, "cat_finance", "fld_finance", List.of("insurance", "renewal", "policy"), "approved", 15, 10, "Commercial property and liability renewal notice.", "Values checked with Finance.", now));
        docs.put("tax", addDoc(ctx, admin, catMap, user, "Tax Registration Certificate", "png", taxPngBody, "cat_identity", "fld_ids", List.of("tax", "registration", "certificate"), "approved", 6, null, "Sales and income tax registration certificate.", "Verified.", now));

        DocumentService.shareDocument(ctx, admin, docs.get("msa"), "user@kaghaz.local", "edit");
        DocumentService.shareDocument(ctx, user, docs.get("lease"), "bilal@kaghaz.local", "view");
        DocumentService.shareDocument(ctx, staff, docs.get("board"), "user@kaghaz.local", "view");

        Audit.log(admin, "system.seed", "system", "demo", Support.obj("users", 4L, "documents", (long) docs.size()), null, "cli", "cli");
    }

    private static Map<String, Object> addDoc(Ctx ctx, Map<String, Object> admin, Map<String, Map<String, Object>> catMap, Map<String, Object> owner,
                                              String title, String ext, String body, String categoryId, String folderId, List<String> tags,
                                              String status, int daysAgo, Integer expiresInDays, String description, String reviewNote, long now) throws Exception {
        Store store = Store.get();
        byte[] file = makeFile(ext, title, body);
        String expiry = expiresInDays != null ? Support.utcDate((now + expiresInDays * 86400L) * 1000) : null;
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("title", title);
        meta.put("description", description);
        meta.put("category_id", categoryId);
        meta.put("folder_id", folderId);
        meta.put("tags", tags);
        meta.put("expiry_date", expiry);
        meta.put("auto_tag", false);
        meta.put("auto_categorize", false);
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("skip_quota", true);
        options.put("skip_duplicate", true);
        options.put("status", "draft");
        Map<String, Object> doc = DocumentService.createFromPath(ctx, owner, file, title + "." + ext, meta, options);

        long createdTs = now - daysAgo * 86400L - 3600;
        String createdAt = Support.nowIso(createdTs * 1000);
        doc.put("created_at", createdAt);
        doc.put("updated_at", createdAt);
        doc.put("retention_until", DocumentService.retentionUntil(createdAt, catMap.get(categoryId)));
        doc.put("status", status);
        if ((status.equals("approved") || status.equals("published")) ) {
            doc.put("approved_by", admin.get("key"));
            doc.put("approved_by_name", admin.get("name"));
            doc.put("approved_at", Support.nowIso((createdTs + 3600) * 1000));
            doc.put("approval_note", reviewNote.isEmpty() ? "Reviewed and approved." : reviewNote);
        } else if (status.equals("review")) {
            doc.put("approval_note", "");
        }
        doc.put("published_at", status.equals("published") ? Support.nowIso((createdTs + 7200) * 1000) : null);
        doc = store.put("documents", doc);

        Map<String, Object> version = store.get("versions", Support.str(doc, "current_version_id"));
        if (version != null) {
            version.put("created_at", createdAt);
            store.put("versions", version);
        }
        if (status.equals("review")) {
            Audit.log(owner, "document.submit", "document", Support.str(doc, "key"), Support.obj("title", title, "from", "draft", "to", "review"), null, "cli", "cli");
            DocumentService.notifyApprovers(doc, Support.str(owner, "key"));
        } else if (status.equals("approved") || status.equals("published")) {
            Audit.log(owner, "document.submit", "document", Support.str(doc, "key"), Support.obj("title", title, "from", "draft", "to", "review"), null, "cli", "cli");
            Audit.log(admin, "document.approve", "document", Support.str(doc, "key"), Support.obj("title", title, "note", doc.get("approval_note")), null, "cli", "cli");
            if (status.equals("published")) {
                Audit.log(admin, "document.publish", "document", Support.str(doc, "key"), Support.obj("title", title), null, "cli", "cli");
            }
            DocumentService.notify(Support.str(owner, "key"), "approval", "Document approved", "\"" + title + "\" was approved by " + Support.str(admin, "name") + ".", Support.str(doc, "key"));
            if (status.equals("published")) {
                DocumentService.notify(Support.str(owner, "key"), "approval", "Document published", "\"" + title + "\" is now published.", Support.str(doc, "key"));
            }
        }
        return doc;
    }

    private static byte[] makeFile(String ext, String title, String body) throws Exception {
        switch (ext) {
            case "pdf":
                return SimplePdf.fromText(title, body);
            case "docx":
                return makeDocx(title, body);
            case "png":
                return makePng(body);
            default:
                return body.getBytes(StandardCharsets.UTF_8);
        }
    }

    private static byte[] makeDocx(String title, String body) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bos)) {
            put(zip, "[Content_Types].xml", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>");
            put(zip, "_rels/.rels", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/></Relationships>");
            put(zip, "word/_rels/document.xml.rels", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"/>");
            StringBuilder paragraphs = new StringBuilder();
            String[] lines = (title + "\n\n" + body).split("\\r?\\n", -1);
            for (int i = 0; i < lines.length; i++) {
                String text = lines[i].replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;");
                String bold = i == 0 ? "<w:rPr><w:b/><w:sz w:val=\"32\"/></w:rPr>" : "";
                paragraphs.append("<w:p><w:r>").append(bold).append("<w:t xml:space=\"preserve\">").append(text).append("</w:t></w:r></w:p>");
            }
            put(zip, "word/document.xml", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>" + paragraphs + "<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/></w:sectPr></w:body></w:document>");
        }
        return bos.toByteArray();
    }

    private static void put(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static byte[] makePng(String body) throws IOException {
        int w = 1100, h = 700;
        BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = im.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(241, 236, 224));
        g.fillRect(0, 0, w, h);
        g.setColor(new Color(252, 250, 244));
        g.fillRect(36, 36, w - 72, h - 72);
        g.setColor(new Color(203, 193, 172));
        g.drawRect(36, 36, w - 72, h - 72);
        g.setColor(new Color(15, 81, 50));
        g.fillRect(36, 36, w - 72, 104);
        String[] lines = body.trim().split("\\r?\\n");
        String title = lines.length > 0 ? lines[0] : "DOCUMENT";
        g.setColor(new Color(247, 243, 232));
        g.setFont(new Font("SansSerif", Font.BOLD, 22));
        g.drawString(SimplePdf.ascii(title).toUpperCase(Locale.ROOT), 70, 94);
        int y = 196;
        g.setFont(new Font("Monospaced", Font.PLAIN, 17));
        for (int i = 1; i < lines.length; i++) {
            String text = lines[i].trim();
            if (text.isEmpty()) { y += 14; continue; }
            g.setColor(i <= 2 ? new Color(24, 42, 35) : new Color(93, 104, 96));
            g.drawString(SimplePdf.ascii(text), 80, y);
            y += 40;
            if (y > h - 60) break;
        }
        g.dispose();
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        ImageIO.write(im, "png", bos);
        return bos.toByteArray();
    }
}
