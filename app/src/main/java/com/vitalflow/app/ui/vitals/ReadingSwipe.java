package com.vitalflow.app.ui.vitals;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.Vital;

import java.util.function.Consumer;
import java.util.function.IntFunction;

/** Swipe a reading left to delete it: a rose wash with a bin behind it. Rows that aren't readings stay put. */
final class ReadingSwipe extends ItemTouchHelper.SimpleCallback {

    private final Paint wash = new Paint();
    @Nullable private final Drawable bin;
    private final IntFunction<Vital> readingAt;
    private final Consumer<Vital> onDelete;

    /** @param readingAt the reading at an adapter position, or null for a row that isn't one */
    ReadingSwipe(Context c, IntFunction<Vital> readingAt, Consumer<Vital> onDelete) {
        super(0, ItemTouchHelper.LEFT);
        this.readingAt = readingAt;
        this.onDelete = onDelete;
        wash.setColor(ContextCompat.getColor(c, R.color.lumen_wash_rose));
        bin = ContextCompat.getDrawable(c, R.drawable.ic_tb_trash);
        if (bin != null) bin.setTint(ContextCompat.getColor(c, R.color.lumen_hue_rose));
    }

    @Nullable
    private Vital reading(RecyclerView.ViewHolder holder) {
        int position = holder.getBindingAdapterPosition();
        return position == RecyclerView.NO_POSITION ? null : readingAt.apply(position);
    }

    @Override
    public int getSwipeDirs(@NonNull RecyclerView r, @NonNull RecyclerView.ViewHolder holder) {
        return reading(holder) == null ? 0 : super.getSwipeDirs(r, holder);
    }

    @Override
    public boolean onMove(@NonNull RecyclerView r, @NonNull RecyclerView.ViewHolder v, @NonNull RecyclerView.ViewHolder t) {
        return false;
    }

    @Override
    public void onSwiped(@NonNull RecyclerView.ViewHolder holder, int direction) {
        Vital v = reading(holder);
        if (v != null) onDelete.accept(v);
    }

    @Override
    public void onChildDraw(@NonNull Canvas c, @NonNull RecyclerView r, @NonNull RecyclerView.ViewHolder holder,
                            float dX, float dY, int state, boolean active) {
        if (state == ItemTouchHelper.ACTION_STATE_SWIPE && dX < 0) {
            View item = holder.itemView;
            c.drawRect(item.getRight() + dX, item.getTop(), item.getRight(), item.getBottom(), wash);
            if (bin != null) {
                int size = Math.round(22 * item.getResources().getDisplayMetrics().density);
                int top = item.getTop() + (item.getHeight() - size) / 2;
                int right = item.getRight() - size;
                if (right - size > item.getRight() + dX) {
                    bin.setBounds(right - size, top, right, top + size);
                    bin.draw(c);
                }
            }
        }
        super.onChildDraw(c, r, holder, dX, dY, state, active);
    }
}
