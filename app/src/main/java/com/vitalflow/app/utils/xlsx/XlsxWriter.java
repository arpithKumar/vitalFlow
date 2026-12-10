package com.vitalflow.app.utils.xlsx;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Writes a small .xlsx workbook (Office Open XML, ECMA-376): text and number cells, a bold first row
 * and fixed column widths. An .xlsx file is a zip of XML parts, so the platform's zip support is all
 * that is needed. Replaces Apache POI, which made the app about 3 MB larger and slowed every release
 * build.
 */
public final class XlsxWriter {

    /** One worksheet. Cells are {@link String} or {@link Number}; null is an empty cell. */
    public static final class Sheet {
        final String name;
        final List<List<Object>> rows = new ArrayList<>();

        /** The tab's colour (ARGB), or 0 for none. */
        int tab;

        Sheet(String name) {
            this.name = name;
        }

        public Sheet tab(int argb) {
            this.tab = argb;
            return this;
        }

        /** The first row is shown in bold. */
        public Sheet row(Object... cells) {
            List<Object> row = new ArrayList<>();
            for (Object c : cells) row.add(c);
            rows.add(row);
            return this;
        }
    }

    private final List<Sheet> sheets = new ArrayList<>();
    /** The header row's fill, text and bottom line (ARGB); 0 = plain bold. */
    private int headerFill, headerInk, headerLine;

    /** Colours the header row: a fill, its text, and a hairline under it. */
    public XlsxWriter look(int fill, int ink, int line) {
        this.headerFill = fill;
        this.headerInk = ink;
        this.headerLine = line;
        return this;
    }

    /** Sheet names must be 1 to 31 characters, without : \ / ? * [ ]. */
    public Sheet sheet(String name) {
        if (name.isEmpty() || name.length() > 31 || name.matches(".*[:\\\\/?*\\[\\]].*")) {
            throw new IllegalArgumentException("Invalid sheet name: " + name);
        }
        Sheet sheet = new Sheet(name);
        sheets.add(sheet);
        return sheet;
    }

    public void write(OutputStream out) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            put(zip, "[Content_Types].xml", contentTypes());
            put(zip, "_rels/.rels", XML + "<Relationships xmlns=\"" + PKG_RELS + "\">"
                    + "<Relationship Id=\"rId1\" Type=\"" + DOC_RELS + "/officeDocument\" Target=\"xl/workbook.xml\"/>"
                    + "</Relationships>");
            put(zip, "xl/workbook.xml", workbook());
            put(zip, "xl/_rels/workbook.xml.rels", workbookRels());
            put(zip, "xl/styles.xml", styles());
            for (int i = 0; i < sheets.size(); i++) {
                put(zip, "xl/worksheets/sheet" + (i + 1) + ".xml", worksheet(sheets.get(i)));
            }
        }
    }

    // ---------------------------------------------------------------------------------------------

    private static final String XML = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n";
    private static final String MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    private static final String DOC_RELS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
    private static final String PKG_RELS = "http://schemas.openxmlformats.org/package/2006/relationships";
    private static final String CT = "application/vnd.openxmlformats-officedocument.spreadsheetml.";
    private static final int COLUMN_WIDTH = 18;

    /** Style 0 is the default; style 1 is the header row (bold, coloured when a look is set). */
    private String styles() {
        boolean look = headerFill != 0;
        String ink = look ? "<color rgb=\"" + argb(headerInk) + "\"/>" : "";
        String fill = look ? "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"" + argb(headerFill)
                + "\"/><bgColor indexed=\"64\"/></patternFill></fill>" : "";
        String line = look ? "<border><left/><right/><top/><bottom style=\"thin\"><color rgb=\"" + argb(headerLine)
                + "\"/></bottom><diagonal/></border>" : "";
        return XML + "<styleSheet xmlns=\"" + MAIN + "\">"
                + "<fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font>"
                + "<font><b/><sz val=\"11\"/>" + ink + "<name val=\"Calibri\"/></font></fonts>"
                + "<fills count=\"" + (look ? 3 : 2) + "\"><fill><patternFill patternType=\"none\"/></fill>"
                + "<fill><patternFill patternType=\"gray125\"/></fill>" + fill + "</fills>"
                + "<borders count=\"" + (look ? 2 : 1) + "\"><border><left/><right/><top/><bottom/><diagonal/></border>" + line + "</borders>"
                + "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>"
                + "<cellXfs count=\"2\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>"
                + "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"" + (look ? 2 : 0) + "\" borderId=\"" + (look ? 1 : 0)
                + "\" xfId=\"0\" applyFont=\"1\"" + (look ? " applyFill=\"1\" applyBorder=\"1\"" : "") + "/></cellXfs>"
                + "</styleSheet>";
    }

    private static String argb(int color) {
        return String.format(java.util.Locale.ROOT, "%08X", color);
    }

    private String contentTypes() {
        StringBuilder sb = new StringBuilder(XML)
                .append("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">")
                .append("<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>")
                .append("<Default Extension=\"xml\" ContentType=\"application/xml\"/>")
                .append("<Override PartName=\"/xl/workbook.xml\" ContentType=\"").append(CT).append("sheet.main+xml\"/>")
                .append("<Override PartName=\"/xl/styles.xml\" ContentType=\"").append(CT).append("styles+xml\"/>");
        for (int i = 1; i <= sheets.size(); i++) {
            sb.append("<Override PartName=\"/xl/worksheets/sheet").append(i)
                    .append(".xml\" ContentType=\"").append(CT).append("worksheet+xml\"/>");
        }
        return sb.append("</Types>").toString();
    }

    private String workbook() {
        StringBuilder sb = new StringBuilder(XML).append("<workbook xmlns=\"").append(MAIN)
                .append("\" xmlns:r=\"").append(DOC_RELS).append("\"><sheets>");
        for (int i = 0; i < sheets.size(); i++) {
            sb.append("<sheet name=\"").append(escape(sheets.get(i).name)).append("\" sheetId=\"").append(i + 1)
                    .append("\" r:id=\"rId").append(i + 1).append("\"/>");
        }
        return sb.append("</sheets></workbook>").toString();
    }

    private String workbookRels() {
        StringBuilder sb = new StringBuilder(XML).append("<Relationships xmlns=\"").append(PKG_RELS).append("\">");
        int i = 1;
        for (; i <= sheets.size(); i++) {
            sb.append("<Relationship Id=\"rId").append(i).append("\" Type=\"").append(DOC_RELS)
                    .append("/worksheet\" Target=\"worksheets/sheet").append(i).append(".xml\"/>");
        }
        sb.append("<Relationship Id=\"rId").append(i).append("\" Type=\"").append(DOC_RELS)
                .append("/styles\" Target=\"styles.xml\"/>");
        return sb.append("</Relationships>").toString();
    }

    private static String worksheet(Sheet sheet) {
        int columns = 0;
        for (List<Object> row : sheet.rows) columns = Math.max(columns, row.size());
        StringBuilder sb = new StringBuilder(XML).append("<worksheet xmlns=\"").append(MAIN).append("\">");
        if (sheet.tab != 0) sb.append("<sheetPr><tabColor rgb=\"").append(argb(sheet.tab)).append("\"/></sheetPr>");
        if (!sheet.rows.isEmpty()) {
            // The header row stays in view while scrolling.
            sb.append("<sheetViews><sheetView workbookViewId=\"0\"><pane ySplit=\"1\" topLeftCell=\"A2\" ")
                    .append("activePane=\"bottomLeft\" state=\"frozen\"/></sheetView></sheetViews>");
        }
        if (columns > 0) {
            sb.append("<cols><col min=\"1\" max=\"").append(columns).append("\" width=\"").append(COLUMN_WIDTH)
                    .append("\" customWidth=\"1\"/></cols>");
        }
        sb.append("<sheetData>");
        for (int r = 0; r < sheet.rows.size(); r++) {
            List<Object> row = sheet.rows.get(r);
            String style = r == 0 ? " s=\"1\"" : "";
            sb.append("<row r=\"").append(r + 1).append("\">");
            for (int c = 0; c < row.size(); c++) {
                Object value = row.get(c);
                if (value == null) continue;
                String ref = XlsxCells.columnName(c) + (r + 1);
                if (value instanceof Number && isFinite((Number) value)) {
                    sb.append("<c r=\"").append(ref).append('"').append(style).append("><v>")
                            .append(number((Number) value)).append("</v></c>");
                } else {
                    sb.append("<c r=\"").append(ref).append('"').append(style).append(" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                            .append(escape(String.valueOf(value))).append("</t></is></c>");
                }
            }
            sb.append("</row>");
        }
        return sb.append("</sheetData></worksheet>").toString();
    }

    private static boolean isFinite(Number n) {
        return !(n instanceof Double || n instanceof Float) || Double.isFinite(n.doubleValue());
    }

    private static String number(Number n) {
        if (n instanceof Double || n instanceof Float) {
            double d = n.doubleValue();
            return d == Math.rint(d) && Math.abs(d) < 1e15 ? String.valueOf((long) d) : String.valueOf(d);
        }
        return String.valueOf(n);
    }

    /** XML text and attribute escaping; drops characters XML 1.0 cannot hold. */
    static String escape(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            switch (ch) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                default -> {
                    if (ch >= 0x20 || ch == '\t' || ch == '\n' || ch == '\r') sb.append(ch);
                }
            }
        }
        return sb.toString();
    }

    private static void put(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
