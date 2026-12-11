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

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigInteger;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class ReleaseUpdates extends JobService {
    private static final String REPOSITORY = "sasydasari143-eng/demand-register";
    static final String LAST_CHECK = "last_check";
    static final String OPEN_UPDATE = "com.example.demandregistersearch.OPEN_UPDATE";
    private static final long CHECK_INTERVAL = TimeUnit.DAYS.toMillis(1);
    private static final Pattern APK_VERSION = Pattern.compile(
            "DemandRegister[-_](?:v)?([0-9]+(?:\\.[0-9]+)*)\\.apk", Pattern.CASE_INSENSITIVE);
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
        final String downloadUrl;

        Release(String tag, String downloadUrl) {
            this.tag = tag;
            this.downloadUrl = downloadUrl;
        }
    }

    static void schedule(Context context) {
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        JobInfo pending = scheduler.getPendingJob(UPDATE_JOB);
        if (pending != null && pending.getIntervalMillis() == CHECK_INTERVAL) return;
        scheduler.schedule(new JobInfo.Builder(UPDATE_JOB, new ComponentName(context, ReleaseUpdates.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(CHECK_INTERVAL)
                .setPersisted(true)
                .build());
    }

    static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(CHANNEL, MODE_PRIVATE);
    }

    static Release cachedRelease(Context context) {
        SharedPreferences preferences = preferences(context);
        String version = preferences.getString("available_version", "");
        String url = preferences.getString("available_url", "");
        return !url.isEmpty() && compareVersions(version, installedVersion(context)) > 0
                ? new Release(version, url) : null;
    }

    static boolean checkDue(Context context) {
        long elapsed = System.currentTimeMillis() - preferences(context).getLong(LAST_CHECK, 0);
        return elapsed < 0 || elapsed >= CHECK_INTERVAL;
    }

    static void check(Context context, Result result) {
        Context app = context.getApplicationContext();
        EXECUTOR.execute(() -> {
            Release release = null;
            boolean failed = false;
            try {
                release = latestUpdate(app);
                SharedPreferences.Editor editor = preferences(app).edit();
                if (release == null) {
                    editor.remove("available_version").remove("available_url").remove("notified_tag");
                    app.getSystemService(NotificationManager.class).cancel(UPDATE_NOTIFICATION);
                } else {
                    editor.putString("available_version", release.tag)
                            .putString("available_url", release.downloadUrl);
                }
                editor.putLong(LAST_CHECK, System.currentTimeMillis()).apply();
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
            return downloadableUpdate(new JSONObject(body.toString()), installedVersion(context));
        } finally {
            connection.disconnect();
        }
    }

    static Release downloadableUpdate(JSONObject metadata, String installed) throws Exception {
        if (metadata.optBoolean("draft") || metadata.optBoolean("prerelease")) return null;
        String tag = metadata.getString("tag_name");
        String tagVersion = tag.matches("[vV]?[0-9]+(?:\\.[0-9]+)*") ? tag : null;
        JSONArray assets = metadata.optJSONArray("assets");
        if (assets == null) return null;

        Release fallback = null;
        int fallbackCount = 0;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.getJSONObject(i);
            String name = asset.getString("name");
            String url = asset.optString("browser_download_url");
            String expectedUrl = "https://github.com/" + REPOSITORY + "/releases/download/"
                    + Uri.encode(tag) + "/" + Uri.encode(name);
            if (!"uploaded".equals(asset.optString("state")) || !expectedUrl.equals(url)
                    || !name.toLowerCase(Locale.ROOT).endsWith(".apk")) continue;

            Matcher apkVersion = APK_VERSION.matcher(name);
            if (apkVersion.matches()) {
                String version = apkVersion.group(1);
                if (compareVersions(version, installed) > 0
                        && (tagVersion == null || compareVersions(version, tagVersion) == 0)) {
                    return new Release(version, url);
                }
                continue;
            }
            if (tagVersion != null && compareVersions(tagVersion, installed) > 0) {
                // A single APK can also be published with a version-independent name.
                fallbackCount++;
                fallback = new Release(tagVersion, url);
            }
        }
        return fallbackCount == 1 ? fallback : null;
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

        Intent open = new Intent(this, MainActivity.class).setAction(OPEN_UPDATE)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent target = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        manager.notify(UPDATE_NOTIFICATION, builder
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("You have an update")
                .setContentText("Demand Register " + release.tag + " is available. Tap to download.")
                .setContentIntent(target)
                .setAutoCancel(true)
                .build());
        preferences.edit().putString("notified_tag", release.tag).apply();
    }
}
