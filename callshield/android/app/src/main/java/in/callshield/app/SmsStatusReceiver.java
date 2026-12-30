package in.callshield.app;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.telephony.SmsManager;
import android.widget.Toast;

/**
 * Receives real carrier callbacks for alert SMS sent/delivered intents so
 * CallShield never falsely reports "sent" when offline or out of balance.
 */
public class SmsStatusReceiver extends BroadcastReceiver {

    public static final String ACTION_SMS_SENT = "in.callshield.app.SMS_SENT";
    public static final String ACTION_SMS_DELIVERED = "in.callshield.app.SMS_DELIVERED";
    public static final String EXTRA_PHONE = "extra_phone";
    public static final String EXTRA_SCORE = "extra_score";
    public static final String EXTRA_DISCREET = "extra_discreet";
    public static final String EXTRA_IS_LAST_PART = "extra_is_last_part";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        String action = intent.getAction();
        String phone = intent.getStringExtra(EXTRA_PHONE);
        if (phone == null) phone = "family";
        String masked = CallShieldDb.maskContactPhone(phone);
        int score = intent.getIntExtra(EXTRA_SCORE, 0);
        boolean discreet = intent.getBooleanExtra(EXTRA_DISCREET, true);
        boolean isLast = intent.getBooleanExtra(EXTRA_IS_LAST_PART, true);
        int code = getResultCode();
        String lvl = score >= 75 ? "critical" : score >= 50 ? "high" : score >= 25 ? "caution" : "safe";

        if (ACTION_SMS_SENT.equals(action)) {
            if (code == Activity.RESULT_OK) {
                if (isLast) {
                    Toast.makeText(
                        context,
                        discreet ? "Quiet check sent to carrier" : "Alert SMS sent to carrier",
                        Toast.LENGTH_SHORT
                    ).show();
                    TrustedContactNotifier.appendIncident(
                        context, "sms_sent", "Family " + masked, score, lvl, "",
                        "Alert SMS accepted by carrier -> " + masked + " (" + score + "/100)");
                }
            } else {
                String reason;
                switch (code) {
                    case SmsManager.RESULT_ERROR_NO_SERVICE:
                        reason = "No cellular service";
                        break;
                    case SmsManager.RESULT_ERROR_RADIO_OFF:
                        reason = "Airplane mode / radio off";
                        break;
                    case SmsManager.RESULT_ERROR_NULL_PDU:
                        reason = "Carrier PDU error";
                        break;
                    case SmsManager.RESULT_ERROR_LIMIT_EXCEEDED:
                        reason = "SMS limit exceeded";
                        break;
                    default:
                        reason = "Check SIM, balance & SMS permission (code " + code + ")";
                        break;
                }
                Toast.makeText(
                    context,
                    "Alert SMS FAILED: " + reason + ". Call family directly!",
                    Toast.LENGTH_LONG
                ).show();
                TrustedContactNotifier.appendIncident(
                    context, "sms_failed", "Family " + masked, score, lvl, "",
                    "Alert SMS FAILED (" + reason + ") -> " + masked);
            }
        } else if (ACTION_SMS_DELIVERED.equals(action) && isLast) {
            if (code == Activity.RESULT_OK) {
                TrustedContactNotifier.appendIncident(
                    context, "sms_delivered", "Family " + masked, score, lvl, "",
                    "Alert SMS delivered -> " + masked);
            } else {
                TrustedContactNotifier.appendIncident(
                    context, "sms_unconfirmed", "Family " + masked, score, lvl, "",
                    "Alert SMS delivery unconfirmed -> " + masked);
            }
        }
    }
}
