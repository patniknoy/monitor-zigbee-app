package com.patniknoy.monitorzigbee;

import static com.patniknoy.monitorzigbee.T.t;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/** The cards. It is connected only while it is on the screen, and a moment longer. */
public class MainActivity extends Activity implements Link.Listener, Card.Listener, Board.Listener,
        Bypass.Listener {

    /** A problem that may pass by itself is only shown after this time. */
    static final long PATIENCE_MILLIS = 10_000;
    /** So that coming back from Settings does not have to connect again. */
    private static final long LINGER_MILLIS = 10_000;
    private static final long POP_MILLIS = 3500;
    private static final int GRAY = 0xFF9AA0A6;
    private static final int TEAL = 0xFF2BD49A;
    private static final int YELLOW = 0xFFFFC107;
    private static final int RED = 0xFFFF6B60;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Store store;
    private Link link;
    private String connection; // What the link was made for.
    Bypass bypass;
    private Label status;
    private Label pop;
    private GlowScroll scroll;
    private ImageView reset;
    private Board board;
    private String lastDevices;
    private boolean saysConnected;
    private boolean showsName; // Not the address.
    private boolean indonesian; // The language of this screen.
    boolean connected;
    private String problem;
    private long waitsSince;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            long now = SystemClock.elapsedRealtime();
            tick(now);
            handler.postDelayed(this, 1000 - now % 1000);
        }
    };
    private final Runnable closing = this::disconnect;
    private final Runnable popAway = () -> pop.animate().alpha(0).setDuration(250)
            .withEndAction(() -> pop.setVisibility(View.GONE));

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        store = new Store(this);
        T.load(store);
        indonesian = T.indonesian;

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setClipChildren(false);
        bar.setPadding(px(12), 0, 0, 0);
        status = new Label(this, Label.LEFT, 15);
        status.setOnClickListener(v -> switchName());
        fitStatus();
        bar.addView(status, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(46)));
        ImageView settings = new ImageView(this);
        settings.setImageResource(R.drawable.ic_settings);
        int around = px(7); // The icon is 32 dp, and what a finger can hit is 46 dp.
        settings.setPadding(around, around, around, around);
        settings.setContentDescription(t("Settings", "Pengaturan"));
        settings.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP))); // Once, also after a double tap.
        Bounce.on(settings);
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(px(46), px(46));
        // Two spaces after the text. The icon has 8.8 dp of its own room at the left.
        place.leftMargin = Math.round(status.getPaint().measureText("  ")) - px(8.8f);
        bar.addView(settings, place);
        bar.addView(new View(this), new LinearLayout.LayoutParams(0, 0, 1));
        reset = new ImageView(this); // As big as the settings icon, and ends where the boxes below it end.
        reset.setImageResource(R.drawable.ic_reset);
        reset.setPadding(px(6.8f), around, px(46) - px(6.8f) - px(32), around);
        reset.setContentDescription(t("Put the cards back in the usual order", "Kembalikan urutan kartu"));
        reset.setOnClickListener(v -> {
            store.forgetOrder();
            board.setOrder(store.sorted(devices()), true);
            showReset();
            pop(t("Cards are back in the usual order", "Kartu kembali ke urutan biasa"));
        });
        Bounce.on(reset);
        LinearLayout.LayoutParams end = new LinearLayout.LayoutParams(px(46), px(46));
        end.leftMargin = -px(8);
        bar.addView(reset, end);
        page.addView(bar);

        scroll = new GlowScroll(this);
        board = new Board(this, this);
        scroll.addView(board);
        page.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        FrameLayout all = new FrameLayout(this);
        all.addView(page);
        pop = new Label(this, Label.CENTER, 18);
        pop.setTextColor(0xFFFFFFFF);
        pop.setVisibility(View.GONE);
        pop.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        GradientDrawable box = new GradientDrawable();
        box.setColor(0xFF3A4045);
        box.setStroke(px(1), GRAY);
        box.setCornerRadius(px(24));
        pop.setBackground(box);
        FrameLayout.LayoutParams low = new FrameLayout.LayoutParams(0, px(47), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        low.bottomMargin = px(20);
        all.addView(pop, low);
        setContentView(all);

        say(t("Not connected", "Tidak terhubung"), GRAY);
        if (store.isReady()) {
            showCards(store.cards()); // The last ones, until the Pi answers.
        }
    }

    private int px(float size) {
        return Math.round(size * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onStart() {
        super.onStart();
        handler.removeCallbacks(closing);
        T.load(store);
        if (indonesian != T.indonesian) { // Changed in Settings.
            recreate();
            return;
        }
        scroll.setFillViewport(store.fits()); // The cards share the display. If that is too tight, it scrolls.
        board.setMovable(store.moves());
        for (Card card : board.cards()) {
            card.choose(store.showsMore());
        }
        board.setOrder(store.sorted(devices()), false);
        showReset();
        if (link != null && !store.connection().equals(connection)) {
            disconnect();
        }
        if (!store.isReady()) {
            say(t("Open Settings to sign in", "Buka Pengaturan untuk masuk"), YELLOW);
        } else if (link == null) {
            connection = store.connection();
            problem = null;
            waitsSince = SystemClock.elapsedRealtime();
            sayConnecting();
            link = new Link(store, this);
            bypass = new Bypass(store, this);
            startTimer();
        }
        tick.run();
    }

    @Override
    protected void onStop() {
        super.onStop();
        handler.removeCallbacks(tick);
        remember();
        handler.postDelayed(closing, LINGER_MILLIS);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        disconnect();
        handler.removeCallbacksAndMessages(null);
    }

    private void remember() {
        if (link != null && !board.cards().isEmpty()) {
            store.saveCards(devices());
            if (bypass != null) {
                bypass.save();
            }
        }
    }

    private void disconnect() {
        handler.removeCallbacks(closing);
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

    /** Keeps room for both icons behind a long text. */
    private void fitStatus() {
        status.setMaxWidth(px(getResources().getConfiguration().screenWidthDp - 12 - 46 - 38));
    }

    /** The icon is only there after the user moved a card. */
    private void showReset() {
        reset.setVisibility(store.hasOrder() ? View.VISIBLE : View.INVISIBLE);
    }

    private void sayConnected() {
        String name = showsName ? store.hostname() : null;
        say(t("Connected to ", "Terhubung ke ") + (name == null ? store.address() : name), TEAL);
        saysConnected = true;
    }

    private void sayConnecting() {
        say(t("Connecting to ", "Menghubungkan ke ") + store.address(), GRAY);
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
                    pop(t("The name of the Pi is not known", "Nama Pi tidak diketahui"));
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
        status.show(text);
        status.setTextColor(color);
    }

    /** A message over the cards for a moment. It moves nothing. */
    void pop(String text) {
        handler.removeCallbacks(popAway);
        pop.setText(text);
        ViewGroup.LayoutParams size = pop.getLayoutParams();
        size.width = Math.min(px(getResources().getConfiguration().screenWidthDp - 16),
                Math.round(Label.ink(pop.getPaint(), text).width()) + px(44));
        pop.setLayoutParams(size);
        if (pop.getVisibility() != View.VISIBLE) {
            pop.setAlpha(0);
            pop.setVisibility(View.VISIBLE);
        }
        pop.animate().alpha(1).setDuration(150).withEndAction(null);
        handler.postDelayed(popAway, POP_MILLIS);
    }

    // From the link

    @Override
    public void onConnected() {
        connected = true;
        problem = null;
        lastDevices = null; // What was seen before may have changed since.
        sayConnected();
        tick(SystemClock.elapsedRealtime());
    }

    @Override
    public void onProblem(String text, boolean needsPassword) {
        long now = SystemClock.elapsedRealtime();
        if (connected) {
            waitsSince = now;
        }
        connected = false;
        problem = text;
        if (needsPassword) { // Waiting does not help.
            waitsSince = now - PATIENCE_MILLIS;
        }
        if (!isLate(now)) {
            sayConnecting();
        }
        tick(now);
    }

    private boolean isLate(long now) {
        return problem != null && now - waitsSince >= PATIENCE_MILLIS;
    }

    @Override
    public void onNotSent() {
        pop(t("Not sent: no connection", "Tidak terkirim: tidak ada koneksi"));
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
                    say(t("Zigbee2MQTT is not running", "Zigbee2MQTT tidak berjalan"), YELLOW);
                }
            } else {
                for (Card card : board.cards()) {
                    if (card.device.name.equals(name)) {
                        Device.Switch timed = card.device.timed();
                        Boolean before = timed == null ? null : card.device.isOn(timed);
                        Boolean ran = card.device.isMotor() ? card.device.isRunning() : null;
                        card.device.update(text, retained, now);
                        if (timed != null && bypass != null) {
                            bypass.light(card.device.isOn(timed), before);
                        }
                        if (card.device.isMotor() && bypass != null) {
                            bypass.change(card.device.isRunning(), ran);
                        }
                        show(card, now);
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
    }

    private List<Device> devices() {
        List<Device> devices = new ArrayList<>();
        for (Card card : board.cards()) {
            devices.add(card.device);
        }
        return devices;
    }

    private void showCards(List<Device> devices) {
        List<Card> cards = new ArrayList<>();
        long now = SystemClock.elapsedRealtime();
        for (Device device : devices) {
            Card card = new Card(this, device, this);
            card.choose(store.showsMore());
            show(card, now);
            cards.add(card);
        }
        board.setCards(cards);
        startTimer();
    }

    private void startTimer() {
        for (Card card : board.cards()) {
            if (card.device.timed() != null && bypass != null) {
                bypass.light(card.device.isOn(card.device.timed()), null);
                bypass.start();
            } else if (card.device.isMotor() && bypass != null) {
                bypass.start();
            }
        }
    }

    private void show(Card card, long now) {
        card.show(now, connected, isLate(now) || link == null ? 0.5f : 0.65f, bypass);
    }

    /** The same devices as the cards show now? Then they stay, and nothing flickers. */
    private boolean isShown(List<Device> devices) {
        List<Card> cards = board.cards();
        if (devices.size() != cards.size()) {
            return false;
        }
        for (int i = 0; i < devices.size(); i++) {
            if (!devices.get(i).save(false).toString().equals(cards.get(i).device.save(false).toString())) {
                return false;
            }
        }
        return true;
    }

    private void showDevices(List<Device> found) {
        List<Device> devices = store.sorted(found);
        boolean same = isShown(devices);
        if (!same) {
            showCards(devices);
        }
        if (devices.isEmpty()) {
            say(t("No devices with a switch", "Tidak ada perangkat dengan sakelar"), YELLOW);
        }
        if (link == null) {
            return;
        }
        if (!same) {
            // Their status comes after this list. Subscribing again makes Mosquitto send it again.
            link.subscribe(store.base() + "/+");
        }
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
            for (Card card : board.cards()) { // Mosquitto had nothing, so ask the device.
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
        if (isLate(now)) {
            say(problem, RED);
        }
        for (Card card : board.cards()) {
            Device device = card.device;
            for (Device.Switch one : device.switches) {
                if (one.asked != 0 && now - one.asked > Card.PATIENCE_MILLIS) {
                    one.asked = 0;
                    device.silent = true; // The card tells more.
                }
            }
            show(card, now);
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
    public void onOrder(List<Device> devices) {
        store.setOrder(devices);
        showReset();
    }

    @Override
    public void onBypassSaid(String text) {
        pop(text);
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
