package com.vitalflow.app.ui.meds;

import java.time.format.FormatStyle;
import java.time.format.DateTimeFormatter;
import java.time.LocalDate;
import com.vitalflow.app.utils.MedSchedule;
import com.vitalflow.app.data.repair.StoredDateRepair;
import com.vitalflow.app.utils.DateKeys;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.chip.Chip;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.vitalflow.app.R;
import com.vitalflow.app.data.dao.AppDao;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.repository.GeminiRepository;
import com.vitalflow.app.databinding.BottomSheetAddMedBinding;
import com.vitalflow.app.privacy.AiConsent;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

@AndroidEntryPoint
public class AddMedBottomSheet extends BottomSheetDialogFragment {

    @Inject
    AppDao appDao;

    @Inject
    GeminiRepository geminiRepository;

    private BottomSheetAddMedBinding binding;
    private OnMedicationAddedListener listener;
    private Medication medToEdit = null;
    private final CompositeDisposable disposables = new CompositeDisposable();

    private int frequency = 1;

    private String autoName, autoDosage, autoType, savedPrescriptionUri;
    private int autoFreq = 1;

    /** Shown in the phone's date format, saved as ISO ("2026-12-01"). A null end date means no end. */
    private LocalDate startDate = LocalDate.now();
    @Nullable
    private LocalDate endDate;

    public interface OnMedicationAddedListener {
        void onMedicationAdded(Medication medication);
    }

    public void setListener(OnMedicationAddedListener listener) {
        this.listener = listener;
    }

    public void setMedToEdit(Medication med) {
        this.medToEdit = med;
    }

    @Override
    public void onStart() {
        super.onStart();
        if (getDialog() != null && getDialog().getWindow() != null) {
            View bottomSheet = getDialog().findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bottomSheet);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                behavior.setSkipCollapsed(true);
            }
        }
    }

    public void setAutoFillData(String name, String dosage, String type, int freq, String uri) {
        this.autoName = name;
        this.autoDosage = dosage;
        this.autoType = type;
        this.autoFreq = freq;
        this.savedPrescriptionUri = uri;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setStyle(BottomSheetDialogFragment.STYLE_NORMAL, R.style.CustomBottomSheetDialogTheme);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = BottomSheetAddMedBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        if (medToEdit != null) {
            prefillData();
        } else if (autoName != null) {
            binding.etName.setText(autoName);
            binding.etDosage.setText(autoDosage);
            frequency = autoFreq > 0 ? autoFreq : 1;
            binding.tvFrequency.setText(String.valueOf(frequency));

            if ("Liquid".equalsIgnoreCase(autoType)) binding.chipLiquid.setChecked(true);
            else if ("Capsule".equalsIgnoreCase(autoType)) binding.chipCapsule.setChecked(true);
            else if ("Injection".equalsIgnoreCase(autoType))
                binding.chipInjections.setChecked(true);
            else binding.chipPill.setChecked(true);

            setDefaultDateTime();
            updateQuantityHint(binding.chipGroupType.getCheckedChipId());
        } else {
            setDefaultDateTime();
            updateQuantityHint(R.id.chipPill);
        }

        binding.chipGroupType.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (!checkedIds.isEmpty()) {
                updateQuantityHint(checkedIds.get(0));
            }
        });
        binding.cardTimePicker.setOnClickListener(v -> showTimePicker());
        binding.cardDatePicker.setOnClickListener(v -> showDatePicker("start"));
        binding.cardEndDatePicker.setOnClickListener(v -> showDatePicker("end"));
        binding.btnSaveMed.setOnClickListener(v -> initiateSaveProcess());
        binding.btnPlusFreq.setOnClickListener(v -> {
            if (frequency < 5) frequency++;
            binding.tvFrequency.setText(String.valueOf(frequency));
        });
        binding.btnMinusFreq.setOnClickListener(v -> {
            if (frequency > 1) frequency--;
            binding.tvFrequency.setText(String.valueOf(frequency));
        });
    }

    private void initiateSaveProcess() {
        String name = binding.etName.getText().toString().trim();
        String dosage = binding.etDosage.getText().toString().trim();

        if (name.isEmpty() || dosage.isEmpty()) {
            Toast.makeText(getContext(), "Please enter Name and Dosage", Toast.LENGTH_SHORT).show();
            return;
        }

        // If editing, or AI is off, skip the AI interaction check.
        if (medToEdit != null || !AiConsent.isAllowed(requireContext())) {
            finalizeSave(name, dosage);
            return;
        }

        // 1. Show Loading UI
        binding.btnSaveMed.setEnabled(false);
        binding.btnSaveMed.setText("Checking Interactions...");

        // 2. Fetch Existing Meds in Background
        disposables.add(appDao.getAllMedicationsSync()
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(existingMeds -> {
                    if (existingMeds.isEmpty()) {
                        finalizeSave(name, dosage);
                    } else {
                        checkInteractionsWithGemini(existingMeds, name, dosage);
                    }
                }, throwable -> {
                    finalizeSave(name, dosage);
                }));
    }

    private void checkInteractionsWithGemini(List<Medication> existingMeds, String name, String dosage) {
        List<String> medNames = existingMeds.stream().map(Medication::getName).collect(Collectors.toList());

        String prompt = "I am currently taking: " + medNames.toString() +
                ". I am about to add: " + name + " (" + dosage + "). " +
                "Are there any known severe drug interactions? " +
                "Answer strictly in this format: " +
                "YES/NO: [Short explanation of why]. Keep it under 2 sentences.";

        geminiRepository.sendMessage(prompt, null, new GeminiRepository.GeminiCallback() {
            @Override
            public void onSuccess(String response) {
                if (getActivity() != null) {
                    getActivity().runOnUiThread(() -> handleAiResponse(response, name, dosage));
                }
            }

            @Override
            public void onError(Throwable t) {
                if (getActivity() != null) {
                    getActivity().runOnUiThread(() -> finalizeSave(name, dosage));
                }
            }
        });
    }

    private void handleAiResponse(String response, String name, String dosage) {
        binding.btnSaveMed.setEnabled(true);
        binding.btnSaveMed.setText("Save Schedule");

        if (response.toUpperCase(java.util.Locale.ROOT).startsWith("YES")) {
            String warning = response.replaceFirst("YES:", "").trim();

            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle("⚠️ Interaction Warning")
                    .setMessage("Gemini AI detected a potential conflict:\n\n" + warning + "\n\nDo you still want to add this medication?")
                    .setIcon(R.drawable.ic_warning) // Ensure you have a warning icon or use generic
                    .setPositiveButton("Add Anyway", (dialog, which) -> finalizeSave(name, dosage))
                    .setNegativeButton("Cancel", null)
                    .show();
        } else {
            finalizeSave(name, dosage);
        }
    }

    private void prefillData() {
        binding.tvSheetTitle.setText("Edit Prescription");
        binding.btnSaveMed.setText("Update Schedule");

        binding.etName.setText(medToEdit.getName());
        binding.etDosage.setText(medToEdit.getDosage());
        binding.etDoctor.setText(medToEdit.getDoctorName());
        binding.etHospital.setText(medToEdit.getHospitalName());
        binding.etQuantity.setText(String.valueOf(medToEdit.getPillsLeft()));
        binding.tvSelectedTime.setText(medToEdit.getTime());
        LocalDate savedStart = readSavedDate(medToEdit.getStartDate());
        startDate = savedStart != null ? savedStart : LocalDate.now();
        endDate = readSavedDate(medToEdit.getEndDate());
        showDates();
        frequency = medToEdit.getFrequencyPerDay();
        binding.tvFrequency.setText(String.valueOf(frequency));

        String type = medToEdit.getType();
        if (type != null) {
            if (type.equals("Pill")) binding.chipPill.setChecked(true);
            else if (type.equals("Capsule")) binding.chipCapsule.setChecked(true);
            else if (type.equals("Liquid")) binding.chipLiquid.setChecked(true);
            else if (type.equals("Injection")) binding.chipInjections.setChecked(true);
        }
        updateQuantityHint(binding.chipGroupType.getCheckedChipId());

        String savedDays = medToEdit.getSelectedDays();
        if (savedDays != null && !savedDays.equals("Everyday")) {
            if (savedDays.contains("Mon")) binding.chipMon.setChecked(true);
            if (savedDays.contains("Tue")) binding.chipTue.setChecked(true);
            if (savedDays.contains("Wed")) binding.chipWed.setChecked(true);
            if (savedDays.contains("Thu")) binding.chipThu.setChecked(true);
            if (savedDays.contains("Fri")) binding.chipFri.setChecked(true);
            if (savedDays.contains("Sat")) binding.chipSat.setChecked(true);
            if (savedDays.contains("Sun")) binding.chipSun.setChecked(true);
        }
    }

    private void setupActions(Map<Integer, Runnable> actions) {
        actions.put(R.id.chipLiquid, () -> {
            binding.tvQuantityLabel.setText("Total Volume (ml)");
            binding.etQuantity.setHint("e.g. 200");
        });

        actions.put(R.id.chipInjections, () -> {
            binding.tvQuantityLabel.setText("Total Units / Vials");
            binding.etQuantity.setHint("e.g. 5");
        });

        actions.put(R.id.chipCapsule, () -> {
            binding.tvQuantityLabel.setText("Total Quantity (Capsules)");
            binding.etQuantity.setHint("e.g. 30");
        });
    }

    private void updateQuantityHint(int checkedId) {
        final Map<Integer, Runnable> actions = new HashMap<>();
        final Runnable defaultAction = () -> {
            binding.tvQuantityLabel.setText("Total Quantity (Pills)");
            binding.etQuantity.setHint("e.g. 30");
        };

        setupActions(actions);
        actions.getOrDefault(checkedId, defaultAction).run();
    }

    private void finalizeSave(String name, String dosage) {
        String doctor = binding.etDoctor.getText().toString().trim();
        String hospital = binding.etHospital.getText().toString().trim();
        String time = binding.tvSelectedTime.getText().toString();
        String startDate = DateKeys.day(this.startDate);
        String endDate = this.endDate == null ? MedSchedule.NO_END : DateKeys.day(this.endDate);

        String qtyStr = binding.etQuantity.getText().toString().trim();
        int quantity = 30;
        if (!qtyStr.isEmpty()) {
            try {
                quantity = Integer.parseInt(qtyStr);
            } catch (Exception e) {
                Toast.makeText(getContext(), "Invalid quantity, defaulting to 30", Toast.LENGTH_SHORT).show();
            }
        }

        String type = "Pill";
        int selectedId = binding.chipGroupType.getCheckedChipId();
        if (selectedId != View.NO_ID) {
            Chip selectedChip = binding.getRoot().findViewById(selectedId);
            if (selectedChip != null) type = selectedChip.getText().toString();
        }

        List<String> selectedDaysList = new ArrayList<>();
        if (binding.chipMon.isChecked()) selectedDaysList.add("Mon");
        if (binding.chipTue.isChecked()) selectedDaysList.add("Tue");
        if (binding.chipWed.isChecked()) selectedDaysList.add("Wed");
        if (binding.chipThu.isChecked()) selectedDaysList.add("Thu");
        if (binding.chipFri.isChecked()) selectedDaysList.add("Fri");
        if (binding.chipSat.isChecked()) selectedDaysList.add("Sat");
        if (binding.chipSun.isChecked()) selectedDaysList.add("Sun");

        String finalDaysString = "Everyday";
        if (!selectedDaysList.isEmpty() && selectedDaysList.size() < 7) {
            finalDaysString = TextUtils.join(",", selectedDaysList);
        }

        if (name.isEmpty() || dosage.isEmpty()) {
            Toast.makeText(getContext(), "Please enter Name and Dosage", Toast.LENGTH_SHORT).show();
            return;
        }

        if (medToEdit == null) {
            Medication newMed = new Medication(name, dosage, type, time, doctor, hospital,
                    startDate, endDate, quantity, frequency, finalDaysString, savedPrescriptionUri);
            if (listener != null) listener.onMedicationAdded(newMed);
        } else {
            medToEdit.setName(name);
            medToEdit.setDosage(dosage);
            medToEdit.setType(type);
            medToEdit.setTime(time);
            medToEdit.setDoctorName(doctor);
            medToEdit.setHospitalName(hospital);
            medToEdit.setStartDate(startDate);
            medToEdit.setFrequencyPerDay(frequency);
            medToEdit.setEndDate(endDate);
            medToEdit.setPillsLeft(quantity);
            medToEdit.setSelectedDays(finalDaysString);
            if (savedPrescriptionUri != null) {
                medToEdit.setPrescriptionUri(savedPrescriptionUri);
            }
            if (listener != null) listener.onMedicationAdded(medToEdit);
        }
        dismiss();
    }

    private void setDefaultDateTime() {
        Calendar c = Calendar.getInstance();
        updateTimeLabel(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
        startDate = LocalDate.now();
        endDate = null;
        showDates();
    }

    private void showTimePicker() {
        Calendar c = Calendar.getInstance();
        new TimePickerDialog(getContext(), (view, hourOfDay, minute) ->
                updateTimeLabel(hourOfDay, minute),
                c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), false).show();
    }

    private void updateTimeLabel(int hourOfDay, int minute) {
        // Shown and saved as "08:05 PM" in Western digits, whatever the phone's language.
        binding.tvSelectedTime.setText(DateKeys.doseTime(java.time.LocalTime.of(hourOfDay, minute)));
    }

    private void showDatePicker(String type) {
        boolean end = "end".equals(type);
        LocalDate shown = end && endDate != null ? endDate : startDate;
        // DatePickerDialog months are 0-based.
        new DatePickerDialog(requireContext(), (view, year, month, day) -> {
            LocalDate picked = LocalDate.of(year, month + 1, day);
            if (end) {
                endDate = picked;
            } else {
                startDate = picked;
            }
            showDates();
        }, shown.getYear(), shown.getMonthValue() - 1, shown.getDayOfMonth()).show();
    }

    private void showDates() {
        DateTimeFormatter format = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM);
        binding.tvStartDate.setText(startDate.format(format));
        binding.tvEndDate.setText(endDate == null ? MedSchedule.NO_END : endDate.format(format));
    }

    /** A saved start or end date; older versions saved the on-screen text ("Dec 31, 2026"). */
    @Nullable
    private static LocalDate readSavedDate(@Nullable String saved) {
        LocalDate date = DateKeys.parseDay(saved);
        return date != null ? date : DateKeys.parseDay(StoredDateRepair.medDate(saved, Locale.getDefault()));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        disposables.clear();
        binding = null;
    }
}