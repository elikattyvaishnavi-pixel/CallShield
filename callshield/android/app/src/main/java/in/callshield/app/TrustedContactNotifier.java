package in.callshield.app;

import android.Manifest;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.telephony.SmsManager;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Sends discreet family safety alerts without ending the ongoing call,
 * tracks real carrier sent/delivered callbacks, logs redacted incidents locally,
 * and launches official reporting channels.
 */
public final class TrustedContactNotifier {

    private TrustedContactNotifier() {}

    public static String buildAlertMessage(
            String callerLabel,
            OnDeviceScamClassifier.RiskResult result,
            boolean discreet) {
        String safeCaller = OnDeviceScamClassifier.sanitizeCallerLabel(callerLabel);
        String tactics = result.matchedLabels.isEmpty()
                ? "Manual safety check request"
                : joinComma(result.matchedLabels);

        return "[CallShield " + (discreet ? "SILENT Check" : "Urgent Alert") + "] "
                + "Possible scam call (Risk " + result.score + "/100 - " + result.level.toUpperCase(Locale.ROOT) + "). "
                + "Caller: " + safeCaller + ". "
                + "Signals: " + tactics + ". "
                + "Please call them on ANOTHER phone right away and remind them NO police/CBI/RBI does 'Digital Arrest'.";
    }

    public static boolean hasSmsPermission(Context context) {
        return context.checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED;
    }

    /** Alerts every saved trusted contact in local SQLite (falls back to single composer if SMS denied). */
    public static void sendSafetyAlertToAll(
            Context context,
            String callerLabel,
            OnDeviceScamClassifier.RiskResult result,
            boolean discreet) {
        List<CallShieldDb.TrustedContact> contacts = CallShieldDb.get(context).getContacts();
        if (contacts.isEmpty()) {
            sendSafetyAlert(context, "", callerLabel, result, discreet);
            return;
        }
        if (hasSmsPermission(context)) {
            int sentCount = 0;
            for (CallShieldDb.TrustedContact c : contacts) {
                if (sendDirectSms(context, c.phone, callerLabel, result, discreet)) {
                    sentCount++;
                }
            }
            if (sentCount > 0) {
                Toast.makeText(
                    context,
                    discreet
                        ? "Sending quiet check to " + sentCount + " contact(s)…"
                        : "Sending family alert to " + sentCount + " contact(s)…",
                    Toast.LENGTH_SHORT
                ).show();
                return;
            }
        }
        // Fallback: open SMS composer pre-addressed to primary contact
        CallShieldDb.TrustedContact primary = contacts.get(0);
        if (contacts.size() > 1 && !hasSmsPermission(context)) {
            Toast.makeText(
                context,
                "Grant SMS permission to alert all " + contacts.size() + " contacts directly",
                Toast.LENGTH_SHORT
            ).show();
        }
        sendSafetyAlert(context, primary.phone, callerLabel, result, discreet);
    }

    private static boolean sendDirectSms(
            Context context,
            String cleanPhone,
            String callerLabel,
            OnDeviceScamClassifier.RiskResult result,
            boolean discreet) {
        if (cleanPhone == null || cleanPhone.trim().isEmpty() || !hasSmsPermission(context)) {
            return false;
        }
        String phone = cleanPhone.trim();
        String message = buildAlertMessage(callerLabel, result, discreet);
        try {
            SmsManager smsManager = Build.VERSION.SDK_INT >= 31
                    ? context.getSystemService(SmsManager.class)
                    : SmsManager.getDefault();
            if (smsManager == null) return false;

            ArrayList<String> parts = smsManager.divideMessage(message);
            ArrayList<PendingIntent> sentIntents = new ArrayList<>(parts.size());
            ArrayList<PendingIntent> deliveryIntents = new ArrayList<>(parts.size());
            int baseCode = (int) ((System.currentTimeMillis() + phone.hashCode()) & 0x0FFFFFFF);

            for (int i = 0; i < parts.size(); i++) {
                boolean isLast = (i == parts.size() - 1);
                Intent sent = new Intent(context, SmsStatusReceiver.class);
                sent.setAction(SmsStatusReceiver.ACTION_SMS_SENT);
                sent.putExtra(SmsStatusReceiver.EXTRA_PHONE, phone);
                sent.putExtra(SmsStatusReceiver.EXTRA_SCORE, result.score);
                sent.putExtra(SmsStatusReceiver.EXTRA_DISCREET, discreet);
                sent.putExtra(SmsStatusReceiver.EXTRA_IS_LAST_PART, isLast);
                sentIntents.add(PendingIntent.getBroadcast(
                        context,
                        baseCode + i * 2,
                        sent,
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_ONE_SHOT));

                Intent deliv = new Intent(context, SmsStatusReceiver.class);
                deliv.setAction(SmsStatusReceiver.ACTION_SMS_DELIVERED);
                deliv.putExtra(SmsStatusReceiver.EXTRA_PHONE, phone);
                deliv.putExtra(SmsStatusReceiver.EXTRA_SCORE, result.score);
                deliv.putExtra(SmsStatusReceiver.EXTRA_DISCREET, discreet);
                deliv.putExtra(SmsStatusReceiver.EXTRA_IS_LAST_PART, isLast);
                deliveryIntents.add(PendingIntent.getBroadcast(
                        context,
                        baseCode + i * 2 + 1,
                        deliv,
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_ONE_SHOT));
            }

            smsManager.sendMultipartTextMessage(phone, null, parts, sentIntents, deliveryIntents);
            String masked = CallShieldDb.maskContactPhone(phone);
            appendIncident(
                context, "sms_queued", callerLabel, result.score, result.level,
                joinComma(result.matchedLabels),
                "Alert SMS queued -> " + masked + " (" + result.score + "/100)");
            return true;
        } catch (Exception e) {
            appendIncident(
                context, "sms_failed", callerLabel, result.score, result.level,
                joinComma(result.matchedLabels),
                "Direct SMS error (" + e.getClass().getSimpleName() + "), opened composer");
            return false;
        }
    }

    public static void sendSafetyAlert(
            Context context,
            String contactPhone,
            String callerLabel,
            OnDeviceScamClassifier.RiskResult result,
            boolean discreet) {

        String cleanPhone = contactPhone == null ? "" : contactPhone.trim();
        String message = buildAlertMessage(callerLabel, result, discreet);

        if (!cleanPhone.isEmpty() && hasSmsPermission(context)) {
            if (sendDirectSms(context, cleanPhone, callerLabel, result, discreet)) {
                Toast.makeText(
                    context,
                    discreet ? "Sending quiet check…" : "Sending family alert…",
                    Toast.LENGTH_SHORT
                ).show();
                return;
            }
            Toast.makeText(
                context,
                "Direct SMS failed — opening SMS app instead",
                Toast.LENGTH_SHORT
            ).show();
        } else if (!cleanPhone.isEmpty()) {
            Toast.makeText(
                context,
                "SMS permission off — opening SMS app to send",
                Toast.LENGTH_SHORT
            ).show();
        } else {
            Toast.makeText(
                context,
                "No family number saved — opening SMS composer",
                Toast.LENGTH_SHORT
            ).show();
        }

        String uri = cleanPhone.isEmpty() ? "smsto:" : "smsto:" + Uri.encode(cleanPhone);
        Intent intent = new Intent(Intent.ACTION_SENDTO, Uri.parse(uri));
        intent.putExtra("sms_body", message);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(context, "No SMS app found. Please dial 1930 or call family directly.", Toast.LENGTH_LONG).show();
        }
    }

    public static void dialHelpline1930(Context context) {
        Intent dialIntent = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:1930"));
        dialIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(dialIntent);
        } catch (Exception e) {
            Toast.makeText(context, "Dial 1930 from your phone app immediately.", Toast.LENGTH_LONG).show();
        }
    }

    public static void openUrl(Context context, String url) {
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(i);
        } catch (Exception e) {
            Toast.makeText(context, "Open " + url + " in your browser.", Toast.LENGTH_LONG).show();
        }
    }

    public static void appendIncident(Context context, String entry) {
        appendIncident(context, "event", "Active Call", 0, "info", "", entry);
    }

    public static void appendIncident(
            Context context,
            String eventType,
            String callerLabel,
            int score,
            String level,
            String signals,
            String entry) {
        CallShieldDb.get(context).logIncident(eventType, callerLabel, score, level, signals, entry);
    }

    public static void clearIncidents(Context context) {
        CallShieldDb.get(context).clearIncidents();
    }

    private static String joinComma(java.util.List<String> items) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(items.get(i));
        }
        return sb.toString();
    }
}
