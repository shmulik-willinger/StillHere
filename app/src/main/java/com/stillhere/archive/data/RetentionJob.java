package com.stillhere.archive.data;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import com.stillhere.archive.StillHereApp;
import java.util.concurrent.TimeUnit;

public final class RetentionJob extends JobService {
    private static final int JOB_ID = 41;
    private JobParameters active;

    public static void schedule(Context context) {
        JobScheduler jobs = context.getSystemService(JobScheduler.class);
        if (jobs.getPendingJob(JOB_ID) != null) return;
        jobs.schedule(new JobInfo.Builder(JOB_ID, new ComponentName(context, RetentionJob.class))
            .setPersisted(true)
            .setPeriodic(TimeUnit.HOURS.toMillis(12))
            .build());
    }

    @Override public boolean onStartJob(JobParameters params) {
        active = params;
        StillHereApp app = (StillHereApp) getApplication();
        app.runOnDisk(app.archive()::prune, changed -> {
            if (changed) app.notifyChanged();
            finish(params, false);
        }, () -> finish(params, true));
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) {
        if (active == params) active = null;
        return true;
    }

    private void finish(JobParameters params, boolean retry) {
        if (active != params) return;
        active = null;
        jobFinished(params, retry);
    }
}
