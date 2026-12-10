package com.vitalflow.app.ui.vitals;

import android.content.Context;
import android.view.View;

import androidx.core.content.ContextCompat;

import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.Vital;
import com.vitalflow.app.utils.UiUtils;

/** Deletes a reading (here, the backup and other phones) and offers Undo. */
final class ReadingDelete {

    private ReadingDelete() {
    }

    /** @param root where the Undo message shows; checked to still be on screen when the delete is done */
    static void run(VitalsViewModel viewModel, View root, Vital vital) {
        viewModel.deleteVital(vital, () -> {
            if (!root.isAttachedToWindow()) return;
            Context c = root.getContext();
            UiUtils.showCustomSnackbar(root, c, c.getString(R.string.vitals_deleted),
                    ContextCompat.getColor(c, R.color.lumen_ink), ContextCompat.getColor(c, R.color.lumen_signal),
                    R.drawable.ic_tb_trash, null, v -> viewModel.insertVital(vital));
        });
    }
}
