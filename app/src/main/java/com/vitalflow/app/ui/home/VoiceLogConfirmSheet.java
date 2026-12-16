package com.vitalflow.app.ui.home;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.LifecycleOwner;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.vitalflow.app.R;
import com.vitalflow.app.ui.vitals.VitalType;
import com.vitalflow.app.data.repository.GeminiRepository.VoiceAction;
import com.vitalflow.app.databinding.BottomSheetVoiceLogBinding;
import com.vitalflow.app.utils.UiUtils;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

/**
 * "Log these?": what the AI understood from a voice log, each with a tick box. Nothing is saved
 * until the person taps "Log these" (docs/AI_SAFETY.md §4). The chosen items go back through the
 * fragment result API, so the sheet survives rotation.
 */
public class VoiceLogConfirmSheet extends BottomSheetDialogFragment {

    private static final String TAG = "VoiceLogConfirm";
    private static final String REQUEST = "voice_log_confirmed";
    private static final String ARG_SAID = "said";
    private static final String ARG_ACTIONS = "actions";
    private static final String KEY_CHECKED = "checked";
    private static final Type LIST = new TypeToken<List<VoiceAction>>() { }.getType();

    private BottomSheetVoiceLogBinding binding;
    private List<VoiceAction> actions = new ArrayList<>();
    private boolean[] checked;

    public interface Answer {
        void onConfirmed(List<VoiceAction> chosen);
    }

    public static void ask(FragmentManager fragmentManager, LifecycleOwner owner, String said,
                           List<VoiceAction> actions, Answer answer) {
        if (fragmentManager.isStateSaved()) return;
        listen(fragmentManager, owner, answer);
        if (fragmentManager.findFragmentByTag(TAG) != null) return;
        VoiceLogConfirmSheet sheet = new VoiceLogConfirmSheet();
        Bundle args = new Bundle();
        args.putString(ARG_SAID, said);
        args.putString(ARG_ACTIONS, new Gson().toJson(actions, LIST));
        sheet.setArguments(args);
        sheet.show(fragmentManager, TAG);
    }

    /** Re-attaches the listener after the screen is recreated while the sheet is open. */
    public static void listen(FragmentManager fragmentManager, LifecycleOwner owner, Answer answer) {
        fragmentManager.setFragmentResultListener(REQUEST, owner, (key, result) -> {
            List<VoiceAction> chosen = new Gson().fromJson(result.getString(ARG_ACTIONS), LIST);
            if (chosen != null && !chosen.isEmpty()) answer.onConfirmed(chosen);
        });
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setStyle(STYLE_NORMAL, R.style.CustomBottomSheetDialogTheme);
        Bundle args = requireArguments();
        List<VoiceAction> parsed = new Gson().fromJson(args.getString(ARG_ACTIONS), LIST);
        if (parsed != null) actions = parsed;
        checked = savedInstanceState != null ? savedInstanceState.getBooleanArray(KEY_CHECKED) : null;
        if (checked == null || checked.length != actions.size()) {
            checked = new boolean[actions.size()];
            java.util.Arrays.fill(checked, true);
        }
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
        binding = BottomSheetVoiceLogBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        // ✕ closes it, like Back, a swipe down or a tap outside.
        binding.btnCloseSheet.setOnClickListener(v -> dismiss());
        binding.tvVoiceSaid.setText(getString(R.string.quoted, requireArguments().getString(ARG_SAID, "")));
        for (int i = 0; i < actions.size(); i++) {
            int index = i;
            MaterialCheckBox box = new MaterialCheckBox(requireContext());
            box.setText(label(actions.get(i)));
            box.setChecked(checked[i]);
            box.setTextAppearance(R.style.TextAppearance_VitalFlow_Body);
            box.setOnCheckedChangeListener((b, isChecked) -> checked[index] = isChecked);
            binding.listVoiceItems.addView(box);
        }
        binding.btnVoiceCancel.setOnClickListener(v -> dismiss());
        binding.btnVoiceLog.setOnClickListener(v -> {
            List<VoiceAction> chosen = new ArrayList<>();
            for (int i = 0; i < actions.size(); i++) if (checked[i]) chosen.add(actions.get(i));
            Bundle result = new Bundle();
            result.putString(ARG_ACTIONS, new Gson().toJson(chosen, LIST));
            getParentFragmentManager().setFragmentResult(REQUEST, result);
            dismiss();
        });
    }

    private static final int[] MOODS = {R.string.home_mood_1, R.string.home_mood_2, R.string.home_mood_3,
            R.string.home_mood_4, R.string.home_mood_5};

    private String label(VoiceAction a) {
        switch (a.action) {
            case "WATER":
                return getString(R.string.voice_log_water, a.amount_ml);
            case "FOOD":
                return getResources().getQuantityString(R.plurals.voice_log_food, a.calories, a.food_name, a.calories);
            case "MOOD":
                return getString(R.string.voice_log_mood, getString(MOODS[a.mood - 1]));
            case "VITAL": {
                VitalType t = VoiceItems.type(a);
                String value = a.reading2 != null ? a.reading1 + "/" + a.reading2 : a.reading1;
                return t == null ? value : getString(R.string.voice_log_reading, getString(t.label), value, t.unit);
            }
            case "PERIOD":
                return getString(R.string.voice_log_period);
            default:
                return getString(R.string.voice_log_med, a.med_name);
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBooleanArray(KEY_CHECKED, checked);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
