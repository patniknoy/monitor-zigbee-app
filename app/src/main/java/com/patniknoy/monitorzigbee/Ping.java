package com.patniknoy.monitorzigbee;

import static com.patniknoy.monitorzigbee.T.t;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pings an address and looks if SSH is open there. Not on the main thread. */
class Ping {

    private Ping() {
    }

    static String run(String host, int port) {
        if (!host.matches("[A-Za-z0-9][A-Za-z0-9._:-]*")) {
            return t("This is not an address", "Ini bukan alamat");
        }
        StringBuilder out = new StringBuilder();
        try {
            Process ping = new ProcessBuilder("ping", "-c", "4", "-i", "0.5", "-W", "2", host)
                    .redirectErrorStream(true).start();
            try (BufferedReader in = new BufferedReader(new InputStreamReader(ping.getInputStream()))) {
                for (String line = in.readLine(); line != null; line = in.readLine()) {
                    out.append(line).append('\n');
                }
            }
        } catch (IOException e) {
            // Then only SSH tells something.
        }
        String ssh;
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), 3000);
            ssh = "SSH port " + port + t(": open", ": terbuka");
        } catch (IOException | RuntimeException e) {
            ssh = "SSH port " + port + t(": no answer", ": tidak ada jawaban");
        }
        return explain(host, out.toString()) + "\n" + ssh;
    }

    /** Reads what ping printed. */
    static String explain(String host, String out) {
        Matcher count = Pattern.compile("(\\d+) packets transmitted, (\\d+) (?:packets )?received").matcher(out);
        if (!count.find()) {
            return host + t(": ping did not work", ": ping tidak berhasil");
        }
        String text = host + ": " + count.group(2) + t(" of ", " dari ") + count.group(1) + t(" answers", " jawaban");
        Matcher time = Pattern.compile("= [\\d.]+/([\\d.]+)/").matcher(out);
        return time.find() ? text + ", " + Math.max(1, Math.round(Float.parseFloat(time.group(1)))) + " ms" : text;
    }
}
