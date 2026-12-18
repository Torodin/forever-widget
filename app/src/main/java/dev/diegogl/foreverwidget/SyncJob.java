package dev.diegogl.foreverwidget;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.util.Log;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

/** Actualiza en segundo plano los personajes de todos los widgets cuando hay red. */
public final class SyncJob extends JobService {
    private volatile boolean stopped;

    static void schedule(Context context) {
        JobScheduler scheduler = (JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        scheduler.schedule(new JobInfo.Builder(1, new ComponentName(context, SyncJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build());
    }

    @Override
    public boolean onStartJob(final JobParameters params) {
        stopped = false;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    syncAll();
                } finally {
                    if (!stopped) jobFinished(params, false);
                }
            }
        }).start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        stopped = true;
        return true;
    }

    private void syncAll() {
        Store store = new Store(this);
        if (!store.hasKeys()) return;
        Set<String> done = new HashSet<>();
        for (int id : CharacterWidget.ids(this)) {
            if (stopped) return;
            String[] t = store.target(id);
            if (t == null) continue;
            try {
                if (done.add(t[2] + "/" + BlizzardApi.slug(t[0], t[1]))) {
                    store.sync(new BlizzardApi(store.clientId(), store.clientSecret(), t[2]), t);
                }
            } catch (IOException e) {
                // Se queda lo último que hubiera; dentro de una hora se reintenta.
                Log.w("SyncJob", "Sin actualizar: " + e.getMessage());
            }
            CharacterWidget.draw(this, AppWidgetManager.getInstance(this), id);
        }
    }
}
