package com.cappu.audioprobe;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/**
 * 扬声器增强控制面板。
 * 所有参数写入 SharedPreferences 后交给 BoostEngine 下发，效果由 BoostService 保活。
 */
public class ControlActivity extends Activity implements BoostEngine.Listener {

    static final String TAG = "CAPPU_UI";
    static final String PREFS = "cappu_boost";
    static final int SR = 48000;
    static final double TONE_FREQ = 440.0;
    static final double TONE_AMP = 0.08;

    private SharedPreferences sp;
    private TextView status;
    private Switch swEnable, swLimiter, swTone;
    private Button[] presetBtns;

    private volatile boolean toneOn;
    private AudioTrack toneTrack;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sp = getSharedPreferences(PREFS, Context.MODE_PRIVATE);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = (int) (16 * getResources().getDisplayMetrics().density);
        box.setPadding(p, p, p, p);

        status = new TextView(this);
        status.setTextSize(15f);
        status.setTextColor(Color.parseColor("#00695C"));
        status.setText("正在启动…");
        box.addView(status);

        swEnable = new Switch(this);
        swEnable.setText("启用增强（总开关）");
        swEnable.setTextSize(17f);
        swEnable.setChecked(sp.getBoolean("enable", true));
        box.addView(swEnable);

        addSlider(box, "总增益", "gain", 0, 120, 100, "dB");
        addSlider(box, "左声道偏移", "l", -60, 60, 0, "dB");
        addSlider(box, "右声道偏移", "r", -60, 60, 0, "dB");

        TextView pl = new TextView(this);
        pl.setTextSize(15f);
        pl.setText("压缩强度（多段压缩，压住爆音、让小声更清楚）");
        box.addView(pl);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        String[] names = {"关", "轻", "标准", "强"};
        presetBtns = new Button[names.length];
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            Button b = new Button(this);
            b.setText(names[i]);
            b.setTextSize(15f);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    sp.edit().putInt("preset", idx).apply();
                    refreshPresetButtons();
                    push();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            row.addView(b, lp);
            presetBtns[i] = b;
        }
        box.addView(row);

        swLimiter = new Switch(this);
        swLimiter.setText("软限幅（防削波破音）");
        swLimiter.setTextSize(17f);
        swLimiter.setChecked(sp.getBoolean("limiter", true));
        box.addView(swLimiter);

        addSlider(box, "限幅阈值", "thr", -120, 0, -30, "dBFS");

        swTone = new Switch(this);
        swTone.setText("播放 440Hz 测试音");
        swTone.setTextSize(17f);
        box.addView(swTone);

        Button restore = new Button(this);
        restore.setText("恢复默认参数");
        restore.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                sp.edit()
                        .putBoolean("enable", true)
                        .putInt("gain", 100)
                        .putInt("l", 0)
                        .putInt("r", 0)
                        .putInt("preset", 2)
                        .putBoolean("limiter", true)
                        .putInt("thr", -30)
                        .apply();
                recreate();
            }
        });
        box.addView(restore);

        Button off = new Button(this);
        off.setText("完全关闭并摘除效果");
        off.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                BoostEngine.get().shutdown();
                BoostService.stop(ControlActivity.this);
                swEnable.setChecked(false);
                sp.edit().putBoolean("enable", false).apply();
            }
        });
        box.addView(off);

        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        setContentView(sv);

        swEnable.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean c) {
                sp.edit().putBoolean("enable", c).apply();
                push();
            }
        });
        swLimiter.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean c) {
                sp.edit().putBoolean("limiter", c).apply();
                push();
            }
        });
        swTone.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean c) { setTone(c); }
        });

        refreshPresetButtons();
        BoostEngine.get().setListener(this);
        BoostService.start(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        BoostEngine.get().setListener(this);
        BoostEngine.get().ensure();
    }

    private void push() {
        BoostEngine.get().apply(sp, true);
        BoostService.refresh(this);
    }

    @Override
    public void onStatus(final String text) {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                if (status != null) status.setText(text);
            }
        });
    }

    private void refreshPresetButtons() {
        int cur = sp.getInt("preset", 2);
        for (int i = 0; i < presetBtns.length; i++) {
            presetBtns[i].setEnabled(true);
            presetBtns[i].setAlpha(i == cur ? 1f : 0.55f);
        }
    }

    private void addSlider(LinearLayout parent, String title, final String key,
                           final int min, int max, int def, final String unit) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);

        final TextView label = new TextView(this);
        label.setTextSize(15f);
        final int cur = sp.getInt(key, def);

        final SeekBar sb = new SeekBar(this);
        sb.setMax(max - min);
        sb.setProgress(cur - min);

        label.setText(title + "：" + String.format("%.1f", cur / 10f) + unit);

        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int prog, boolean fromUser) {
                label.setText(title + "：" + String.format("%.1f", (min + prog) / 10f) + unit);
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {
                sp.edit().putInt(key, min + s.getProgress()).apply();
                push();
            }
        });

        wrap.addView(label);
        wrap.addView(sb);
        parent.addView(wrap);
    }

    // ---------- 测试音 ----------

    private void setTone(boolean on) {
        toneOn = on;
        if (on && toneTrack == null) {
            new Thread(new Runnable() {
                @Override public void run() { toneRun(); }
            }, "tone").start();
        }
    }

    private void toneRun() {
        try {
            int min = AudioTrack.getMinBufferSize(SR,
                    AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
            toneTrack = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SR)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                    .setBufferSizeInBytes(min * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM).build();
            toneTrack.play();
            short[] buf = new short[2048];
            double step = 2 * Math.PI * TONE_FREQ / SR, ph = 0;
            while (toneOn) {
                for (int i = 0; i < 1024; i++) {
                    short v = (short) (Math.sin(ph) * TONE_AMP * 32767);
                    buf[i * 2] = v;
                    buf[i * 2 + 1] = v;
                    ph += step;
                    if (ph > 2 * Math.PI) ph -= 2 * Math.PI;
                }
                toneTrack.write(buf, 0, buf.length);
            }
        } catch (Throwable t) {
            Log.e(TAG, "tone err " + t);
        } finally {
            try { if (toneTrack != null) { toneTrack.stop(); toneTrack.release(); } } catch (Throwable ignored) {}
            toneTrack = null;
            Log.i(TAG, "tone stopped");
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        toneOn = false;
        BoostEngine.get().setListener(null);
        // 效果不在这里释放，交给前台服务继续持有
    }
}