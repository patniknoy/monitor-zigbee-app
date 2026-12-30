package com.patniknoy.monitorzigbee;

import static com.patniknoy.monitorzigbee.T.t;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/** One Zigbee2MQTT device with switches. Times are in elapsedRealtime. */
class Device {

    static final class Switch {
        String label;
        String property;
        Object on = "ON";
        Object off = "OFF";
        boolean readable;
        long asked; // When the user pressed it, or 0 if there is nothing to wait for.
        Object wanted;
    }

    /** The order of the cards. Others come after these. */
    private static final String[] ORDER = {"bedroom1", "bedroom2", "diningroom", "bathroom", "middlesocket", "pumpsocket"};
    /** The switch with the timer of the Pi: device and property. */
    private static final String[] TIMED = {"bathroom", "state_right"};
    /** The motor socket, and above how many amperes the motor runs. */
    private static final String MOTOR = "pumpsocket";
    private static final double MOTOR_AMPERE = 1.0;

    /** The order of the cards before the user moves one. */
    static final Comparator<Device> USUAL = (a, b) -> a.rank() != b.rank() ? a.rank() - b.rank()
            : a.name.compareToIgnoreCase(b.name);

    final String name;
    final String model;
    final List<Switch> switches = new ArrayList<>();
    final JSONObject state = new JSONObject();
    boolean hasMeter;
    /** When it last said something, or 0. */
    long heard;
    /** Mosquitto had an old status, but the device itself said nothing yet. */
    boolean saved;
    /** It did not answer the last press. */
    boolean silent;

    private long countdown; // In seconds, from the timer inside a socket.
    private long countdownAt; // When it was heard, or 0 if it is an old status.

    Device(String name, String model) {
        this.name = name;
        this.model = model;
    }

    /** Reads the list of bridge/devices. Only devices with a switch are kept. */
    static List<Device> parse(String text) throws JSONException {
        List<Device> devices = new ArrayList<>();
        JSONArray list = new JSONArray(text);
        for (int i = 0; i < list.length(); i++) {
            JSONObject json = list.getJSONObject(i);
            JSONObject definition = json.optJSONObject("definition");
            if (definition == null || json.optBoolean("disabled")) {
                continue;
            }
            Device device = new Device(json.getString("friendly_name"),
                    (definition.optString("vendor") + " " + definition.optString("model")).trim());
            JSONArray exposes = definition.optJSONArray("exposes");
            for (int j = 0; exposes != null && j < exposes.length(); j++) {
                device.addExpose(exposes.getJSONObject(j));
            }
            if (!device.switches.isEmpty()) {
                devices.add(device);
            }
        }
        devices.sort(USUAL);
        return devices;
    }

    private void addExpose(JSONObject expose) throws JSONException {
        String type = expose.optString("type");
        String property = expose.optString("property");
        if (property.equals("power") || property.equals("current") || property.equals("energy")) {
            hasMeter = true;
        }
        JSONArray features = expose.optJSONArray("features");
        if (features == null || !type.equals("switch") && !type.equals("light")) {
            return;
        }
        for (int i = 0; i < features.length(); i++) {
            JSONObject feature = features.getJSONObject(i);
            if (!feature.optString("name").equals("state")) {
                continue;
            }
            Switch one = new Switch();
            one.property = feature.optString("property", "state");
            String end = feature.optString("endpoint", expose.optString("endpoint"));
            one.label = end.isEmpty() ? t("Switch", "Sakelar")
                    : end.equals("left") ? t("Left", "Kiri") : end.equals("right") ? t("Right", "Kanan")
                    : end.substring(0, 1).toUpperCase(Locale.ROOT) + end.substring(1);
            if (feature.has("value_on")) {
                one.on = feature.get("value_on");
                one.off = feature.opt("value_off");
            }
            one.readable = (feature.optInt("access") & 4) != 0;
            switches.add(one);
        }
    }

    private static String plain(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[\\s_]", "");
    }

    private int rank() {
        for (int i = 0; i < ORDER.length; i++) {
            if (plain(name).endsWith(ORDER[i])) {
                return i;
            }
        }
        return ORDER.length;
    }

    String title() {
        return name.replace('_', ' ');
    }

    boolean isMotor() {
        return plain(name).equals(MOTOR);
    }

    /** The switch with a timer, or null. */
    Switch timed() {
        if (plain(name).equals(TIMED[0])) {
            for (Switch one : switches) {
                if (one.property.equals(TIMED[1])) {
                    return one;
                }
            }
        }
        return null;
    }

    /** True, false, or null if it is not known yet. */
    Boolean isOn(Switch one) {
        Object value = state.opt(one.property);
        return value == null || value == JSONObject.NULL ? null
                : String.valueOf(value).equals(String.valueOf(one.on));
    }

    /** True, false, or null if it is not known yet. */
    Boolean isRunning() {
        double ampere = state.optDouble("current", Double.NaN);
        return Double.isNaN(ampere) ? null : ampere > MOTOR_AMPERE;
    }

    /** Takes over a status message. */
    void update(String text, boolean retained, long now) throws JSONException {
        JSONObject json = new JSONObject(text);
        for (Iterator<String> keys = json.keys(); keys.hasNext(); ) {
            String key = keys.next();
            state.put(key, json.get(key));
        }
        if (retained) {
            saved = heard == 0;
        } else {
            heard = now;
            saved = false;
            silent = false;
        }
        for (Switch one : switches) {
            if (one.asked != 0 && String.valueOf(one.wanted).equals(String.valueOf(state.opt(one.property)))) {
                one.asked = 0;
            }
        }
        long left = state.optLong("countdown", 0);
        if (left != countdown) { // Other messages repeat the old number.
            countdown = left;
            countdownAt = retained ? 0 : now;
        }
    }

    /** The message that sets a switch. */
    static String setting(Switch one, Object value) {
        try {
            return new JSONObject().put(one.property, value).toString();
        } catch (JSONException e) {
            throw new IllegalArgumentException(e);
        }
    }

    /** The message that asks for the state, or null if the device cannot be asked. */
    String question() {
        JSONObject json = new JSONObject();
        try {
            for (Switch one : switches) {
                if (one.readable) {
                    json.put(one.property, "");
                }
            }
        } catch (JSONException e) {
            return null;
        }
        return json.length() == 0 ? null : json.toString();
    }

    /** Hours, minutes and seconds, such as 0:04:33. */
    static String clock(long millis) {
        long seconds = Math.max(0, millis) / 1000;
        return String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
    }

    /** The timer inside a socket, or null if it is not running. */
    String countdownText(long now) {
        if (countdown <= 0) {
            return null;
        }
        if (countdownAt == 0) { // An old status, so there is less time left.
            return t("Countdown below ", "Hitung mundur di bawah ") + clock(countdown * 1000);
        }
        long left = countdown * 1000 - (now - countdownAt);
        return left <= 0 ? null : t("Countdown ", "Hitung mundur ") + clock(left + 999);
    }

    /** With showsAll false, only when there is no status at all. */
    String heardText(long now, boolean showsAll) {
        return showsAll || heard == 0 && !saved ? heardText(now) : "";
    }

    String heardText(long now) {
        if (heard == 0) {
            return saved ? t("Last saved status", "Status tersimpan terakhir") : t("No status yet", "Belum ada status");
        }
        long minutes = (now - heard) / 60_000;
        return minutes < 1 ? t("Heard just now", "Diperbarui baru saja") : minutes < 60 ? t("Heard ", "Diperbarui ") + minutes + t(" min ago", " menit lalu")
                : t("Heard ", "Diperbarui ") + minutes / 60 + t(" h ago", " jam lalu");
    }

    /** A reading such as "Power 257 W", or with "-" if there is none. */
    String reading(String label, String property, String unit) {
        Object value = state.opt(property);
        return label + " " + (value == null || value == JSONObject.NULL ? "-" : value + " " + unit);
    }
}
