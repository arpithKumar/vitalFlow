package com.vitalflow.app.ui.home;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.R;
import com.vitalflow.app.ai.safety.AiException;
import com.vitalflow.app.data.entity.FoodLog;
import com.vitalflow.app.data.repository.GeminiRepository;
import com.vitalflow.app.databinding.FragmentHomeBinding;
import com.vitalflow.app.ui.privacy.AiConsentSheet;
import com.vitalflow.app.utils.BitmapUtils;
import com.vitalflow.app.utils.DateKeys;
import com.vitalflow.app.utils.SecurePrefsHelper;
import com.vitalflow.app.utils.UiUtils;

import java.io.IOException;
import java.text.MessageFormat;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;

/** Food: today's meals and calories, the 7-day calorie chart, and logging by photo or by hand. */
final class NutritionSection extends HomeSection {

    private final FoodLogAdapter foodAdapter = new FoodLogAdapter();

    NutritionSection(HomeFragment host, FragmentHomeBinding binding) {
        super(host, binding);
        binding.rvFoodLogs.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.rvFoodLogs.setAdapter(foodAdapter);

        viewModel.getFoodLogs().observe(getViewLifecycleOwner(), logs -> {
            if (this.binding == null) return;
            foodAdapter.submitList(logs);
            this.binding.rvFoodLogs.setVisibility(logs.isEmpty() ? View.GONE : View.VISIBLE);
        });
        viewModel.getTotalCalories().observe(getViewLifecycleOwner(), total -> {
            if (this.binding == null) return;
            this.binding.tvCaloriesTotal.setText(MessageFormat.format("{0} kcal", total != null ? total : 0));
        });
        binding.btnScanFood.setOnClickListener(v -> showImageSourceDialog());

        setupSwipeToDelete();
        setupCalorieChart();
    }

    // --- Weekly calorie chart (follows every meal added or deleted) ---

    private void setupCalorieChart() {
        if (binding == null) return;
        BarChart chart = binding.chartCalories;
        chart.getDescription().setEnabled(false);
        chart.setDrawGridBackground(false);
        chart.setDrawBarShadow(false);
        chart.getLegend().setEnabled(false);
        chart.getAxisRight().setEnabled(false);
        int secondary = ContextCompat.getColor(requireContext(), R.color.text_secondary);
        int grid = ContextCompat.getColor(requireContext(), R.color.glass_card_stroke);
        chart.getAxisLeft().setTextColor(secondary);
        chart.getAxisLeft().setGridColor(grid);
        chart.getXAxis().setPosition(XAxis.XAxisPosition.BOTTOM);
        chart.getXAxis().setTextColor(secondary);
        chart.getXAxis().setGridColor(grid);
        chart.getXAxis().setGranularity(1f);
        chart.setTouchEnabled(false);

        viewModel.getWeekFood().observe(getViewLifecycleOwner(), logs -> {
            if (binding == null) return;
            LocalDate today = LocalDate.now();
            float[] totals = Week.calories(logs, today);
            List<LocalDate> days = Week.ending(today);
            DateTimeFormatter dayName = DateTimeFormatter.ofPattern("EEE", Locale.getDefault());
            String[] labels = new String[7];
            for (int i = 0; i < 7; i++) labels[i] = days.get(i).format(dayName);
            chart.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));

            double sum = 0;
            int count = 0;
            for (float v : totals) {
                if (v > 0) {
                    sum += v;
                    count++;
                }
            }
            boolean hasData = count > 0;
            binding.chartCalories.setVisibility(hasData ? View.VISIBLE : View.GONE);
            binding.layoutEmptyCalories.setVisibility(hasData ? View.GONE : View.VISIBLE);
            binding.cardCalorieChart.setVisibility(View.VISIBLE);
            if (!hasData) {
                binding.tvCalorieAvg.setText("");
                return;
            }
            List<BarEntry> entries = new ArrayList<>();
            for (int i = 0; i < 7; i++) entries.add(new BarEntry(i, totals[i]));
            BarDataSet ds = new BarDataSet(entries, "Calories");
            ds.setColor(ContextCompat.getColor(requireContext(), R.color.primary));
            ds.setDrawValues(false);
            chart.setData(new BarData(ds));
            chart.animateY(600);
            chart.invalidate();
            binding.tvCalorieAvg.setText(String.format(Locale.getDefault(), "Avg %.0f kcal/day", sum / count));
        });
    }

    // --- Logging food ---

    private void showImageSourceDialog() {
        // AI options need a Gemini key: check first, so the camera never opens for nothing.
        String geminiKey = SecurePrefsHelper.getGeminiKey(requireContext());
        if (geminiKey == null || geminiKey.isEmpty()) {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Gemini AI Key Required")
                    .setMessage("AI food analysis needs a Gemini API key.\nAdd yours in Profile → Gemini AI, or log food manually.")
                    .setPositiveButton("Go to Profile", (d, w) ->
                            Navigation.findNavController(host.requireView()).navigate(R.id.profileFragment))
                    .setNeutralButton("Log Manually", (d, w) -> showManualFoodSheet())
                    .setNegativeButton("Cancel", null)
                    .show();
            return;
        }
        String[] options = {"Take Photo 📸", "Choose from Gallery 🖼️", "Log Manually ✏️"};
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Log Nutrition")
                .setItems(options, (dialog, which) -> {
                    // Photos go to Gemini for analysis: ask first. Logging by hand needs no AI.
                    if (which == 0) {
                        AiConsentSheet.ensure(getChildFragmentManager(), getViewLifecycleOwner(),
                                requireContext(), host::takeFoodPhoto);
                    } else if (which == 1) {
                        AiConsentSheet.ensure(getChildFragmentManager(), getViewLifecycleOwner(),
                                requireContext(), host::pickFoodPhoto);
                    } else {
                        showManualFoodSheet();
                    }
                })
                .show();
    }

    private void showManualFoodSheet() {
        ManualFoodBottomSheet sheet = new ManualFoodBottomSheet();
        sheet.setCallback(log -> {
            viewModel.insertFoodLog(log);
            if (getContext() != null) {
                Toast.makeText(getContext(), log.foodName + " logged ✅", Toast.LENGTH_SHORT).show();
            }
        });
        sheet.show(getChildFragmentManager(), "ManualFood");
    }

    /** A photo was taken or chosen: the AI estimates it, and the person confirms before it's saved. */
    void analyzeFood(Uri imageUri) {
        host.showLoading();
        GeminiRepository gemini = viewModel.getGeminiRepository();
        disposables.add(Single.fromCallable(() -> {
                    Bitmap bitmap = BitmapUtils.decodeSampledBitmap(requireContext().getContentResolver(), imageUri, 800, 800);
                    if (bitmap == null) throw new IOException("Image decode failed");
                    return bitmap;
                })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(bitmap -> gemini.analyzeFoodImage(bitmap, new GeminiRepository.FoodAnalysisCallback() {
                    @Override
                    public void onSuccess(GeminiRepository.FoodAnalysisResult result) {
                        host.dismissLoading();
                        if (binding != null) showConfirmFoodDialog(result);
                    }

                    @Override
                    public void onError(Throwable t) {
                        host.dismissLoading();
                        if (getContext() != null) Toast.makeText(getContext(), AiException.messageFor(t), Toast.LENGTH_LONG).show();
                    }
                }), error -> {
                    host.dismissLoading();
                    if (getContext() != null) Toast.makeText(getContext(), "Failed to load image", Toast.LENGTH_SHORT).show();
                }));
    }

    private void showConfirmFoodDialog(GeminiRepository.FoodAnalysisResult result) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(result.food_name)
                .setMessage("Is this correct?\n\nCalories: " + result.calories + "\n" + result.macros)
                .setIcon(R.drawable.ic_check_circle)
                .setPositiveButton("Add to Log", (dialog, which) -> {
                    viewModel.insertFoodLog(new FoodLog(host.todayKey(), DateKeys.clock(LocalTime.now()),
                            result.food_name, result.calories, result.macros));
                    Toast.makeText(getContext(), "Food Logged! ✅", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Retake", (dialog, which) -> showImageSourceDialog())
                .show();
    }

    // --- Swipe to delete, with Undo ---

    private void setupSwipeToDelete() {
        ItemTouchHelper.SimpleCallback callback = new ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT) {
            @Override
            public boolean onMove(@NonNull RecyclerView r, @NonNull RecyclerView.ViewHolder v, @NonNull RecyclerView.ViewHolder t) {
                return false;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
                int position = viewHolder.getBindingAdapterPosition();
                if (position == RecyclerView.NO_POSITION || foodAdapter.getCurrentList().size() <= position) return;
                FoodLog deleted = foodAdapter.getCurrentList().get(position);
                if (deleted != null) delete(deleted);
            }

            @Override
            public void onChildDraw(@NonNull Canvas c, @NonNull RecyclerView r, @NonNull RecyclerView.ViewHolder v,
                                    float dX, float dY, int action, boolean isActive) {
                if (action == ItemTouchHelper.ACTION_STATE_SWIPE && dX < 0) {
                    View itemView = v.itemView;
                    Paint p = new Paint();
                    p.setColor(ContextCompat.getColor(requireContext(), R.color.bg_swipe_delete));
                    c.drawRect(itemView.getRight() + dX, itemView.getTop(), itemView.getRight(), itemView.getBottom(), p);
                    Drawable icon = ContextCompat.getDrawable(requireContext(), android.R.drawable.ic_menu_delete);
                    if (icon != null) {
                        icon.setTint(ContextCompat.getColor(requireContext(), R.color.icon_swipe_delete));
                        int itemHeight = itemView.getBottom() - itemView.getTop();
                        int iconTop = itemView.getTop() + (itemHeight - icon.getIntrinsicHeight()) / 2;
                        int iconMargin = (itemHeight - icon.getIntrinsicHeight()) / 2;
                        int iconLeft = itemView.getRight() - iconMargin - icon.getIntrinsicWidth();
                        int iconRight = itemView.getRight() - iconMargin;
                        if (iconLeft > itemView.getRight() + dX) {
                            icon.setBounds(iconLeft, iconTop, iconRight, iconTop + icon.getIntrinsicHeight());
                            icon.draw(c);
                        }
                    }
                }
                super.onChildDraw(c, r, v, dX, dY, action, isActive);
            }
        };
        if (binding != null) new ItemTouchHelper(callback).attachToRecyclerView(binding.rvFoodLogs);
    }

    private void delete(FoodLog log) {
        disposables.add(viewModel.deleteFoodLogCompletable(log)
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(() -> {
                    if (binding == null) return;
                    UiUtils.showCustomSnackbar(binding.getRoot(), requireContext(), "Food log deleted",
                            ContextCompat.getColor(requireContext(), R.color.bg_swipe_delete),
                            ContextCompat.getColor(requireContext(), R.color.icon_swipe_delete),
                            android.R.drawable.ic_menu_delete, null,
                            v -> viewModel.insertFoodLog(log));
                }, e -> AppLog.error("NutritionSection", "Meal not deleted", e)));
    }
}
