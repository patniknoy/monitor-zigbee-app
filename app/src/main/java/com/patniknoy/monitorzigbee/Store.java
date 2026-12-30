package com.patniknoy.monitorzigbee;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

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
            edit.remove("hostKey").remove("bypassKey"); // Another Pi, so another identity.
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

    /** The signal and the last update on the cards. They are always in Details. */
    boolean showsMore() {
        return prefs.getBoolean("showsMore", false);
    }

    void setShowsMore(boolean shows) {
        prefs.edit().putBoolean("showsMore", shows).apply();
    }

    /** One of the choices in T. */
    String language() {
        return prefs.getString("language", T.SYSTEM);
    }

    void setLanguage(String language) {
        prefs.edit().putString("language", language).apply();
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
