package com.vitalflow.app.ui.chatbot;

import android.content.ActivityNotFoundException;
import android.widget.RadioButton;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import com.vitalflow.app.databinding.ItemGeminiModelBinding;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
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

    /** The chosen model (an entry of {@link GeminiModels#CHOICES}); kept across rotation. */
    private String model = GeminiModels.DEFAULT;
    private static final String STATE_MODEL = "model";

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setStyle(BottomSheetDialogFragment.STYLE_NORMAL, R.style.CustomBottomSheetDialogTheme);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_MODEL, model);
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

        String savedKey = SecurePrefsHelper.getGeminiKey(requireContext());
        SharedPreferences prefs = requireContext().getSharedPreferences("vital_prefs", Context.MODE_PRIVATE);
        // A saved model that is no longer offered (retired by Google) shows the default instead.
        model = savedInstanceState != null
                ? GeminiModels.usable(savedInstanceState.getString(STATE_MODEL))
                : GeminiModels.usable(prefs.getString("user_gemini_model", GeminiModels.DEFAULT));

        boolean connected = savedKey != null && !savedKey.isEmpty();
        if (savedInstanceState == null) binding.etApiKey.setText(connected ? savedKey : "");
        binding.tvConnected.setVisibility(connected ? View.VISIBLE : View.GONE);
        binding.btnSaveKey.setText(connected ? R.string.gemini_save : R.string.gemini_connect);
        binding.btnCloseSheet.setOnClickListener(v -> dismiss());
        showModels();

        // 1. Link to Google AI Studio
        binding.btnGetKey.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/app/apikey")));
            } catch (ActivityNotFoundException e) {
                Toast.makeText(requireContext(), R.string.gemini_open_studio_failed, Toast.LENGTH_LONG).show();
            }
        });

        // 2. Save Key Logic
        binding.etApiKey.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence t, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence t, int a, int b, int c) { }
            @Override public void afterTextChanged(android.text.Editable e) {
                binding.tilKey.setError(null);
                binding.tilKey.setErrorEnabled(false);
            }
        });

        binding.btnSaveKey.setOnClickListener(v -> {
            // getText() may return null; String.valueOf would turn that into "null", so check it.
            String key = textOf(binding.etApiKey.getText());

            if (!GeminiKeyFormat.looksValid(key)) {
                binding.tilKey.setError(getString(R.string.gemini_key_invalid));
            } else if (!saveKey(key, model)) {
                binding.tilKey.setError(getString(R.string.gemini_key_not_saved));
            } else {
                if (listener != null) listener.onKeySaved();
                // A key alone sends nothing: ask now whether AI may be used.
                AiConsentSheet.askIfUndecided(getParentFragmentManager(), requireContext());
                dismiss();
                Toast.makeText(getContext(), R.string.gemini_saved, Toast.LENGTH_SHORT).show();
            }
        });
    }

    /** The five models as rows: plain name and a note; the whole row is the choice. */
    private void showModels() {
        String[] names = getResources().getStringArray(R.array.gemini_model_names);
        String[] notes = getResources().getStringArray(R.array.gemini_model_notes);
        binding.groupModels.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (int i = 0; i < GeminiModels.CHOICES.length; i++) {
            String choice = GeminiModels.CHOICES[i];
            ItemGeminiModelBinding row = ItemGeminiModelBinding.inflate(inflater, binding.groupModels, false);
            // A model added in code before its name is: show its code rather than nothing.
            row.tvModelName.setText(i < names.length ? names[i] : choice);
            row.tvModelNote.setText(i < notes.length ? notes[i] : "");
            row.tvModelNote.setVisibility(i < notes.length ? View.VISIBLE : View.GONE);
            boolean chosen = choice.equals(model);
            row.radioModel.setChecked(chosen);
            ViewCompat.setAccessibilityDelegate(row.getRoot(), new AccessibilityDelegateCompat() {
                @Override
                public void onInitializeAccessibilityNodeInfo(@NonNull View host, @NonNull AccessibilityNodeInfoCompat info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    info.setClassName(RadioButton.class.getName());
                    info.setCheckable(true);
                    info.setChecked(chosen ? AccessibilityNodeInfoCompat.CHECKED_STATE_TRUE
                            : AccessibilityNodeInfoCompat.CHECKED_STATE_FALSE);
                }
            });
            row.getRoot().setOnClickListener(v -> {
                model = choice;
                showModels();
            });
            binding.groupModels.addView(row.getRoot());
        }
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