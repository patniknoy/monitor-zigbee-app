package com.patniknoy.monitorzigbee;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.View;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w360dp-h780dp-port-xhdpi")
public class AppTest {

    private static String expose(String property, String end) {
        return "{\"type\":\"switch\",\"features\":[{\"type\":\"binary\",\"name\":\"state\",\"access\":7,"
                + "\"value_on\":\"ON\",\"value_off\":\"OFF\",\"property\":\"" + property + "\""
                + (end == null ? "" : ",\"endpoint\":\"" + end + "\"") + "}]}";
    }

    private static String device(String name, String exposes) {
        return "{\"friendly_name\":\"" + name + "\",\"definition\":{\"vendor\":\"Tuya\",\"model\":\"TS011F\","
                + "\"exposes\":[" + exposes + "]}}";
    }

    private static final String TWO = expose("state_left", "left") + "," + expose("state_right", "right");
    private static final String ONE = expose("state", null);
    private static final String METER = ONE + ",{\"type\":\"numeric\",\"property\":\"power\"}";
    private static final String DEVICES = "[{\"friendly_name\":\"Coordinator\",\"definition\":null},"
            + device("Pump socket", METER) + "," + device("aaa", ONE) + "," + device("Middle socket", METER) + ","
            + device("Bathroom", TWO) + "," + device("Dining room", ONE) + "," + device("Bedroom 2", TWO) + ","
            + device("Bedroom 1", TWO) + "," + device("remote", "{\"type\":\"enum\",\"property\":\"action\"}") + "]";

    private static Device find(String name) throws Exception {
        for (Device device : Device.parse(DEVICES)) {
            if (device.name.equals(name)) {
                return device;
            }
        }
        throw new AssertionError(name);
    }

    @Test
    public void devicesComeInTheOrderOfThePanel() throws Exception {
        List<String> names = new ArrayList<>();
        for (Device device : Device.parse(DEVICES)) {
            names.add(device.title());
        }
        assertEquals("[Bedroom 1, Bedroom 2, Dining room, Bathroom, Middle socket, Pump socket, aaa]",
                names.toString());
        assertEquals("Left", find("Bathroom").switches.get(0).label);
        assertEquals("{\"state_right\":\"OFF\"}", Device.setting(find("Bathroom").switches.get(1), "OFF"));
    }

    @Test
    public void showsTheTimerInsideASocket() throws Exception {
        Device socket = find("Middle socket");
        assertEquals("No status yet", socket.heardText(0));
        socket.update("{\"countdown\":0}", true, 1000);
        assertEquals("Last saved status", socket.heardText(2000));
        assertEquals("", socket.heardText(2000, false));
        assertEquals("No status yet", find("Middle socket").heardText(0, false));
        assertNull(socket.countdownText(2000));
        socket.update("{\"countdown\":600}", false, 5000);
        assertEquals("Countdown 0:10:00", socket.countdownText(5000));
        socket.update("{\"countdown\":600,\"power\":3}", false, 65_000); // Not a new countdown.
        assertEquals("Countdown 0:09:00", socket.countdownText(65_000));
        assertEquals("Heard 4 min ago", socket.heardText(310_000));
        socket.update("{\"countdown\":0}", false, 310_000);
        assertNull(socket.countdownText(310_000));
        Device old = find("Middle socket");
        old.update("{\"countdown\":600}", true, 1000); // Nobody knows how old this is.
        assertEquals("Countdown below 0:10:00", old.countdownText(9000));
        assertNull(find("Bedroom 2").timed());
        assertEquals("state_right", find("Bathroom").timed().property);
    }

    @Test
    public void swipeInTheFirstMinuteOnlyWarns() {
        List<String> said = new ArrayList<>();
        Bypass bypass = new Bypass(new Store(RuntimeEnvironment.getApplication()), said::add);
        long now = SystemClock.elapsedRealtime();
        bypass.answer("{\"mode\":\"bypass\",\"left\":2690000}", now, 0); // On for 10 seconds.
        assertEquals(51_000, bypass.waitLeft(now));
        assertEquals(0, bypass.waitLeft(now + 51_000));
        bypass.press();
        assertTrue(said.toString(), said.size() == 1 && said.get(0).startsWith("Too early: swipe again after 5"));
        bypass.answer("{\"mode\":\"countdown\",\"left\":530000}", now, 0);
        assertEquals(0, bypass.waitLeft(now)); // The normal timer: a swipe starts the bypass.
    }

    @Test
    public void motorRunsAboveOneAmpere() throws Exception {
        Device pump = find("Pump socket");
        assertNull(pump.isRunning());
        pump.update("{\"current\":0.9}", false, 0);
        assertFalse(pump.isRunning());
        pump.update("{\"current\":1.45}", false, 0);
        assertTrue(pump.isRunning());
        assertTrue(pump.isMotor());
    }

    @Test
    public void mqttReadsAndWrites() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        String big = new String(new char[300]).replace('\0', 'x');
        ByteArrayOutputStream in = new ByteArrayOutputStream();
        in.write(new byte[] {0x20, 2, 0, 0});
        new Mqtt(new ByteArrayInputStream(new byte[0]), in).publish("a/b", big);
        in.write(new byte[] {(byte) 0x90, 3, 0, 1, 0}); // The answer to a subscription.
        in.write(new byte[] {0x33, 6, 0, 1, 'c', 0, 9, '1'}); // Retained, with a packet number.
        Mqtt mqtt = new Mqtt(new ByteArrayInputStream(in.toByteArray()), out);
        mqtt.connect("me");
        List<String> got = new ArrayList<>();
        try {
            mqtt.listen((topic, text, retained) -> got.add(topic + "=" + text.length() + retained));
        } catch (EOFException e) {
            // The end of the test data.
        }
        assertEquals("[a/b=300false, c=1true]", got.toString());
    }

    @Test
    public void lockNeedsNoPin() {
        SettingsActivity activity = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        View page = activity.findViewById(android.R.id.content);
        java.util.ArrayList<View> found = new ArrayList<>();
        page.findViewsWithText(found, "IP address", View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        assertTrue(found.get(0).isEnabled());
        java.util.ArrayList<View> lock = new ArrayList<>();
        page.findViewsWithText(lock, "Lock", View.FIND_VIEWS_WITH_TEXT);
        lock.removeIf(view -> !((android.widget.TextView) view).getText().toString().equals("Lock"));
        lock.get(0).performClick();
        assertFalse(found.get(0).isEnabled());
        assertTrue(new Store(activity).isLocked());
        lock.get(0).performClick();
        assertTrue(found.get(0).isEnabled());
    }

    @Test
    public void passwordIsHiddenUntilAsked() {
        View page = Robolectric.buildActivity(SettingsActivity.class).setup().get()
                .findViewById(android.R.id.content);
        ArrayList<View> found = new ArrayList<>();
        page.findViewsWithText(found, "Password", View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        android.widget.EditText field = (android.widget.EditText) found.get(0);
        assertTrue(field.getTransformationMethod() instanceof android.text.method.PasswordTransformationMethod);
        ArrayList<View> show = new ArrayList<>();
        page.findViewsWithText(show, "Show password", View.FIND_VIEWS_WITH_TEXT);
        show.get(0).performClick();
        assertFalse(field.getTransformationMethod() instanceof android.text.method.PasswordTransformationMethod);
        show.get(0).performClick();
        assertTrue(field.getTransformationMethod() instanceof android.text.method.PasswordTransformationMethod);
    }

    @Test
    public void showsTheTimerOfThePi() {
        List<String> said = new ArrayList<>();
        Bypass bypass = new Bypass(new Store(RuntimeEnvironment.getApplication()), said::add);
        assertNull(bypass.text(1000));
        bypass.answer("{\"mode\":\"countdown\",\"left\":527000}", 1000, 0);
        assertEquals("OFF in 0:08:47", bypass.text(1000));
        assertEquals("OFF in 0:08:45", bypass.text(3000));
        assertFalse(bypass.isOn(1000));
        bypass.answer("{\"mode\":\"bypass\",\"left\":2700000}", 4000, 0);
        assertEquals("Bypass 0:45:00", bypass.text(4000));
        assertTrue(bypass.isOn(4000));
        assertNull(bypass.text(45_000)); // The Pi said nothing for too long.
        bypass.answer("{\"mode\":\"off\",\"left\":0}", 46_000, 0);
        assertNull(bypass.text(46_000));
        bypass.answer("<html>", 47_000, 0);
        bypass.press(); // Without a key nothing is sent.
        assertEquals("[Type the bypass key in Settings first]", said.toString());
    }

    @Test
    public void onlyAFarSidewaysSwipeCounts() throws Exception {
        MainActivity activity = filled();
        draw2(activity);
        List<String> said = new ArrayList<>();
        activity.bypass = new Bypass(new Store(activity), said::add);
        List<Card> cards = new ArrayList<>();
        collect(activity.findViewById(android.R.id.content), cards);
        swipe(cards.get(3), 100, 0); // 50 dp is not far enough.
        swipe(cards.get(3), 40, 300); // Scrolling.
        swipe(cards.get(2), 400, 0); // Another card.
        assertEquals("[]", said.toString());
        swipe(cards.get(3), 400, 10);
        swipe(cards.get(3), -400, 10);
        assertEquals(2, said.size());
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
        assertEquals(0, cards.get(3).getTranslationX(), 0.5f); // It sprang back.
    }

    private static void touch(View card, int action, float x, float y) {
        long time = SystemClock.uptimeMillis();
        android.view.MotionEvent event = android.view.MotionEvent.obtain(time, time, action, x, y, 0);
        card.dispatchTouchEvent(event);
        event.recycle();
    }

    /** Holds a card and moves it, without letting go. */
    private static void carry(View card, float x, float dy) {
        touch(card, android.view.MotionEvent.ACTION_DOWN, x, 100);
        ShadowLooper.idleMainLooper(700, TimeUnit.MILLISECONDS);
        touch(card, android.view.MotionEvent.ACTION_MOVE, x, 100 + dy / 2);
        touch(card, android.view.MotionEvent.ACTION_MOVE, x, 100 + dy);
        ShadowLooper.idleMainLooper(300, TimeUnit.MILLISECONDS);
    }

    private static List<Card> cardsOf(MainActivity activity) {
        draw2(activity);
        List<Card> cards = new ArrayList<>();
        collect(activity.findViewById(android.R.id.content), cards);
        return cards;
    }

    private static String names(MainActivity activity) {
        StringBuilder names = new StringBuilder();
        for (Card card : cardsOf(activity)) {
            names.append(card.device.title()).append(", ");
        }
        return names.toString();
    }

    @Test
    public void aHeldCardCanBeMoved() throws Exception {
        MainActivity activity = filled();
        Store store = new Store(activity);
        String usual = names(activity);
        List<Card> cards = cardsOf(activity);
        int up = android.view.MotionEvent.ACTION_UP;
        touch(cards.get(0), android.view.MotionEvent.ACTION_DOWN, 300, 100); // Not held.
        touch(cards.get(0), android.view.MotionEvent.ACTION_MOVE, 300, 500);
        ShadowLooper.idleMainLooper(700, TimeUnit.MILLISECONDS);
        touch(cards.get(0), up, 300, 500);
        assertEquals(0, cards.get(0).getTranslationY(), 0);
        carry(cards.get(2), 600, 8); // Held on its switch, but not moved far.
        touch(cards.get(2), up, 600, 108);
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
        assertEquals(0, cards.get(2).getTranslationY(), 0);
        assertEquals(usual, names(activity));
        assertFalse(store.hasOrder());

        cards = cardsOf(activity);
        View third = (View) cards.get(2).getParent();
        carry(cards.get(2), 600, -third.getTop());
        assertTrue(cards.get(0).getForeground() != null);
        assertTrue(cards.get(1).getForeground() == null);
        touch(cards.get(2), up, 600, 100 - third.getTop());
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
        assertTrue(names(activity), names(activity).startsWith("Dining room, Bedroom 1, Bedroom 2, Bathroom"));
        checkCards(activity.findViewById(android.R.id.content));
        assertTrue(store.hasOrder());
        assertTrue(names(filled()).startsWith("Dining room, Bedroom 1")); // Also after opening it again.

        SettingsActivity settings = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        View content = settings.findViewById(android.R.id.content);
        draw(content, 720, 1416, "settings-moved");
        ArrayList<View> found = new ArrayList<>();
        content.findViewsWithText(found, "Put the cards back", View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        View reset = found.get(0);
        View text = ((android.view.ViewGroup) reset.getParent()).getChildAt(0);
        assertEquals(text.getTop() + text.getBaseline(), reset.getTop() + reset.getBaseline());
        assertTrue(reset.getBottom() <= ((View) reset.getParent()).getHeight() + 2);
        assertEquals(View.VISIBLE, reset.getVisibility());
        reset.performClick();
        assertEquals(View.INVISIBLE, reset.getVisibility());
        assertFalse(store.hasOrder());
        assertEquals(usual, names(filled()));

        // Moving it back by hand is the usual order, too.
        activity = filled();
        cards = cardsOf(activity);
        carry(cards.get(0), 300, 600);
        touch(cards.get(0), up, 300, 700);
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
        assertTrue(store.hasOrder());
        cards = cardsOf(activity);
        Card back = null;
        for (Card card : cards) {
            back = card.device.title().equals("Bedroom 1") ? card : back;
        }
        int top = ((View) back.getParent()).getTop();
        carry(back, 300, -top);
        touch(back, up, 300, 100 - top);
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
        assertEquals(usual, names(activity));
        assertFalse(store.hasOrder());

        store.setMoves(false);
        try {
            cards = cardsOf(filled());
            carry(cards.get(0), 300, 600);
            assertEquals(0, cards.get(0).getTranslationY(), 0);
        } finally {
            store.setMoves(true);
        }
    }

    private static void swipe(View card, int dx, int dy) {
        long time = SystemClock.uptimeMillis();
        for (int i = 0; i <= 11; i++) {
            int step = Math.min(i, 10);
            int action = i == 0 ? android.view.MotionEvent.ACTION_DOWN
                    : i == 11 ? android.view.MotionEvent.ACTION_UP : android.view.MotionEvent.ACTION_MOVE;
            android.view.MotionEvent event = android.view.MotionEvent.obtain(time, time + i * 16, action,
                    500 + dx * step / 10f, 100 + dy * step / 10f, 0);
            card.dispatchTouchEvent(event);
            event.recycle();
        }
    }

    @Test
    public void readsWhatPingPrints() {
        assertEquals("a: 4 of 4 answers, 5 ms", Ping.explain("a", "x\n4 packets transmitted, 4 received, 0% packet "
                + "loss, time 1503ms\nrtt min/avg/max/mdev = 3.1/5.2/9.9/1.0 ms\n"));
        assertEquals("a: 0 of 4 answers", Ping.explain("a", "4 packets transmitted, 0 received, 100% packet loss"));
        assertEquals("a: ping did not work", Ping.explain("a", "unknown host"));
        assertEquals("This is not an address", Ping.run("-f", 22));
    }

    private static int left(View view, View in) {
        int x = 0;
        for (View v = view; v != in; v = (View) v.getParent()) {
            x += v.getLeft();
        }
        return x;
    }

    /** Every line of every card starts and ends at the same place, and its parts are level. */
    private static void checkCards(View page) {
        List<Card> cards = new ArrayList<>();
        collect(page, cards);
        assertEquals(6, cards.size());
        for (Card card : cards) {
            int side = Math.round(12 * card.getResources().getDisplayMetrics().density);
            for (int i = 0; i < card.getChildCount(); i++) {
                android.view.ViewGroup row = (android.view.ViewGroup) card.getChildAt(i);
                if (row.getVisibility() == View.GONE) {
                    continue;
                }
                String where = card.device.name + ", line " + i;
                View first = row.getChildAt(0);
                View last = row.getChildAt(row.getChildCount() - 1);
                assertEquals(where + " left", side, left(first, card));
                assertEquals(where + " right", card.getWidth() - side, left(last, card) + last.getWidth());
                for (int j = 0; j < row.getChildCount(); j++) {
                    View view = row.getChildAt(j);
                    if (i == 0) { // The name and Details start at the top.
                        assertTrue(where + " top", view.getHeight() <= 1 || view.getTop() <= 4);
                    } else if (view.getHeight() > 1) {
                        assertEquals(where + " level", row.getHeight() / 2f,
                                (view.getTop() + view.getBottom()) / 2f, 1.5f);
                        assertTrue(where + " fits", view.getTop() >= 0 && view.getBottom() <= row.getHeight());
                    }
                }
            }
        }
        // The same size in a column, and beside each other the same height.
        for (Card card : cards) {
            assertEquals(cards.get(0).getWidth(), card.getWidth(), 2);
            android.view.ViewGroup row = (android.view.ViewGroup) card.getParent();
            assertEquals(row.getHeight() - row.getPaddingTop(), card.getHeight());
        }
    }

    /** The cards end where the display ends: no empty room below them. */
    private static void checkFull(MainActivity activity, int height) {
        View content = activity.findViewById(android.R.id.content);
        List<Card> cards = new ArrayList<>();
        collect(content, cards);
        View card = cards.get(5);
        int bottom = card.getHeight();
        for (View v = card; v != content; v = (View) v.getParent()) {
            bottom += v.getTop();
        }
        assertEquals(height, bottom, 2);
    }

    private static void collect(View view, List<Card> cards) {
        if (view instanceof Card) {
            cards.add((Card) view);
        } else if (view instanceof android.view.ViewGroup) {
            for (int i = 0; i < ((android.view.ViewGroup) view).getChildCount(); i++) {
                collect(((android.view.ViewGroup) view).getChildAt(i), cards);
            }
        }
    }

    private static void draw(View view, int width, int height, String name) throws Exception {
        view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
        view.layout(0, 0, width, height);
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(0xFF000000);
        view.draw(new Canvas(bitmap));
        save(bitmap, name);
    }

    private static void save(Bitmap bitmap, String name) throws Exception {
        File folder = new File("build/screenshots");
        folder.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(folder, name + ".png"))) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 90, out);
        }
    }

    private MainActivity filled() {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        activity.onConnected();
        activity.onMessage("zigbee2mqtt/bridge/devices", DEVICES.replace("," + device("aaa", ONE), ""), true);
        activity.onMessage("zigbee2mqtt/Dining room", "{\"state\":\"ON\",\"linkquality\":178}", true);
        activity.onMessage("zigbee2mqtt/Bathroom", "{\"state_left\":\"ON\",\"state_right\":\"OFF\"}", false);
        activity.onMessage("zigbee2mqtt/Bathroom", "{\"state_right\":\"ON\",\"linkquality\":90}", false);
        activity.onMessage("zigbee2mqtt/Bedroom 2",
                "{\"state_left\":\"ON\",\"state_right\":\"OFF\",\"linkquality\":61}", false);
        activity.onMessage("zigbee2mqtt/Middle socket", "{\"state\":\"ON\",\"power\":0,\"current\":0.04,"
                + "\"voltage\":215,\"energy\":3.48,\"linkquality\":65}", false);
        activity.onMessage("zigbee2mqtt/Pump socket", "{\"state\":\"ON\",\"power\":0,\"current\":0}", false);
        activity.onMessage("zigbee2mqtt/Pump socket", "{\"state\":\"ON\",\"power\":257,\"current\":1.45,"
                + "\"voltage\":214,\"energy\":926.77,\"linkquality\":47}", false);
        ShadowLooper.idleMainLooper(273, TimeUnit.SECONDS);
        activity.onMessage("zigbee2mqtt/Bedroom 1",
                "{\"state_left\":\"ON\",\"state_right\":\"ON\",\"linkquality\":58}", false);
        activity.bypass = new Bypass(new Store(activity), text -> { });
        activity.bypass.answer("{\"mode\":\"bypass\",\"left\":2597000}", SystemClock.elapsedRealtime(), 0);
        activity.tick(SystemClock.elapsedRealtime());
        return activity;
    }

    @Test
    public void saysMoreWhenADeviceDoesNotAnswer() throws Exception {
        MainActivity activity = filled();
        List<Card> cards = new ArrayList<>();
        collect(activity.findViewById(android.R.id.content), cards);
        Card second = cards.get(1);
        second.device.switches.get(0).asked = SystemClock.elapsedRealtime() - 7000;
        second.device.switches.get(0).wanted = "OFF";
        activity.tick(SystemClock.elapsedRealtime());
        draw(activity.findViewById(android.R.id.content), 720, 1560, "problem");
        checkCards(activity.findViewById(android.R.id.content));
        ArrayList<View> found = new ArrayList<>();
        second.findViewsWithText(found, "No answer. Heard 4 min ago", View.FIND_VIEWS_WITH_TEXT);
        second.findViewsWithText(found, "Signal 61", View.FIND_VIEWS_WITH_TEXT);
        assertEquals(2, found.size());
        activity.onMessage("zigbee2mqtt/Bedroom 2", "{\"state_left\":\"OFF\"}", false);
        assertFalse(second.device.silent); // It answered after all.
    }

    @Test
    public void drawsSignalAndLastUpdate() throws Exception {
        Store store = new Store(RuntimeEnvironment.getApplication());
        store.setShowsMore(true);
        try {
            MainActivity activity = filled();
            draw(activity.findViewById(android.R.id.content), 720, 1700, "more");
            checkCards(activity.findViewById(android.R.id.content));
            ArrayList<View> found = new ArrayList<>();
            activity.findViewById(android.R.id.content).findViewsWithText(found, "Signal 178", View.FIND_VIEWS_WITH_TEXT);
            assertEquals(1, found.size());
        } finally {
            store.setShowsMore(false);
        }
    }

    @Test
    public void cardsCanStaySmall() throws Exception {
        Store store = new Store(RuntimeEnvironment.getApplication());
        store.setFits(false);
        try {
            MainActivity activity = filled();
            draw(activity.findViewById(android.R.id.content), 720, 1700, "small");
            checkCards(activity.findViewById(android.R.id.content));
            List<Card> cards = new ArrayList<>();
            collect(activity.findViewById(android.R.id.content), cards);
            int small = cards.get(0).getHeight();
            store.setFits(true);
            activity = filled();
            draw(activity.findViewById(android.R.id.content), 720, 1700, "after");
            cards.clear();
            collect(activity.findViewById(android.R.id.content), cards);
            assertTrue(cards.get(0).getHeight() > small);
        } finally {
            store.setFits(true);
        }
    }

    @Test
    public void drawsTheCards() throws Exception {
        MainActivity activity = filled();
        draw(activity.findViewById(android.R.id.content), 720, 1560, "portrait");
        checkFull(activity, 1560);
        checkCards(activity.findViewById(android.R.id.content));
    }

    @Test
    @Config(qualifiers = "w800dp-h1200dp-port-xhdpi")
    public void drawsTwoColumnsOnATablet() throws Exception {
        MainActivity activity = filled();
        draw(activity.findViewById(android.R.id.content), 1600, 2400, "tablet");
        checkFull(activity, 2400);
        checkCards(activity.findViewById(android.R.id.content));
    }

    @Test
    public void speaksIndonesian() throws Exception {
        Store store = new Store(RuntimeEnvironment.getApplication());
        store.setLanguage(T.INDONESIAN);
        try {
            MainActivity activity = filled();
            draw(activity.findViewById(android.R.id.content), 720, 1560, "indonesia");
            checkCards(activity.findViewById(android.R.id.content));
            List<Card> cards = new ArrayList<>();
            collect(activity.findViewById(android.R.id.content), cards);
            for (String text : new String[] {"Kiri", "Kanan", "Rincian", "Geser untuk mematikan"}) {
                ArrayList<View> found = new ArrayList<>();
                cards.get(3).findViewsWithText(found, text, View.FIND_VIEWS_WITH_TEXT);
                assertEquals(text, 1, found.size());
            }
            SettingsActivity settings = Robolectric.buildActivity(SettingsActivity.class).setup().get();
            draw(settings.findViewById(android.R.id.content), 720, 1760, "settings-id");
            assertTrue(BuildConfig.BUILD_TEXT_ID, BuildConfig.BUILD_TEXT_ID.matches(
                    "DTA build [0-9.]+ (Senin|Selasa|Rabu|Kamis|Jumat|Sabtu|Minggu), .*"));
        } finally {
            store.setLanguage(T.SYSTEM);
            T.load(store);
        }
        assertFalse(T.indonesian); // The test phone is in English.
    }

    /** The pictures of the README, in the full size of a phone. */
    @Test
    @Config(qualifiers = "w360dp-h780dp-port-xxhdpi")
    public void picturesForTheReadme() throws Exception {
        MainActivity activity = filled();
        View page = activity.findViewById(android.R.id.content);
        draw(page, 1080, 2340, "readme-cards-green");
        List<Card> cards = new ArrayList<>();
        collect(page, cards);
        Card light = cards.get(3);
        picture(light, "readme-light-green");
        bypass(activity, "bypass", 2_681_000);
        draw(page, 1080, 2340, "readme-cards-orange");
        picture(light, "readme-light-orange");
        bypass(activity, "countdown", 492_000);
        draw(page, 1080, 2340, "readme-cards");
        picture(light, "readme-light-white");
        activity.onMessage("zigbee2mqtt/Bathroom", "{\"state_right\":\"OFF\"}", false);
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS); // The knob has arrived.
        bypass(activity, "off", 0);
        draw(page, 1080, 2340, "readme-cards-off");
        picture(light, "readme-light-off");

        activity.onDetails(cards.get(5).device);
        View window = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
        window.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2200, View.MeasureSpec.AT_MOST));
        window.layout(0, 0, window.getMeasuredWidth(), window.getMeasuredHeight());
        Bitmap details = Bitmap.createBitmap(1080, 2340, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(details);
        canvas.drawColor(0xFF000000);
        page.draw(canvas);
        canvas.drawColor(0x99000000);
        canvas.translate(40, (2340 - window.getHeight()) / 2f);
        window.draw(canvas);
        save(details, "readme-details");

        cards.get(1).device.silent = true;
        activity.tick(SystemClock.elapsedRealtime());
        draw(page, 1080, 2340, "readme-no-answer");
        cards.get(1).device.silent = false;
        for (Card card : cards) {
            card.setShowsMore(true);
        }
        activity.tick(SystemClock.elapsedRealtime());
        draw(page, 1080, 2340, "readme-signal");
        settingsPicture("readme-settings", false);
        MainActivity moving = filled();
        page = moving.findViewById(android.R.id.content);
        draw(page, 1080, 2340, "readme-cards-moving");
        cards.clear();
        collect(page, cards);
        carry(cards.get(4), 500, -220);
        draw(page, 1080, 2340, "readme-cards-moving");
        touch(cards.get(4), android.view.MotionEvent.ACTION_UP, 500, -120);
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
        settingsPicture("readme-settings-moved", false);
        new Store(moving).forgetOrder();
        Store fit = new Store(RuntimeEnvironment.getApplication());
        fit.setFits(false);
        draw(filled().findViewById(android.R.id.content), 1080, 2340, "readme-cards-small");
        fit.setFits(true);
        settingsPicture("readme-settings-locked", true);
        Store store = new Store(RuntimeEnvironment.getApplication());
        store.setLanguage(T.INDONESIAN);
        try {
            draw(filled().findViewById(android.R.id.content), 1080, 2340, "readme-indonesian");
            settingsPicture("readme-settings-indonesian", false);
        } finally {
            store.setLanguage(T.SYSTEM);
            T.load(store);
        }
    }

    private static void bypass(MainActivity activity, String mode, long left) {
        long now = SystemClock.elapsedRealtime();
        activity.bypass.answer("{\"mode\":\"" + mode + "\",\"left\":" + left + "}", now, 0);
        activity.tick(now);
    }

    private static void settingsPicture(String name, boolean locked) throws Exception {
        Store store = new Store(RuntimeEnvironment.getApplication());
        store.setLocked(locked);
        SettingsActivity activity = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        View content = activity.findViewById(android.R.id.content);
        draw(content, 1080, 2340, name);
        View page = ((android.view.ViewGroup) ((android.view.ViewGroup) content).getChildAt(0)).getChildAt(0);
        draw(content, 1080, page.getMeasuredHeight(), name); // All of it, without scrolling.
        store.setLocked(false);
    }

    private static void picture(View view, String name) throws Exception {
        Bitmap bitmap = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(bitmap));
        save(bitmap, name);
    }

    @Test
    public void knobBouncesAndStops() {
        MainActivity activity = filled();
        draw2(activity);
        List<Card> cards = new ArrayList<>();
        collect(activity.findViewById(android.R.id.content), cards);
        activity.onMessage("zigbee2mqtt/Dining room", "{\"state\":\"OFF\"}", false);
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS); // The end of the move.
        assertFalse(cards.get(2).device.isOn(cards.get(2).device.switches.get(0)));
        draw2(activity);
    }

    private static void draw2(MainActivity activity) {
        try {
            draw(activity.findViewById(android.R.id.content), 720, 1560, "after");
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    @Test
    public void aTapOnTheAddressShowsTheName() {
        MainActivity activity = filled();
        Store store = new Store(activity);
        store.setHostname("bad name;");
        assertNull(store.hostname());
        store.setHostname("pi-at-home");
        View page = activity.findViewById(android.R.id.content);
        ArrayList<View> found = new ArrayList<>();
        page.findViewsWithText(found, "Connected to ", View.FIND_VIEWS_WITH_TEXT);
        android.widget.TextView status = (android.widget.TextView) found.get(0);
        status.performClick();
        assertEquals("Connected to pi-at-home", status.getText().toString());
        status.performClick();
        assertEquals("Connected to " + store.address(), status.getText().toString());
        activity.onProblem("The connection was lost", false);
        status.performClick();
        assertEquals("The connection was lost", status.getText().toString());
        store.prefs.edit().remove("hostname").commit();
    }

    /** Between the bars of a phone of 360 x 780 dp, everything fits without scrolling. */
    @Test
    public void settingsFitTheDisplay() throws Exception {
        for (String language : new String[] {T.ENGLISH, T.INDONESIAN}) {
            Store store = new Store(RuntimeEnvironment.getApplication());
            store.setLanguage(language);
            SettingsActivity activity = Robolectric.buildActivity(SettingsActivity.class).setup().get();
            android.view.ViewGroup content = activity.findViewById(android.R.id.content);
            draw(content, 720, 1416, "settings-fit-" + language);
            assertEquals(1416, ((android.view.ViewGroup) content.getChildAt(0)).getChildAt(0).getHeight());
            store.setLanguage(T.SYSTEM);
            T.load(store);
        }
    }

    @Test
    public void drawsTheSettings() throws Exception {
        SettingsActivity activity = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        draw(activity.findViewById(android.R.id.content), 720, 1760, "settings");
        // All texts, fields and buttons start at one line and end at one line.
        android.view.ViewGroup page = (android.view.ViewGroup) ((android.view.ViewGroup) ((android.view.ViewGroup)
                activity.findViewById(android.R.id.content)).getChildAt(0)).getChildAt(0);
        for (int i = 0; i < page.getChildCount(); i++) {
            View view = page.getChildAt(i);
            if (view.getVisibility() == View.VISIBLE) {
                assertEquals("line " + i, 32, view.getLeft() + view.getPaddingLeft());
                assertEquals("line " + i, 720 - 32, view.getRight() - view.getPaddingRight());
            }
        }
    }

    /** Against a real SSH server and Mosquitto. Only where the workflow has started them. */
    @Test
    public void talksToARealServer() throws Exception {
        String secret = System.getenv("TEST_PASSWORD");
        org.junit.Assume.assumeNotNull(secret);
        Store store = new Store(RuntimeEnvironment.getApplication());
        store.setPi("127.0.0.1", "pi", "zigbee2mqtt");
        try {
            new Ssh(store).signIn("wrong");
            throw new AssertionError("A wrong password worked");
        } catch (Ssh.Problem e) {
            assertTrue(e.getMessage(), e.getMessage().startsWith("The Pi refused this password for user pi"));
        }
        store.setPi("127.0.0.1:2222", "pi", "zigbee2mqtt");
        try {
            new Ssh(store).signIn(secret);
            throw new AssertionError("A password worked where only keys are allowed");
        } catch (Ssh.Problem e) {
            assertTrue(e.getMessage(), e.onlyKeys);
        }
        store.setPi("127.0.0.1", "pi", "zigbee2mqtt");
        try {
            new Ssh(store).open();
            throw new AssertionError("The key is not there yet");
        } catch (Ssh.Problem e) {
            assertTrue(e.getMessage(), e.needsPassword);
        }
        assertFalse(store.isReady());
        new Ssh(store).signIn(secret);
        new Ssh(store).signIn(secret); // Again: the key is already there.
        assertTrue(store.isReady());
        assertFalse(store.prefs.getAll().toString().contains(secret));
        assertEquals(java.net.InetAddress.getLocalHost().getHostName().split("\\.")[0], store.hostname());

        List<String> got = new CopyOnWriteArrayList<>();
        Link link = new Link(store, new Link.Listener() {
            @Override
            public void onConnected() {
                got.add("connected");
            }

            @Override
            public void onProblem(String text, boolean needsPassword) {
                got.add("problem " + text);
            }

            @Override
            public void onMessage(String topic, String text, boolean retained) {
                got.add(topic + " " + text);
            }

            @Override
            public void onNotSent() {
                got.add("not sent");
            }
        });
        waitFor(got, "zigbee2mqtt/Dining room {\"state\": \"ON\"");
        waitFor(got, "zigbee2mqtt/bridge/devices");
        link.publish("zigbee2mqtt/Dining room/set", "{\"state\":\"OFF\"}");
        waitFor(got, "zigbee2mqtt/Dining room {\"state\": \"OFF\"");
        link.publish("zigbee2mqtt/Dining room/set", "{\"state\":\"ON\"}");
        Thread.sleep(500);
        link.close();

        // The key also works where passwords do not.
        store.setPi("127.0.0.1:2222", "pi", "zigbee2mqtt");
        new Ssh(store).open().disconnect();

        // Another identity at the same address is refused.
        store.prefs.edit().putString("hostKey", "AAAA").commit();
        try {
            new Ssh(store).open();
            throw new AssertionError("Another computer was accepted");
        } catch (Ssh.Problem e) {
            assertTrue(e.otherPi);
        }
    }

    private static void waitFor(List<String> got, String start) throws Exception {
        for (int i = 0; i < 150; i++) {
            ShadowLooper.idleMainLooper();
            for (String one : got) {
                if (one.startsWith(start)) {
                    return;
                }
            }
            Thread.sleep(100);
        }
        throw new AssertionError(start + " did not come. Got: " + got);
    }
}
