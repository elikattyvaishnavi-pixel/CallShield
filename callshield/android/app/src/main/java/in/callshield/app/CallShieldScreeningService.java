package in.callshield.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.telecom.Call;
import android.telecom.CallScreeningService;
import android.telephony.TelephonyManager;

import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Policy-compliant metadata-only call screener.
 * Never records two-way call audio and never replaces the Default Dialer.
 * Compares international call prefixes against the device's SIM/network home
 * country instead of hardcoding a single country.
 */
public class CallShieldScreeningService extends CallScreeningService {

    private static final Map<String, String> ISO_TO_DIAL_PREFIX;
    static {
        Map<String, String> m = new HashMap<>();
        m.put("in", "+91");
        m.put("us", "+1");
        m.put("ca", "+1");
        m.put("gb", "+44");
        m.put("au", "+61");
        m.put("sg", "+65");
        m.put("ae", "+971");
        m.put("my", "+60");
        m.put("nz", "+64");
        m.put("de", "+49");
        m.put("fr", "+33");
        m.put("jp", "+81");
        ISO_TO_DIAL_PREFIX = Collections.unmodifiableMap(m);
    }

    @Override
    public void onScreenCall(Call.Details callDetails) {
        String rawNumber = "";
        if (callDetails != null && callDetails.getHandle() != null) {
            String part = callDetails.getHandle().getSchemeSpecificPart();
            if (part != null) rawNumber = part.trim();
        }

        String homePrefix = resolveHomeDialPrefix();
        boolean isUnknownOrForeignVoip = rawNumber.isEmpty()
                || (homePrefix != null && rawNumber.startsWith("+") && !rawNumber.startsWith(homePrefix));

        String safeCaller = rawNumber.isEmpty()
                ? "Hidden / VoIP"
                : OnDeviceScamClassifier.sanitizeCallerLabel(rawNumber);

        SharedPreferences prefs = getSharedPreferences("callshield_state", MODE_PRIVATE);
        prefs.edit()
                .putString("last_caller", safeCaller)
                .putBoolean("last_caller_voip_flag", isUnknownOrForeignVoip)
                .putLong("last_caller_ts", System.currentTimeMillis())
                .apply();

        CallShieldDb.get(this).logIncident(
                "call_screened",
                safeCaller,
                isUnknownOrForeignVoip ? 20 : 0,
                isUnknownOrForeignVoip ? "caution" : "safe",
                isUnknownOrForeignVoip ? "Unknown / foreign VoIP metadata" : "Incoming call metadata logged",
                isUnknownOrForeignVoip
                        ? "Screened incoming call metadata (flagged hidden/foreign prefix)"
                        : "Screened incoming call metadata"
        );

        CallResponse response = new CallResponse.Builder()
                .setDisallowCall(false)
                .setRejectCall(false)
                .setSkipCallLog(false)
                .setSkipNotification(false)
                .build();
        respondToCall(callDetails, response);
    }

    private String resolveHomeDialPrefix() {
        try {
            TelephonyManager tm = getSystemService(TelephonyManager.class);
            if (tm != null) {
                String iso = tm.getSimCountryIso();
                if (iso == null || iso.trim().isEmpty()) {
                    iso = tm.getNetworkCountryIso();
                }
                if (iso != null && !iso.trim().isEmpty()) {
                    String prefix = ISO_TO_DIAL_PREFIX.get(iso.trim().toLowerCase(Locale.ROOT));
                    if (prefix != null) return prefix;
                }
            }
        } catch (Exception ignored) {
            // Fall through gracefully
        }
        return null; // Unknown home country: do not falsely flag international numbers
    }
}
