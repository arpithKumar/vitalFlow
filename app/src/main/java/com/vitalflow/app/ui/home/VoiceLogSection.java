package com.vitalflow.app.ui.home;

import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.core.view.ViewCompat;
import java.util.Set;
import java.util.Locale;
import java.util.HashSet;
import java.util.Date;
import java.time.LocalDate;
import java.text.SimpleDateFormat;
import com.vitalflow.app.utils.MedSchedule;
import com.vitalflow.app.ui.vitals.VitalType;
import com.vitalflow.app.data.entity.Vital;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.MainActivity;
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
        // The first tap shows what can be said; a long press shows it again.
        binding.btnVoiceLog.setOnClickListener(v -> {
            if (VoiceHelpSheet.firstTime(requireContext())) showHelp();
            else listen();
        });
        binding.btnVoiceLog.setOnLongClickListener(v -> {
            showHelp();
            return true;
        });
        ViewCompat.replaceAccessibilityAction(binding.btnVoiceLog,
                AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_LONG_CLICK,
                requireContext().getString(R.string.voice_help_see_examples), null);
        VoiceHelpSheet.listen(getChildFragmentManager(), getViewLifecycleOwner(), this::listen);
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

    private void showHelp() {
        VoiceHelpSheet.showBeforeListening(getChildFragmentManager(), getViewLifecycleOwner(), this::listen);
    }

    /** What the person said, from the speech recogniser. */
    void heard(String spokenText) {
        host.showLoading();
        com.vitalflow.app.data.account.FocusChoice focus = com.vitalflow.app.data.account.FocusAreas.read(requireContext());
        // With Medicines off, no medicine names go to the AI.
        List<Medication> meds = host.medications() != null && focus.has(com.vitalflow.app.data.account.FocusChoice.MEDICINES)
                ? host.medications() : new ArrayList<>();
        viewModel.getGeminiRepository().analyzeVoiceCommand(spokenText, meds, dueNow(meds, LocalDate.now()),
                new GeminiRepository.VoiceCommandCallback() {
                    @Override
                    public void onSuccess(List<GeminiRepository.VoiceAction> actions) {
                        host.dismissLoading();
                        if (binding == null || !isAdded()) return;
                        VoiceItems items = VoiceItems.of(actions, spokenText, focus);
                        if (items.toLog.isEmpty() && items.question == null && !items.turnedOff.isEmpty()) {
                            // "My period started" with Cycle off: say so, and offer Focus areas.
                            List<String> names = new ArrayList<>();
                            for (String area : items.turnedOff) {
                                com.vitalflow.app.ui.focus.FocusLook look = com.vitalflow.app.ui.focus.FocusLook.of(area);
                                if (look != null) names.add(requireContext().getString(look.label));
                            }
                            UiUtils.showCustomSnackbar(binding.getRoot(), requireContext(),
                                    requireContext().getString(R.string.home_voice_area_off,
                                            android.icu.text.ListFormatter.getInstance().format(names)),
                                    ContextCompat.getColor(requireContext(), R.color.lumen_ink),
                                    ContextCompat.getColor(requireContext(), R.color.lumen_signal),
                                    R.drawable.ic_tb_target, null,
                                    requireContext().getString(R.string.home_voice_area_off_action),
                                    v -> androidx.navigation.fragment.NavHostFragment.findNavController(host)
                                            .navigate(R.id.focusAreasFragment));
                            return;
                        }
                        if (items.toLog.isEmpty() && items.question == null) {
                            UiUtils.showCustomSnackbar(binding.getRoot(), requireContext(),
                                    requireContext().getString(R.string.home_voice_nothing),
                                    ContextCompat.getColor(requireContext(), R.color.lumen_ink),
                                    ContextCompat.getColor(requireContext(), R.color.lumen_signal),
                                    R.drawable.ic_tb_help_circle, null,
                                    requireContext().getString(R.string.voice_help_see_examples), v -> showHelp());
                            return;
                        }
                        // A question goes to the chat, which answers from the person's logs.
                        if (items.question != null && host.requireActivity() instanceof MainActivity main) {
                            main.askAssistant(items.question);
                        }
                        // Nothing is saved until the person confirms (docs/AI_SAFETY.md §4).
                        if (!items.toLog.isEmpty()) {
                            VoiceLogConfirmSheet.ask(getChildFragmentManager(), getViewLifecycleOwner(), spokenText,
                                    items.toLog, VoiceLogSection.this::log);
                        }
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

    /** Medicines with a dose still to take today ("I took my medicines" means these). */
    static Set<String> dueNow(List<Medication> meds, LocalDate today) {
        Set<String> due = new HashSet<>();
        for (Medication m : meds) {
            if (m.getFrequencyPerDay() > 0 && MedSchedule.isScheduledOn(m, today)
                    && NextDose.takenOn(m, today) < m.getFrequencyPerDay()) {
                due.add(m.getId());
            }
        }
        return due;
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
                case "MOOD": {
                    DailyHealth day = host.today();
                    if (day != null) {
                        day.setMoodRating(a.mood);
                        host.write(viewModel.setMood(day.getDate(), a.mood, day.getWaterGoalMl()));
                        logged.add(requireContext().getString(R.string.home_voice_mood));
                    }
                    break;
                }
                case "VITAL": {
                    VitalType t = VoiceItems.type(a);
                    if (t == null || a.reading1 == null) break;
                    String date = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(new Date());
                    viewModel.addVital(new Vital(t.stored, a.reading1, a.reading2, t.unit, date,
                            System.currentTimeMillis(), null, null));
                    logged.add(requireContext().getString(t.label));
                    break;
                }
                case "PERIOD":
                    viewModel.logPeriodStarted(host.todayKey());
                    logged.add(requireContext().getString(R.string.home_voice_period));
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
