package com.vitalflow.app.ai.safety;

import com.vitalflow.app.utils.AppLog;


import androidx.annotation.Nullable;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

import javax.inject.Inject;
import javax.inject.Singleton;

/**
 * 👍/👎 and "Report a problem" on AI replies (docs/AI_SAFETY.md §6). Saved under the person's own
 * account ({@code users/<uid>/ai_feedback}), so it is deleted with the account. The person's question
 * is never saved; the AI's reply is saved only with a report, and only when they choose to include
 * it.
 */
@Singleton
public class AiFeedback {

    public static final String COLLECTION = "ai_feedback";

    public enum Rating { UP, DOWN, REPORT }

    @Inject
    public AiFeedback() {
    }

    public void send(AiTask task, Rating rating, @Nullable String reason, @Nullable String reply, String model) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;
        Map<String, Object> doc = document(task, rating, reason, reply, model);
        doc.put("createdAt", FieldValue.serverTimestamp());
        FirebaseFirestore.getInstance().collection("users").document(user.getUid()).collection(COLLECTION)
                .add(doc)
                .addOnFailureListener(e -> AppLog.error("AiFeedback", "Couldn't save feedback", e));
    }

    static Map<String, Object> document(AiTask task, Rating rating, @Nullable String reason,
                                        @Nullable String reply, String model) {
        Map<String, Object> d = new HashMap<>();
        d.put("feature", task.key);
        d.put("rating", rating.name().toLowerCase(java.util.Locale.ROOT));
        d.put("model", model);
        d.put("policyVersion", AiPolicy.VERSION);
        if (reason != null) d.put("reason", reason);
        if (reply != null) d.put("reply", reply);
        return d;
    }
}
