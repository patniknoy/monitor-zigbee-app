package com.patniknoy.monitorzigbee;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Everything the app remembers. */
class Store {

    final SharedPreferences prefs;

    Store(Context context) {
        prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    String address() {
        return prefs.getString("address", "192.168.1.10");
    }

    String user() {
        return prefs.getString("user", "pi");
    }

    String base() {
        return prefs.getString("base", "zigbee2mqtt");
    }

    /** True after signing in worked with these settings. */
    boolean isReady() {
        return prefs.getBoolean("ready", false);
    }

    void setPi(String address, String user, String base) {
        SharedPreferences.Editor edit = prefs.edit();
        if (!address.equals(address()) || !user.equals(user())) {
            edit.putBoolean("ready", false).remove("password");
        }
        if (!address.equals(address())) {
            edit.remove("hostKey").remove("bypassKey").remove("hostname").remove("cards").remove("timer"); // Another Pi, so another identity.
        }
        edit.putString("address", address).putString("user", user).putString("base", base).apply();
    }

    /** Locked settings cannot be changed until the button is pressed again. */
    boolean isLocked() {
        return prefs.getBoolean("locked", false);
    }

    void setLocked(boolean locked) {
        prefs.edit().putBoolean("locked", locked).apply();
    }

    /** True if the cards share the whole display. */
    boolean fits() {
        return prefs.getBoolean("fits", true);
    }

    void setFits(boolean fits) {
        prefs.edit().putBoolean("fits", fits).apply();
    }

    /** The signal and the last update on the cards. They are always in Details. */
    boolean showsMore() {
        return prefs.getBoolean("showsMore", false);
    }

    void setShowsMore(boolean shows) {
        prefs.edit().putBoolean("showsMore", shows).apply();
    }

    /** Holding a card lifts it, to move it to another place. */
    boolean moves() {
        return prefs.getBoolean("moves", true);
    }

    void setMoves(boolean moves) {
        prefs.edit().putBoolean("moves", moves).apply();
    }

    /** A dark edge around the switches on a card with a light color. */
    boolean hasEdge() {
        return prefs.getBoolean("edge", true);
    }

    void setEdge(boolean edge) {
        prefs.edit().putBoolean("edge", edge).apply();
    }

    /** The cards of the last time, so that the next start shows them at once. */
    void saveCards(List<Device> devices) {
        JSONArray list = new JSONArray();
        for (Device device : devices) {
            list.put(device.save(true));
        }
        prefs.edit().putString("cards", list.toString()).apply();
    }

    List<Device> cards() {
        List<Device> devices = new ArrayList<>();
        try {
            JSONArray list = new JSONArray(prefs.getString("cards", "[]"));
            for (int i = 0; i < list.length(); i++) {
                devices.add(Device.load(list.getJSONObject(i)));
            }
        } catch (JSONException e) {
            devices.clear(); // From another version.
        }
        return sorted(devices);
    }

    /** Changes when Settings signed in, so that the cards connect again. */
    String connection() {
        return isReady() + "|" + address() + "|" + user() + "|" + base() + "|" + prefs.getInt("signedIn", 0);
    }

    void countSignIn() {
        prefs.edit().putInt("signedIn", prefs.getInt("signedIn", 0) + 1).apply();
    }

    /** True if the user moved a card. */
    boolean hasOrder() {
        return prefs.contains("order");
    }

    void forgetOrder() {
        prefs.edit().remove("order").apply();
    }

    /** Remembers the order of these cards, unless it is the usual one. */
    void setOrder(List<Device> devices) {
        List<Device> usual = new ArrayList<>(devices);
        usual.sort(Device.USUAL);
        if (usual.equals(devices)) {
            forgetOrder();
            return;
        }
        JSONArray names = new JSONArray();
        for (Device device : devices) {
            names.put(device.name);
        }
        prefs.edit().putString("order", names.toString()).apply();
    }

    /** In the order of the user. New devices come at the end. */
    List<Device> sorted(List<Device> devices) {
        List<Device> sorted = new ArrayList<>(devices);
        sorted.sort(Device.USUAL);
        List<String> names = new ArrayList<>();
        try {
            JSONArray order = new JSONArray(prefs.getString("order", "[]"));
            for (int i = 0; i < order.length(); i++) {
                names.add(order.getString(i));
            }
        } catch (JSONException e) {
            return sorted;
        }
        sorted.sort(Comparator.comparingInt(device ->
                names.contains(device.name) ? names.indexOf(device.name) : names.size()));
        return sorted;
    }

    /** One of the choices in T. */
    String language() {
        return prefs.getString("language", T.SYSTEM);
    }

    void setLanguage(String language) {
        prefs.edit().putString("language", language).apply();
    }

    /** The name of the Pi, or null if it is not known yet. */
    String hostname() {
        return prefs.getString("hostname", null);
    }

    void setHostname(String name) {
        if (name.matches("[A-Za-z0-9][A-Za-z0-9_-]{0,62}")) {
            prefs.edit().putString("hostname", name).apply();
        }
    }

    /** The address without the port. */
    String host() {
        String address = address();
        return hasPort(address) ? address.substring(0, address.indexOf(':')) : address;
    }

    int port() {
        String address = address();
        try {
            return hasPort(address) ? Integer.parseInt(address.substring(address.indexOf(':') + 1)) : 22;
        } catch (NumberFormatException e) {
            return 22;
        }
    }

    private static boolean hasPort(String address) {
        return address.indexOf(':') > 0 && address.indexOf(':') == address.lastIndexOf(':');
    }

    // The password. It is kept, encrypted, unless the user turns that off.

    boolean keeps() {
        return prefs.getBoolean("keeps", true);
    }

    void setKeeps(boolean keeps) {
        prefs.edit().putBoolean("keeps", keeps).apply();
    }

    boolean hasPassword() {
        return prefs.contains("password");
    }

    String password() {
        return hasPassword() ? Vault.open(prefs.getString("password", "")) : null;
    }

    /** False if this phone cannot encrypt it. Then it is not kept. */
    boolean keepPassword(String password) {
        String closed = Vault.close(password);
        prefs.edit().putString("password", closed).apply();
        return closed != null;
    }

    // The key for the bypass, the set in Node-RED. Encrypted.

    boolean hasBypassKey() {
        return prefs.contains("bypassKey");
    }

    String bypassKey() {
        return hasBypassKey() ? Vault.open(prefs.getString("bypassKey", "")) : null;
    }

    /** False if this phone cannot encrypt it. Then it is not kept. */
    boolean keepBypassKey(String key) {
        String closed = Vault.close(key);
        prefs.edit().putString("bypassKey", closed).apply();
        return closed != null;
    }

    void forgetPassword() {
        prefs.edit().remove("password").apply();
    }

    static String encode(byte[] bytes) {
        return Base64.encodeToString(bytes, Base64.NO_WRAP);
    }

    static byte[] decode(String text) {
        return Base64.decode(text, Base64.NO_WRAP);
    }
}
