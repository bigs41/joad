package com.loadtest.util;

import com.loadtest.metrics.JMeterDistributionItem;
import com.loadtest.metrics.JMeterReportData;
import com.loadtest.metrics.JMeterSummaryRow;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Utility for exporting JMeter HTML Dashboard and Summary Reports to a standalone ZIP archive.
 */
public class HtmlReportZipExporter {

    /**
     * Exports either the existing JMeter HTML Dashboard directory (if present)
     * or a newly generated self-contained HTML report bundle to the target ZIP file.
     */
    public static void exportToZip(
            File targetZipFile,
            JMeterReportData reportData,
            List<JMeterSummaryRow> summaryRows,
            File fallbackReportDir) throws IOException {

        if (targetZipFile == null) {
            throw new IllegalArgumentException("Target ZIP file cannot be null");
        }

        // Determine if we have an existing JMeter HTML report directory
        File sourceDir = null;
        if (reportData != null && reportData.getHtmlReportFile() != null) {
            File parent = reportData.getHtmlReportFile().getParentFile();
            if (parent != null && parent.isDirectory() && new File(parent, "index.html").exists()) {
                sourceDir = parent;
            }
        }

        if (sourceDir == null && fallbackReportDir != null && fallbackReportDir.isDirectory() && new File(fallbackReportDir, "index.html").exists()) {
            sourceDir = fallbackReportDir;
        }

        if (sourceDir != null && sourceDir.exists()) {
            // Zip existing full JMeter dashboard directory
            zipDirectory(sourceDir, targetZipFile);
        } else {
            // Generate a self-contained HTML report package and zip it
            generateAndZipStandaloneReport(targetZipFile, reportData, summaryRows);
        }
    }

    /**
     * Recursively zips an existing directory into the target zip file.
     */
    public static void zipDirectory(File sourceDir, File zipFile) throws IOException {
        Path sourcePath = sourceDir.toPath();
        try (FileOutputStream fos = new FileOutputStream(zipFile);
             ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(fos))) {

            Files.walk(sourcePath)
                    .filter(path -> !Files.isDirectory(path))
                    .forEach(path -> {
                        String relative = sourcePath.relativize(path).toString().replace('\\', '/');
                        ZipEntry entry = new ZipEntry(relative);
                        try {
                            zos.putNextEntry(entry);
                            Files.copy(path, zos);
                            zos.closeEntry();
                        } catch (IOException e) {
                            throw new UncheckedIOException(e);
                        }
                    });
        }
    }

    /**
     * Generates a self-contained modern HTML report (index.html, styles, statistics.json)
     * directly into a ZIP archive.
     */
    private static void generateAndZipStandaloneReport(
            File zipFile,
            JMeterReportData reportData,
            List<JMeterSummaryRow> summaryRows) throws IOException {

        String timestamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());
        String htmlContent = buildStandaloneHtml(reportData, summaryRows, timestamp);

        try (FileOutputStream fos = new FileOutputStream(zipFile);
             ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(fos))) {

            // 1. Write index.html
            ZipEntry htmlEntry = new ZipEntry("index.html");
            zos.putNextEntry(htmlEntry);
            zos.write(htmlContent.getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();

            // 2. Write statistics.json if available
            if (reportData != null && reportData.getHtmlReportFile() != null) {
                File statFile = new File(reportData.getHtmlReportFile().getParentFile(), "statistics.json");
                if (statFile.exists()) {
                    ZipEntry jsonEntry = new ZipEntry("statistics.json");
                    zos.putNextEntry(jsonEntry);
                    Files.copy(statFile.toPath(), zos);
                    zos.closeEntry();
                }
            }

            // 3. Write README.txt
            ZipEntry readmeEntry = new ZipEntry("README.txt");
            zos.putNextEntry(readmeEntry);
            String readme = "EchoLoad Performance Test Report\n" +
                    "Generated: " + timestamp + "\n" +
                    "Open index.html in any modern web browser to view the report.\n";
            zos.write(readme.getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
    }

    /**
     * Builds a modern, dark-themed standalone HTML report page.
     */
    private static String buildStandaloneHtml(
            JMeterReportData reportData,
            List<JMeterSummaryRow> summaryRows,
            String timestamp) {

        StringBuilder sb = new StringBuilder();
        sb.append("<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n");
        sb.append("<meta charset=\"UTF-8\">\n");
        sb.append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n");
        sb.append("<title>EchoLoad - Performance Test Report</title>\n");
        sb.append("<style>\n");
        sb.append("  :root { --bg: #0b0f19; --card-bg: #151b2b; --border: #232c43; --text: #e2e8f0; --text-dim: #94a3b8; --accent: #38bdf8; --success: #10b981; --warn: #f59e0b; --danger: #ef4444; }\n");
        sb.append("  body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; background: var(--bg); color: var(--text); margin: 0; padding: 24px; }\n");
        sb.append("  .container { max-width: 1300px; margin: 0 auto; }\n");
        sb.append("  .header { display: flex; justify-content: space-between; align-items: center; border-bottom: 1px solid var(--border); padding-bottom: 16px; margin-bottom: 24px; }\n");
        sb.append("  .header h1 { margin: 0; font-size: 24px; color: var(--accent); }\n");
        sb.append("  .header .meta { font-size: 13px; color: var(--text-dim); }\n");
        sb.append("  .kpi-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(200px, 1fr)); gap: 16px; margin-bottom: 24px; }\n");
        sb.append("  .kpi-card { background: var(--card-bg); border: 1px solid var(--border); border-radius: 8px; padding: 16px; }\n");
        sb.append("  .kpi-title { font-size: 12px; color: var(--text-dim); text-transform: uppercase; margin-bottom: 6px; font-weight: bold; }\n");
        sb.append("  .kpi-val { font-size: 24px; font-weight: bold; color: var(--text); }\n");
        sb.append("  .card { background: var(--card-bg); border: 1px solid var(--border); border-radius: 8px; padding: 20px; margin-bottom: 24px; }\n");
        sb.append("  .card-title { font-size: 16px; font-weight: bold; color: var(--accent); margin-bottom: 16px; }\n");
        sb.append("  table { width: 100%; border-collapse: collapse; font-size: 12px; }\n");
        sb.append("  th, td { padding: 10px 12px; text-align: left; border-bottom: 1px solid var(--border); }\n");
        sb.append("  th { background: #1a2236; color: var(--text-dim); font-weight: 600; text-transform: uppercase; font-size: 11px; }\n");
        sb.append("  tr:hover { background: rgba(56, 189, 248, 0.04); }\n");
        sb.append("  tr.total-row { font-weight: bold; background: #172138; border-top: 2px solid var(--accent); }\n");
        sb.append("  .badge { display: inline-block; padding: 3px 8px; border-radius: 4px; font-size: 11px; font-weight: bold; }\n");
        sb.append("  .badge-success { background: rgba(16, 185, 129, 0.15); color: var(--success); border: 1px solid var(--success); }\n");
        sb.append("  .badge-error { background: rgba(239, 68, 68, 0.15); color: var(--danger); border: 1px solid var(--danger); }\n");
        sb.append("  .footer { text-align: center; color: var(--text-dim); font-size: 12px; margin-top: 40px; }\n");
        sb.append("</style>\n</head>\n<body>\n<div class=\"container\">\n");

        // Header
        sb.append("<div class=\"header\">\n");
        sb.append("  <div>\n    <h1>⚡ EchoLoad - Performance Summary Report</h1>\n");
        sb.append("    <div class=\"meta\">Report Generated: ").append(timestamp).append(" | Source: ")
                .append(reportData != null ? reportData.getReportSource() : "JMeter Load Test").append("</div>\n  </div>\n");
        sb.append("</div>\n");

        // KPIs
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

        sb.append("<div class=\"kpi-grid\">\n");
        sb.append("  <div class=\"kpi-card\"><div class=\"kpi-title\">Total Requests</div><div class=\"kpi-val\">")
                .append(String.format("%,d", totalSamples)).append("</div></div>\n");
        sb.append("  <div class=\"kpi-card\"><div class=\"kpi-title\">Error Rate</div><div class=\"kpi-val\" style=\"color: ")
                .append(errorPct > 0 ? "var(--danger)" : "var(--success)").append(";\">")
                .append(String.format("%.2f%%", errorPct)).append("</div></div>\n");
        sb.append("  <div class=\"kpi-card\"><div class=\"kpi-title\">Avg Response Time</div><div class=\"kpi-val\">")
                .append(String.format("%.1f ms", avgTime)).append("</div></div>\n");
        sb.append("  <div class=\"kpi-card\"><div class=\"kpi-title\">Max Response Time</div><div class=\"kpi-val\">")
                .append(String.format("%.0f ms", (double) maxTime)).append("</div></div>\n");
        sb.append("  <div class=\"kpi-card\"><div class=\"kpi-title\">Throughput (TPS)</div><div class=\"kpi-val\" style=\"color: var(--accent);\">")
                .append(String.format("%.2f/s", throughput)).append("</div></div>\n");

        if (reportData != null && reportData.getApdexScore() > 0) {
            sb.append("  <div class=\"kpi-card\"><div class=\"kpi-title\">Apdex Score</div><div class=\"kpi-val\" style=\"color: var(--warn);\">")
                    .append(String.format("%.3f (%s)", reportData.getApdexScore(), reportData.getApdexRating())).append("</div></div>\n");
        }
        sb.append("</div>\n");

        // Table
        sb.append("<div class=\"card\">\n");
        sb.append("  <div class=\"card-title\">📊 Detailed Statistics Table</div>\n");
        sb.append("  <table>\n    <thead>\n      <tr>\n");
        sb.append("        <th>Requests / Step</th><th># Samples</th><th>Fail</th><th>Error %</th>\n");
        sb.append("        <th>Average</th><th>Min</th><th>Max</th><th>Median</th><th>90th pct</th><th>95th pct</th><th>99th pct</th>\n");
        sb.append("        <th>Throughput</th><th>Network (Recv)</th>\n      </tr>\n    </thead>\n    <tbody>\n");

        if (summaryRows != null) {
            for (JMeterSummaryRow r : summaryRows) {
                boolean isTotal = "Total".equalsIgnoreCase(r.getLabel());
                sb.append("      <tr class=\"").append(isTotal ? "total-row" : "").append("\">\n");
                sb.append("        <td>").append(r.getLabel()).append("</td>\n");
                sb.append("        <td>").append(String.format("%,d", r.getSamples())).append("</td>\n");
                sb.append("        <td>").append(String.format("%,d", r.getFail())).append("</td>\n");
                sb.append("        <td><span class=\"badge ").append(r.getErrorPct() > 0 ? "badge-error" : "badge-success").append("\">")
                        .append(String.format("%.2f%%", r.getErrorPct())).append("</span></td>\n");
                sb.append("        <td>").append(String.format("%.1f ms", r.getAverage())).append("</td>\n");
                sb.append("        <td>").append(String.format("%,d ms", r.getMin())).append("</td>\n");
                sb.append("        <td>").append(String.format("%,d ms", r.getMax())).append("</td>\n");
                sb.append("        <td>").append(String.format("%.1f ms", r.getMedian())).append("</td>\n");
                sb.append("        <td>").append(String.format("%.1f ms", r.getP90())).append("</td>\n");
                sb.append("        <td>").append(String.format("%.1f ms", r.getP95())).append("</td>\n");
                sb.append("        <td>").append(String.format("%.1f ms", r.getP99())).append("</td>\n");
                sb.append("        <td>").append(String.format("%.2f req/s", r.getThroughput())).append("</td>\n");
                sb.append("        <td>").append(String.format("%.2f KB/s", r.getReceivedKBps())).append("</td>\n");
                sb.append("      </tr>\n");
            }
        }

        sb.append("    </tbody>\n  </table>\n</div>\n");

        // Footer
        sb.append("<div class=\"footer\">Generated automatically by EchoLoad JMeter Load Tester • Standalone Portable HTML Bundle</div>\n");
        sb.append("</div>\n</body>\n</html>\n");

        return sb.toString();
    }
}
