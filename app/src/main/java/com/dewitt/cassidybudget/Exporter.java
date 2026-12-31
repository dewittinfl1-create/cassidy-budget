package com.dewitt.cassidybudget;

import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Editable-redo export engine shared by Wave 1 apps.
 * PDF via Android PdfDocument; DOCX via hand-written ZIP/XML
 * (no POI/iText license traps). Fully offline.
 */
final class Exporter {

    private Exporter() {
    }

    static byte[] pdf(String title, List<String> lines) throws Exception {
        PdfDocument doc = new PdfDocument();
        Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        titlePaint.setTextSize(20f);
        titlePaint.setFakeBoldText(true);
        Paint body = new Paint(Paint.ANTI_ALIAS_FLAG);
        body.setTextSize(12.5f);
        Paint head = new Paint(Paint.ANTI_ALIAS_FLAG);
        head.setTextSize(14f);
        head.setFakeBoldText(true);

        int pageW = 612, pageH = 792, margin = 54;
        int maxW = pageW - margin * 2;
        int pageNum = 1;
        PdfDocument.Page page = doc.startPage(
                new PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create());
        float y = margin + 20;
        page.getCanvas().drawText(title, margin, y, titlePaint);
        y += 34;
        for (String raw : lines) {
            boolean isHead = raw.startsWith("## ");
            String text = isHead ? raw.substring(3) : raw;
            Paint p = isHead ? head : body;
            if (text.isEmpty()) {
                y += 10;
                continue;
            }
            for (String part : wrap(text, p, maxW)) {
                if (y > pageH - margin) {
                    doc.finishPage(page);
                    pageNum++;
                    page = doc.startPage(new PdfDocument.PageInfo.Builder(
                            pageW, pageH, pageNum).create());
                    y = margin + 14;
                }
                page.getCanvas().drawText(part, margin, y, p);
                y += isHead ? 24 : 18;
            }
            if (isHead) y += 4;
        }
        doc.finishPage(page);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        doc.writeTo(out);
        doc.close();
        return out.toByteArray();
    }

    private static java.util.List<String> wrap(String text, Paint p, int maxW) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String hard : text.split("\n", -1)) {
            if (hard.isEmpty()) {
                out.add("");
                continue;
            }
            StringBuilder cur = new StringBuilder();
            for (String word : hard.split(" ")) {
                String trial = cur.length() == 0 ? word : cur + " " + word;
                if (p.measureText(trial) > maxW && cur.length() > 0) {
                    out.add(cur.toString());
                    cur = new StringBuilder(word);
                } else {
                    cur = new StringBuilder(trial);
                }
            }
            out.add(cur.toString());
        }
        return out;
    }

    static byte[] docx(String title, List<String> lines) throws Exception {
        StringBuilder xml = new StringBuilder();
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>");
        xml.append("<w:document xmlns:w=\"http://schemas.openxmlformats.org/"
                + "wordprocessingml/2006/main\"><w:body>");
        xml.append(para(title, true, 36));
        for (String raw : lines) {
            if (raw.startsWith("## ")) {
                xml.append(para(raw.substring(3), true, 28));
            } else if (raw.isEmpty()) {
                xml.append(para("", false, 22));
            } else {
                for (String part : raw.split("\n", -1)) {
                    xml.append(para(part, false, 22));
                }
            }
        }
        xml.append("</w:body></w:document>");

        String contentTypes = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                + "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>"
                + "</Types>";
        String rels = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/>"
                + "</Relationships>";

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            put(zip, "[Content_Types].xml", contentTypes);
            put(zip, "_rels/.rels", rels);
            put(zip, "word/document.xml", xml.toString());
        }
        return out.toByteArray();
    }

    private static void put(ZipOutputStream zip, String name, String data)
            throws Exception {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(data.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static String para(String text, boolean bold, int halfPoints) {
        StringBuilder b = new StringBuilder("<w:p><w:r><w:rPr>");
        if (bold) b.append("<w:b/>");
        b.append("<w:sz w:val=\"").append(halfPoints).append("\"/></w:rPr>");
        b.append("<w:t xml:space=\"preserve\">").append(esc(text)).append("</w:t>");
        b.append("</w:r></w:p>");
        return b.toString();
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    static void write(OutputStream out, byte[] data) throws Exception {
        out.write(data);
        out.flush();
    }
}
