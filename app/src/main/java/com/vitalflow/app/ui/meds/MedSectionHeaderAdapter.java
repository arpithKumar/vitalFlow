package com.vitalflow.app.ui.meds;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import com.vitalflow.app.databinding.ItemMedSectionHeaderBinding;

/** One header row ("Ended (2)") that folds its group; shows nothing when the group is empty. */
public class MedSectionHeaderAdapter extends RecyclerView.Adapter<MedSectionHeaderAdapter.Holder> {

    public interface OnToggle {
        void onToggle(boolean expanded);
    }

    private final OnToggle onToggle;
    private String title = "";
    private boolean visible;
    private boolean expanded = true;

    /** @param onToggle null for a plain heading that does not fold */
    public MedSectionHeaderAdapter(@Nullable OnToggle onToggle) {
        this.onToggle = onToggle;
    }

    public boolean isExpanded() {
        return expanded;
    }

    /** @param title null hides the header */
    public void show(String title) {
        boolean wasVisible = visible;
        visible = title != null;
        this.title = title == null ? "" : title;
        if (wasVisible && visible) notifyItemChanged(0);
        else if (visible) notifyItemInserted(0);
        else if (wasVisible) notifyItemRemoved(0);
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemMedSectionHeaderBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        holder.binding.tvSectionTitle.setText(title);
        holder.binding.imgChevron.setVisibility(onToggle == null ? View.GONE : View.VISIBLE);
        holder.binding.imgChevron.setRotation(expanded ? 0f : -90f);
        if (onToggle == null) {
            holder.binding.rowHeader.setOnClickListener(null);
            holder.binding.rowHeader.setClickable(false);
            return;
        }
        holder.binding.rowHeader.setOnClickListener(v -> {
            expanded = !expanded;
            holder.binding.imgChevron.animate().rotation(expanded ? 0f : -90f).setDuration(150).start();
            onToggle.onToggle(expanded);
        });
    }

    @Override
    public int getItemCount() {
        return visible ? 1 : 0;
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ItemMedSectionHeaderBinding binding;

        Holder(ItemMedSectionHeaderBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
