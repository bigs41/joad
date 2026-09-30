package com.loadtest.metrics;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class SampleResultRecordTest {

    @Test
    public void testDownloadSpeedCalculation() {
        // 102400 bytes in 1000 ms = 102.40 KB/s
        SampleResultRecord record1 = new SampleResultRecord(
                System.currentTimeMillis(), "Login", "POST", "http://example.com/login",
                "200", true, 1000, 102400, "OK", "Thread 1"
        );
        assertEquals(102400.0, record1.getDownloadSpeedBps(), 0.01);
        assertEquals("100.00 KB/s", record1.getFormattedDownloadSpeed());

        // 1048576 bytes in 500 ms = 2 MB/s
        SampleResultRecord record2 = new SampleResultRecord(
                System.currentTimeMillis(), "Download", "GET", "http://example.com/file",
                "200", true, 500, 1048576, "OK", "Thread 1"
        );
        assertEquals(2097152.0, record2.getDownloadSpeedBps(), 0.01);
        assertEquals("2.00 MB/s", record2.getFormattedDownloadSpeed());

        // Zero response time or bytes
        SampleResultRecord record3 = new SampleResultRecord(
                System.currentTimeMillis(), "Ping", "GET", "http://example.com/ping",
                "200", true, 0, 0, "OK", "Thread 1"
        );
        assertEquals(0.0, record3.getDownloadSpeedBps(), 0.01);
        assertEquals("0.00 KB/s", record3.getFormattedDownloadSpeed());
    }

    @Test
    public void testResTimeStatusPassFail() {
        SampleResultRecord passRecord = new SampleResultRecord(
                System.currentTimeMillis(), "Fast", "GET", "http://example.com/fast",
                "200", true, 2500, 1024, "OK", "Thread 1"
        );
        assertEquals("PASS", passRecord.getResTimeStatus());
        assertTrue(passRecord.isSuccess());

        SampleResultRecord failRecord = new SampleResultRecord(
                System.currentTimeMillis(), "Slow", "GET", "http://example.com/slow",
                "200", true, 3500, 1024, "OK", "Thread 1"
        );
        assertEquals("FAIL (> 3000ms)", failRecord.getResTimeStatus());
        assertTrue(failRecord.isSuccess()); // HTTP 200 is still pass / success
    }
}
