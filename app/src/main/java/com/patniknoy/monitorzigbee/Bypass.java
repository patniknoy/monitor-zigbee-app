package com.patniknoy.monitorzigbee;

import static com.patniknoy.monitorzigbee.T.t;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * The timer and the 45 minutes bypass of the right light of the bathroom. Node-RED on the Pi does the
 * work, with the two addresses in the README. Asking sends nothing over Zigbee.
 */
class Bypass {

    interface Listener {
        /** What really happened after a swipe. */
        void onBypassSaid(String text);
    }

    static final int KEY_RIGHT = 1;
    static final int KEY_WRONG = 0;
    static final int KEY_NOT_CHECKED = -1;

    private static final int PORT = 1880;
    private static final int TIMEOUT = 2500;
    /*
     * When the Pi is asked. The phone moves the seconds itself between two answers.
     * To go back to 1.0.5: FIRST 700, VERIFIES false, and OFF 15_000.
     */
    static final long FIRST_ASK_MILLIS = 0; // After the light went on or off.
    static final boolean VERIFIES = true; // And once more, because Node-RED may see it a moment later.
    static final long VERIFY_ASK_MILLIS = 2000;
    static final long ON_ASK_MILLIS = 15_000; // The remote can start a bypass without a change of the light.
    static final long OFF_ASK_MILLIS = 60_000; // A change of the light comes by itself.
    private static final long PRESSED_ASK_MILLIS = 1500; // Until the light did something.
    private static final long PATIENCE_MILLIS = 40_000; // After this, an answer is too old.
    private static final long PUMP_HEARD_MILLIS = 10 * 60_000; // The socket said nothing for longer: not sure any more.
    private static final long OFF_PATIENCE_MILLIS = 2 * OFF_ASK_MILLIS + 10_000;
    private static final long JITTER_MILLIS = 400;
    private static final long FIRST_ANSWER_MILLIS = 10_000;
    private static final long PRESS_MILLIS = 17_000; // The Pi tries 3 times, 5 seconds apart.
    /**
     * The Pi turns the light off only after the first minute. It does not tell that time, so it comes
     * from the time left. These are bypassMax and pressOff in your Node-RED flow:
     * change them here too. A second extra, because the answers of the Pi take a moment.
     */
    private static final long BYPASS_MILLIS = 45 * 60_000;
    private static final long FIRST_MILLIS = 61_000;

    private final Store store;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean closed;
    private volatile boolean changed; // The light went on or off, and the Pi was not asked yet.
    private volatile boolean off; // The light, as far as Zigbee2MQTT says.
    private Thread asker;
    private final Runnable ask = this::askChange;

    // Only used on the main thread. Times are in elapsedRealtime.
    private String mode = "";
    private long end;
    private long answered = -PATIENCE_MILLIS * 2;
    private boolean pumpRuns; // As far as Node-RED knows since when.
    private boolean pumpExact; // False: it already ran when Node-RED started.
    private long pumpStart;
    private volatile boolean pressed; // Waits for what the light does.
    private boolean wasBypass;
    private long pressTime;

    Bypass(Store store, Listener listener) {
        this.store = store;
        this.listener = listener;
        String[] last = store.prefs.getString("timer", "").split("\\|");
        long left = last.length < 2 ? 0 : Long.parseLong(last[1]) - System.currentTimeMillis();
        if (left > 0) { // Still running, as far as the phone knows. The first answer comes soon.
            long now = SystemClock.elapsedRealtime();
            mode = last[0];
            end = now + left;
            answered = now - PATIENCE_MILLIS + FIRST_ANSWER_MILLIS;
        }
    }

    /** Remembers the timer for the next start. */
    void save() {
        long now = SystemClock.elapsedRealtime();
        store.prefs.edit().putString("timer", isKnown(now) && end > now
                ? mode + "|" + (System.currentTimeMillis() + end - now) : "").apply();
    }

    void start() {
        if (asker != null || closed) {
            return;
        }
        asker = new Thread(() -> {
            while (!closed) {
                boolean first = changed;
                changed = false;
                StringBuilder text = new StringBuilder();
                long start = SystemClock.elapsedRealtime();
                int code = open(store, "/light-timer", "GET", null, text);
                long now = SystemClock.elapsedRealtime();
                if (code == 200) {
                    main.post(() -> {
                        if (!closed) {
                            answer(text.toString(), now, now - start);
                        }
                    });
                }
                try {
                    Thread.sleep(pressed ? PRESSED_ASK_MILLIS : waitAfter(first, off && code == 200)); // Sooner without an answer.
                } catch (InterruptedException e) {
                    // Closed, or something to ask at once.
                }
            }
        }, "bypass");
        asker.setDaemon(true);
        asker.start();
    }

    void close() {
        closed = true;
        askNow();
    }

    /** How long until the next question. */
    static long waitAfter(boolean first, boolean off) {
        return first && VERIFIES ? VERIFY_ASK_MILLIS : off ? OFF_ASK_MILLIS : ON_ASK_MILLIS;
    }

    /** What Zigbee2MQTT says about the light, and what it said before. After a change the Pi is asked. */
    void light(Boolean on, Boolean before) {
        off = Boolean.FALSE.equals(on);
        change(on, before);
    }

    /** The light went on or off, or the pump started or stopped: then the Pi is asked. */
    void change(Boolean now, Boolean before) {
        if (before != null && !before.equals(now)) {
            main.removeCallbacks(ask);
            main.postDelayed(ask, FIRST_ASK_MILLIS);
        }
    }

    private void askChange() {
        changed = true;
        askNow();
    }

    private void askNow() {
        if (asker != null) {
            asker.interrupt();
        }
    }

    /** Takes over what the Pi said. The answer was on its way for half of the trip time. */
    void answer(String text, long now, long trip) {
        try {
            JSONObject json = new JSONObject(text);
            String newMode = json.getString("mode");
            long newEnd = now + json.getLong("left") - trip / 2;
            // The trip time changes a little each time, which must not make the seconds uneven.
            if (Math.abs(newEnd - end) > JITTER_MILLIS) {
                end = newEnd;
            }
            JSONObject pump = json.optJSONObject("pump"); // Only if pump-time.sh was used on the Pi.
            pumpRuns = pump != null && pump.optBoolean("running") && pump.optLong("heard") < PUMP_HEARD_MILLIS;
            if (pumpRuns) {
                pumpExact = pump.optBoolean("exact");
                long newStart = now - pump.optLong("ran") - trip / 2;
                if (Math.abs(newStart - pumpStart) > JITTER_MILLIS) {
                    pumpStart = newStart;
                }
            }
            mode = newMode;
            answered = now;
        } catch (JSONException e) {
            return; // Not our part of Node-RED.
        }
        followPress(now);
    }

    /** False if Node-RED did not answer lately. */
    boolean isKnown(long now) {
        return now - answered <= (off ? OFF_PATIENCE_MILLIS : PATIENCE_MILLIS);
    }

    boolean isOn(long now) {
        return isKnown(now) && mode.equals("bypass");
    }

    /** How long the pump runs, or -1 if the Pi does not say it. */
    long pumpMillis(long now) {
        return pumpRuns && isKnown(now) ? Math.max(0, now - pumpStart) : -1;
    }

    /** That time as a text. With a > it runs longer than that. */
    String pumpText(long now) {
        long millis = pumpMillis(now);
        return millis < 0 ? "" : (pumpExact ? "" : "> ") + Device.clock(millis);
    }

    /** How long until a swipe can turn it off, or 0 if it can now. */
    long waitLeft(long now) {
        return isOn(now) ? Math.max(0, end - now - (BYPASS_MILLIS - FIRST_MILLIS)) : 0;
    }

    /** What the Pi will do with the light. */
    String word() {
        switch (mode) {
            case "bypass":
                return "Bypass";
            case "countdown":
                return t("OFF in", "MATI dalam");
            case "retry":
                return t("Trying to turn OFF again", "Mencoba mematikan lagi");
            default:
                return "";
        }
    }

    /** And when. */
    String time(long now) {
        return mode.equals("bypass") || mode.equals("countdown") ? Device.clock(end - now + 999) : "";
    }

    /** Presses the button of the light timer. */
    void press() {
        if (pressed) {
            return;
        }
        long wait = waitLeft(SystemClock.elapsedRealtime());
        if (wait > 0) { // Nothing is sent.
            listener.onBypassSaid(t("Too early: wait ", "Terlalu cepat: tunggu ") + (wait + 999) / 1000 + t(" seconds", " detik"));
            return;
        }
        String key = store.bypassKey();
        if (key == null) {
            listener.onBypassSaid(t("Type the bypass key in Settings", "Ketik kunci bypass di Pengaturan"));
            return;
        }
        boolean before = isOn(SystemClock.elapsedRealtime());
        pressed = true;
        pressTime = SystemClock.elapsedRealtime();
        wasBypass = before;
        listener.onBypassSaid("Bathroom...");
        new Thread(() -> {
            int code = open(store, "/light-timer/button", "POST", key, null);
            main.post(() -> {
                if (!closed) {
                    sent(code);
                }
            });
        }).start();
    }

    private void sent(int code) {
        if (code != 200) {
            pressed = false;
            listener.onBypassSaid(code == 403 ? t("The bypass key is wrong", "Kunci bypass salah")
                    : code == 0 ? t("Node-RED does not answer", "Node-RED tidak menjawab")
                    : t("Node-RED has no light timer", "Node-RED tanpa timer lampu"));
            return;
        }
        pressTime = SystemClock.elapsedRealtime();
        askNow();
    }

    /** Says what the light really did. Also called every second, for when no answer comes. */
    void followPress(long now) {
        if (!pressed) {
            return;
        }
        String text = null;
        if (wasBypass && isKnown(now) && mode.equals("off")) {
            text = t("Bathroom OFF", "Bathroom MATI");
        } else if (isOn(now) && !wasBypass) {
            text = t("Bathroom ON ", "Bathroom NYALA ") + (end - now + 59_999) / 60_000 + t(" min", " menit");
        } else if (now - pressTime > PRESS_MILLIS) {
            text = wasBypass ? t("Bathroom is still ON", "Bathroom masih NYALA") : t("Bathroom: no answer", "Bathroom tak menjawab");
        }
        if (text != null) {
            pressed = false;
            listener.onBypassSaid(text);
        }
    }

    /** Asks the Pi if the key is right. Not on the main thread. */
    static int checkKey(Store store) {
        String key = store.bypassKey();
        StringBuilder text = new StringBuilder();
        if (key != null && open(store, "/light-timer", "GET", key, text) == 200) {
            try {
                return new JSONObject(text.toString()).getBoolean("key") ? KEY_RIGHT : KEY_WRONG;
            } catch (JSONException e) {
                // Not our part of Node-RED.
            }
        }
        return KEY_NOT_CHECKED;
    }

    /** Returns the code of the answer, or 0 without one, and adds its text. */
    private static int open(Store store, String path, String method, String key, StringBuilder text) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL("http", store.host(), PORT, path).openConnection();
            connection.setConnectTimeout(TIMEOUT);
            connection.setReadTimeout(TIMEOUT);
            connection.setUseCaches(false);
            connection.setInstanceFollowRedirects(false); // The key goes to the Pi only.
            // A new connection each time, so a press is never sent again on a broken one.
            connection.setRequestProperty("Connection", "close");
            if (key != null) {
                connection.setRequestProperty("X-Key", key);
            }
            if (method.equals("POST")) {
                connection.setDoOutput(true);
                connection.setFixedLengthStreamingMode(0);
                connection.getOutputStream().close();
            }
            int code = connection.getResponseCode();
            if (code == 200 && text != null) {
                try (InputStream in = connection.getInputStream()) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buffer = new byte[1024];
                    for (int count = in.read(buffer); count > 0 && out.size() < 10_000;
                            count = in.read(buffer)) {
                        out.write(buffer, 0, count);
                    }
                    text.append(out.toString("UTF-8"));
                }
            }
            return code;
        } catch (IOException | RuntimeException e) {
            return 0;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }
}
