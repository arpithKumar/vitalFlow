package com.vitalflow.app.ui.vitals;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.Vital;
import com.vitalflow.app.databinding.ItemReadingDayBinding;
import com.vitalflow.app.databinding.ItemVitalBinding;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;

/** All readings: a heading per day, then that day's readings (rows as in Recent logs, with the time only). */
final class AllReadingsAdapter extends ListAdapter<ReadingDays.Row, RecyclerView.ViewHolder> {

    private static final int HEADING = 0, READING = 1;

    private final Consumer<Vital> onTapped, onDelete;

    AllReadingsAdapter(Consumer<Vital> onTapped, Consumer<Vital> onDelete) {
        super(new DiffUtil.ItemCallback<>() {
            @Override
            public boolean areItemsTheSame(@NonNull ReadingDays.Row a, @NonNull ReadingDays.Row b) {
                if (a.isHeading() || b.isHeading()) return a.isHeading() && b.isHeading() && a.day().equals(b.day());
                return Objects.equals(a.reading().getId(), b.reading().getId());
            }

            @Override
            public boolean areContentsTheSame(@NonNull ReadingDays.Row a, @NonNull ReadingDays.Row b) {
                if (a.isHeading()) return a.count() == b.count();
                Vital x = a.reading(), y = b.reading();
                return x.getTimestamp() == y.getTimestamp() && Objects.equals(x.getValue1(), y.getValue1())
                        && Objects.equals(x.getValue2(), y.getValue2())
                        && Objects.equals(x.getContextTags(), y.getContextTags())
                        && Objects.equals(x.getSymptoms(), y.getSymptoms());
            }
        });
        this.onTapped = onTapped;
        this.onDelete = onDelete;
    }

    /** The reading at a position, or null for a heading (for swipe to delete). */
    @Nullable
    Vital readingAt(int position) {
        return position < getItemCount() ? getItem(position).reading() : null;
    }

    @Override
    public int getItemViewType(int position) {
        return getItem(position).isHeading() ? HEADING : READING;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        LayoutInflater in = LayoutInflater.from(parent.getContext());
        return type == HEADING
                ? new DayHolder(ItemReadingDayBinding.inflate(in, parent, false))
                : new ReadingHolder(ItemVitalBinding.inflate(in, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        ReadingDays.Row row = getItem(position);
        if (holder instanceof DayHolder h) {
            Context c = h.b.getRoot().getContext();
            h.b.tvDay.setText(dayName(c, row.day()));
            h.b.tvDayCount.setText(c.getResources().getQuantityString(R.plurals.all_readings_day_count, row.count(), row.count()));
        } else if (holder instanceof ReadingHolder h) {
            Vital v = row.reading();
            String time = LocalDateTime.ofInstant(Instant.ofEpochMilli(v.getTimestamp()), ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT));
            VitalRow.bind(h.b, v, time, onTapped, onDelete);
        }
    }

    /** "Today", "Yesterday", "Mon, 8 Dec", or with the year when it isn't this year. */
    static String dayName(Context c, LocalDate day) {
        LocalDate today = LocalDate.now();
        if (day.equals(today)) return c.getString(R.string.all_readings_today);
        if (day.equals(today.minusDays(1))) return c.getString(R.string.all_readings_yesterday);
        String pattern = day.getYear() == today.getYear() ? "EEE, d MMM" : "EEE, d MMM yyyy";
        return day.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()));
    }

    static final class DayHolder extends RecyclerView.ViewHolder {
        final ItemReadingDayBinding b;

        DayHolder(ItemReadingDayBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }

    static final class ReadingHolder extends RecyclerView.ViewHolder {
        final ItemVitalBinding b;

        ReadingHolder(ItemVitalBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }
}
