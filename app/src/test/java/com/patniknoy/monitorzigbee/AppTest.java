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
        assertEquals("Left", find("Bathroom").switches.get(0).label());
        assertEquals("{\"state_right\":\"OFF\"}", Device.setting(find("Bathroom").switches.get(1), "OFF"));
    }

    @Test
    public void showsTheTimerInsideASocket() throws Exception {
        Device socket = find("Middle socket");
        assertEquals("No status yet", socket.heardText(0));
        socket.update("{\"countdown\":0}", true, 1000);
        assertEquals("Last saved status", socket.heardText(2000));
        assertNull(socket.countdownText(2000));
        socket.update("{\"countdown\":600}", false, 5000);
        assertEquals("0:10:00", socket.countdownText(5000));
        socket.update("{\"countdown\":600,\"power\":3}", false, 65_000); // Not a new countdown.
        assertEquals("0:09:00", socket.countdownText(65_000));
        assertEquals("Heard 4 min ago", socket.heardText(310_000));
        socket.update("{\"countdown\":0}", false, 310_000);
        assertNull(socket.countdownText(310_000));
        Device old = find("Middle socket");
        old.update("{\"countdown\":600}", true, 1000); // Nobody knows how old this is.
        assertEquals("< 0:10:00", old.countdownText(9000));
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
        assertTrue(said.toString(), said.size() == 1 && said.get(0).startsWith("Too early: wait 5"));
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
    public void lockNeedsNoPin() throws Exception {
        List<Device> moved = new ArrayList<>(new Store(RuntimeEnvironment.getApplication()).sorted(
                java.util.Arrays.asList(find("Bedroom 1"), find("Dining room"))));
        java.util.Collections.reverse(moved);
        new Store(RuntimeEnvironment.getApplication()).setOrder(moved); // So the round arrow is there.
        SettingsActivity activity = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        View page = activity.findViewById(android.R.id.content);
        java.util.ArrayList<View> found = new ArrayList<>();
        page.findViewsWithText(found, "IP address", View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        assertTrue(found.get(0).isEnabled());
        java.util.ArrayList<View> lock = new ArrayList<>();
        page.findViewsWithText(lock, "Lock", View.FIND_VIEWS_WITH_TEXT);
        lock.removeIf(view -> !((android.widget.TextView) view).getText().toString().equals("Lock"));
        ArrayList<View> lower = new ArrayList<>();
        for (String text : new String[] {"Fit cards", "Hold a card", "Show signal", "Language"}) {
            page.findViewsWithText(lower, text, View.FIND_VIEWS_WITH_TEXT);
        }
        page.findViewsWithText(lower, "Put the cards back", View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        assertEquals(5, lower.size());
        lock.get(0).performClick();
        for (View view : lower) {
            assertFalse(view.isEnabled());
        }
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
        assertFalse(bypass.isKnown(1000));
        bypass.answer("{\"mode\":\"countdown\",\"left\":527000}", 1000, 0);
        assertEquals("OFF in 0:08:47", timer(bypass, 1000));
        assertEquals("OFF in 0:08:45", timer(bypass, 3000));
        assertFalse(bypass.isOn(1000));
        bypass.answer("{\"mode\":\"bypass\",\"left\":2700000}", 4000, 0);
        assertEquals("Bypass 0:45:00", timer(bypass, 4000));
        assertTrue(bypass.isOn(4000));
        assertFalse(bypass.isKnown(45_000)); // The Pi said nothing for too long.
        bypass.answer("{\"mode\":\"off\",\"left\":0}", 46_000, 0);
        assertEquals(" ", timer(bypass, 46_000));
        bypass.answer("<html>", 47_000, 0);
        bypass.press(); // Without a key nothing is sent.
        assertEquals("[Type the bypass key in Settings]", said.toString());
    }

    private static String timer(Bypass bypass, long now) {
        return bypass.word() + " " + bypass.time(now);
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

    private static void touch(Card card, int action, float x, float y) {
        long time = SystemClock.uptimeMillis();
        android.view.MotionEvent event = android.view.MotionEvent.obtain(time, time, action, x, y, 0);
        ((Board) card.getParent()).dispatchTouchEvent(event);
        event.recycle();
    }

    /** Holds a card at this place and moves it, without letting go. */
    private static float carry(Card card, float x, float dy) {
        float y = card.getTop() + card.getHeight() / 2f;
        touch(card, android.view.MotionEvent.ACTION_DOWN, x, y);
        ShadowLooper.idleMainLooper(700, TimeUnit.MILLISECONDS);
        for (int i = 1; i <= 20; i++) {
            touch(card, android.view.MotionEvent.ACTION_MOVE, x, y + dy * i / 20);
            ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS);
        }
        ShadowLooper.idleMainLooper(600, TimeUnit.MILLISECONDS);
        return y + dy;
    }

    private static void rest() {
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS);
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
        assertEquals(1, cards.get(2).lift(), 0.01f);
        touch(cards.get(2), up, 600, 0);
        rest();
        assertEquals(0, cards.get(2).getTranslationY(), 0);
        assertEquals(0, cards.get(2).lift(), 0);
        assertEquals(usual, names(activity));
        assertFalse(store.hasOrder());

        cards = cardsOf(activity);
        float y = carry(cards.get(2), 600, -cards.get(2).getTop());
        // It follows the finger, and the two others made room for it.
        assertEquals(-cards.get(2).getTop(), cards.get(2).getTranslationY(), 3);
        assertEquals(cards.get(2).getHeight(), cards.get(0).getTranslationY(), 3);
        assertEquals(cards.get(2).getHeight(), cards.get(1).getTranslationY(), 3);
        assertEquals(0, cards.get(3).getTranslationY(), 3);
        touch(cards.get(2), up, 600, y);
        draw2(activity);
        assertEquals(0, cards.get(2).getTop()); // The new order counts at once, without a jump.
        assertEquals(0, cards.get(0).getTranslationY(), 3);
        rest();
        for (Card card : cards) {
            assertEquals(0, card.getTranslationY(), 0);
        }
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
        Label text = (Label) ((android.view.ViewGroup) reset.getParent()).getChildAt(0);
        // The arrow stands on the line of the text. It is drawn down to 20.4 of 24.
        assertEquals(text.getBaseline(), reset.getTop() + reset.getTranslationY() + 56 * 20.4f / 24, 1.1f);
        assertEquals(View.VISIBLE, reset.getVisibility());
        reset.performClick();
        assertEquals(View.INVISIBLE, reset.getVisibility());
        assertFalse(store.hasOrder());
        assertEquals(usual, names(filled()));

        // Moving it back by hand is the usual order, too.
        activity = filled();
        cards = cardsOf(activity);
        y = carry(cards.get(0), 300, 600);
        touch(cards.get(0), up, 300, y);
        rest();
        assertTrue(store.hasOrder());
        cards = cardsOf(activity);
        Card back = null;
        for (Card card : cards) {
            back = card.device.title().equals("Bedroom 1") ? card : back;
        }
        y = carry(back, 300, -back.getTop());
        touch(back, up, 300, y);
        rest();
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
        assertEquals("Ping 4 of 4, 5 ms", Ping.explain("x\n4 packets transmitted, 4 received, 0% packet "
                + "loss, time 1503ms\nrtt min/avg/max/mdev = 3.1/5.2/9.9/1.0 ms\n"));
        assertEquals("Ping 0 of 4", Ping.explain("4 packets transmitted, 0 received, 100% packet loss"));
        assertEquals("No ping", Ping.explain("unknown host"));
        assertEquals("This is not an address", Ping.run("-f", 22));
    }

    private static int[] corner(View view, View root) {
        float x = 0;
        float y = 0;
        for (View v = view; v != root; v = (View) v.getParent()) {
            x += v.getX();
            y += v.getY();
        }
        return new int[] {Math.round(x), Math.round(y)};
    }

    private static void labels(View view, List<Label> found) {
        if (view instanceof Label && view.getVisibility() == View.VISIBLE && ((Label) view).length() > 0) {
            found.add((Label) view);
        } else if (view instanceof android.view.ViewGroup) {
            for (int i = 0; i < ((android.view.ViewGroup) view).getChildCount(); i++) {
                labels(((android.view.ViewGroup) view).getChildAt(i), found);
            }
        }
    }

    private static boolean differs(int color, int other) {
        return Math.abs((color >> 16 & 255) - (other >> 16 & 255)) + Math.abs((color >> 8 & 255) - (other >> 8 & 255))
                + Math.abs((color & 255) - (other & 255)) > 90;
    }

    /** Looks at the pixels: every text starts, ends or has its middle where its place is. */
    private static List<Label> checkLetters(View root) {
        Bitmap bitmap = Bitmap.createBitmap(root.getWidth(), root.getHeight(), Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(0xFF000000);
        root.draw(new Canvas(bitmap));
        List<Label> labels = new ArrayList<>();
        labels(root, labels);
        assertTrue(labels.size() > 10);
        for (Label label : labels) {
            int[] at = corner(label, root);
            int line = at[1] + label.getBaseline();
            int top = line - label.cap();
            boolean box = label.getBackground() != null;
            int from = box ? at[0] + 6 : at[0] - 8;
            int to = box ? at[0] + label.getWidth() - 6 : at[0] + label.getWidth() + 8;
            int ground = bitmap.getPixel(from, top);
            int first = Integer.MAX_VALUE;
            int last = -1;
            boolean stands = false;
            for (int x = Math.max(0, from); x < Math.min(to, bitmap.getWidth()); x++) {
                for (int y = top; y < line; y++) {
                    if (differs(bitmap.getPixel(x, y), ground)) {
                        first = Math.min(first, x);
                        last = Math.max(last, x);
                        stands |= y >= line - 2;
                    }
                }
            }
            String text = label.getText().toString();
            assertTrue(text + " stands on its line", stands);
            if (label.side() == Label.LEFT) {
                assertEquals(text + " starts", at[0], first, 1);
            } else if (label.side() == Label.CENTER) {
                assertEquals(text + " middle", at[0] + label.getWidth() / 2f, (first + last + 1) / 2f, 1.5f);
            } else if (!label.isSteady()) { // A running time ends a little earlier with a 1.
                assertEquals(text + " ends", at[0] + label.getWidth(), last + 1, 1);
            }
        }
        return labels;
    }

    /** All cards have the same edges and the same room between their lines. */
    private static void checkCards(View page) {
        List<Card> cards = new ArrayList<>();
        collect(page, cards);
        assertEquals(6, cards.size());
        checkLetters(page);
        float dp = page.getResources().getDisplayMetrics().density;
        int side = Math.round(12 * dp);
        float gap = (cards.get(0).getHeight() - cards.get(0).fixed()) / (float) cards.get(0).gaps();
        for (Card card : cards) {
            String name = card.device.name;
            assertEquals(cards.get(0).getWidth(), card.getWidth(), 2);
            if (page.getWidth() < 600 * dp) { // Beside each other the higher one counts.
                assertEquals(name + " gap", gap, (card.getHeight() - card.fixed()) / (float) card.gaps(), 1.1f);
            }
            List<Label> labels = new ArrayList<>();
            labels(card, labels);
            int left = 0;
            int right = 0;
            for (Label label : labels) {
                assertTrue(name + " fits", label.getLeft() >= side && label.getRight() <= card.getWidth() - side
                        && label.getTop() >= 0 && label.getBottom() <= card.getHeight());
                left += label.getLeft() == side ? 1 : 0;
                right += label.getRight() == card.getWidth() - side ? 1 : 0;
                for (Label other : labels) { // Nothing over each other.
                    assertTrue(name + ": " + label.getText() + " and " + other.getText(), label == other
                            || !android.graphics.Rect.intersects(new android.graphics.Rect(label.getLeft(), label.getTop(),
                            label.getRight(), label.getBottom()), new android.graphics.Rect(other.getLeft(),
                            other.getTop(), other.getRight(), other.getBottom())));
                }
            }
            assertTrue(name + " left", left >= 2);
            assertTrue(name + " right", right >= 1);
            float middle = -1;
            for (int i = 0; i < card.getChildCount(); i++) {
                View view = card.getChildAt(i);
                if (view instanceof SwitchView) {
                    float now = (view.getTop() + view.getBottom()) / 2f;
                    assertTrue(name + " level", middle < 0 || middle == now);
                    middle = now;
                }
            }
            // The name and Details have the same middle.
            Label title = labels.get(0);
            for (Label label : labels) {
                if (label.isClickable()) {
                    assertEquals(name + " Details", (title.getTop() + title.getBottom()) / 2f,
                            (label.getTop() + label.getBottom()) / 2f, 1);
                }
            }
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

    /** Also finds a hidden view. */
    private static View described(View view, String text) {
        if (text.contentEquals(view.getContentDescription() == null ? "" : view.getContentDescription())) {
            return view;
        }
        if (view instanceof android.view.ViewGroup) {
            for (int i = 0; i < ((android.view.ViewGroup) view).getChildCount(); i++) {
                View found = described(((android.view.ViewGroup) view).getChildAt(i), text);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static void collect(View view, List<Card> cards) {
        if (view instanceof Board) {
            cards.addAll(((Board) view).cards());
        } else if (view instanceof android.view.ViewGroup) {
            for (int i = 0; i < ((android.view.ViewGroup) view).getChildCount(); i++) {
                collect(((android.view.ViewGroup) view).getChildAt(i), cards);
            }
        }
    }

    private static Bitmap draw(View view, int width, int height, String name) throws Exception {
        view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
        view.layout(0, 0, width, height);
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(0xFF000000);
        view.draw(new Canvas(bitmap));
        if (!name.isEmpty()) {
            save(bitmap, name);
        }
        return bitmap;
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
        activity.bypass.answer("{\"mode\":\"bypass\",\"left\":2597000," + PUMP + "}", SystemClock.elapsedRealtime(), 0);
        activity.tick(SystemClock.elapsedRealtime());
        return activity;
    }

    @Test
    public void saysMoreWhenADeviceDoesNotAnswer() throws Exception {
        MainActivity activity = filled();
        List<Card> cards = new ArrayList<>();
        collect(activity.findViewById(android.R.id.content), cards);
        Card second = cards.get(1);
        draw2(activity);
        int high = second.getHeight();
        second.device.switches.get(0).asked = SystemClock.elapsedRealtime() - 7000;
        second.device.switches.get(0).wanted = "OFF";
        activity.tick(SystemClock.elapsedRealtime());
        draw(activity.findViewById(android.R.id.content), 720, 1560, "problem");
        checkCards(activity.findViewById(android.R.id.content));
        ArrayList<View> found = new ArrayList<>();
        second.findViewsWithText(found, "No answer", View.FIND_VIEWS_WITH_TEXT);
        assertEquals(1, found.size());
        assertEquals(high, second.getHeight()); // Nothing moved.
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
        bypass(activity, "off", 0, PUMP.replace("750000", "2050000"));
        draw(page, 1080, 2340, "readme-pump-30-minutes");
        bypass(activity, "off", 0, PUMP.replace("750000", "3765000"));
        draw(page, 1080, 2340, "readme-pump-1-hour");
        bypass(activity, "off", 0);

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
            card.choose(true);
        }
        activity.tick(SystemClock.elapsedRealtime());
        draw(page, 1080, 2340, "readme-signal");
        settingsPicture("readme-settings", false);
        MainActivity moving = filled();
        page = moving.findViewById(android.R.id.content);
        draw(page, 1080, 2340, "readme-cards-moving");
        cards.clear();
        collect(page, cards);
        float y = carry(cards.get(4), 500, -220);
        draw(page, 1080, 2340, "readme-cards-moving");
        touch(cards.get(4), android.view.MotionEvent.ACTION_UP, 500, y);
        rest();
        settingsPicture("readme-settings-moved", false);
        new Store(moving).forgetOrder();
        Store fit = new Store(RuntimeEnvironment.getApplication());
        fit.setFits(false);
        draw(filled().findViewById(android.R.id.content), 1080, 2340, "readme-cards-small");
        fit.setFits(true);
        moving = filled();
        moving.pop("Bathroom ON 45 min");
        ShadowLooper.idleMainLooper(300, TimeUnit.MILLISECONDS);
        draw(moving.findViewById(android.R.id.content), 1080, 2340, "readme-message");
        moving.onProblem("The Pi does not answer. Check Wi-Fi", false);
        ShadowLooper.idleMainLooper(5, TimeUnit.SECONDS);
        draw(moving.findViewById(android.R.id.content), 1080, 2340, "readme-connecting");
        ShadowLooper.idleMainLooper(6, TimeUnit.SECONDS);
        draw(moving.findViewById(android.R.id.content), 1080, 2340, "readme-lost");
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

    private static final String PUMP = "\"pump\":{\"running\":true,\"ran\":750000,\"exact\":true,\"heard\":4000}";

    private static void bypass(MainActivity activity, String mode, long left) {
        bypass(activity, mode, left, PUMP);
    }

    private static void bypass(MainActivity activity, String mode, long left, String pump) {
        long now = SystemClock.elapsedRealtime();
        activity.bypass.answer("{\"mode\":\"" + mode + "\",\"left\":" + left + "," + pump + "}", now, 0);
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
        assertEquals("Connecting to " + store.address(), status.getText().toString()); // It may pass by itself.
        ShadowLooper.idleMainLooper(11, TimeUnit.SECONDS);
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
            for (Label label : checkLetters(content)) {
                int[] at = corner(label, content);
                assertTrue(label.getText().toString(), at[0] >= 32 && at[0] + label.getWidth() <= 720 - 32);
            }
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

    private static void send(View view, int action, float x, float y) {
        long time = SystemClock.uptimeMillis();
        android.view.MotionEvent event = android.view.MotionEvent.obtain(time, time, action, x, y, 0);
        view.dispatchTouchEvent(event);
        event.recycle();
    }

    /** A swipe over the settings changes nothing, and only pulling past the end glows. */
    @Test
    @Config(qualifiers = "w360dp-h780dp-port-xxhdpi")
    public void aSwipeIsNotATap() throws Exception {
        SettingsActivity activity = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        View page = activity.findViewById(android.R.id.content);
        draw(page, 1080, 2340, "");
        ArrayList<View> found = new ArrayList<>();
        page.findViewsWithText(found, "Fit cards", View.FIND_VIEWS_WITH_TEXT);
        View fit = found.get(0);
        GlowScroll scroll = (GlowScroll) ((android.view.ViewGroup) page).getChildAt(0);
        int[] at = corner(fit, page);
        float y = at[1] + fit.getHeight() / 2f;
        Store store = new Store(activity);
        // Sideways, and it ends on the same line.
        send(scroll, android.view.MotionEvent.ACTION_DOWN, 300, y);
        send(scroll, android.view.MotionEvent.ACTION_MOVE, 500, y + 5);
        ShadowLooper.idleMainLooper(300, TimeUnit.MILLISECONDS);
        assertEquals(1, fit.getScaleX(), 0);
        send(scroll, android.view.MotionEvent.ACTION_UP, 500, y + 5);
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
        assertTrue(store.fits());
        assertEquals(0, scroll.light(), 0);
        // Up from there: the bottom glows below the finger.
        send(scroll, android.view.MotionEvent.ACTION_DOWN, 200, y);
        for (int i = 1; i <= 10; i++) {
            send(scroll, android.view.MotionEvent.ACTION_MOVE, 200, y - 60 * i);
            ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS);
        }
        ShadowLooper.idleMainLooper(300, TimeUnit.MILLISECONDS);
        assertEquals(-0.85f, scroll.light(), 0.04f);
        assertEquals(200, scroll.fingerX(), 0);
        draw(page, 1080, 2340, "readme-glow");
        send(scroll, android.view.MotionEvent.ACTION_UP, 200, y - 600);
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS);
        assertEquals(0, scroll.light(), 0);
        assertTrue(store.fits());
        // A real tap.
        send(scroll, android.view.MotionEvent.ACTION_DOWN, 300, y);
        send(scroll, android.view.MotionEvent.ACTION_UP, 302, y + 3);
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
        assertFalse(store.fits());
        assertEquals(1, fit.getScaleX(), 0);
        store.setFits(true);
    }

    /** The icon above the cards shows after a move, and lets them glide back. */
    @Test
    @Config(qualifiers = "w360dp-h780dp-port-xxhdpi")
    public void theIconAboveTheCardsPutsThemBack() throws Exception {
        MainActivity activity = filled();
        String usual = names(activity);
        View page = activity.findViewById(android.R.id.content);
        draw(page, 1080, 2340, "");
        View reset = described(page, "Put the cards back in the usual order");
        assertEquals(View.INVISIBLE, reset.getVisibility());
        List<Card> cards = new ArrayList<>();
        collect(page, cards);
        Card third = cards.get(2);
        float y = carry(third, 900, -third.getTop());
        touch(third, android.view.MotionEvent.ACTION_UP, 900, y);
        rest();
        assertEquals(View.VISIBLE, reset.getVisibility());
        Bitmap bitmap = draw(page, 1080, 2340, "readme-cards-moved");
        int last = 0; // It ends where the boxes below it end.
        for (int x = 900; x < 1080; x++) {
            for (int i = 20; i < 120; i++) {
                last = differs(bitmap.getPixel(x, i), 0xFF000000) ? x : last;
            }
        }
        assertEquals(1080 - 36, last + 1, 2);
        reset.performClick();
        assertEquals(View.INVISIBLE, reset.getVisibility());
        draw(page, 1080, 2340, "");
        assertTrue(third.getTop() > 0); // Its place at once, but it is still on its way.
        assertTrue(third.getTranslationY() < -100);
        rest();
        assertEquals(0, third.getTranslationY(), 0);
        assertEquals(usual, names(activity));
        assertFalse(new Store(activity).hasOrder());
    }

    @Test
    public void asksThePiInSteps() throws Exception {
        assertEquals(2000, Bypass.waitAfter(true, false)); // The light just changed.
        assertEquals(2000, Bypass.waitAfter(true, true));
        assertEquals(15_000, Bypass.waitAfter(false, false));
        assertEquals(60_000, Bypass.waitAfter(false, true));
        Bypass bypass = new Bypass(new Store(RuntimeEnvironment.getApplication()), text -> { });
        bypass.answer("{\"mode\":\"off\",\"left\":0}", 1000, 0);
        assertFalse(bypass.isKnown(60_000));
        bypass.light(false, null);
        assertTrue(bypass.isKnown(60_000)); // It is asked less often.
        assertFalse(bypass.isKnown(140_000));
    }

    /** The Pi says since when the pump runs. After 30 minutes its card is orange, and after an hour red. */
    @Test
    public void thePumpWarnsAfterALongTime() throws Exception {
        MainActivity activity = filled();
        View page = activity.findViewById(android.R.id.content);
        draw2(activity);
        List<Card> cards = new ArrayList<>();
        collect(page, cards);
        Card pump = cards.get(5);
        int high = pump.getHeight();
        Object[][] steps = {{0L, "0:00:00", 0xFF2BD49A, 0xFF000000}, {1_799_000L, "0:29:59", 0xFF2BD49A, 0xFF000000},
                {1_800_000L, "0:30:00", 0xFF111111, 0xFFFFB74D}, {3_599_000L, "0:59:59", 0xFF111111, 0xFFFFB74D},
                {3_600_000L, "1:00:00", 0xFF000000, 0xFFC62828}, {36_610_000L, "10:10:10", 0xFF000000, 0xFFC62828}};
        for (Object[] step : steps) {
            bypass(activity, "off", 0, PUMP.replace("750000", step[0].toString()));
            draw2(activity);
            assertEquals(step[1], label(pump, step[1].toString()).getText().toString());
            assertEquals(step[2], label(pump, step[1].toString()).getCurrentTextColor());
            assertEquals(step[2], label(pump, "Motor running").getCurrentTextColor());
            assertEquals(step[3], pump.color);
            assertEquals(0xFF000000, cards.get(4).color); // Only this card.
            assertEquals(high, pump.getHeight()); // Nothing moves.
            checkCards(page);
        }
        // On red everything is black, also what is red or gray on other cards.
        pump.choose(true);
        pump.device.silent = true;
        activity.tick(SystemClock.elapsedRealtime());
        draw2(activity);
        for (String text : new String[] {"No answer", "Pump socket", "Power", "Signal"}) {
            assertEquals(text, 0xFF000000, label(pump, text).getCurrentTextColor());
        }
        checkLetters(page);
        pump.device.silent = false;
        pump.choose(false);
        // It counts by itself until the next answer.
        bypass(activity, "off", 0, PUMP.replace("750000", "1799000"));
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS);
        activity.tick(SystemClock.elapsedRealtime());
        assertEquals(0xFF111111, label(pump, "0:30:01").getCurrentTextColor());
        assertEquals(0xFFFFB74D, pump.color);
        // It already ran when Node-RED started.
        bypass(activity, "off", 0, PUMP.replace("exact\":true", "exact\":false"));
        assertEquals("> 0:12:30", label(pump, "0:12:30").getText().toString());
        // Not sure: no time, and no warning.
        for (String unsure : new String[] {PUMP.replace("4000", "700000").replace("750000", "9000000"),
                "\"pump\":{\"running\":false,\"ran\":0,\"exact\":true,\"heard\":1}", "\"key\":true"}) {
            bypass(activity, "off", 0, unsure);
            assertEquals(null, label(pump, "0:"));
            assertEquals(0xFF2BD49A, label(pump, "Motor running").getCurrentTextColor());
            assertEquals(0xFF000000, pump.color);
        }
        // The socket says at once that it stopped.
        bypass(activity, "off", 0, PUMP.replace("750000", "9000000"));
        activity.onMessage("zigbee2mqtt/Pump socket", "{\"current\":0.01}", false);
        assertEquals(null, label(pump, "2:30"));
        assertEquals(0xFF9AA0A6, label(pump, "Motor stopped").getCurrentTextColor());
        assertEquals(0xFF000000, pump.color);
        draw2(activity);
        assertEquals(high, pump.getHeight());
    }

    private static Label label(Card card, String text) {
        for (int i = 0; i < card.getChildCount(); i++) {
            View view = card.getChildAt(i);
            if (view instanceof Label && ((Label) view).getText().toString().contains(text)) {
                return (Label) view;
            }
        }
        return null;
    }

    /** With big letters nothing may stand over something else. */
    @Test
    @Config(qualifiers = "w360dp-h780dp-port-xxhdpi")
    public void bigLettersStayApart() throws Exception {
        for (float size : new float[] {1.3f, 1.8f}) {
            RuntimeEnvironment.setFontScale(size);
            try {
                for (String language : new String[] {T.ENGLISH, T.INDONESIAN}) {
                    new Store(RuntimeEnvironment.getApplication()).setLanguage(language);
                    MainActivity activity = filled();
                    draw(activity.findViewById(android.R.id.content), 1080, 2340,
                            "big-cards-" + language + (int) (size * 10));
                    List<Card> cards = new ArrayList<>();
                    collect(activity.findViewById(android.R.id.content), cards);
                    for (Card card : cards) {
                        for (int i = 0; i < card.getChildCount(); i++) {
                            View a = card.getChildAt(i);
                            if (a.getVisibility() != View.VISIBLE || a.getWidth() == 0) {
                                continue;
                            }
                            String text = size + " " + card.device.name + " " + (a instanceof Label ? ((Label) a).getText() : a.getClass().getSimpleName());
                            assertTrue(text, a.getLeft() >= 0 && a.getRight() <= card.getWidth());
                            if (a instanceof Label) { // What is drawn stays in its box.
                                assertTrue(text, Label.ink(((Label) a).getPaint(), ((Label) a).shown()).width()
                                        <= a.getWidth() + 2);
                            }
                            for (int j = 0; j < i; j++) {
                                View b = card.getChildAt(j);
                                assertFalse(text + " over " + (b instanceof Label ? ((Label) b).getText() : b.getClass().getSimpleName()),
                                        b.getVisibility() == View.VISIBLE && b.getWidth() > 0 && a.getLeft() < b.getRight()
                                        && b.getLeft() < a.getRight() && a.getTop() < b.getBottom() && b.getTop() < a.getBottom());
                            }
                        }
                    }
                }
            } finally {
                RuntimeEnvironment.setFontScale(1);
                new Store(RuntimeEnvironment.getApplication()).setLanguage(T.SYSTEM);
            }
        }
    }

    @Test
    public void allMessagesFitOnOneLine() {
        MainActivity activity = filled();
        Label status = new Label(activity, Label.LEFT, 15);
        Label pop = new Label(activity, Label.LEFT, 18);
        for (String text : new String[] {"The Pi does not answer. Check Wi-Fi", "Pi tidak menjawab. Periksa Wi-Fi",
                "The SSH version of the Pi does not fit", "Tidak ada perangkat dengan sakelar",
                "The key could not be saved on the Pi", "Kunci tidak bisa disimpan di Pi"}) {
            status.setText(text);
            status.measure(0, 0);
            assertTrue(text, status.getMeasuredWidth() <= 2 * (360 - 12 - 46 - 38));
        }
        for (String text : new String[] {"Ketik kunci bypass di Pengaturan", "Tidak terkirim: tidak ada koneksi",
                "Terlalu cepat: tunggu 42 detik", "The name of the Pi is not known"}) {
            pop.setText(text);
            pop.measure(0, 0);
            assertTrue(text, pop.getMeasuredWidth() <= 2 * (360 - 16 - 24));
        }
    }

    @Test
    public void remembersTheCards() throws Exception {
        Store store = new Store(RuntimeEnvironment.getApplication());
        List<Device> before = Device.parse(DEVICES);
        before.get(3).update("{\"state_right\":\"ON\",\"countdown\":600}", false, 5);
        store.saveCards(before);
        List<Device> after = store.cards();
        assertEquals(before.size(), after.size());
        for (int i = 0; i < before.size(); i++) {
            assertEquals(before.get(i).save(false).toString(), after.get(i).save(false).toString());
        }
        assertEquals(Boolean.TRUE, after.get(3).isOn(after.get(3).timed()));
        assertEquals("Last saved status", after.get(3).heardText(9));
        assertNull(after.get(3).countdownText(9));
        store.prefs.edit().putString("cards", "[{}]").commit();
        assertEquals(0, store.cards().size());

        long now = SystemClock.elapsedRealtime();
        Bypass bypass = new Bypass(store, text -> { });
        bypass.answer("{\"mode\":\"bypass\",\"left\":2000000}", now, 0);
        bypass.save();
        Bypass next = new Bypass(store, text -> { });
        assertTrue(next.isOn(SystemClock.elapsedRealtime()));
        assertFalse(next.isKnown(SystemClock.elapsedRealtime() + 11_000)); // Without an answer.
    }

    /** The same list again must not make new cards. */
    @Test
    public void nothingFlickersAfterConnectingAgain() throws Exception {
        MainActivity activity = filled();
        List<Card> before = cardsOf(activity);
        activity.onProblem("The connection was lost", false);
        activity.onConnected();
        activity.onMessage("zigbee2mqtt/bridge/devices", DEVICES.replace("," + device("aaa", ONE), ""), true);
        assertEquals(before, cardsOf(activity));
        activity.onMessage("zigbee2mqtt/bridge/devices", DEVICES, true);
        assertEquals(before.size() + 1, cardsOf(activity).size());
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
            assertTrue(e.getMessage(), e.getMessage().equals("Wrong password for pi"));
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
