package com.glimmer.filter;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioPlaybackCaptureConfiguration;
import android.media.AudioRecord;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.media.projection.MediaProjection;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.view.Surface;

import java.nio.ByteBuffer;
import java.util.ArrayList;

/**
 * Keeps the last few minutes of filtered video plus Roblox's own audio (never the microphone)
 * as encoded data in memory, and writes the most recent stretch to an MP4 on request.
 */
final class ClipRecorder {

    interface Result { void done(String message); }

    static volatile ClipRecorder current;

    private static final class Sample {
        final byte[] data;
        final long ptsUs;
        final int flags;
        Sample(byte[] d, long p, int f) { data = d; ptsUs = p; flags = f; }
    }

    private static final int RATE = 48000;

    /** The encoder's input surface; the renderer draws into it. Null while unavailable. */
    volatile Surface videoSurface;
    volatile int encW, encH;
    volatile boolean hasAudio;

    private final Object lock = new Object();
    private final ArrayList<Sample> video = new ArrayList<>();
    private final ArrayList<Sample> audio = new ArrayList<>();
    private volatile MediaFormat videoFormat, audioFormat;
    private final long windowUs;
    private volatile boolean running = true;

    private MediaCodec venc;
    private Surface vInput;
    private Thread vThread;
    private MediaCodec aenc;
    private AudioRecord rec;
    private Thread aThread;

    ClipRecorder(int seconds) {
        windowUs = (seconds + 3) * 1_000_000L;
    }

    // ---------------------------------------------------------------- audio

    /** Roblox's own sound only: playback capture limited to the Roblox app's uid. */
    void startAudio(Context ctx, MediaProjection projection) throws Exception {
        if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            throw new IllegalStateException("audio permission not granted; clips will have no sound");
        }
        int uid = ctx.getPackageManager().getApplicationInfo(Prefs.TARGET_PACKAGE, 0).uid;
        AudioPlaybackCaptureConfiguration cfg = new AudioPlaybackCaptureConfiguration.Builder(projection)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .addMatchingUid(uid)
                .build();
        AudioFormat af = new AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(RATE)
                .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
                .build();
        int min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT);
        rec = new AudioRecord.Builder()
                .setAudioPlaybackCaptureConfig(cfg)
                .setAudioFormat(af)
                .setBufferSizeInBytes(Math.max(min, 4096) * 4)
                .build();

        MediaFormat f = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, RATE, 2);
        f.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
        f.setInteger(MediaFormat.KEY_BIT_RATE, 128_000);
        f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384);
        aenc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
        aenc.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
        aenc.start();
        rec.startRecording();
        hasAudio = true;

        aThread = new Thread(this::audioLoop, "glimmer-audio");
        aThread.start();
    }

    private void audioLoop() {
        byte[] buf = new byte[4096];
        MediaCodec.BufferInfo bi = new MediaCodec.BufferInfo();
        long frames = 0;
        long anchorUs = -1;
        try {
            while (running) {
                int n = rec.read(buf, 0, buf.length);
                if (n <= 0) { Thread.sleep(5); continue; }
                if (anchorUs < 0) anchorUs = System.nanoTime() / 1000 - (long) (n / 4) * 1_000_000L / RATE;
                int in = aenc.dequeueInputBuffer(10_000);
                if (in >= 0) {
                    ByteBuffer ib = aenc.getInputBuffer(in);
                    ib.clear();
                    ib.put(buf, 0, n);
                    aenc.queueInputBuffer(in, 0, n, anchorUs + frames * 1_000_000L / RATE, 0);
                    frames += n / 4;
                }
                drainAudio(bi);
            }
        } catch (Exception e) {
            hasAudio = false;
        }
    }

    private void drainAudio(MediaCodec.BufferInfo bi) {
        while (true) {
            int o = aenc.dequeueOutputBuffer(bi, 0);
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                audioFormat = aenc.getOutputFormat();
            } else if (o >= 0) {
                if ((bi.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && bi.size > 0) {
                    ByteBuffer b = aenc.getOutputBuffer(o);
                    byte[] d = new byte[bi.size];
                    b.position(bi.offset);
                    b.limit(bi.offset + bi.size);
                    b.get(d);
                    synchronized (lock) {
                        audio.add(new Sample(d, bi.presentationTimeUs, bi.flags));
                        while (!audio.isEmpty() && audio.get(0).ptsUs < bi.presentationTimeUs - windowUs) audio.remove(0);
                    }
                }
                aenc.releaseOutputBuffer(o, false);
            } else {
                break;
            }
        }
    }

    // ---------------------------------------------------------------- video

    /** Called on the GL thread when the overlay size is known or changes. */
    synchronized void onSize(int srcW, int srcH) {
        if (!running) return;
        float scale = Math.min(1f, 1280f / Math.max(srcW, srcH));
        int w = ((int) (srcW * scale)) & ~1;
        int h = ((int) (srcH * scale)) & ~1;
        if (venc != null && w == encW && h == encH) return;
        stopVideo();
        try {
            MediaFormat f = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h);
            f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
            f.setInteger(MediaFormat.KEY_BIT_RATE, 5_000_000);
            f.setInteger(MediaFormat.KEY_FRAME_RATE, 60);
            f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);
            MediaCodec c = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
            c.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            vInput = c.createInputSurface();
            c.start();
            venc = c;
            encW = w;
            encH = h;
            synchronized (lock) { video.clear(); }
            vThread = new Thread(() -> videoLoop(c), "glimmer-video");
            vThread.start();
            videoSurface = vInput;
        } catch (Exception e) {
            DebugLog.log("Clip video encoder failed (" + w + "x" + h + "): " + e);
            fail();
        }
    }

    private void videoLoop(MediaCodec c) {
        MediaCodec.BufferInfo bi = new MediaCodec.BufferInfo();
        try {
            while (running && venc == c) {
                int o = c.dequeueOutputBuffer(bi, 10_000);
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    videoFormat = c.getOutputFormat();
                } else if (o >= 0) {
                    if ((bi.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && bi.size > 0) {
                        ByteBuffer b = c.getOutputBuffer(o);
                        byte[] d = new byte[bi.size];
                        b.position(bi.offset);
                        b.limit(bi.offset + bi.size);
                        b.get(d);
                        addVideo(new Sample(d, bi.presentationTimeUs, bi.flags));
                    }
                    c.releaseOutputBuffer(o, false);
                }
            }
        } catch (Exception ignored) {
            // encoder was stopped
        }
    }

    private void addVideo(Sample s) {
        synchronized (lock) {
            video.add(s);
            long cutoff = s.ptsUs - windowUs;
            while (!video.isEmpty() && video.get(0).ptsUs < cutoff) video.remove(0);
            while (!video.isEmpty() && (video.get(0).flags & MediaCodec.BUFFER_FLAG_KEY_FRAME) == 0) video.remove(0);
        }
    }

    private void stopVideo() {
        MediaCodec c = venc;
        venc = null;
        videoSurface = null;
        if (vThread != null) {
            try { vThread.join(500); } catch (InterruptedException ignored) {}
            vThread = null;
        }
        if (c != null) {
            try { c.stop(); } catch (RuntimeException ignored) {}
            c.release();
        }
        if (vInput != null) { vInput.release(); vInput = null; }
    }

    void fail() {
        videoSurface = null;
    }

    /** Roblox left the screen: drop the old footage so a clip never contains a gap. */
    void reset() {
        synchronized (lock) { video.clear(); audio.clear(); }
    }

    void requestKeyFrame() {
        MediaCodec c = venc;
        if (c == null) return;
        try {
            Bundle b = new Bundle();
            b.putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0);
            c.setParameters(b);
        } catch (RuntimeException ignored) {}
    }

    synchronized void stop() {
        running = false;
        videoSurface = null;
        stopVideo();
        if (aThread != null) {
            try { aThread.join(500); } catch (InterruptedException ignored) {}
            aThread = null;
        }
        if (rec != null) {
            try { rec.stop(); } catch (RuntimeException ignored) {}
            rec.release();
            rec = null;
        }
        if (aenc != null) {
            try { aenc.stop(); } catch (RuntimeException ignored) {}
            aenc.release();
            aenc = null;
        }
        if (current == this) current = null;
    }

    // ---------------------------------------------------------------- saving

    /** @param trimUs how far back from "now" the clip should end (0 = right up to the latest frame). */
    void save(Context ctx, int seconds, long trimUs, Result cb) {
        Context app = ctx.getApplicationContext();
        new Thread(() -> {
            String msg;
            try {
                msg = doSave(app, seconds, trimUs);
            } catch (Exception e) {
                msg = "Couldn't save the clip: " + e.getMessage();
            }
            cb.done(msg);
        }, "glimmer-clip").start();
    }

    private String doSave(Context ctx, int seconds, long trimUs) throws Exception {
        ArrayList<Sample> v, a;
        synchronized (lock) {
            v = new ArrayList<>(video);
            a = new ArrayList<>(audio);
        }
        MediaFormat vf = videoFormat, af = audioFormat;
        if (vf == null || v.isEmpty()) return "Nothing recorded yet. Play for a few seconds first.";

        long newest = v.get(v.size() - 1).ptsUs;
        long last = newest - Math.max(0, trimUs);
        int endIdx = -1;
        for (int i = 0; i < v.size(); i++) if (v.get(i).ptsUs <= last) endIdx = i;
        if (endIdx < 0) { endIdx = v.size() - 1; last = newest; } // not enough footage to trim
        last = v.get(endIdx).ptsUs;
        long target = last - seconds * 1_000_000L;
        int start = -1;
        for (int i = 0; i <= endIdx; i++) {
            Sample s = v.get(i);
            if ((s.flags & MediaCodec.BUFFER_FLAG_KEY_FRAME) == 0) continue;
            if (s.ptsUs <= target) start = i;
            else { if (start < 0) start = i; break; }
        }
        if (start < 0) return "Nothing recorded yet. Play for a few seconds first.";
        long startPts = v.get(start).ptsUs;

        int ai = 0;
        while (ai < a.size() && a.get(ai).ptsUs < startPts) ai++;
        int aEnd = ai;
        while (aEnd < a.size() && a.get(aEnd).ptsUs <= last) aEnd++;
        boolean withAudio = af != null && ai < aEnd;

        Uri uri = MediaOut.createVideo(ctx);
        if (uri == null) return "Couldn't create the video file.";
        try {
            try (ParcelFileDescriptor pfd = ctx.getContentResolver().openFileDescriptor(uri, "rw")) {
                MediaMuxer m = new MediaMuxer(pfd.getFileDescriptor(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
                int vt = m.addTrack(vf);
                int at = withAudio ? m.addTrack(af) : -1;
                m.start();
                MediaCodec.BufferInfo bi = new MediaCodec.BufferInfo();
                int vi = start;
                while (vi <= endIdx || (at >= 0 && ai < aEnd)) {
                    boolean takeV = vi <= endIdx
                            && (at < 0 || ai >= aEnd || v.get(vi).ptsUs <= a.get(ai).ptsUs);
                    Sample s = takeV ? v.get(vi++) : a.get(ai++);
                    bi.set(0, s.data.length, Math.max(0, s.ptsUs - startPts), s.flags);
                    m.writeSampleData(takeV ? vt : at, ByteBuffer.wrap(s.data), bi);
                }
                m.stop();
                m.release();
            }
            MediaOut.publish(ctx, uri);
        } catch (Exception e) {
            MediaOut.discard(ctx, uri);
            throw e;
        }
        long secs = (last - startPts) / 1_000_000L;
        return "Saved the last " + secs + "s to Movies/Glimmer" + (withAudio ? "" : " (no sound)");
    }
}
