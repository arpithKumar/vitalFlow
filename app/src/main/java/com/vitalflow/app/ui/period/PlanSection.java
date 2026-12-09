package com.vitalflow.app.ui.period;

import android.content.Context;

import androidx.annotation.Nullable;

import com.vitalflow.app.R;
import com.vitalflow.app.ai.safety.AiException;
import com.vitalflow.app.data.entity.FoodLog;
import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.entity.HealthPlan;
import com.vitalflow.app.data.entity.Medication;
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

/**
 * The AI coach line. Tapping it opens today's plan for the cycle day; the plan is made (by Gemini)
 * only on that tap and kept for the day (see {@link CyclePlanCache}), so just opening the tab never
 * uses the AI.
 */
final class PlanSection extends CycleSection {

    private static final String PLAN_SHEET = "HealthPlan";

    private final PeriodViewModel viewModel;
    private List<PeriodLog> logs = new ArrayList<>();
    @Nullable private CyclePrediction prediction;
    private boolean making;

    PlanSection(PeriodFragment host, FragmentPeriodBinding binding, PeriodViewModel viewModel) {
        super(host, binding);
        this.viewModel = viewModel;
        binding.cardCoach.setOnClickListener(v -> open());
    }

    @Override
    void show(CyclePrediction p) {
        prediction = p;
        logs = new ArrayList<>(p.logsByDate.values());
        logs.sort((a, b) -> b.date.compareTo(a.date)); // newest first, as the plan expects
    }

    /** Today's plan: the kept one, or a new one. */
    private void open() {
        if (binding == null || making) return;
        String signature = CyclePlanCache.signature(DateKeys.today(), logs);
        Context app = requireContext().getApplicationContext();
        HealthPlan cached = CyclePlanCache.get(app, signature);
        if (cached != null) {
            showSheet(cached);
            return;
        }
        making = true;
        binding.tvAiText.setText(R.string.cycle_coach_making);
        int cycleDay = cycleDay();
        List<PeriodLog> recent = new ArrayList<>(logs.subList(0, Math.min(5, logs.size())));
        String today = DateKeys.today();
        GeminiRepository.HealthPlanCallback callback = new GeminiRepository.HealthPlanCallback() {
            @Override
            public void onSuccess(HealthPlan plan) {
                CyclePlanCache.put(app, signature, plan);
                making = false;
                if (binding == null) return; // the screen closed while the plan was being made
                binding.tvAiText.setText(R.string.cycle_coach_prompt);
                showSheet(plan);
            }

            @Override
            public void onError(Throwable t) {
                making = false;
                showError(t);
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

    private record PlanContext(List<FoodLog> food, List<DailyHealth> days, List<Medication> meds) {
    }

    private int cycleDay() {
        return prediction != null && prediction.cycleDay != null ? prediction.cycleDay : 1;
    }

    private void showSheet(HealthPlan plan) {
        if (binding == null || host.getChildFragmentManager().isStateSaved()
                || host.getChildFragmentManager().findFragmentByTag(PLAN_SHEET) != null) return;
        String subtitle = null;
        if (prediction != null && prediction.cycleDay != null) {
            subtitle = requireContext().getString(R.string.plan_subtitle, prediction.cycleDay,
                    requireContext().getString(SummarySection.phaseName(prediction.phaseToday())));
        }
        HealthPlanBottomSheet.newInstance(plan, subtitle).show(host.getChildFragmentManager(), PLAN_SHEET);
    }

    private void showError(Throwable t) {
        if (binding == null) return; // the screen closed while the plan was being made
        if (t instanceof AiNotAllowedException) {
            binding.tvAiText.setText(R.string.cycle_coach_off);
            binding.cardCoach.setOnClickListener(v -> AiConsentSheet.ensure(host.getChildFragmentManager(),
                    host.getViewLifecycleOwner(), requireContext(), this::retry));
        } else if (t instanceof SecurityException) {
            binding.tvAiText.setText(R.string.cycle_coach_key);
            binding.cardCoach.setOnClickListener(v -> {
                GeminiKeyBottomSheet sheet = new GeminiKeyBottomSheet();
                sheet.setListener(this::retry);
                sheet.show(host.getParentFragmentManager(), "GeminiKey");
            });
        } else {
            // Say what went wrong; a tap tries again.
            binding.tvAiText.setText(AiException.messageFor(t));
            binding.cardCoach.setOnClickListener(v -> retry());
        }
    }

    private void retry() {
        if (binding == null) return;
        binding.tvAiText.setText(R.string.cycle_coach_prompt);
        binding.cardCoach.setOnClickListener(v -> open());
        open();
    }
}
