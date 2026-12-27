package com.vitalflow.app.ui.home;

import android.content.Context;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.LifecycleOwner;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.vitalflow.app.R;
import com.vitalflow.app.databinding.BottomSheetVoiceHelpBinding;
import com.vitalflow.app.utils.UiUtils;

/**
 * "What you can say": one example for each kind of voice log, and a question. Shown the first time
 * the microphone is tapped, then on a long press, from "See examples" and from Settings. From the
 * microphone, "Start speaking" starts listening; from Settings it's "Got it".
 */
public class VoiceHelpSheet extends BottomSheetDialogFragment {

    private static final String TAG = "VoiceHelp";
    private static final String REQUEST = "voice_help_start";
    private static final String ARG_CAN_START = "can_start";
    private static final String PREFS = "vital_prefs";
    private static final String KEY_SEEN = "voice_help_seen";

    /** Icon, colour, wash, title, example. */
    private static final int[][] EXAMPLES = {
            {R.drawable.ic_tb_droplet, R.color.lumen_hue_blue, R.color.lumen_wash_blue, R.string.voice_help_water, R.string.voice_help_water_say},
            {R.drawable.ic_tb_salad, R.color.lumen_hue_green, R.color.lumen_wash_green, R.string.voice_help_food, R.string.voice_help_food_say},
            {R.drawable.ic_tb_pill, R.color.lumen_hue_violet, R.color.lumen_wash_violet, R.string.voice_help_meds, R.string.voice_help_meds_say},
            {R.drawable.ic_tb_mood_smile, R.color.lumen_hue_amber, R.color.lumen_wash_amber, R.string.voice_help_mood, R.string.voice_help_mood_say},
            {R.drawable.ic_tb_heartbeat, R.color.lumen_hue_rose, R.color.lumen_wash_rose, R.string.voice_help_readings, R.string.voice_help_readings_say},
            {R.drawable.ic_tb_calendar, R.color.lumen_hue_magenta, R.color.lumen_wash_magenta, R.string.voice_help_period, R.string.voice_help_period_say},
            {R.drawable.ic_tb_help_circle, R.color.lumen_muted, R.color.lumen_paper_alt, R.string.voice_help_question, R.string.voice_help_question_say},
    };

    /** True until the sheet has been shown once (the first tap on the microphone shows it). */
    public static boolean firstTime(Context context) {
        return !context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_SEEN, false);
    }

    /** From the microphone: "Start speaking" calls {@code start}. */
    public static void showBeforeListening(FragmentManager fm, LifecycleOwner owner, Runnable start) {
        listen(fm, owner, start);
        show(fm, true);
    }

    /** Re-attaches "Start speaking" after the screen is recreated while the sheet is open. */
    public static void listen(FragmentManager fm, LifecycleOwner owner, Runnable start) {
        fm.setFragmentResultListener(REQUEST, owner, (key, result) -> start.run());
    }

    /** From Settings: just the examples, closed by "Got it". */
    public static void showExamples(FragmentManager fm) {
        show(fm, false);
    }

    private static void show(FragmentManager fm, boolean canStart) {
        if (fm.isStateSaved() || fm.findFragmentByTag(TAG) != null) return;
        VoiceHelpSheet sheet = new VoiceHelpSheet();
        Bundle args = new Bundle();
        args.putBoolean(ARG_CAN_START, canStart);
        sheet.setArguments(args);
        sheet.show(fm, TAG);
    }

    private BottomSheetVoiceHelpBinding binding;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setStyle(STYLE_NORMAL, R.style.CustomBottomSheetDialogTheme);
        requireContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_SEEN, true).apply();
    }

    @Override
    public void onStart() {
        super.onStart();
        UiUtils.expandFully(this);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = BottomSheetVoiceHelpBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        binding.btnCloseSheet.setOnClickListener(v -> dismiss());
        for (int[] e : EXAMPLES) binding.listExamples.addView(row(e));
        boolean canStart = requireArguments().getBoolean(ARG_CAN_START);
        if (!canStart) {
            binding.btnVoiceHelpAction.setText(R.string.voice_help_got_it);
            binding.btnVoiceHelpAction.setIconResource(R.drawable.ic_tb_check);
        }
        binding.btnVoiceHelpAction.setOnClickListener(v -> {
            if (canStart) getParentFragmentManager().setFragmentResult(REQUEST, new Bundle());
            dismiss();
        });
    }

    /** A tinted round icon, then the kind ("Water") over the example in quotes. */
    private View row(int[] e) {
        Context c = requireContext();
        float dp = getResources().getDisplayMetrics().density;
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Math.round(9 * dp), 0, Math.round(9 * dp));
        row.setFocusable(true);

        ImageView icon = new ImageView(c);
        int size = Math.round(38 * dp);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(size, size);
        iconLp.setMarginEnd(Math.round(14 * dp));
        icon.setLayoutParams(iconLp);
        icon.setBackgroundResource(R.drawable.bg_lumen_circle);
        icon.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(c, e[2])));
        icon.setImageResource(e[0]);
        icon.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(c, e[1])));
        int pad = Math.round(9 * dp);
        icon.setPadding(pad, pad, pad, pad);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(icon);

        LinearLayout text = new LinearLayout(c);
        text.setOrientation(LinearLayout.VERTICAL);
        text.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView title = new TextView(c);
        title.setText(e[3]);
        title.setTextColor(ContextCompat.getColor(c, R.color.lumen_ink));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        TextView say = new TextView(c);
        say.setText(e[4]);
        say.setTextColor(ContextCompat.getColor(c, R.color.lumen_muted));
        say.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        text.addView(title);
        text.addView(say);
        row.addView(text);
        // Read as one item: "Water, I drank 500 ml of water".
        row.setContentDescription(getString(e[3]) + ", " + getString(e[4]));
        return row;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
