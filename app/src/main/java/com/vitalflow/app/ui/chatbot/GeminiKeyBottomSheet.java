package com.vitalflow.app.ui.chatbot;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.vitalflow.app.utils.UiUtils;
import com.vitalflow.app.R;
import com.vitalflow.app.ai.safety.GeminiModels;
import com.vitalflow.app.databinding.BottomSheetGeminiKeyBinding;
import com.vitalflow.app.ui.privacy.AiConsentSheet;
import com.vitalflow.app.utils.GeminiKeyFormat;
import com.vitalflow.app.utils.SecurePrefsHelper;

public class GeminiKeyBottomSheet extends BottomSheetDialogFragment {

    private BottomSheetGeminiKeyBinding binding;
    private OnKeySavedListener listener;


    public interface OnKeySavedListener {
        void onKeySaved();
    }

    public void setListener(OnKeySavedListener listener) {
        this.listener = listener;
    }

    @Override
    public void onStart() {
        super.onStart();
        UiUtils.expandFully(this);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = BottomSheetGeminiKeyBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line,
                GeminiModels.CHOICES);
        binding.autoCompleteModel.setAdapter(adapter);

        String savedKey = SecurePrefsHelper.getGeminiKey(requireContext());
        SharedPreferences prefs = requireContext().getSharedPreferences("vital_prefs", Context.MODE_PRIVATE);
        // A saved model that is no longer offered (retired by Google) shows the default instead.
        String savedModel = GeminiModels.usable(prefs.getString("user_gemini_model", GeminiModels.DEFAULT));

        binding.etApiKey.setText(savedKey != null ? savedKey : "");
        binding.autoCompleteModel.setText(savedModel, false);

        // 1. Link to Google AI Studio
        binding.btnGetKey.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/app/apikey"));
            startActivity(intent);
        });

        // 2. Save Key Logic
        binding.btnSaveKey.setOnClickListener(v -> {
            // getText() may return null; String.valueOf would turn that into "null", so check it.
            String key = textOf(binding.etApiKey.getText());
            String model = GeminiModels.usable(textOf(binding.autoCompleteModel.getText()));

            if (!GeminiKeyFormat.looksValid(key)) {
                binding.etApiKey.setError(getString(R.string.gemini_key_invalid));
            } else if (!saveKey(key, model)) {
                binding.etApiKey.setError(getString(R.string.gemini_key_not_saved));
            } else {
                if (listener != null) listener.onKeySaved();
                // A key alone sends nothing: ask now whether AI may be used.
                AiConsentSheet.askIfUndecided(getParentFragmentManager(), requireContext());
                dismiss();
                Toast.makeText(getContext(), "Gemini Connected! 🌟", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private static String textOf(@Nullable CharSequence text) {
        return text == null ? "" : text.toString().trim();
    }

    /** @return false if the key could not be stored encrypted; nothing is saved then */
    private boolean saveKey(String key, String model) {
        // The API key is stored encrypted; the model name is not sensitive and stays in vital_prefs.
        if (!SecurePrefsHelper.setGeminiKey(requireContext(), key)) return false;
        requireContext().getSharedPreferences("vital_prefs", Context.MODE_PRIVATE)
                .edit().putString("user_gemini_model", model).apply();
        return true;
    }
}