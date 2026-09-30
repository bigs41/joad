package com.loadtest.util;

import com.loadtest.metrics.JMeterReportData;
import com.loadtest.metrics.JMeterSummaryRow;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;

public class ReportExporterTest {

    @Test
    public void testExportPdfAndHtmlZip(@TempDir Path tempDir) throws IOException {
        JMeterReportData data = new JMeterReportData();
        data.setReportTitle("E-Commerce Load Test Suite");
        data.setReportSource("JMeter HTML Report");
        data.setApdexScore(0.95);
        data.setApdexRating("EXCELLENT");

        List<JMeterSummaryRow> rows = new ArrayList<>();
        rows.add(new JMeterSummaryRow("GET /api/bootstrap", 500, 0, 0.0, 120.5, 45, 320, 110.0, 180.0, 220.0, 290.0, 25.0, 150.0, 30.0, false));
        rows.add(new JMeterSummaryRow("POST /api/login", 500, 5, 1.0, 250.0, 90, 850, 230.0, 380.0, 450.0, 720.0, 24.8, 180.0, 45.0, false));
        JMeterSummaryRow totalRow = new JMeterSummaryRow("Total", 1000, 5, 0.5, 185.25, 45, 850, 170.0, 280.0, 335.0, 505.0, 49.8, 330.0, 75.0, true);
        rows.add(totalRow);
        data.setTotalRow(totalRow);

        // Create a dummy chart image
        BufferedImage img = new BufferedImage(400, 200, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.DARK_GRAY);
        g.fillRect(0, 0, 400, 200);
        g.setColor(Color.ORANGE);
        g.drawString("Sample Response Time Chart", 20, 30);
        g.dispose();

        // 1. Test PDF Export
        File pdfFile = tempDir.resolve("test_report.pdf").toFile();
        PdfReportExporter.exportToPdf(pdfFile, data, rows, img);

        assertTrue(pdfFile.exists(), "PDF file must exist");
        assertTrue(pdfFile.length() > 1000, "PDF file must have content (> 1KB)");

        // 2. Test HTML ZIP Export (Standalone generated)
        File zipFile = tempDir.resolve("test_report.zip").toFile();
        HtmlReportZipExporter.exportToZip(zipFile, data, rows, null);

        assertTrue(zipFile.exists(), "ZIP file must exist");
        assertTrue(zipFile.length() > 500, "ZIP file must have content (> 500B)");

        try (ZipFile zf = new ZipFile(zipFile)) {
            assertNotNull(zf.getEntry("index.html"), "ZIP must contain index.html");
            assertNotNull(zf.getEntry("README.txt"), "ZIP must contain README.txt");
        }
    }
}
