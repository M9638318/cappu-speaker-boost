package com.cappu.audioprobe;

import android.app.Activity;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.widget.TextView;

/**
 * 纯发声测试：不创建任何 AudioEffect，只往扬声器推 440Hz 正弦波。
 * 用于区分“输出通路有问题”还是“效果把声音吃掉了”。
 */
public class ToneOnlyActivity extends Activity {

    static final String TAG = "CAPPU_TONEONLY";
    static final int SR = 48000;
    static final double FREQ = 440.0;
    static final double AMP = 0.25;
    static final long DURATION_MS = 30000;

    private TextView tv;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        tv = new TextView(this);
        tv.setTextSize(24f);
        tv.setText("正在启动…");
        setContentView(tv);

        new Thread(new Runnable() {
            @Override public void run() { play(); }
        }, "tone-only").start();
    }

    private void ui(final String s) {
        runOnUiThread(new Runnable() {
            @Override public void run() { tv.setText(s); }
        });
    }

    private void play() {
        AudioTrack track = null;
        try {
            int min = AudioTrack.getMinBufferSize(
                    SR, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
            Log.i(TAG, "minBuffer=" + min);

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
            Log.i(TAG, "state=" + track.getState()
                    + " playState=" + track.getPlayState());

            short[] buf = new short[2048];
            double step = 2 * Math.PI * FREQ / SR;
            double ph = 0;
            long t0 = SystemClock.elapsedRealtime();
            long lastLog = 0;
            long written = 0;
            int negWrites = 0;

            while (SystemClock.elapsedRealtime() - t0 < DURATION_MS) {
                for (int i = 0; i < 1024; i++) {
                    short v = (short) (Math.sin(ph) * AMP * 32767);
                    buf[i * 2] = v;
                    buf[i * 2 + 1] = v;
                    ph += step;
                    if (ph > 2 * Math.PI) ph -= 2 * Math.PI;
                }
                int n = track.write(buf, 0, buf.length);
                if (n < 0) negWrites++;
                else written += n;

                long el = SystemClock.elapsedRealtime() - t0;
                if (el - lastLog > 3000) {
                    lastLog = el;
                    long remain = (DURATION_MS - el) / 1000;
                    Log.i(TAG, "t=" + el + "ms written=" + written
                            + " head=" + track.getPlaybackHeadPosition()
                            + " negWrites=" + negWrites);
                    ui("正在播放 440Hz 测试音\n剩余 " + remain + " 秒\n\n若仍无声音，\n说明是输出通路问题，\n不是效果的问题");
                }
            }
            Log.i(TAG, "DONE written=" + written + " negWrites=" + negWrites);
            ui("播放结束");
        } catch (Throwable t) {
            Log.e(TAG, "err " + t);
            ui("出错: " + t);
        } finally {
            if (track != null) {
                try { track.stop(); track.release(); } catch (Throwable ignored) {}
            }
        }
    }
}