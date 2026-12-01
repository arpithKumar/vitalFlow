package com.vitalflow.app.utils.xlsx;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** The app's own .xlsx writer and reader, which replace Apache POI. */
public class XlsxRoundTripTest {

    private static Map<String, List<List<String>>> roundTrip(XlsxWriter writer) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writer.write(out);
        return XlsxReader.read(new ByteArrayInputStream(out.toByteArray()));
    }

    @Test
    public void readsBackWhatWasWritten_textNumbersAndSheetOrder() throws IOException {
        XlsxWriter w = new XlsxWriter();
        w.sheet("Medications").row("Name", "Pills Left").row("Metformin 500", 30).row("Vitamin D", 7.5);
        w.sheet("Cycle History").row("Date", "Flow?").row("2026-11-01", "Yes");

        Map<String, List<List<String>>> sheets = roundTrip(w);

        assertEquals(List.of("Medications", "Cycle History"), List.copyOf(sheets.keySet()));
        assertEquals(List.of("Metformin 500", "30"), sheets.get("Medications").get(1));
        assertEquals(List.of("Vitamin D", "7.5"), sheets.get("Medications").get(2));
        assertEquals(List.of("2026-11-01", "Yes"), sheets.get("Cycle History").get(1));
    }

    @Test
    public void keepsCharactersThatNeedEscaping_andEmoji() throws IOException {
        XlsxWriter w = new XlsxWriter();
        w.sheet("Notes").row("Head").row("<b>&\"quotes\"", "Good 🙂");

        assertEquals(List.of("<b>&\"quotes\"", "Good 🙂"), roundTrip(w).get("Notes").get(1));
    }

    @Test
    public void emptyCellsKeepTheirColumns() throws IOException {
        XlsxWriter w = new XlsxWriter();
        w.sheet("S").row("a", null, "c");

        assertEquals(List.of("a", "", "c"), roundTrip(w).get("S").get(0));
    }

    @Test
    public void columnNames_beyondZ() {
        assertEquals("A", XlsxCells.columnName(0));
        assertEquals("Z", XlsxCells.columnName(25));
        assertEquals("AA", XlsxCells.columnName(26));
        assertEquals(27, XlsxCells.columnIndex("AB12"));
    }

    @Test
    public void readsAnExportMadeByTheOldVersion() throws IOException {
        // Written by Apache POI in the layout of the previous DataExportHelper: shared strings,
        // numeric cells, a bold header style. Restoring older backups must keep working.
        Map<String, List<List<String>>> sheets;
        try (InputStream in = getClass().getResourceAsStream("/xlsx/poi_export_sample.xlsx")) {
            sheets = XlsxReader.read(in);
        }
        List<List<String>> meds = sheets.get("Medications");
        assertEquals("Name", meds.get(0).get(0));
        assertEquals("Metformin", meds.get(1).get(0));
        assertEquals("30", meds.get(1).get(10));
        assertEquals("2", meds.get(1).get(4));
        assertEquals("Yes", sheets.get("Cycle History").get(1).get(1));
        assertEquals("2026-11-02", sheets.get("Cycle History").get(2).get(0)); // a real date cell
    }

    @Test
    public void refusesExternalEntities() throws IOException {
        byte[] file = zip("xl/workbook.xml",
                "<?xml version=\"1.0\"?><!DOCTYPE x [<!ENTITY e SYSTEM \"file:///etc/hosts\">]>"
                        + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">&e;</workbook>");

        assertThrows(IOException.class, () -> XlsxReader.read(new ByteArrayInputStream(file)));
    }

    @Test
    public void refusesSomethingThatIsNotAWorkbook() throws IOException {
        byte[] file = zip("hello.txt", "not a spreadsheet");

        IOException e = assertThrows(IOException.class, () -> XlsxReader.read(new ByteArrayInputStream(file)));
        assertTrue(e.getMessage().contains("xlsx"));
    }

    private static byte[] zip(String name, String content) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry(name));
            zip.write(content.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return out.toByteArray();
    }
}
