package app.iris;

import android.content.Context;
import android.os.Bundle;
import android.telecom.Call;
import android.telecom.PhoneAccount;
import android.telecom.PhoneAccountHandle;
import android.telecom.PhoneAccountSuggestion;
import android.telecom.TelecomManager;
import java.util.ArrayList;
import java.util.List;

/** One SIM that Telecom offers for an outgoing call that is waiting for a choice. */
final class SimChoice {
    final PhoneAccountHandle account;
    final String label;
    final String detail;

    private SimChoice(PhoneAccountHandle account, String label, String detail) {
        this.account = account;
        this.label = label;
        this.detail = detail;
    }

    /** Only accounts named by Telecom for this call. Iris never adds its own. */
    static List<PhoneAccountHandle> offered(Call call) {
        List<PhoneAccountHandle> accounts = new ArrayList<>();
        if (call == null || call.getDetails() == null) return accounts;
        // Telecom puts the list in the intent extras. The docs do not name the bundle, so check both.
        read(call.getDetails().getIntentExtras(), accounts);
        if (accounts.isEmpty()) read(call.getDetails().getExtras(), accounts);
        return accounts;
    }

    @SuppressWarnings("deprecation")
    private static void read(Bundle extras, List<PhoneAccountHandle> accounts) {
        if (extras == null) return;
        List<PhoneAccountSuggestion> suggestions =
            extras.getParcelableArrayList(Call.EXTRA_SUGGESTED_PHONE_ACCOUNTS);
        if (suggestions != null) {
            for (PhoneAccountSuggestion suggestion : suggestions) {
                add(accounts, suggestion.getPhoneAccountHandle());
            }
        }
        if (!accounts.isEmpty()) return;
        // Deprecated in API 29, but some phones may still send only this list.
        List<PhoneAccountHandle> handles = extras.getParcelableArrayList(Call.AVAILABLE_PHONE_ACCOUNTS);
        if (handles != null) {
            for (PhoneAccountHandle handle : handles) add(accounts, handle);
        }
    }

    private static void add(List<PhoneAccountHandle> accounts, PhoneAccountHandle handle) {
        if (handle != null && !accounts.contains(handle)) accounts.add(handle);
    }

    static List<SimChoice> list(Context context, Call call) {
        TelecomManager telecom = context.getSystemService(TelecomManager.class);
        List<SimChoice> choices = new ArrayList<>();
        for (PhoneAccountHandle handle : offered(call)) {
            // "Line" is only a position in this list. It must not suggest a physical SIM slot.
            String label = "Line " + (choices.size() + 1);
            String detail = "";
            try {
                PhoneAccount info = telecom.getPhoneAccount(handle);
                if (info != null) {
                    if (!blank(info.getLabel())) label = info.getLabel().toString();
                    if (!blank(info.getShortDescription())) detail = info.getShortDescription().toString();
                }
            } catch (SecurityException denied) {
                // The choice still works without a name.
            }
            choices.add(new SimChoice(handle, label, detail.equals(label) ? "" : detail));
        }
        return choices;
    }

    private static boolean blank(CharSequence text) {
        return text == null || text.toString().trim().isEmpty();
    }
}
