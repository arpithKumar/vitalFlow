package com.vitalflow.app.utils.xlsx;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

/**
 * Reads the cell text of every sheet in an .xlsx file, as VitalFlow's restore needs it: shared and
 * inline strings, numbers (whole numbers without ".0"), booleans, and numbers formatted as dates
 * (returned as yyyy-MM-dd). Handles files written by {@link XlsxWriter}, by Apache POI (older
 * VitalFlow exports) and by spreadsheet apps.
 *
 * <p>Restore files can come from anywhere, so the parser refuses DTDs and external entities, and the
 * archive is limited in size.
 */
public final class XlsxReader {

    static final long MAX_PART_BYTES = 20L * 1024 * 1024;
    static final long MAX_TOTAL_BYTES = 60L * 1024 * 1024;

    /** Built-in number formats that show dates (ECMA-376 part 1, 18.8.30). */
    private static final Set<Integer> BUILT_IN_DATE_FORMATS = Set.of(14, 15, 16, 17, 22, 27, 30, 36, 50, 57);
    /** A custom format is a date if it has a day, month or year code outside quotes and brackets. */
    private static final Pattern DATE_CODES = Pattern.compile("[dmy]", Pattern.CASE_INSENSITIVE);

    private XlsxReader() {
    }

    /** @return each sheet's rows in workbook order; a row's cells are indexed by column, "" when empty */
    public static Map<String, List<List<String>>> read(InputStream in) throws IOException {
        Map<String, byte[]> parts = unzip(in);
        try {
            DocumentBuilder xml = secureBuilder();
            List<String> shared = sharedStrings(xml, parts.get("xl/sharedStrings.xml"));
            Set<Integer> dateStyles = dateStyles(xml, parts.get("xl/styles.xml"));
            Map<String, String> targets = relationships(xml, parts.get("xl/_rels/workbook.xml.rels"));

            Document workbook = parse(xml, require(parts, "xl/workbook.xml"));
            Map<String, List<List<String>>> sheets = new LinkedHashMap<>();
            NodeList sheetNodes = workbook.getElementsByTagNameNS("*", "sheet");
            for (int i = 0; i < sheetNodes.getLength(); i++) {
                Element sheet = (Element) sheetNodes.item(i);
                String target = targets.get(attribute(sheet, "id"));
                if (target == null) continue;
                byte[] part = parts.get(partPath(target));
                if (part == null) continue;
                sheets.put(sheet.getAttribute("name"), rows(xml, part, shared, dateStyles));
            }
            return sheets;
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("Not a readable .xlsx file", e);
        }
    }

    // ---------------------------------------------------------------------------------------------

    private static Map<String, byte[]> unzip(InputStream in) throws IOException {
        Map<String, byte[]> parts = new HashMap<>();
        long total = 0;
        try (ZipInputStream zip = new ZipInputStream(in)) {
            ZipEntry entry;
            byte[] buffer = new byte[8192];
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName();
                boolean wanted = name.equals("xl/workbook.xml") || name.equals("xl/_rels/workbook.xml.rels")
                        || name.equals("xl/sharedStrings.xml") || name.equals("xl/styles.xml")
                        || (name.startsWith("xl/worksheets/") && name.endsWith(".xml"));
                if (entry.isDirectory() || !wanted) continue;
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                long size = 0;
                for (int n; (n = zip.read(buffer)) > 0; ) {
                    size += n;
                    total += n;
                    if (size > MAX_PART_BYTES || total > MAX_TOTAL_BYTES) throw new IOException("File is too large");
                    out.write(buffer, 0, n);
                }
                parts.put(name, out.toByteArray());
            }
        }
        if (!parts.containsKey("xl/workbook.xml")) throw new IOException("Not an .xlsx file");
        return parts;
    }

    private static DocumentBuilder secureBuilder() throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setExpandEntityReferences(false);
        trySet(factory, XMLConstants.FEATURE_SECURE_PROCESSING, true);
        trySet(factory, "http://apache.org/xml/features/disallow-doctype-decl", true);
        trySet(factory, "http://xml.org/sax/features/external-general-entities", false);
        trySet(factory, "http://xml.org/sax/features/external-parameter-entities", false);
        DocumentBuilder builder = factory.newDocumentBuilder();
        // Whatever the parser supports, never fetch anything from outside the file.
        builder.setEntityResolver((publicId, systemId) -> {
            throw new IOException("External entities are not allowed");
        });
        return builder;
    }

    private static void trySet(DocumentBuilderFactory factory, String feature, boolean value) {
        try {
            factory.setFeature(feature, value);
        } catch (javax.xml.parsers.ParserConfigurationException ignored) {
            // Not every platform parser knows every feature; the entity resolver still blocks them.
        }
    }

    private static Document parse(DocumentBuilder xml, byte[] part) throws Exception {
        if (new String(part, 0, Math.min(part.length, 1024), java.nio.charset.StandardCharsets.UTF_8)
                .contains("<!DOCTYPE")) {
            throw new IOException("Document type declarations are not allowed");
        }
        return xml.parse(new ByteArrayInputStream(part));
    }

    private static byte[] require(Map<String, byte[]> parts, String name) throws IOException {
        byte[] part = parts.get(name);
        if (part == null) throw new IOException("Missing " + name);
        return part;
    }

    private static List<String> sharedStrings(DocumentBuilder xml, byte[] part) throws Exception {
        List<String> strings = new ArrayList<>();
        if (part == null) return strings;
        NodeList items = parse(xml, part).getElementsByTagNameNS("*", "si");
        for (int i = 0; i < items.getLength(); i++) strings.add(text((Element) items.item(i)));
        return strings;
    }

    /** Style indexes (cellXfs) whose number format shows a date. */
    private static Set<Integer> dateStyles(DocumentBuilder xml, byte[] part) throws Exception {
        Set<Integer> styles = new HashSet<>();
        if (part == null) return styles;
        Document doc = parse(xml, part);
        Set<Integer> customDateFormats = new HashSet<>();
        NodeList formats = doc.getElementsByTagNameNS("*", "numFmt");
        for (int i = 0; i < formats.getLength(); i++) {
            Element f = (Element) formats.item(i);
            String code = f.getAttribute("formatCode").replaceAll("\"[^\"]*\"|\\[[^]]*]", "");
            if (DATE_CODES.matcher(code).find()) customDateFormats.add(parseInt(f.getAttribute("numFmtId"), -1));
        }
        NodeList cellXfs = doc.getElementsByTagNameNS("*", "cellXfs");
        if (cellXfs.getLength() == 0) return styles;
        int index = 0;
        for (Node n = cellXfs.item(0).getFirstChild(); n != null; n = n.getNextSibling()) {
            if (!(n instanceof Element) || !"xf".equals(n.getLocalName())) continue;
            int id = parseInt(((Element) n).getAttribute("numFmtId"), 0);
            if (BUILT_IN_DATE_FORMATS.contains(id) || customDateFormats.contains(id)) styles.add(index);
            index++;
        }
        return styles;
    }

    private static Map<String, String> relationships(DocumentBuilder xml, byte[] part) throws Exception {
        Map<String, String> targets = new HashMap<>();
        if (part == null) return targets;
        NodeList rels = parse(xml, part).getElementsByTagNameNS("*", "Relationship");
        for (int i = 0; i < rels.getLength(); i++) {
            Element r = (Element) rels.item(i);
            targets.put(r.getAttribute("Id"), r.getAttribute("Target"));
        }
        return targets;
    }

    /** "worksheets/sheet1.xml" or "/xl/worksheets/sheet1.xml" to the zip path. */
    private static String partPath(String target) {
        if (target.startsWith("/")) return target.substring(1);
        return "xl/" + target;
    }

    private static List<List<String>> rows(DocumentBuilder xml, byte[] part, List<String> shared,
                                           Set<Integer> dateStyles) throws Exception {
        List<List<String>> rows = new ArrayList<>();
        NodeList rowNodes = parse(xml, part).getElementsByTagNameNS("*", "row");
        for (int i = 0; i < rowNodes.getLength(); i++) {
            Element rowEl = (Element) rowNodes.item(i);
            int rowIndex = parseInt(rowEl.getAttribute("r"), rows.size() + 1) - 1;
            while (rows.size() <= rowIndex) rows.add(new ArrayList<>());
            List<String> row = rows.get(rowIndex);
            int next = 0;
            for (Node n = rowEl.getFirstChild(); n != null; n = n.getNextSibling()) {
                if (!(n instanceof Element) || !"c".equals(n.getLocalName())) continue;
                Element cell = (Element) n;
                int column = cell.hasAttribute("r") ? XlsxCells.columnIndex(cell.getAttribute("r")) : next;
                if (column < 0) column = next;
                next = column + 1;
                while (row.size() <= column) row.add("");
                row.set(column, cellText(cell, shared, dateStyles));
            }
        }
        return rows;
    }

    private static String cellText(Element cell, List<String> shared, Set<Integer> dateStyles) {
        String type = cell.getAttribute("t");
        String value = childText(cell, "v");
        switch (type) {
            case "s": {
                int i = parseInt(value, -1);
                return i >= 0 && i < shared.size() ? shared.get(i).trim() : "";
            }
            case "inlineStr": {
                NodeList is = cell.getElementsByTagNameNS("*", "is");
                return is.getLength() > 0 ? text((Element) is.item(0)).trim() : "";
            }
            case "str":
                return value.trim();
            case "b":
                return "1".equals(value) ? "true" : "false";
            case "e":
                return "";
            default:
                if (value.isEmpty()) return "";
                try {
                    double d = Double.parseDouble(value);
                    if (dateStyles.contains(parseInt(cell.getAttribute("s"), 0))) return excelDate(d);
                    return d == Math.rint(d) && Math.abs(d) < 1e15 ? String.valueOf((long) d) : String.valueOf(d);
                } catch (NumberFormatException e) {
                    return value.trim();
                }
        }
    }

    /** Excel serial date (1900 system) to yyyy-MM-dd. */
    private static String excelDate(double serial) {
        long millis = Math.round((serial - 25569) * 86_400_000d); // 25569 = days from 1899-12-30 to 1970-01-01
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(new Date(millis));
    }

    /** Text of all t elements below, skipping phonetic runs (rPh). */
    private static String text(Element element) {
        StringBuilder sb = new StringBuilder();
        NodeList ts = element.getElementsByTagNameNS("*", "t");
        for (int i = 0; i < ts.getLength(); i++) {
            Node t = ts.item(i);
            if (t.getParentNode() != null && "rPh".equals(t.getParentNode().getLocalName())) continue;
            sb.append(t.getTextContent());
        }
        return sb.toString();
    }

    private static String childText(Element parent, String localName) {
        for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element && localName.equals(n.getLocalName())) return n.getTextContent();
        }
        return "";
    }

    private static String attribute(Element element, String localName) {
        String value = element.getAttributeNS("http://schemas.openxmlformats.org/officeDocument/2006/relationships", localName);
        return value.isEmpty() ? element.getAttribute("r:" + localName) : value;
    }

    private static int parseInt(String s, int fallback) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
