package com.vitalflow.app.manifest;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Permissions the app must not ask for, because nothing needs them. Every extra permission is a reason
 * for Play review to ask questions and for users to say no.
 */
public class PermissionsTest {

    private static final Set<String> NOT_NEEDED = Set.of(
            // Photos come from the system photo picker, files from the system file picker.
            "android.permission.READ_MEDIA_IMAGES",
            "android.permission.READ_MEDIA_VISUAL_USER_SELECTED",
            "android.permission.READ_EXTERNAL_STORAGE",
            // Photos are taken by the phone's camera app. Declaring CAMERA would make that intent
            // fail until the permission is granted.
            "android.permission.CAMERA",
            // No sensor besides the step counter is read; haptics need no permission.
            "android.permission.BODY_SENSORS",
            "android.permission.VIBRATE",
            // Health Connect data is only read, and only active calories.
            "android.permission.health.WRITE_STEPS",
            "android.permission.health.WRITE_HEART_RATE",
            "android.permission.health.READ_TOTAL_CALORIES_BURNED");

    private static List<String> declaredPermissions() throws Exception {
        // Unit tests run in the module folder.
        String manifest = new String(
                Files.readAllBytes(new File("src/main/AndroidManifest.xml").toPath()),
                StandardCharsets.UTF_8);
        Matcher m = Pattern.compile("<uses-permission[^>]*android:name=\"([^\"]+)\"").matcher(manifest);
        List<String> names = new ArrayList<>();
        while (m.find()) names.add(m.group(1));
        return names;
    }

    @Test
    public void manifest_declaresNoPermissionThatNothingUses() throws Exception {
        List<String> unneeded = new ArrayList<>(declaredPermissions());
        unneeded.retainAll(NOT_NEEDED);

        assertTrue("Declared but not needed: " + unneeded, unneeded.isEmpty());
    }

    @Test
    public void manifest_stillDeclaresTheOnesInUse() throws Exception {
        // Guards the test itself: if the manifest could not be read, the first test would pass.
        List<String> declared = declaredPermissions();

        assertTrue(declared.contains("android.permission.INTERNET"));
        assertTrue(declared.contains("android.permission.health.READ_STEPS"));
    }
}
