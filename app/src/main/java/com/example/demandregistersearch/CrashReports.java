package com.example.demandregistersearch;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.os.Build;
import android.util.AtomicFile;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Date;

final class CrashReports {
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
        } catch (IOException ignored) {}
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

    private static AtomicFile file(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), "last-app-crash.txt"));
    }
}
