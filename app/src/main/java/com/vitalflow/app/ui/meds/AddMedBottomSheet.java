package com.vitalflow.app.ui.meds;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.chip.Chip;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import com.vitalflow.app.R;
import com.vitalflow.app.data.dao.AppDao;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.repair.StoredDateRepair;
import com.vitalflow.app.data.repository.GeminiRepository;
import com.vitalflow.app.databinding.BottomSheetAddMedBinding;
import com.vitalflow.app.databinding.ItemDoseTimeBinding;
import com.vitalflow.app.privacy.AiConsent;
import com.vitalflow.app.utils.DateKeys;
import com.vitalflow.app.utils.DoseSchedule;
import com.vitalflow.app.utils.MedSchedule;
import com.vitalflow.app.utils.Recurrence;
import com.vitalflow.app.utils.UiUtils;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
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

    /** Sent to the parent's fragment manager when a medication was saved. */
    public static final String RESULT_SAVED = "add_med_saved";
    private static final String TAG = "AddMedSheet";
    private static final String ARG_MED_ID = "med_id";
    private static final String ARG_SCAN_NAME = "scan_name";
    private static final String ARG_SCAN_DOSAGE = "scan_dosage";
    private static final String ARG_SCAN_TYPE = "scan_type";
    private static final String ARG_SCAN_FREQ = "scan_freq";
    private static final String ARG_SCAN_URI = "scan_uri";
    private static final String STATE_FREQUENCY = "frequency";
    private static final String STATE_DOSES = "doses";
    private static final String STATE_START = "start";
    private static final String STATE_END = "end";
    private static final String STATE_EVERY_DAYS = "every_days";
    private static final String STATE_EVERY_WEEKS = "every_weeks";
    private static final String STATE_MONTHLY_DAY = "monthly_day";
    private static final String STATE_RX_URI = "rx_uri";

    private BottomSheetAddMedBinding binding;
    /** Loaded by id when editing, so it is back after the screen is turned. */
    private Medication medToEdit = null;
    private final CompositeDisposable disposables = new CompositeDisposable();

    private int frequency = 1;
    /** "Every N days" / "every N weeks" / "monthly on day N": the number shown for each choice. */
    private int everyDays = 2;
    private int everyWeeks = 2;
    private int monthlyDay = LocalDate.now().getDayOfMonth();

    /** Each dose's time, minutes after midnight, in day order; always {@code frequency} entries. */
    private List<Integer> doses = new ArrayList<>();

    private String autoName, autoDosage, autoType, savedPrescriptionUri;
    private int autoFreq = 1;

    /** Shown in the phone's date format, saved as ISO ("2026-12-01"). A null end date means no end. */
    private LocalDate startDate = LocalDate.now();
    @Nullable
    private LocalDate endDate;

    /** A new, empty medication. Everything is passed as arguments, which survive turning the phone. */
    public static void showNew(FragmentManager fragmentManager) {
        show(fragmentManager, new Bundle());
    }

    public static void showEdit(FragmentManager fragmentManager, String medId) {
        Bundle args = new Bundle();
        args.putString(ARG_MED_ID, medId);
        show(fragmentManager, args);
    }

    /** A new medication filled in from a scanned prescription. */
    public static void showScanned(FragmentManager fragmentManager, String name, String dosage, String type,
                                   int frequency, String prescriptionUri) {
        Bundle args = new Bundle();
        args.putString(ARG_SCAN_NAME, name);
        args.putString(ARG_SCAN_DOSAGE, dosage);
        args.putString(ARG_SCAN_TYPE, type);
        args.putInt(ARG_SCAN_FREQ, frequency);
        args.putString(ARG_SCAN_URI, prescriptionUri);
        show(fragmentManager, args);
    }

    private static void show(FragmentManager fragmentManager, Bundle args) {
        if (fragmentManager.isStateSaved() || fragmentManager.findFragmentByTag(TAG) != null) return;
        AddMedBottomSheet sheet = new AddMedBottomSheet();
        sheet.setArguments(args);
        sheet.show(fragmentManager, TAG);
    }

    @Override
    public void onStart() {
        super.onStart();
        UiUtils.expandFully(this);
    }


    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Bundle args = getArguments() != null ? getArguments() : new Bundle();
        autoName = args.getString(ARG_SCAN_NAME);
        autoDosage = args.getString(ARG_SCAN_DOSAGE);
        autoType = args.getString(ARG_SCAN_TYPE);
        autoFreq = args.getInt(ARG_SCAN_FREQ, 1);
        savedPrescriptionUri = args.getString(ARG_SCAN_URI);
        if (savedInstanceState != null) restoreState(savedInstanceState);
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

        String editId = getArguments() != null ? getArguments().getString(ARG_MED_ID) : null;
        if (savedInstanceState != null) {
            // Turned the phone: the text fields and chips restore themselves; draw the rest from state.
            binding.tvFrequency.setText(String.valueOf(frequency));
            showDoses();
            showDates();
            if (editId != null) loadMedToEdit(editId, false);
        } else if (editId != null) {
            loadMedToEdit(editId, true);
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
        binding.cardDatePicker.setOnClickListener(v -> showDatePicker("start"));
        binding.cardEndDatePicker.setOnClickListener(v -> showDatePicker("end"));
        binding.btnSaveMed.setOnClickListener(v -> initiateSaveProcess());
        binding.chipGroupRepeat.setOnCheckedStateChangeListener((group, ids) -> showRepeat());
        binding.btnRepeatMinus.setOnClickListener(v -> stepRepeat(-1));
        binding.btnRepeatPlus.setOnClickListener(v -> stepRepeat(+1));
        showRepeat();

        binding.btnPlusFreq.setOnClickListener(v -> {
            if (frequency < 5) frequency++;
            binding.tvFrequency.setText(String.valueOf(frequency));
            doses = DoseSchedule.resize(doses, frequency);
            showDoses();
        });
        binding.btnMinusFreq.setOnClickListener(v -> {
            if (frequency > 1) frequency--;
            binding.tvFrequency.setText(String.valueOf(frequency));
            doses = DoseSchedule.resize(doses, frequency);
            showDoses();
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
        if (binding == null) return; // the screen was turned or closed while the check ran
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
        showEditTitles();

        binding.etName.setText(medToEdit.getName());
        binding.etDosage.setText(medToEdit.getDosage());
        binding.etDoctor.setText(medToEdit.getDoctorName());
        binding.etHospital.setText(medToEdit.getHospitalName());
        binding.etQuantity.setText(String.valueOf(medToEdit.getPillsLeft()));
        LocalDate savedStart = readSavedDate(medToEdit.getStartDate());
        startDate = savedStart != null ? savedStart : LocalDate.now();
        endDate = readSavedDate(medToEdit.getEndDate());
        showDates();
        frequency = Math.max(1, medToEdit.getFrequencyPerDay());
        binding.tvFrequency.setText(String.valueOf(frequency));
        doses = DoseSchedule.forMedication(medToEdit.getDoseTimes(), medToEdit.getTime(), frequency);
        showDoses();

        String type = medToEdit.getType();
        if (type != null) {
            if (type.equals("Pill")) binding.chipPill.setChecked(true);
            else if (type.equals("Capsule")) binding.chipCapsule.setChecked(true);
            else if (type.equals("Liquid")) binding.chipLiquid.setChecked(true);
            else if (type.equals("Injection")) binding.chipInjections.setChecked(true);
        }
        updateQuantityHint(binding.chipGroupType.getCheckedChipId());

        String savedDays = medToEdit.getSelectedDays();
        boolean someDays = savedDays != null && !savedDays.isEmpty() && !savedDays.equals(MedSchedule.EVERY_DAY);
        Recurrence rule = Recurrence.parse(medToEdit.getRepeatRule());
        if (rule == null) {
            binding.chipGroupRepeat.check(someDays ? R.id.chipRepeatWeekdays : R.id.chipRepeatDaily);
        } else if (rule.kind == Recurrence.Kind.EVERY_DAYS) {
            everyDays = rule.value;
            binding.chipGroupRepeat.check(R.id.chipRepeatEveryDays);
        } else if (rule.kind == Recurrence.Kind.EVERY_WEEKS) {
            everyWeeks = rule.value;
            binding.chipGroupRepeat.check(R.id.chipRepeatEveryWeeks);
        } else {
            monthlyDay = rule.value;
            binding.chipGroupRepeat.check(R.id.chipRepeatMonthly);
        }
        if (someDays) {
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
        if (binding == null) return;
        String doctor = binding.etDoctor.getText().toString().trim();
        String hospital = binding.etHospital.getText().toString().trim();
        // The card shows the first dose of the day; every dose's time is in doseTimes.
        String time = DateKeys.doseTime(DoseSchedule.time(doses.get(0)));
        String doseTimes = DoseSchedule.format(doses);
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

        int repeat = binding.chipGroupRepeat.getCheckedChipId();
        boolean usesDays = repeat == R.id.chipRepeatWeekdays || repeat == R.id.chipRepeatEveryWeeks;
        String finalDaysString = MedSchedule.EVERY_DAY;
        if (usesDays && !selectedDaysList.isEmpty() && selectedDaysList.size() < 7) {
            finalDaysString = TextUtils.join(",", selectedDaysList);
        }
        Recurrence rule = repeat == R.id.chipRepeatEveryDays ? Recurrence.everyDays(everyDays)
                : repeat == R.id.chipRepeatEveryWeeks ? Recurrence.everyWeeks(everyWeeks)
                : repeat == R.id.chipRepeatMonthly ? Recurrence.monthly(monthlyDay)
                : null;
        String repeatRule = rule == null ? null : rule.format();

        if (name.isEmpty() || dosage.isEmpty()) {
            Toast.makeText(getContext(), "Please enter Name and Dosage", Toast.LENGTH_SHORT).show();
            return;
        }

        if (medToEdit == null) {
            Medication newMed = new Medication(name, dosage, type, time, doctor, hospital,
                    startDate, endDate, quantity, frequency, finalDaysString, savedPrescriptionUri);
            newMed.setDoseTimes(doseTimes);
            newMed.setRepeatRule(repeatRule);
            saveAndClose(newMed);
        } else {
            medToEdit.setName(name);
            medToEdit.setDosage(dosage);
            medToEdit.setType(type);
            medToEdit.setTime(time);
            medToEdit.setDoctorName(doctor);
            medToEdit.setHospitalName(hospital);
            medToEdit.setStartDate(startDate);
            medToEdit.setFrequencyPerDay(frequency);
            medToEdit.setDoseTimes(doseTimes);
            medToEdit.setEndDate(endDate);
            medToEdit.setPillsLeft(quantity);
            medToEdit.setSelectedDays(finalDaysString);
            medToEdit.setRepeatRule(repeatRule);
            if (savedPrescriptionUri != null) {
                medToEdit.setPrescriptionUri(savedPrescriptionUri);
            }
            saveAndClose(medToEdit);
        }
    }

    /** Saves the medication, tells the Meds screen, and closes. */
    private void saveAndClose(Medication med) {
        binding.btnSaveMed.setEnabled(false);
        disposables.add(appDao.insertMedication(med)
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(() -> {
                    getParentFragmentManager().setFragmentResult(RESULT_SAVED, new Bundle());
                    dismissAllowingStateLoss();
                }, e -> {
                    Log.e(TAG, "Medication not saved", e);
                    if (binding == null) return;
                    binding.btnSaveMed.setEnabled(true);
                    Toast.makeText(requireContext(), R.string.add_med_not_saved, Toast.LENGTH_SHORT).show();
                }));
    }

    /** Editing: the medication is read by id (also after turning the phone). Save waits for it. */
    private void loadMedToEdit(String medId, boolean fillForm) {
        showEditTitles();
        binding.btnSaveMed.setEnabled(false);
        disposables.add(appDao.getMedicationById(medId)
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(med -> {
                    medToEdit = med;
                    if (binding == null) return;
                    if (fillForm) prefillData();
                    binding.btnSaveMed.setEnabled(true);
                }, e -> {
                    Log.e(TAG, "Medication to edit not found", e);
                    dismissAllowingStateLoss();
                }));
    }

    private void showEditTitles() {
        binding.tvSheetTitle.setText("Edit Prescription");
        binding.btnSaveMed.setText("Update Schedule");
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_FREQUENCY, frequency);
        outState.putString(STATE_DOSES, DoseSchedule.format(doses));
        outState.putString(STATE_START, DateKeys.day(startDate));
        if (endDate != null) outState.putString(STATE_END, DateKeys.day(endDate));
        outState.putInt(STATE_EVERY_DAYS, everyDays);
        outState.putInt(STATE_EVERY_WEEKS, everyWeeks);
        outState.putInt(STATE_MONTHLY_DAY, monthlyDay);
        outState.putString(STATE_RX_URI, savedPrescriptionUri);
    }

    private void restoreState(Bundle state) {
        frequency = Math.max(1, state.getInt(STATE_FREQUENCY, 1));
        doses = DoseSchedule.resize(DoseSchedule.parse(state.getString(STATE_DOSES)), frequency);
        LocalDate start = DateKeys.parseDay(state.getString(STATE_START));
        startDate = start != null ? start : LocalDate.now();
        endDate = DateKeys.parseDay(state.getString(STATE_END));
        everyDays = state.getInt(STATE_EVERY_DAYS, everyDays);
        everyWeeks = state.getInt(STATE_EVERY_WEEKS, everyWeeks);
        monthlyDay = state.getInt(STATE_MONTHLY_DAY, monthlyDay);
        savedPrescriptionUri = state.getString(STATE_RX_URI, savedPrescriptionUri);
    }

    private void setDefaultDateTime() {
        // A new medication starts with one dose at the current time.
        doses = DoseSchedule.suggest(DoseSchedule.minutes(java.time.LocalTime.now()), frequency);
        showDoses();
        startDate = LocalDate.now();
        endDate = null;
        showDates();
    }

    /** Shows the options of the chosen repeat: the weekday chips and/or the "every N" stepper. */
    private void showRepeat() {
        if (binding == null) return;
        int repeat = binding.chipGroupRepeat.getCheckedChipId();
        boolean weekdays = repeat == R.id.chipRepeatWeekdays;
        boolean everyDaysChosen = repeat == R.id.chipRepeatEveryDays;
        boolean everyWeeksChosen = repeat == R.id.chipRepeatEveryWeeks;
        boolean monthly = repeat == R.id.chipRepeatMonthly;

        binding.scrollRepeatDays.setVisibility(weekdays || everyWeeksChosen ? View.VISIBLE : View.GONE);
        boolean stepper = everyDaysChosen || everyWeeksChosen || monthly;
        binding.layoutRepeatInterval.setVisibility(stepper ? View.VISIBLE : View.GONE);
        binding.tvRepeatNote.setVisibility(stepper ? View.VISIBLE : View.GONE);
        if (!stepper) return;

        binding.tvRepeatPrefix.setText(monthly ? R.string.repeat_on_day : R.string.repeat_every);
        binding.tvRepeatValue.setText(String.valueOf(everyDaysChosen ? everyDays : everyWeeksChosen ? everyWeeks : monthlyDay));
        binding.tvRepeatUnit.setText(everyDaysChosen ? getString(R.string.repeat_unit_days)
                : everyWeeksChosen ? getString(R.string.repeat_unit_weeks) : "");
        binding.tvRepeatNote.setText(everyDaysChosen ? R.string.repeat_note_from_start
                : everyWeeksChosen ? R.string.repeat_note_weeks : R.string.repeat_note_monthly);
    }

    private void stepRepeat(int delta) {
        int repeat = binding.chipGroupRepeat.getCheckedChipId();
        if (repeat == R.id.chipRepeatEveryDays) {
            everyDays = Math.max(2, Math.min(Recurrence.MAX_INTERVAL, everyDays + delta));
        } else if (repeat == R.id.chipRepeatEveryWeeks) {
            everyWeeks = Math.max(1, Math.min(Recurrence.MAX_INTERVAL, everyWeeks + delta));
        } else if (repeat == R.id.chipRepeatMonthly) {
            monthlyDay = Math.floorMod(monthlyDay - 1 + delta, 31) + 1; // 31 + 1 wraps to 1
        }
        showRepeat();
    }

    /** One row per dose; tapping a row changes that dose's time. */
    private void showDoses() {
        if (binding == null) return;
        binding.layoutDoseTimes.removeAllViews();
        DateTimeFormatter shown = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT);
        for (int i = 0; i < doses.size(); i++) {
            ItemDoseTimeBinding row = ItemDoseTimeBinding.inflate(getLayoutInflater(), binding.layoutDoseTimes, true);
            String label = getString(R.string.add_med_dose_label, i + 1);
            String at = DoseSchedule.time(doses.get(i)).format(shown);
            row.tvDoseLabel.setText(label);
            row.tvDoseTime.setText(at);
            row.rowDoseTime.setContentDescription(getString(R.string.add_med_dose_row_description, i + 1, at));
            final int index = i;
            row.rowDoseTime.setOnClickListener(v -> pickDoseTime(index));
        }
    }

    private void pickDoseTime(int index) {
        java.time.LocalTime current = DoseSchedule.time(doses.get(index));
        new TimePickerDialog(getContext(), (view, hourOfDay, minute) -> {
            int picked = hourOfDay * 60 + minute;
            if (picked != doses.get(index) && doses.contains(picked)) {
                Toast.makeText(getContext(), R.string.add_med_dose_duplicate, Toast.LENGTH_SHORT).show();
                return;
            }
            List<Integer> updated = new ArrayList<>(doses);
            updated.set(index, picked);
            doses = DoseSchedule.parse(DoseSchedule.format(updated)); // back into day order
            showDoses();
        }, current.getHour(), current.getMinute(),
                android.text.format.DateFormat.is24HourFormat(requireContext())).show();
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