package com.vitalflow.app.ui.chatbot;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.airbnb.lottie.LottieAnimationView;
import com.bumptech.glide.Glide;
import com.google.android.material.button.MaterialButton;
import com.bumptech.glide.load.MultiTransformation;
import com.bumptech.glide.load.resource.bitmap.CenterCrop;
import com.bumptech.glide.load.resource.bitmap.RoundedCorners;
import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.gemini.ChatMessage;
import com.vitalflow.app.databinding.ItemChatEmergencyBinding;
import com.vitalflow.app.ui.safety.EmergencyCard;

import java.util.ArrayList;
import java.util.List;

public class ChatAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private static final int VIEW_TYPE_USER = 1;
    private static final int VIEW_TYPE_BOT = 2;
    private static final int VIEW_TYPE_EMERGENCY = 3;
    private final List<ChatMessage> messages = new ArrayList<>();
    private final Feedback feedback;

    /** Feedback on an AI reply (docs/AI_SAFETY.md §6), and the tab a message offers to open. */
    public interface Feedback {
        void onRated(ChatMessage message, int rating);

        void onReport(ChatMessage message);

        void onOpenTab(int tabId);
    }

    public ChatAdapter(Feedback feedback) {
        this.feedback = feedback;
    }

    public void addMessage(ChatMessage message) {
        messages.add(message);
        notifyItemInserted(messages.size() - 1);
    }

    public void removeLoading() {
        // Find the last message (usually the loading one) and remove if it is marked loading
        if (!messages.isEmpty()) {
            int lastIndex = messages.size() - 1;
            if (messages.get(lastIndex).isLoading()) {
                messages.remove(lastIndex);
                notifyItemRemoved(lastIndex);
            }
        }
    }

    @Override
    public int getItemViewType(int position) {
        ChatMessage m = messages.get(position);
        if (m.getEmergency() != null) return VIEW_TYPE_EMERGENCY;
        return m.isUser() ? VIEW_TYPE_USER : VIEW_TYPE_BOT;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == VIEW_TYPE_USER) {
            return new UserViewHolder(inflater.inflate(R.layout.item_chat_user, parent, false));
        } else if (viewType == VIEW_TYPE_EMERGENCY) {
            return new EmergencyViewHolder(ItemChatEmergencyBinding.inflate(inflater, parent, false));
        } else {
            return new BotViewHolder(inflater.inflate(R.layout.item_chat_bot, parent, false));
        }
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        ChatMessage message = messages.get(position);
        if (holder instanceof UserViewHolder) {
            ((UserViewHolder) holder).bind(message);
        } else if (holder instanceof BotViewHolder) {
            ((BotViewHolder) holder).bind(message);
        } else if (holder instanceof EmergencyViewHolder) {
            EmergencyCard.bind(((EmergencyViewHolder) holder).binding.emergencyCard, message.getEmergency());
        }
    }

    @Override
    public int getItemCount() {
        return messages.size();
    }

    // --- VIEW HOLDERS ---

    static class UserViewHolder extends RecyclerView.ViewHolder {
        TextView tvText;
        ImageView imgBody;

        UserViewHolder(@NonNull View itemView) {
            super(itemView);
            tvText = itemView.findViewById(R.id.tvMessageBody);
            imgBody = itemView.findViewById(R.id.imgMessageBody);
        }

        void bind(ChatMessage message) {
            // Text Handling
            if (message.getText() != null && !message.getText().isEmpty()) {
                tvText.setVisibility(View.VISIBLE);
                tvText.setText(message.getText());
            } else {
                tvText.setVisibility(View.GONE);
            }

            // Image Handling
            if (message.getImageUri() != null) {
                imgBody.setVisibility(View.VISIBLE);
                Glide.with(itemView.getContext())
                        .load(message.getImageUri())
                        .transform(new MultiTransformation<>(new CenterCrop(), new RoundedCorners(24)))
                        .into(imgBody);
            } else {
                imgBody.setVisibility(View.GONE);
            }
        }
    }

    class BotViewHolder extends RecyclerView.ViewHolder {
        TextView tvText;
        TextView tvNotice;
        MaterialButton btnOpenTab;
        LottieAnimationView lottieLoader;
        View rowAiFooter;
        ImageButton btnUp;
        ImageButton btnDown;
        View btnReport;

        BotViewHolder(@NonNull View itemView) {
            super(itemView);
            tvText = itemView.findViewById(R.id.tvMessageBody);
            tvNotice = itemView.findViewById(R.id.tvAiNotice);
            btnOpenTab = itemView.findViewById(R.id.btnOpenTab);
            lottieLoader = itemView.findViewById(R.id.lottieLoading);
            rowAiFooter = itemView.findViewById(R.id.rowAiFooter);
            btnUp = itemView.findViewById(R.id.btnThumbUp);
            btnDown = itemView.findViewById(R.id.btnThumbDown);
            btnReport = itemView.findViewById(R.id.btnReport);
        }

        void bind(ChatMessage message) {
            if (message.isLoading()) {
                tvText.setText("");
                tvText.setVisibility(View.GONE);
                tvNotice.setVisibility(View.GONE);
                btnOpenTab.setVisibility(View.GONE);
                rowAiFooter.setVisibility(View.GONE);
                lottieLoader.setVisibility(View.VISIBLE);
                lottieLoader.playAnimation();
                return;
            }
            lottieLoader.cancelAnimation();
            lottieLoader.setVisibility(View.GONE);
            tvText.setVisibility(View.VISIBLE);
            tvText.setText(message.getText());

            int tab = message.getOpenTab();
            btnOpenTab.setVisibility(tab != 0 ? View.VISIBLE : View.GONE);
            if (tab != 0) {
                btnOpenTab.setText(R.string.chat_open_meds);
                btnOpenTab.setOnClickListener(v -> feedback.onOpenTab(tab));
            }

            tvNotice.setVisibility(message.isFromAi() ? View.VISIBLE : View.GONE);
            rowAiFooter.setVisibility(message.isFromAi() ? View.VISIBLE : View.GONE);
            if (!message.isFromAi()) return;
            int on = ContextCompat.getColor(itemView.getContext(), R.color.lumen_signal);
            int off = ContextCompat.getColor(itemView.getContext(), R.color.lumen_muted);
            btnUp.setColorFilter(message.getRating() == 1 ? on : off);
            btnDown.setColorFilter(message.getRating() == -1 ? on : off);
            btnUp.setOnClickListener(v -> rate(message, 1));
            btnDown.setOnClickListener(v -> rate(message, -1));
            btnReport.setOnClickListener(v -> feedback.onReport(message));
        }

        private void rate(ChatMessage message, int rating) {
            if (message.getRating() == rating) return;
            message.setRating(rating);
            int position = getBindingAdapterPosition();
            if (position != RecyclerView.NO_POSITION) notifyItemChanged(position);
            feedback.onRated(message, rating);
        }
    }

    static class EmergencyViewHolder extends RecyclerView.ViewHolder {
        final ItemChatEmergencyBinding binding;

        EmergencyViewHolder(ItemChatEmergencyBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
