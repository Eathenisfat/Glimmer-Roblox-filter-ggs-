package com.glimmer.filter;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import java.util.Arrays;

/** Builds a bug report (phone info, settings, debug log) and shares it as text. */
final class BugReport {
    /** Keep the report small enough to paste anywhere. */
    private static final int MAX_LOG_CHARS = 60_000;

    static String build(Context c) {
        StringBuilder sb = new StringBuilder();
        sb.append("Glimmer bug report\n");
        try {
            sb.append("Version: ").append(c.getPackageManager()
                    .getPackageInfo(c.getPackageName(), 0).versionName).append('\n');
        } catch (PackageManager.NameNotFoundException ignored) {
        }
        sb.append("Theme: ").append(Theme.NAMES[Prefs.themeMode(c)]).append('\n');
        sb.append("Sliders: ").append(Arrays.toString(Prefs.progress)).append('\n');
        sb.append("Quality: ").append(Prefs.QUALITY_NAMES[Prefs.quality])
                .append(", clips ").append(Prefs.clip ? "on" : "off")
                .append(" (").append(Prefs.CLIP_RES_NAMES[Prefs.clipRes]).append(' ')
                .append(Prefs.CLIP_FPS[Prefs.clipFpsIdx]).append(" FPS, ").append(Prefs.clipSecs).append(" s)")
                .append(", saver ").append(Prefs.saver ? "on" : "off")
                .append(", smart saver ").append(Prefs.smart ? "on" : "off").append('\n');
        sb.append("Smart picture: autoBrightness ").append(Prefs.autoExposure).append('/').append(Prefs.autoExposureAmt)
                .append(", liftDark ").append(Prefs.localContrast).append('/').append(Prefs.localContrastAmt)
                .append(", autoLook ").append(Prefs.autoLook).append('/').append(Prefs.autoLookAmt)
                .append(", edges ").append(Prefs.edgeSmooth)
                .append(", colorLook ").append(Prefs.lutOn).append(" look ").append(Prefs.lutLook).append('/').append(Prefs.lutAmt)
                .append(", colorBlind ").append(Prefs.colorBlindOn).append(" mode ").append(Prefs.colorBlindMode).append('/').append(Prefs.colorBlindAmt)
                .append(", visibility ").append(Prefs.visibilityBoost).append('/').append(Prefs.visibilityAmt)
                .append("\nPerformance: stutterDetails ").append(Prefs.stutterOn)
                .append(", 1%lowItem ").append(Prefs.hudItem[Prefs.HUD_LOW_FPS])
                .append(", batteryLeftItem ").append(Prefs.hudItem[7])
                .append(", heatPrediction ").append(Prefs.heatPredict)
                .append(" (trim level ").append(Saver.trimLevel).append(')')
                .append("\nv1.0: crashSafe ").append(Prefs.crashSafe ? "on" : "off")
                .append(", heatPrint ").append(Prefs.heatPrint)
                .append(", stutterCause ").append(Prefs.stutterCause)
                .append(", batteryCost ").append(Prefs.batteryCost)
                .append(", motionSharp ").append(Prefs.motionSharp).append('/').append(Prefs.motionSharpAmt)
                .append(", wifiMemory ").append(Prefs.wifiMemory).append(" (mode ").append(Prefs.wifiMode).append(')')
                .append("\nLast lag check: ").append(LagCheck.lastHeadline.isEmpty() ? "(none)" : LagCheck.lastHeadline)
                .append("\nSaver line: ").append(Saver.reason.isEmpty() ? "(none)" : Saver.reason)
                .append(", heavy effects ").append(Saver.heavyOn ? "on" : "OFF").append('\n');
        sb.append("Android SDK ").append(Build.VERSION.SDK_INT).append('\n');
        String log = DebugLog.text();
        if (log.length() > MAX_LOG_CHARS) {
            log = "(older lines cut)\n" + log.substring(log.length() - MAX_LOG_CHARS);
        }
        sb.append(log);
        return sb.toString();
    }

    /** Opens the share sheet with the report. Nothing is sent until you pick an app. */
    static void share(Activity a) {
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, "Glimmer bug report")
                .putExtra(Intent.EXTRA_TEXT, build(a));
        a.startActivity(Intent.createChooser(send, "Send bug report"));
    }

    private BugReport() {}
}
