"""Uses the app on an emulator like a person: signs in, reads, switches and locks."""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

APP = "com.patniknoy.monitorzigbee"
SHOTS = "shots"


def adb(*args):
    return subprocess.run(["adb", *args], capture_output=True, text=True).stdout


def nodes():
    adb("shell", "rm", "-f", "/sdcard/ui.xml")  # Never an old one.
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    try:
        return list(ET.fromstring(adb("shell", "cat", "/sdcard/ui.xml")).iter("node"))
    except ET.ParseError:
        return []


def words(node):
    return node.get("text", "") + "|" + node.get("content-desc", "")


def find(text, tries=20):
    for turn in range(tries):
        now = nodes()
        for node in now:
            if text in words(node):
                return node
        if any("|IP address" in words(n) or "|Alamat IP" in words(n) or "Zigbee2MQTT topic" in words(n) or "DTA build" in words(n) for n in now):
            # Settings may be longer than the screen: look lower, then higher.
            adb("shell", "input", "swipe", "300", "1300", "300", "500" if turn % 6 < 3 else "2000", "300")
        time.sleep(1)
    shot("failed")
    print("In front:", re.findall(r"mCurrentFocus.*", adb("shell", "dumpsys", "window")))
    print("On the screen:", [words(n) for n in now if words(n) != "|"])
    sys.exit(f"NOT FOUND: {text}")


def tap(text, tries=20):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", find(text, tries).get("bounds")))
    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
    time.sleep(1)


def type_in(field, text):
    tap(field)
    adb("shell", "input", "keyevent", "KEYCODE_MOVE_END")
    adb("shell", "input", "keyevent", *["67"] * 20)
    adb("shell", "input", "text", text)
    if "mInputShown=true" in adb("shell", "dumpsys", "input_method"):
        adb("shell", "input", "keyevent", "KEYCODE_BACK")  # Closes only the keyboard.
    time.sleep(1)


def front():
    """What is on the screen: the name of the activity."""
    found = re.search(r"ResumedActivity.*?/\.?(\w+)", adb("shell", "dumpsys", "activity", "activities"))
    return found.group(1) if found else ""


def back_to_cards():
    for _ in range(3):  # The first one may only close the keyboard.
        adb("shell", "input", "keyevent", "KEYCODE_BACK")
        time.sleep(2)
        if front() == "MainActivity":
            return


def tap_at(x, y):
    """In dp. The text of the cards changes every second, so uiautomator cannot read them."""
    adb("shell", "input", "tap", str(round(x * DP)), str(round(y * DP)))
    time.sleep(2)


def check(name, good):
    print("OK:" if good else "WRONG:", name, flush=True)
    if not good:
        failed.append(name)


def sent():
    with open("zigbee.log") as file:
        return file.read()


failed = []


def shot(name):
    os.makedirs(SHOTS, exist_ok=True)
    with open(f"{SHOTS}/{name}.png", "wb") as file:
        file.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout)


adb("shell", "settings", "put", "global", "hide_error_dialogs", "1")  # A slow emulator shows its own.
time.sleep(20)
adb("install", "-r", sys.argv[1])
adb("shell", "am", "start", "-W", "-n", f"{APP}/.MainActivity")
find("Open Settings to sign in")
tap("|Settings")
for turn in range(4):  # A new Android starts the screen again soon after its first start: then type again.
    type_in("|IP address", "10.0.2.2")
    tap("Ping|")
    time.sleep(6)
    if any("SSH open" in words(n) for n in nodes()) and any("10.0.2.2|IP address" in words(n) for n in nodes()):
        break
    print("Typing again. In front:", adb("shell", "logcat", "-d", "-s", "ActivityTaskManager:*")[-600:].replace("\n", " / "))
print("OK: ping says:", words(find("SSH open")).replace("\n", ", "))
find("Keep password on this phone: On")
type_in("|Password", os.environ["TEST_PASSWORD"])
type_in("|Bypass key", "Test1234")
tap("Save and connect")
find("the bypass key is right")
print("OK: signed in")
back_to_cards()
time.sleep(8)
check("the cards are open", front() == "MainActivity")
shot("connected")
DP = int(re.findall(r"\d+", adb("shell", "wm", "density"))[-1]) / 160
WIDE = int(re.findall(r"\d+", adb("shell", "wm", "size"))[-2]) / DP


def places(number):
    """Where the title and the switches of a card are, in dp. Read from a picture of the screen."""
    raw = subprocess.run(["adb", "exec-out", "screencap"], capture_output=True).stdout
    w, h = int.from_bytes(raw[:4], "little"), int.from_bytes(raw[4:8], "little")
    start = len(raw) - w * h * 4

    def at(x, y):
        k = start + (y * w + x) * 4
        return tuple(raw[k:k + 3])

    gray = [y for y in range(h) if at(5, y) == (128, 128, 128)]
    tops = [y for y in gray if y - 1 not in gray]
    top = tops[number]
    end = tops[number + 1] if number + 1 < len(tops) else h
    x = round((WIDE - 48) * DP)
    switch = [y for y in range(top, end) if at(x, y) in ((0, 200, 56), (74, 80, 84))]
    middle = (switch[0] + switch[-1]) / 2 / DP
    return top / DP + 21, middle


def seen(left, right, y, colors):
    """Is one of these colors on this line? In dp."""
    raw = subprocess.run(["adb", "exec-out", "screencap"], capture_output=True).stdout
    w, h = int.from_bytes(raw[:4], "little"), int.from_bytes(raw[4:8], "little")
    start = len(raw) - w * h * 4 + round(y * DP) * w * 4
    return any(tuple(raw[start + x * 4:start + x * 4 + 3]) in colors
               for x in range(round(left * DP), min(w, round(right * DP))))


def icon_above():
    return seen(WIDE - 40, WIDE - 10, 47, [(241, 243, 244)])


def pump_is_orange():
    """The pretend pump runs for more than 30 minutes, so its icon, text and time are orange."""
    raw = subprocess.run(["adb", "exec-out", "screencap"], capture_output=True).stdout
    w, h = int.from_bytes(raw[:4], "little"), int.from_bytes(raw[4:8], "little")
    start = len(raw) - w * h * 4
    count = [0, 0]
    top = round((places(5)[1] + 18) * DP)
    for y in range(top, min(h, top + round(40 * DP))):
        for x in range(w):
            if tuple(raw[start + (y * w + x) * 4:start + (y * w + x) * 4 + 3]) == (255, 183, 77):
                count[x * 2 // w] += 1
    return min(count) > 50  # The words at the left, and the time at the right.


def open_settings():
    """The icon stands after the text, so look for it in a picture of the screen."""
    raw = subprocess.run(["adb", "exec-out", "screencap"], capture_output=True).stdout
    w, h = int.from_bytes(raw[:4], "little"), int.from_bytes(raw[4:8], "little")
    start = len(raw) - w * h * 4
    found = [x for y in range(round(37 * DP), round(57 * DP)) for x in range(w)
             if tuple(raw[start + (y * w + x) * 4:start + (y * w + x) * 4 + 3]) == (241, 243, 244)]
    found = [x for x in found if x < min(found) + 40 * DP]  # Not the other icon, at the right.
    tap_at((min(found) + max(found)) / 2 / DP, 47)



check("the pump runs for more than 30 minutes: orange", pump_is_orange())
shot("pump")
tap_at(60, 47)  # The address: it shows the name.
shot("hostname")
tap_at(60, 47)
before = sent().count("set Dining room")
tap_at(WIDE - 48, places(2)[1])
check("Dining room switches", sent().count("set Dining room") == before + 1)
tap_at(WIDE - 48, places(3)[1])
check("Bathroom right switches", 'set Bathroom {"state_right":"ON"}' in sent())
shot("switched")


def swipe_bathroom():
    y = str(round(places(3)[0] * DP))
    adb("shell", "input", "swipe", str(round(80 * DP)), y, str(round(260 * DP)), y, "300")
    time.sleep(4)


swipe_bathroom()
check("a swipe starts the bypass", sent().count("button3 True") == 1)
shot("bypass")
swipe_bathroom()
check("too early: a swipe sends nothing", sent().count("button3 True") == 1)
shot("tooearly")
time.sleep(60)
shot("green")
swipe_bathroom()
check("after a minute a swipe stops the bypass", sent().count("button3 True") == 2)
shot("bypassoff")
tap_at(92, places(1)[1])
check("Bedroom 2 left is asked", 'set Bedroom 2 {"state_left":"OFF"}' in sent())
time.sleep(4)
shot("noanswer")
time.sleep(5)
shot("problem-phone")
tap_at(WIDE - 47, places(0)[0])
shot("details")
adb("shell", "input", "keyevent", "KEYCODE_BACK")
time.sleep(1)

def drag(card, to):
    """Holds a card on its switch and moves it."""
    x = str(round((WIDE - 48) * DP))
    adb("shell", "input", "draganddrop", x, str(round(places(card)[1] * DP)), x, str(round(places(to)[1] * DP)), "1500")
    time.sleep(3)


adb("shell", "settings", "put", "system", "accelerometer_rotation", "0")
adb("shell", "settings", "put", "system", "user_rotation", "1")
time.sleep(4)
picture = subprocess.run(["adb", "exec-out", "screencap"], capture_output=True).stdout
check("stays in portrait when the phone is turned",
      int.from_bytes(picture[:4], "little") < int.from_bytes(picture[4:8], "little"))
adb("shell", "settings", "put", "system", "user_rotation", "0")
time.sleep(4)

before = sent().count("set Dining room")
drag(2, 0)
shot("moved")
check("holding a switch does not switch", sent().count("set Dining room") == before)
tap_at(WIDE - 48, places(0)[1])
check("Dining room is now the first card", sent().count("set Dining room") == before + 1)
time.sleep(3)

def order():
    """True if Bedroom 1 is the first card: it has two switches, so one is at the left."""
    return seen(50, 136, places(0)[1], [(0, 200, 56), (74, 80, 84)])


check("after a move the icon above the cards shows", not order() and icon_above())
shot("icon-above")
tap_at(WIDE - 24, 47)
time.sleep(2)
shot("after-icon-above")
check("the icon above the cards puts them back", order() and not icon_above())
drag(2, 0)
check("moved again", not order())

open_settings()
check("Settings open", front() == "SettingsActivity")
find("|Put the cards back")
tap("|Put the cards back")
check("the reset icon is gone", not any("Put the cards back" in words(n) for n in nodes()))
back_to_cards()
time.sleep(2)
check("the icon in Settings puts the cards back", order())
open_settings()
# A swipe over a setting is not a tap.
x1, y1, x2, y2 = map(int, re.findall(r"\d+", find("Fit cards to the screen: On").get("bounds")))
adb("shell", "input", "swipe", str(x1 + 60), str((y1 + y2) // 2), str(x1 + 400), str((y1 + y2) // 2), "250")
time.sleep(1)
find("Fit cards to the screen: On")
adb("shell", "input", "swipe", str(x1 + 60), str((y1 + y2) // 2), str(x1 + 60), str((y1 + y2) // 2 - 700), "400")
time.sleep(1)
check("a swipe over a setting changes nothing", find("Fit cards to the screen: On") is not None)
tap("Lock|")
find("Unlock|")
check("locked: the lower settings, too", find("Hold a card to move it").get("enabled") == "false"
      and find("Language:").get("enabled") == "false")
check("locked: the address cannot be changed", find("|IP address").get("enabled") == "false")
# The version is lower on the page.
print("OK: version:", words(find("DTA build")))
back_to_cards()

# The Pi restarts and forgets the key, because its SD card is write-protected.
subprocess.run(["sudo", "rm", "/home/pi/.ssh/authorized_keys"], check=True)
adb("shell", "am", "force-stop", APP)
adb("shell", "am", "start", "-W", "-n", f"{APP}/.MainActivity")
time.sleep(10)
shot("afterrestart")
before = sent().count("set Dining room")
tap_at(WIDE - 48, places(2)[1])
check("connects by itself after the Pi forgot the key", sent().count("set Dining room") == before + 1)
open_settings()
tap("Unlock|")
find("Lock|")
tap("Language: Same as the phone")
tap("Indonesia|")
find("Alamat IP|")
back_to_cards()
time.sleep(8)
shot("indonesia-phone")
check("the cards open again in Indonesian", front() == "MainActivity")
crash = adb("logcat", "-d", "-b", "crash")
check("no crash", APP not in crash)
if APP in crash:
    print(crash)
sys.exit("WRONG: " + ", ".join(failed) if failed else 0)
