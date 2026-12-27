package com.vitalflow.app.ui.history;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.databinding.FragmentGoalHistoryBinding;
import com.vitalflow.app.ui.lumen.GoalBarsView;
import com.vitalflow.app.ui.lumen.Motion;
import com.vitalflow.app.utils.DateKeys;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A Steps or Sleep history page (docs/design/lumen-v5-steps-sleep-cycle.html), opened from Home's
 * row: a week or month of days against the goal, earlier periods by the arrows, the average, three
 * figures and the goal. Subclasses say what a day's value is and how it reads.
 */
public abstract class GoalHistoryFragment extends Fragment {

    private static final String STATE_KIND = "kind", STATE_OFFSET = "offset";

    /** What the page shows: one day by hour (Steps only), a week or a month. */
    protected enum View3 { DAY, WEEK, MONTH }

    @Nullable protected FragmentGoalHistoryBinding binding;
    private GoalHistoryViewModel viewModel;
    protected View3 kind = View3.WEEK;
    /** 0 = the period holding today; -1 the one before, and so on. */
    protected int offset;
    private List<DailyHealth> days = new ArrayList<>();

    // --- What a subclass provides ---

    @StringRes protected abstract int title();

    @DrawableRes protected abstract int hero();

    @ColorRes protected abstract int hue();

    @ColorRes protected abstract int wash();

    /** A day's value: steps, or minutes of sleep (0 when nothing logged). */
    protected abstract int valueOf(DailyHealth day);

    /** The goal in the same unit as {@link #valueOf}. */
    protected abstract int goal();

    /** A value as written ("7,180", "7h 05m"). */
    protected abstract String format(int value);

    /** The goal as written beside its line ("9k", "7.5h"). */
    protected abstract String goalShort();

    /** The line under the big number for this period. */
    protected abstract String subline(GoalHistory.Summary s, HistoryPeriod period, LocalDate today);

    /** What tapping a day shows, and what a screen reader says for it. */
    protected abstract String dayDetail(GoalHistory.Point p, @Nullable DailyHealth day);

    /** The middle figure (Steps: the total; Sleep: nights logged). */
    protected abstract String[] middleStat(GoalHistory.Summary s, HistoryPeriod period);

    /** The goal row's title and value, and what Change does. */
    protected abstract void bindGoalRow(FragmentGoalHistoryBinding b);

    /** Whether today is still adding up (steps); last night's sleep is already over. */
    protected boolean todayGoing() {
        return true;
    }

    /** Steps adds a Day view; Sleep has none. */
    protected boolean hasDayView() {
        return false;
    }

    /** Shows one day by hour (Steps). */
    protected void showDay(LocalDate day, @Nullable DailyHealth row) {
    }

    /** Called after every refresh, for a subclass's own parts (Sleep's button and reminder). */
    protected void onShown(LocalDate today, @Nullable DailyHealth todayRow) {
    }

    // --- Page ---

    @Override
    public void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        Motion.drillDown(this);
        if (state != null) {
            kind = View3.values()[state.getInt(STATE_KIND, View3.WEEK.ordinal())];
            offset = state.getInt(STATE_OFFSET, 0);
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt(STATE_KIND, kind.ordinal());
        out.putInt(STATE_OFFSET, offset);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        binding = FragmentGoalHistoryBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        FragmentGoalHistoryBinding b = binding;
        if (b == null) return;
        viewModel = new ViewModelProvider(this).get(GoalHistoryViewModel.class);
        fitSystemBars(b);
        b.tvHistoryTitle.setText(title());
        b.imgHistoryHero.setImageResource(hero());
        b.btnHistoryBack.setOnClickListener(v -> requireActivity().getOnBackPressedDispatcher().onBackPressed());
        b.chartHistory.setColors(hue(), wash());
        androidx.core.widget.TextViewCompat.setCompoundDrawableTintList(b.keyHistoryMet, ColorStateList.valueOf(color(hue())));
        androidx.core.widget.TextViewCompat.setCompoundDrawableTintList(b.keyHistoryBelow, ColorStateList.valueOf(color(wash())));
        b.imgHistoryGoal.setBackgroundTintList(ColorStateList.valueOf(color(wash())));
        b.imgHistoryGoal.setImageTintList(ColorStateList.valueOf(color(hue())));
        b.btnHistoryDay.setVisibility(hasDayView() ? View.VISIBLE : View.GONE);
        if (!hasDayView() && kind == View3.DAY) kind = View3.WEEK;
        b.historyKindGroup.check(switch (kind) {
            case DAY -> R.id.btnHistoryDay;
            case WEEK -> R.id.btnHistoryWeek;
            case MONTH -> R.id.btnHistoryMonth;
        });
        b.historyKindGroup.addOnButtonCheckedListener((group, id, checked) -> {
            if (!checked) return;
            kind = id == R.id.btnHistoryDay ? View3.DAY : id == R.id.btnHistoryMonth ? View3.MONTH : View3.WEEK;
            offset = 0;
            if (b != null) Motion.swap(b.historyContent);
            refresh();
        });
        b.btnHistoryEarlier.setOnClickListener(v -> {
            offset--;
            refresh();
        });
        b.btnHistoryLater.setOnClickListener(v -> {
            if (offset < 0) offset++;
            refresh();
        });
        bindGoalRow(b);
        viewModel.days().observe(getViewLifecycleOwner(), list -> {
            days = list != null ? list : new ArrayList<>();
            show();
        });
        refresh();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }

    /** Asks for the days the page needs; {@link #show} runs when they arrive. */
    protected void refresh() {
        if (binding == null) return;
        LocalDate today = LocalDate.now();
        if (kind == View3.DAY) {
            LocalDate day = today.plusDays(Math.min(0, offset));
            viewModel.show(day, day);
        } else {
            HistoryPeriod period = period(today);
            viewModel.show(period.previous().start(), period.end());
        }
        show();
    }

    private HistoryPeriod period(LocalDate today) {
        return HistoryPeriod.of(kind == View3.MONTH ? HistoryPeriod.Kind.MONTH : HistoryPeriod.Kind.WEEK, today, offset);
    }

    @Nullable
    protected DailyHealth row(LocalDate date) {
        String key = date.toString();
        for (DailyHealth d : days) if (key.equals(d.getDate())) return d;
        return null;
    }

    private void show() {
        FragmentGoalHistoryBinding b = binding;
        if (b == null) return;
        LocalDate today = LocalDate.now();
        b.btnHistoryLater.setEnabled(offset < 0);
        b.btnHistoryLater.setAlpha(offset < 0 ? 1f : 0.4f);
        b.tvHistorySelected.setVisibility(View.GONE);
        if (kind == View3.DAY) {
            LocalDate day = today.plusDays(Math.min(0, offset));
            b.tvHistoryPeriod.setText(day.equals(today) ? getString(R.string.steps_today_total)
                    : day.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())));
            b.historyStats.setVisibility(View.GONE);
            b.keyHistory.setVisibility(View.GONE);
            showDay(day, row(day));
            onShown(today, row(today));
            return;
        }
        b.historyStats.setVisibility(View.VISIBLE);
        b.keyHistory.setVisibility(View.VISIBLE);
        b.chartHistory.setVisibility(View.VISIBLE);
        b.tvHistoryHourlyHint.setVisibility(View.GONE);

        HistoryPeriod period = period(today);
        Map<LocalDate, Integer> values = new HashMap<>();
        for (DailyHealth d : days) {
            LocalDate date = DateKeys.parseDay(d.getDate());
            if (date != null) values.put(date, valueOf(d));
        }
        GoalHistory.Summary s = GoalHistory.summary(period, values, goal(), today, todayGoing());
        GoalHistory.Summary before = GoalHistory.summary(period.previous(), values, goal(), today, todayGoing());

        b.tvHistoryPeriod.setText(periodText(period));
        GoalHistory.Point todayPoint = null;
        for (GoalHistory.Point p : s.points()) if (p.ongoing() && p.logged()) todayPoint = p;
        if (s.daysLogged() > 0) {
            b.tvHistoryBig.setText(format(s.average()));
            b.tvHistorySub.setText(subline(s, period, today));
        } else if (todayPoint != null) {
            // Only today so far, still going.
            b.tvHistoryBig.setText(format(todayPoint.value()));
            b.tvHistorySub.setText(getString(R.string.history_today_so_far, format(goal())));
        } else {
            b.tvHistoryBig.setText(R.string.history_none);
            b.tvHistorySub.setText(R.string.history_nothing_logged);
        }

        List<GoalBarsView.Bar> bars = new ArrayList<>();
        String[] labels = new String[s.points().size()];
        DateTimeFormatter weekday = DateTimeFormatter.ofPattern("EEE", Locale.getDefault());
        for (int i = 0; i < s.points().size(); i++) {
            GoalHistory.Point p = s.points().get(i);
            bars.add(new GoalBarsView.Bar(p.value(), p.logged(), p.met(), p.ongoing()));
            if (kind == View3.WEEK) {
                labels[i] = p.today() ? getString(R.string.history_today_short) : p.date().format(weekday);
            } else {
                int dayOfMonth = p.date().getDayOfMonth();
                labels[i] = dayOfMonth == 1 || dayOfMonth % 7 == 1 && dayOfMonth < 29 || p.today()
                        || dayOfMonth == p.date().lengthOfMonth() && dayOfMonth - 29 >= 1 ? String.valueOf(dayOfMonth) : "";
            }
        }
        List<GoalHistory.Point> points = s.points();
        b.chartHistory.setSpoken(i -> dayDetail(points.get(i), row(points.get(i).date())));
        b.chartHistory.setOnBarSelected(i -> {
            if (binding == null) return;
            binding.tvHistorySelected.setText(dayDetail(points.get(i), row(points.get(i).date())));
            binding.tvHistorySelected.setVisibility(View.VISIBLE);
        });
        b.chartHistory.setData(bars, labels, goal(), goalShort(), -1);

        // Best day, the middle figure, and the change (a month shows its best run instead).
        if (s.best() != null) {
            b.tvStat1.setText(format(s.best().value()));
            String when = kind == View3.WEEK ? s.best().date().format(weekday)
                    : s.best().date().format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()));
            b.tvStat1Label.setText(getString(R.string.history_best_on, when));
        } else {
            b.tvStat1.setText(R.string.history_none);
            b.tvStat1Label.setText(getString(R.string.history_best_on, getString(R.string.history_none)));
        }
        String[] middle = middleStat(s, period);
        b.tvStat2.setText(middle[0]);
        b.tvStat2Label.setText(middle[1]);
        if (kind == View3.WEEK) {
            Integer change = GoalHistory.change(s.average(), before.average());
            b.tvStat3.setText(change == null ? getString(R.string.history_none)
                    : change >= 0 ? getString(R.string.history_change_up, change)
                    : getString(R.string.history_change_down, change));
            b.tvStat3Label.setText(R.string.history_vs_last_week);
        } else {
            b.tvStat3.setText(s.bestStreak() == 0 ? getString(R.string.history_none)
                    : getResources().getQuantityString(R.plurals.history_days, s.bestStreak(), s.bestStreak()));
            b.tvStat3Label.setText(R.string.history_best_streak);
        }
        onShown(today, row(today));
    }

    private String periodText(HistoryPeriod p) {
        if (p.kind() == HistoryPeriod.Kind.MONTH) {
            return p.start().format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()));
        }
        DateTimeFormatter dayMonth = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault());
        return getString(R.string.history_period_range, p.start().format(dayMonth), p.end().format(dayMonth));
    }

    protected int color(@ColorRes int res) {
        return ContextCompat.getColor(requireContext(), res);
    }

    /** The header sits below the status bar; the page ends above the gesture bar. */
    private void fitSystemBars(FragmentGoalHistoryBinding b) {
        View content = b.historyContent;
        int top = content.getPaddingTop(), bottom = content.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(b.getRoot(), (v, insets) -> {
            content.setPadding(content.getPaddingLeft(), top + insets.getInsets(WindowInsetsCompat.Type.statusBars()).top,
                    content.getPaddingRight(), bottom + insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom);
            return insets;
        });
    }
}
