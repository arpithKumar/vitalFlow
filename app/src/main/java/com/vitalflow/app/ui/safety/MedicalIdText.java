package com.vitalflow.app.ui.safety;

import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.utils.MedSchedule;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Words shared by the Medical ID page, its lock-screen card and the emergency text message. */
public final class MedicalIdText {

    private MedicalIdText() {
    }

    /** "Metformin 500 mg" for each medicine being taken now (not ended, already started), once each. */
    public static List<String> currentMedicines(List<Medication> meds, LocalDate today) {
        Set<String> names = new LinkedHashSet<>();
        for (Medication m : meds) {
            if (m.getName() == null || m.getName().isBlank()) continue;
            if (MedSchedule.isEnded(m, today) || MedSchedule.isUpcoming(m, today)) continue;
            String dose = m.getDosage() == null ? "" : m.getDosage().trim();
            names.add(dose.isEmpty() ? m.getName().trim() : m.getName().trim() + " " + dose);
        }
        return new ArrayList<>(names);
    }

    /** A map link anyone can open; coordinates always with dots, never the phone's own separator. */
    public static String mapsLink(double latitude, double longitude) {
        return String.format(Locale.ROOT, "https://maps.google.com/?q=%.5f,%.5f", latitude, longitude);
    }
}
