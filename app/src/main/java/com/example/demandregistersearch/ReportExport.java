package com.example.demandregistersearch;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.pdf.PdfDocument;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

final class ReportExport {
    private ReportExport() {}

    static void excel(OutputStream output, String title, List<String> headers, List<List<String>> rows)
            throws IOException {
        excel(output, title, headers, rows, false);
    }

    static void excel(OutputStream output, String title, List<String> headers, List<List<String>> rows,
            boolean styled) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(output)) {
            entry(zip, "[Content_Types].xml",
                    "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                    + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                    + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                    + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
                    + "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
                    + (styled ? "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>" : "")
                    + "</Types>");
            String relationship = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/";
            entry(zip, "_rels/.rels", "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                    + "<Relationship Id=\"rId1\" Type=\"" + relationship + "officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>");
            entry(zip, "xl/workbook.xml", "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\""
                    + " xmlns:r=\"" + relationship.substring(0, relationship.length() - 1)
                    + "\"><sheets><sheet name=\"Report\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>");
            entry(zip, "xl/_rels/workbook.xml.rels", "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                    + "<Relationship Id=\"rId1\" Type=\"" + relationship + "worksheet\" Target=\"worksheets/sheet1.xml\"/>"
                    + (styled ? "<Relationship Id=\"rId2\" Type=\"" + relationship + "styles\" Target=\"styles.xml\"/>" : "")
                    + "</Relationships>");
            if (styled) entry(zip, "xl/styles.xml", EPMIS_STYLES);
            zip.putNextEntry(new ZipEntry("xl/worksheets/sheet1.xml"));
            Writer sheet = new OutputStreamWriter(zip, StandardCharsets.UTF_8);
            sheet.write("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">");
            if (styled) sheet.write("<sheetViews><sheetView workbookViewId=\"0\"><pane ySplit=\"2\" topLeftCell=\"A3\" activePane=\"bottomLeft\" state=\"frozen\"/></sheetView></sheetViews>"
                    + "<cols><col min=\"1\" max=\"1\" width=\"62\" customWidth=\"1\"/>"
                    + "<col min=\"2\" max=\"2\" width=\"25\" customWidth=\"1\"/></cols>");
            sheet.write("<sheetData>");
            excelRow(sheet, 1, styled ? java.util.Arrays.asList(title, "") : java.util.Collections.singletonList(title), styled);
            excelRow(sheet, 2, headers, styled);
            int nextRow = 3;
            for (List<String> row : rows) excelRow(sheet, nextRow++, row, styled);
            sheet.write("</sheetData>");
            if (styled) sheet.write("<mergeCells count=\"1\"><mergeCell ref=\"A1:B1\"/></mergeCells>");
            sheet.write("</worksheet>");
            sheet.flush();
            zip.closeEntry();
        }
    }

    private static final String EPMIS_STYLES =
            "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
            + "<fonts count=\"3\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font>"
            + "<font><b/><sz val=\"11\"/><color rgb=\"FFFFFFFF\"/><name val=\"Calibri\"/></font>"
            + "<font><b/><sz val=\"11\"/><color rgb=\"FF164A86\"/><name val=\"Calibri\"/></font></fonts>"
            + "<fills count=\"5\"><fill><patternFill patternType=\"none\"/></fill>"
            + "<fill><patternFill patternType=\"gray125\"/></fill>"
            + fill("FF174B85") + fill("FFF8FBFF") + fill("FFEDF5FF") + "</fills>"
            + "<borders count=\"2\"><border><left/><right/><top/><bottom/><diagonal/></border>"
            + "<border>" + edge("left") + edge("right") + edge("top") + edge("bottom") + "<diagonal/></border></borders>"
            + "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>"
            + "<cellXfs count=\"6\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>"
            + cellStyle(1, 2) + cellStyle(2, 3) + cellStyle(0, 3)
            + cellStyle(2, 4) + cellStyle(0, 4) + "</cellXfs>"
            + "<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles></styleSheet>";

    private static String edge(String side) {
        return "<" + side + " style=\"thin\"><color rgb=\"FFC4D9F1\"/></" + side + ">";
    }

    private static String fill(String color) {
        return "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"" + color + "\"/>"
                + "<bgColor indexed=\"64\"/></patternFill></fill>";
    }

    private static String cellStyle(int font, int fill) {
        return "<xf numFmtId=\"0\" fontId=\"" + font + "\" fillId=\"" + fill
                + "\" borderId=\"1\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\" applyAlignment=\"1\">"
                + "<alignment vertical=\"center\" wrapText=\"1\"/></xf>";
    }

    private static void entry(ZipOutputStream zip, String name, String contents) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(contents.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static void excelRow(Writer sheet, int number, List<String> values, boolean styled) throws IOException {
        String height = styled && number < 3 ? " ht=\"24\" customHeight=\"1\"" : "";
        sheet.write("<row r=\"" + number + "\"" + height + ">");
        for (int i = 0; i < values.size(); i++) {
            String value = values.get(i);
            int style = number <= 2 ? 1 : (number % 2 == 0 ? 4 : 2) + (i == 0 ? 0 : 1);
            sheet.write("<c t=\"inlineStr\"" + (styled ? " s=\"" + style + "\"" : "") + "><is><t xml:space=\"preserve\">");
            sheet.write(value.replaceAll("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F]", "")
                    .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"));
            sheet.write("</t></is></c>");
        }
        sheet.write("</row>");
    }

    static void pdf(OutputStream output, String title, List<String> headers, List<List<String>> rows)
            throws IOException {
        TextPaint paint = new TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.BLACK);
        paint.setTextSize(11);
        PdfDocument pdf = new PdfDocument();
        PdfDocument.Page page = null;
        try {
            int number = 1;
            page = startPage(pdf, title, paint, number);
            int y = 64;
            for (List<String> row : rows) {
                for (int i = 0; i < row.size(); i++) {
                    String text = headers.get(i) + ": " + row.get(i);
                    StaticLayout line = StaticLayout.Builder.obtain(text, 0, text.length(), paint, 531)
                            .setAlignment(Layout.Alignment.ALIGN_NORMAL).build();
                    for (int part = 0; part < line.getLineCount(); part++) {
                        int top = line.getLineTop(part);
                        int height = line.getLineBottom(part) - top;
                        if (y + height > 808) {
                            pdf.finishPage(page);
                            page = null;
                            page = startPage(pdf, title, paint, ++number);
                            y = 64;
                        }
                        Canvas canvas = page.getCanvas();
                        canvas.save();
                        canvas.clipRect(32, y, 563, y + height);
                        canvas.translate(32, y - top);
                        line.draw(canvas);
                        canvas.restore();
                        y += height;
                    }
                }
                y += 12;
            }
            pdf.finishPage(page);
            page = null;
            pdf.writeTo(output);
        } finally {
            if (page != null) pdf.finishPage(page);
            pdf.close();
        }
    }

    private static final int TABLE_PAGE_WIDTH = 1191;
    private static final int TABLE_PAGE_HEIGHT = 842;
    private static final int TABLE_MARGIN = 24;
    private static final int CELL_PADDING = 5;

    static void tablePdf(OutputStream output, String title, List<String> headers, List<List<String>> rows,
            boolean showTotals) throws IOException {
        if (headers.isEmpty()) throw new IOException("No report columns");
        int tableWidth = Math.max(TABLE_PAGE_WIDTH, headers.size() * (2 * CELL_PADDING + 24) + 2 * TABLE_MARGIN);
        int columnWidth = (tableWidth - 2 * TABLE_MARGIN) / headers.size();
        TextPaint text = new TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        text.setColor(Color.BLACK);
        text.setTextSize(9);
        TextPaint heading = new TextPaint(text);
        heading.setFakeBoldText(true);
        TablePdfRow header = new TablePdfRow(headers, heading, headers.size(), columnWidth);
        TablePdfRow totals = showTotals
                ? new TablePdfRow(TlrTableHtml.totals(headers, rows), heading, headers.size(), columnWidth) : null;
        android.graphics.Paint grid = new android.graphics.Paint();
        PdfDocument pdf = new PdfDocument();
        PdfDocument.Page page = null;
        try {
            int pageNumber = 0;
            int y = 0;
            int bottom = 0;
            for (int rowIndex = 0; rowIndex < Math.max(1, rows.size()); rowIndex++) {
                TablePdfRow row = rows.isEmpty() ? null : new TablePdfRow(rows.get(rowIndex), text, headers.size(), columnWidth);
                int height = row == null ? 0 : row.height;
                if (page == null || y + height > bottom) {
                    if (page != null) {
                        pdf.finishPage(page);
                        page = null;
                    }
                    int pageHeight = Math.max(TABLE_PAGE_HEIGHT, 52 + header.height + (totals == null ? 0 : totals.height) + height + TABLE_MARGIN);
                    page = pdf.startPage(new PdfDocument.PageInfo.Builder(tableWidth, pageHeight, ++pageNumber).create());
                    page.getCanvas().drawText(title + "   |   " + pageNumber, TABLE_MARGIN, 32, heading);
                    y = 52;
                    header.draw(page.getCanvas(), grid, y, columnWidth, 0xffdfede5);
                    y += header.height;
                    if (totals != null) {
                        totals.draw(page.getCanvas(), grid, y, columnWidth, 0xffedf5ef);
                        y += totals.height;
                    }
                    bottom = pageHeight - TABLE_MARGIN;
                }
                if (row != null) {
                    row.draw(page.getCanvas(), grid, y, columnWidth, Color.WHITE);
                    y += row.height;
                }
            }
            pdf.finishPage(page);
            page = null;
            pdf.writeTo(output);
        } finally {
            if (page != null) pdf.finishPage(page);
            pdf.close();
        }
    }

    private static final class TablePdfRow {
        final StaticLayout[] cells;
        final int height;

        TablePdfRow(List<String> values, TextPaint paint, int columns, int columnWidth) {
            cells = new StaticLayout[columns];
            int contentHeight = 0;
            for (int i = 0; i < columns; i++) {
                String text = i < values.size() ? values.get(i) : "";
                cells[i] = StaticLayout.Builder.obtain(text, 0, text.length(), paint, columnWidth - 2 * CELL_PADDING)
                        .setAlignment(Layout.Alignment.ALIGN_NORMAL).build();
                contentHeight = Math.max(contentHeight, cells[i].getHeight());
            }
            height = contentHeight + 2 * CELL_PADDING;
        }

        void draw(Canvas canvas, android.graphics.Paint grid, int y, int columnWidth, int background) {
            for (int i = 0; i < cells.length; i++) {
                int x = TABLE_MARGIN + i * columnWidth;
                grid.setStyle(android.graphics.Paint.Style.FILL);
                grid.setColor(background);
                canvas.drawRect(x, y, x + columnWidth, y + height, grid);
                grid.setStyle(android.graphics.Paint.Style.STROKE);
                grid.setStrokeWidth(.5f);
                grid.setColor(0xffa6b7af);
                canvas.drawRect(x, y, x + columnWidth, y + height, grid);
                canvas.save();
                canvas.translate(x + CELL_PADDING, y + CELL_PADDING);
                cells[i].draw(canvas);
                canvas.restore();
            }
        }
    }

    private static PdfDocument.Page startPage(PdfDocument pdf, String title, TextPaint paint, int number) {
        PdfDocument.Page page = pdf.startPage(new PdfDocument.PageInfo.Builder(595, 842, number).create());
        page.getCanvas().drawText(title + "   |   " + number, 32, 40, paint);
        return page;
    }
}
