package com.vitalflow.app.ui.meds;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.Medication;

/**
 * Swipe an active medication left to delete it (red) or right to take a dose (green). Section
 * headers and medications that are not due today cannot be swiped.
 */
final class MedSwipeActions extends ItemTouchHelper.SimpleCallback {

    interface Listener {
        void onDelete(Medication med);

        /** @param putBack restores the swiped card when nothing was taken */
        void onTake(Medication med, Runnable putBack);
    }

    private final MedsAdapter adapter;
    private final Listener listener;

    private MedSwipeActions(MedsAdapter adapter, Listener listener) {
        super(0, ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT);
        this.adapter = adapter;
        this.listener = listener;
    }

    static void attach(RecyclerView list, MedsAdapter adapter, Listener listener) {
        new ItemTouchHelper(new MedSwipeActions(adapter, listener)).attachToRecyclerView(list);
    }

    @Override
    public boolean onMove(@NonNull RecyclerView r, @NonNull RecyclerView.ViewHolder v, @NonNull RecyclerView.ViewHolder t) {
        return false;
    }

    @Override
    public int getSwipeDirs(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder holder) {
        return holder.getBindingAdapter() == adapter ? super.getSwipeDirs(recyclerView, holder) : 0;
    }

    @Override
    public void onSwiped(@NonNull RecyclerView.ViewHolder holder, int direction) {
        int position = holder.getBindingAdapterPosition();
        if (position == RecyclerView.NO_POSITION) return;
        Medication med = adapter.getItem(position);
        if (med == null) return;
        if (direction == ItemTouchHelper.LEFT) listener.onDelete(med);
        else listener.onTake(med, () -> adapter.notifyItemChanged(position));
    }

    @Override
    public void onChildDraw(@NonNull Canvas c, @NonNull RecyclerView r, @NonNull RecyclerView.ViewHolder holder,
                            float dX, float dY, int action, boolean isActive) {
        if (action == ItemTouchHelper.ACTION_STATE_SWIPE && dX != 0) {
            View item = holder.itemView;
            Context context = item.getContext();
            boolean delete = dX < 0;
            // Lumen washes: rose with a bin to delete, green with a tick to take.
            ColorDrawable bg = new ColorDrawable(ContextCompat.getColor(context,
                    delete ? R.color.lumen_wash_rose : R.color.lumen_wash_green));
            if (delete) bg.setBounds(item.getRight() + (int) dX, item.getTop(), item.getRight(), item.getBottom());
            else bg.setBounds(item.getLeft(), item.getTop(), item.getLeft() + (int) dX, item.getBottom());
            bg.draw(c);
            Drawable icon = AppCompatResources.getDrawable(context, delete ? R.drawable.ic_tb_trash : R.drawable.ic_tb_check);
            if (icon != null) icon = icon.mutate(); // tinted here only, not everywhere it is used
            if (icon != null) {
                icon.setTint(ContextCompat.getColor(context, delete ? R.color.lumen_hue_rose : R.color.lumen_hue_green));
                int margin = (item.getHeight() - icon.getIntrinsicHeight()) / 2;
                int top = item.getTop() + margin;
                int left = delete ? item.getRight() - margin - icon.getIntrinsicWidth() : item.getLeft() + margin;
                icon.setBounds(left, top, left + icon.getIntrinsicWidth(), top + icon.getIntrinsicHeight());
                icon.draw(c);
            }
        }
        super.onChildDraw(c, r, holder, dX, dY, action, isActive);
    }
}
