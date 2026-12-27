package com.vitalflow.app.utils;

import com.vitalflow.app.data.entity.MedicationHistory;
import com.vitalflow.app.ui.period.CyclePrediction;
import com.vitalflow.app.ui.report.ReportFigures;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;

import androidx.annotation.ColorRes;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;

import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.data.entity.Report;
import com.vitalflow.app.data.entity.Vital;
import com.vitalflow.app.ui.period.PeriodSymptom;
import com.vitalflow.app.ui.report.CycleRegularity;
import com.vitalflow.app.ui.vitals.VitalType;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * The health report as a PDF (Lumen v5): one flowing document on A4, a new page only when the next
 * block doesn't fit. Always in the light palette (it is printed), titles in Fraunces, text in Manrope,
 * each area in its colour. Made from the person's own logs; the footer says it isn't a medical record.
 */
public class PdfReportManager {

    // A4 at 72 dpi.
    private static final int W = 595;
    private static final int H = 842;
    private static final int M = 48;
    private static final int FOOTER = 40;

    public static Uri createReport(Context context, Report data) {
        Pdf pdf = new Pdf(PrintColors.light(context));
        // Your own report leaves out areas turned off in Settings › Focus areas (logs are kept);
        // someone else's follows what's tracked for them.
        com.vitalflow.app.data.account.FocusChoice focus = new com.vitalflow.app.data.people.CurrentPerson(context).isYou()
                ? com.vitalflow.app.data.account.FocusAreas.read(context)
                : com.vitalflow.app.data.account.FocusChoice.ALL;
        pdf.focus = focus;
        List<Vital> readings = new ArrayList<>();
        if (data.recentVitals != null) {
            for (Vital v : data.recentVitals) {
                boolean weight = "Weight".equals(v.getType());
                if (focus.has(weight ? com.vitalflow.app.data.account.FocusChoice.WEIGHT
                        : com.vitalflow.app.data.account.FocusChoice.HEART)) readings.add(v);
            }
        }
        try {
            pdf.header(data);
            pdf.summary(data);
            pdf.glance(data);
            pdf.heartRate(readings);
            if (focus.has(com.vitalflow.app.data.account.FocusChoice.MEDICINES)) {
                pdf.medicines(data.activeMedications, data.medicineHistory);
            }
            pdf.readings(readings);
            if (focus.has(com.vitalflow.app.data.account.FocusChoice.CYCLE)) pdf.cycle(data.recentCycles);
            pdf.training(data.fitness); // set only when Fitness is shown for this person
            pdf.notes();
            pdf.finish();
            return savePdf(context, pdf.doc);
        } finally {
            pdf.doc.close();
        }
    }

    /**
     * Writes the document page by page; y is where the next line goes.
     */
    private static final class Pdf {
        final Context c;
        final PdfDocument doc = new PdfDocument();
        com.vitalflow.app.data.account.FocusChoice focus = com.vitalflow.app.data.account.FocusChoice.ALL;
        final Typeface serif, sans, sansBold;
        PdfDocument.Page page;
        Canvas canvas;
        int pageNumber = 0;
        float y;

        Pdf(Context c) {
            this.c = c;
            Typeface fraunces = ResourcesCompat.getFont(c, R.font.fraunces);
            Typeface manrope = ResourcesCompat.getFont(c, R.font.manrope);
            serif = fraunces != null ? fraunces : Typeface.SERIF;
            sans = manrope != null ? manrope : Typeface.SANS_SERIF;
            sansBold = Typeface.create(sans, Typeface.BOLD);
            newPage();
        }

        int color(@ColorRes int id) {
            return ContextCompat.getColor(c, id);
        }

        TextPaint text(Typeface face, float size, @ColorRes int colour) {
            TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            p.setTypeface(face);
            p.setTextSize(size);
            p.setColor(color(colour));
            return p;
        }

        void newPage() {
            if (page != null) {
                footer();
                doc.finishPage(page);
            }
            pageNumber++;
            page = doc.startPage(new PdfDocument.PageInfo.Builder(W, H, pageNumber).create());
            canvas = page.getCanvas();
            canvas.drawColor(color(R.color.lumen_card)); // white: it gets printed
            y = M;
        }

        /**
         * Starts a new page when the next block (height h) wouldn't fit.
         */
        void room(float h) {
            if (y + h > H - M - FOOTER) newPage();
        }

        void footer() {
            TextPaint p = text(sans, 8, R.color.lumen_muted);
            canvas.drawLine(M, H - M - 14, W - M, H - M - 14, line());
            canvas.drawText(c.getString(R.string.pdf_footer), M, H - M, p);
            String n = c.getString(R.string.pdf_page, pageNumber);
            canvas.drawText(n, W - M - p.measureText(n), H - M, p);
        }

        Paint line() {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(color(R.color.lumen_hairline));
            p.setStrokeWidth(0.75f);
            return p;
        }

        void finish() {
            footer();
            doc.finishPage(page);
        }

        /**
         * Wrapped text at x with the given width; moves y below it.
         */
        void paragraph(CharSequence s, TextPaint p, float x, float width) {
            StaticLayout l = StaticLayout.Builder.obtain(s, 0, s.length(), p, (int) width)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(2f, 1f)
                    .setIncludePad(false)
                    .build();
            room(l.getHeight());
            canvas.save();
            canvas.translate(x, y);
            l.draw(canvas);
            canvas.restore();
            y += l.getHeight();
        }

        /**
         * A section title with a dot in the area's colour.
         */
        void section(int title, @ColorRes int hue, float firstBlock) {
            room(44 + firstBlock);
            y += 30;
            Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
            dot.setColor(color(hue));
            canvas.drawCircle(M + 4, y - 5, 4, dot);
            canvas.drawText(c.getString(title), M + 16, y, text(serif, 15, R.color.lumen_ink));
            y += 14;
        }

        // --- Header ---

        void header(Report data) {
            Drawable logo = ContextCompat.getDrawable(c, R.drawable.ic_brand_mark);
            if (logo != null) {
                logo.setBounds(M, (int) y, M + 34, (int) y + 30);
                logo.draw(canvas);
            }
            canvas.drawText(c.getString(R.string.pdf_title), M + 44, y + 24, text(serif, 26, R.color.lumen_ink));
            y += 50;
            String name = displayName(data.userName);
            String made = c.getString(R.string.pdf_made_on,
                    LocalDate.now().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)));
            String line = name.isEmpty() ? made : c.getString(R.string.pdf_for_name, name) + "  ·  " + made;
            canvas.drawText(line, M, y, text(sans, 10, R.color.lumen_muted));
            y += 10;
            canvas.drawLine(M, y, W - M, y, line());
            y += 6;
        }

        /**
         * The account's name, else the onboarding name; nothing when neither is set.
         */
        String displayName(@Nullable String account) {
            if (account != null && !account.trim().isEmpty()) return account.trim();
            String onboarding = c.getSharedPreferences("vital_prefs", Context.MODE_PRIVATE).getString("onboard_name", "");
            return onboarding != null ? onboarding.trim() : "";
        }

        // --- Summary ---

        void summary(Report data) {
            if (data.aiSummary == null || data.aiSummary.trim().isEmpty()) return;
            section(R.string.pdf_summary, R.color.lumen_hue_violet, 40);
            paragraph(data.aiSummary.trim(), text(sans, 10.5f, R.color.lumen_ink), M, W - 2 * M);
            if (data.aiNotice != null && !data.aiNotice.trim().isEmpty()) {
                y += 6;
                paragraph(data.aiNotice.trim(), text(sans, 8.5f, R.color.lumen_muted), M, W - 2 * M);
            }
        }

        // --- At a glance: tiles ---

        void glance(Report data) {
            List<DailyHealth> days = data.last30DaysStats != null ? data.last30DaysStats : new ArrayList<>();
            NumberFormat whole = NumberFormat.getIntegerInstance();
            // Only days with something logged count, so a day without a log doesn't pull the average down
            // and steps never synced read "Not logged" rather than 0.
            Double steps = ReportFigures.averageSteps(days);
            Double water = ReportFigures.averageWater(days);
            NumberFormat litres = NumberFormat.getNumberInstance();
            litres.setMinimumFractionDigits(1);
            litres.setMaximumFractionDigits(1);

            CycleRegularity.Level level = CycleRegularity.level(data.recentCycles);
            String cycle = c.getString(switch (level) {
                case REGULAR -> R.string.report_cycle_regular;
                case MILD -> R.string.report_cycle_mild;
                case IRREGULAR -> R.string.report_cycle_irregular;
                default -> R.string.pdf_not_enough;
            });

            section(R.string.pdf_glance, R.color.lumen_hue_green, 70);
            // Steps and Cycle tiles only for focus areas; the tiles share the width.
            boolean withSteps = focus.has(com.vitalflow.app.data.account.FocusChoice.STEPS);
            boolean withCycle = focus.has(com.vitalflow.app.data.account.FocusChoice.CYCLE);
            int count = 1 + (withSteps ? 1 : 0) + (withCycle ? 1 : 0);
            float gap = 10, tileW = (W - 2 * M - (count - 1) * gap) / count;
            float x = M;
            String notLogged = c.getString(R.string.pdf_not_logged);
            if (withSteps) {
                tile(x, c.getString(R.string.pdf_avg_steps), steps == null ? notLogged : whole.format(Math.round(steps)),
                        R.color.lumen_wash_green, R.color.lumen_hue_green, tileW);
                x += tileW + gap;
            }
            tile(x, c.getString(R.string.pdf_avg_water),
                    water == null ? notLogged : c.getString(R.string.widget_litres, litres.format(water / 1000.0)),
                    R.color.lumen_wash_blue, R.color.lumen_hue_blue, tileW);
            x += tileW + gap;
            if (withCycle) tile(x, c.getString(R.string.pdf_cycle), cycle, R.color.lumen_wash_magenta, R.color.lumen_hue_magenta, tileW);
            y += 70;
        }

        void tile(float x, String label, String value, @ColorRes int wash, @ColorRes int hue, float w) {
            Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
            bg.setColor(color(wash));
            canvas.drawRoundRect(new RectF(x, y, x + w, y + 60), 12, 12, bg);
            canvas.drawText(label, x + 12, y + 20, text(sans, 9, R.color.lumen_muted));
            TextPaint v = text(serif, 18, hue);
            canvas.drawText(TextUtils.ellipsize(value, v, w - 24, TextUtils.TruncateAt.END).toString(), x + 12, y + 46, v);
        }

        // --- Heart rate chart ---

        void heartRate(@Nullable List<Vital> vitals) {
            if (vitals == null) return;
            List<Vital> hr = vitals.stream()
                    .filter(v -> VitalType.HEART_RATE.stored.equals(v.getType()))
                    .sorted(Comparator.comparingLong(Vital::getTimestamp))
                    .collect(Collectors.toList());
            List<Float> values = new ArrayList<>();
            for (Vital v : hr) {
                try {
                    values.add(Float.parseFloat(v.getValue1()));
                } catch (NumberFormatException | NullPointerException e) {
                    // not a number: left out of the chart
                }
            }
            if (values.size() < 2) return;
            section(R.string.pdf_heart_rate, R.color.lumen_hue_rose, 110);
            float x = M, w = W - 2 * M, h = 90, top = y + 4;
            float min = values.stream().min(Float::compare).orElse(40f) - 8;
            float max = values.stream().max(Float::compare).orElse(140f) + 8;

            Paint band = new Paint();
            band.setColor(color(R.color.lumen_wash_rose));
            float bTop = top + h - (Math.min(100, max) - min) / (max - min) * h;
            float bBottom = top + h - (Math.max(60, min) - min) / (max - min) * h;
            if (bBottom > bTop)
                canvas.drawRect(x, Math.max(top, bTop), x + w, Math.min(top + h, bBottom), band);

            Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
            stroke.setColor(color(R.color.lumen_hue_rose));
            stroke.setStrokeWidth(1.8f);
            stroke.setStyle(Paint.Style.STROKE);
            Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
            dot.setColor(color(R.color.lumen_hue_rose));
            Path path = new Path();
            float step = w / (values.size() - 1);
            for (int i = 0; i < values.size(); i++) {
                float px = x + i * step, py = top + h - (values.get(i) - min) / (max - min) * h;
                if (i == 0) path.moveTo(px, py);
                else path.lineTo(px, py);
                canvas.drawCircle(px, py, 2.4f, dot);
            }
            canvas.drawPath(path, stroke);
            canvas.drawLine(x, top + h, x + w, top + h, line());
            y = top + h + 14;
            canvas.drawText(c.getString(R.string.pdf_heart_rate_key), x, y, text(sans, 8.5f, R.color.lumen_muted));
            y += 6;
        }

        // --- Tables ---

        /**
         * Column starts as fractions of the width.
         */
        void tableHead(float[] cols, int... titles) {
            room(40);
            TextPaint p = text(sansBold, 8.5f, R.color.lumen_muted);
            for (int i = 0; i < titles.length; i++) {
                canvas.drawText(c.getString(titles[i]).toUpperCase(Locale.getDefault()), M + cols[i] * (W - 2 * M), y + 8, p);
            }
            y += 14;
            canvas.drawLine(M, y, W - M, y, line());
        }

        /**
         * One row: each cell wraps within its column; returns after the row's line.
         */
        void row(float[] cols, String[] cells, int[] colours) {
            float width = W - 2 * M;
            List<StaticLayout> layouts = new ArrayList<>();
            float rowH = 0;
            for (int i = 0; i < cells.length; i++) {
                float end = i + 1 < cols.length ? cols[i + 1] : 1f;
                int colW = (int) ((end - cols[i]) * width - 10);
                TextPaint p = text(i == 0 ? sansBold : sans, 9.5f, R.color.lumen_ink);
                if (colours[i] != 0) p.setColor(color(colours[i]));
                String s = cells[i] != null ? cells[i] : "";
                StaticLayout l = StaticLayout.Builder.obtain(s, 0, s.length(), p, Math.max(20, colW))
                        .setIncludePad(false).setMaxLines(3).setEllipsize(TextUtils.TruncateAt.END).build();
                layouts.add(l);
                rowH = Math.max(rowH, l.getHeight());
            }
            room(rowH + 16);
            y += 8;
            for (int i = 0; i < layouts.size(); i++) {
                canvas.save();
                canvas.translate(M + cols[i] * width, y);
                layouts.get(i).draw(canvas);
                canvas.restore();
            }
            y += rowH + 8;
            canvas.drawLine(M, y, W - M, y, line());
        }

        void medicines(@Nullable List<Medication> meds, @Nullable List<MedicationHistory> history) {
            if (meds == null || meds.isEmpty()) return;
            section(R.string.pdf_medicines, R.color.lumen_hue_violet, 60);
            float[] cols = {0f, 0.25f, 0.39f, 0.61f, 0.79f};
            tableHead(cols, R.string.pdf_col_medicine, R.string.pdf_col_dose, R.string.pdf_col_when, R.string.pdf_col_today,
                    R.string.pdf_col_last_30);
            long monthAgo = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000;
            DateTimeFormatter time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT);
            for (Medication m : meds) {
                List<String> times = new ArrayList<>();
                for (int minutes : DoseSchedule.forMedication(m.getDoseTimes(), m.getTime(), m.getFrequencyPerDay())) {
                    times.add(DoseSchedule.time(minutes).format(time));
                }
                String when = String.join(", ", times);
                String days = m.getSelectedDays();
                if (days != null && !days.isEmpty() && !days.equals("Everyday")) {
                    when += "\n" + days.replace(",", ", ");
                }
                String today;
                int colour = R.color.lumen_muted;
                if ("TAKEN".equals(m.getStatus())) {
                    today = c.getString(R.string.pdf_all_taken);
                    colour = R.color.lumen_hue_green;
                } else if ("SKIPPED".equals(m.getStatus())) {
                    today = c.getString(R.string.pdf_skipped);
                    colour = R.color.lumen_signal_text;
                } else {
                    today = c.getResources().getQuantityString(R.plurals.meds_status_partial,
                            m.getFrequencyPerDay(), m.getTimesTakenToday(), m.getFrequencyPerDay());
                }
                int[] doses = ReportFigures.doses(history, m.getId(), monthAgo);
                String month = doses[0] + doses[1] == 0 ? c.getString(R.string.pdf_none_marked)
                        : c.getString(R.string.pdf_doses_30, doses[0], doses[1]);
                row(cols, new String[]{m.getName(), m.getDosage(), when, today, month}, new int[]{0, 0, 0, colour, 0});
            }
        }

        void readings(@Nullable List<Vital> vitals) {
            if (vitals == null || vitals.isEmpty()) return;
            section(R.string.pdf_readings, R.color.lumen_hue_rose, 60);
            float[] cols = {0f, 0.30f, 0.55f, 0.75f};
            tableHead(cols, R.string.pdf_col_when, R.string.pdf_col_reading, R.string.pdf_col_value, R.string.pdf_col_notes);
            boolean anyFlag = false;
            for (Vital v : vitals) {
                VitalType type = VitalType.of(v.getType());
                String name = type != null ? c.getString(type.label) : v.getType();
                String value = v.getValue1() + (v.getValue2() != null && !v.getValue2().isEmpty() ? "/" + v.getValue2() : "")
                        + (v.getUnit() != null ? " " + v.getUnit() : "");
                boolean flag = ReportFlags.outOfRange(v.getType(), v.getValue1());
                anyFlag |= flag;
                String notes = v.getContextTags() == null || v.getContextTags().isEmpty() ? "" : v.getContextTags();
                row(cols, new String[]{when(v), name, value, notes}, new int[]{0, 0, flag ? R.color.lumen_signal_text : 0, R.color.lumen_muted});
            }
            if (anyFlag) {
                y += 6;
                paragraph(c.getString(R.string.pdf_flag_key), text(sans, 8.5f, R.color.lumen_signal_text), M, W - 2 * M);
            }
        }

        String when(Vital v) {
            DateTimeFormatter f = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT);
            if (v.getTimestamp() > 0) {
                return Instant.ofEpochMilli(v.getTimestamp()).atZone(ZoneId.systemDefault()).format(f);
            }
            return v.getDate() != null ? v.getDate() : "";
        }

        void cycle(@Nullable List<PeriodLog> logs) {
            List<CyclePrediction.Cycle> cycles = ReportFigures.cycles(logs);
            if (cycles.isEmpty()) return;
            section(R.string.pdf_cycle_history, R.color.lumen_hue_magenta, 60);
            float[] cols = {0f, 0.24f, 0.40f, 0.58f};
            tableHead(cols, R.string.pdf_col_started, R.string.pdf_col_period_days, R.string.pdf_col_cycle_length,
                    R.string.pdf_col_symptoms);
            DateTimeFormatter f = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM);
            for (CyclePrediction.Cycle cycle : cycles) {
                List<String> names = new ArrayList<>();
                for (String stored : ReportFigures.symptoms(logs, cycle)) names.add(PeriodSymptom.label(c, stored));
                String length = cycle.lengthDays() > 0
                        ? c.getResources().getQuantityString(R.plurals.pdf_days, cycle.lengthDays(), cycle.lengthDays())
                        : "–";
                row(cols, new String[]{cycle.start().format(f),
                                c.getResources().getQuantityString(R.plurals.pdf_days, cycle.durationDays(), cycle.durationDays()),
                                length, String.join(", ", names)},
                        new int[]{R.color.lumen_hue_magenta, 0, 0, 0});
            }
        }

        /** Training in the last 30 days (weights in kg, as stored). */
        void training(@Nullable com.vitalflow.app.data.fitness.FitnessFigures f) {
            if (f == null || f.empty()) return;
            section(R.string.pdf_training, R.color.lumen_hue_green, 60);
            float[] cols = {0f, 0.40f};
            String time = com.vitalflow.app.ui.fitness.FitnessFormat.duration(c, f.minutes());
            row(cols, new String[]{c.getString(R.string.pdf_training_workouts), String.valueOf(f.workouts())}, new int[]{0, 0});
            row(cols, new String[]{c.getString(R.string.pdf_training_time), time}, new int[]{0, 0});
            row(cols, new String[]{c.getString(R.string.pdf_training_sets), String.valueOf(f.sets())}, new int[]{0, 0});
            row(cols, new String[]{c.getString(R.string.pdf_training_volume),
                    c.getString(R.string.pdf_training_kg, Math.round(f.volumeKg()))}, new int[]{0, 0});
            row(cols, new String[]{c.getString(R.string.pdf_training_goal),
                    c.getResources().getQuantityString(R.plurals.pdf_training_weeks, f.weeksAtGoal(), f.weeksAtGoal(), f.weekGoal())},
                    new int[]{0, 0});
            if (!f.bests().isEmpty()) {
                row(cols, new String[]{c.getString(R.string.pdf_training_bests), String.join(", ", f.bests())},
                        new int[]{0, R.color.lumen_hue_green});
            }
        }

        /**
         * Space for the doctor, at the end.
         */
        void notes() {
            section(R.string.pdf_notes, R.color.lumen_hue_amber, 120);
            for (int i = 0; i < 4; i++) {
                y += 24;
                canvas.drawLine(M, y, W - M, y, line());
            }
            y += 34;
            float half = (W - 2 * M) / 2f - 20;
            canvas.drawLine(M, y, M + half, y, line());
            canvas.drawLine(W - M - half, y, W - M, y, line());
            TextPaint p = text(sans, 8.5f, R.color.lumen_muted);
            canvas.drawText(c.getString(R.string.pdf_reviewed_by), M, y + 12, p);
            canvas.drawText(c.getString(R.string.pdf_col_date), W - M - half, y + 12, p);
            y += 16;
        }
    }

    /**
     * Saves to Downloads; null when it couldn't. Callers tell the person (this can run off the main thread).
     */
    /** Into Downloads from Android 10; before that into the app's exports folder, to be shared. */
    private static Uri savePdf(Context context, PdfDocument doc) {
        String fileName = "VitalFlow_Report_" + System.currentTimeMillis() + ".pdf";
        try {
            if (Downloads.isAvailable()) {
                return Downloads.save(context, fileName, ExportDelivery.Kind.PDF.mime, doc::writeTo);
            }
            File file = FileShareUtils.exportFile(context, fileName);
            try (FileOutputStream fos = new FileOutputStream(file)) {
                doc.writeTo(fos);
            }
            return FileShareUtils.uriFor(context, file);
        } catch (IOException | RuntimeException e) {
            AppLog.error("PdfReport", "Report not saved", e);
        }
        return null;
    }
}