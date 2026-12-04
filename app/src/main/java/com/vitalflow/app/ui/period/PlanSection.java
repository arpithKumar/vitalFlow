package com.vitalflow.app.ui.period;

import android.content.Context;

import com.vitalflow.app.R;
import com.vitalflow.app.ai.safety.AiException;
import com.vitalflow.app.data.entity.HealthPlan;
import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.data.repository.GeminiRepository;
import com.vitalflow.app.databinding.FragmentPeriodBinding;
import com.vitalflow.app.privacy.AiNotAllowedException;
import com.vitalflow.app.ui.chatbot.GeminiKeyBottomSheet;
import com.vitalflow.app.ui.privacy.AiConsentSheet;
import com.vitalflow.app.utils.DateKeys;

import java.util.ArrayList;
import java.util.List;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;

/** The AI wellness plan for today's cycle day, kept for the day (see {@link CyclePlanCache}). */
final class PlanSection extends CycleSection {

    private final PeriodViewModel viewModel;

    PlanSection(PeriodFragment host, FragmentPeriodBinding binding, PeriodViewModel viewModel) {
        super(host, binding);
        this.viewModel = viewModel;
    }

    @Override
    void show(CyclePrediction p) {
        List<PeriodLog> logs = new ArrayList<>(p.logsByDate.values());
        logs.sort((a, b) -> b.date.compareTo(a.date)); // newest first, as the plan expects
        ask(logs, p.cycleDay != null ? p.cycleDay : 1);
    }

    private void ask(List<PeriodLog> logs, int cycleDay) {
        if (binding == null) return;
        // Today's plan for these logs is kept, so opening the tab doesn't ask Gemini again.
        String signature = CyclePlanCache.signature(DateKeys.today(), logs);
        Context app = requireContext().getApplicationContext();
        HealthPlan cached = CyclePlanCache.get(app, signature);
        if (cached != null) {
            showPlan(cached);
            return;
        }
        binding.tvAiText.setText("Analyzing cycle, diet & sleep... ✨");
        binding.tvAiText.setOnClickListener(null);

        List<PeriodLog> recent = new ArrayList<>(logs.subList(0, Math.min(5, logs.size())));
        String today = DateKeys.today();
        GeminiRepository.HealthPlanCallback callback = new GeminiRepository.HealthPlanCallback() {
            @Override
            public void onSuccess(HealthPlan plan) {
                CyclePlanCache.put(app, signature, plan);
                showPlan(plan);
            }

            @Override
            public void onError(Throwable t) {
                showError(t, logs, cycleDay);
            }
        };
        GeminiRepository gemini = viewModel.getGeminiRepository();
        host.disposables().add(Single.zip(viewModel.getFoodLogsSync(today), viewModel.getDailyHealthListSync(today),
                        viewModel.getAllMedicationsSync(), PlanContext::new)
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(c -> gemini.getDailyHealthPlan(recent, cycleDay, c.food(), c.meds(),
                                c.days().isEmpty() ? "Unknown" : c.days().get(0).getSleepDuration(), callback),
                        e -> gemini.getDailyHealthPlan(recent, cycleDay, new ArrayList<>(), new ArrayList<>(), "Unknown", callback)));
    }

    private record PlanContext(List<com.vitalflow.app.data.entity.FoodLog> food,
                               List<com.vitalflow.app.data.entity.DailyHealth> days,
                               List<com.vitalflow.app.data.entity.Medication> meds) {
    }

    /** The plan's summary; tapping it opens the full plan. */
    private void showPlan(HealthPlan plan) {
        if (binding == null) return;
        binding.tvAiText.setText(plan.daySummary + " \n(Tap for full plan 🧘‍♀️)");
        binding.tvAiText.setOnClickListener(v -> {
            HealthPlanBottomSheet sheet = new HealthPlanBottomSheet();
            sheet.setHealthPlan(plan);
            sheet.show(host.getParentFragmentManager(), "HealthPlan");
        });
    }

    private void showError(Throwable t, List<PeriodLog> logs, int cycleDay) {
        if (binding == null) return; // the screen closed while the plan was being made
        if (t instanceof AiNotAllowedException) {
            binding.tvAiText.setText(R.string.ai_off_tap_to_turn_on);
            binding.tvAiText.setOnClickListener(v -> AiConsentSheet.ensure(host.getChildFragmentManager(),
                    host.getViewLifecycleOwner(), requireContext(), () -> ask(logs, cycleDay)));
        } else if (t instanceof SecurityException) {
            binding.tvAiText.setText("Tap to activate AI Coach ✨");
            binding.tvAiText.setOnClickListener(v -> {
                GeminiKeyBottomSheet sheet = new GeminiKeyBottomSheet();
                sheet.setListener(() -> ask(logs, cycleDay));
                sheet.show(host.getParentFragmentManager(), "GeminiKey");
            });
        } else {
            binding.tvAiText.setText(AiException.messageFor(t));
            binding.tvAiText.setOnClickListener(null);
        }
    }
}
