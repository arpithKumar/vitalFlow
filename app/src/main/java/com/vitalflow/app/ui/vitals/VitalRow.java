package com.vitalflow.app.ui.vitals;

import android.content.Context;
import android.content.res.ColorStateList;

import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;

import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.Vital;
import com.vitalflow.app.databinding.ItemVitalBinding;
import com.vitalflow.app.utils.ReportFlags;

import java.util.function.Consumer;

/**
 * One reading's row, the same in Recent logs and All readings: icon in its type's colour, value
 * (in the signal colour when outside the usual range, as in the PDF report), when, and its tags.
 * Tap shows it on the chart; deleting is also a screen reader action (swiping isn't for everyone).
 */
final class VitalRow {

    private VitalRow() {
    }

    static void bind(ItemVitalBinding b, Vital item, String when, Consumer<Vital> onTapped, Consumer<Vital> onDelete) {
        Context c = b.getRoot().getContext();
        VitalType type = VitalType.of(item.getType());

        String name = type != null ? c.getString(type.label == R.string.vitals_type_spo2
                ? R.string.vitals_type_spo2_long : type.label) : item.getType();
        b.tvTitle.setText(name);
        int hue = type != null ? type.hue : R.color.lumen_muted;
        int wash = type != null ? type.wash : R.color.lumen_paper_alt;
        b.imgIcon.setImageResource(type != null ? type.icon : R.drawable.ic_tb_activity);
        b.imgIcon.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(c, hue)));
        b.imgIcon.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(c, wash)));

        String value = item.getValue2() != null && !item.getValue2().isEmpty()
                ? item.getValue1() + "/" + item.getValue2() : item.getValue1();
        b.tvValue.setText(value);
        b.tvValue.setTextColor(ContextCompat.getColor(c,
                ReportFlags.outOfRange(item.getType(), item.getValue1()) ? R.color.lumen_signal_text : R.color.lumen_ink));
        b.tvUnit.setText(item.getUnit());

        String tags = VitalTags.label(c, item.getContextTags(), item.getSymptoms());
        b.tvDate.setText(tags.isEmpty() ? when : when + " · " + tags);
        b.getRoot().setContentDescription(c.getString(R.string.vitals_reading_desc, name, value, item.getUnit(),
                b.tvDate.getText()));
        b.getRoot().setOnClickListener(v -> onTapped.accept(item));
        ViewCompat.removeAccessibilityAction(b.getRoot(), R.id.action_delete_reading);
        ViewCompat.replaceAccessibilityAction(b.getRoot(),
                new AccessibilityActionCompat(R.id.action_delete_reading, c.getString(R.string.vitals_delete)),
                null, (v, args) -> {
                    onDelete.accept(item);
                    return true;
                });
    }
}
