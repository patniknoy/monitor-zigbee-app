"""Pretends to be Zigbee2MQTT with the six devices, for tests. Needs mosquitto-clients.

It answers /set like the real one, except for Bedroom 2, which never answers.
"""
import http.server
import json
import subprocess
import threading
import time

BASE = "zigbee2mqtt"


def pub(topic, data, keep=True):
    command = ["mosquitto_pub", "-t", f"{BASE}/{topic}", "-m", json.dumps(data)]
    subprocess.run(command + (["-r"] if keep else []), check=True)


def switch(name, ends, meter=False):
    exposes = []
    for end in ends or [None]:
        feature = {"type": "binary", "name": "state", "access": 7, "value_on": "ON", "value_off": "OFF",
                   "property": f"state_{end}" if end else "state"}
        if end:
            feature["endpoint"] = end
        exposes.append({"type": "switch", "features": [feature]})
    if meter:
        exposes += [{"type": "numeric", "name": n, "property": n, "access": 5}
                    for n in ("power", "current", "voltage", "energy")]
    return {"friendly_name": name, "type": "Router", "disabled": False,
            "definition": {"vendor": "Tuya", "model": "TEST", "exposes": exposes}}


LR = ("left", "right")
DEVICES = [
    {"friendly_name": "Coordinator", "type": "Coordinator", "definition": None},
    switch("Pump socket", None, True), switch("Middle socket", None, True),
    switch("Bathroom", LR), switch("Dining room", None), switch("Bedroom 2", LR), switch("Bedroom 1", LR),
    {"friendly_name": "remote", "type": "EndDevice", "definition": {"vendor": "Tuya", "model": "TS0044", "exposes": [
        {"type": "enum", "name": "action", "property": "action", "access": 1}]}},
]
STATES = {
    "Bedroom 1": {"state_left": "ON", "state_right": "ON", "linkquality": 58},
    "Bedroom 2": {"state_left": "ON", "state_right": "ON", "linkquality": 61},
    "Dining room": {"state": "ON", "linkquality": 178},
    "Bathroom": {"state_left": "ON", "state_right": "OFF", "linkquality": 90},
    "Middle socket": {"state": "ON", "power": 0, "current": 0.04, "voltage": 215, "energy": 3.48, "linkquality": 65},
    "Pump socket": {"state": "ON", "power": 257, "current": 1.45, "voltage": 214, "energy": 926.77, "linkquality": 47},
}

KEY = "Test1234"  # Only for these tests.
bypass_end = 0
STARTED = time.time()  # The pump runs 32 minutes longer.


class NodeRed(http.server.BaseHTTPRequestHandler):
    """The part of Node-RED for this app. Here a second press always turns the light off."""

    def reply(self, code, data):
        body = json.dumps(data).encode()
        self.send_response(code)
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        left = max(0, round((bypass_end - time.time()) * 1000))
        data = {"mode": "bypass" if left else "off", "left": left}
        data["pump"] = {"running": True, "ran": round((time.time() - STARTED + 1920) * 1000), "exact": True, "heard": 3000}
        if self.headers.get("X-Key"):
            data["key"] = self.headers["X-Key"] == KEY
        self.reply(200, data)

    def do_POST(self):
        global bypass_end
        good = self.path == "/light-timer/button" and self.headers.get("X-Key") == KEY
        print("button3", good, flush=True)
        if good:
            bypass_end = 0 if bypass_end > time.time() else time.time() + 45 * 60
            STATES["Bathroom"]["state_right"] = "ON" if bypass_end else "OFF"
            pub("Bathroom", STATES["Bathroom"])
        self.reply(200 if good else 403, {})

    def log_message(self, *_):
        pass


if __name__ == "__main__":
    server = http.server.ThreadingHTTPServer(("0.0.0.0", 1880), NodeRed)
    threading.Thread(target=server.serve_forever, daemon=True).start()
    pub("bridge/devices", DEVICES)
    pub("bridge/state", {"state": "online"})
    for name, state in STATES.items():
        pub(name, state)
    listener = subprocess.Popen(["mosquitto_sub", "-v", "-t", f"{BASE}/+/set"], stdout=subprocess.PIPE, text=True)
    print("ready", flush=True)
    for line in listener.stdout:
        topic, _, text = line.partition("/set ")
        name = topic.split("/", 1)[1]
        print("set", name, text.strip(), flush=True)
        if name != "Bedroom 2":
            STATES[name].update(json.loads(text))
            pub(name, STATES[name])
