package com.vitalflow.app.utils;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import androidx.annotation.DrawableRes;
import androidx.annotation.StringRes;

import com.vitalflow.app.R;

/**
 * Hands a finished export to the person: from Android 10 it is already in Downloads, so a
 * notification opens it; before that it can't be saved there, so the share sheet opens instead.
 */
public final class ExportDelivery {

    public enum Kind {
        PDF("application/pdf", R.string.notif_report_ready_title, R.drawable.ic_tb_file_type_pdf),
        EXCEL("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                R.string.notif_excel_ready_title, R.drawable.ic_tb_file_spreadsheet);

        public final String mime;
        @StringRes final int savedTitle;
        @DrawableRes final int icon;

        Kind(String mime, @StringRes int savedTitle, @DrawableRes int icon) {
            this.mime = mime;
            this.savedTitle = savedTitle;
            this.icon = icon;
        }
    }

    private ExportDelivery() {
    }

    /** True when the file was saved to Downloads; false when the share sheet opened instead. */
    public static boolean deliver(Context context, Uri file, Kind kind) {
        if (Downloads.isAvailable()) {
            NotificationHelper.showFileSaved(context, file, kind.mime, kind.savedTitle, kind.icon);
            return true;
        }
        Intent send = new Intent(Intent.ACTION_SEND)
                .setType(kind.mime)
                .putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.export_subject))
                .putExtra(Intent.EXTRA_STREAM, file)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        Intent chooser = Intent.createChooser(send, context.getString(R.string.export_share))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(chooser);
        } catch (ActivityNotFoundException e) {
            AppLog.error("Export", "No app to share the export with", e);
        }
        return false;
    }
}
