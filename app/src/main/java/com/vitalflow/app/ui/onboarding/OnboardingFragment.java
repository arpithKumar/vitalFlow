package com.vitalflow.app.ui.onboarding;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.os.Bundle;

import com.vitalflow.app.ui.lumen.MotionImageView;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateDecelerateInterpolator;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.vitalflow.app.R;
import com.vitalflow.app.ui.lumen.Motion;
import com.vitalflow.app.databinding.FragmentOnboardingBinding;
import android.widget.GridLayout;

import com.vitalflow.app.data.account.FocusAreas;
import com.vitalflow.app.data.account.FocusChoice;
import com.vitalflow.app.databinding.ItemFocusTileBinding;
import com.vitalflow.app.databinding.ItemOnboardingFocusBinding;
import com.vitalflow.app.databinding.ItemOnboardingGoalsBinding;
import com.vitalflow.app.ui.focus.FocusLook;
import com.vitalflow.app.ui.focus.FocusTiles;
import com.vitalflow.app.databinding.ItemOnboardingSlideBinding;
import com.vitalflow.app.ui.chatbot.GeminiKeyBottomSheet;
import com.vitalflow.app.ui.lumen.ChoiceChips;
import com.vitalflow.app.utils.SecurePrefsHelper;

import java.util.Locale;

/**
 * Onboarding (Lumen v5): four feature slides in their colours with a living icon, then focus areas
 * (what you want VitalFlow for), then the goals slide (name, daily water, sleep). Skip goes to focus areas, then the goals; Back goes to the previous slide; Get
 * started saves the goals and opens sign-in. Choices survive rotation.
 */
public class OnboardingFragment extends Fragment {

    private static final String STATE_NAME = "name";
    private static final String STATE_WATER = "water";
    private static final String STATE_WATER_OTHER = "water_other";
    private static final String STATE_SLEEP = "sleep";
    /** Water chip index meaning "Other" (after the quick choices). */
    private static final int OTHER = OnboardingGoals.WATER_CHOICES_ML.length;

    /** One feature slide: its colours, icon, words and motion. */
    private enum Slide {
        MEDS(R.drawable.bg_hero_waves_violet, R.color.lumen_wash_violet, R.color.lumen_hue_violet, R.drawable.ic_tb_pill,
                R.string.onboarding_meds_title, R.string.onboarding_meds_body),
        VITALS(R.drawable.bg_hero_waves_rose, R.color.lumen_wash_rose, R.color.lumen_hue_rose, R.drawable.ic_tb_heartbeat,
                R.string.onboarding_vitals_title, R.string.onboarding_vitals_body),
        CYCLE(R.drawable.bg_hero_waves_magenta, R.color.lumen_wash_magenta, R.color.lumen_hue_magenta, R.drawable.ic_tb_calendar,
                R.string.onboarding_cycle_title, R.string.onboarding_cycle_body),
        AI(R.drawable.bg_hero_waves_blue, R.color.lumen_wash_blue, R.color.lumen_hue_blue, R.drawable.ic_tb_sparkles,
                R.string.onboarding_ai_title, R.string.onboarding_ai_body);

        @DrawableRes final int waves, icon;
        @ColorRes final int wash, hue;
        @StringRes final int title, body;

        Slide(int waves, int wash, int hue, int icon, int title, int body) {
            this.waves = waves;
            this.wash = wash;
            this.hue = hue;
            this.icon = icon;
            this.title = title;
            this.body = body;
        }
    }

    /** Feature slides, then focus areas, then goals. */
    private static final int PAGES = Slide.values().length + 2;
    private static final int FOCUS_PAGE = Slide.values().length;
    private static final String STATE_FOCUS = "focus";

    private FragmentOnboardingBinding binding;
    /** The goals as chosen so far (kept here, not read back from the page). */
    @Nullable private String name;
    private int waterChoice = indexOf(OnboardingGoals.WATER_CHOICES_ML, OnboardingGoals.DEFAULT_WATER_ML);
    private String waterOther = "";
    private int sleepChoice = indexOf(OnboardingGoals.SLEEP_CHOICES_H, OnboardingGoals.DEFAULT_SLEEP_H);
    /** Focus areas picked so far; null until one is picked (Skip leaves everything on). */
    @Nullable private FocusChoice focus;
    /** The icon moving on the page in view; stopped when the page changes or the view goes. */
    @Nullable private ObjectAnimator motion;
    private int statusBarTop;

    @Nullable
    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Motion.fade(this);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentOnboardingBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (savedInstanceState != null) {
            name = savedInstanceState.getString(STATE_NAME);
            waterChoice = savedInstanceState.getInt(STATE_WATER, waterChoice);
            waterOther = savedInstanceState.getString(STATE_WATER_OTHER, "");
            sleepChoice = savedInstanceState.getInt(STATE_SLEEP, sleepChoice);
            String stored = savedInstanceState.getString(STATE_FOCUS);
            focus = stored == null ? null : FocusChoice.parse(stored);
        }

        // Pages start below the status bar; Skip sits under it; the bottom bar clears the navigation bar.
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            statusBarTop = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
            int bottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
            ((ViewGroup.MarginLayoutParams) binding.btnSkip.getLayoutParams()).topMargin =
                    statusBarTop + Math.round(8 * getResources().getDisplayMetrics().density);
            binding.btnSkip.requestLayout();
            binding.layoutBottom.setPadding(binding.layoutBottom.getPaddingLeft(), 0,
                    binding.layoutBottom.getPaddingRight(), Math.round(24 * getResources().getDisplayMetrics().density) + bottom);
            return insets;
        });

        binding.viewPager.setAdapter(new Pages());
        binding.pageIndicator.attachToPager(binding.viewPager);
        binding.viewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                showControls(position);
                // Only the page in view moves.
                binding.viewPager.post(() -> animateIcon(position));
            }
        });

        binding.btnNext.setOnClickListener(v -> {
            int current = binding.viewPager.getCurrentItem();
            if (current == FOCUS_PAGE && !pickedAny()) {
                showPickOne(true); // at least one area to continue
                return;
            }
            if (current < PAGES - 1) binding.viewPager.setCurrentItem(current + 1);
            else finish();
        });
        // Skip goes to the first question (focus areas); skipped there, everything stays on.
        binding.btnSkip.setOnClickListener(v -> binding.viewPager.setCurrentItem(
                binding.viewPager.getCurrentItem() < FOCUS_PAGE ? FOCUS_PAGE : PAGES - 1, true));

        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                int current = binding.viewPager.getCurrentItem();
                if (current > 0) {
                    binding.viewPager.setCurrentItem(current - 1);
                } else {
                    // First slide: Back leaves the app as usual.
                    setEnabled(false);
                    requireActivity().getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_NAME, name);
        outState.putInt(STATE_WATER, waterChoice);
        outState.putString(STATE_WATER_OTHER, waterOther);
        outState.putInt(STATE_SLEEP, sleepChoice);
        if (focus != null) outState.putString(STATE_FOCUS, focus.stored());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        stopMotion();
        binding = null;
    }

    private void showControls(int position) {
        boolean last = position == PAGES - 1;
        binding.btnSkip.setVisibility(last ? View.INVISIBLE : View.VISIBLE);
        binding.btnNext.setText(last ? R.string.onboarding_start : R.string.onboarding_next);
        if (last) binding.btnNext.setIconResource(R.drawable.ic_tb_check);
        else binding.btnNext.setIconResource(R.drawable.ic_tb_arrow_right);
        binding.pageIndicator.setContentDescription(getString(R.string.onboarding_page, position + 1, PAGES));
    }

    // --- Living icons: a gentle, looping motion on the page in view ---

    private void animateIcon(int position) {
        stopMotion();
        if (binding == null || position >= Slide.values().length || !ValueAnimator.areAnimatorsEnabled()) return;
        RecyclerView pages = (RecyclerView) binding.viewPager.getChildAt(0);
        RecyclerView.ViewHolder holder = pages.findViewHolderForAdapterPosition(position);
        if (!(holder instanceof SlideHolder)) return;
        MotionImageView icon = ((SlideHolder) holder).b.imgSlide;
        motion = switch (Slide.values()[position]) {
            case MEDS -> ObjectAnimator.ofFloat(icon, MotionImageView.ROTATION, -10f, 10f);       // the pill sways
            case VITALS -> ObjectAnimator.ofFloat(icon, MotionImageView.SCALE, 1f, 1.12f);      // a heartbeat
            case CYCLE -> ObjectAnimator.ofFloat(icon, MotionImageView.SHIFT_Y, 0f, -8f);   // the calendar bobs
            case AI -> ObjectAnimator.ofFloat(icon, MotionImageView.FADE, 1f, 0.45f);            // sparkles twinkle
        };
        motion.setDuration(Slide.values()[position] == Slide.VITALS ? 700 : 1400);
        motion.setRepeatCount(ValueAnimator.INFINITE);
        motion.setRepeatMode(ValueAnimator.REVERSE);
        motion.setInterpolator(new AccelerateDecelerateInterpolator());
        motion.start();
    }

    private void stopMotion() {
        if (motion == null) return;
        motion.cancel();
        if (motion.getTarget() instanceof MotionImageView target) target.rest();
        motion = null;
    }

    // --- Finish: save the goals, then sign in ---

    private void finish() {
        Integer water = waterChoice == OTHER ? OnboardingGoals.parseWater(waterOther)
                : Integer.valueOf(OnboardingGoals.WATER_CHOICES_ML[waterChoice]);
        if (water == null) {
            // "Other" with an amount out of range: show why on the goals slide.
            showWaterError(true);
            return;
        }
        SharedPreferences.Editor editor = requireContext()
                .getSharedPreferences(OnboardingGoals.PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean("IS_FIRST_RUN", false)
                .putInt(OnboardingGoals.KEY_WATER, water)
                .putFloat(OnboardingGoals.KEY_SLEEP, OnboardingGoals.SLEEP_CHOICES_H[sleepChoice]);
        // Focus areas: what was picked (Skip past the slide leaves everything on). Never asked again.
        if (focus != null && pickedAny()) editor.putString(FocusAreas.KEY, focus.stored());
        editor.putBoolean(FocusAreas.KEY_ASKED, true);
        String cleaned = OnboardingGoals.cleanName(name);
        if (cleaned != null) editor.putString(OnboardingGoals.KEY_NAME, cleaned);
        editor.apply();
        Navigation.findNavController(requireView()).navigate(R.id.action_onboarding_to_login);
    }

    private void showWaterError(boolean show) {
        if (binding == null) return;
        RecyclerView pages = (RecyclerView) binding.viewPager.getChildAt(0);
        RecyclerView.ViewHolder holder = pages.findViewHolderForAdapterPosition(PAGES - 1);
        if (holder instanceof GoalsHolder) {
            ((GoalsHolder) holder).b.tvWaterError.setVisibility(show ? View.VISIBLE : View.GONE);
            if (show) ((GoalsHolder) holder).b.etOnboardWater.requestFocus();
        }
    }

    private boolean pickedAny() {
        return focus != null && !focus.stored().isEmpty();
    }

    private void showPickOne(boolean show) {
        if (binding == null) return;
        RecyclerView pages = (RecyclerView) binding.viewPager.getChildAt(0);
        RecyclerView.ViewHolder holder = pages.findViewHolderForAdapterPosition(FOCUS_PAGE);
        if (holder instanceof FocusHolder) {
            ((FocusHolder) holder).b.tvFocusPickOne.setVisibility(show ? View.VISIBLE : View.GONE);
        }
    }

    private static int indexOf(int[] values, int value) {
        for (int i = 0; i < values.length; i++) if (values[i] == value) return i;
        return 0;
    }

    // --- Pages ---

    private static final class SlideHolder extends RecyclerView.ViewHolder {
        final ItemOnboardingSlideBinding b;

        SlideHolder(ItemOnboardingSlideBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }

    private static final class FocusHolder extends RecyclerView.ViewHolder {
        final ItemOnboardingFocusBinding b;

        FocusHolder(ItemOnboardingFocusBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }

    private static final class GoalsHolder extends RecyclerView.ViewHolder {
        final ItemOnboardingGoalsBinding b;

        GoalsHolder(ItemOnboardingGoalsBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }

    private final class Pages extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

        @Override
        public int getItemViewType(int position) {
            if (position < Slide.values().length) return 0;
            return position == FOCUS_PAGE ? 2 : 1;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LayoutInflater inflater = LayoutInflater.from(parent.getContext());
            if (viewType == 0) return new SlideHolder(ItemOnboardingSlideBinding.inflate(inflater, parent, false));
            if (viewType == 2) return new FocusHolder(ItemOnboardingFocusBinding.inflate(inflater, parent, false));
            return new GoalsHolder(ItemOnboardingGoalsBinding.inflate(inflater, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            if (holder instanceof SlideHolder s) bindSlide(s.b, Slide.values()[position]);
            else if (holder instanceof FocusHolder f) bindFocus(f.b);
            else bindGoals(((GoalsHolder) holder).b);
        }

        @Override
        public int getItemCount() {
            return PAGES;
        }
    }

    private void addStatusBar(View content) {
        content.setPadding(content.getPaddingLeft(), content.getPaddingTop() + statusBarTop,
                content.getPaddingRight(), content.getPaddingBottom());
    }

    private void bindSlide(ItemOnboardingSlideBinding b, Slide slide) {
        Context c = b.getRoot().getContext();
        if (b.slideContent.getTag() == null) {
            addStatusBar(b.slideContent);
            b.slideContent.setTag(Boolean.TRUE);
        }
        b.imgWaves.setImageResource(slide.waves);
        b.viewHalo.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(c, slide.wash)));
        b.imgSlide.setImageResource(slide.icon);
        b.imgSlide.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(c, slide.hue)));
        b.tvTitle.setText(slide.title);
        b.tvDesc.setText(slide.body);
        boolean ai = slide == Slide.AI;
        b.layoutConnect.setVisibility(ai ? View.VISIBLE : View.GONE);
        if (ai) {
            showConnected(b, SecurePrefsHelper.getGeminiKey(c) != null);
            b.btnAction.setOnClickListener(v -> {
                GeminiKeyBottomSheet sheet = new GeminiKeyBottomSheet();
                sheet.setListener(() -> showConnected(b, true));
                sheet.show(getChildFragmentManager(), "GeminiSetup");
            });
        }
    }

    private static void showConnected(ItemOnboardingSlideBinding b, boolean connected) {
        b.btnAction.setText(connected ? R.string.onboarding_ai_connected : R.string.onboarding_ai_connect);
        b.btnAction.setIconResource(connected ? R.drawable.ic_tb_check : R.drawable.ic_tb_sparkles);
        b.btnAction.setEnabled(!connected);
    }

    /** Six tiles; nothing picked at first. Picking one clears the "at least one" note. */
    private void bindFocus(ItemOnboardingFocusBinding b) {
        if (b.slideContent.getTag() == null) {
            addStatusBar(b.slideContent);
            b.slideContent.setTag(Boolean.TRUE);
        }
        b.gridFocus.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(b.getRoot().getContext());
        for (FocusLook look : FocusLook.values()) {
            ItemFocusTileBinding tile = ItemFocusTileBinding.inflate(inflater, b.gridFocus, false);
            FocusTiles.bind(tile, look);
            tile.getRoot().setChecked(focus != null && focus.has(look.area));
            tile.getRoot().setOnClickListener(v -> {
                boolean on = !tile.getRoot().isChecked();
                tile.getRoot().setChecked(on);
                focus = (focus == null ? FocusChoice.parse("") : focus).with(look.area, on);
                if (on) b.tvFocusPickOne.setVisibility(View.GONE);
            });
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                    GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
            lp.width = 0;
            int m = Math.round(5 * getResources().getDisplayMetrics().density);
            lp.setMargins(m, m, m, m);
            b.gridFocus.addView(tile.getRoot(), lp);
        }
    }

    private void bindGoals(ItemOnboardingGoalsBinding b) {
        Context c = b.getRoot().getContext();
        if (b.slideContent.getTag() == null) {
            addStatusBar(b.slideContent);
            b.slideContent.setTag(Boolean.TRUE);
        }
        b.etOnboardName.setText(name);
        b.etOnboardName.addTextChangedListener(afterChange(text -> name = text));

        // Water: 1.5 / 2 / 2.5 / 3 L, or Other (typed, 500 to 6000 ml).
        b.groupWater.removeAllViews();
        for (int i = 0; i <= OTHER; i++) {
            String label = i < OTHER
                    ? getString(R.string.onboarding_water_litres, OnboardingGoals.litres(OnboardingGoals.WATER_CHOICES_ML[i], Locale.getDefault()))
                    : getString(R.string.onboarding_water_other);
            b.groupWater.addView(chip(c, b.groupWater, i, label, R.color.lumen_wash_blue));
        }
        b.groupWater.check(waterChoice);
        b.etOnboardWater.setText(waterOther);
        b.etOnboardWater.setVisibility(waterChoice == OTHER ? View.VISIBLE : View.GONE);
        b.groupWater.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            waterChoice = ids.get(0);
            b.etOnboardWater.setVisibility(waterChoice == OTHER ? View.VISIBLE : View.GONE);
            b.tvWaterError.setVisibility(View.GONE);
            if (waterChoice == OTHER) b.etOnboardWater.requestFocus();
        });
        b.etOnboardWater.addTextChangedListener(afterChange(text -> {
            waterOther = text;
            b.tvWaterError.setVisibility(View.GONE);
        }));

        // Sleep: 6 / 7 / 8 / 9 hours.
        b.groupSleep.removeAllViews();
        for (int i = 0; i < OnboardingGoals.SLEEP_CHOICES_H.length; i++) {
            b.groupSleep.addView(chip(c, b.groupSleep, i,
                    getString(R.string.onboarding_sleep_hours, OnboardingGoals.SLEEP_CHOICES_H[i]), R.color.lumen_wash_amber));
        }
        b.groupSleep.check(sleepChoice);
        b.groupSleep.setOnCheckedStateChangeListener((group, ids) -> {
            if (!ids.isEmpty()) sleepChoice = ids.get(0);
        });
    }

    /** A choice chip whose id is its index in the group. */
    private static Chip chip(Context c, ChipGroup group, int index, String label, @ColorRes int wash) {
        Chip chip = (Chip) LayoutInflater.from(c).inflate(R.layout.item_symptom_chip, group, false);
        chip.setId(index);
        chip.setText(label);
        ChoiceChips.tint(chip, wash);
        return chip;
    }

    private interface OnText {
        void changed(String text);
    }

    private static TextWatcher afterChange(OnText listener) {
        return new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) { listener.changed(s.toString()); }
        };
    }
}
