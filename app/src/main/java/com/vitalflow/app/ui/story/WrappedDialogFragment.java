package com.vitalflow.app.ui.story;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.LinearInterpolator;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.DialogFragment;

import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.vitalflow.app.R;
import com.vitalflow.app.data.people.Person;
import com.vitalflow.app.data.repository.DailyHealthRepository;
import com.vitalflow.app.data.repository.GeminiRepository;
import com.vitalflow.app.databinding.FragmentWrappedBinding;
import com.vitalflow.app.ui.lumen.MotionImageView;
import com.vitalflow.app.utils.AppLog;

import java.text.NumberFormat;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

/**
 * The monthly recap (Lumen v5): last month's water, steps and a one-sentence summary from the AI,
 * as full-screen pages in each figure's color. Pages move on by themselves every few seconds;
 * tap right for the next, left for the one before. The icon moves gently (still when animations
 * are off), and the timer pauses while the recap isn't in view.
 */
@AndroidEntryPoint
public class WrappedDialogFragment extends DialogFragment {

    private static final long PAGE_MS = 5000;

    @Inject
    DailyHealthRepository days;
    @Inject
    com.vitalflow.app.data.fitness.FitnessRepository fitness;
    @Inject
    GeminiRepository geminiRepository;

    private final CompositeDisposable disposables = new CompositeDisposable();
    private FragmentWrappedBinding binding;
    private LinearProgressIndicator[] bars;

    /**
     * One page: colors, icon, the big figure and its words.
     */
    private record Page(@ColorRes int wash, @ColorRes int hue, @DrawableRes int icon,
                        String value, String title, String body, boolean ai) {
    }

    /**
     * Water and steps only when logged that month; the AI sentence always comes last.
     */
    private final java.util.List<Page> pages = new java.util.ArrayList<>();
    private int current = 0;
    private String month = "";
    @Nullable
    private ObjectAnimator timer;
    @Nullable
    private ObjectAnimator iconMotion;
    private boolean ready;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setStyle(STYLE_NO_FRAME, android.R.style.Theme_DeviceDefault_NoActionBar);
    }

    @Override
    public void onStart() {
        super.onStart();
        Dialog dialog = getDialog();
        Window window = dialog != null ? dialog.getWindow() : null;
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            WindowCompat.setDecorFitsSystemWindows(window, false);
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentWrappedBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        bars = new LinearProgressIndicator[]{binding.progress1, binding.progress2, binding.progress3, binding.progress4};
        binding.btnClose.setOnClickListener(v -> dismiss());
        int basePadding = binding.recapTop.getPaddingTop();
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            int top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
            binding.recapTop.setPadding(binding.recapTop.getPaddingLeft(), basePadding + top,
                    binding.recapTop.getPaddingRight(), binding.recapTop.getPaddingBottom());
            return insets;
        });
        binding.tapZoneLeft.setOnClickListener(v -> {
            if (ready && current > 0) show(current - 1);
        });
        binding.tapZoneRight.setOnClickListener(v -> next());
        binding.recapPage.setOnClickListener(v -> next());
        load();
    }

    @Override
    public void onResume() {
        super.onResume();
        // Back in view: the page starts its time again.
        if (ready && binding != null) show(current);
    }

    @Override
    public void onPause() {
        super.onPause();
        // Off-screen: hold the page where it is.
        stopTimer();
        stopIcon();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        stopTimer();
        stopIcon();
        disposables.clear();
        binding = null;
    }

    // --- Data ---

    private void load() {
        YearMonth last = YearMonth.now().minusMonths(1);
        month = last.format(DateTimeFormatter.ofPattern("MMMM", Locale.getDefault()));
        // Your workouts too, while Fitness is one of your focus areas (the recap is yours only).
        boolean withFitness = com.vitalflow.app.data.account.FocusAreas.read(requireContext())
                .has(com.vitalflow.app.data.account.FocusChoice.FITNESS);
        io.reactivex.rxjava3.core.Single<java.util.List<com.vitalflow.app.data.fitness.Workout>> workouts = withFitness
                ? fitness.workoutsOf(Person.YOU) : io.reactivex.rxjava3.core.Single.just(new java.util.ArrayList<>());
        disposables.add(io.reactivex.rxjava3.core.Single.zip(days.monthOf(Person.YOU, last.toString()), workouts,
                        (list, all) -> new Object[]{RecapFigures.of(list),
                                com.vitalflow.app.data.fitness.MonthTraining.of(all, last, java.time.ZoneId.systemDefault())})
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(both -> {
                    if (binding == null) return;
                    RecapFigures figures = (RecapFigures) both[0];
                    com.vitalflow.app.data.fitness.MonthTraining training = (com.vitalflow.app.data.fitness.MonthTraining) both[1];
                    if (!figures.hasData() && !training.any()) showNothing();
                    else build(figures, training);
                }, e -> AppLog.error("Wrapped", "Month summary not loaded", e)));
    }

    private void build(RecapFigures f, com.vitalflow.app.data.fitness.MonthTraining training) {
        Context c = requireContext();
        Locale locale = Locale.getDefault();
        NumberFormat number = NumberFormat.getIntegerInstance(locale);
        pages.clear();
        if (f.waterDays() > 0)
            pages.add(new Page(R.color.lumen_wash_blue, R.color.lumen_hue_blue, R.drawable.ic_tb_droplet,
                    c.getString(R.string.recap_litres, RecapFigures.litres(f.waterMl(), locale)),
                    c.getString(R.string.recap_water_title),
                    c.getString(R.string.recap_water_body, RecapFigures.litres(f.waterPerDayMl(), locale)), false));
        if (f.stepDays() > 0 && com.vitalflow.app.data.account.FocusAreas.read(c)
                .has(com.vitalflow.app.data.account.FocusChoice.STEPS))
            pages.add(new Page(R.color.lumen_wash_green, R.color.lumen_hue_green, R.drawable.ic_tb_walk,
                    number.format(f.steps()), c.getString(R.string.recap_steps_title),
                    c.getString(R.string.recap_steps_body, number.format(f.stepsPerDay())), false));
        if (training.any())
            pages.add(new Page(R.color.lumen_wash_green, R.color.lumen_hue_green, R.drawable.ic_tb_barbell,
                    number.format(training.workouts()),
                    c.getResources().getQuantityString(R.plurals.recap_workouts_title, training.workouts()),
                    c.getString(R.string.recap_workouts_body, com.vitalflow.app.ui.fitness.FitnessFormat.duration(c, training.minutes())), false));
        pages.add(new Page(R.color.lumen_wash_violet, R.color.lumen_hue_violet, R.drawable.ic_tb_sparkles,
                "", c.getString(R.string.recap_ai_title), c.getString(R.string.recap_ai_waiting), true));
        // One bar per page.
        for (int i = 0; i < bars.length; i++)
            bars[i].setVisibility(i < pages.size() ? View.VISIBLE : View.GONE);
        ready = true;
        show(0);
        askForSummary(f, training);
    }

    /**
     * The last page's sentence; the plain message if the AI is off or can't answer.
     */
    private void askForSummary(RecapFigures f, com.vitalflow.app.data.fitness.MonthTraining training) {
        // Only your focus areas go to the AI: steps only when Steps is one.
        boolean steps = com.vitalflow.app.data.account.FocusAreas.read(requireContext())
                .has(com.vitalflow.app.data.account.FocusChoice.STEPS);
        String stats = "Month: " + month + "." + (steps ? " Total steps: " + f.steps() + "." : "")
                + " Total water: " + f.waterMl() + " ml."
                + (training.any() ? " Workouts: " + training.workouts() + ", " + training.minutes() + " minutes in all." : "");
        geminiRepository.getDailyTip(stats, new GeminiRepository.GeminiCallback() {
            @Override
            public void onSuccess(String tip) {
                setSummary(tip, true);
            }

            @Override
            public void onError(Throwable t) {
                setSummary(null, false);
            }
        });
    }

    private void setSummary(@Nullable String text, boolean byAi) {
        if (getActivity() == null) return;
        requireActivity().runOnUiThread(() -> {
            if (binding == null || pages.isEmpty()) return;
            int last = pages.size() - 1;
            Page p = pages.get(last);
            pages.set(last, new Page(p.wash(), p.hue(), p.icon(), "", p.title(),
                    text != null ? text : getString(R.string.recap_ai_fallback), byAi));
            // Already on the last page: show it now.
            if (current == last) render(pages.get(last));
        });
    }

    // --- Pages ---

    private void next() {
        if (!ready) return;
        if (current < pages.size() - 1) show(current + 1);
        else dismiss();
    }

    private void show(int index) {
        current = index;
        for (int i = 0; i < pages.size(); i++) bars[i].setProgress(i < index ? 1000 : 0);
        render(pages.get(index));
        startTimer();
    }

    private void render(Page p) {
        Context c = requireContext();
        binding.getRoot().setBackgroundColor(ContextCompat.getColor(c, p.wash()));
        binding.imgStory.setImageResource(p.icon());
        binding.imgStory.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(c, p.hue())));
        binding.tvStoryMonth.setText(month);
        binding.tvStoryValue.setText(p.value());
        binding.tvStoryValue.setVisibility(p.value().isEmpty() ? View.GONE : View.VISIBLE);
        binding.tvStoryTitle.setText(p.title());
        binding.tvStoryBody.setText(p.body());
        binding.tvStoryNotice.setVisibility(p.ai() ? View.VISIBLE : View.GONE);
        binding.recapPage.setContentDescription(month + ". " + p.value() + " " + p.title() + ". " + p.body()
                + ". " + getString(R.string.recap_page, current + 1, pages.size()));
        animateIcon();
    }

    private void showNothing() {
        Context c = requireContext();
        binding.getRoot().setBackgroundColor(ContextCompat.getColor(c, R.color.lumen_wash_violet));
        binding.imgStory.setImageResource(R.drawable.ic_tb_calendar);
        binding.imgStory.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(c, R.color.lumen_hue_violet)));
        binding.tvStoryMonth.setText(month);
        binding.tvStoryValue.setVisibility(View.GONE);
        binding.tvStoryTitle.setText(R.string.recap_none_title);
        binding.tvStoryBody.setText(getString(R.string.recap_none_body, month));
        binding.layoutProgress.setVisibility(View.INVISIBLE);
    }

    /**
     * The page shows for a few seconds, then the next one. The timing is a plain countdown; the
     * bar only shows it (filled at once when the phone's animations are off).
     */
    private final Runnable advance = () -> {
        if (binding != null) next();
    };

    private void startTimer() {
        stopTimer();
        LinearProgressIndicator bar = bars[current];
        if (ValueAnimator.areAnimatorsEnabled()) {
            timer = ObjectAnimator.ofInt(bar, "progress", 0, 1000);
            timer.setDuration(PAGE_MS);
            timer.setInterpolator(new LinearInterpolator());
            timer.start();
        } else {
            bar.setProgress(1000);
        }
        binding.getRoot().postDelayed(advance, PAGE_MS);
    }

    private void stopTimer() {
        if (timer != null) timer.cancel();
        timer = null;
        if (binding != null) binding.getRoot().removeCallbacks(advance);
    }

    /**
     * A gentle bob of the page's icon; still when the system's animations are off.
     */
    private void animateIcon() {
        stopIcon();
        if (!ValueAnimator.areAnimatorsEnabled()) return;
        iconMotion = ObjectAnimator.ofFloat(binding.imgStory, MotionImageView.SHIFT_Y, 0f, -10f);
        iconMotion.setDuration(1400);
        iconMotion.setRepeatCount(ValueAnimator.INFINITE);
        iconMotion.setRepeatMode(ValueAnimator.REVERSE);
        iconMotion.setInterpolator(new AccelerateDecelerateInterpolator());
        iconMotion.start();
    }

    private void stopIcon() {
        if (iconMotion != null) iconMotion.cancel();
        iconMotion = null;
        if (binding != null) binding.imgStory.rest();
    }
}
