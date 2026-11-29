package com.example.demandregistersearch;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigInteger;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class ReleaseUpdates extends JobService {
    private static final String REPOSITORY = "sasydasari143-eng/demand-register";
    private static final String CHANNEL = "release_updates";
    private static final int UPDATE_JOB = 7100;
    private static final int UPDATE_NOTIFICATION = 7101;
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private JobParameters activeJob;

    interface Result {
        void accept(Release release, boolean failed);
    }

    static final class Release {
        final String tag;
        final String page;

        Release(String tag, String page) {
            this.tag = tag;
            this.page = page;
        }
    }

    static void schedule(Context context) {
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        if (scheduler.getPendingJob(UPDATE_JOB) != null) return;
        scheduler.schedule(new JobInfo.Builder(UPDATE_JOB, new ComponentName(context, ReleaseUpdates.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(TimeUnit.HOURS.toMillis(6))
                .setPersisted(true)
                .build());
    }

    static void check(Context context, Result result) {
        Context app = context.getApplicationContext();
        EXECUTOR.execute(() -> {
            Release release = null;
            boolean failed = false;
            try {
                release = latestUpdate(app);
            } catch (Exception e) {
                failed = true;
            }
            Release found = release;
            boolean unavailable = failed;
            new Handler(Looper.getMainLooper()).post(() -> result.accept(found, unavailable));
        });
    }

    @Override public boolean onStartJob(JobParameters params) {
        activeJob = params;
        check(this, (release, failed) -> {
            if (activeJob != params) return;
            activeJob = null;
            if (!failed) publishNotification(release);
            jobFinished(params, failed);
        });
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) {
        if (activeJob == params) activeJob = null;
        return true;
    }

    static String installedVersion(Context context) {
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Release latestUpdate(Context context) throws Exception {
        URL endpoint = new URL("https://api.github.com/repos/" + REPOSITORY + "/releases/latest");
        HttpURLConnection connection = (HttpURLConnection) endpoint.openConnection();
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(8000);
        connection.setRequestProperty("Accept", "application/vnd.github+json");
        connection.setRequestProperty("User-Agent", "Demand-Register-Android");
        try {
            int status = connection.getResponseCode();
            if (status == HttpURLConnection.HTTP_NOT_FOUND) return null;
            if (status != HttpURLConnection.HTTP_OK) throw new IOException("GitHub returned " + status);
            StringBuilder body = new StringBuilder();
            try (BufferedReader input = new BufferedReader(new InputStreamReader(
                    connection.getInputStream(), StandardCharsets.UTF_8))) {
                char[] buffer = new char[4096];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    body.append(buffer, 0, count);
                    if (body.length() > 1024 * 1024) throw new IOException("Release response is too large");
                }
            }
            String tag = new JSONObject(body.toString()).getString("tag_name");
            if (compareVersions(tag, installedVersion(context)) <= 0) return null;
            return new Release(tag, "https://github.com/" + REPOSITORY + "/releases/tag/" + Uri.encode(tag));
        } finally {
            connection.disconnect();
        }
    }

    static int compareVersions(String first, String second) {
        String[] left = versionParts(first);
        String[] right = versionParts(second);
        for (int i = 0; i < Math.max(left.length, right.length); i++) {
            BigInteger a = i < left.length ? new BigInteger(left[i]) : BigInteger.ZERO;
            BigInteger b = i < right.length ? new BigInteger(right[i]) : BigInteger.ZERO;
            int comparison = a.compareTo(b);
            if (comparison != 0) return comparison;
        }
        return 0;
    }

    private static String[] versionParts(String version) {
        if (!version.matches("[vV]?[0-9]+(?:\\.[0-9]+)*")) {
            throw new IllegalArgumentException("Unrecognized release version");
        }
        return version.replaceFirst("^[vV]", "").split("\\.");
    }

    private void publishNotification(Release release) {
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (release == null) {
            manager.cancel(UPDATE_NOTIFICATION);
            return;
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        if (!manager.areNotificationsEnabled()) return;
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(new NotificationChannel(
                    CHANNEL, "App updates", NotificationManager.IMPORTANCE_DEFAULT));
            if (manager.getNotificationChannel(CHANNEL).getImportance() == NotificationManager.IMPORTANCE_NONE) return;
        }
        SharedPreferences preferences = getSharedPreferences(CHANNEL, MODE_PRIVATE);
        if (release.tag.equals(preferences.getString("notified_tag", ""))) return;

        Intent open = new Intent(Intent.ACTION_VIEW, Uri.parse(release.page));
        PendingIntent target = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        manager.notify(UPDATE_NOTIFICATION, builder
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("You have an update")
                .setContentText("Demand Register " + release.tag + " is available on GitHub.")
                .setContentIntent(target)
                .setAutoCancel(true)
                .build());
        preferences.edit().putString("notified_tag", release.tag).apply();
    }
}
