package com.vitalflow.app.utils.xlsx;

/** Cell references: column 0 is "A", 26 is "AA"; "C7" is column 2. */
final class XlsxCells {

    private XlsxCells() {
    }

    static String columnName(int index) {
        StringBuilder sb = new StringBuilder();
        for (int n = index + 1; n > 0; n = (n - 1) / 26) sb.insert(0, (char) ('A' + (n - 1) % 26));
        return sb.toString();
    }

    /** @return the zero-based column of a reference such as "C7", or -1 if it has no letters */
    static int columnIndex(String reference) {
        int index = 0;
        int i = 0;
        for (; i < reference.length() && Character.isLetter(reference.charAt(i)); i++) {
            index = index * 26 + (Character.toUpperCase(reference.charAt(i)) - 'A' + 1);
        }
        return i == 0 ? -1 : index - 1;
    }
}
