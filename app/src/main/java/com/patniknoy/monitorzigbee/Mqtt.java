package com.patniknoy.monitorzigbee;

import static com.patniknoy.monitorzigbee.T.t;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/** The small part of MQTT 3.1.1 that this app needs: sign in, subscribe, publish and listen. */
class Mqtt {

    interface Listener {
        void onMessage(String topic, String text, boolean retained) throws IOException;
    }

    private static final int CONNECT = 0x10;
    private static final int CONNACK = 2;
    private static final int PUBLISH = 0x30;
    private static final int SUBSCRIBE = 0x82;
    private static final int LONGEST = 8 << 20;

    private final DataInputStream in;
    private final OutputStream out;
    private int packet;

    Mqtt(InputStream in, OutputStream out) {
        this.in = new DataInputStream(in);
        this.out = out;
    }

    void connect(String id) throws IOException {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        DataOutputStream data = new DataOutputStream(body);
        data.writeUTF("MQTT");
        data.writeByte(4); // Version 3.1.1
        data.writeByte(2); // Clean session
        data.writeShort(0); // No keep-alive: SSH already checks the connection.
        data.writeUTF(id);
        send(CONNECT, body.toByteArray());
        int type = in.readUnsignedByte() >> 4;
        byte[] answer = new byte[length()];
        in.readFully(answer);
        if (type != CONNACK || answer.length < 2) {
            throw new IOException(t("This is not an MQTT broker", "Ini bukan broker MQTT"));
        }
        if (answer[1] == 4 || answer[1] == 5) {
            throw new IOException(t("Mosquitto asks for its own password, which this app does not support", "Mosquitto meminta kata sandi sendiri, yang tidak didukung aplikasi ini"));
        }
        if (answer[1] != 0) {
            throw new IOException(t("Mosquitto refused: code ", "Mosquitto menolak: kode ") + answer[1]);
        }
    }

    void subscribe(String... topics) throws IOException {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        DataOutputStream data = new DataOutputStream(body);
        synchronized (out) {
            packet = packet % 65535 + 1;
            data.writeShort(packet);
        }
        for (String topic : topics) {
            data.writeUTF(topic);
            data.writeByte(0);
        }
        send(SUBSCRIBE, body.toByteArray());
    }

    void publish(String topic, String text) throws IOException {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        new DataOutputStream(body).writeUTF(topic);
        body.write(text.getBytes(StandardCharsets.UTF_8));
        send(PUBLISH, body.toByteArray());
    }

    /** Passes on messages until the connection ends, which throws. */
    void listen(Listener listener) throws IOException {
        while (true) {
            int first = in.readUnsignedByte();
            byte[] body = new byte[length()];
            in.readFully(body);
            if (first >> 4 != 3 || body.length < 2) {
                continue;
            }
            int end = 2 + ((body[0] & 255) << 8 | body[1] & 255);
            int start = end + ((first & 6) != 0 ? 2 : 0); // Skips the packet number, if any.
            if (start > body.length) {
                throw new IOException("Broken MQTT message");
            }
            listener.onMessage(new String(body, 2, end - 2, StandardCharsets.UTF_8),
                    new String(body, start, body.length - start, StandardCharsets.UTF_8),
                    (first & 1) != 0);
        }
    }

    private int length() throws IOException {
        int length = 0;
        for (int shift = 0; shift < 28; shift += 7) {
            int next = in.readUnsignedByte();
            length |= (next & 127) << shift;
            if (next < 128) {
                if (length > LONGEST) {
                    break;
                }
                return length;
            }
        }
        throw new IOException("Broken MQTT message");
    }

    private void send(int type, byte[] body) throws IOException {
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        all.write(type);
        int length = body.length;
        do {
            all.write(length % 128 | (length > 127 ? 128 : 0));
            length /= 128;
        } while (length > 0);
        all.write(body);
        synchronized (out) {
            out.write(all.toByteArray());
            out.flush();
        }
    }
}
