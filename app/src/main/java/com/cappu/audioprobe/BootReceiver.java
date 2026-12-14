package com.cappu.audioprobe;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/** 开机自启：系统启动完成后拉起前台服务，让增强在上电即生效 */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        String a = intent == null ? null : intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(a)
                || "android.intent.action.QUICKBOOT_POWERON".equals(a)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) {
            boolean enable = context.getSharedPreferences("cappu_boost", Context.MODE_PRIVATE)
                    .getBoolean("enable", true);
            Log.i("CAPPU_BOOT", "boot action=" + a + " enable=" + enable);
            if (enable) BoostService.start(context);
        }
    }
}