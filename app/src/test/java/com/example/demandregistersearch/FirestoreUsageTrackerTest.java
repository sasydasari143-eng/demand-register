package com.example.demandregistersearch;

import org.junit.Test;

import static org.junit.Assert.*;

public class FirestoreUsageTrackerTest {

    @Test
    public void computesRemainingQuotasAndPercentagesForSparkFreeTier() {
        FirestoreUsageTracker.DailyUsage usage = new FirestoreUsageTracker.DailyUsage(
                "2026-12-30",
                12_500L, 4_000L, 500L,
                2_500L, 10_000L, 0L, 4_000L, 0L,
                4_200L, 2_100L, 2_100L,
                2L * 1024L * 1024L,
                1798632000000L
        );

        assertEquals(37_500L, usage.readsRemaining());
        assertEquals(16_000L, usage.writesRemaining());
        assertEquals(19_500L, usage.deletesRemaining());
        assertEquals(25, usage.readPercent());
        assertEquals(20, usage.writePercent());
        assertEquals(3, usage.deletePercent());
        assertEquals(5L * 1024L * 1024L, usage.estimatedCloudStorageBytes());
        assertEquals(0, usage.storagePercent());
    }

    @Test
    public void clampsOverLimitQuotasAndFormatsByteSizes() {
        FirestoreUsageTracker.DailyUsage over = new FirestoreUsageTracker.DailyUsage(
                "2026-12-30",
                75_000L, 25_000L, 25_000L,
                0L, 0L, 0L, 0L, 0L,
                0L, 0L, 0L, 0L, 0L
        );
        assertEquals(0L, over.readsRemaining());
        assertEquals(0L, over.writesRemaining());
        assertEquals(0L, over.deletesRemaining());
        assertEquals(100, over.readPercent());
        assertEquals(100, over.writePercent());
        assertEquals(100, over.deletePercent());

        assertEquals("0 KB", FirestoreUsageTracker.formatBytes(0));
        assertEquals("512.0 KB", FirestoreUsageTracker.formatBytes(512L * 1024L));
        assertEquals("2.50 MB", FirestoreUsageTracker.formatBytes((long) (2.5 * 1024 * 1024)));
        assertEquals("1.00 GB", FirestoreUsageTracker.formatBytes(FirestoreUsageTracker.STORAGE_LIMIT_BYTES));
    }

    @Test
    public void formatsQuotaDayInPacificTimeZone() {
        // 2026-12-30T07:30:00Z is 2026-12-29 23:30 PST (America/Los_Angeles)
        long beforeMidnightPt = 1798615800000L;
        // 2026-12-30T08:30:00Z is 2026-12-30 00:30 PST
        long afterMidnightPt = 1798619400000L;
        assertEquals("2026-12-29", FirestoreUsageTracker.quotaDayKey(beforeMidnightPt));
        assertEquals("2026-12-30", FirestoreUsageTracker.quotaDayKey(afterMidnightPt));
    }
}
