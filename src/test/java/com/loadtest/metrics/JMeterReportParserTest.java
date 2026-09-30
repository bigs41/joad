package com.loadtest.metrics;

import org.junit.jupiter.api.Test;
import java.io.File;
import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

public class JMeterReportParserTest {

    @Test
    public void testParseExportedHtmlReport() {
        File reportDir = new File("D:/Export/E-Commerce Load Test Suite_bundle/report/html-report");
        if (!reportDir.exists()) {
            return;
        }

        JMeterReportData data = JMeterReportParser.parseReportDirectoryOrFile(reportDir);
        assertNotNull(data, "Report data should not be null");
        assertFalse(data.getRows().isEmpty(), "Rows should not be empty");
        assertNotNull(data.getTotalRow(), "Total row should exist");

        // Verify Charts
        assertFalse(data.getResponseTimesOverTimeSeries().isEmpty(), "Response times over time series should not be empty");
        assertEquals(8, data.getResponseTimesOverTimeSeries().size(), "Should have 8 series for RT over time");

        assertFalse(data.getTotalTpsSeries().isEmpty(), "Total TPS series should not be empty");
        assertEquals(2, data.getTotalTpsSeries().size(), "Should have 2 total TPS series");

        assertFalse(data.getResponseTimePercentilesSeries().isEmpty(), "Percentiles series should not be empty");
        assertEquals(8, data.getResponseTimePercentilesSeries().size(), "Should have 8 percentiles series");

        assertFalse(data.getResponseTimeDistribution().isEmpty(), "Distribution should not be empty");
        assertEquals(4, data.getResponseTimeDistribution().size(), "Should have 4 distribution categories");
    }

    @Test
    public void testFromLiveCollectorCharts() {
        LiveMetricsCollector collector = new LiveMetricsCollector();
        collector.reset();

        long now = System.currentTimeMillis();
        collector.addSample(new SampleResultRecord(now, "Step 1", "GET", "http://test.com", "200", true, 120, 500, "OK", "Thread 1"));
        collector.addSample(new SampleResultRecord(now, "Step 2", "POST", "http://test.com", "200", true, 350, 800, "OK", "Thread 1"));
        collector.addSample(new SampleResultRecord(now + 1000, "Step 1", "GET", "http://test.com", "500", false, 1800, 200, "Fail", "Thread 2"));
        collector.addSample(new SampleResultRecord(now + 1000, "Step 2", "POST", "http://test.com", "200", true, 600, 600, "OK", "Thread 2"));

        JMeterReportData data = JMeterReportParser.fromLiveCollector(collector, new HashMap<>());
        assertNotNull(data);
        assertEquals(4, data.getTotalSamples());
        assertEquals(1, data.getTotalFail());

        assertFalse(data.getResponseTimesOverTimeSeries().isEmpty(), "Live RT over time should have series");
        assertFalse(data.getTotalTpsSeries().isEmpty(), "Live Total TPS should have series");
        assertFalse(data.getResponseTimePercentilesSeries().isEmpty(), "Live percentiles should have series");
        assertEquals(4, data.getResponseTimeDistribution().size(), "Live distribution should have 4 categories");
    }
}