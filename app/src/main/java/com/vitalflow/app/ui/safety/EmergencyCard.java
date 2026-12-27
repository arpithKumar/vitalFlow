package com.vitalflow.app.ui.safety;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.vitalflow.app.R;
import com.vitalflow.app.ai.safety.AiRemoteConfig;
import com.vitalflow.app.ai.safety.EmergencyAdvice;
import com.vitalflow.app.ai.safety.EmergencyCheck;
import com.vitalflow.app.ai.safety.EmergencyContacts;
import com.vitalflow.app.databinding.ViewEmergencyCardBinding;

/**
 * Fills the emergency card (view_emergency_card.xml) for the country the phone is in now. Call
 * buttons open the dialler with the number filled in; the person presses call.
 */
public final class EmergencyCard {

    private EmergencyCard() {
    }

    public static void bind(ViewEmergencyCardBinding card, EmergencyCheck.Kind kind) {
        Context context = card.getRoot().getContext();
        EmergencyContacts contacts = EmergencyContacts.current(context, new AiRemoteConfig().emergencyContactsJson());
        EmergencyAdvice advice = EmergencyAdvice.of(kind, contacts);

        card.tvEmergencyTitle.setText(advice.title);
        card.tvEmergencyBody.setText(advice.body);
        card.tvEmergencyFooter.setText(advice.footer);
        card.listEmergencyActions.removeAllViews();
        for (int i = 0; i < advice.actions.size(); i++) {
            EmergencyAdvice.Action action = advice.actions.get(i);
            MaterialButton button = i == 0
                    ? new MaterialButton(context)
                    : new MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            int danger = ContextCompat.getColor(context, R.color.notice_danger_fill);
            if (i == 0) {
                button.setBackgroundTintList(ColorStateList.valueOf(danger));
                button.setTextColor(ContextCompat.getColor(context, R.color.text_on_primary));
                button.setIconTint(ColorStateList.valueOf(ContextCompat.getColor(context, R.color.text_on_primary)));
            } else {
                button.setTextColor(ContextCompat.getColor(context, R.color.notice_danger_text));
                button.setIconTint(ColorStateList.valueOf(ContextCompat.getColor(context, R.color.notice_danger_text)));
                button.setStrokeColor(ColorStateList.valueOf(ContextCompat.getColor(context, R.color.notice_danger_stroke)));
            }
            // A call shows a phone; anything else opens a page or app.
            button.setIconResource(action.uri.startsWith("tel:") ? R.drawable.ic_phone : R.drawable.ic_tb_external_link);
            button.setText(action.label);
            button.setAllCaps(false);
            button.setCornerRadius((int) (24 * context.getResources().getDisplayMetrics().density));
            button.setOnClickListener(v -> open(v, action.uri));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = (int) (4 * context.getResources().getDisplayMetrics().density);
            card.listEmergencyActions.addView(button, lp);
        }
    }

    private static void open(View v, String uri) {
        Intent intent = new Intent(uri.startsWith("tel:") ? Intent.ACTION_DIAL : Intent.ACTION_VIEW, Uri.parse(uri));
        try {
            v.getContext().startActivity(intent);
        } catch (ActivityNotFoundException e) {
            // No phone app or browser (a tablet, a work profile): say what to do instead.
            Toast.makeText(v.getContext(), uri.startsWith("tel:")
                    ? v.getContext().getString(R.string.emergency_call_from_phone, uri.substring(4))
                    : uri, Toast.LENGTH_LONG).show();
        }
    }
}
