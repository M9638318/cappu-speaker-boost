package com.cappu.audioprobe;

import android.app.Activity;
import android.media.audiofx.AudioEffect;
import android.media.audiofx.DynamicsProcessing;
import android.os.Bundle;
import android.util.Log;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.UUID;

/**
 * 只读探针 v2：定位 sessionId 参数位置，并保持实例存活便于外部检查库映射。
 */
public class ProbeActivity extends Activity {

    static final String TAG = "CAPPU_PROBE";

    static final UUID DP_TYPE = UUID.fromString("7261676f-6d75-7369-6364-28e2fd3ac39e");
    static final UUID DP_IMPL = UUID.fromString("e0e6539b-1781-7261-676f-6d7573696340");
    static final UUID EQ_TYPE = UUID.fromString("0bed4300-ddd6-11db-8f34-0002a5d5c51b");
    static final UUID EQ_IMPL = UUID.fromString("ce772f20-847d-11df-bb17-0002a5d5c51b");

    private final StringBuilder sb = new StringBuilder();
    private volatile TextView tv;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        tv = new TextView(this);
        tv.setTextIsSelectable(true);
        ScrollView sv = new ScrollView(this);
        sv.addView(tv);
        setContentView(sv);

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    probe();
                } catch (Throwable t) {
                    log("FATAL " + t.getClass().getSimpleName() + ": " + t.getMessage());
                }
                log("PROBE_DONE");
            }
        }).start();
    }

    private void log(String s) {
        Log.i(TAG, s);
        sb.append(s).append("\n");
        final TextView v = tv;
        if (v != null) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    v.setText(sb.toString());
                }
            });
        }
    }

    private void probe() {
        log("=== ENV SDK=" + android.os.Build.VERSION.SDK_INT
                + " abi=" + android.os.Build.SUPPORTED_ABIS[0]);

        log("--- STEP 2: 基线 EQ, session 0 ---");
        testAudioEffect("EQ", EQ_TYPE, EQ_IMPL);

        log("--- STEP 3: 通用 AudioEffect(DP), session 0 ---");
        testAudioEffect("DP", DP_TYPE, DP_IMPL);

        log("--- STEP 4: DynamicsProcessing(0) ---");
        testDpSession(0);

        log("--- STEP 5: DynamicsProcessing(2, 0, cfg) ---");
        testDpThreeArg(2, 0);

        log("--- STEP 6: DynamicsProcessing(2, 48000, cfg) 对照组 ---");
        testDpThreeArg(2, 48000);
    }

    private void testAudioEffect(String label, UUID type, UUID impl) {
        AudioEffect fx = null;
        try {
            java.lang.reflect.Constructor<?> c = AudioEffect.class.getConstructor(
                    UUID.class, UUID.class, int.class, int.class);
            fx = (AudioEffect) c.newInstance(type, impl, 0, 0);
            log(label + " create OK | id=" + fx.getId()
                    + " enabled=" + fx.getEnabled() + " hasControl=" + fx.hasControl());
            int st = fx.setEnabled(true);
            log(label + " setEnabled(true) -> status=" + st + " | enabled=" + fx.getEnabled());
        } catch (Throwable t) {
            log(label + " create FAILED " + t.getClass().getSimpleName() + ": " + t.getMessage());
        } finally {
            if (fx != null) {
                try { fx.release(); log(label + " released"); } catch (Throwable ignored) {}
            }
        }
    }

    private void testDpSession(int sessionId) {
        DynamicsProcessing dp = null;
        try {
            dp = new DynamicsProcessing(sessionId);
            log("DP(" + sessionId + ") create OK | id=" + dp.getId()
                    + " enabled=" + dp.getEnabled() + " hasControl=" + dp.hasControl()
                    + " ch=" + dp.getChannelCount());
            int st = dp.setEnabled(true);
            log("DP(" + sessionId + ") setEnabled -> status=" + st + " enabled=" + dp.getEnabled());
            hold(dp, "DP-s" + sessionId);
        } catch (Throwable t) {
            log("DP(" + sessionId + ") FAILED " + t.getClass().getSimpleName() + ": " + t.getMessage());
        }
    }

    private void testDpThreeArg(int a, int b) {
        DynamicsProcessing dp = null;
        try {
            DynamicsProcessing.Config cfg = new DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_TIME_RESOLUTION,
                    2,
                    true, 2,
                    true, 3,
                    true, 2,
                    true).build();
            dp = new DynamicsProcessing(a, b, cfg);
            log("DP(" + a + "," + b + ") create OK | id=" + dp.getId()
                    + " enabled=" + dp.getEnabled() + " ch=" + dp.getChannelCount());
            int st = dp.setEnabled(true);
            log("DP(" + a + "," + b + ") setEnabled -> status=" + st + " enabled=" + dp.getEnabled());
            try {
                dp.setInputGainAllChannelsTo(6.0f);
                log("DP(" + a + "," + b + ") inputGain +6dB readback=" + dp.getInputGainByChannelIndex(0));
            } catch (Throwable t2) {
                log("DP(" + a + "," + b + ") setInputGain FAILED " + t2.getClass().getSimpleName() + ": " + t2.getMessage());
            }
            hold(dp, "DP-" + a + "-" + b);
        } catch (Throwable t) {
            log("DP(" + a + "," + b + ") FAILED " + t.getClass().getSimpleName() + ": " + t.getMessage());
        }
    }

    /** 保持实例 20 秒，便于外部检查 audioserver 是否映射了音效库 */
    private void hold(DynamicsProcessing dp, String tag) {
        log(tag + " HOLD_BEGIN");
        try {
            Thread.sleep(20000);
            log(tag + " HOLD_END enabled=" + dp.getEnabled());
        } catch (Throwable t) {
            log(tag + " hold err " + t);
        } finally {
            try { dp.release(); log(tag + " released"); } catch (Throwable ignored) {}
        }
    }
}