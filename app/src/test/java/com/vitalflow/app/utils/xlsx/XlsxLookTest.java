package com.vitalflow.app.utils.xlsx;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** The export's Lumen look: header fill and ink, a hairline, a frozen header and coloured tabs. */
public class XlsxLookTest {

    private static byte[] write(XlsxWriter w) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        w.write(out);
        return out.toByteArray();
    }

    private static Map<String, String> parts(byte[] xlsx) throws IOException {
        Map<String, String> parts = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(xlsx))) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                parts.put(e.getName(), new String(zip.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return parts;
    }

    private static XlsxWriter styled() {
        XlsxWriter w = new XlsxWriter().look(0xFFF2EEE6, 0xFF1F1B2D, 0xFFE4DED3);
        w.sheet("Medications").tab(0xFF6650C0).row("Name", "Pills Left").row("Metformin", 30);
        return w;
    }

    @Test
    public void headerUsesTheFillInkAndHairline() throws IOException {
        String styles = parts(write(styled())).get("xl/styles.xml");
        assertTrue(styles, styles.contains("FFF2EEE6"));
        assertTrue(styles, styles.contains("FF1F1B2D"));
        assertTrue(styles, styles.contains("FFE4DED3"));
    }

    @Test
    public void sheetHasItsTabColourAndAFrozenHeader() throws IOException {
        String sheet = parts(write(styled())).get("xl/worksheets/sheet1.xml");
        assertTrue(sheet, sheet.contains("<tabColor rgb=\"FF6650C0\"/>"));
        assertTrue(sheet, sheet.contains("state=\"frozen\""));
    }

    @Test
    public void styledFileReadsBackTheSame() throws IOException {
        Map<String, List<List<String>>> sheets = XlsxReader.read(new ByteArrayInputStream(write(styled())));
        assertEquals(List.of("Name", "Pills Left"), sheets.get("Medications").get(0));
        assertEquals(List.of("Metformin", "30"), sheets.get("Medications").get(1));
    }
}
