package com.vitalflow.app.ui.privacy;

import android.content.DialogInterface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.LifecycleOwner;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.vitalflow.app.utils.UiUtils;
import com.vitalflow.app.R;
import com.vitalflow.app.databinding.BottomSheetAiConsentBinding;
import com.vitalflow.app.privacy.AiConsent;

/**
 * "Use AI features?": asked before anything is sent to Gemini. The answer is saved in
 * {@link AiConsent} and reported to whoever asked through the fragment result API, so it survives
 * rotation.
 */
public class AiConsentSheet extends BottomSheetDialogFragment {

    private static final String TAG = "AiConsent";
    private static final String REQUEST = "ai_consent_result";
    private static final String KEY_ALLOWED = "allowed";

    private BottomSheetAiConsentBinding binding;
    private boolean answered;

    /**
     * Runs {@code onAllowed} now if AI is allowed; otherwise asks, and runs it after a yes.
     *
     * @param fragmentManager where the sheet is shown; its result goes to {@code owner}
     */
    public static void ensure(FragmentManager fragmentManager, LifecycleOwner owner, android.content.Context context,
                              Runnable onAllowed) {
        if (AiConsent.isAllowed(context)) {
            onAllowed.run();
            return;
        }
        ask(fragmentManager, owner, allowed -> {
            if (allowed) onAllowed.run();
        });
    }

    /** Shows the sheet (once) and reports the answer; "Not now" or dismissing reports false. */
    public static void ask(FragmentManager fragmentManager, LifecycleOwner owner, Answer answer) {
        if (fragmentManager.isStateSaved()) return;
        fragmentManager.setFragmentResultListener(REQUEST, owner,
                (key, result) -> answer.onAnswer(result.getBoolean(KEY_ALLOWED)));
        if (fragmentManager.findFragmentByTag(TAG) == null) {
            new AiConsentSheet().show(fragmentManager, TAG);
        }
    }

    /** Asks once, without a callback, if the user has not decided yet (after adding a key, on start). */
    public static void askIfUndecided(FragmentManager fragmentManager, android.content.Context context) {
        if (AiConsent.get(context) != AiConsent.State.UNKNOWN || fragmentManager.isStateSaved()) return;
        if (fragmentManager.findFragmentByTag(TAG) == null) new AiConsentSheet().show(fragmentManager, TAG);
    }

    public interface Answer {
        void onAnswer(boolean allowed);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setStyle(STYLE_NORMAL, R.style.CustomBottomSheetDialogTheme);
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
        binding = BottomSheetAiConsentBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        // ✕ closes it, like Back, a swipe down or a tap outside.
        binding.btnCloseSheet.setOnClickListener(v -> dismiss());
        binding.btnAllowAi.setOnClickListener(v -> answer(true));
        binding.btnNotNow.setOnClickListener(v -> answer(false));
    }

    private void answer(boolean allowed) {
        answered = true;
        AiConsent.set(requireContext(), allowed ? AiConsent.State.ALLOWED : AiConsent.State.DECLINED);
        Bundle result = new Bundle();
        result.putBoolean(KEY_ALLOWED, allowed);
        getParentFragmentManager().setFragmentResult(REQUEST, result);
        dismiss();
    }

    @Override
    public void onCancel(@NonNull DialogInterface dialog) {
        super.onCancel(dialog);
        // Swiped away or Back: no decision. Nothing is sent, and the question can come back.
        if (!answered) {
            Bundle result = new Bundle();
            result.putBoolean(KEY_ALLOWED, false);
            getParentFragmentManager().setFragmentResult(REQUEST, result);
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
