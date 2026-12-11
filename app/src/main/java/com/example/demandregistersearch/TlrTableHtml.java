package com.example.demandregistersearch;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

final class TlrTableHtml {
    private TlrTableHtml() {}

    static String render(List<String> headers, List<List<String>> rows) {
        return render(headers, rows, false, true);
    }

    static String renderBlue(List<String> headers, List<List<String>> rows) {
        return render(headers, rows, true, false);
    }

    static String renderBlueWithTotals(List<String> headers, List<List<String>> rows) {
        return render(headers, rows, true, true);
    }

    private static String render(List<String> headers, List<List<String>> rows, boolean blue, boolean showTotals) {
        String palette = blue
                ? "body{background:#edf5ff;color:#132f55}"
                    + "th,td{border-color:#acc5e8}"
                    + "th{position:sticky;top:0;background:#174887;color:#fff}"
                    + "tr.totals td{font-weight:bold;background:#d7e8ff}"
                    + "tbody tr:nth-child(odd){background:#fff}"
                    + "tbody tr:nth-child(even){background:#e5f0ff}"
                : "body{color:#19382c}th{background:#dfede5}"
                    + "tr.totals td{font-weight:bold;background:#edf5ef}";
        StringBuilder page = new StringBuilder("<!doctype html><html><head><meta charset='utf-8'>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1,maximum-scale=5'>"
                + "<style>body{font:14px sans-serif;margin:4px}table{border-collapse:collapse}"
                + "th,td{padding:8px;border:1px solid #a6b7af;min-width:85px}th{text-align:left}"
                + palette + "*{user-select:none}</style></head><body><table><thead><tr>");
        for (String header : headers) page.append("<th>").append(escape(header)).append("</th>");
        page.append("</tr>");
        if (showTotals) {
            page.append("<tr class='totals'>");
            for (String value : totals(headers, rows)) page.append("<td>").append(escape(value)).append("</td>");
            page.append("</tr>");
        }
        page.append("</thead><tbody>");
        for (List<String> row : rows) {
            page.append("<tr>");
            for (String cell : row) page.append("<td>").append(escape(cell)).append("</td>");
            page.append("</tr>");
        }
        return page.append("</tbody></table></body></html>").toString();
    }

    static List<String> totals(List<String> headers, List<List<String>> rows) {
        List<String> values = new java.util.ArrayList<>(headers.size());
        for (int i = 0; i < headers.size(); i++) {
            String header = headers.get(i).toLowerCase(Locale.ROOT);
            values.add(i == 0 ? "Total Amount" : header.startsWith("fee details / ") ? total(rows, i) : "");
        }
        return values;
    }

    private static String total(List<List<String>> rows, int index) {
        BigDecimal total = BigDecimal.ZERO;
        for (List<String> row : rows) {
            if (index >= row.size()) continue;
            String value = row.get(index).replaceAll("[,₹\\s\\u00a0]", "").replaceFirst("(?i)^rs\\.?", "");
            if (value.isEmpty() || "-".equals(value) || "NA".equalsIgnoreCase(value)
                    || "N/A".equalsIgnoreCase(value)) continue;
            try {
                total = total.add(new BigDecimal(value));
            } catch (NumberFormatException unreadable) {
                return "Total unavailable";
            }
        }
        return "₹" + total.toPlainString();
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
