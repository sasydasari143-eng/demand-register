package com.example.demandregistersearch;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Pure quota and usage calculation helper for Firebase Firestore Spark (free tier)
 * daily limits and local phone cache storage metrics.
 */
final class FirestoreUsageTracker {
    static final long DAILY_READ_LIMIT = 50_000L;
    static final long DAILY_WRITE_LIMIT = 20_000L;
    static final long DAILY_DELETE_LIMIT = 20_000L;
    static final long STORAGE_LIMIT_BYTES = 1024L * 1024L * 1024L; // 1 GiB Spark free tier

    static final class DailyUsage {
        final String dayKey;
        final long reads;
        final long writes;
        final long deletes;
        final long searchReads;
        final long reportSyncReads;
        final long paymentSyncReads;
        final long paymentSyncWrites;
        final long uploadWrites;
        final long cachedRecords;
        final long cachedOnline;
        final long cachedOffline;
        final long cachedFileBytes;
        final long lastSyncEpochMs;

        DailyUsage(String dayKey, long reads, long writes, long deletes,
                long searchReads, long reportSyncReads, long paymentSyncReads,
                long paymentSyncWrites, long uploadWrites,
                long cachedRecords, long cachedOnline, long cachedOffline,
                long cachedFileBytes, long lastSyncEpochMs) {
            this.dayKey = dayKey == null ? "" : dayKey;
            this.reads = Math.max(0, reads);
            this.writes = Math.max(0, writes);
            this.deletes = Math.max(0, deletes);
            this.searchReads = Math.max(0, searchReads);
            this.reportSyncReads = Math.max(0, reportSyncReads);
            this.paymentSyncReads = Math.max(0, paymentSyncReads);
            this.paymentSyncWrites = Math.max(0, paymentSyncWrites);
            this.uploadWrites = Math.max(0, uploadWrites);
            this.cachedRecords = Math.max(0, cachedRecords);
            this.cachedOnline = Math.max(0, cachedOnline);
            this.cachedOffline = Math.max(0, cachedOffline);
            this.cachedFileBytes = Math.max(0, cachedFileBytes);
            this.lastSyncEpochMs = Math.max(0, lastSyncEpochMs);
        }

        long readsRemaining() { return Math.max(0L, DAILY_READ_LIMIT - reads); }
        long writesRemaining() { return Math.max(0L, DAILY_WRITE_LIMIT - writes); }
        long deletesRemaining() { return Math.max(0L, DAILY_DELETE_LIMIT - deletes); }

        int readPercent() { return percent(reads, DAILY_READ_LIMIT); }
        int writePercent() { return percent(writes, DAILY_WRITE_LIMIT); }
        int deletePercent() { return percent(deletes, DAILY_DELETE_LIMIT); }

        /** Conservative estimate: Firestore indexed documents typically take ~2.5x raw JSON line size. */
        long estimatedCloudStorageBytes() {
            return Math.min(STORAGE_LIMIT_BYTES, Math.round(cachedFileBytes * 2.5));
        }

        int storagePercent() { return percent(estimatedCloudStorageBytes(), STORAGE_LIMIT_BYTES); }
    }

    private FirestoreUsageTracker() {}

    /**
     * Firestore daily quotas reset at midnight Pacific time (America/Los_Angeles).
     */
    static String quotaDayKey(long epochMs) {
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
        fmt.setTimeZone(TimeZone.getTimeZone("America/Los_Angeles"));
        return fmt.format(new Date(epochMs));
    }

    static int percent(long used, long limit) {
        if (limit <= 0 || used <= 0) return 0;
        long pct = Math.round((used * 100.0) / limit);
        return (int) Math.max(0, Math.min(100, pct));
    }

    static String formatBytes(long bytes) {
        if (bytes <= 0) return "0 KB";
        if (bytes < 1024L * 1024L) {
            return String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0);
        }
        if (bytes < 1024L * 1024L * 1024L) {
            return String.format(Locale.ROOT, "%.2f MB", bytes / (1024.0 * 1024.0));
        }
        return String.format(Locale.ROOT, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0));
    }
}
