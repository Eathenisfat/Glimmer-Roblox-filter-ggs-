package com.glimmer.filter;

import android.content.Context;
import android.os.Build;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;

/**
 * A short log of what Glimmer did (filter on/off, what app was in front, errors, crashes).
 * Kept in memory and in a small file so it survives a crash. Never leaves the phone unless
 * you copy it yourself.
 */
final class DebugLog {
    private static final int MAX_LINES = 400;
    private static final ArrayDeque<String> lines = new ArrayDeque<>();
    private static final SimpleDateFormat TIME = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US);
    private static final String CRASH_FLAG = "crashed.flag";
    private static File file;
    private static boolean crashHookSet;

    static synchronized void init(Context c) {
        if (file != null) return;
        file = new File(c.getApplicationContext().getFilesDir(), "debug.log");
        try {
            if (file.exists()) {
                for (String l : Files.readAllLines(file.toPath())) add(l);
            }
        } catch (Exception ignored) {
        }
        if (!crashHookSet) {
            crashHookSet = true;
            Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
            Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
                StringWriter sw = new StringWriter();
                e.printStackTrace(new PrintWriter(sw));
                log("CRASH on " + t.getName() + ": " + sw);
                try { new File(c.getApplicationContext().getFilesDir(), CRASH_FLAG).createNewFile(); }
                catch (Exception ignored) { }
                if (prev != null) prev.uncaughtException(t, e);
            });
        }
    }

    static synchronized void log(String msg) {
        if (msg.length() > 3000) msg = msg.substring(0, 3000) + " ...(cut)";
        String line = TIME.format(new Date()) + "  " + msg;
        add(line);
        if (file == null) return;
        try {
            // Rewrite the file now and then so it never grows past MAX_LINES.
            if (file.length() > 256 * 1024) {
                Files.write(file.toPath(), lines);
            } else {
                try (FileWriter w = new FileWriter(file, true)) { w.write(line + "\n"); }
            }
        } catch (Exception ignored) {
        }
    }

    private static void add(String l) {
        lines.addLast(l);
        while (lines.size() > MAX_LINES) lines.removeFirst();
    }

    static synchronized String text() {
        StringBuilder sb = new StringBuilder();
        sb.append("Glimmer debug log\n");
        sb.append("Phone: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(", Android ").append(Build.VERSION.RELEASE).append('\n');
        sb.append("Filter running: ").append(FilterService.isRunning())
                .append(", accessibility on: ").append(FilterAccessibilityService.instance != null).append('\n');
        sb.append("----\n");
        for (String l : lines) sb.append(l).append('\n');
        if (lines.isEmpty()) sb.append("(empty)\n");
        return sb.toString();
    }

    /** True once after a crash, so the app can offer to send a bug report. */
    static synchronized boolean takeCrashFlag(Context c) {
        File f = new File(c.getApplicationContext().getFilesDir(), CRASH_FLAG);
        return f.exists() && f.delete();
    }

    static synchronized void clear() {
        lines.clear();
        if (file != null) file.delete();
    }

    private DebugLog() {}
}
