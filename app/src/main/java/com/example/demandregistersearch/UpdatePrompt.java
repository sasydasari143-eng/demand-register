package com.example.demandregistersearch;

import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.ProgressBar;
import android.widget.Toast;

import java.io.File;
import java.util.Arrays;

final class UpdatePrompt {
    private static final String DOWNLOAD_ID = "download_id";
    private static final String DOWNLOAD_VERSION = "download_version";
    private static final String DOWNLOAD_FILENAME = "download_filename";
    private static final String APK_MIME = "application/vnd.android.package-archive";

    private final MainActivity activity;
    private final DownloadManager downloads;
    private final SharedPreferences preferences;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable monitor = this::monitorDownload;
    private final SharedPreferences.OnSharedPreferenceChangeListener releaseListener;
    private boolean resumed;
    private boolean checking;
    private String offeredVersion;
    private long offeredInstallId = -1;
    private AlertDialog dialog;

    UpdatePrompt(MainActivity activity) {
        this.activity = activity;
        downloads = activity.getSystemService(DownloadManager.class);
        preferences = ReleaseUpdates.preferences(activity);
        releaseListener = (prefs, key) -> {
            if (ReleaseUpdates.LAST_CHECK.equals(key)) offerCachedRelease(false);
        };
    }

    void resume(boolean fromNotification) {
        resumed = true;
        preferences.registerOnSharedPreferenceChangeListener(releaseListener);
        if (fromNotification) offeredInstallId = -1;
        if (downloadId() >= 0 && monitorDownload()) return;
        offerCachedRelease(fromNotification);
        if (ReleaseUpdates.checkDue(activity)) check(false);
    }

    void pause() {
        resumed = false;
        preferences.unregisterOnSharedPreferenceChangeListener(releaseListener);
        handler.removeCallbacks(monitor);
    }

    void check(boolean manual) {
        if (!resumed || checking) return;
        if (manual) offeredInstallId = -1;
        if (manual && downloadId() >= 0 && monitorDownload()) {
            if (dialog == null || !dialog.isShowing()) showMessage("Downloading update",
                    "The APK is downloading from GitHub. You’ll be asked to install it when it’s ready.");
            return;
        }
        checking = true;
        AlertDialog progress = manual ? new AlertDialog.Builder(activity)
                .setTitle("Checking for updates").setView(new ProgressBar(activity))
                .setNegativeButton("Cancel", null).show() : null;
        ReleaseUpdates.check(activity, (release, failed) -> {
            checking = false;
            if (activity.isFinishing() || activity.isDestroyed()) return;
            boolean showResult = progress != null && progress.isShowing();
            if (showResult) progress.dismiss();
            if (!resumed || (manual && !showResult)) return;
            if (release != null) {
                offerCachedRelease(manual);
            } else if (showResult) {
                if (failed) {
                    showMessage("Update check unavailable", "Could not find a matching Release APK on GitHub. Please try again later.");
                } else {
                    showMessage("You are up to date",
                            "Installed version: " + ReleaseUpdates.installedVersion(activity));
                }
            }
        });
    }

    private void offerCachedRelease(boolean force) {
        if (!resumed || checking || activity.isFinishing() || downloadId() >= 0) return;
        ReleaseUpdates.Release release = ReleaseUpdates.cachedRelease(activity);
        if (release == null || (!force && release.tag.equals(offeredVersion))
                || (dialog != null && dialog.isShowing())) return;

        offeredVersion = release.tag;
        dialog = new AlertDialog.Builder(activity)
                .setTitle("Update available")
                .setMessage("Demand Register " + release.tag + " is ready to download.")
                .setNegativeButton("Later", null)
                .setPositiveButton("Download", (prompt, which) -> download(release))
                .show();
    }

    private void download(ReleaseUpdates.Release release) {
        if (downloadId() >= 0) return;
        try {
            String filename = "DemandRegister-" + release.tag + "-" + System.currentTimeMillis() + ".apk";
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(release.downloadUrl))
                    .setTitle("Demand Register " + release.tag)
                    .setMimeType(APK_MIME)
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                    .setDestinationInExternalFilesDir(activity, Environment.DIRECTORY_DOWNLOADS, filename);
            long id = downloads.enqueue(request);
            preferences.edit().putLong(DOWNLOAD_ID, id).putString(DOWNLOAD_VERSION, release.tag)
                    .putString(DOWNLOAD_FILENAME, filename)
                    .putString("release_download_url", release.downloadUrl).apply();
            Toast.makeText(activity, "Downloading update…", Toast.LENGTH_SHORT).show();
            handler.post(monitor);
        } catch (RuntimeException e) {
            showMessage("Could not start download", "Open Check for Update to try again.");
        }
    }

    private long downloadId() {
        return preferences.getLong(DOWNLOAD_ID, -1);
    }

    private boolean monitorDownload() {
        handler.removeCallbacks(monitor);
        long id = downloadId();
        if (!resumed || id < 0) return false;

        String version = preferences.getString(DOWNLOAD_VERSION, "");
        if (!ReleaseUpdates.isReleaseUrl(version, preferences.getString("release_download_url", ""))
                || ReleaseUpdates.compareVersions(version, ReleaseUpdates.installedVersion(activity)) <= 0) {
            clearDownload(id);
            return false;
        }
        int status = DownloadManager.STATUS_FAILED;
        try (Cursor row = downloads.query(new DownloadManager.Query().setFilterById(id))) {
            if (row != null && row.moveToFirst()) {
                status = row.getInt(row.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
            }
        } catch (RuntimeException e) {
            status = DownloadManager.STATUS_FAILED;
        }
        if (status == DownloadManager.STATUS_SUCCESSFUL) {
            Uri apk = downloads.getUriForDownloadedFile(id);
            if (apk != null) {
                if (offeredInstallId != id) {
                    offeredInstallId = id;
                    showInstallPrompt(id, version, apk);
                }
                return true;
            }
            status = DownloadManager.STATUS_FAILED;
        }
        if (status == DownloadManager.STATUS_FAILED) {
            clearDownload(id);
            showMessage("Update download failed", "Open Check for Update to try again.");
            return true;
        }
        handler.postDelayed(monitor, 1000);
        return true;
    }

    private void clearDownload(long id) {
        preferences.edit().remove(DOWNLOAD_ID).remove(DOWNLOAD_VERSION).remove(DOWNLOAD_FILENAME)
                .remove("release_download_url").apply();
        downloads.remove(id);
    }

    private void showInstallPrompt(long id, String version, Uri apk) {
        if (dialog != null && dialog.isShowing()) dialog.dismiss();
        dialog = new AlertDialog.Builder(activity)
                .setTitle("Install update")
                .setMessage("Demand Register " + version + " has finished downloading.")
                .setNegativeButton("Later", null)
                .setPositiveButton("Install", (prompt, which) -> install(id, version, apk))
                .show();
    }

    private void install(long id, String version, Uri apk) {
        try {
            if (!isCompatibleApk(version)) {
                clearDownload(id);
                showMessage("Invalid update", "The APK does not match this app or its signing certificate.");
                return;
            }
            if (Build.VERSION.SDK_INT >= 26 && !activity.getPackageManager().canRequestPackageInstalls()) {
                offeredInstallId = -1;
                activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + activity.getPackageName())));
                return;
            }
            Intent installer = new Intent(Intent.ACTION_INSTALL_PACKAGE)
                    .setData(apk).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.startActivity(installer);
        } catch (ActivityNotFoundException | SecurityException | PackageManager.NameNotFoundException e) {
            showMessage("Could not open installer", "Open Check for Update to try again.");
        }
    }

    @SuppressWarnings("deprecation")
    private boolean isCompatibleApk(String version) throws PackageManager.NameNotFoundException {
        String filename = preferences.getString(DOWNLOAD_FILENAME, "");
        File directory = activity.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        if (directory == null || filename.isEmpty()) return false;
        PackageManager packages = activity.getPackageManager();
        PackageInfo installed = packages.getPackageInfo(activity.getPackageName(), PackageManager.GET_SIGNATURES);
        PackageInfo downloaded = packages.getPackageArchiveInfo(
                new File(directory, filename).getAbsolutePath(), PackageManager.GET_SIGNATURES);
        return downloaded != null && installed.packageName.equals(downloaded.packageName)
                && version.equals(downloaded.versionName) && versionCode(downloaded) > versionCode(installed)
                && downloaded.signatures != null && downloaded.signatures.length > 0
                && Arrays.equals(installed.signatures, downloaded.signatures);
    }

    @SuppressWarnings("deprecation")
    private long versionCode(PackageInfo info) {
        return Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
    }

    private void showMessage(String title, String message) {
        if (dialog != null && dialog.isShowing()) dialog.dismiss();
        dialog = new AlertDialog.Builder(activity).setTitle(title).setMessage(message)
                .setPositiveButton("OK", null).show();
    }
}
