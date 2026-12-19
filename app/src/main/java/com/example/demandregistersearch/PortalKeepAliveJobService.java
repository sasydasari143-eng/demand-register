package com.example.demandregistersearch;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

import java.util.concurrent.TimeUnit;

/**
 * Lightweight periodic background keep-alive for the user's synced ePanchayat + Jalasiri session.
 * Runs only while the user is signed in, uses existing WebView cookies (no stored passwords),
 * and cancels immediately when the user logs out from either screen.
 */
public final class PortalKeepAliveJobService extends JobService {
    private static final int JOB_ID = 7200;
    private static final long KEEP_ALIVE_INTERVAL_MS = TimeUnit.MINUTES.toMillis(15);

    private volatile JobParameters activeJob;

    static void schedule(Context context) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        JobScheduler scheduler = app.getSystemService(JobScheduler.class);
        if (scheduler == null) return;
        JobInfo pending = scheduler.getPendingJob(JOB_ID);
        if (pending != null && pending.getIntervalMillis() == KEEP_ALIVE_INTERVAL_MS) return;
        scheduler.schedule(new JobInfo.Builder(JOB_ID, new ComponentName(app, PortalKeepAliveJobService.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(KEEP_ALIVE_INTERVAL_MS)
                .setPersisted(true)
                .build());
    }

    static void cancel(Context context) {
        if (context == null) return;
        JobScheduler scheduler = context.getApplicationContext().getSystemService(JobScheduler.class);
        if (scheduler != null) scheduler.cancel(JOB_ID);
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        activeJob = params;
        PortalSession.init(this);
        if (!PortalSession.isPrimaryLoggedIn()) {
            cancel(this);
            activeJob = null;
            return false;
        }
        PortalSession.verifyAndKeepAlive(this, (primaryAlive, gpmAlive, networkError) -> {
            if (activeJob != params) return;
            activeJob = null;
            if (!primaryAlive && !networkError) {
                cancel(this);
            }
            jobFinished(params, false);
        });
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        if (activeJob == params) activeJob = null;
        return PortalSession.isPrimaryLoggedIn();
    }
}
