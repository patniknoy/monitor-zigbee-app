package com.patniknoy.monitorzigbee;

import static com.patniknoy.monitorzigbee.T.t;

import com.jcraft.jsch.Channel;
import com.jcraft.jsch.ChannelDirectTCPIP;
import com.jcraft.jsch.ChannelExec;
import com.jcraft.jsch.HostKey;
import com.jcraft.jsch.HostKeyRepository;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.KeyPair;
import com.jcraft.jsch.Session;
import com.jcraft.jsch.UIKeyboardInteractive;
import com.jcraft.jsch.UserInfo;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * The way to the Pi. The password is only used to add the app's own key there. That key can only
 * reach Mosquitto: no commands and no files.
 */
class Ssh {

    /** A problem in plain words. */
    static class Problem extends IOException {
        final boolean needsPassword;
        final boolean otherPi;
        final boolean onlyKeys;

        Problem(String text, boolean needsPassword, boolean otherPi, boolean onlyKeys) {
            super(text);
            this.needsPassword = needsPassword;
            this.otherPi = otherPi;
            this.onlyKeys = onlyKeys;
        }
    }

    static final String MOSQUITTO = "127.0.0.1";
    static final int MOSQUITTO_PORT = 1883;
    private static final int TIMEOUT = 8000;
    private static final String MACS = "hmac-sha2-256-etm@openssh.com,hmac-sha2-256,"
            + "hmac-sha2-512-etm@openssh.com,hmac-sha2-512";

    private final Store store;
    private boolean otherPi;

    Ssh(Store store) {
        this.store = store;
    }

    /** Adds the app's key to the Pi with the password, and checks that the key works. */
    void signIn(String password) throws IOException {
        try {
            makeKey();
            Session session = connect(password);
            try {
                addKey(session);
                askName(session);
            } finally {
                session.disconnect();
            }
        } catch (JSchException e) {
            throw explain(e, true);
        }
        connectWithKey().disconnect();
        store.prefs.edit().putBoolean("ready", true).apply();
    }

    private void makeKey() throws JSchException, IOException {
        if (store.prefs.contains("key")) {
            return;
        }
        KeyPair pair = KeyPair.genKeyPair(new JSch(), KeyPair.ECDSA, 256);
        ByteArrayOutputStream key = new ByteArrayOutputStream();
        pair.writePrivateKey(key);
        ByteArrayOutputStream open = new ByteArrayOutputStream();
        pair.writePublicKey(open, "monitor-zigbee");
        store.prefs.edit().putString("key", Store.encode(key.toByteArray()))
                .putString("publicKey", open.toString("UTF-8").trim()).commit();
    }

    /** The line for authorized_keys. It lets the key reach Mosquitto and nothing else. */
    private String keyLine() {
        return "command=\"/bin/false\",no-pty,no-agent-forwarding,no-X11-forwarding,"
                + "permitopen=\"" + MOSQUITTO + ":" + MOSQUITTO_PORT + "\" "
                + store.prefs.getString("publicKey", "");
    }

    /** A command that adds the key from another computer that can already reach the Pi. */
    String keyCommand() {
        return "echo '" + keyLine() + "' | ssh " + (store.port() == 22 ? "" : "-p " + store.port() + " ")
                + store.user() + "@" + store.host()
                + " 'umask 077; mkdir -p ~/.ssh; cat >> ~/.ssh/authorized_keys'";
    }

    private void addKey(Session session) throws JSchException, IOException {
        String line = keyLine();
        String file = "~/.ssh/authorized_keys";
        ChannelExec exec = (ChannelExec) session.openChannel("exec");
        exec.setCommand("umask 077; mkdir -p ~/.ssh && touch " + file
                + " && { grep -qxF '" + line + "' " + file
                // The last line of the file may have no line end.
                + " || { [ -z \"$(tail -c 1 " + file + ")\" ] || echo >> " + file + "; echo '"
                + line + "' >> " + file + "; }; }");
        InputStream in = exec.getInputStream();
        exec.connect(TIMEOUT);
        while (in.read() >= 0) {
            // Until it is done.
        }
        for (int i = 0; i < 50 && !exec.isClosed(); i++) {
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                throw new IOException("Stopped");
            }
        }
        if (exec.getExitStatus() != 0) {
            throw new Problem(t("The key could not be saved on the Pi", "Kunci tidak bisa disimpan di Pi"), true, false, false);
        }
    }

    /** The key cannot run commands, so the name is asked while signing in with the password. */
    private void askName(Session session) {
        try {
            ChannelExec exec = (ChannelExec) session.openChannel("exec");
            exec.setCommand("hostname");
            InputStream in = exec.getInputStream();
            exec.connect(TIMEOUT);
            ByteArrayOutputStream name = new ByteArrayOutputStream();
            for (int next = in.read(); next >= 0 && name.size() < 100; next = in.read()) {
                name.write(next);
            }
            exec.disconnect();
            store.setHostname(name.toString("UTF-8").trim().split("\\.")[0]);
        } catch (JSchException | IOException e) {
            // Only the name is missing.
        }
    }

    /** Connects with the key. If the Pi forgot it and the password is kept, adds it again. */
    Session open() throws IOException {
        try {
            return connectWithKey();
        } catch (Problem e) {
            String password = e.needsPassword && !e.otherPi ? store.password() : null;
            if (password == null) {
                throw e;
            }
            signIn(password);
            return connectWithKey();
        }
    }

    private Session connectWithKey() throws IOException {
        try {
            makeKey();
            return connect(null);
        } catch (JSchException e) {
            throw explain(e, false);
        }
    }

    /** Opens the tunnel to Mosquitto. Its streams are the connection. */
    static Channel tunnel(Session session) throws IOException {
        try {
            ChannelDirectTCPIP channel = (ChannelDirectTCPIP) session.openChannel("direct-tcpip");
            channel.setHost(MOSQUITTO);
            channel.setPort(MOSQUITTO_PORT);
            channel.getInputStream(); // Before connecting, so that nothing gets lost.
            channel.connect(TIMEOUT);
            return channel;
        } catch (JSchException e) {
            throw new Problem(t("Mosquitto does not answer", "Mosquitto tidak menjawab"), false, false, false);
        }
    }

    private Session connect(String password) throws JSchException {
        otherPi = false;
        JSch jsch = new JSch();
        if (password == null) {
            jsch.addIdentity("monitor-zigbee", Store.decode(store.prefs.getString("key", "")), null, null);
        }
        jsch.setHostKeyRepository(new KnownPi());
        Session session = jsch.getSession(store.user(), store.host(), store.port());
        // Only what every Android since 8.0 can do by itself.
        session.setConfig("kex", "ecdh-sha2-nistp256,ecdh-sha2-nistp384,ecdh-sha2-nistp521,"
                + "diffie-hellman-group14-sha256");
        session.setConfig("server_host_key", "ecdsa-sha2-nistp256,rsa-sha2-512,rsa-sha2-256");
        session.setConfig("cipher.c2s", "aes128-ctr,aes256-ctr");
        session.setConfig("cipher.s2c", "aes128-ctr,aes256-ctr");
        // The APK holds only what is named here. See proguard.pro.
        session.setConfig("mac.c2s", MACS);
        session.setConfig("mac.s2c", MACS);
        session.setConfig("CheckCiphers", "");
        session.setConfig("CheckKexes", "");
        session.setConfig("CheckSignatures", "");
        session.setConfig("PubkeyAcceptedAlgorithms", "ecdsa-sha2-nistp256");
        session.setConfig("StrictHostKeyChecking", "yes");
        session.setConfig("PreferredAuthentications",
                password == null ? "publickey" : "password,keyboard-interactive");
        if (password != null) {
            session.setPassword(password);
            session.setUserInfo(new Answer(password));
        }
        session.setServerAliveInterval(10_000); // Notices a lost connection in about 20 seconds.
        session.setServerAliveCountMax(1);
        session.setDaemonThread(true);
        session.connect(TIMEOUT);
        return session;
    }

    private Problem explain(JSchException e, boolean withPassword) {
        String text = String.valueOf(e.getMessage());
        if (otherPi) {
            return new Problem(t("Another computer answers here", "Komputer lain menjawab di sini"), true, true, false);
        }
        if (text.startsWith("Auth ") || text.contains("authentication failures")) {
            if (!withPassword) {
                return new Problem(t("Sign in again in Settings", "Masuk lagi di Pengaturan"),
                        true, false, false);
            }
            // The message ends with what the Pi accepts, such as: for methods 'publickey,password'
            if (text.contains("methods '") && !text.contains("password") && !text.contains("keyboard")) {
                return new Problem(t("The Pi accepts only SSH keys", "Pi hanya menerima kunci SSH"), true, false, true);
            }
            return new Problem(t("Wrong password for ", "Kata sandi salah untuk ") + store.user(), true, false, false);
        }
        if (text.contains("Algorithm negotiation")) {
            return new Problem(t("The SSH version of the Pi does not fit", "Versi SSH di Pi tidak cocok"), false, false, false);
        }
        if (e.getCause() instanceof IOException || text.contains("timeout") || text.contains("UnknownHost")) {
            return new Problem(t("The Pi does not answer. Check the Wi-Fi", "Pi tidak menjawab. Periksa Wi-Fi"), false, false, false);
        }
        return new Problem("SSH: " + text, false, false, false);
    }

    /** Remembers who answered the first time, and accepts nobody else after that. */
    private class KnownPi implements HostKeyRepository {
        @Override
        public int check(String host, byte[] key) {
            String known = store.prefs.getString("hostKey", null);
            String now = Store.encode(key);
            if (known == null) {
                store.prefs.edit().putString("hostKey", now).apply();
                return OK;
            }
            otherPi = !known.equals(now);
            return otherPi ? CHANGED : OK;
        }

        @Override
        public void add(HostKey key, UserInfo info) {
        }

        @Override
        public void remove(String host, String type) {
        }

        @Override
        public void remove(String host, String type, byte[] key) {
        }

        @Override
        public String getKnownHostsRepositoryID() {
            return "monitor-zigbee";
        }

        @Override
        public HostKey[] getHostKey() {
            return new HostKey[0];
        }

        @Override
        public HostKey[] getHostKey(String host, String type) {
            return new HostKey[0];
        }
    }

    /** Some servers ask for the password as a question. */
    private static class Answer implements UserInfo, UIKeyboardInteractive {
        private final String password;
        private boolean asked;

        Answer(String password) {
            this.password = password;
        }

        @Override
        public String[] promptKeyboardInteractive(String destination, String name, String instruction,
                String[] prompt, boolean[] echo) {
            if (asked && prompt.length > 0) {
                return null; // The first answer was wrong.
            }
            asked = prompt.length > 0;
            String[] answers = new String[prompt.length];
            java.util.Arrays.fill(answers, password);
            return answers;
        }

        @Override
        public String getPassphrase() {
            return null;
        }

        @Override
        public String getPassword() {
            return password;
        }

        @Override
        public boolean promptPassword(String message) {
            return false;
        }

        @Override
        public boolean promptPassphrase(String message) {
            return false;
        }

        @Override
        public boolean promptYesNo(String message) {
            return false;
        }

        @Override
        public void showMessage(String message) {
        }
    }
}
