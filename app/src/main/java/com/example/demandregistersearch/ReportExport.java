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
        try (ZipOutputStream zip = new ZipOutputStream(output)) {
            entry(zip, "[Content_Types].xml",
                    "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                    + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                    + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                    + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
                    + "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/></Types>");
            String relationship = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/";
            entry(zip, "_rels/.rels", "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                    + "<Relationship Id=\"rId1\" Type=\"" + relationship + "officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>");
            entry(zip, "xl/workbook.xml", "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\""
                    + " xmlns:r=\"" + relationship.substring(0, relationship.length() - 1)
                    + "\"><sheets><sheet name=\"Report\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>");
            entry(zip, "xl/_rels/workbook.xml.rels", "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                    + "<Relationship Id=\"rId1\" Type=\"" + relationship + "worksheet\" Target=\"worksheets/sheet1.xml\"/></Relationships>");
            zip.putNextEntry(new ZipEntry("xl/worksheets/sheet1.xml"));
            Writer sheet = new OutputStreamWriter(zip, StandardCharsets.UTF_8);
            sheet.write("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>");
            excelRow(sheet, 1, java.util.Collections.singletonList(title));
            excelRow(sheet, 2, headers);
            int nextRow = 3;
            for (List<String> row : rows) excelRow(sheet, nextRow++, row);
            sheet.write("</sheetData></worksheet>");
            sheet.flush();
            zip.closeEntry();
        }
    }

    private static void entry(ZipOutputStream zip, String name, String contents) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(contents.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static void excelRow(Writer sheet, int number, List<String> values) throws IOException {
        sheet.write("<row r=\"" + number + "\">");
        for (String value : values) {
            sheet.write("<c t=\"inlineStr\"><is><t xml:space=\"preserve\">");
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

    private static PdfDocument.Page startPage(PdfDocument pdf, String title, TextPaint paint, int number) {
        PdfDocument.Page page = pdf.startPage(new PdfDocument.PageInfo.Builder(595, 842, number).create());
        page.getCanvas().drawText(title + "   |   " + number, 32, 40, paint);
        return page;
    }
}
