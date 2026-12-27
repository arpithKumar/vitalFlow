package com.vitalflow.app.ui.meds;

import java.lang.reflect.Type;
import com.google.gson.reflect.TypeToken;
import com.google.gson.Gson;
import android.os.Looper;
import android.os.Handler;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.chip.Chip;

import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.R;
import com.vitalflow.app.ui.lumen.LumenPickers;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.repair.StoredDateRepair;
import com.vitalflow.app.data.repository.GeminiRepository;
import com.vitalflow.app.databinding.BottomSheetAddMedBinding;
import com.vitalflow.app.databinding.ItemDoseTimeBinding;
import com.vitalflow.app.privacy.AiConsent;
import com.vitalflow.app.utils.DateKeys;
import com.vitalflow.app.utils.DoseSchedule;
import com.vitalflow.app.utils.MedSchedule;
import com.vitalflow.app.utils.UiUtils;
import com.vitalflow.app.data.repository.MedicationRepository;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

@AndroidEntryPoint
public class AddMedBottomSheet extends BottomSheetDialogFragment {

    @Inject
    MedicationRepository medications;

    @Inject
    GeminiRepository geminiRepository;

    @Inject
    com.vitalflow.app.data.people.PeopleRepository people;

    @Inject
    com.vitalflow.app.data.people.CurrentPerson currentPerson;

    private static final String STATE_FOR = "for_person";
    /** The next medicine of a scanned prescription stays with whoever the last one was saved for. */
    private static final String ARG_FOR = "for_person";
    /** Whose medicine this is ({@code ""} = you). Starts on whoever is shown, or the edited medicine's person. */
    private String forPerson = "";
    /** The people added, so the button can name the chosen one. Empty: the For row stays hidden. */
    private List<com.vitalflow.app.data.people.Person> family = new ArrayList<>();

    /** Sent to the parent's fragment manager when a medication was saved. */
    public static final String RESULT_SAVED = "add_med_saved";
    private static final String TAG = "AddMedSheet";
    private static final String ARG_MED_ID = "med_id";
    private static final String ARG_SCAN_NAME = "scan_name";
    private static final String ARG_SCAN_DOSAGE = "scan_dosage";
    private static final String ARG_SCAN_TYPE = "scan_type";
    private static final String ARG_SCAN_FREQ = "scan_freq";
    private static final String ARG_SCAN_URI = "scan_uri";
    private static final String ARG_SCAN_QUEUE = "scan_queue";
    private static final String ARG_SCAN_INDEX = "scan_index";
    private static final Type SCANNED = new TypeToken<List<GeminiRepository.PrescriptionResult>>() { }.getType();
    private static final String STATE_FREQUENCY = "frequency";
    private static final String STATE_DOSES = "doses";
    private static final String STATE_START = "start";
    private static final String STATE_END = "end";
    private static final String STATE_RX_URI = "rx_uri";
    private static final String STATE_MORE_FORMS = "more_forms";
    /** "More" was tapped: every form shows (kept when the phone is turned). */
    private boolean moreForms;
    /** The medicines read from one prescription, and which of them this sheet is for. */
    private List<GeminiRepository.PrescriptionResult> scanQueue = new ArrayList<>();
    private int scanIndex;
    private static final String PICK_TIME = "pick_dose_time";
    private static final String PICK_DATE = "pick_med_date";

    private BottomSheetAddMedBinding binding;
    /** Loaded by id when editing, so it is back after the screen is turned. */
    private Medication medToEdit = null;
    private final CompositeDisposable disposables = new CompositeDisposable();

    private int frequency = 1;
    /** "Every N days" / "every N weeks" / "monthly on day N": the number shown for each choice. */
    private RepeatEditor repeat;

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

    /**
     * A new medication filled in from medicine {@code index} of a scanned prescription. With more than
     * one, each sheet says "2 of 3" and, once saved, opens the next.
     */
    public static void showScanned(FragmentManager fragmentManager, List<GeminiRepository.PrescriptionResult> found,
                                   int index, String prescriptionUri) {
        showScanned(fragmentManager, found, index, prescriptionUri, null);
    }

    /** @param forPerson whose the earlier medicines from this prescription were saved for; null = whoever is shown */
    private static void showScanned(FragmentManager fragmentManager, List<GeminiRepository.PrescriptionResult> found,
                                    int index, String prescriptionUri, @Nullable String forPerson) {
        if (index < 0 || index >= found.size()) return;
        GeminiRepository.PrescriptionResult med = found.get(index);
        Bundle args = new Bundle();
        args.putString(ARG_SCAN_NAME, med.name);
        args.putString(ARG_SCAN_DOSAGE, med.dosage);
        args.putString(ARG_SCAN_TYPE, med.type);
        args.putInt(ARG_SCAN_FREQ, med.frequency);
        args.putString(ARG_SCAN_URI, prescriptionUri);
        args.putString(ARG_SCAN_QUEUE, new Gson().toJson(found, SCANNED));
        args.putInt(ARG_SCAN_INDEX, index);
        if (forPerson != null) args.putString(ARG_FOR, forPerson);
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
        List<GeminiRepository.PrescriptionResult> queue = args.getString(ARG_SCAN_QUEUE) == null ? null
                : new Gson().fromJson(args.getString(ARG_SCAN_QUEUE), SCANNED);
        if (queue != null) scanQueue = queue;
        scanIndex = args.getInt(ARG_SCAN_INDEX, 0);
        if (savedInstanceState != null) restoreState(savedInstanceState);
        repeat = new RepeatEditor(savedInstanceState);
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
        if (savedInstanceState != null) forPerson = savedInstanceState.getString(STATE_FOR, "");
        else if (getArguments() != null && getArguments().containsKey(ARG_FOR)) forPerson = getArguments().getString(ARG_FOR, "");
        else forPerson = currentPerson.get();
        people.people().observe(getViewLifecycleOwner(), list -> {
            family = list;
            showPeople();
        });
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
            formChip(MedForm.of(autoType)).setChecked(true);

            setDefaultDateTime();
            updateQuantityHint(binding.chipGroupType.getCheckedChipId());
        } else {
            setDefaultDateTime();
            updateQuantityHint(R.id.chipPill);
        }
        moreForms = savedInstanceState != null && savedInstanceState.getBoolean(STATE_MORE_FORMS);
        showFormChips();
        binding.chipFormMore.setOnClickListener(v -> {
            moreForms = true;
            showFormChips();
        });

        // Filled from a scanned label: ask for a check (also after the phone is turned).
        binding.tvScanHint.setVisibility(editId == null && autoName != null ? View.VISIBLE : View.GONE);
        if (scanQueue.size() > 1) {
            binding.tvScanHint.setText(getString(R.string.add_med_scan_progress, scanIndex + 1, scanQueue.size()));
            if (scanIndex + 1 < scanQueue.size()) binding.btnSaveMed.setText(R.string.add_med_save_next);
        }
        showInteractionNote();
        binding.btnCloseSheet.setOnClickListener(v -> dismiss());
        binding.btnNoEndDate.setOnClickListener(v -> {
            endDate = null;
            showDates();
        });
        if (savedInstanceState != null) LumenPickers.dropStale(getChildFragmentManager(), PICK_TIME, PICK_DATE);

        binding.chipGroupType.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (!checkedIds.isEmpty()) {
                updateQuantityHint(checkedIds.get(0));
            }
        });
        // Restored after the phone is turned: the hints follow the restored chip.
        if (savedInstanceState != null) updateQuantityHint(binding.chipGroupType.getCheckedChipId());
        binding.cardDatePicker.setOnClickListener(v -> showDatePicker("start"));
        binding.cardEndDatePicker.setOnClickListener(v -> showDatePicker("end"));
        binding.btnSaveMed.setOnClickListener(v -> initiateSaveProcess());
        repeat.attach(binding);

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
            Toast.makeText(getContext(), R.string.add_med_name_dose_needed, Toast.LENGTH_SHORT).show();
            return;
        }
        // Checked before anything is saved or sent to Gemini (a cream has no count to check).
        if (chosenForm().counted() && MedInput.quantity(binding.etQuantity.getText().toString()) == null) {
            binding.etQuantity.setError(getString(R.string.add_med_quantity_invalid));
            binding.etQuantity.requestFocus();
            return;
        }
        if (!MedInput.datesInOrder(startDate, endDate)) {
            Toast.makeText(getContext(), R.string.add_med_end_before_start, Toast.LENGTH_LONG).show();
            return;
        }

        // Editing, AI is off, or someone else's medicine (the assistant is yours only): no check.
        if (!interactionCheckRuns()) {
            finalizeSave(name, dosage);
            return;
        }
        disposables.add(InteractionCheck.run(medications, geminiRepository, name, dosage, new InteractionCheck.Host() {
            @Override
            public boolean isShowing() {
                return binding != null;
            }

            @Override
            public android.content.Context context() {
                return requireContext();
            }

            @Override
            public void setChecking(boolean checking) {
                binding.btnSaveMed.setEnabled(!checking);
                if (checking) binding.btnSaveMed.setText(R.string.add_med_checking);
                else showSaveText();
            }

            @Override
            public void proceed() {
                finalizeSave(name, dosage);
            }
        }));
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

        formChip(MedForm.of(medToEdit.getType())).setChecked(true);
        updateQuantityHint(binding.chipGroupType.getCheckedChipId());
        showFormChips();

        repeat.fill(medToEdit);
    }

    /** The chip whose tag is the form's saved name. */
    private Chip formChip(MedForm form) {
        for (int i = 0; i < binding.chipGroupType.getChildCount(); i++) {
            View child = binding.chipGroupType.getChildAt(i);
            if (child instanceof Chip chip && form.stored.equals(chip.getTag())) return chip;
        }
        return binding.chipPill;
    }

    private MedForm chosenForm() {
        Chip chip = binding.getRoot().findViewById(binding.chipGroupType.getCheckedChipId());
        return chip != null && chip.getTag() != null ? MedForm.of(chip.getTag().toString()) : MedForm.PILL;
    }

    /**
     * The four common forms always; the others after "More", and a chosen one of them beside the four
     * (editing an inhaler, or a scan that found a spray) so a choice is never hidden.
     */
    private void showFormChips() {
        if (binding == null) return;
        MedForm chosen = chosenForm();
        for (MedForm f : MedForm.values()) {
            if (!f.common) formChip(f).setVisibility(moreForms || f == chosen ? View.VISIBLE : View.GONE);
        }
        binding.chipFormMore.setVisibility(moreForms ? View.GONE : View.VISIBLE);
    }

    /** What the dose and the quantity mean for the chosen form; a cream has no quantity. */
    private void updateQuantityHint(int checkedId) {
        Chip chip = binding.getRoot().findViewById(checkedId);
        MedForm form = chip != null && chip.getTag() != null ? MedForm.of(chip.getTag().toString()) : MedForm.PILL;
        binding.etDosage.setHint(form.doseHint);
        binding.quantityColumn.setVisibility(form.counted() ? View.VISIBLE : View.GONE);
        if (form.counted()) showQuantity(form.quantityLabel, form.quantityHint);
    }

    private void showQuantity(int label, int hint) {
        binding.tvQuantityLabel.setText(label);
        binding.etQuantity.setHint(hint);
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

        Integer typed = MedInput.quantity(binding.etQuantity.getText().toString());
        // Checked before saving; a cream isn't counted, so it keeps no stock (no refill alerts).
        int quantity = !chosenForm().counted() ? 0 : typed != null ? typed : MedInput.DEFAULT_QUANTITY;

        // The chip's tag is the form as saved ("Pill"), whatever its label says.
        String type = MedForm.PILL.stored;
        int selectedId = binding.chipGroupType.getCheckedChipId();
        if (selectedId != View.NO_ID) {
            Chip selectedChip = binding.getRoot().findViewById(selectedId);
            if (selectedChip != null && selectedChip.getTag() != null) type = selectedChip.getTag().toString();
        }

        String finalDaysString = repeat.selectedDays();
        String repeatRule = repeat.rule();

        if (medToEdit == null) {
            Medication newMed = new Medication(name, dosage, type, time, doctor, hospital,
                    startDate, endDate, quantity, frequency, finalDaysString, savedPrescriptionUri);
            newMed.setDoseTimes(doseTimes);
            newMed.setRepeatRule(repeatRule);
            newMed.setPersonId(forPerson);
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
            medToEdit.setPersonId(forPerson);
            if (savedPrescriptionUri != null) {
                medToEdit.setPrescriptionUri(savedPrescriptionUri);
            }
            saveAndClose(medToEdit);
        }
    }

    /** Saves the medication, tells the Meds screen, and closes. */
    private void saveAndClose(Medication med) {
        binding.btnSaveMed.setEnabled(false);
        disposables.add(medications.save(med)
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(() -> {
                    FragmentManager fragmentManager = getParentFragmentManager();
                    fragmentManager.setFragmentResult(RESULT_SAVED, new Bundle());
                    dismissAllowingStateLoss();
                    // The next medicine from the same prescription, once this sheet has gone.
                    if (scanIndex + 1 < scanQueue.size()) {
                        List<GeminiRepository.PrescriptionResult> queue = scanQueue;
                        int next = scanIndex + 1;
                        String uri = savedPrescriptionUri;
                        String person = forPerson;
                        new Handler(Looper.getMainLooper()).post(() -> showScanned(fragmentManager, queue, next, uri, person));
                    }
                }, e -> {
                    AppLog.error(TAG, "Medication not saved", e);
                    if (binding == null) return;
                    binding.btnSaveMed.setEnabled(true);
                    Toast.makeText(requireContext(), R.string.add_med_not_saved, Toast.LENGTH_SHORT).show();
                }));
    }

    /** Editing: the medication is read by id (also after turning the phone). Save waits for it. */
    private void loadMedToEdit(String medId, boolean fillForm) {
        showEditTitles();
        binding.btnSaveMed.setEnabled(false);
        disposables.add(medications.byId(medId)
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(med -> {
                    medToEdit = med;
                    if (fillForm) forPerson = med.getPersonId();
                    if (binding == null) return;
                    showPeople();
                    if (fillForm) prefillData();
                    binding.btnSaveMed.setEnabled(true);
                }, e -> {
                    AppLog.error(TAG, "Medication to edit not found", e);
                    dismissAllowingStateLoss();
                }));
    }

    /**
     * The For row: You and each person added, as a pick list. Hidden while nobody is added, so the
     * sheet is as before. The note and the Save button name the chosen person.
     */
    private void showPeople() {
        if (binding == null) return;
        boolean known = forPerson.isEmpty();
        for (com.vitalflow.app.data.people.Person p : family) known |= p.id.equals(forPerson);
        if (!known) forPerson = "";
        binding.groupFor.setVisibility(family.isEmpty() ? View.GONE : View.VISIBLE);
        com.google.android.material.chip.ChipGroup group = binding.chipGroupFor;
        group.setOnCheckedStateChangeListener(null);
        group.removeAllViews();
        if (!family.isEmpty()) {
            LayoutInflater inflater = LayoutInflater.from(requireContext());
            addForChip(inflater, "", getString(R.string.family_you), com.vitalflow.app.ui.people.PersonLook.YOU);
            for (com.vitalflow.app.data.people.Person p : family) addForChip(inflater, p.id, p.firstName(), p.hue);
            group.setOnCheckedStateChangeListener((g, ids) -> {
                View chip = g.findViewById(g.getCheckedChipId());
                if (chip == null) return;
                forPerson = String.valueOf(chip.getTag());
                showForChoice();
            });
        }
        showForChoice();
    }

    private void addForChip(LayoutInflater inflater, String id, String label, String hue) {
        Chip chip = (Chip) inflater.inflate(R.layout.item_choice_chip, binding.chipGroupFor, false);
        chip.setId(View.generateViewId());
        chip.setTag(id);
        chip.setText(label);
        com.vitalflow.app.ui.lumen.ChoiceChips.tint(chip, com.vitalflow.app.ui.people.PersonLook.wash(hue));
        binding.chipGroupFor.addView(chip);
        if (id.equals(forPerson)) chip.setChecked(true);
    }

    /** The chosen person's first name, or null for you. */
    @Nullable
    private String forName() {
        for (com.vitalflow.app.data.people.Person p : family) if (p.id.equals(forPerson)) return p.firstName();
        return null;
    }

    private void showForChoice() {
        if (binding == null) return;
        String name = forName();
        binding.tvForNote.setVisibility(name != null ? View.VISIBLE : View.GONE);
        if (name != null) binding.tvForNote.setText(getString(R.string.med_for_note, name));
        showInteractionNote();
        showSaveText();
    }

    /** "Save for Mum" for someone else; otherwise the usual text. */
    private void showSaveText() {
        if (binding == null) return;
        String name = forName();
        if (medToEdit != null || (getArguments() != null && getArguments().getString(ARG_MED_ID) != null)) {
            binding.btnSaveMed.setText(R.string.add_med_update);
        } else if (scanIndex + 1 < scanQueue.size()) {
            binding.btnSaveMed.setText(R.string.add_med_save_next);
        } else if (name != null) {
            binding.btnSaveMed.setText(getString(R.string.med_save_for, name));
        } else {
            binding.btnSaveMed.setText(R.string.add_med_save);
        }
    }

    /** The interaction check runs only for a new medicine of yours, while you are shown, with AI on. */
    private boolean interactionCheckRuns() {
        boolean editing = medToEdit != null || (getArguments() != null && getArguments().getString(ARG_MED_ID) != null);
        return !editing && forPerson.isEmpty() && currentPerson.isYou() && AiConsent.isAllowed(requireContext());
    }

    /** Said only when the check will run. */
    private void showInteractionNote() {
        if (binding == null) return;
        binding.tvInteractionNote.setVisibility(interactionCheckRuns() ? View.VISIBLE : View.GONE);
    }

    private void showEditTitles() {
        binding.tvSheetTitle.setText(R.string.add_med_title_edit);
        binding.btnSaveMed.setText(R.string.add_med_update);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_FREQUENCY, frequency);
        outState.putString(STATE_DOSES, DoseSchedule.format(doses));
        outState.putString(STATE_START, DateKeys.day(startDate));
        if (endDate != null) outState.putString(STATE_END, DateKeys.day(endDate));
        outState.putString(STATE_RX_URI, savedPrescriptionUri);
        outState.putBoolean(STATE_MORE_FORMS, moreForms);
        outState.putString(STATE_FOR, forPerson);
        repeat.save(outState);
    }

    private void restoreState(Bundle state) {
        frequency = Math.max(1, state.getInt(STATE_FREQUENCY, 1));
        doses = DoseSchedule.resize(DoseSchedule.parse(state.getString(STATE_DOSES)), frequency);
        LocalDate start = DateKeys.parseDay(state.getString(STATE_START));
        startDate = start != null ? start : LocalDate.now();
        endDate = DateKeys.parseDay(state.getString(STATE_END));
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

    /** One capsule per dose ("Dose 1 · 8:00 AM"); tapping one changes that dose's time. */
    private void showDoses() {
        if (binding == null) return;
        binding.layoutDoseTimes.removeAllViews();
        DateTimeFormatter shown = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT);
        for (int i = 0; i < doses.size(); i++) {
            ItemDoseTimeBinding row = ItemDoseTimeBinding.inflate(getLayoutInflater(), binding.layoutDoseTimes, true);
            String label = getString(R.string.add_med_dose_label, i + 1);
            String at = DoseSchedule.time(doses.get(i)).format(shown);
            row.rowDoseTime.setText(getString(R.string.add_med_dose_chip, label, at));
            row.rowDoseTime.setContentDescription(getString(R.string.add_med_dose_row_description, i + 1, at));
            final int index = i;
            row.rowDoseTime.setOnClickListener(v -> pickDoseTime(index));
        }
    }

    private void pickDoseTime(int index) {
        LumenPickers.time(requireContext(), getChildFragmentManager(), PICK_TIME, R.string.add_med_dose_time_title,
                DoseSchedule.time(doses.get(index)), chosen -> {
                    if (binding == null || index >= doses.size()) return;
                    int picked = DoseSchedule.minutes(chosen);
                    if (picked != doses.get(index) && doses.contains(picked)) {
                        Toast.makeText(getContext(), R.string.add_med_dose_duplicate, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    List<Integer> updated = new ArrayList<>(doses);
                    updated.set(index, picked);
                    doses = DoseSchedule.parse(DoseSchedule.format(updated)); // back into day order
                    showDoses();
                });
    }

    private void showDatePicker(String type) {
        boolean end = "end".equals(type);
        LocalDate shown = end && endDate != null ? endDate : startDate;
        LumenPickers.date(getChildFragmentManager(), PICK_DATE, end ? R.string.add_med_ends : R.string.add_med_starts,
                shown, picked -> {
                    if (end) endDate = picked;
                    else startDate = picked;
                    showDates();
                });
    }

    private void showDates() {
        DateTimeFormatter format = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM);
        binding.tvStartDate.setText(startDate.format(format));
        binding.tvEndDate.setText(endDate == null ? getString(R.string.add_med_no_end) : endDate.format(format));
        // An end date, once set, can be taken away again.
        binding.btnNoEndDate.setVisibility(endDate == null ? View.GONE : View.VISIBLE);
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
        repeat.detach();
        binding = null;
    }
}