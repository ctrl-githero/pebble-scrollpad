package com.caliperman.videoremote;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

/** Foreground service keeping the companion process (and its localhost
 *  command server) alive while Jay watches short videos. Without it,
 *  Honor kills the background process minutes after leaving the app and
 *  watch commands silently stop working. */
public class KeepAliveService extends Service {
    static final String ACTION_LAUNCH_WATCH_SILENT =
            "com.caliperman.scrollpad.LAUNCH_WATCH_SILENT";
    static final String ACTION_REPOST_NOTIFICATION =
            "com.caliperman.scrollpad.REPOST_NOTIFICATION";
    private PowerManager.WakeLock wakeLock;

    public static void start(Context ctx) {
        try {
            Intent i = new Intent(ctx, KeepAliveService.class);
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i);
            else ctx.startService(i);
        } catch (Throwable ignored) {}
    }

    /** v0.6.4: notification swiped away never returned (only posted
     *  in onCreate). Re-starting the service now re-posts it. */
    public static void restoreNotification(Context ctx) {
        try {
            Intent i = new Intent(ctx, KeepAliveService.class);
            i.setAction(ACTION_REPOST_NOTIFICATION);
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i);
            else ctx.startService(i);
        } catch (Throwable ignored) {}
    }

    private Notification buildNotification() {
        // Notification tap must be SILENT — no companion UI flash.
        Intent launch = new Intent(this, KeepAliveService.class);
        launch.setAction(ACTION_LAUNCH_WATCH_SILENT);
        PendingIntent pi = PendingIntent.getService(this, 0, launch,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, "keepalive")
                .setContentTitle(getString(R.string.notif_title))
                .setContentText(getString(R.string.notif_text))
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
    }

    private void postForeground() {
        try {
            Notification n = buildNotification();
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(1, n,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(1, n);
            }
        } catch (Throwable ignored) {}
    }

    @Override
    public void onCreate() {
        super.onCreate();
        try { Diag.init(this); } catch (Throwable ignored) {}
        NotificationManager nm = (NotificationManager)
                getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null && Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel(
                    "keepalive", getString(R.string.notif_channel),
                    NotificationManager.IMPORTANCE_LOW));
        }
        postForeground();
        try {
            PowerManager pm = (PowerManager)
                    getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                wakeLock = pm.newWakeLock(
                        PowerManager.PARTIAL_WAKE_LOCK, "VideoRemote:keepalive");
                wakeLock.setReferenceCounted(false);
                wakeLock.acquire();
            }
        } catch (Throwable ignored) {}
        CmdServer.ensureStarted(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        postForeground();
        CmdServer.ensureStarted(this);
        if (intent != null
                && ACTION_LAUNCH_WATCH_SILENT.equals(intent.getAction())) {
            WatchLauncher.launch(this, "notification-silent");
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        try { if (wakeLock != null && wakeLock.isHeld()) wakeLock.release(); }
        catch (Throwable ignored) {}
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
