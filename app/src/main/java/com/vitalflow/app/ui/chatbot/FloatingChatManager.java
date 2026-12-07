package com.vitalflow.app.ui.chatbot;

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
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.vitalflow.app.R;
import com.vitalflow.app.ai.safety.AiException;
import com.vitalflow.app.ai.safety.AiFeedback;
import com.vitalflow.app.ai.safety.AiTask;
import com.vitalflow.app.ai.safety.EmergencyCheck;
import com.vitalflow.app.data.entity.gemini.ChatMessage;
import com.vitalflow.app.data.repository.GeminiRepository;
import com.vitalflow.app.databinding.DialogAiReportBinding;
import com.vitalflow.app.enums.UploadType;
import com.vitalflow.app.privacy.AiNotAllowedException;
import com.vitalflow.app.ui.privacy.AiConsentSheet;

public class FloatingChatManager {

    private final AppCompatActivity activity;
    private final GeminiRepository geminiRepository;
    private final AiFeedback aiFeedback;

    // UI Components
    private FrameLayout overlayRoot;
    private CardView chatWindow;
    private RecyclerView rvChat;
    private EditText etInput;
    private ImageButton btnAttach, btnClose;
    private FloatingActionButton btnSend;
    private FrameLayout attachmentPreviewContainer;
    private ImageView imgAttachmentPreview;
    private ImageButton btnCloseAttachment;

    private ChatAdapter adapter;
    private boolean isChatOpen = false;

    /** Where the window grows from and shrinks back to: the AI orb in the dock. */
    private int revealX, revealY;

    private boolean shouldShow = true;

    // Attachment State
    private Uri selectedFileUri;
    private final ActivityResultLauncher<PickVisualMediaRequest> pickMedia;

    // Back press callback
    private OnBackPressedCallback backCallback;

    public FloatingChatManager(AppCompatActivity activity, GeminiRepository geminiRepository, AiFeedback aiFeedback) {
        this.activity = activity;
        this.geminiRepository = geminiRepository;
        this.aiFeedback = aiFeedback;

        // Initialize Android Photo Picker (No Permissions Needed!)
        pickMedia = activity.registerForActivityResult(
                new ActivityResultContracts.PickVisualMedia(),
                uri -> {
                    if (uri != null) {
                        setAttachment(uri);
                    }
                }
        );

        setupBackPressHandler();
    }

    private void setupBackPressHandler() {
        backCallback = new OnBackPressedCallback(false) { // Initially disabled
            @Override
            public void handleOnBackPressed() {
                closeChatWindow();
            }
        };
        activity.getOnBackPressedDispatcher().addCallback(activity, backCallback);
    }

    public void setVisibility(boolean visible) {
        this.shouldShow = visible;
        if (overlayRoot != null) {
            overlayRoot.setVisibility(visible ? View.VISIBLE : View.GONE);
        }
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
        chatWindow = root.findViewById(R.id.chatWindow);
        rvChat = root.findViewById(R.id.rvChatMessages);
        etInput = root.findViewById(R.id.etChatMessage);
        btnAttach = root.findViewById(R.id.btnAttach);
        btnClose = root.findViewById(R.id.btnCloseChat);
        btnSend = root.findViewById(R.id.btnSendChat);
        attachmentPreviewContainer = root.findViewById(R.id.attachmentPreviewContainer);
        imgAttachmentPreview = root.findViewById(R.id.imgAttachmentPreview);
        btnCloseAttachment = root.findViewById(R.id.btnCloseAttachment);

        overlayRoot.setVisibility(shouldShow ? View.VISIBLE : View.GONE);
    }

    private void setupChatLogic() {
        // RecyclerView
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
        });
        rvChat.setLayoutManager(new LinearLayoutManager(activity));
        rvChat.setAdapter(adapter);
        adapter.addMessage(new ChatMessage("Hello! I am VitalBot. How can I help you today?", false, UploadType.TEXT));

        // Click Listeners
        btnClose.setOnClickListener(v -> closeChatWindow());

        btnAttach.setOnClickListener(v ->
                pickMedia.launch(new PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                        .build())
        );

        btnCloseAttachment.setOnClickListener(v -> clearAttachment());

        btnSend.setOnClickListener(v -> {
            String text = etInput.getText().toString().trim();
            if (text.isEmpty() && selectedFileUri == null) return;

            Uri attachment = selectedFileUri;
            // Nothing goes to Gemini without the user's yes.
            AiConsentSheet.ensure(activity.getSupportFragmentManager(), activity, activity,
                    () -> sendMessage(text, attachment));
        });
    }

    private void sendMessage(String text, Uri imageUri) {
        ChatMessage userMsg = new ChatMessage(text, true, imageUri != null ? UploadType.IMAGE : UploadType.TEXT);
        if (imageUri != null) userMsg.setImageUri(imageUri);
        adapter.addMessage(userMsg);
        rvChat.smoothScrollToPosition(adapter.getItemCount() - 1);

        etInput.setText("");
        clearAttachment();
        hideKeyboard();

        // A possible emergency gets the emergency card straight away, and nothing is sent to the AI
        // (docs/AI_SAFETY.md §3).
        EmergencyCheck.Kind emergency = EmergencyCheck.of(text);
        if (emergency != EmergencyCheck.Kind.NONE) {
            adapter.addMessage(ChatMessage.emergency(emergency));
            rvChat.postDelayed(() -> rvChat.smoothScrollToPosition(adapter.getItemCount() - 1), 150);
            return;
        }

        ChatMessage loadingMsg = new ChatMessage("", false, UploadType.TEXT);
        loadingMsg.setLoading(true);
        adapter.addMessage(loadingMsg);

        rvChat.postDelayed(() -> {
            rvChat.smoothScrollToPosition(adapter.getItemCount() - 1);
        }, 150);

        geminiRepository.sendMessage(text, imageUri, new GeminiRepository.GeminiCallback() {
            @Override
            public void onSuccess(String response) {
                adapter.removeLoading();
                adapter.addMessage(ChatMessage.aiReply(response));
                rvChat.smoothScrollToPosition(adapter.getItemCount() - 1);
            }

            @Override
            public void onError(Throwable t) {
                adapter.removeLoading();
                if (t instanceof AiException && ((AiException) t).emergency != null) {
                    adapter.addMessage(ChatMessage.emergency(((AiException) t).emergency));
                    rvChat.smoothScrollToPosition(adapter.getItemCount() - 1);
                } else if (t instanceof AiNotAllowedException) {
                    Toast.makeText(activity, R.string.ai_off_message, Toast.LENGTH_SHORT).show();
                } else if (t instanceof SecurityException) {
                    Toast.makeText(activity, AiException.messageFor(t), Toast.LENGTH_SHORT).show();
                    GeminiKeyBottomSheet sheet = new GeminiKeyBottomSheet();
                    sheet.show(activity.getSupportFragmentManager(), "GeminiKey");
                } else {
                    adapter.addMessage(new ChatMessage(AiException.messageFor(t), false, UploadType.TEXT));
                    rvChat.smoothScrollToPosition(adapter.getItemCount() - 1);
                }
            }
        });
    }

    /** "Report a problem" on an AI reply: a reason, and the reply only if the person includes it. */
    @SuppressLint("InflateParams")
    private void showReportDialog(ChatMessage message) {
        DialogAiReportBinding report = DialogAiReportBinding.inflate(activity.getLayoutInflater());
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.ai_report_title)
                .setView(report.getRoot())
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.ai_report_send, (d, w) -> {
                    int id = report.groupReason.getCheckedRadioButtonId();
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

    // --- HELPER METHODS ---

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

    /** Opens the chat, growing out of {@code origin} (the AI orb). */
    public void open(View origin) {
        if (isChatOpen || chatWindow == null) return;
        int[] from = new int[2];
        int[] window = new int[2];
        origin.getLocationOnScreen(from);
        chatWindow.getLocationOnScreen(window);
        revealX = from[0] - window[0] + origin.getWidth() / 2;
        revealY = from[1] - window[1] + origin.getHeight() / 2;
        float radius = (float) Math.hypot(chatWindow.getWidth(), chatWindow.getHeight());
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
        isChatOpen = false;
        backCallback.setEnabled(false);
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
        imm.hideSoftInputFromWindow(etInput.getWindowToken(), 0);
    }
}
