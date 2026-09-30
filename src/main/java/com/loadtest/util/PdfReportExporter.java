package com.loadtest.util;

import com.loadtest.metrics.JMeterReportData;
import com.loadtest.metrics.JMeterSummaryRow;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

/**
 * Utility for exporting JMeter summary reports and charts into professional PDF documents.
 */
public class PdfReportExporter {

    private static final Color COLOR_PRIMARY = new Color(2, 132, 199); // #0284c7 (Light Blue)
    private static final Color COLOR_HEADER_BG = new Color(15, 23, 42); // #0f172a (Dark Slate)
    private static final Color COLOR_CARD_BG = new Color(241, 245, 249); // #f1f5f9
    private static final Color COLOR_CARD_BORDER = new Color(203, 213, 225); // #cbd5e1
    private static final Color COLOR_TEXT_MAIN = new Color(15, 23, 42);
    private static final Color COLOR_TEXT_MUTED = new Color(100, 116, 139);
    private static final Color COLOR_SUCCESS = new Color(16, 185, 129);
    private static final Color COLOR_DANGER = new Color(239, 68, 68);
    private static final Color COLOR_TH_BG = new Color(30, 41, 59);
    private static final Color COLOR_ROW_ALT = new Color(248, 250, 252);
    private static final Color COLOR_TOTAL_BG = new Color(224, 242, 254);

    /**
     * Exports the summary report and chart snapshot to a multi-page PDF document (A4 Landscape).
     */
    public static void exportToPdf(
            File targetPdfFile,
            JMeterReportData reportData,
            List<JMeterSummaryRow> summaryRows,
            BufferedImage chartImage) throws IOException {

        if (targetPdfFile == null) {
            throw new IllegalArgumentException("Target PDF file cannot be null");
        }

        try (PDDocument document = new PDDocument()) {
            PDRectangle landscapeA4 = new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth()); // 842 x 595
            String timestamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());

            // ---------------- PAGE 1: Executive KPI & Chart Overview ----------------
            PDPage page1 = new PDPage(landscapeA4);
            document.addPage(page1);

            try (PDPageContentStream cs = new PDPageContentStream(document, page1)) {
                float pageWidth = landscapeA4.getWidth();
                float pageHeight = landscapeA4.getHeight();

                // 1. Top Header Banner
                cs.setNonStrokingColor(COLOR_HEADER_BG);
                cs.addRect(0, pageHeight - 65, pageWidth, 65);
                cs.fill();

                // Header Title
                cs.beginText();
                cs.setFont(PDType1Font.HELVETICA_BOLD, 18);
                cs.setNonStrokingColor(Color.WHITE);
                cs.newLineAtOffset(25, pageHeight - 32);
                cs.showText("EchoLoad - Apache JMeter Performance & Summary Report");
                cs.endText();

                // Subtitle
                cs.beginText();
                cs.setFont(PDType1Font.HELVETICA, 10);
                cs.setNonStrokingColor(new Color(148, 163, 184));
                cs.newLineAtOffset(25, pageHeight - 50);
                String source = reportData != null ? reportData.getReportSource() : "JMeter Load Test";
                cs.showText("Generated: " + timestamp + "   |   Source: " + source);
                cs.endText();

                // 2. Executive KPI Summary Cards
                long totalSamples = 0;
                long totalErrors = 0;
                double errorPct = 0.0;
                double avgTime = 0.0;
                double maxTime = 0.0;
                double throughput = 0.0;

                if (reportData != null && reportData.getTotalRow() != null) {
                    JMeterSummaryRow t = reportData.getTotalRow();
                    totalSamples = t.getSamples();
                    totalErrors = t.getFail();
                    errorPct = t.getErrorPct();
                    avgTime = t.getAverage();
                    maxTime = t.getMax();
                    throughput = t.getThroughput();
                } else if (summaryRows != null && !summaryRows.isEmpty()) {
                    for (JMeterSummaryRow r : summaryRows) {
                        if ("Total".equalsIgnoreCase(r.getLabel())) {
                            totalSamples = r.getSamples();
                            totalErrors = r.getFail();
                            errorPct = r.getErrorPct();
                            avgTime = r.getAverage();
                            maxTime = r.getMax();
                            throughput = r.getThroughput();
                            break;
                        }
                    }
                }

                float cardY = pageHeight - 130;
                float cardW = (pageWidth - 50 - (5 * 10)) / 6; // 6 KPI Cards
                float cardH = 50;

                drawKpiCard(cs, 25 + 0 * (cardW + 10), cardY, cardW, cardH, "TOTAL REQUESTS", String.format("%,d", totalSamples), COLOR_PRIMARY);
                drawKpiCard(cs, 25 + 1 * (cardW + 10), cardY, cardW, cardH, "FAILED REQUESTS", String.format("%,d", totalErrors), totalErrors > 0 ? COLOR_DANGER : COLOR_SUCCESS);
                drawKpiCard(cs, 25 + 2 * (cardW + 10), cardY, cardW, cardH, "ERROR RATE", String.format("%.2f%%", errorPct), errorPct > 0 ? COLOR_DANGER : COLOR_SUCCESS);
                drawKpiCard(cs, 25 + 3 * (cardW + 10), cardY, cardW, cardH, "AVG RESPONSE TIME", String.format("%.1f ms", avgTime), COLOR_TEXT_MAIN);
                drawKpiCard(cs, 25 + 4 * (cardW + 10), cardY, cardW, cardH, "MAX RESPONSE TIME", String.format("%.0f ms", (double) maxTime), COLOR_TEXT_MAIN);
                drawKpiCard(cs, 25 + 5 * (cardW + 10), cardY, cardW, cardH, "THROUGHPUT (TPS)", String.format("%.2f/s", throughput), COLOR_PRIMARY);

                // 3. Performance Chart Snapshot
                float chartY = 45;
                float chartH = cardY - 55 - chartY; // ~345pt
                float chartW = pageWidth - 50;

                if (chartImage != null) {
                    PDImageXObject pdImage = LosslessFactory.createFromImage(document, chartImage);
                    cs.drawImage(pdImage, 25, chartY, chartW, chartH);

                    // Border around chart
                    cs.setStrokingColor(COLOR_CARD_BORDER);
                    cs.setLineWidth(1);
                    cs.addRect(25, chartY, chartW, chartH);
                    cs.stroke();

                    // Chart Caption
                    cs.beginText();
                    cs.setFont(PDType1Font.HELVETICA_OBLIQUE, 9);
                    cs.setNonStrokingColor(COLOR_TEXT_MUTED);
                    cs.newLineAtOffset(25, chartY - 14);
                    cs.showText("Figure 1: Performance Analytics Chart Snapshot (Response Times Over Time / Throughput)");
                    cs.endText();
                } else {
                    // Placeholder if no chart snapshot
                    cs.setNonStrokingColor(COLOR_CARD_BG);
                    cs.addRect(25, chartY, chartW, chartH);
                    cs.fill();
                    cs.beginText();
                    cs.setFont(PDType1Font.HELVETICA_BOLD, 14);
                    cs.setNonStrokingColor(COLOR_TEXT_MUTED);
                    cs.newLineAtOffset(pageWidth / 2 - 100, chartY + chartH / 2);
                    cs.showText("No Chart Image Rendered");
                    cs.endText();
                }

                // Page 1 Footer
                drawFooter(cs, pageWidth, 1, 2, timestamp);
            }

            // ---------------- PAGE 2: Detailed Statistics Table ----------------
            if (summaryRows != null && !summaryRows.isEmpty()) {
                PDPage page2 = new PDPage(landscapeA4);
                document.addPage(page2);

                try (PDPageContentStream cs = new PDPageContentStream(document, page2)) {
                    float pageWidth = landscapeA4.getWidth();
                    float pageHeight = landscapeA4.getHeight();

                    // Section Title
                    cs.beginText();
                    cs.setFont(PDType1Font.HELVETICA_BOLD, 14);
                    cs.setNonStrokingColor(COLOR_HEADER_BG);
                    cs.newLineAtOffset(25, pageHeight - 35);
                    cs.showText("Detailed Request Execution & Response Time Statistics");
                    cs.endText();

                    // Table Layout
                    float tableTop = pageHeight - 50;
                    float tableLeft = 25;
                    float tableWidth = pageWidth - 50;
                    float rowHeight = 20;

                    // Columns: 12 columns
                    float[] colWidths = {
                            190, // Label
                            50,  // Samples
                            40,  // Fail
                            48,  // Error %
                            52,  // Avg (ms)
                            44,  // Min
                            44,  // Max
                            48,  // Median
                            48,  // 90th
                            48,  // 95th
                            50,  // 99th
                            tableWidth - (190 + 50 + 40 + 48 + 52 + 44 + 44 + 48 + 48 + 48 + 50) // Throughput TPS
                    };

                    String[] headers = {
                            "Requests / Step", "# Samples", "Fail", "Error %",
                            "Average", "Min", "Max", "Median", "90th pct", "95th pct", "99th pct", "Throughput"
                    };

                    // Draw Table Header
                    cs.setNonStrokingColor(COLOR_TH_BG);
                    cs.addRect(tableLeft, tableTop - rowHeight, tableWidth, rowHeight);
                    cs.fill();

                    float curX = tableLeft;
                    for (int i = 0; i < headers.length; i++) {
                        cs.beginText();
                        cs.setFont(PDType1Font.HELVETICA_BOLD, 8.5f);
                        cs.setNonStrokingColor(Color.WHITE);
                        cs.newLineAtOffset(curX + 4, tableTop - rowHeight + 6);
                        cs.showText(headers[i]);
                        cs.endText();
                        curX += colWidths[i];
                    }

                    // Draw Table Rows
                    float curY = tableTop - rowHeight;
                    boolean alt = false;

                    for (JMeterSummaryRow r : summaryRows) {
                        curY -= rowHeight;
                        if (curY < 40) {
                            // Max rows reached for page 2
                            break;
                        }

                        boolean isTotal = "Total".equalsIgnoreCase(r.getLabel());

                        // Row background
                        if (isTotal) {
                            cs.setNonStrokingColor(COLOR_TOTAL_BG);
                        } else if (alt) {
                            cs.setNonStrokingColor(COLOR_ROW_ALT);
                        } else {
                            cs.setNonStrokingColor(Color.WHITE);
                        }
                        cs.addRect(tableLeft, curY, tableWidth, rowHeight);
                        cs.fill();

                        // Row border
                        cs.setStrokingColor(COLOR_CARD_BORDER);
                        cs.setLineWidth(0.5f);
                        cs.addRect(tableLeft, curY, tableWidth, rowHeight);
                        cs.stroke();

                        // Row text
                        String[] vals = {
                                sanitize(r.getLabel(), 38),
                                String.format("%,d", r.getSamples()),
                                String.format("%,d", r.getFail()),
                                String.format("%.2f%%", r.getErrorPct()),
                                String.format("%.1f ms", r.getAverage()),
                                String.format("%,d ms", r.getMin()),
                                String.format("%,d ms", r.getMax()),
                                String.format("%.1f ms", r.getMedian()),
                                String.format("%.1f ms", r.getP90()),
                                String.format("%.1f ms", r.getP95()),
                                String.format("%.1f ms", r.getP99()),
                                String.format("%.2f/s", r.getThroughput())
                        };

                        curX = tableLeft;
                        for (int i = 0; i < vals.length; i++) {
                            cs.beginText();
                            cs.setFont(isTotal ? PDType1Font.HELVETICA_BOLD : PDType1Font.HELVETICA, 8.0f);
                            if (i == 3 && r.getErrorPct() > 0) {
                                cs.setNonStrokingColor(COLOR_DANGER);
                            } else if (isTotal) {
                                cs.setNonStrokingColor(COLOR_HEADER_BG);
                            } else {
                                cs.setNonStrokingColor(COLOR_TEXT_MAIN);
                            }
                            cs.newLineAtOffset(curX + 4, curY + 6);
                            cs.showText(vals[i]);
                            cs.endText();
                            curX += colWidths[i];
                        }

                        alt = !alt;
                    }

                    // Page 2 Footer
                    drawFooter(cs, pageWidth, 2, 2, timestamp);
                }
            }

            document.save(targetPdfFile);
        }
    }

    private static void drawKpiCard(
            PDPageContentStream cs,
            float x, float y, float w, float h,
            String label, String value, Color valueColor) throws IOException {

        // Card background
        cs.setNonStrokingColor(COLOR_CARD_BG);
        cs.addRect(x, y, w, h);
        cs.fill();

        // Card border
        cs.setStrokingColor(COLOR_CARD_BORDER);
        cs.setLineWidth(1);
        cs.addRect(x, y, w, h);
        cs.stroke();

        // Title
        cs.beginText();
        cs.setFont(PDType1Font.HELVETICA_BOLD, 7.5f);
        cs.setNonStrokingColor(COLOR_TEXT_MUTED);
        cs.newLineAtOffset(x + 8, y + h - 14);
        cs.showText(label);
        cs.endText();

        // Value
        cs.beginText();
        cs.setFont(PDType1Font.HELVETICA_BOLD, 13);
        cs.setNonStrokingColor(valueColor);
        cs.newLineAtOffset(x + 8, y + 10);
        cs.showText(value);
        cs.endText();
    }

    private static void drawFooter(
            PDPageContentStream cs,
            float pageWidth,
            int pageNum,
            int totalPages,
            String timestamp) throws IOException {

        cs.setStrokingColor(COLOR_CARD_BORDER);
        cs.setLineWidth(0.5f);
        cs.moveTo(25, 25);
        cs.lineTo(pageWidth - 25, 25);
        cs.stroke();

        cs.beginText();
        cs.setFont(PDType1Font.HELVETICA, 8);
        cs.setNonStrokingColor(COLOR_TEXT_MUTED);
        cs.newLineAtOffset(25, 12);
        cs.showText("Generated by EchoLoad JMeter Load Tester   |   Report Date: " + timestamp);
        cs.endText();

        String pageStr = "Page " + pageNum + " of " + totalPages;
        cs.beginText();
        cs.setFont(PDType1Font.HELVETICA_BOLD, 8);
        cs.setNonStrokingColor(COLOR_TEXT_MUTED);
        cs.newLineAtOffset(pageWidth - 75, 12);
        cs.showText(pageStr);
        cs.endText();
    }

    private static String sanitize(String text, int maxLen) {
        if (text == null) return "";
        // Replace unsupported characters for standard Type 1 fonts
        String clean = text.replaceAll("[^\\x20-\\x7E]", "?").trim();
        if (clean.length() > maxLen) {
            return clean.substring(0, maxLen - 3) + "...";
        }
        return clean;
    }
}
