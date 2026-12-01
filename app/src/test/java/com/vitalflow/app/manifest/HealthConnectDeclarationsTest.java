package com.vitalflow.app.manifest;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Health Connect closes its permission screen at once ("App should support rationale intent") unless
 * the app declares a screen that explains its use of health data, in both of the ways below.
 */
public class HealthConnectDeclarationsTest {

    private static String manifest() throws Exception {
        return new String(Files.readAllBytes(new File("src/main/AndroidManifest.xml").toPath()),
                StandardCharsets.UTF_8);
    }

    /** The element (activity or activity-alias) whose intent filter has this action. */
    private static String elementWithAction(String manifest, String action) {
        Matcher m = Pattern.compile("<(activity|activity-alias)\\b(?:(?!</\\1>).)*?"
                + Pattern.quote("android:name=\"" + action + "\"") + "(?:(?!</\\1>).)*</\\1>", Pattern.DOTALL)
                .matcher(manifest);
        return m.find() ? m.group() : "";
    }

    @Test
    public void android13AndOlder_haveTheRationaleScreen() throws Exception {
        String element = elementWithAction(manifest(), "androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE");

        assertTrue("no activity handles ACTION_SHOW_PERMISSIONS_RATIONALE", element.matches("(?s)<activity\\s.*"));
        assertTrue(element.contains("android:exported=\"true\""));
    }

    @Test
    public void android14AndNewer_haveThePermissionUsageAlias() throws Exception {
        String alias = elementWithAction(manifest(), "android.intent.action.VIEW_PERMISSION_USAGE");

        assertTrue("no activity-alias handles VIEW_PERMISSION_USAGE", alias.startsWith("<activity-alias"));
        assertTrue(alias.contains("android:exported=\"true\""));
        assertTrue(alias.contains("android:permission=\"android.permission.START_VIEW_PERMISSION_USAGE\""));
        assertTrue(alias.contains("android.intent.category.HEALTH_PERMISSIONS"));
    }

    @Test
    public void bothEntries_openTheSameScreen() throws Exception {
        String manifest = manifest();
        Matcher name = Pattern.compile("android:name=\"([^\"]+)\"")
                .matcher(elementWithAction(manifest, "androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE"));
        assertTrue(name.find());

        String alias = elementWithAction(manifest, "android.intent.action.VIEW_PERMISSION_USAGE");
        assertTrue(alias.contains("android:targetActivity=\"" + name.group(1) + "\""));
    }
}
