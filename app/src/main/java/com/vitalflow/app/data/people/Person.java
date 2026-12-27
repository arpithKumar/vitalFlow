package com.vitalflow.app.data.people;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

import com.google.firebase.firestore.Exclude;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * Someone else tracked on this phone, under your account (docs/design/lumen-v5-family-emergency-fitness.html
 * part 2), for example a parent. You yourself are never a row: your records have the person id
 * {@link #YOU} (empty), as they always had. With nobody added, the app looks exactly as before.
 */
@Entity(tableName = "people")
public class Person {

    /** The person id of your own records. */
    public static final String YOU = "";

    /** Who they are to you; stored by these English names, shown by label. */
    public static final List<String> RELATIONS = Arrays.asList("Parent", "Child", "Partner", "Other");
    /** Their colour on every screen; stored by name. */
    public static final List<String> HUES = Arrays.asList("rose", "violet", "blue", "green", "amber");
    /** What can be tracked for them; stored by these English names, comma-separated in {@link #tracks}. */
    public static final List<String> AREAS = Arrays.asList("Medicines", "Water", "Readings", "Cycle", "Fitness");
    public static final String DEFAULT_TRACKS = "Medicines,Water,Readings";
    public static final int DEFAULT_WATER_ML = 2000;

    @PrimaryKey
    @NonNull
    public String id;
    @NonNull
    public String name;
    @NonNull
    public String relation;
    /** Year of birth, for sensible goals; 0 when not given. */
    public int birthYear;
    @NonNull
    public String hue;
    /** What is tracked for them ({@link #AREAS}, comma-separated); the rest is hidden while they are shown. */
    @NonNull
    @ColumnInfo(defaultValue = DEFAULT_TRACKS)
    public String tracks = DEFAULT_TRACKS;
    /** Their daily water goal (yours is a setting, utils/Goals). */
    @ColumnInfo(defaultValue = "2000")
    public int waterGoalMl = DEFAULT_WATER_ML;
    @ColumnInfo(defaultValue = "0")
    public long createdAt;
    /** When this record last changed on a phone (ms since 1970); the newer change wins when syncing. */
    @ColumnInfo(defaultValue = "0")
    public long updatedAt;
    /** This phone changed the record and has not uploaded it yet. Never uploaded itself. */
    @Exclude
    @ColumnInfo(defaultValue = "0")
    public boolean pendingSync;

    /** Used by Firestore when it restores a record. */
    @Ignore
    public Person() {
        this("", "", "Other", 0, "rose");
    }

    public Person(@NonNull String id, @NonNull String name, @NonNull String relation, int birthYear, @NonNull String hue) {
        this.id = id;
        this.name = name;
        this.relation = RELATIONS.contains(relation) ? relation : "Other";
        this.birthYear = birthYear;
        this.hue = HUES.contains(hue) ? hue : "rose";
    }

    public static Person create(String name, String relation, int birthYear, String hue) {
        Person p = new Person(UUID.randomUUID().toString(), name.trim(), relation, birthYear, hue);
        p.createdAt = System.currentTimeMillis();
        return p;
    }

    public boolean tracks(String area) {
        for (String t : tracks.split(",")) if (t.trim().equals(area)) return true;
        return false;
    }

    /** First name, for buttons ("Save for Mum"). */
    @Exclude
    public String firstName() {
        String trimmed = name.trim();
        int space = trimmed.indexOf(' ');
        return space < 0 ? trimmed : trimmed.substring(0, space);
    }
}
