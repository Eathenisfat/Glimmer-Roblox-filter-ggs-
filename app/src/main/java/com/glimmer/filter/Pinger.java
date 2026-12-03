package com.glimmer.filter;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;

/** Measures how long it takes to open a connection to Roblox, as a rough ping. */
final class Pinger {
    static volatile int lastMs = -1;

    private static final String HOST = "www.roblox.com";
    private static volatile boolean running;
    private static Thread thread;
    /** Bumped on every start/stop so an old loop that is still waiting can tell it should quit. */
    private static volatile int generation;

    static synchronized void start() {
        if (running) return;
        running = true;
        final int gen = ++generation;
        thread = new Thread(() -> {
            InetAddress addr = null;
            long resolvedAt = 0;
            while (running && gen == generation) {
                try {
                    long now = System.currentTimeMillis();
                    if (addr == null || now - resolvedAt > 60_000) {
                        addr = InetAddress.getByName(HOST);
                        resolvedAt = now;
                    }
                    try (Socket s = new Socket()) {
                        long t0 = System.nanoTime();
                        s.connect(new InetSocketAddress(addr, 443), 2000);
                        lastMs = (int) ((System.nanoTime() - t0) / 1_000_000L);
                    }
                } catch (Exception e) {
                    lastMs = -1;
                    addr = null;
                }
                try { Thread.sleep(3000); } catch (InterruptedException ie) { return; }
            }
        }, "glimmer-ping");
        thread.setDaemon(true);
        thread.start();
    }

    static synchronized void stop() {
        running = false;
        generation++;
        if (thread != null) thread.interrupt();
        thread = null;
        lastMs = -1;
    }

    private Pinger() {}
}
