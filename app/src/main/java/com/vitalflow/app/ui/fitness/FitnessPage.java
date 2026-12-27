package com.vitalflow.app.ui.fitness;

import android.view.View;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.vitalflow.app.databinding.IncludeFitnessHeaderBinding;

/** What the deeper Fitness pages share: room for the system bars and keyboard, and the header. */
final class FitnessPage {

    private FitnessPage() {
    }

    static void fit(View root, View content) {
        int top = content.getPaddingTop(), bottom = content.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            content.setPadding(content.getPaddingLeft(), top + insets.getInsets(WindowInsetsCompat.Type.statusBars()).top,
                    content.getPaddingRight(), bottom + insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
                            + insets.getInsets(WindowInsetsCompat.Type.ime()).bottom);
            return insets;
        });
    }

    static void header(Fragment f, IncludeFitnessHeaderBinding header, CharSequence title) {
        header.tvTitle.setText(title);
        header.btnBack.setOnClickListener(v -> NavHostFragment.findNavController(f).popBackStack());
    }
}
