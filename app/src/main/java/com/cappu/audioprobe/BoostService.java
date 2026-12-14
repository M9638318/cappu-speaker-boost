package com.cappu.audioprobe;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

/**
 * 前台服务：让增强效果在 App 退到后台、锁屏、切换应用时继续生效。
 * 服务本身不持有音频实例，实例在 BoostEngine 单例里；服务只负责“把进程留住”。
 */
public class BoostService extends Service {

    static final String TAG = "CAPPU_SERVICE";
    static final String ACTION_REFRESH = "com.cappu.audioprobe.REFRESH";
    static final String ACTION_STOP = "com.cappu.audioprobe.STOP";
    static final int NOTIF_ID = 1001;
    static final String CHANNEL = "boost";

    public static void start(Context ctx) {
        Intent i = new Intent(ctx, BoostService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ctx.startForegroundService(i);
        else ctx.startService(i);
    }

    public static void refresh(Context ctx) {
        Intent i = new Intent(ctx, BoostService.class);
        i.setAction(ACTION_REFRESH);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ctx.startForegroundService(i);
        else ctx.startService(i);
    }

    public static void stop(Context ctx) {
        ctx.stopService(new Intent(ctx, BoostService.class));
    }

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel();
        startForeground(NOTIF_ID, buildNotification("扬声器增强已启动"));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? ACTION_REFRESH : intent.getAction();

        if (ACTION_STOP.equals(action)) {
            BoostEngine.get().shutdown();
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }

        SharedPreferences sp = getSharedPreferences("cappu_boost", Context.MODE_PRIVATE);
        BoostEngine.get().apply(sp, true);

        if (intent != null) {
            updateNotification(sp.getBoolean("enable", true)
                    ? "增强运行中 · " + (sp.getInt("gain", 100) / 10f) + "dB"
                    : "增强已暂停");
        }
        Log.i(TAG, "cmd=" + action);
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        Log.i(TAG, "destroyed");
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL, "扬声器增强", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(ch);
        }
    }

    private Notification buildNotification(String text) {
        Intent open = new Intent(this, ControlActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(
                this, 0, open, PendingIntent.FLAG_UPDATE_CURRENT);

        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL)
                : new Notification.Builder(this);

        b.setContentTitle("扬声器增强")
                .setContentText(text)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentIntent(pi)
                .setOngoing(true);
        return b.build();
    }

    private void updateNotification(String text) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) nm.notify(NOTIF_ID, buildNotification(text));
    }
}