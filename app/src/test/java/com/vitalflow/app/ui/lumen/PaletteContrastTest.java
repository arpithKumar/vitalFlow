package com.vitalflow.app.ui.lumen;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * WCAG AA for the Lumen palette, light and dark: text (ink, muted, signal text, text on the action
 * colour) at least 4.5:1 on every background it sits on; icons and other graphics (each hue on its
 * wash, the page and cards; the signal and action colours) at least 3:1. Reads the real colour files.
 */
public class PaletteContrastTest {

    private static final String[] HUES = {"blue", "violet", "amber", "green", "rose", "magenta"};
    private static final String[] PAGES = {"paper", "card", "paper_alt"};

    private static Map<String, String> colours(String... files) throws IOException {
        Map<String, String> map = new HashMap<>();
        Pattern p = Pattern.compile("<color name=\"(lumen_\\w+)\">#(\\w+)</color>");
        for (String f : files) {
            Matcher m = p.matcher(new String(Files.readAllBytes(Paths.get(f)), StandardCharsets.UTF_8));
            while (m.find()) map.put(m.group(1), m.group(2));
        }
        return map;
    }

    private static double luminance(String hex) {
        String h = hex.substring(hex.length() - 6);
        double[] c = new double[3];
        for (int i = 0; i < 3; i++) {
            double v = Integer.parseInt(h.substring(2 * i, 2 * i + 2), 16) / 255.0;
            c[i] = v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
        }
        return 0.2126 * c[0] + 0.7152 * c[1] + 0.0722 * c[2];
    }

    static double contrast(String a, String b) {
        double la = luminance(a), lb = luminance(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    private static List<String> failures(Map<String, String> c) {
        List<String> pairs = new ArrayList<>(); // "fg bg minimum"
        List<String> backgrounds = new ArrayList<>(List.of(PAGES));
        for (String h : HUES) backgrounds.add("wash_" + h);
        for (String bg : backgrounds) {
            pairs.add("ink " + bg + " 4.5");
            pairs.add("muted " + bg + " 4.5");
            pairs.add("signal_text " + bg + " 4.5");
        }
        for (String h : HUES) {
            pairs.add("hue_" + h + " wash_" + h + " 3");
            for (String page : PAGES) pairs.add("hue_" + h + " " + page + " 3");
        }
        pairs.add("on_action action 4.5");
        for (String page : PAGES) {
            pairs.add("signal " + page + " 3");
            pairs.add("action " + page + " 3");
        }
        List<String> failed = new ArrayList<>();
        for (String pair : pairs) {
            String[] p = pair.split(" ");
            String fg = c.get("lumen_" + p[0]), bg = c.get("lumen_" + p[1]);
            if (fg == null || bg == null) {
                failed.add("missing colour: " + pair);
                continue;
            }
            double ratio = contrast(fg, bg);
            if (ratio < Double.parseDouble(p[2])) {
                failed.add(String.format(Locale.ROOT, "%s on %s: %.2f (needs %s)", p[0], p[1], ratio, p[2]));
            }
        }
        return failed;
    }

    @Test
    public void lightPalette_meetsWcagAA() throws IOException {
        List<String> f = failures(colours("src/main/res/values/colors.xml"));
        assertTrue(String.join("\n", f), f.isEmpty());
    }

    @Test
    public void darkPalette_meetsWcagAA() throws IOException {
        // Dark values override the light ones; anything not overridden is shared.
        List<String> f = failures(colours("src/main/res/values/colors.xml", "src/main/res/values-night/colors.xml"));
        assertTrue(String.join("\n", f), f.isEmpty());
    }
}
