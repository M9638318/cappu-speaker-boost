package com.cappu.audioprobe;

import android.content.SharedPreferences;
import android.media.audiofx.DynamicsProcessing;
import android.util.Log;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 扬声器增强引擎（进程内单例）。
 * 负责创建并持有挂到全局输出（session 0）的 DynamicsProcessing 实例，
 * 并按偏好设置下发：输入增益（左右独立）→ 6 段多段压缩 → 软限幅。
 */
public final class BoostEngine {

    private static final String TAG = "CAPPU_ENGINE";

    /** 6 段压缩的基础参数（分频点由系统配置决定，此处只给动态参数） */
    private static final float[] BAND_THRESHOLD = {-18f, -18f, -20f, -20f, -22f, -24f};
    private static final float[] BAND_ATTACK = {10f, 10f, 8f, 6f, 5f, 5f};
    private static final float[] BAND_RELEASE = {150f, 140f, 120f, 110f, 100f, 100f};
    private static final float[] BAND_BASE_RATIO = {2.5f, 2.5f, 2.2f, 2.0f, 1.9f, 1.8f};

    public interface Listener {
        void onStatus(String text);
    }

    private static volatile BoostEngine inst;

    public static synchronized BoostEngine get() {
        if (inst == null) inst = new BoostEngine();
        return inst;
    }

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private DynamicsProcessing dp;
    private Listener listener;
    private volatile String status = "未启动";

    private BoostEngine() {}

    public void setListener(Listener l) {
        this.listener = l;
        if (l != null) l.onStatus(status);
    }

    public boolean isReady() {
        DynamicsProcessing d = dp;
        return d != null && d.hasControl();
    }

    public String status() {
        return status;
    }

    private void publish(String s) {
        status = s;
        Log.i(TAG, s);
        Listener l = listener;
        if (l != null) l.onStatus(s);
    }

    /** 在 IO 线程里创建效果（若尚未创建） */
    public void ensure() {
        io.execute(new Runnable() {
            @Override public void run() {
                if (dp == null) {
                    try {
                        dp = new DynamicsProcessing(0);
                        Log.i(TAG, "created id=" + dp.getId() + " ch=" + dp.getChannelCount());
                        if (!dp.hasControl()) publish("效果已创建但无控制权");
                    } catch (Throwable t) {
                        Log.e(TAG, "create fail", t);
                        publish("创建效果失败：" + t.getMessage());
                        dp = null;
                    }
                }
            }
        });
    }

    /** 应用偏好设置（串行执行，避免并发下发） */
    public void apply(final SharedPreferences sp, final boolean ensureFirst) {
        io.execute(new Runnable() {
            @Override public void run() {
                if (dp == null) {
                    if (!ensureFirst) return;
                    try {
                        dp = new DynamicsProcessing(0);
                        Log.i(TAG, "created id=" + dp.getId() + " ch=" + dp.getChannelCount());
                    } catch (Throwable t) {
                        Log.e(TAG, "create fail", t);
                        publish("创建效果失败：" + t.getMessage());
                        dp = null;
                        return;
                    }
                }
                if (!dp.hasControl()) {
                    publish("无控制权，可能有其他应用占用该效果");
                    return;
                }
                doApply(sp);
            }
        });
    }

    private void doApply(SharedPreferences sp) {
        StringBuilder sb = new StringBuilder();
        try {
            // 1. 开关
            boolean enable = sp.getBoolean("enable", true);
            dp.setEnabled(enable);

            // 2. 输入增益（总增益 + 左右独立微调）
            float g = sp.getInt("gain", 100) / 10f;
            float trimL = sp.getInt("l", 0) / 10f;
            float trimR = sp.getInt("r", 0) / 10f;
            int nch = dp.getChannelCount();
            float gl = clamp(g + trimL, -6f, 18f);
            float gr = clamp(g + trimR, -6f, 18f);
            dp.setInputGainbyChannel(0, gl);
            if (nch > 1) dp.setInputGainbyChannel(1, gr);
            sb.append("增益 L=").append(f(gl)).append("dB R=").append(f(gr)).append("dB");

            // 3. 多段压缩：预设强度决定压缩比
            int preset = sp.getInt("preset", 2); // 0关 1轻 2标准 3强
            float scale = preset == 0 ? 1f : preset == 1 ? 0.75f : preset == 2 ? 1f : 1.35f;
            for (int ch = 0; ch < nch; ch++) {
                int bands = dp.getConfig().getMbcBandCount();
                for (int i = 0; i < bands && i < BAND_BASE_RATIO.length; i++) {
                    DynamicsProcessing.MbcBand b = dp.getMbcBandByChannelIndex(ch, i);
                    if (b == null) continue;
                    b.setEnabled(true);
                    b.setRatio(clamp(BAND_BASE_RATIO[i] * scale, 1f, 10f));
                    b.setThreshold(BAND_THRESHOLD[i]);
                    b.setAttackTime(BAND_ATTACK[i]);
                    b.setReleaseTime(BAND_RELEASE[i]);
                    b.setKneeWidth(6f);
                    b.setNoiseGateThreshold(-90f);
                    b.setExpanderRatio(1f);
                    b.setPreGain(0f);
                    b.setPostGain(0f);
                    dp.setMbcBandByChannelIndex(ch, i, b);
                }
            }
            sb.append(" | 压缩=").append(presetName(preset));

            // 4. 软限幅
            boolean limOn = sp.getBoolean("limiter", true);
            float thr = clamp(sp.getInt("thr", -30) / 10f, -60f, 0f);
            for (int ch = 0; ch < nch; ch++) {
                DynamicsProcessing.Limiter lim = dp.getLimiterByChannelIndex(ch);
                if (lim == null) continue;
                lim.setEnabled(limOn);
                lim.setLinkGroup(0);
                lim.setAttackTime(1f);
                lim.setReleaseTime(80f);
                lim.setRatio(20f);
                lim.setThreshold(thr);
                lim.setPostGain(0f);
                dp.setLimiterByChannelIndex(ch, lim);
            }
            sb.append(" | 限幅=").append(limOn ? ("开 " + f(thr) + "dBFS") : "关");

            publish((enable ? "增强运行中" : "增强已暂停") + "\n" + sb);
        } catch (Throwable t) {
            Log.e(TAG, "apply fail", t);
            publish("下发参数失败：" + t.getClass().getSimpleName() + " " + t.getMessage());
        }
    }

    /** 关闭并从输出上摘除效果，恢复到系统原始状态 */
    public void shutdown() {
        io.execute(new Runnable() {
            @Override public void run() {
                try {
                    if (dp != null) {
                        dp.setEnabled(false);
                        dp.release();
                        Log.i(TAG, "released");
                    }
                } catch (Throwable t) {
                    Log.e(TAG, "release fail", t);
                } finally {
                    dp = null;
                    publish("已恢复原状（效果已摘除）");
                }
            }
        });
    }

    private static String presetName(int p) {
        switch (p) {
            case 0: return "关";
            case 1: return "轻";
            case 3: return "强";
            default: return "标准";
        }
    }

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    private static String f(float v) {
        return String.format("%.1f", v);
    }
}