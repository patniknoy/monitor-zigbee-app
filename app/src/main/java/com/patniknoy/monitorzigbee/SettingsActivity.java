package com.patniknoy.monitorzigbee;

import static com.patniknoy.monitorzigbee.T.t;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.IOException;

/** Address, user and password of the Pi, ping, and the lock. */
public class SettingsActivity extends Activity {

    private static final int WHITE = 0xFFF1F3F4;
    private static final int GRAY = 0xFF9AA0A6;
    private static final int GOOD = 0xFF2BD49A;
    private static final int WARN = 0xFFFFC107;
    private static final int BAD = 0xFFFF6B60;
    private static final int HIDDEN = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
    private static final int VISIBLE = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD;

    private final Handler main = new Handler(Looper.getMainLooper());
    private Store store;
    private LinearLayout page;
    private EditText address;
    private EditText user;
    private EditText password;
    private EditText base;
    private EditText bypassKey;
    private TextView ping;
    private TextView pingText;
    private TextView show;
    private TextView keep;
    private TextView connect;
    private TextView message;
    private TextView lock;
    private TextView fit;
    private TextView move;
    private ImageView reset;
    private TextView more;
    private TextView language;
    private boolean shown;
    private boolean keeps;
    private boolean busy;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        store = new Store(this);
        T.load(store);
        // Keeps the password out of screenshots and the list of recent apps.
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(px(16), px(12), px(16), px(20));
        page.setFocusableInTouchMode(true); // So that the keyboard does not open by itself.
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true); // Fits the display, and scrolls if that is too tight.
        scroll.addView(page);
        setContentView(scroll);

        text("Raspberry Pi", 20, WHITE, 0);
        LinearLayout first = row(0);
        LinearLayout second = row(8);
        address = field(first, t("IP address", "Alamat IP"), store.address(),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        ping = button(first, "Ping");
        ping.setOnClickListener(v -> ping());
        user = field(second, t("User", "Pengguna"), store.user(), VISIBLE);
        base = field(second, t("Zigbee2MQTT topic", "Topik Zigbee2MQTT"), store.base(),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        pingText = text("", 14, GRAY, 0);
        pingText.setVisibility(View.GONE);
        page.removeView(pingText);
        page.addView(pingText, 2); // Below the address.
        password = field(row(8), t("Password of this user", "Kata sandi pengguna ini"), "", HIDDEN);
        password.setSaveEnabled(false);
        bypassKey = field(row(8), t("Bypass key, as set in Node-RED", "Kunci bypass, seperti di Node-RED"),
                "", HIDDEN);
        bypassKey.setSaveEnabled(false);
        space();
        show = option();
        show.setOnClickListener(v -> {
            shown = !shown;
            for (EditText field : new EditText[] {password, bypassKey}) {
                field.setInputType(shown ? VISIBLE : HIDDEN);
                field.setTypeface(Typeface.DEFAULT);
                field.setSelection(field.length());
            }
            refresh();
        });
        keeps = store.keeps();
        keep = option();
        keep.setOnClickListener(v -> {
            keeps = !keeps;
            store.setKeeps(keeps);
            if (!keeps) {
                store.forgetPassword();
            }
            refresh();
        });
        text(t("Leave this on if the Pi is write-protected. It forgets this phone at every restart, and "
                + "then the app signs in again by itself. The password is encrypted.",
                "Biarkan aktif jika Pi dilindungi dari penulisan. Pi melupakan ponsel ini setiap kali dinyalakan "
                + "ulang, lalu aplikasi masuk lagi sendiri. Kata sandi dienkripsi."), 13, GRAY, 0);
        space();
        LinearLayout buttons = row(8);
        connect = button(buttons, t("Save and connect", "Simpan dan hubungkan"));
        connect.setOnClickListener(v -> save());
        lock = button(buttons, "");
        lock.setOnClickListener(v -> {
            store.setLocked(!store.isLocked());
            refresh();
        });
        message = text("", 15, GRAY, 4);
        message.setVisibility(View.GONE);
        space();
        fit = option();
        fit.setOnClickListener(v -> {
            store.setFits(!store.fits());
            refresh();
        });
        moving();
        more = option();
        more.setOnClickListener(v -> {
            store.setShowsMore(!store.showsMore());
            refresh();
        });
        language = option();
        language.setOnClickListener(v -> chooseLanguage());
        space();
        text(t(BuildConfig.BUILD_TEXT, BuildConfig.BUILD_TEXT_ID), 13, GRAY, 4).setGravity(Gravity.CENTER);
        if (store.isReady()) {
            say(t("Signed in", "Sudah masuk"), GOOD);
        }
        refresh();
    }

    @Override
    protected void onStop() {
        super.onStop();
        password.setText("");
        bypassKey.setText("");
    }

    private int px(float size) {
        return Math.round(size * getResources().getDisplayMetrics().density);
    }

    private void add(View view, int width, int height, int top) {
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(width, height);
        place.topMargin = px(top);
        page.addView(view, place);
    }

    private TextView text(String text, float size, int color, int top) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setPadding(0, px(4), 0, px(2));
        add(view, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, top);
        return view;
    }

    /** Room that grows if the display is higher than needed. */
    private void space() {
        page.addView(new View(this), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
    }

    private LinearLayout row(int top) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.BOTTOM);
        add(row, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, top);
        return row;
    }

    /** Things beside each other share the width, with some room between them. */
    private void addTo(LinearLayout row, View view, int height, float share) {
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(0, height, share);
        place.leftMargin = row.getChildCount() == 0 ? 0 : px(16);
        row.addView(view, place);
    }

    /** All texts start at the same place, so the fields have a line below and no space at the left. */
    private EditText field(LinearLayout row, String label, String value, int type) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(this);
        name.setText(label);
        name.setTextSize(14);
        name.setTextColor(GRAY);
        name.setSingleLine();
        box.addView(name);
        EditText field = new EditText(this);
        field.setSingleLine(); // Before the type, or a password is not hidden.
        field.setInputType(type);
        field.setTypeface(Typeface.DEFAULT); // Or a password gets the letters of a typewriter.
        field.setText(value);
        field.setTextSize(18);
        field.setContentDescription(label);
        GradientDrawable line = new GradientDrawable();
        line.setColor(0xFF5F6368);
        LayerDrawable back = new LayerDrawable(new android.graphics.drawable.Drawable[] {line});
        back.setLayerGravity(0, Gravity.BOTTOM | Gravity.FILL_HORIZONTAL);
        back.setLayerHeight(0, Math.max(1, px(1)));
        field.setBackground(back);
        field.setPadding(0, px(4), 0, px(6));
        box.addView(field, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(38)));
        addTo(row, box, ViewGroup.LayoutParams.WRAP_CONTENT, 2);
        return field;
    }

    private TextView button(LinearLayout row, String text) {
        TextView button = new TextView(this);
        button.setText(text);
        button.setTextSize(16);
        button.setTextColor(WHITE);
        button.setGravity(Gravity.CENTER);
        GradientDrawable box = new GradientDrawable();
        box.setColor(0xFF2A2F32);
        box.setStroke(Math.max(1, px(1)), 0xFF5F6368);
        box.setCornerRadius(px(4));
        button.setBackground(box);
        Bounce.on(button);
        addTo(row, button, px(44), row.getChildCount() == 0 ? 2 : 1);
        return button;
    }

    /** A line that can be turned on and off. */
    private TextView option() {
        TextView option = new TextView(this);
        option.setTextSize(16);
        option.setGravity(Gravity.CENTER_VERTICAL);
        Bounce.on(option);
        add(option, ViewGroup.LayoutParams.MATCH_PARENT, px(38), 0);
        return option;
    }

    /** The option to move cards. After a move, an icon behind it puts them back. */
    private void moving() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.TOP); // Lines up the baselines.
        add(row, ViewGroup.LayoutParams.MATCH_PARENT, px(38), 0);
        move = option();
        page.removeView(move);
        move.setOnClickListener(v -> {
            store.setMoves(!store.moves());
            refresh();
        });
        row.addView(move, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(38)));
        reset = new ImageView(this);
        reset.setImageResource(R.drawable.ic_reset);
        reset.setContentDescription(t("Put the cards back in the usual order", "Kembalikan urutan kartu"));
        reset.setPadding(px(6), 0, px(10), px(10)); // The icon is 28 dp, and a finger can hit more.
        reset.setBaseline(px(28 * 20.4f / 24)); // The bottom of the arrow stands on the line of the text.
        reset.setOnClickListener(v -> {
            store.forgetOrder();
            refresh();
        });
        Bounce.on(reset);
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(px(44), px(38));
        // Four spaces after the text. The icon has 6 and 4.2 dp of its own room at the left.
        place.leftMargin = Math.round(move.getPaint().measureText("    ")) - px(10.2f);
        row.addView(reset, place);
    }

    private static void set(TextView option, String text, boolean on) {
        option.setText(text + (on ? t(": On", ": Aktif") : t(": Off", ": Nonaktif")));
        option.setTextColor(on ? SwitchView.GREEN : WHITE);
    }

    private void chooseLanguage() {
        String[] values = {T.SYSTEM, T.ENGLISH, T.INDONESIAN};
        new AlertDialog.Builder(this).setTitle("Language / Bahasa")
                .setItems(languages(), (d, which) -> {
                    store.setLanguage(values[which]);
                    recreate();
                }).show();
    }

    private static String[] languages() {
        return new String[] {t("Same as the phone", "Sama dengan ponsel"), "English", "Indonesia"};
    }

    private void refresh() {
        boolean locked = store.isLocked();
        set(show, t("Show password and key", "Tampilkan kata sandi dan kunci"), shown);
        set(keep, t("Keep password on this phone", "Simpan kata sandi di ponsel ini"), keeps);
        password.setHint(store.hasPassword() ? t("Kept, encrypted", "Tersimpan, terenkripsi") : "");
        bypassKey.setHint(store.hasBypassKey() ? t("Kept, encrypted", "Tersimpan, terenkripsi") : t("Only for the swipe", "Hanya untuk geser"));
        for (View view : new View[] {address, user, password, base, bypassKey, show, keep, connect}) {
            boolean usable = !locked && !(busy && view == connect);
            view.setEnabled(usable);
            view.setAlpha(usable ? 1 : 0.45f);
        }
        set(fit, t("Fit cards to the screen", "Paskan kartu ke layar"), store.fits());
        set(move, t("Hold a card to move it", "Tahan kartu untuk memindahkan"), store.moves());
        reset.setVisibility(store.hasOrder() ? View.VISIBLE : View.INVISIBLE);
        set(more, t("Show signal and last update", "Tampilkan sinyal dan pembaruan"), store.showsMore());
        String chosen = store.language();
        language.setText(t("Language: ", "Bahasa: ")
                + languages()[chosen.equals(T.ENGLISH) ? 1 : chosen.equals(T.INDONESIAN) ? 2 : 0]);
        language.setTextColor(WHITE);
        lock.setText(locked ? t("Unlock", "Buka") : t("Lock", "Kunci"));
    }

    private void say(String text, int color) {
        message.setText(text);
        message.setTextColor(color);
        message.setVisibility(View.VISIBLE);
    }

    private void ping() {
        String typed = address.getText().toString().trim();
        int colon = typed.indexOf(':');
        String host = colon > 0 ? typed.substring(0, colon) : typed;
        int port = 22;
        if (colon > 0) {
            try {
                port = Math.min(65535, Math.max(1, Integer.parseInt(typed.substring(colon + 1))));
            } catch (NumberFormatException e) {
                // Then the normal one.
            }
        }
        int ssh = port;
        ping.setEnabled(false);
        pingText.setVisibility(View.VISIBLE);
        pingText.setTextColor(GRAY);
        pingText.setText(t("Pinging ", "Ping ke ") + host + "...");
        new Thread(() -> {
            String result = Ping.run(host, ssh);
            main.post(() -> {
                ping.setEnabled(true);
                pingText.setText(result);
                pingText.setTextColor(result.endsWith(t(": open", ": terbuka")) ? GOOD : BAD);
            });
        }).start();
    }

    private void save() {
        String newAddress = address.getText().toString().trim();
        String newUser = user.getText().toString().trim();
        String newBase = base.getText().toString().trim().replaceAll("/+$", "");
        String secret = password.getText().toString();
        if (newAddress.isEmpty() || newUser.isEmpty() || newBase.isEmpty()) {
            say(t("Fill in the address, user and topic", "Isi alamat, pengguna dan topik"), WARN);
            return;
        }
        store.setPi(newAddress, newUser, newBase);
        String newKey = bypassKey.getText().toString().trim();
        boolean keyKept = newKey.isEmpty() || store.keepBypassKey(newKey);
        bypassKey.setText("");
        busy = true;
        refresh();
        say(t("Connecting...", "Menghubungkan..."), GRAY);
        new Thread(() -> {
            IOException problem = null;
            try {
                Ssh ssh = new Ssh(store);
                String kept = secret.isEmpty() && store.hostname() == null ? store.password() : null;
                if (kept != null) {
                    ssh.signIn(kept); // Also asks the name of the Pi.
                } else if (secret.isEmpty()) {
                    ssh.open().disconnect(); // The key may be there already.
                    store.prefs.edit().putBoolean("ready", true).apply();
                } else {
                    ssh.signIn(secret);
                }
            } catch (IOException e) {
                problem = e;
            }
            boolean kept = problem != null || secret.isEmpty() || !keeps || store.keepPassword(secret);
            IOException result = problem;
            int key = problem != null ? Bypass.KEY_NOT_CHECKED : Bypass.checkKey(store);
            String more = !keyKept ? t("\nThis phone cannot encrypt the bypass key, so it is not kept", "\nPonsel ini tidak bisa mengenkripsi kunci bypass, jadi tidak disimpan")
                    : key == Bypass.KEY_RIGHT ? t("\nThe bypass key is right", "\nKunci bypass benar")
                    : key == Bypass.KEY_WRONG ? t("\nThe bypass key is wrong", "\nKunci bypass salah")
                    : store.hasBypassKey() ? t("\nThe bypass key could not be checked", "\nKunci bypass tidak bisa diperiksa") : "";
            boolean fine = keyKept && (key == Bypass.KEY_RIGHT || !store.hasBypassKey());
            main.post(() -> done(result, secret.isEmpty(), kept, more, fine));
        }).start();
    }

    private void done(IOException problem, boolean noPassword, boolean kept, String more, boolean fine) {
        if (isDestroyed()) {
            return;
        }
        busy = false;
        if (problem == null) {
            password.setText("");
            say((kept ? t("Connected. Go back to see the devices", "Terhubung. Kembali untuk melihat perangkat")
                    : t("Connected, but this phone cannot encrypt the password, so it is not kept", "Terhubung, tetapi ponsel ini tidak bisa mengenkripsi kata sandi, jadi tidak disimpan")) + more,
                    kept && fine ? GOOD : WARN);
            refresh();
            return;
        }
        refresh();
        Ssh.Problem known = problem instanceof Ssh.Problem ? (Ssh.Problem) problem : null;
        if (known != null && known.needsPassword && !known.otherPi && noPassword) {
            say(t("Type the password", "Ketik kata sandi"), WARN);
            return;
        }
        say(problem.getMessage(), BAD);
        if (known != null && known.otherPi) {
            new AlertDialog.Builder(this).setTitle(t("Another computer answers", "Komputer lain menjawab"))
                    .setMessage(t("The identity at this address is not the one from before. Go on only "
                            + "if you installed the Pi again or replaced it.",
                            "Identitas di alamat ini berbeda dari sebelumnya. Lanjutkan hanya jika Anda "
                            + "memasang ulang atau mengganti Pi."))
                    .setPositiveButton(t("Trust the new one", "Percayai yang baru"), (d, w) -> {
                        store.prefs.edit().remove("hostKey").putBoolean("ready", false).apply();
                        save();
                    })
                    .setNegativeButton(t("Cancel", "Batal"), null).show();
        } else if (known != null && known.onlyKeys) {
            String command = new Ssh(store).keyCommand();
            new AlertDialog.Builder(this).setTitle(t("This Pi accepts only keys", "Pi ini hanya menerima kunci SSH"))
                    .setMessage(t("Run one command on a computer that can already sign in to the Pi. It "
                            + "adds the key of this phone, and holds nothing secret. Then press Save and "
                            + "connect here, without a password.\n\nIf the Pi is write-protected, unlock it "
                            + "first, or it forgets the key at the next restart.",
                            "Jalankan satu perintah di komputer yang sudah bisa masuk ke Pi. Perintah itu "
                            + "menambahkan kunci ponsel ini dan tidak berisi rahasia. Lalu tekan Simpan dan "
                            + "hubungkan di sini, tanpa kata sandi.\n\nJika Pi dilindungi dari penulisan, "
                            + "buka dulu, atau Pi melupakan kunci itu saat dinyalakan ulang."))
                    .setPositiveButton(t("Send command", "Kirim perintah"), (d, w) -> startActivity(Intent.createChooser(
                            new Intent(Intent.ACTION_SEND).setType("text/plain")
                                    .putExtra(Intent.EXTRA_TEXT, command), t("Send command", "Kirim perintah"))))
                    .setNegativeButton(t("Close", "Tutup"), null).show();
        }
    }
}
