package com.patniknoy.monitorzigbee;

import static com.patniknoy.monitorzigbee.T.t;

import android.os.Handler;
import android.os.Looper;

import com.jcraft.jsch.Channel;
import com.jcraft.jsch.Session;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Stays connected to Zigbee2MQTT until it is closed. It tells everything on the main thread. */
class Link implements Runnable {

    interface Listener {
        void onConnected();

        void onProblem(String text, boolean needsPassword);

        void onMessage(String topic, String text, boolean retained);

        /** A press could not be sent. */
        void onNotSent();
    }

    private static final long[] WAIT_MILLIS = {1000, 3000, 10_000, 20_000};

    private final Store store;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService sender = Executors.newSingleThreadExecutor();
    private final Thread thread = new Thread(this, "link");
    private volatile boolean closed;
    private volatile Session session;
    private volatile Mqtt mqtt;

    Link(Store store, Listener listener) {
        this.store = store;
        this.listener = listener;
        thread.setDaemon(true);
        thread.start();
    }

    void close() {
        closed = true;
        thread.interrupt();
        sender.execute(() -> { // Not on the main thread, because it uses the network.
            Session now = session;
            if (now != null) {
                now.disconnect();
            }
        });
        sender.shutdown();
    }

    void publish(String topic, String text) {
        sender.execute(() -> {
            Mqtt now = mqtt;
            try {
                if (now == null) {
                    throw new IOException("Not connected");
                }
                now.publish(topic, text);
            } catch (IOException e) {
                tell(listener::onNotSent);
            }
        });
    }

    void subscribe(String topic) {
        sender.execute(() -> {
            Mqtt now = mqtt;
            try {
                if (now != null) {
                    now.subscribe(topic);
                }
            } catch (IOException e) {
                // The connection is gone. The next one subscribes again.
            }
        });
    }

    private void tell(Runnable what) {
        main.post(() -> {
            if (!closed) {
                what.run();
            }
        });
    }

    @Override
    public void run() {
        int failed = 0;
        while (!closed) {
            try {
                session = new Ssh(store).open();
                if (closed) { // While it was connecting.
                    session.disconnect();
                    return;
                }
                Channel tunnel = Ssh.tunnel(session);
                Mqtt fresh = new Mqtt(tunnel.getInputStream(), tunnel.getOutputStream());
                fresh.connect("monitor-" + UUID.randomUUID().toString().substring(0, 12));
                mqtt = fresh;
                failed = 0;
                tell(listener::onConnected);
                String base = store.base();
                fresh.subscribe(base + "/bridge/devices", base + "/bridge/state", base + "/+");
                fresh.listen((topic, text, retained) ->
                        tell(() -> listener.onMessage(topic, text, retained)));
            } catch (Ssh.Problem e) {
                tell(() -> listener.onProblem(e.getMessage(), e.needsPassword));
            } catch (IOException | RuntimeException e) {
                String text = mqtt == null && e.getMessage() != null ? e.getMessage()
                        : t("The connection was lost", "Koneksi terputus");
                tell(() -> listener.onProblem(text, false));
            }
            mqtt = null;
            Session old = session;
            if (old != null) {
                old.disconnect();
            }
            session = null;
            if (closed) {
                return;
            }
            try {
                Thread.sleep(WAIT_MILLIS[Math.min(failed++, WAIT_MILLIS.length - 1)]);
            } catch (InterruptedException e) {
                // Closed.
            }
        }
    }
}
