package com.patniknoy.monitorzigbee;

import static com.patniknoy.monitorzigbee.T.t;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/** The cards. It is connected only while it is on the screen. */
public class MainActivity extends Activity implements Link.Listener, Card.Listener,
        Bypass.Listener {

    private static final int GAP = 0xFF808080;
    private static final int EMPTY = 0xFF22272A; // Where a lifted card was.

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Store store;
    private Link link;
    Bypass bypass;
    private Toast toast;
    private TextView status;
    private ScrollView scroll;
    private LinearLayout list;
    private final List<Card> cards = new ArrayList<>();
    private int columns = 1;
    private Card lifted;
    private Card target; // The lifted card takes its place.
    private float dragX;
    private float dragY;
    private int liftScroll;
    private int scrollStep;
    private String lastDevices;
    private boolean saysConnected;
    private boolean showsName; // Not the address.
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

    /** Scrolls while a lifted card is held near the top or the bottom. */
    private final Runnable scrolling = new Runnable() {
        @Override
        public void run() {
            if (lifted != null && scrollStep != 0) {
                scroll.scrollBy(0, scrollStep);
                follow();
                handler.postDelayed(this, 16);
            }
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
        status.setTextSize(15);
        status.setPadding(Math.round(12 * dp), 0, 0, 0);
        status.setOnClickListener(v -> switchName());
        status.setMinimumHeight(Math.round(46 * dp));
        status.setGravity(Gravity.CENTER_VERTICAL);
        fitStatus();
        bar.addView(status);
        ImageView settings = new ImageView(this);
        settings.setImageResource(R.drawable.ic_settings);
        int around = Math.round(7 * dp); // The icon is 32 dp, and what a finger can hit is 46 dp.
        settings.setPadding(around, around, around, around);
        settings.setContentDescription(t("Settings", "Pengaturan"));
        settings.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        Bounce.on(settings);
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(Math.round(46 * dp), Math.round(46 * dp));
        // Two spaces after the text. The icon has 8.8 dp of its own room at the left.
        place.leftMargin = Math.round(status.getPaint().measureText("  ") - 8.8f * dp);
        bar.addView(settings, place);
        page.addView(bar);

        scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setClipChildren(false); // A lifted card moves over the others.
        scroll.addView(list);
        page.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(page);
        say(t("Not connected", "Tidak terhubung"), 0xFF9AA0A6);
    }

    @Override
    protected void onStart() {
        super.onStart();
        scroll.setFillViewport(store.fits()); // The cards share the display. If that is too tight, it scrolls.
        T.load(store);
        if (indonesian != T.indonesian) { // Changed in Settings.
            recreate();
            return;
        }
        if (!cards.isEmpty()) {
            layOut(store.sorted(devices())); // Something may have changed in Settings.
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

    /** Keeps room for the settings icon behind a long text. */
    private void fitStatus() {
        int wide = getResources().getConfiguration().screenWidthDp;
        status.setMaxWidth(Math.round((wide - 56) * getResources().getDisplayMetrics().density));
    }

    private void sayConnected() {
        String name = showsName ? store.hostname() : null;
        say(t("Connected to ", "Terhubung ke ") + (name == null ? store.address() : name), 0xFF2BD49A);
        saysConnected = true;
    }

    /** A tap on the address shows the name of the Pi, and another tap the address again. */
    private void switchName() {
        if (!saysConnected) {
            return;
        }
        if (showsName || store.hostname() != null) {
            showsName = !showsName;
            sayConnected();
            return;
        }
        String host = store.host();
        new Thread(() -> { // The Pi did not tell it yet, so ask the router.
            String found = null;
            try {
                found = InetAddress.getByName(host).getCanonicalHostName();
            } catch (IOException e) {
                // Then it has no name.
            }
            String name = found == null || found.equals(host) ? null : found.split("\\.")[0];
            handler.post(() -> {
                if (name == null) {
                    Toast.makeText(this, t("The name of the Pi is not known", "Nama Pi tidak diketahui"),
                            Toast.LENGTH_SHORT).show();
                } else if (saysConnected) {
                    store.setHostname(name);
                    showsName = true;
                    sayConnected();
                }
            });
        }).start();
    }

    private void say(String text, int color) {
        saysConnected = false;
        status.setText(text);
        status.setTextColor(color);
    }

    // From the link

    @Override
    public void onConnected() {
        connected = true;
        lastDevices = null; // What was seen before may have changed since.
        sayConnected();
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
                if (online) {
                    sayConnected();
                } else {
                    say(t("Zigbee2MQTT is not running", "Zigbee2MQTT tidak berjalan"), 0xFFFFC107);
                }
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
        fitStatus();
        layOut(devices()); // Another size: a tablet has two columns.
    }

    private List<Device> devices() {
        List<Device> devices = new ArrayList<>();
        for (Card card : cards) {
            devices.add(card.device);
        }
        return devices;
    }

    private void layOut(List<Device> devices) {
        cards.clear();
        list.removeAllViews();
        lifted = null;
        target = null;
        float dp = getResources().getDisplayMetrics().density;
        int gap = Math.round(3 * dp);
        columns = getResources().getConfiguration().screenWidthDp >= 600 ? 2 : 1;
        LinearLayout row = null;
        long now = SystemClock.elapsedRealtime();
        for (int i = 0; i < devices.size(); i++) {
            Device device = devices.get(i);
            Card card = new Card(this, device, this);
            card.setShowsMore(store.showsMore());
            card.setMovable(store.moves());
            card.show(now, connected, bypass);
            cards.add(card);
            if (device.timed() != null && bypass != null) {
                bypass.start();
            }
            if (i % columns == 0) {
                row = new LinearLayout(this);
                row.setPadding(0, gap, 0, 0);
                row.setClipChildren(false);
                row.setClipToPadding(false);
                row.setOutlineProvider(null); // Only a lifted card has a shadow.
                row.setBackgroundColor(GAP); // The line above the cards, and the one between them.
                list.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1));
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
        layOut(store.sorted(devices));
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

    // Moving a card

    @Override
    public boolean onLift(Card card) {
        if (lifted != null || cards.size() < 2) {
            return false;
        }
        lifted = card;
        dragX = 0;
        dragY = 0;
        scrollStep = 0;
        liftScroll = scroll.getScrollY();
        View row = (View) card.getParent();
        LayerDrawable back = new LayerDrawable(new Drawable[] {new ColorDrawable(GAP), new ColorDrawable(EMPTY)});
        back.setLayerInset(1, card.getLeft(), card.getTop(),
                row.getWidth() - card.getRight(), row.getHeight() - card.getBottom());
        row.setBackground(back);
        row.setTranslationZ(1); // Over the other rows.
        return true;
    }

    @Override
    public void onDrag(Card card, float dx, float dy, float fingerY) {
        dragX = columns == 1 ? 0 : dx;
        dragY = dy;
        follow();
        float dp = getResources().getDisplayMetrics().density;
        int[] place = new int[2];
        scroll.getLocationOnScreen(place);
        int step = fingerY < place[1] + 50 * dp ? Math.round(-6 * dp)
                : fingerY > place[1] + scroll.getHeight() - 50 * dp ? Math.round(6 * dp) : 0;
        if (step != scrollStep) {
            scrollStep = step;
            handler.removeCallbacks(scrolling);
            handler.post(scrolling);
        }
    }

    /** Puts the lifted card below the finger, and marks the nearest place. */
    private void follow() {
        lifted.setTranslationX(dragX);
        lifted.setTranslationY(dragY + scroll.getScrollY() - liftScroll);
        Card nearest = null;
        double least = Double.MAX_VALUE;
        for (Card card : cards) {
            double away = Math.hypot(middleX(card) - middleX(lifted) - lifted.getTranslationX(),
                    middleY(card) - middleY(lifted) - lifted.getTranslationY());
            if (away < least) {
                least = away;
                nearest = card;
            }
        }
        mark(nearest == lifted ? null : nearest);
    }

    private static float middleX(Card card) {
        return card.getLeft() + card.getWidth() / 2f;
    }

    private static float middleY(Card card) {
        return ((View) card.getParent()).getTop() + card.getTop() + card.getHeight() / 2f;
    }

    private void mark(Card card) {
        if (card == target) {
            return;
        }
        if (target != null) {
            target.setTarget(false);
        }
        target = card;
        if (target != null) {
            target.setTarget(true);
        }
    }

    @Override
    public void onDrop(Card card, boolean stopped) {
        if (card != lifted) {
            return;
        }
        handler.removeCallbacks(scrolling);
        int to = stopped || target == null ? -1 : cards.indexOf(target);
        mark(null);
        lifted = null;
        if (to < 0) { // Back to its own place.
            View row = (View) card.getParent();
            card.animate().translationX(0).translationY(0).withEndAction(() -> {
                if (card != lifted) {
                    row.setTranslationZ(0);
                    row.setBackgroundColor(GAP);
                }
            });
            return;
        }
        List<Device> devices = devices();
        devices.remove(card.device);
        devices.add(to, card.device);
        store.setOrder(devices);
        handler.post(() -> { // After this touch, because the cards are made again.
            layOut(devices);
            Card moved = cards.get(to);
            moved.setScaleX(0.95f);
            moved.setScaleY(0.95f);
            moved.animate().scaleX(1).scaleY(1).setDuration(350).setInterpolator(new OvershootInterpolator(4));
        });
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
