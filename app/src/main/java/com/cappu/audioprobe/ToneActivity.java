package com.cappu.audioprobe;

import android.app.Activity;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.audiofx.DynamicsProcessing;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * 增益 A/B 测试（手动触发版）：点按钮后播放 440Hz 正弦波，
 * 按 0dB → +6dB → +10dB 循环 3 轮，听感上应出现三次逐级变响再回落。
 */
public class ToneActivity extends Activity {

    static final String TAG = "CAPPU_TONE";
    static final int SR = 48000;
    static final double FREQ = 440.0;
    static final double AMP = 0.10;

    private volatile boolean running = false;
    private volatile boolean stopPlay = true;
    private TextView tv;
    private Button btn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(48, 48, 48, 48);

        tv = new TextView(this);
        tv.setTextSize(22f);
        tv.setGravity(Gravity.CENTER);
        tv.setText("点下面的按钮开始\n\n播放约 30 秒，\n音量会分 3 轮变化");

        btn = new Button(this);
        btn.setText("开始测试");
        btn.setTextSize(20f);

        root.addView(tv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(btn, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        setContentView(root);

        btn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (running) return;
                running = true;
                stopPlay = false;
                btn.setEnabled(false);
                btn.setText("测试进行中");
                new Thread(new Runnable() {
                    @Override public void run() { playLoop(); }
                }, "tone").start();
                new Thread(new Runnable() {
                    @Override public void run() { gainLoop(); }
                }, "gain").start();
            }
        });
    }

    private void ui(final String s) {
        runOnUiThread(new Runnable() {
            @Override public void run() { tv.setText(s); }
        });
    }

    private void playLoop() {
        AudioTrack track = null;
        try {
            int min = AudioTrack.getMinBufferSize(
                    SR, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);

            track = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SR)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build())
                    .setBufferSizeInBytes(min * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build();

            track.play();
            Log.i(TAG, "AudioTrack playing, min=" + min);

            short[] buf = new short[2048];
            double step = 2 * Math.PI * FREQ / SR;
            double ph = 0;
            while (!stopPlay) {
                for (int i = 0; i < 1024; i++) {
                    short v = (short) (Math.sin(ph) * AMP * 32767);
                    buf[i * 2] = v;
                    buf[i * 2 + 1] = v;
                    ph += step;
                    if (ph > 2 * Math.PI) ph -= 2 * Math.PI;
                }
                track.write(buf, 0, buf.length);
            }
        } catch (Throwable t) {
            Log.e(TAG, "play err " + t);
        } finally {
            if (track != null) {
                try { track.stop(); track.release(); } catch (Throwable ignored) {}
            }
            Log.i(TAG, "AudioTrack released");
        }
    }

    private void gainLoop() {
        DynamicsProcessing dp = null;
        try {
            dp = new DynamicsProcessing(0);
            Log.i(TAG, "DP id=" + dp.getId() + " hasControl=" + dp.hasControl()
                    + " ch=" + dp.getChannelCount());
            if (!dp.hasControl()) {
                ui("创建了效果但没有控制权");
                return;
            }

            dp.setEnabled(false);
            phase("1 基线 效果关闭\n\n这是原始音量", 3000);

            for (int r = 1; r <= 3; r++) {
                dp.setEnabled(true);
                dp.setInputGainAllChannelsTo(0f);
                phase("第" + r + "轮 / 2 增益 0dB\n\n和基线一样响", 3000);

                dp.setInputGainAllChannelsTo(6f);
                phase("第" + r + "轮 / 3 增益 +6dB\n\n应该明显变响", 3000);

                dp.setInputGainAllChannelsTo(10f);
                phase("第" + r + "轮 / 4 增益 +10dB\n\n应该更响", 3000);
            }

            dp.setEnabled(false);
            phase("结束 已恢复原状", 1500);
        } catch (Throwable t) {
            Log.e(TAG, "gain err " + t.getClass().getSimpleName() + ": " + t.getMessage());
            ui("效果出错: " + t.getMessage());
        } finally {
            if (dp != null) {
                try { dp.release(); } catch (Throwable ignored) {}
            }
            stopPlay = true;
            Log.i(TAG, "TONE_DONE");
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    btn.setEnabled(true);
                    btn.setText("再测一次");
                    running = false;
                }
            });
        }
    }

    private void phase(String name, long ms) {
        Log.i(TAG, "PHASE " + name.replace("\n", " "));
        ui(name);
        try { Thread.sleep(ms); } catch (InterruptedException ignored) {}
    }
}