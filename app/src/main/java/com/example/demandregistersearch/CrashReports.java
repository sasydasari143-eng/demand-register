package com.example.demandregistersearch;

import android.Manifest;
import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.AtomicFile;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;

final class CrashReports {
    private static final String FOLDER = "Demand Register Crash Reports";
    private static final String LOG_NAME = "last-app-crash.txt";
    private static boolean installed;
    private static volatile String operation = "";

    private CrashReports() {}

    static void operation(String value) {
        operation = value;
    }

    static synchronized void install(Context context) {
        if (installed) return;
        installed = true;
        Context app = context.getApplicationContext();
        new File(app.getFilesDir(), FOLDER).mkdirs();
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            AtomicFile report = file(app);
            FileOutputStream output = null;
            try {
                StringBuilder text = new StringBuilder("Demand Register crash\n");
                text.append(new Date()).append("\nAndroid ").append(Build.VERSION.RELEASE)
                        .append("\nThread: ").append(thread.getName()).append("\nOperation: ").append(operation);
                Throwable cause = error;
                for (int depth = 0; cause != null && depth < 6; depth++, cause = cause.getCause()) {
                    text.append("\n").append(cause.getClass().getName());
                    StackTraceElement[] frames = cause.getStackTrace();
                    for (int index = 0; index < Math.min(frames.length, 45); index++) {
                        text.append("\n  at ").append(frames[index]);
                    }
                }
                output = report.startWrite();
                output.write(text.toString().getBytes(StandardCharsets.UTF_8));
                report.finishWrite(output);
            } catch (Throwable unavailable) {
                if (output != null) report.failWrite(output);
            } finally {
                if (previous != null) previous.uncaughtException(thread, error);
                else android.os.Process.killProcess(android.os.Process.myPid());
            }
        });
    }

    static String read(Context context) {
        String saved = "";
        try {
            saved = new String(file(context).readFully(), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            try {
                AtomicFile legacy = new AtomicFile(new File(context.getFilesDir(), LOG_NAME));
                saved = new String(legacy.readFully(), StandardCharsets.UTF_8);
            } catch (IOException ignoredLegacy) {}
        }
        String system = Build.VERSION.SDK_INT >= 30 ? recentSystemExit(context) : "";
        if (system.isEmpty()) return saved;
        return saved.isEmpty() ? system : saved + "\n\n" + system;
    }

    @android.annotation.TargetApi(30)
    private static String recentSystemExit(Context context) {
        ActivityManager manager = context.getSystemService(ActivityManager.class);
        if (manager == null) return "";
        try {
            for (ApplicationExitInfo exit : manager.getHistoricalProcessExitReasons(context.getPackageName(), 0, 10)) {
                String reason;
                switch (exit.getReason()) {
                    case ApplicationExitInfo.REASON_CRASH: reason = "Java crash"; break;
                    case ApplicationExitInfo.REASON_CRASH_NATIVE: reason = "Native crash"; break;
                    case ApplicationExitInfo.REASON_ANR: reason = "App not responding"; break;
                    case ApplicationExitInfo.REASON_LOW_MEMORY: reason = "Low memory"; break;
                    case ApplicationExitInfo.REASON_SIGNALED: reason = "Process terminated by signal"; break;
                    default: continue;
                }
                return "Latest Android process exit\n" + new Date(exit.getTimestamp()) + "\n"
                        + reason + " (status " + exit.getStatus() + ")\nMemory: "
                        + exit.getPss() + " KB PSS / " + exit.getRss() + " KB RSS";
            }
        } catch (RuntimeException ignored) {}
        return "";
    }

    static String export(Context context, String report) throws IOException {
        byte[] bytes = report.getBytes(StandardCharsets.UTF_8);
        String filename = "DemandRegister-crash-" + System.currentTimeMillis() + "-" + UUID.randomUUID() + ".txt";
        if (Build.VERSION.SDK_INT >= 29) {
            exportToDownloads(context.getContentResolver(), filename, bytes);
            return "Downloads / " + FOLDER;
        }
        boolean shared = context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
        File root = shared
                ? Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                : context.getFilesDir();
        File directory = new File(root, FOLDER);
        if (!directory.mkdirs() && !directory.isDirectory()) {
            throw new IOException("Could not create crash report folder");
        }
        AtomicFile export = new AtomicFile(new File(directory, filename));
        FileOutputStream stream = export.startWrite();
        try {
            stream.write(bytes);
            export.finishWrite(stream);
        } catch (IOException error) {
            export.failWrite(stream);
            throw error;
        }
        return shared ? "Downloads / " + FOLDER : "app storage";
    }

    @android.annotation.TargetApi(29)
    private static void exportToDownloads(ContentResolver resolver, String filename, byte[] bytes)
            throws IOException {
        ContentValues values = new ContentValues();
        values.put(MediaStore.Downloads.DISPLAY_NAME, filename);
        values.put(MediaStore.Downloads.MIME_TYPE, "text/plain");
        values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER);
        values.put(MediaStore.Downloads.IS_PENDING, 1);
        Uri destination = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        if (destination == null) throw new IOException("Could not create crash report");
        try {
            try (OutputStream output = resolver.openOutputStream(destination)) {
                if (output == null) throw new IOException("Could not open crash report");
                output.write(bytes);
            }
            ContentValues complete = new ContentValues();
            complete.put(MediaStore.Downloads.IS_PENDING, 0);
            if (resolver.update(destination, complete, null, null) == 0) {
                throw new IOException("Could not finish saving crash report");
            }
        } catch (IOException | RuntimeException error) {
            try {
                resolver.delete(destination, null, null);
            } catch (RuntimeException cleanupError) {
                error.addSuppressed(cleanupError);
            }
            throw error;
        }
    }

    private static AtomicFile file(Context context) {
        return new AtomicFile(new File(new File(context.getFilesDir(), FOLDER), LOG_NAME));
    }
}
