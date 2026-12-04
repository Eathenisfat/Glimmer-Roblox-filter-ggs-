package com.glimmer.filter;

import android.content.Context;
import android.media.MediaActionSound;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;

/** A short buzz and/or camera-style sound when a screenshot or clip is saved. */
final class Feedback {
    private static MediaActionSound sounds;

    /** Load the sounds ahead of time; the first play after loading can otherwise be silent. */
    static synchronized void preload() {
        try {
            if (sounds == null) {
                sounds = new MediaActionSound();
                sounds.load(MediaActionSound.SHUTTER_CLICK);
                sounds.load(MediaActionSound.STOP_VIDEO_RECORDING);
            }
        } catch (RuntimeException ignored) {
        }
    }

    static void saved(Context c, boolean clip) {
        if (Prefs.vibrate) {
            try {
                VibratorManager vm = c.getSystemService(VibratorManager.class);
                Vibrator v = vm != null ? vm.getDefaultVibrator() : null;
                if (v != null && v.hasVibrator()) {
                    v.vibrate(clip
                            ? VibrationEffect.createWaveform(new long[]{0, 40, 80, 40}, -1)
                            : VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE));
                }
            } catch (RuntimeException ignored) {
            }
        }
        if (Prefs.sound) {
            try {
                preload();
                synchronized (Feedback.class) {
                    if (sounds != null) sounds.play(clip ? MediaActionSound.STOP_VIDEO_RECORDING : MediaActionSound.SHUTTER_CLICK);
                }
            } catch (RuntimeException ignored) {
            }
        }
    }

    private Feedback() {}
}
