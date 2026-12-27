package com.vitalflow.app.ui.chatbot;

import com.vitalflow.app.data.people.Person;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.annotation.SuppressLint;
import android.content.Context;
import android.net.Uri;
import android.view.View;
import android.view.ViewAnimationUtils;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.vitalflow.app.R;
import com.vitalflow.app.ai.safety.AiException;
import com.vitalflow.app.ai.safety.AiFeedback;
import com.vitalflow.app.ai.safety.AiTask;
import com.vitalflow.app.ai.safety.EmergencyCheck;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.entity.gemini.ChatMessage;
import com.vitalflow.app.data.repository.CycleRepository;
import com.vitalflow.app.data.repository.DailyHealthRepository;
import com.vitalflow.app.data.repository.GeminiRepository;
import com.vitalflow.app.data.repository.MedicationRepository;
import com.vitalflow.app.data.repository.VitalsRepository;
import com.vitalflow.app.databinding.DialogAiReportBinding;
import com.vitalflow.app.enums.UploadType;
import com.vitalflow.app.privacy.AiNotAllowedException;
import com.vitalflow.app.ui.lumen.ChoiceChips;
import com.vitalflow.app.ui.main.TabSwitcher;
import com.vitalflow.app.ui.privacy.AiConsentSheet;
import com.vitalflow.app.utils.AppLog;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

/**
 * VitalFlow Assistant: the chat panel opened from the AI orb. Messages typed by the person go to
 * Gemini through GeminiRepository (consent, safety rules, emergency check). Two quick prompts:
 * "Meds due today" is answered by the app from the schedule, without the AI; "Summarise my week"
 * sends the last 7 days' numbers (no name, no medication names) with the request.
 */
public class FloatingChatManager {

    private static final String TAG = "AssistantChat";
    /** The request sent with the week's numbers; the rules (AiPolicy) still apply on top. */
    private static final String WEEK_REQUEST = "Summarise my last 7 days from these logs in a few short "
            + "sentences: what went well, what is missing, and one small thing to try. Use only these numbers.\n\n";

    private final AppCompatActivity activity;
    private final GeminiRepository geminiRepository;
    private final AiFeedback aiFeedback;
    private final DailyHealthRepository days;
    private final MedicationRepository medications;
    private final VitalsRepository vitals;
    private final CycleRepository cycle;
    private final CompositeDisposable disposables = new CompositeDisposable();

    private View overlayRoot;
    private View scrim;
    private View chatWindow;
    private RecyclerView rvChat;
    private EditText etInput;
    private View attachmentPreviewContainer;
    private ImageView imgAttachmentPreview;

    private ChatAdapter adapter;
    private boolean isChatOpen = false;
    private boolean shouldShow = true;
    /** Where the panel grows from and shrinks back to: the AI orb in the dock. */
    private int revealX, revealY;

    private Uri selectedFileUri;
    private final ActivityResultLauncher<PickVisualMediaRequest> pickMedia;
    private final OnBackPressedCallback backCallback;

    public FloatingChatManager(AppCompatActivity activity, GeminiRepository geminiRepository, AiFeedback aiFeedback,
                               DailyHealthRepository days, MedicationRepository medications,
                               VitalsRepository vitals, CycleRepository cycle) {
        this.activity = activity;
        this.geminiRepository = geminiRepository;
        this.aiFeedback = aiFeedback;
        this.days = days;
        this.medications = medications;
        this.vitals = vitals;
        this.cycle = cycle;

        // The system photo picker: no storage permission needed.
        pickMedia = activity.registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
            if (uri != null) setAttachment(uri);
        });
        backCallback = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                closeChatWindow();
            }
        };
        activity.getOnBackPressedDispatcher().addCallback(activity, backCallback);
        activity.getLifecycle().addObserver(new DefaultLifecycleObserver() {
            @Override
            public void onDestroy(@NonNull LifecycleOwner owner) {
                disposables.clear();
            }
        });
    }

    public void setVisibility(boolean visible) {
        this.shouldShow = visible;
        if (overlayRoot != null) overlayRoot.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (!visible && isChatOpen) closeChatWindow();
    }

    public void attachToActivity() {
        ViewGroup rootView = activity.findViewById(android.R.id.content);
        View overlayView = activity.getLayoutInflater().inflate(R.layout.layout_floating_chat, rootView, false);
        rootView.addView(overlayView);
        initViews(overlayView);
        setupChatLogic();
    }

    private void initViews(View root) {
        overlayRoot = root.findViewById(R.id.chatOverlayRoot);
        scrim = root.findViewById(R.id.chatScrim);
        chatWindow = root.findViewById(R.id.chatWindow);
        rvChat = root.findViewById(R.id.rvChatMessages);
        etInput = root.findViewById(R.id.etChatMessage);
        attachmentPreviewContainer = root.findViewById(R.id.attachmentPreviewContainer);
        imgAttachmentPreview = root.findViewById(R.id.imgAttachmentPreview);
        overlayRoot.setVisibility(shouldShow ? View.VISIBLE : View.GONE);
        // The panel starts below the status bar plus a gap (the scrim shows there), and the keyboard
        // or the system navigation pushes its input row up.
        int gap = activity.getResources().getDimensionPixelSize(R.dimen.chat_top_gap);
        int bottomPad = chatWindow.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(overlayRoot, (v, insets) -> {
            int top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
            int bottom = insets.getInsets(WindowInsetsCompat.Type.ime() | WindowInsetsCompat.Type.navigationBars()).bottom;
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) chatWindow.getLayoutParams();
            if (lp.topMargin != top + gap) {
                lp.topMargin = top + gap;
                chatWindow.setLayoutParams(lp);
            }
            chatWindow.setPadding(chatWindow.getPaddingLeft(), chatWindow.getPaddingTop(),
                    chatWindow.getPaddingRight(), bottomPad + bottom);
            return insets;
        });
        // Added after the window shared its insets: ask for them again.
        ViewCompat.requestApplyInsets(overlayRoot);
    }

    private void setupChatLogic() {
        adapter = new ChatAdapter(new ChatAdapter.Feedback() {
            @Override
            public void onRated(ChatMessage message, int rating) {
                aiFeedback.send(AiTask.CHAT, rating > 0 ? AiFeedback.Rating.UP : AiFeedback.Rating.DOWN,
                        null, null, geminiRepository.currentModel());
                Toast.makeText(activity, R.string.ai_feedback_thanks, Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onReport(ChatMessage message) {
                showReportDialog(message);
            }

            @Override
            public void onOpenTab(int tabId) {
                closeChatWindow();
                if (activity instanceof TabSwitcher) ((TabSwitcher) activity).openTab(tabId);
            }
        });
        rvChat.setLayoutManager(new LinearLayoutManager(activity));
        rvChat.setAdapter(adapter);
        adapter.addMessage(new ChatMessage(greeting(), false, UploadType.TEXT));

        View root = overlayRoot;
        root.findViewById(R.id.btnCloseChat).setOnClickListener(v -> closeChatWindow());
        scrim.setOnClickListener(v -> closeChatWindow());
        root.findViewById(R.id.btnAttach).setOnClickListener(v ->
                pickMedia.launch(new PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                        .build()));
        root.findViewById(R.id.btnCloseAttachment).setOnClickListener(v -> clearAttachment());
        root.findViewById(R.id.btnSendChat).setOnClickListener(v -> {
            String text = etInput.getText().toString().trim();
            if (text.isEmpty() && selectedFileUri == null) return;
            Uri attachment = selectedFileUri;
            // A possible emergency never goes to Gemini, so its card shows without the AI question first.
            if (EmergencyCheck.of(text) != EmergencyCheck.Kind.NONE) {
                sendMessage(text, attachment);
                return;
            }
            // Nothing goes to Gemini without the person's yes.
            AiConsentSheet.ensure(activity.getSupportFragmentManager(), activity, activity,
                    () -> sendMessage(text, attachment));
        });
        root.findViewById(R.id.chipMedsToday).setOnClickListener(v -> answerMedsToday());
        root.findViewById(R.id.chipSummariseWeek).setOnClickListener(v ->
                AiConsentSheet.ensure(activity.getSupportFragmentManager(), activity, activity, this::summariseWeek));
    }

    /** "Hi Arpit! …" with the first name when there is one. */
    private String greeting() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        String name = user != null ? user.getDisplayName() : null;
        if (name == null || name.trim().isEmpty()) {
            name = activity.getSharedPreferences("vital_prefs", Context.MODE_PRIVATE).getString("onboard_name", "");
        }
        if (name == null || name.trim().isEmpty()) return activity.getString(R.string.chat_greeting);
        return activity.getString(R.string.chat_greeting_named, name.trim().split("\\s+")[0]);
    }

    // --- Messages ---

    private void sendMessage(String text, Uri imageUri) {
        ChatMessage userMsg = new ChatMessage(text, true, imageUri != null ? UploadType.IMAGE : UploadType.TEXT);
        if (imageUri != null) userMsg.setImageUri(imageUri);
        show(userMsg);
        etInput.setText("");
        clearAttachment();
        hideKeyboard();

        // A possible emergency gets the emergency card straight away, and nothing is sent to the AI
        // (docs/AI_SAFETY.md §3).
        EmergencyCheck.Kind emergency = EmergencyCheck.of(text);
        if (emergency != EmergencyCheck.Kind.NONE) {
            show(ChatMessage.emergency(emergency));
            return;
        }
        askWithLogs(text, imageUri);
    }

    /**
     * Sends a typed question with the person's own logs (ChatLogs: numbers, medicine names, readings,
     * cycle day; no name or account details), so "how was my mood?" can be answered. If the logs
     * can't be read, the question still goes, on its own.
     */
    void askWithLogs(String text, @Nullable Uri imageUri) {
        thinking();
        LocalDateTime now = LocalDateTime.now();
        disposables.add(Single.zip(days.lastSevenDaysOf(Person.YOU), medications.allOnceOf(Person.YOU),
                        medications.historyOf(Person.YOU), vitals.allOnceOf(Person.YOU), cycle.allOnceOf(Person.YOU), (week, meds, history, readings, periods) -> {
                    ChatLogs.Data d = new ChatLogs.Data();
                    d.today = now.toLocalDate();
                    d.now = now;
                    d.week = week;
                    d.doses = DosesToday.of(meds, now);
                    d.history = history;
                    d.vitals = readings;
                    d.periods = periods;
                    d.focus = com.vitalflow.app.data.account.FocusAreas.read(activity);
                    return ChatLogs.text(d) + training(d.focus, d.today);
                })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(logs -> send(text, imageUri, logs), e -> {
                    AppLog.error(TAG, "Logs for the chat not read", e);
                    send(text, imageUri, null);
                }));
    }

    /** Sends to Gemini with a "thinking" bubble until the reply arrives. */
    private void ask(String prompt, Uri imageUri) {
        thinking();
        send(prompt, imageUri, null);
    }

    private void thinking() {
        ChatMessage loadingMsg = new ChatMessage("", false, UploadType.TEXT);
        loadingMsg.setLoading(true);
        show(loadingMsg);
    }

    private void send(String prompt, @Nullable Uri imageUri, @Nullable String logs) {
        geminiRepository.sendMessage(prompt, imageUri, logs, new GeminiRepository.GeminiCallback() {
            @Override
            public void onSuccess(String response) {
                adapter.removeLoading();
                show(ChatMessage.aiReply(response));
            }

            @Override
            public void onError(Throwable t) {
                adapter.removeLoading();
                if (t instanceof AiException && ((AiException) t).emergency != null) {
                    show(ChatMessage.emergency(((AiException) t).emergency));
                } else if (t instanceof AiNotAllowedException) {
                    Toast.makeText(activity, R.string.ai_off_message, Toast.LENGTH_SHORT).show();
                } else if (t instanceof SecurityException) {
                    Toast.makeText(activity, AiException.messageFor(t), Toast.LENGTH_SHORT).show();
                    new GeminiKeyBottomSheet().show(activity.getSupportFragmentManager(), "GeminiKey");
                } else {
                    show(new ChatMessage(AiException.messageFor(t), false, UploadType.TEXT));
                }
            }
        });
    }

    /** Today's doses from the schedule: exact, and nothing leaves the phone. */
    private void answerMedsToday() {
        show(new ChatMessage(activity.getString(R.string.chat_suggest_meds), true, UploadType.TEXT));
        disposables.add(medications.allOnceOf(Person.YOU)
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(meds -> show(ChatMessage.fromApp(medsText(meds), R.id.medsFragment)),
                        e -> AppLog.error(TAG, "Today's doses not read", e)));
    }

    private String medsText(List<Medication> meds) {
        List<DosesToday.Dose> doses = DosesToday.of(meds, LocalDateTime.now());
        if (doses.isEmpty()) return activity.getString(R.string.chat_meds_none);
        DateTimeFormatter clock = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT);
        StringBuilder out = new StringBuilder(activity.getString(R.string.chat_meds_header));
        for (DosesToday.Dose d : doses) {
            String dosage = d.dosage() != null && !d.dosage().isEmpty() ? " " + d.dosage() : "";
            int status = switch (d.status()) {
                case TAKEN -> R.string.chat_dose_taken;
                case OVERDUE -> R.string.chat_dose_overdue;
                case DUE -> R.string.chat_dose_due;
            };
            out.append('\n').append(activity.getString(R.string.chat_dose_line,
                    d.time().format(clock), d.name() + dosage, activity.getString(status)));
        }
        return out.toString();
    }

    /**
     * Your workouts (FitnessForAi: names of workouts and exercises, sets, weights; nothing else), only
     * while Fitness is one of your focus areas. Read on the background thread that calls it.
     */
    private String training(com.vitalflow.app.data.account.FocusChoice focus, LocalDate today) {
        if (!focus.has(com.vitalflow.app.data.account.FocusChoice.FITNESS)) return "";
        com.vitalflow.app.data.fitness.FitnessDao dao = dagger.hilt.android.EntryPointAccessors
                .fromApplication(activity.getApplicationContext(), com.vitalflow.app.widget.WidgetEntryPoint.class).getFitnessDao();
        return "\nTraining:\n" + com.vitalflow.app.data.fitness.FitnessForAi.text(
                dao.getWorkoutsSync(Person.YOU).blockingGet(), dao.getAllSetsSync(Person.YOU).blockingGet(),
                com.vitalflow.app.data.fitness.FitnessSettings.of(activity).weekGoal(), today, java.time.ZoneId.systemDefault());
    }

    /** The last 7 days' numbers go with the request; the person sees only what they asked. */
    private void summariseWeek() {
        show(new ChatMessage(activity.getString(R.string.chat_suggest_week), true, UploadType.TEXT));
        LocalDate today = LocalDate.now();
        disposables.add(Single.zip(days.lastSevenDaysOf(Person.YOU), medications.allOnceOf(Person.YOU), (week, meds) -> {
                    int taken = 0, due = 0;
                    for (DosesToday.Dose d : DosesToday.of(meds, LocalDateTime.now())) {
                        due++;
                        if (d.status() == DosesToday.Status.TAKEN) taken++;
                    }
                    com.vitalflow.app.data.account.FocusChoice focus = com.vitalflow.app.data.account.FocusAreas.read(activity);
                    return WeekForAi.text(week, today, taken, due, focus) + training(focus, today);
                })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(data -> ask(WEEK_REQUEST + data, null),
                        e -> AppLog.error(TAG, "Week not read", e)));
    }

    private void show(ChatMessage message) {
        adapter.addMessage(message);
        rvChat.postDelayed(() -> rvChat.smoothScrollToPosition(Math.max(0, adapter.getItemCount() - 1)), 120);
    }

    /** "Report a problem" on an AI reply: a reason, and the reply only if the person includes it. */
    @SuppressLint("InflateParams")
    private void showReportDialog(ChatMessage message) {
        DialogAiReportBinding report = DialogAiReportBinding.inflate(activity.getLayoutInflater());
        for (int chip : new int[]{R.id.reasonHarmful, R.id.reasonWrong, R.id.reasonUnhelpful, R.id.reasonOther}) {
            ChoiceChips.tint(report.getRoot().findViewById(chip), R.color.lumen_wash_amber);
        }
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.ai_report_title)
                .setView(report.getRoot())
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.ai_report_send, (d, w) -> {
                    int id = report.groupReason.getCheckedChipId();
                    String reason = id == R.id.reasonWrong ? "wrong"
                            : id == R.id.reasonUnhelpful ? "unhelpful"
                            : id == R.id.reasonOther ? "other" : "harmful";
                    aiFeedback.send(AiTask.CHAT, AiFeedback.Rating.REPORT, reason,
                            report.checkIncludeReply.isChecked() ? message.getText() : null,
                            geminiRepository.currentModel());
                    Toast.makeText(activity, R.string.ai_feedback_thanks, Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    // --- Attachment ---

    private void setAttachment(Uri uri) {
        this.selectedFileUri = uri;
        attachmentPreviewContainer.setVisibility(View.VISIBLE);
        Glide.with(activity).load(uri).into(imgAttachmentPreview);
    }

    private void clearAttachment() {
        this.selectedFileUri = null;
        attachmentPreviewContainer.setVisibility(View.GONE);
        imgAttachmentPreview.setImageDrawable(null);
    }

    // --- Open and close ---

    /** Opens the chat, growing out of {@code origin} (the AI orb). */
    /** Opens the chat from {@code origin} and asks {@code question} as if typed (voice questions). */
    public void openAndAsk(View origin, String question) {
        open(origin);
        sendMessage(question, null);
    }

    public void open(View origin) {
        if (isChatOpen || chatWindow == null) return;
        int[] from = new int[2];
        int[] window = new int[2];
        origin.getLocationOnScreen(from);
        chatWindow.getLocationOnScreen(window);
        revealX = from[0] - window[0] + origin.getWidth() / 2;
        revealY = from[1] - window[1] + origin.getHeight() / 2;
        float radius = (float) Math.hypot(chatWindow.getWidth(), chatWindow.getHeight());
        scrim.setVisibility(View.VISIBLE);
        scrim.animate().alpha(0.35f).setDuration(250).start();
        chatWindow.setVisibility(View.VISIBLE);
        Animator anim = ViewAnimationUtils.createCircularReveal(chatWindow, revealX, revealY, 0f, radius);
        anim.setDuration(300);
        anim.start();
        isChatOpen = true;
        // Back closes the chat first (it used to leave the screen behind it).
        backCallback.setEnabled(true);
    }

    private void closeChatWindow() {
        if (!isChatOpen) return;
        hideKeyboard();
        float radius = (float) Math.hypot(chatWindow.getWidth(), chatWindow.getHeight());
        Animator anim = ViewAnimationUtils.createCircularReveal(chatWindow, revealX, revealY, radius, 0f);
        anim.setDuration(300);
        anim.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                chatWindow.setVisibility(View.INVISIBLE);
            }
        });
        anim.start();
        scrim.animate().alpha(0f).setDuration(250).withEndAction(() -> scrim.setVisibility(View.GONE)).start();
        isChatOpen = false;
        backCallback.setEnabled(false);
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
        imm.hideSoftInputFromWindow(etInput.getWindowToken(), 0);
    }
}
