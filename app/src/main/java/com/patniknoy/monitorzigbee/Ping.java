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

    /** The end of the text if everything is fine. */
    static String open() {
        return t("SSH open", "SSH terbuka");
    }

    /** One line, such as: Ping 4 of 4, 5 ms, SSH open. */
    static String run(String host, int port) {
        if (!host.matches("[A-Za-z0-9][A-Za-z0-9._:-]*")) {
            return t("This is not an address", "Ini bukan alamat yang benar");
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
            ssh = open();
        } catch (IOException | RuntimeException e) {
            ssh = t("SSH does not answer", "SSH tidak menjawab");
        }
        return explain(out.toString()) + ", " + ssh;
    }

    /** Reads what ping printed. */
    static String explain(String out) {
        Matcher count = Pattern.compile("(\\d+) packets transmitted, (\\d+) (?:packets )?received").matcher(out);
        if (!count.find()) {
            return t("No ping", "Tanpa ping");
        }
        String text = "Ping " + count.group(2) + t(" of ", " dari ") + count.group(1);
        Matcher time = Pattern.compile("= [\\d.]+/([\\d.]+)/").matcher(out);
        return time.find() ? text + ", " + Math.max(1, Math.round(Float.parseFloat(time.group(1)))) + " ms" : text;
    }
}
