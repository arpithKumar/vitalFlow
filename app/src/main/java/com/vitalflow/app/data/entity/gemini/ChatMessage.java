package com.vitalflow.app.data.entity.gemini;

import android.net.Uri;

import com.vitalflow.app.ai.safety.EmergencyCheck;
import com.vitalflow.app.enums.UploadType;

public class ChatMessage {

    private String id;
    private String text;
    private boolean isUser;
    private UploadType type;
    private Uri imageUri;
    private boolean isLoading;
    /** True for a reply written by the AI: it shows the notice and feedback buttons. */
    private boolean fromAi;
    /** Set when an emergency was spotted: the emergency card is shown instead of a reply. */
    private EmergencyCheck.Kind emergency;
    /** 1 = 👍, -1 = 👎, 0 = no rating yet. */
    private int rating;
    /** A tab the message offers to open (e.g. Meds under today's doses), or 0. */
    private int openTab;

    public ChatMessage(String text, boolean isUser, UploadType type) {
        this.id = String.valueOf(System.currentTimeMillis());
        this.text = text;
        this.isUser = isUser;
        this.type = type;
        this.isLoading = false;
    }

    public void setImageUri(Uri uri) {
        this.imageUri = uri;
    }

    public String getText() {
        return text;
    }

    public boolean isUser() {
        return isUser;
    }

    public UploadType getType() {
        return type;
    }

    public Uri getImageUri() {
        return imageUri;
    }

    public static ChatMessage aiReply(String text) {
        ChatMessage m = new ChatMessage(text, false, UploadType.TEXT);
        m.fromAi = true;
        return m;
    }

    public static ChatMessage emergency(EmergencyCheck.Kind kind) {
        ChatMessage m = new ChatMessage("", false, UploadType.TEXT);
        m.emergency = kind;
        return m;
    }

    /** A message written by the app itself (not the AI) that offers to open a tab. */
    public static ChatMessage fromApp(String text, int openTab) {
        ChatMessage m = new ChatMessage(text, false, UploadType.TEXT);
        m.openTab = openTab;
        return m;
    }

    public int getOpenTab() {
        return openTab;
    }

    public boolean isFromAi() {
        return fromAi;
    }

    public EmergencyCheck.Kind getEmergency() {
        return emergency;
    }

    public int getRating() {
        return rating;
    }

    public void setRating(int rating) {
        this.rating = rating;
    }

    public boolean isLoading() {
        return isLoading;
    }

    public void setLoading(boolean loading) {
        isLoading = loading;
    }
}
