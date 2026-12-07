package com.vitalflow.app.ui.home;

import android.content.Intent;
import android.speech.RecognizerIntent;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.R;
import com.vitalflow.app.ai.safety.AiException;
import com.vitalflow.app.data.entity.FoodLog;
import com.vitalflow.app.data.repository.GeminiRepository;
import com.vitalflow.app.databinding.FragmentHomeBinding;
import com.vitalflow.app.privacy.AiConsent;
import com.vitalflow.app.ui.privacy.AiConsentSheet;
import com.vitalflow.app.ui.safety.EmergencySheet;
import com.vitalflow.app.utils.DateKeys;
import com.vitalflow.app.utils.UiUtils;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import io.reactivex.rxjava3.schedulers.Schedulers;

/** Voice logging: speak, the AI works out what to log, and the person confirms each item. */
final class VoiceLogSection extends HomeSection {

    VoiceLogSection(HomeFragment host, FragmentHomeBinding binding) {
        super(host, binding);
        binding.btnVoiceLog.setOnClickListener(v -> listen());
        // A confirmation left open when the phone was turned still saves its answer.
        VoiceLogConfirmSheet.listen(getChildFragmentManager(), getViewLifecycleOwner(), this::log);
    }

    private void listen() {
        // The spoken text goes to Gemini: ask first.
        if (!AiConsent.isAllowed(requireContext())) {
            AiConsentSheet.ask(getChildFragmentManager(), getViewLifecycleOwner(), allowed -> {
                if (allowed) listen();
            });
            return;
        }
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, requireContext().getString(R.string.home_voice_prompt));
        host.recognizeSpeech(intent);
    }

    /** What the person said, from the speech recogniser. */
    void heard(String spokenText) {
        host.showLoading();
        viewModel.getGeminiRepository().analyzeVoiceCommand(spokenText, host.medications(),
                new GeminiRepository.VoiceCommandCallback() {
                    @Override
                    public void onSuccess(List<GeminiRepository.VoiceAction> actions) {
                        host.dismissLoading();
                        if (binding == null || !isAdded()) return;
                        if (actions.isEmpty()) {
                            Toast.makeText(getContext(), R.string.home_voice_nothing, Toast.LENGTH_SHORT).show();
                            return;
                        }
                        // Nothing is saved until the person confirms (docs/AI_SAFETY.md §4).
                        VoiceLogConfirmSheet.ask(getChildFragmentManager(), getViewLifecycleOwner(), spokenText,
                                actions, VoiceLogSection.this::log);
                    }

                    @Override
                    public void onError(Throwable t) {
                        host.dismissLoading();
                        if (binding == null || !isAdded()) return;
                        if (t instanceof AiException && ((AiException) t).emergency != null) {
                            EmergencySheet.show(getChildFragmentManager(), ((AiException) t).emergency);
                        } else {
                            Toast.makeText(getContext(), AiException.messageFor(t), Toast.LENGTH_LONG).show();
                        }
                    }
                });
    }

    /** Saves the items the person confirmed. */
    private void log(List<GeminiRepository.VoiceAction> chosen) {
        if (binding == null) return;
        List<String> logged = new ArrayList<>();
        for (GeminiRepository.VoiceAction a : chosen) {
            switch (a.action) {
                case "WATER":
                    host.hydration().addWater(a.amount_ml);
                    logged.add(requireContext().getString(R.string.home_voice_water, a.amount_ml));
                    break;
                case "FOOD":
                    viewModel.insertFoodLog(new FoodLog(host.todayKey(), DateKeys.clock(LocalTime.now()),
                            a.food_name, a.calories, a.macros));
                    logged.add(a.food_name);
                    break;
                case "MEDICATION":
                    disposables.add(viewModel.markMedicationTaken(a.med_id)
                            .subscribeOn(Schedulers.io())
                            .subscribe(() -> { }, e -> AppLog.error("VoiceLogSection", "Couldn't mark the dose taken", e)));
                    logged.add(a.med_name);
                    break;
                default:
                    break;
            }
        }
        if (logged.isEmpty()) return;
        UiUtils.showCustomSnackbar(binding.getRoot(), requireContext(),
                requireContext().getString(R.string.home_voice_logged, String.join(", ", logged)),
                ContextCompat.getColor(requireContext(), R.color.primary),
                ContextCompat.getColor(requireContext(), R.color.text_on_primary_soft),
                R.drawable.ic_check_circle, null, null);
        host.celebrate();
    }
}
