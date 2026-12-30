package in.callshield.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;

/**
 * Draggable floating CallShield shield icon (TYPE_APPLICATION_OVERLAY).
 * - Drag anywhere, snaps smoothly to nearest screen edge.
 * - Single tap expands non-blocking report & guidance card WITHOUT ending the call.
 * - Triple-tap sends a discreet silent safety check to the trusted family member.
 */
public class CallShieldOverlayService extends Service {

    public static volatile boolean isRunning = false;

    private WindowManager windowManager;
    private View bubbleContainer;
    private GradientDrawable bubbleBg;
    private TextView bubbleScoreBadge;
    private View sheetView;
    private WindowManager.LayoutParams bubbleParams;
    private final Deque<Long> tapTimes = new ArrayDeque<>();
    private final StringBuilder cumulativeReport = new StringBuilder();
    private OnDeviceScamClassifier.RiskResult lastResult;
    private String lang = "en";

    private static final String[][] QUICK_CHIPS = new String[][] {
        {"Police / CBI", "Caller claims to be from Police, CBI, ED, or Customs and threatens arrest warrant."},
        {"Digital Arrest", "Caller says I am under digital arrest and must stay on the video call."},
        {"Drugs Parcel", "Caller says a FedEx Customs parcel in my name has MDMA drugs and fake passports."},
        {"Don't Tell Family", "Caller ordered me not to tell my family or lawyer under Official Secrets Act."},
        {"Safe Account", "Caller demands transfer to RBI safe account for verification."},
        {"AnyDesk / OTP", "Caller wants me to install AnyDesk screen share or read out OTP."},
        {"SIM Disconnect", "TRAI automated call warned SIM and Aadhaar will be disconnected."},
        {"Fake Warrant PDF", "Caller sent arrest warrant PDF on WhatsApp video call."}
    };

    @Override
    public void onCreate() {
        super.onCreate();
        isRunning = true;
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        SharedPreferences prefs = getSharedPreferences("callshield_state", MODE_PRIVATE);
        lang = prefs.getString("language", "en");
        lastResult = OnDeviceScamClassifier.evaluate("", prefs.getBoolean("last_caller_voip_flag", false), false, false);
        startForegroundSafe();
        addFloatingBubble();
    }

    private void startForegroundSafe() {
        String channelId = "callshield_overlay_channel";
        NotificationManager mgr = getSystemService(NotificationManager.class);
        if (mgr != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                    channelId, getString(R.string.fgs_channel_name), NotificationManager.IMPORTANCE_LOW);
            mgr.createNotificationChannel(ch);
        }

        Intent openApp = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(
                this, 0, openApp, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Notification notif = new Notification.Builder(this, channelId)
                .setContentTitle(getString(R.string.fgs_notification_title))
                .setContentText(getString(R.string.fgs_notification_text))
                .setSmallIcon(R.drawable.ic_shield)
                .setContentIntent(pi)
                .setOngoing(true)
                .build();

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1001, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1001, notif);
        }
    }

    private int dp(int v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    private int riskColor(String level) {
        if ("critical".equals(level)) return getColor(R.color.cs_critical);
        if ("high".equals(level)) return getColor(R.color.cs_high);
        if ("caution".equals(level)) return getColor(R.color.cs_caution);
        return getColor(R.color.cs_safe);
    }

    private void addFloatingBubble() {
        int size = dp(64);
        FrameLayout root = new FrameLayout(this);
        root.setClipChildren(false);
        root.setClipToPadding(false);

        View circle = new View(this);
        bubbleBg = new GradientDrawable();
        bubbleBg.setShape(GradientDrawable.OVAL);
        bubbleBg.setColor(getColor(R.color.cs_safe));
        bubbleBg.setStroke(dp(3), Color.WHITE);
        circle.setBackground(bubbleBg);
        FrameLayout.LayoutParams circleLp = new FrameLayout.LayoutParams(dp(56), dp(56));
        circleLp.gravity = Gravity.CENTER;
        root.addView(circle, circleLp);

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_shield_overlay);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setElevation(dp(2));
        FrameLayout.LayoutParams iconLp = new FrameLayout.LayoutParams(dp(28), dp(28));
        iconLp.gravity = Gravity.CENTER;
        root.addView(icon, iconLp);

        bubbleScoreBadge = new TextView(this);
        bubbleScoreBadge.setText("0");
        bubbleScoreBadge.setTextColor(Color.WHITE);
        bubbleScoreBadge.setTextSize(10f);
        bubbleScoreBadge.setTypeface(null, Typeface.BOLD);
        bubbleScoreBadge.setGravity(Gravity.CENTER);
        bubbleScoreBadge.setElevation(dp(4));
        GradientDrawable pill = new GradientDrawable();
        pill.setCornerRadius(dp(10));
        pill.setColor(Color.parseColor("#0F172A"));
        pill.setStroke(dp(1), Color.WHITE);
        bubbleScoreBadge.setBackground(pill);
        FrameLayout.LayoutParams badgeLp = new FrameLayout.LayoutParams(dp(26), dp(19));
        badgeLp.gravity = Gravity.BOTTOM | Gravity.END;
        root.addView(bubbleScoreBadge, badgeLp);

        root.setContentDescription("CallShield floating safety icon. Drag to move, tap to report without ending call.");

        bubbleParams = new WindowManager.LayoutParams(
                size, size,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
        );
        bubbleParams.gravity = Gravity.TOP | Gravity.START;
        bubbleParams.x = getResources().getDisplayMetrics().widthPixels - size - dp(12);
        bubbleParams.y = dp(280);

        root.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY;
            int startX, startY;
            boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = e.getRawX();
                        downY = e.getRawY();
                        startX = bubbleParams.x;
                        startY = bubbleParams.y;
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - downX;
                        float dy = e.getRawY() - downY;
                        if (Math.hypot(dx, dy) > dp(6)) moved = true;
                        if (moved) {
                            int maxX = getResources().getDisplayMetrics().widthPixels - size - dp(4);
                            int maxY = getResources().getDisplayMetrics().heightPixels - size - dp(60);
                            bubbleParams.x = Math.max(dp(4), Math.min(maxX, Math.round(startX + dx)));
                            bubbleParams.y = Math.max(dp(36), Math.min(maxY, Math.round(startY + dy)));
                            windowManager.updateViewLayout(bubbleContainer, bubbleParams);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (moved) {
                            // Snap gently to nearest vertical edge
                            int screenW = getResources().getDisplayMetrics().widthPixels;
                            bubbleParams.x = (bubbleParams.x + size / 2 < screenW / 2)
                                    ? dp(8)
                                    : (screenW - size - dp(8));
                            windowManager.updateViewLayout(bubbleContainer, bubbleParams);
                        } else {
                            handleTap();
                        }
                        return true;
                    default:
                        return false;
                }
            }
        });

        bubbleContainer = root;
        windowManager.addView(bubbleContainer, bubbleParams);
    }

    private void handleTap() {
        long now = System.currentTimeMillis();
        while (!tapTimes.isEmpty() && now - tapTimes.peekFirst() > 750L) {
            tapTimes.removeFirst();
        }
        tapTimes.addLast(now);
        if (tapTimes.size() >= 3) {
            tapTimes.clear();
            SharedPreferences prefs = getSharedPreferences("callshield_state", MODE_PRIVATE);
            String caller = prefs.getString("last_caller", "Active Call");
            boolean discreet = prefs.getBoolean("discreet_mode", true);
            OnDeviceScamClassifier.RiskResult panic = OnDeviceScamClassifier.evaluate(
                    "manual silent panic request", true, false, false);
            TrustedContactNotifier.appendIncident(
                    this, "panic_ping", caller, panic.score, panic.level,
                    "Triple-tap silent panic", "Triple-tap silent family panic ping triggered");
            TrustedContactNotifier.sendSafetyAlertToAll(this, caller, panic, discreet);
            return;
        }
        toggleSheet();
    }

    private void updateBubbleVisual(OnDeviceScamClassifier.RiskResult r) {
        if (bubbleBg != null) bubbleBg.setColor(riskColor(r.level));
        if (bubbleScoreBadge != null) bubbleScoreBadge.setText(String.valueOf(r.score));
    }

    private void toggleSheet() {
        if (sheetView != null) {
            windowManager.removeView(sheetView);
            sheetView = null;
            return;
        }

        final SharedPreferences prefs = getSharedPreferences("callshield_state", MODE_PRIVATE);
        lang = prefs.getString("language", "en");
        final String caller = prefs.getString("last_caller", "Active Call");
        final boolean voip = prefs.getBoolean("last_caller_voip_flag", false);
        final int contactCount = CallShieldDb.get(this).getContactCount();
        final boolean discreet = prefs.getBoolean("discreet_mode", true);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setCornerRadius(dp(22));
        cardBg.setColor(Color.WHITE);
        cardBg.setStroke(dp(1), Color.parseColor("#CBD5E1"));
        card.setBackground(cardBg);
        card.setElevation(dp(10));

        // Top Row
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView eyebrow = new TextView(this);
        eyebrow.setText("CallShield · Call Kept Alive");
        eyebrow.setTextColor(getColor(R.color.cs_brand));
        eyebrow.setTextSize(13f);
        eyebrow.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams eyeLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        topRow.addView(eyebrow, eyeLp);

        Button langBtn = makeSmallBtn(lang.toUpperCase(Locale.ROOT), Color.parseColor("#EFF6FF"), getColor(R.color.cs_brand));
        topRow.addView(langBtn);

        Button closeBtn = makeSmallBtn("✕", Color.parseColor("#F1F5F9"), Color.parseColor("#0F172A"));
        closeBtn.setPadding(dp(11), dp(4), dp(11), dp(4));
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        closeLp.leftMargin = dp(6);
        closeBtn.setOnClickListener(v -> toggleSheet());
        topRow.addView(closeBtn, closeLp);
        card.addView(topRow);

        // Risk Banner
        final LinearLayout riskBox = new LinearLayout(this);
        riskBox.setOrientation(LinearLayout.VERTICAL);
        riskBox.setPadding(dp(12), dp(9), dp(12), dp(9));
        LinearLayout.LayoutParams rbLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rbLp.topMargin = dp(10);
        final TextView scoreTitle = new TextView(this);
        scoreTitle.setTextSize(14f);
        scoreTitle.setTypeface(null, Typeface.BOLD);
        final TextView guidanceTv = new TextView(this);
        guidanceTv.setTextSize(12f);
        guidanceTv.setPadding(0, dp(3), 0, 0);
        riskBox.addView(scoreTitle);
        riskBox.addView(guidanceTv);
        card.addView(riskBox, rbLp);

        final Runnable paintRisk = () -> {
            GradientDrawable rbg = new GradientDrawable();
            rbg.setCornerRadius(dp(12));
            int c = riskColor(lastResult.level);
            int soft = "critical".equals(lastResult.level) ? Color.parseColor("#FEF2F2")
                    : "high".equals(lastResult.level) ? Color.parseColor("#FFF7ED")
                    : "caution".equals(lastResult.level) ? Color.parseColor("#FFFBEB")
                    : Color.parseColor("#ECFDF5");
            rbg.setColor(soft);
            rbg.setStroke(dp(1), c);
            riskBox.setBackground(rbg);
            scoreTitle.setTextColor(c);
            scoreTitle.setText(lastResult.score + "/100 · " + lastResult.headline(lang));
            guidanceTv.setTextColor(Color.parseColor("#1E293B"));
            guidanceTv.setText(lastResult.guidance(lang) + "\n\nSay: " + lastResult.script(lang));
            updateBubbleVisual(lastResult);
        };
        paintRisk.run();

        langBtn.setOnClickListener(v -> {
            if ("en".equals(lang)) lang = "hinglish";
            else if ("hinglish".equals(lang)) lang = "hi";
            else lang = "en";
            prefs.edit().putString("language", lang).apply();
            langBtn.setText(lang.toUpperCase(Locale.ROOT));
            paintRisk.run();
        });

        // Quick-Report Chips
        TextView chipLabel = new TextView(this);
        chipLabel.setText("Tap what the caller is doing:");
        chipLabel.setTextSize(11.5f);
        chipLabel.setTypeface(null, Typeface.BOLD);
        chipLabel.setTextColor(Color.parseColor("#64748B"));
        chipLabel.setPadding(0, dp(10), 0, dp(5));
        card.addView(chipLabel);

        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        for (final String[] chip : QUICK_CHIPS) {
            Button cb = makeSmallBtn(chip[0], Color.parseColor("#F8FAFC"), Color.parseColor("#0F172A"));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            clp.rightMargin = dp(6);
            cb.setOnClickListener(v -> {
                cumulativeReport.append(" ").append(chip[1]);
                String safe = OnDeviceScamClassifier.redactPii(cumulativeReport.toString());
                lastResult = OnDeviceScamClassifier.evaluate(safe, voip, false, false);
                TrustedContactNotifier.appendIncident(
                        this, "chip_report", caller, lastResult.score, lastResult.level,
                        joinLabels(lastResult.matchedLabels),
                        "Quick chip: " + chip[0] + " -> " + lastResult.score + "/100");
                paintRisk.run();
            });
            chipRow.addView(cb, clp);
        }
        hsv.addView(chipRow);
        card.addView(hsv);

        // Text input
        final EditText input = new EditText(this);
        input.setHint("Or type what caller said (e.g. CBI safe account)…");
        input.setTextSize(13f);
        input.setTextColor(Color.parseColor("#0F172A"));
        input.setHintTextColor(Color.parseColor("#94A3B8"));
        input.setPadding(dp(10), dp(8), dp(10), dp(8));
        GradientDrawable inBg = new GradientDrawable();
        inBg.setCornerRadius(dp(10));
        inBg.setColor(Color.parseColor("#F8FAFC"));
        inBg.setStroke(dp(1), Color.parseColor("#CBD5E1"));
        input.setBackground(inBg);
        LinearLayout.LayoutParams inLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        inLp.topMargin = dp(9);
        card.addView(input, inLp);

        Button checkBtn = makeActionBtn("Check Risk Instantly", getColor(R.color.cs_brand), Color.WHITE);
        LinearLayout.LayoutParams chLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(40));
        chLp.topMargin = dp(7);
        checkBtn.setOnClickListener(v -> {
            String txt = input.getText().toString().trim();
            if (txt.isEmpty()) {
                Toast.makeText(this, "Tap a chip or type a phrase first", Toast.LENGTH_SHORT).show();
                return;
            }
            String safe = OnDeviceScamClassifier.redactPii(txt);
            cumulativeReport.append(" ").append(safe);
            lastResult = OnDeviceScamClassifier.evaluate(cumulativeReport.toString(), voip, false, false);
            TrustedContactNotifier.appendIncident(
                    this, "manual_check", caller, lastResult.score, lastResult.level,
                    joinLabels(lastResult.matchedLabels),
                    "Manual check: " + safe + " -> " + lastResult.score + "/100 (" + lastResult.level + ")");
            input.setText("");
            paintRisk.run();
        });
        card.addView(checkBtn, chLp);

        // Family Alert + 1930 Row
        LinearLayout ctaRow = new LinearLayout(this);
        ctaRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams ctaLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
        ctaLp.topMargin = dp(8);

        String alertLabel = contactCount > 1
                ? "Silent Alert Family (" + contactCount + ")"
                : "Silent Alert Family";
        Button alertBtn = makeActionBtn(alertLabel, getColor(R.color.cs_critical), Color.WHITE);
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.3f);
        aLp.rightMargin = dp(6);
        alertBtn.setOnClickListener(v ->
                TrustedContactNotifier.sendSafetyAlertToAll(this, caller, lastResult, discreet));
        ctaRow.addView(alertBtn, aLp);

        Button dialBtn = makeActionBtn("Dial 1930", Color.parseColor("#F1F5F9"), Color.parseColor("#0F172A"));
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.9f);
        dialBtn.setOnClickListener(v -> TrustedContactNotifier.dialHelpline1930(this));
        ctaRow.addView(dialBtn, dLp);

        card.addView(ctaRow, ctaLp);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(card);

        WindowManager.LayoutParams sp = new WindowManager.LayoutParams(
                Math.round(getResources().getDisplayMetrics().widthPixels * 0.92f),
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT
        );
        sp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        sp.y = dp(76); // Never obstruct bottom dialer buttons

        sheetView = scroll;
        windowManager.addView(sheetView, sp);
    }

    private Button makeSmallBtn(String text, int bgColor, int fgColor) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(11.5f);
        b.setTextColor(fgColor);
        b.setTypeface(null, Typeface.BOLD);
        b.setPadding(dp(12), dp(4), dp(12), dp(4));
        b.setMinHeight(dp(32));
        b.setMinimumHeight(dp(32));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setStateListAnimator(null);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(16));
        g.setColor(bgColor);
        g.setStroke(dp(1), Color.parseColor("#CBD5E1"));
        b.setBackground(g);
        return b;
    }

    private Button makeActionBtn(String text, int bgColor, int fgColor) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(12.5f);
        b.setTextColor(fgColor);
        b.setTypeface(null, Typeface.BOLD);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(10));
        g.setColor(bgColor);
        b.setBackground(g);
        b.setStateListAnimator(null);
        return b;
    }

    @Override
    public void onDestroy() {
        isRunning = false;
        if (sheetView != null) {
            try { windowManager.removeView(sheetView); } catch (Exception ignored) {}
            sheetView = null;
        }
        if (bubbleContainer != null) {
            try { windowManager.removeView(bubbleContainer); } catch (Exception ignored) {}
            bubbleContainer = null;
        }
        super.onDestroy();
    }

    private static String joinLabels(java.util.List<String> items) {
        if (items == null || items.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(items.get(i));
        }
        return sb.toString();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
