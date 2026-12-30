package com.patniknoy.monitorzigbee;

import static com.patniknoy.monitorzigbee.T.t;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/** The cards. It is connected only while it is on the screen. */
public class MainActivity extends Activity implements Link.Listener, Card.Listener,
        Bypass.Listener {

    private static final int GAP = 0xFF808080;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Store store;
    private Link link;
    Bypass bypass;
    private Toast toast;
    private TextView status;
    private LinearLayout list;
    private final List<Card> cards = new ArrayList<>();
    private String lastDevices;
    private boolean indonesian; // The language of this screen.
    boolean connected;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            long now = SystemClock.elapsedRealtime();
            tick(now);
            handler.postDelayed(this, 1000 - now % 1000);
        }
    };

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        store = new Store(this);
        T.load(store);
        indonesian = T.indonesian;
        float dp = getResources().getDisplayMetrics().density;

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        status = new TextView(this);
        status.setTextSize(14);
        status.setPadding(Math.round(12 * dp), 0, 0, 0);
        bar.addView(status, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        ImageView settings = new ImageView(this);
        settings.setImageResource(R.drawable.ic_settings);
        settings.setScaleType(ImageView.ScaleType.CENTER);
        settings.setContentDescription(t("Settings", "Pengaturan"));
        settings.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        Bounce.on(settings);
        // The icon has 1.35 dp of space around it: with this width it ends where the cards end.
        bar.addView(settings, new LinearLayout.LayoutParams(Math.round(43 * dp), Math.round(40 * dp)));
        page.addView(bar);

        ScrollView scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        page.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(page);
        say(t("Not connected", "Tidak terhubung"), 0xFF9AA0A6);
    }

    @Override
    protected void onStart() {
        super.onStart();
        T.load(store);
        if (indonesian != T.indonesian) { // Changed in Settings.
            recreate();
            return;
        }
        if (store.isReady()) {
            say(t("Connecting to ", "Menghubungkan ke ") + store.address(), 0xFF9AA0A6);
            link = new Link(store, this);
            bypass = new Bypass(store, this);
        } else {
            say(t("Open Settings to sign in to the Pi", "Buka Pengaturan untuk masuk ke Pi"), 0xFFFFC107);
        }
        tick.run();
    }

    @Override
    protected void onStop() {
        super.onStop();
        handler.removeCallbacks(tick);
        connected = false;
        if (link != null) {
            link.close();
            link = null;
        }
        if (bypass != null) {
            bypass.close();
            bypass = null;
        }
    }

    private void say(String text, int color) {
        status.setText(text);
        status.setTextColor(color);
    }

    // From the link

    @Override
    public void onConnected() {
        connected = true;
        lastDevices = null; // What was seen before may have changed since.
        say(t("Connected to ", "Terhubung ke ") + store.address(), 0xFF2BD49A);
    }

    @Override
    public void onProblem(String text, boolean needsPassword) {
        connected = false;
        say(text, 0xFFFF6B60);
        tick(SystemClock.elapsedRealtime());
    }

    @Override
    public void onNotSent() {
        Toast.makeText(this, t("Not sent: no connection", "Tidak terkirim: tidak ada koneksi"), Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onMessage(String topic, String text, boolean retained) {
        if (!topic.startsWith(store.base() + "/")) {
            return;
        }
        String name = topic.substring(store.base().length() + 1);
        long now = SystemClock.elapsedRealtime();
        try {
            if (name.equals("bridge/devices")) {
                if (!text.equals(lastDevices)) {
                    lastDevices = text;
                    showDevices(Device.parse(text));
                }
            } else if (name.equals("bridge/state")) {
                boolean online = text.contains("online");
                say(online ? t("Connected to ", "Terhubung ke ") + store.address() : t("Zigbee2MQTT is not running", "Zigbee2MQTT tidak berjalan"),
                        online ? 0xFF2BD49A : 0xFFFFC107);
            } else {
                for (Card card : cards) {
                    if (card.device.name.equals(name)) {
                        Device.Switch timed = card.device.timed();
                        Boolean before = timed == null ? null : card.device.isOn(timed);
                        card.device.update(text, retained, now);
                        if (timed != null && bypass != null && before != null
                                && !before.equals(card.device.isOn(timed))) {
                            bypass.askSoon();
                        }
                        card.show(now, connected, bypass);
                    }
                }
            }
        } catch (JSONException e) {
            // One strange message must not stop the rest.
        }
    }

    @Override
    public void onConfigurationChanged(Configuration now) {
        super.onConfigurationChanged(now);
        List<Device> devices = new ArrayList<>();
        for (Card card : cards) {
            devices.add(card.device);
        }
        layOut(devices); // Turned: one or two columns.
    }

    private void layOut(List<Device> devices) {
        cards.clear();
        list.removeAllViews();
        float dp = getResources().getDisplayMetrics().density;
        int gap = Math.round(3 * dp);
        int columns = getResources().getConfiguration().screenWidthDp >= 600 ? 2 : 1;
        list.setBackgroundColor(GAP);
        LinearLayout row = null;
        long now = SystemClock.elapsedRealtime();
        for (int i = 0; i < devices.size(); i++) {
            Device device = devices.get(i);
            Card card = new Card(this, device, this);
            card.setShowsMore(store.showsMore());
            card.show(now, connected, bypass);
            cards.add(card);
            if (device.timed() != null && bypass != null) {
                bypass.start();
            }
            if (i % columns == 0) {
                row = new LinearLayout(this);
                row.setPadding(0, gap, 0, 0);
                list.addView(row);
            }
            LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
            place.leftMargin = i % columns == 0 ? 0 : gap;
            row.addView(card, place);
        }
        if (devices.size() % columns != 0) {
            row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        }
    }

    private void showDevices(List<Device> devices) {
        layOut(devices);
        if (devices.isEmpty()) {
            say(t("Zigbee2MQTT has no devices with a switch", "Zigbee2MQTT tidak punya perangkat dengan sakelar"), 0xFFFFC107);
        }
        if (link == null) {
            return;
        }
        // Their status comes after this list. Subscribing again makes Mosquitto send it again.
        link.subscribe(store.base() + "/+");
        for (Device device : devices) {
            if (device.name.contains("/")) {
                link.subscribe(store.base() + "/" + device.name);
            }
        }
        Link asked = link;
        handler.postDelayed(() -> {
            if (link != asked) {
                return;
            }
            for (Card card : cards) { // Mosquitto had nothing, so ask the device.
                if (card.device.state.length() == 0 && card.device.question() != null) {
                    link.publish(store.base() + "/" + card.device.name + "/get", card.device.question());
                }
            }
        }, 2000);
    }

    /** Once a second: times, and presses without an answer. */
    void tick(long now) {
        if (bypass != null) {
            bypass.followPress(now);
        }
        for (Card card : cards) {
            Device device = card.device;
            for (Device.Switch one : device.switches) {
                if (one.asked != 0 && now - one.asked > Card.PATIENCE_MILLIS) {
                    one.asked = 0;
                    device.silent = true; // The card tells more.
                    Toast.makeText(this, device.title() + t(" does not answer", " tidak menjawab"), Toast.LENGTH_LONG).show();
                }
            }
            card.show(now, connected, bypass);
        }
    }

    // From the cards

    @Override
    public void onSwitch(Device device, Device.Switch one) {
        if (link == null || !connected || one.asked != 0) {
            return;
        }
        one.wanted = Boolean.TRUE.equals(device.isOn(one)) ? one.off : one.on;
        one.asked = SystemClock.elapsedRealtime();
        link.publish(store.base() + "/" + device.name + "/set", Device.setting(one, one.wanted));
        tick(SystemClock.elapsedRealtime());
    }

    @Override
    public void onSwipe() {
        if (bypass != null) {
            bypass.press();
        }
    }

    @Override
    public void onBypassSaid(String text) {
        if (toast != null) {
            toast.cancel(); // The newest one at once.
        }
        toast = Toast.makeText(this, text, Toast.LENGTH_LONG);
        toast.show();
        tick(SystemClock.elapsedRealtime());
    }

    @Override
    public void onDetails(Device device) {
        StringBuilder text = new StringBuilder(device.model);
        if (device.state.has("linkquality")) {
            text.append('\n').append(t("Signal ", "Sinyal ")).append(device.state.opt("linkquality"))
                    .append(t(" of 255, higher is better", " dari 255, makin tinggi makin baik"));
        }
        text.append('\n').append(device.heardText(SystemClock.elapsedRealtime())).append('\n');
        java.util.Iterator<String> keys = device.state.keys();
        TreeSet<String> sorted = new TreeSet<>();
        while (keys.hasNext()) {
            sorted.add(keys.next());
        }
        for (String key : sorted) {
            Object value = device.state.opt(key);
            if (!key.equals("linkquality") && !(value instanceof JSONObject) && value != JSONObject.NULL) {
                text.append('\n').append(key.replace('_', ' ')).append(": ").append(value);
            }
        }
        new AlertDialog.Builder(this).setTitle(device.title()).setMessage(text)
                .setPositiveButton(t("Close", "Tutup"), null).show();
    }
}
