package com.vitalflow.app.ui.profile;

import com.vitalflow.app.data.people.PeopleRepository;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.NavController;
import androidx.navigation.Navigation;

import com.vitalflow.app.R;
import com.vitalflow.app.ui.lumen.Motion;
import com.vitalflow.app.data.account.MedicalId;
import com.vitalflow.app.data.account.LocalAccountData;
import com.vitalflow.app.data.repository.DataTransfer;
import com.vitalflow.app.data.repository.SyncRepository;
import com.vitalflow.app.databinding.FragmentProfileBinding;
import com.vitalflow.app.ui.lumen.StatusBarFit;
import com.vitalflow.app.diagnostics.CrashReporting;
import com.vitalflow.app.utils.DataImportHelper;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;
import io.reactivex.rxjava3.disposables.CompositeDisposable;

/**
 * Settings: the account ({@link AccountSection}), cloud backup ({@link BackupSection}) and
 * preferences ({@link PreferencesSection}), plus the report and the Excel restore.
 */
@AndroidEntryPoint
public class ProfileFragment extends Fragment {

    /** Implemented by the activity, which owns the app lock and its only prompt. */
    public interface Host {
        void onAppLockSwitchRequested(boolean turnOn);
    }

    private static final String EXCEL_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    @Inject PeopleRepository people;
    @Inject com.vitalflow.app.data.account.FocusAreas focusAreas;
    @Inject SyncRepository syncRepository;
    @Inject LocalAccountData localAccountData;
    @Inject DataTransfer dataTransfer;
    @Inject CrashReporting crashReporting;

    private FragmentProfileBinding binding;
    private SharedPreferences prefs;
    private final CompositeDisposable disposables = new CompositeDisposable();
    private ActivityResultLauncher<String> restoreLauncher;
    @Nullable private AccountSection account;
    @Nullable private BackupSection backup;
    @Nullable private PreferencesSection preferences;
    @Nullable private NotificationsSection notifications;

    // SharedPreferences holds its listeners weakly, so this one has to be a field.
    private final SharedPreferences.OnSharedPreferenceChangeListener lockSettingListener = (changed, key) -> {
        if ("biometric_enabled".equals(key) && preferences != null) preferences.showLockSwitch();
    };

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Motion.drillDown(this);
        restoreLauncher = registerForActivityResult(new ActivityResultContracts.GetContent(), this::restore);
        photoFlow = new ProfilePhotoFlow(this, savedInstanceState);
    }

    /** Home's avatar, long pressed, opens Settings with the photo menu. */
    public static final String ARG_OPEN_PHOTO_MENU = "open_photo_menu";
    private static final String KEY_PHOTO_MENU_SHOWN = "photo_menu_shown";
    private ProfilePhotoFlow photoFlow;
    private boolean photoMenuShown;

    void openPhotoMenu() {
        photoFlow.openMenu();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        photoFlow.saveState(outState);
        outState.putBoolean(KEY_PHOTO_MENU_SHOWN, photoMenuShown);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentProfileBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        prefs = requireContext().getSharedPreferences("vital_prefs", Context.MODE_PRIVATE);
        prefs.registerOnSharedPreferenceChangeListener(lockSettingListener);

        StatusBarFit.apply(binding.getRoot(), binding.settingsContent, binding.statusScrim, binding.scrollSettings, null);
        for (View heading : new View[]{binding.lblCloud, binding.lblReports, binding.lblAi, binding.lblHealth, binding.lblFamily, binding.lblEmergency, binding.lblNotifications, binding.lblPref,
                binding.lblPrivacy}) {
            ViewCompat.setAccessibilityHeading(heading, true);
        }

        binding.btnBack.setOnClickListener(v -> {
            NavController nav = Navigation.findNavController(v);
            if (!nav.popBackStack()) nav.navigate(R.id.homeFragment);
        });
        binding.cardViewReport.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.action_profile_to_report));
        binding.cardImport.setOnClickListener(v -> restoreLauncher.launch(EXCEL_TYPE));
        binding.rowMedicalId.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.action_profile_to_medicalId));
        binding.rowFocus.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.action_profile_to_focus));
        focusAreas.choice().observe(getViewLifecycleOwner(), choice -> {
            if (binding == null) return;
            java.util.List<String> names = new java.util.ArrayList<>();
            for (com.vitalflow.app.ui.focus.FocusLook look : com.vitalflow.app.ui.focus.FocusLook.values()) {
                if (choice.has(look.area)) names.add(getString(look.label));
            }
            // Reminders for areas turned off can't ring, so their part of Notifications hides.
            showNotificationArea(choice.has(com.vitalflow.app.data.account.FocusChoice.MEDICINES),
                    binding.lblNotifMeds, binding.rowExactAlarm, binding.rowDosesLeft, binding.btnDosesLeftTime);
            showNotificationArea(choice.has(com.vitalflow.app.data.account.FocusChoice.SLEEP),
                    binding.lblNotifSleep, binding.rowSleepReminder, binding.btnSleepReminderTime);
            showNotificationArea(choice.has(com.vitalflow.app.data.account.FocusChoice.CYCLE),
                    binding.lblNotifCycle, binding.rowPeriodComing, binding.btnPeriodTime, binding.rowFertile);
            showNotificationArea(choice.has(com.vitalflow.app.data.account.FocusChoice.HEART)
                            || choice.has(com.vitalflow.app.data.account.FocusChoice.WEIGHT),
                    binding.lblNotifReadings, binding.rowReadingCheck, binding.chipGroupReadingTypes);
            boolean fitnessOn = choice.has(com.vitalflow.app.data.account.FocusChoice.FITNESS);
            binding.rowFitnessSettings.setVisibility(fitnessOn ? View.VISIBLE : View.GONE);
            if (fitnessOn) {
                int goal = com.vitalflow.app.data.fitness.FitnessSettings.of(requireContext()).weekGoal();
                binding.tvFitnessSummary.setText(getResources().getQuantityString(R.plurals.fitness_goal_summary, goal, goal));
            }
            binding.tvFocusSummary.setText(!choice.chosen() ? getString(R.string.focus_settings_summary_all)
                    : names.isEmpty() ? getString(R.string.focus_settings_summary_none)
                    : android.icu.text.ListFormatter.getInstance().format(names));
        });
        binding.rowFitnessSettings.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.fitnessSettingsFragment));
        binding.rowFamily.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.action_profile_to_family));
        people.people().observe(getViewLifecycleOwner(), list -> {
            if (binding == null) return;
            java.util.List<String> names = new java.util.ArrayList<>();
            for (com.vitalflow.app.data.people.Person p : list) names.add(p.firstName());
            binding.tvFamilySummary.setText(names.isEmpty() ? getString(R.string.family_row_empty)
                    : android.icu.text.ListFormatter.getInstance().format(names));
        });

        account = new AccountSection(this, binding, syncRepository, localAccountData, dataTransfer);
        backup = new BackupSection(this, binding, syncRepository);
        preferences = new PreferencesSection(this, binding, crashReporting);
        notifications = new NotificationsSection(this, binding);
        photoFlow.attach(getViewLifecycleOwner(), binding.getRoot(), () -> {
            if (account != null) account.showPhoto();
        });
        if (savedInstanceState != null) photoMenuShown = savedInstanceState.getBoolean(KEY_PHOTO_MENU_SHOWN);
        if (!photoMenuShown && getArguments() != null && getArguments().getBoolean(ARG_OPEN_PHOTO_MENU)) {
            photoMenuShown = true;
            view.post(this::openPhotoMenu);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (backup != null) backup.resume();
        if (preferences != null) preferences.resume();
        showMedicalIdSummary();
    }

    /** "2 emergency contacts · B+", or what the page is for while it's empty. */
    private void showMedicalIdSummary() {
        if (binding == null) return;
        MedicalId id = MedicalId.load(requireContext());
        String text;
        if (id.contacts().isEmpty() && id.bloodType().isEmpty()) {
            text = getString(R.string.medical_id_row_empty);
        } else {
            String contacts = getResources().getQuantityString(R.plurals.medical_id_row_contacts,
                    id.contacts().size(), id.contacts().size());
            text = id.bloodType().isEmpty() ? contacts : getString(R.string.medical_id_row_with_blood, contacts, id.bloodType());
        }
        binding.tvMedicalIdSummary.setText(text);
    }

    @Override
    public void onPause() {
        super.onPause();
        if (backup != null) backup.pause();
    }

    /**
     * Hides a focus area's reminders; shown again, each part as it was (a time button only shows
     * while its switch is on), when the area is turned back on.
     */
    private static void showNotificationArea(boolean on, View... views) {
        for (View v : views) {
            Object kept = v.getTag(R.id.tag_yours_visibility);
            if (!on) {
                if (kept == null) v.setTag(R.id.tag_yours_visibility, v.getVisibility());
                v.setVisibility(View.GONE);
            } else if (kept != null) {
                v.setVisibility((Integer) kept);
                v.setTag(R.id.tag_yours_visibility, null);
            }
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        disposables.clear();
        prefs.unregisterOnSharedPreferenceChangeListener(lockSettingListener);
        if (account != null) account.release();
        if (backup != null) backup.release();
        if (preferences != null) preferences.release();
        if (notifications != null) notifications.release();
        photoFlow.detach();
        account = null;
        backup = null;
        preferences = null;
        notifications = null;
        binding = null;
    }

    SharedPreferences prefs() {
        return prefs;
    }

    CompositeDisposable disposables() {
        return disposables;
    }

    /** Restores the data in a chosen Excel export. */
    private void restore(@Nullable Uri file) {
        if (file == null || !isAdded()) return;
        Toast.makeText(requireContext(), R.string.settings_restore_working, Toast.LENGTH_SHORT).show();
        dataTransfer.restore(requireContext(), file, new DataImportHelper.ImportCallback() {
            @Override
            public void onSuccess(int itemsRestored) {
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> Toast.makeText(requireContext(),
                        DataImportHelper.doneMessage(requireContext(), itemsRestored), Toast.LENGTH_LONG).show());
            }

            @Override
            public void onError(String error) {
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> Toast.makeText(requireContext(),
                        getString(R.string.settings_restore_failed, error), Toast.LENGTH_LONG).show());
            }
        });
    }
}
