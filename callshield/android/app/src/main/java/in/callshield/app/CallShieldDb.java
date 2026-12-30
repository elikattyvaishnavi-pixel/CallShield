package in.callshield.app;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Local-only SQLite database for CallShield (zero network, allowBackup=false).
 * Stores multiple trusted family contacts and structured PII-redacted incident logs
 * ready for Evidence JSON export to 1930 / cybercrime.gov.in.
 */
public final class CallShieldDb extends SQLiteOpenHelper {

    public static final int MAX_CONTACTS = 5;
    private static final int MAX_INCIDENTS = 500;
    private static final String DB_NAME = "callshield_local.db";
    private static final int DB_VERSION = 1;
    private static final String PREFS = "callshield_state";

    private static volatile CallShieldDb instance;
    private final Context appContext;

    public static final class TrustedContact {
        public final long id;
        public final String name;
        public final String relation;
        public final String phone;
        public final boolean isPrimary;

        public TrustedContact(long id, String name, String relation, String phone, boolean isPrimary) {
            this.id = id;
            this.name = name;
            this.relation = relation;
            this.phone = phone;
            this.isPrimary = isPrimary;
        }
    }

    public static final class IncidentRecord {
        public final long id;
        public final long tsMs;
        public final String eventType;
        public final String callerLabel;
        public final int riskScore;
        public final String riskLevel;
        public final String signals;
        public final String summary;

        public IncidentRecord(
                long id, long tsMs, String eventType, String callerLabel,
                int riskScore, String riskLevel, String signals, String summary) {
            this.id = id;
            this.tsMs = tsMs;
            this.eventType = eventType;
            this.callerLabel = callerLabel;
            this.riskScore = riskScore;
            this.riskLevel = riskLevel;
            this.signals = signals;
            this.summary = summary;
        }
    }

    public static CallShieldDb get(Context context) {
        if (instance == null) {
            synchronized (CallShieldDb.class) {
                if (instance == null) {
                    instance = new CallShieldDb(context.getApplicationContext());
                    instance.migrateLegacyPrefsIfNeeded();
                }
            }
        }
        return instance;
    }

    private CallShieldDb(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
        this.appContext = context.getApplicationContext();
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS trusted_contacts ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "name TEXT NOT NULL,"
                + "relation TEXT NOT NULL DEFAULT '',"
                + "phone TEXT NOT NULL,"
                + "is_primary INTEGER NOT NULL DEFAULT 0,"
                + "created_at INTEGER NOT NULL"
                + ")"
        );
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS incidents ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "ts_ms INTEGER NOT NULL,"
                + "event_type TEXT NOT NULL,"
                + "caller_label TEXT NOT NULL,"
                + "risk_score INTEGER NOT NULL DEFAULT 0,"
                + "risk_level TEXT NOT NULL DEFAULT 'safe',"
                + "signals TEXT NOT NULL DEFAULT '',"
                + "summary TEXT NOT NULL"
                + ")"
        );
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_incidents_ts ON incidents(ts_ms DESC)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Schema v1 — preserve existing data cleanly on future migrations
    }

    private synchronized void migrateLegacyPrefsIfNeeded() {
        SharedPreferences prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (prefs.getBoolean("sqlite_migrated_v1", false)) return;

        // Migrate legacy single primary contact
        String legacyPhone = prefs.getString("primary_contact_phone", "").trim();
        String legacyName = prefs.getString("primary_contact_name", "").trim();
        if (!legacyPhone.isEmpty() && getContactCount() == 0) {
            addContactInternal(
                legacyName.isEmpty() ? "Primary Contact" : legacyName,
                "Family",
                legacyPhone,
                true
            );
        }

        // Migrate legacy 15-line incident_log text
        String legacyLog = prefs.getString("incident_log", "").trim();
        if (!legacyLog.isEmpty() && getIncidentCount() == 0) {
            String[] lines = legacyLog.split("\n");
            long baseTs = System.currentTimeMillis() - (lines.length * 1000L);
            for (int i = lines.length - 1; i >= 0; i--) {
                String line = lines[i].trim();
                if (!line.isEmpty()) {
                    insertIncident(
                        baseTs + ((lines.length - 1 - i) * 1000L),
                        "legacy_log",
                        "Active Call",
                        0,
                        "info",
                        "",
                        line
                    );
                }
            }
        }

        prefs.edit().putBoolean("sqlite_migrated_v1", true).apply();
    }

    // -----------------------------------------------------------------------
    // Trusted contacts CRUD
    // -----------------------------------------------------------------------
    public synchronized int getContactCount() {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM trusted_contacts", null)) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    public synchronized List<TrustedContact> getContacts() {
        List<TrustedContact> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT id, name, relation, phone, is_primary FROM trusted_contacts "
                    + "ORDER BY is_primary DESC, id ASC",
                null)) {
            while (c.moveToNext()) {
                out.add(new TrustedContact(
                    c.getLong(0),
                    c.getString(1),
                    c.getString(2),
                    c.getString(3),
                    c.getInt(4) == 1
                ));
            }
        }
        return out;
    }

    public synchronized TrustedContact getPrimaryContact() {
        List<TrustedContact> all = getContacts();
        return all.isEmpty() ? null : all.get(0);
    }

    /** Adds a contact (up to MAX_CONTACTS). Returns new row id, or -1 if invalid/full. */
    public synchronized long addContact(String name, String relation, String phone, boolean makePrimary) {
        String cleanPhone = phone == null ? "" : phone.trim();
        if (cleanPhone.length() < 5) return -1L;
        String cleanName = (name == null || name.trim().isEmpty()) ? "Family Contact" : name.trim();
        String cleanRel = relation == null ? "" : relation.trim();

        // Update existing entry if phone already saved (avoid duplicates)
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT id FROM trusted_contacts WHERE phone = ?", new String[] { cleanPhone })) {
            if (c.moveToFirst()) {
                long existingId = c.getLong(0);
                SQLiteDatabase db = getWritableDatabase();
                db.beginTransaction();
                try {
                    if (makePrimary) {
                        ContentValues clr = new ContentValues();
                        clr.put("is_primary", 0);
                        db.update("trusted_contacts", clr, null, null);
                    }
                    ContentValues cv = new ContentValues();
                    cv.put("name", cleanName);
                    cv.put("relation", cleanRel);
                    if (makePrimary) cv.put("is_primary", 1);
                    db.update("trusted_contacts", cv, "id = ?", new String[] { String.valueOf(existingId) });
                    db.setTransactionSuccessful();
                } finally {
                    db.endTransaction();
                }
                syncPrimaryToPrefs();
                return existingId;
            }
        }

        if (getContactCount() >= MAX_CONTACTS) return -2L;
        long id = addContactInternal(cleanName, cleanRel, cleanPhone, makePrimary || getContactCount() == 0);
        syncPrimaryToPrefs();
        return id;
    }

    private long addContactInternal(String name, String relation, String phone, boolean isPrimary) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            if (isPrimary) {
                ContentValues clr = new ContentValues();
                clr.put("is_primary", 0);
                db.update("trusted_contacts", clr, null, null);
            }
            ContentValues cv = new ContentValues();
            cv.put("name", name);
            cv.put("relation", relation);
            cv.put("phone", phone);
            cv.put("is_primary", isPrimary ? 1 : 0);
            cv.put("created_at", System.currentTimeMillis());
            long id = db.insert("trusted_contacts", null, cv);
            db.setTransactionSuccessful();
            return id;
        } finally {
            db.endTransaction();
        }
    }

    public synchronized void setPrimaryContact(long id) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues clr = new ContentValues();
            clr.put("is_primary", 0);
            db.update("trusted_contacts", clr, null, null);

            ContentValues set = new ContentValues();
            set.put("is_primary", 1);
            db.update("trusted_contacts", set, "id = ?", new String[] { String.valueOf(id) });
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        syncPrimaryToPrefs();
    }

    public synchronized void deleteContact(long id) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("trusted_contacts", "id = ?", new String[] { String.valueOf(id) });
            try (Cursor c = db.rawQuery(
                    "SELECT id FROM trusted_contacts WHERE is_primary = 1 LIMIT 1", null)) {
                if (!c.moveToFirst()) {
                    try (Cursor first = db.rawQuery(
                            "SELECT id FROM trusted_contacts ORDER BY id ASC LIMIT 1", null)) {
                        if (first.moveToFirst()) {
                            ContentValues cv = new ContentValues();
                            cv.put("is_primary", 1);
                            db.update("trusted_contacts", cv, "id = ?",
                                    new String[] { String.valueOf(first.getLong(0)) });
                        }
                    }
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        syncPrimaryToPrefs();
    }

    private void syncPrimaryToPrefs() {
        TrustedContact p = getPrimaryContact();
        SharedPreferences.Editor ed = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        if (p != null) {
            ed.putString("primary_contact_name", p.name);
            ed.putString("primary_contact_phone", p.phone);
        } else {
            ed.remove("primary_contact_name");
            ed.remove("primary_contact_phone");
        }
        ed.apply();
    }

    // -----------------------------------------------------------------------
    // Incidents CRUD & Evidence JSON export
    // -----------------------------------------------------------------------
    public synchronized int getIncidentCount() {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM incidents", null)) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    public synchronized long logIncident(
            String eventType,
            String callerLabel,
            int riskScore,
            String riskLevel,
            String signals,
            String summary) {
        return insertIncident(
            System.currentTimeMillis(), eventType, callerLabel, riskScore, riskLevel, signals, summary);
    }

    private long insertIncident(
            long tsMs,
            String eventType,
            String callerLabel,
            int riskScore,
            String riskLevel,
            String signals,
            String summary) {
        String safeCaller = OnDeviceScamClassifier.sanitizeCallerLabel(callerLabel);
        String safeSummary = OnDeviceScamClassifier.redactPii(summary == null ? "" : summary);
        String safeSignals = signals == null ? "" : OnDeviceScamClassifier.redactPii(signals);

        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("ts_ms", tsMs);
        cv.put("event_type", eventType == null ? "event" : eventType);
        cv.put("caller_label", safeCaller);
        cv.put("risk_score", Math.max(0, Math.min(100, riskScore)));
        cv.put("risk_level", riskLevel == null ? "safe" : riskLevel);
        cv.put("signals", safeSignals);
        cv.put("summary", safeSummary);
        long id = db.insert("incidents", null, cv);

        // Keep DB bounded
        db.execSQL(
            "DELETE FROM incidents WHERE id NOT IN ("
                + "SELECT id FROM incidents ORDER BY ts_ms DESC, id DESC LIMIT " + MAX_INCIDENTS + ")"
        );
        return id;
    }

    public synchronized List<IncidentRecord> getRecentIncidents(int limit) {
        List<IncidentRecord> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT id, ts_ms, event_type, caller_label, risk_score, risk_level, signals, summary "
                    + "FROM incidents ORDER BY ts_ms DESC, id DESC LIMIT ?",
                new String[] { String.valueOf(Math.max(1, limit)) })) {
            while (c.moveToNext()) {
                out.add(new IncidentRecord(
                    c.getLong(0),
                    c.getLong(1),
                    c.getString(2),
                    c.getString(3),
                    c.getInt(4),
                    c.getString(5),
                    c.getString(6),
                    c.getString(7)
                ));
            }
        }
        return out;
    }

    public synchronized void clearIncidents() {
        getWritableDatabase().delete("incidents", null, null);
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().remove("incident_log").apply();
    }

    public synchronized String formatRecentText(int limit) {
        List<IncidentRecord> list = getRecentIncidents(limit);
        if (list.isEmpty()) return "No reports recorded yet.";
        SimpleDateFormat fmt = new SimpleDateFormat("MMM d, HH:mm", Locale.getDefault());
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            IncidentRecord r = list.get(i);
            if (i > 0) sb.append("\n");
            sb.append(fmt.format(new Date(r.tsMs))).append("  ·  ");
            if (r.riskScore > 0) {
                sb.append("[").append(r.riskScore).append("/100 ")
                  .append(r.riskLevel.toUpperCase(Locale.ROOT)).append("] ");
            }
            sb.append(r.summary);
            if (r.callerLabel != null && !r.callerLabel.isEmpty() && !"Active Call".equals(r.callerLabel)) {
                sb.append(" (").append(r.callerLabel).append(")");
            }
        }
        return sb.toString();
    }

    public synchronized String exportEvidenceJson() {
        SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        iso.setTimeZone(TimeZone.getTimeZone("UTC"));

        JSONObject root = new JSONObject();
        try {
            root.put("schema", "callshield-android-evidence/v1");
            root.put("exported_at_utc", iso.format(new Date()));
            root.put("package_id", "in.callshield.app");
            root.put("app_version", "1.2.0");
            root.put("privacy_note",
                "Zero call audio recorded. Sensitive PII (Aadhaar, PAN, OTP, UPI, bank accounts, email) redacted on-device before storage. Family phone numbers are excluded.");
            root.put("trusted_contacts_configured", getContactCount());

            JSONArray channels = new JSONArray();
            channels.put("1930");
            channels.put("https://cybercrime.gov.in");
            channels.put("https://sancharsaathi.gov.in");
            root.put("official_reporting_channels", channels);

            List<IncidentRecord> rows = getRecentIncidents(MAX_INCIDENTS);
            root.put("incident_count", rows.size());

            JSONArray arr = new JSONArray();
            for (IncidentRecord r : rows) {
                JSONObject o = new JSONObject();
                o.put("id", r.id);
                o.put("timestamp_utc", iso.format(new Date(r.tsMs)));
                o.put("event_type", r.eventType);
                o.put("caller_label", r.callerLabel);
                o.put("risk_score", r.riskScore);
                o.put("risk_level", r.riskLevel);
                o.put("signals", r.signals);
                o.put("summary", r.summary);
                arr.put(o);
            }
            root.put("incidents", arr);
            return root.toString(2);
        } catch (JSONException e) {
            return "{\"error\":\"failed_to_serialize_evidence\"}";
        }
    }

    public static String maskContactPhone(String phone) {
        if (phone == null) return "family";
        String digits = phone.replaceAll("[^0-9]", "");
        if (digits.length() >= 4) {
            return "****" + digits.substring(digits.length() - 4);
        }
        return "family";
    }
}
