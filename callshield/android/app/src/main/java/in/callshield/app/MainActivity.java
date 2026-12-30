package in.callshield.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.role.RoleManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * CallShield main native Android screen (Calm Guardian UI, v1.2.0 — 100% offline).
 * - Google Play-compliant Prominent Disclosure before SYSTEM_ALERT_WINDOW request.
 * - One-tap Call Screening Role prompt (ROLE_CALL_SCREENING) & battery optimization helper.
 * - Main-screen EN / Hinglish / Hindi language picker (synced with floating overlay).
 * - Multiple trusted family contacts stored in local SQLite (up to 5).
 * - Structured local SQLite incident log with SAF Evidence JSON export & share.
 */
public class MainActivity extends Activity {

    private static final String PREFS = "callshield_state";
    private static final int REQ_NOTIF = 101;
    private static final int REQ_SMS = 102;
    private static final int REQ_CALL_SCREEN_ROLE = 103;
    private static final int REQ_EXPORT_JSON = 104;

    private TextView statusBadge;
    private TextView screeningBadge;
    private TextView batteryBadge;
    private TextView contactCountLabel;
    private TextView logMetaView;
    private TextView logView;
    private TextView checkerResultView;
    private LinearLayout contactsContainer;
    private Button langEnBtn;
    private Button langHinglishBtn;
    private Button langHiBtn;
    private Button alertAllBtn;

    private SharedPreferences prefs;
    private CallShieldDb db;
    private OnDeviceScamClassifier.RiskResult lastCheckerResult;

    private int dp(int v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        db = CallShieldDb.get(this);
        buildUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_CALL_SCREEN_ROLE) {
            if (resultCode == RESULT_OK) {
                Toast.makeText(this, "Call Screening enabled (metadata only, zero audio)", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Call Screening skipped — floating shield still works", Toast.LENGTH_SHORT).show();
            }
            refreshStatus();
        } else if (requestCode == REQ_EXPORT_JSON) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                writeEvidenceJsonToUri(data.getData());
            }
        }
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(getColor(R.color.cs_bg));

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16), dp(20), dp(16), dp(28));

        // 1. Brand Hero Banner
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.HORIZONTAL);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setPadding(dp(16), dp(18), dp(16), dp(18));
        GradientDrawable heroBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[] { Color.parseColor("#0F3D8E"), Color.parseColor("#1D4ED8") });
        heroBg.setCornerRadius(dp(18));
        hero.setBackground(heroBg);

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_shield);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(42), dp(42));
        logoLp.rightMargin = dp(12);
        hero.addView(logo, logoLp);

        LinearLayout heroText = new LinearLayout(this);
        heroText.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText("CallShield  v1.2");
        title.setTextColor(Color.WHITE);
        title.setTextSize(21f);
        title.setTypeface(null, Typeface.BOLD);
        TextView subtitle = new TextView(this);
        subtitle.setText("Digital Arrest Scam Safety Assistant\n100% Offline SQLite · Zero Call Recording");
        subtitle.setTextColor(Color.parseColor("#DBEAFE"));
        subtitle.setTextSize(12.2f);
        heroText.addView(title);
        heroText.addView(subtitle);
        hero.addView(heroText);
        page.addView(hero);

        // 2. Floating Shield Control Card
        LinearLayout shieldCard = makeCard();
        LinearLayout sHead = new LinearLayout(this);
        sHead.setOrientation(LinearLayout.HORIZONTAL);
        sHead.setGravity(Gravity.CENTER_VERTICAL);
        sHead.addView(sectionTitle("Floating In-Call Shield"),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        statusBadge = makeBadge();
        sHead.addView(statusBadge);
        shieldCard.addView(sHead);

        shieldCard.addView(mutedBody(
                "Shows a small draggable shield button over phone, WhatsApp, Skype, and Zoom calls. Tap to report threats without hanging up, or triple-tap to silently alert saved family contacts."));

        Button enableBtn = solidButton("Enable Floating CallShield Icon", getColor(R.color.cs_brand), Color.WHITE);
        enableBtn.setOnClickListener(v -> showDisclosureAndStart());
        shieldCard.addView(enableBtn, topMargin(dp(10), dp(46)));

        Button stopBtn = solidButton("Stop Floating Icon", Color.parseColor("#F1F5F9"), getColor(R.color.cs_ink));
        stopBtn.setOnClickListener(v -> {
            stopService(new Intent(this, CallShieldOverlayService.class));
            refreshStatus();
            Toast.makeText(this, "Floating icon stopped", Toast.LENGTH_SHORT).show();
        });
        shieldCard.addView(stopBtn, topMargin(dp(8), dp(40)));
        page.addView(shieldCard, cardLp());

        // 3. Language Picker Card
        LinearLayout langCard = makeCard();
        langCard.addView(sectionTitle("Guidance Language"));
        langCard.addView(mutedBody("Updates both this screen and the floating in-call sheet."));

        LinearLayout langRow = new LinearLayout(this);
        langRow.setOrientation(LinearLayout.HORIZONTAL);
        langEnBtn = solidButton("English", Color.parseColor("#EFF6FF"), getColor(R.color.cs_brand));
        langHinglishBtn = solidButton("Hinglish", Color.parseColor("#F1F5F9"), getColor(R.color.cs_ink));
        langHiBtn = solidButton("हिन्दी", Color.parseColor("#F1F5F9"), getColor(R.color.cs_ink));

        langEnBtn.setOnClickListener(v -> setLanguage("en"));
        langHinglishBtn.setOnClickListener(v -> setLanguage("hinglish"));
        langHiBtn.setOnClickListener(v -> setLanguage("hi"));

        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, dp(40), 1f);
        l1.rightMargin = dp(6);
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, dp(40), 1f);
        l2.rightMargin = dp(6);
        langRow.addView(langEnBtn, l1);
        langRow.addView(langHinglishBtn, l2);
        langRow.addView(langHiBtn, new LinearLayout.LayoutParams(0, dp(40), 1f));
        langCard.addView(langRow, topMargin(dp(8), LinearLayout.LayoutParams.WRAP_CONTENT));
        page.addView(langCard, cardLp());

        // 4. Protection Setup Card (Call Screening Role + Battery Helper)
        LinearLayout setupCard = makeCard();
        setupCard.addView(sectionTitle("Real-World Protection Setup"));

        LinearLayout roleRow = new LinearLayout(this);
        roleRow.setOrientation(LinearLayout.HORIZONTAL);
        roleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView roleLabel = mutedBody("Incoming Call Screening (metadata only)");
        roleLabel.setTextColor(getColor(R.color.cs_ink));
        roleRow.addView(roleLabel, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        screeningBadge = makeBadge();
        roleRow.addView(screeningBadge);
        setupCard.addView(roleRow, topMargin(dp(6), LinearLayout.LayoutParams.WRAP_CONTENT));

        Button roleBtn = solidButton("Enable Automatic Call Screening Role", Color.parseColor("#EFF6FF"), getColor(R.color.cs_brand));
        roleBtn.setOnClickListener(v -> requestCallScreeningRole());
        setupCard.addView(roleBtn, topMargin(dp(6), dp(42)));

        LinearLayout batRow = new LinearLayout(this);
        batRow.setOrientation(LinearLayout.HORIZONTAL);
        batRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView batLabel = mutedBody("Background reliability (stops OEM kills)");
        batLabel.setTextColor(getColor(R.color.cs_ink));
        batRow.addView(batLabel, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        batteryBadge = makeBadge();
        batRow.addView(batteryBadge);
        setupCard.addView(batRow, topMargin(dp(10), LinearLayout.LayoutParams.WRAP_CONTENT));

        Button batBtn = solidButton("Battery Optimization Settings", Color.parseColor("#F1F5F9"), getColor(R.color.cs_ink));
        batBtn.setOnClickListener(v -> openBatterySettings());
        setupCard.addView(batBtn, topMargin(dp(6), dp(40)));
        page.addView(setupCard, cardLp());

        // 5. Multiple Trusted Family Contacts Card (SQLite)
        LinearLayout famCard = makeCard();
        LinearLayout fHead = new LinearLayout(this);
        fHead.setOrientation(LinearLayout.HORIZONTAL);
        fHead.setGravity(Gravity.CENTER_VERTICAL);
        fHead.addView(sectionTitle("Trusted Family Contacts"),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        contactCountLabel = makeBadge();
        fHead.addView(contactCountLabel);
        famCard.addView(fHead);
        famCard.addView(mutedBody("Stored offline in SQLite (up to 5 contacts). Triple-tap or Silent Alert notifies all saved contacts."));

        contactsContainer = new LinearLayout(this);
        contactsContainer.setOrientation(LinearLayout.VERTICAL);
        famCard.addView(contactsContainer, topMargin(dp(8), LinearLayout.LayoutParams.WRAP_CONTENT));

        final EditText nameInput = makeInput("Name (e.g. Priya)", "");
        final EditText relInput = makeInput("Relation (e.g. Daughter, Son, Spouse)", "");
        final EditText phoneInput = makeInput("Phone (+91-98...)", "");
        final CheckBox primaryBox = new CheckBox(this);
        primaryBox.setText("Set as Primary contact");
        primaryBox.setTextColor(getColor(R.color.cs_ink));
        final CheckBox discreetBox = new CheckBox(this);
        discreetBox.setText("Discreet Silent Mode (quiet confirmation)");
        discreetBox.setTextColor(getColor(R.color.cs_ink));
        discreetBox.setChecked(prefs.getBoolean("discreet_mode", true));
        discreetBox.setOnCheckedChangeListener((btn, checked) ->
                prefs.edit().putBoolean("discreet_mode", checked).apply());

        famCard.addView(nameInput, topMargin(dp(10), LinearLayout.LayoutParams.WRAP_CONTENT));
        famCard.addView(relInput, topMargin(dp(6), LinearLayout.LayoutParams.WRAP_CONTENT));
        famCard.addView(phoneInput, topMargin(dp(6), LinearLayout.LayoutParams.WRAP_CONTENT));
        famCard.addView(primaryBox, topMargin(dp(4), LinearLayout.LayoutParams.WRAP_CONTENT));
        famCard.addView(discreetBox, topMargin(dp(2), LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout famRow = new LinearLayout(this);
        famRow.setOrientation(LinearLayout.HORIZONTAL);
        Button addBtn = solidButton("Add Contact", getColor(R.color.cs_safe), Color.WHITE);
        addBtn.setOnClickListener(v -> {
            long id = db.addContact(
                    nameInput.getText().toString(),
                    relInput.getText().toString(),
                    phoneInput.getText().toString(),
                    primaryBox.isChecked());
            if (id == -1L) {
                Toast.makeText(this, "Enter a valid phone number (at least 5 characters)", Toast.LENGTH_SHORT).show();
                return;
            }
            if (id == -2L) {
                Toast.makeText(this, "Maximum " + CallShieldDb.MAX_CONTACTS + " contacts reached", Toast.LENGTH_SHORT).show();
                return;
            }
            nameInput.setText("");
            relInput.setText("");
            phoneInput.setText("");
            primaryBox.setChecked(false);
            maybeRequestSmsPermission();
            refreshStatus();
            Toast.makeText(this, "Trusted contact saved offline", Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(0, dp(42), 1f);
        svLp.rightMargin = dp(6);
        famRow.addView(addBtn, svLp);

        alertAllBtn = solidButton("Test Alert All", Color.parseColor("#FEF2F2"), getColor(R.color.cs_critical));
        alertAllBtn.setOnClickListener(v -> confirmTestAlertAll(discreetBox.isChecked()));
        famRow.addView(alertAllBtn, new LinearLayout.LayoutParams(0, dp(42), 1f));
        famCard.addView(famRow, topMargin(dp(8), LinearLayout.LayoutParams.WRAP_CONTENT));
        page.addView(famCard, cardLp());

        // 6. Instant Scam Tester Card
        LinearLayout testCard = makeCard();
        testCard.addView(sectionTitle("Quick Scam Checker (Offline AI)"));
        final EditText testInput = makeInput("Paste or type anything a caller says…", "");
        testCard.addView(testInput, topMargin(dp(8), LinearLayout.LayoutParams.WRAP_CONTENT));

        checkerResultView = new TextView(this);
        checkerResultView.setTextSize(12.5f);
        checkerResultView.setTextColor(getColor(R.color.cs_muted));
        checkerResultView.setPadding(dp(10), dp(10), dp(10), dp(10));
        GradientDrawable rBg = new GradientDrawable();
        rBg.setCornerRadius(dp(10));
        rBg.setColor(Color.parseColor("#F8FAFC"));
        rBg.setStroke(dp(1), getColor(R.color.cs_border));
        checkerResultView.setBackground(rBg);

        Button checkNow = solidButton("Analyze Phrase", getColor(R.color.cs_brand_light), Color.WHITE);
        checkNow.setOnClickListener(v -> {
            String safe = OnDeviceScamClassifier.redactPii(testInput.getText().toString());
            lastCheckerResult = OnDeviceScamClassifier.evaluate(safe, false, false, false);
            renderCheckerResult();
        });
        testCard.addView(checkNow, topMargin(dp(8), dp(42)));

        LinearLayout demoRow = new LinearLayout(this);
        demoRow.setOrientation(LinearLayout.HORIZONTAL);
        Button d1 = solidButton("CBI Scam", Color.parseColor("#FEF2F2"), getColor(R.color.cs_critical));
        d1.setOnClickListener(v -> {
            testInput.setText("CBI officer here. You are under digital arrest. Do not tell family. Transfer savings to RBI safe account.");
            checkNow.performClick();
        });
        Button d2 = solidButton("Hinglish", Color.parseColor("#FFF7ED"), getColor(R.color.cs_high));
        d2.setOnClickListener(v -> {
            testInput.setText("Aapka parcel customs ne pakda hai, video call mat katna, kisi ko mat batana, safe account mein paise bhejo.");
            checkNow.performClick();
        });
        Button d3 = solidButton("Delivery", Color.parseColor("#ECFDF5"), getColor(R.color.cs_safe));
        d3.setOnClickListener(v -> {
            testInput.setText("Hello, your courier parcel is out for delivery today between 2 PM and 5 PM.");
            checkNow.performClick();
        });
        LinearLayout.LayoutParams dlp1 = new LinearLayout.LayoutParams(0, dp(36), 1f);
        dlp1.rightMargin = dp(4);
        LinearLayout.LayoutParams dlp2 = new LinearLayout.LayoutParams(0, dp(36), 1f);
        dlp2.rightMargin = dp(4);
        demoRow.addView(d1, dlp1);
        demoRow.addView(d2, dlp2);
        demoRow.addView(d3, new LinearLayout.LayoutParams(0, dp(36), 1f));
        testCard.addView(demoRow, topMargin(dp(6), LinearLayout.LayoutParams.WRAP_CONTENT));
        testCard.addView(checkerResultView, topMargin(dp(8), LinearLayout.LayoutParams.WRAP_CONTENT));
        page.addView(testCard, cardLp());

        // 7. Legal Reality & Official Helplines Card
        LinearLayout helpCard = makeCard();
        helpCard.addView(sectionTitle("Legal Fact & Official Reporting"));
        helpCard.addView(mutedBody(
                "• There is NO legal concept called 'Digital Arrest' in India.\n"
                + "• Real Police, CBI, ED, RBI & Courts never demand money over calls.\n"
                + "• Official notices (BNSS Sec. 35) are never enforced via WhatsApp threats.\n"
                + "• If money moved, dial 1930 immediately (Golden Hour freeze)."));

        Button dial1930 = solidButton("Dial 1930 National Helpline", getColor(R.color.cs_critical), Color.WHITE);
        dial1930.setOnClickListener(v -> TrustedContactNotifier.dialHelpline1930(this));
        helpCard.addView(dial1930, topMargin(dp(10), dp(44)));

        LinearLayout portalRow = new LinearLayout(this);
        portalRow.setOrientation(LinearLayout.HORIZONTAL);
        Button p1 = solidButton("cybercrime.gov.in", Color.parseColor("#EFF6FF"), getColor(R.color.cs_brand));
        p1.setOnClickListener(v -> TrustedContactNotifier.openUrl(this, "https://cybercrime.gov.in"));
        Button p2 = solidButton("Chakshu Portal", Color.parseColor("#EFF6FF"), getColor(R.color.cs_brand));
        p2.setOnClickListener(v -> TrustedContactNotifier.openUrl(this, "https://sancharsaathi.gov.in"));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, dp(40), 1f);
        plp.rightMargin = dp(6);
        portalRow.addView(p1, plp);
        portalRow.addView(p2, new LinearLayout.LayoutParams(0, dp(40), 1f));
        helpCard.addView(portalRow, topMargin(dp(8), LinearLayout.LayoutParams.WRAP_CONTENT));
        page.addView(helpCard, cardLp());

        // 8. Local SQLite Evidence Log & Export Card
        LinearLayout logCard = makeCard();
        logCard.addView(sectionTitle("Evidence Log & Export (SQLite)"));
        logMetaView = mutedBody("0 records stored offline.");
        logCard.addView(logMetaView);

        LinearLayout evRow = new LinearLayout(this);
        evRow.setOrientation(LinearLayout.HORIZONTAL);
        Button exportBtn = solidButton("Export JSON", getColor(R.color.cs_brand), Color.WHITE);
        exportBtn.setOnClickListener(v -> launchEvidenceJsonExport());
        Button shareBtn = solidButton("Share Log", Color.parseColor("#EFF6FF"), getColor(R.color.cs_brand));
        shareBtn.setOnClickListener(v -> shareRedactedSummary());
        Button clearBtn = solidButton("Clear", Color.parseColor("#F1F5F9"), getColor(R.color.cs_muted));
        clearBtn.setOnClickListener(v -> confirmClearLog());
        LinearLayout.LayoutParams e1 = new LinearLayout.LayoutParams(0, dp(40), 1.15f);
        e1.rightMargin = dp(6);
        LinearLayout.LayoutParams e2 = new LinearLayout.LayoutParams(0, dp(40), 1.0f);
        e2.rightMargin = dp(6);
        evRow.addView(exportBtn, e1);
        evRow.addView(shareBtn, e2);
        evRow.addView(clearBtn, new LinearLayout.LayoutParams(0, dp(40), 0.7f));
        logCard.addView(evRow, topMargin(dp(8), LinearLayout.LayoutParams.WRAP_CONTENT));

        logView = mutedBody("No reports recorded yet.");
        logView.setTextSize(12f);
        logCard.addView(logView, topMargin(dp(8), LinearLayout.LayoutParams.WRAP_CONTENT));
        page.addView(logCard, cardLp());

        scroll.addView(page);
        setContentView(scroll);
        refreshStatus();
    }

    private void setLanguage(String code) {
        prefs.edit().putString("language", code).apply();
        refreshLanguageButtons();
        if (lastCheckerResult != null) {
            renderCheckerResult();
        }
        String label = "hi".equals(code) ? "हिन्दी" : "hinglish".equals(code) ? "Hinglish" : "English";
        Toast.makeText(this, "Language set to " + label, Toast.LENGTH_SHORT).show();
    }

    private void refreshLanguageButtons() {
        String lang = prefs.getString("language", "en");
        styleLangButton(langEnBtn, "en".equals(lang));
        styleLangButton(langHinglishBtn, "hinglish".equals(lang));
        styleLangButton(langHiBtn, "hi".equals(lang));
    }

    private void styleLangButton(Button b, boolean selected) {
        if (b == null) return;
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(10));
        if (selected) {
            g.setColor(getColor(R.color.cs_brand));
            b.setTextColor(Color.WHITE);
        } else {
            g.setColor(Color.parseColor("#F1F5F9"));
            g.setStroke(dp(1), getColor(R.color.cs_border));
            b.setTextColor(getColor(R.color.cs_ink));
        }
        b.setBackground(g);
    }

    private void renderCheckerResult() {
        if (checkerResultView == null || lastCheckerResult == null) return;
        String lang = prefs.getString("language", "en");
        int col = "critical".equals(lastCheckerResult.level) ? getColor(R.color.cs_critical)
                : "high".equals(lastCheckerResult.level) ? getColor(R.color.cs_high)
                : "caution".equals(lastCheckerResult.level) ? getColor(R.color.cs_caution)
                : getColor(R.color.cs_safe);
        checkerResultView.setTextColor(col);
        checkerResultView.setText(
                lastCheckerResult.score + "/100 (" + lastCheckerResult.level.toUpperCase(Locale.ROOT) + ") — "
                + lastCheckerResult.headline(lang) + "\n\n"
                + lastCheckerResult.guidance(lang) + "\n\nSay: "
                + lastCheckerResult.script(lang));
    }

    private void refreshContactsList() {
        if (contactsContainer == null) return;
        contactsContainer.removeAllViews();
        List<CallShieldDb.TrustedContact> list = db.getContacts();
        setBadge(contactCountLabel, list.size() + " / " + CallShieldDb.MAX_CONTACTS,
                list.isEmpty() ? getColor(R.color.cs_caution) : getColor(R.color.cs_safe),
                list.isEmpty() ? "#FFFBEB" : "#ECFDF5");
        if (alertAllBtn != null) {
            alertAllBtn.setText(list.size() > 1 ? "Test Alert (" + list.size() + ")" : "Test Alert");
        }
        if (list.isEmpty()) {
            contactsContainer.addView(mutedBody("No family contacts added yet."));
            return;
        }
        for (final CallShieldDb.TrustedContact c : list) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp(10), dp(8), dp(10), dp(8));
            GradientDrawable rbg = new GradientDrawable();
            rbg.setCornerRadius(dp(10));
            rbg.setColor(Color.parseColor(c.isPrimary ? "#ECFDF5" : "#F8FAFC"));
            rbg.setStroke(dp(1), c.isPrimary ? getColor(R.color.cs_safe) : getColor(R.color.cs_border));
            row.setBackground(rbg);

            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);

            String titleTxt = c.name + (c.relation.isEmpty() ? "" : " (" + c.relation + ")");
            TextView tv = new TextView(this);
            tv.setText(titleTxt + "\n" + c.phone);
            tv.setTextColor(getColor(R.color.cs_ink));
            tv.setTextSize(12.5f);
            tv.setTypeface(null, c.isPrimary ? Typeface.BOLD : Typeface.NORMAL);
            top.addView(tv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            if (c.isPrimary) {
                TextView pBadge = makeBadge();
                setBadge(pBadge, "PRIMARY", getColor(R.color.cs_safe), "#D1FAE5");
                top.addView(pBadge);
            } else {
                Button mkBtn = solidButton("Primary", Color.parseColor("#EFF6FF"), getColor(R.color.cs_brand));
                mkBtn.setTextSize(11f);
                mkBtn.setPadding(dp(8), 0, dp(8), 0);
                mkBtn.setOnClickListener(v -> {
                    db.setPrimaryContact(c.id);
                    refreshContactsList();
                });
                top.addView(mkBtn, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(30)));
            }

            Button delBtn = solidButton("✕", Color.parseColor("#FEF2F2"), getColor(R.color.cs_critical));
            delBtn.setTextSize(11f);
            delBtn.setPadding(dp(10), 0, dp(10), 0);
            delBtn.setOnClickListener(v -> {
                db.deleteContact(c.id);
                refreshContactsList();
            });
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(30));
            dlp.leftMargin = dp(6);
            top.addView(delBtn, dlp);

            row.addView(top);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.topMargin = dp(6);
            contactsContainer.addView(row, rlp);
        }
    }

    private void confirmTestAlertAll(boolean discreet) {
        List<CallShieldDb.TrustedContact> list = db.getContacts();
        if (list.isEmpty()) {
            OnDeviceScamClassifier.RiskResult r = OnDeviceScamClassifier.evaluate(
                    "test digital arrest alert", true, false, false);
            TrustedContactNotifier.sendSafetyAlertToAll(this, "CallShield Self-Test", r, discreet);
            refreshStatus();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Send Test Safety Alert?")
                .setMessage("This will alert " + list.size()
                        + " saved contact(s) via SMS (if granted) or open your SMS app.\n\nUse only when ready to test.")
                .setPositiveButton("Send Test", (d, w) -> {
                    OnDeviceScamClassifier.RiskResult r = OnDeviceScamClassifier.evaluate(
                            "test digital arrest alert", true, false, false);
                    TrustedContactNotifier.sendSafetyAlertToAll(this, "CallShield Self-Test", r, discreet);
                    refreshStatus();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void requestCallScreeningRole() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            RoleManager rm = getSystemService(RoleManager.class);
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
                if (rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)) {
                    Toast.makeText(this, "CallShield already holds the Call Screening role", Toast.LENGTH_SHORT).show();
                    return;
                }
                Intent intent = rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING);
                startActivityForResult(intent, REQ_CALL_SCREEN_ROLE);
                return;
            }
        }
        Toast.makeText(this, "Automatic call screening role requires Android 10+. Floating shield works on all versions.", Toast.LENGTH_LONG).show();
    }

    private void openBatterySettings() {
        try {
            Intent i = new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
            startActivity(i);
            Toast.makeText(this, "Set CallShield to 'Unrestricted' / 'No restrictions'", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            try {
                Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } catch (Exception ignored) {
                Toast.makeText(this, "Open Settings -> Apps -> CallShield -> Battery", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void launchEvidenceJsonExport() {
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(new Date());
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/json");
        i.putExtra(Intent.EXTRA_TITLE, "CallShield_Evidence_" + stamp + ".json");
        try {
            startActivityForResult(i, REQ_EXPORT_JSON);
        } catch (Exception e) {
            Toast.makeText(this, "No file picker available on this device", Toast.LENGTH_SHORT).show();
        }
    }

    private void writeEvidenceJsonToUri(Uri uri) {
        try (OutputStream os = getContentResolver().openOutputStream(uri)) {
            if (os == null) throw new IllegalStateException("Null output stream");
            String json = db.exportEvidenceJson();
            os.write(json.getBytes(StandardCharsets.UTF_8));
            os.flush();
            db.logIncident("evidence_exported", "Local File", 0, "info", "",
                    "Exported PII-redacted Evidence JSON (" + db.getIncidentCount() + " records)");
            refreshStatus();
            Toast.makeText(this, "Evidence JSON saved safely!", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "Export failed: " + e.getClass().getSimpleName(), Toast.LENGTH_LONG).show();
        }
    }

    private void shareRedactedSummary() {
        String summary = "CallShield PII-Redacted Evidence Summary (v1.2.0)\n"
                + "Zero call audio recorded. Official channels: 1930 | cybercrime.gov.in | sancharsaathi.gov.in\n\n"
                + db.formatRecentText(25);
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT, "CallShield Evidence Summary");
        send.putExtra(Intent.EXTRA_TEXT, summary);
        startActivity(Intent.createChooser(send, "Share Redacted Evidence Log"));
    }

    private void confirmClearLog() {
        new AlertDialog.Builder(this)
                .setTitle("Clear Local Evidence Log?")
                .setMessage("This permanently removes all locally stored incident rows on this phone.")
                .setPositiveButton("Clear", (d, w) -> {
                    db.clearIncidents();
                    refreshStatus();
                    Toast.makeText(this, "Local evidence log cleared", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void refreshStatus() {
        if (statusBadge == null) return;
        boolean canDraw = Settings.canDrawOverlays(this);
        if (CallShieldOverlayService.isRunning) {
            setBadge(statusBadge, "ACTIVE", getColor(R.color.cs_safe), "#ECFDF5");
        } else if (canDraw) {
            setBadge(statusBadge, "READY", getColor(R.color.cs_brand), "#EFF6FF");
        } else {
            setBadge(statusBadge, "SETUP NEEDED", getColor(R.color.cs_caution), "#FFFBEB");
        }

        // Call Screening Role status
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            RoleManager rm = getSystemService(RoleManager.class);
            boolean held = rm != null && rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)
                    && rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING);
            setBadge(screeningBadge, held ? "ON" : "OFF",
                    held ? getColor(R.color.cs_safe) : getColor(R.color.cs_caution),
                    held ? "#ECFDF5" : "#FFFBEB");
        } else {
            setBadge(screeningBadge, "ANDROID 10+", getColor(R.color.cs_muted), "#F1F5F9");
        }

        // Battery optimization status
        PowerManager pm = getSystemService(PowerManager.class);
        boolean unrestricted = pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
        setBadge(batteryBadge, unrestricted ? "UNRESTRICTED" : "OPTIMIZED",
                unrestricted ? getColor(R.color.cs_safe) : getColor(R.color.cs_caution),
                unrestricted ? "#ECFDF5" : "#FFFBEB");

        refreshLanguageButtons();
        refreshContactsList();

        if (logMetaView != null && logView != null) {
            int count = db.getIncidentCount();
            logMetaView.setText(count + " record(s) stored offline in SQLite (zero cloud upload).");
            logView.setText(db.formatRecentText(20));
        }
    }

    private void showDisclosureAndStart() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] { Manifest.permission.POST_NOTIFICATIONS }, REQ_NOTIF);
        }

        if (Settings.canDrawOverlays(this)) {
            startOverlayService();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.overlay_disclosure_title)
                .setMessage(R.string.overlay_disclosure_body)
                .setPositiveButton("Allow Overlay", (d, w) -> {
                    Intent intent = new Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:" + getPackageName()));
                    startActivity(intent);
                })
                .setNegativeButton("Not Now", null)
                .show();
    }

    private void maybeRequestSmsPermission() {
        if (checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] { Manifest.permission.SEND_SMS }, REQ_SMS);
        }
    }

    private void startOverlayService() {
        Intent intent = new Intent(this, CallShieldOverlayService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent);
        } else {
            startService(intent);
        }
        statusBadge.postDelayed(this::refreshStatus, 250);
        Toast.makeText(this, "Floating CallShield icon enabled!", Toast.LENGTH_SHORT).show();
    }

    private TextView makeBadge() {
        TextView tv = new TextView(this);
        tv.setTextSize(10.5f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setPadding(dp(9), dp(4), dp(9), dp(4));
        return tv;
    }

    private void setBadge(TextView tv, String text, int fg, String bgHex) {
        if (tv == null) return;
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(12));
        bg.setColor(Color.parseColor(bgHex));
        tv.setText(text);
        tv.setTextColor(fg);
        tv.setBackground(bg);
    }

    private LinearLayout makeCard() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(16));
        bg.setColor(Color.WHITE);
        bg.setStroke(dp(1), getColor(R.color.cs_border));
        c.setBackground(bg);
        c.setElevation(dp(1));
        return c;
    }

    private LinearLayout.LayoutParams cardLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        return lp;
    }

    private LinearLayout.LayoutParams topMargin(int marginPx, int heightPx) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, heightPx);
        lp.topMargin = marginPx;
        return lp;
    }

    private TextView sectionTitle(String t) {
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextSize(15.5f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(getColor(R.color.cs_ink));
        return tv;
    }

    private TextView mutedBody(String t) {
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextSize(12.3f);
        tv.setTextColor(getColor(R.color.cs_muted));
        tv.setLineSpacing(dp(2), 1.0f);
        tv.setPadding(0, dp(4), 0, 0);
        return tv;
    }

    private EditText makeInput(String hint, String value) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setText(value);
        et.setTextSize(13.2f);
        et.setTextColor(getColor(R.color.cs_ink));
        et.setHintTextColor(Color.parseColor("#94A3B8"));
        et.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(10));
        bg.setColor(Color.parseColor("#F8FAFC"));
        bg.setStroke(dp(1), Color.parseColor("#CBD5E1"));
        et.setBackground(bg);
        return et;
    }

    private Button solidButton(String label, int bgColor, int fgColor) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(12.6f);
        b.setTypeface(null, Typeface.BOLD);
        b.setTextColor(fgColor);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(10));
        g.setColor(bgColor);
        b.setBackground(g);
        b.setStateListAnimator(null);
        return b;
    }
}
