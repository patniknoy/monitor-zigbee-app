# Monitor Zigbee

Shows and switches your Zigbee devices from an Android phone. It works with Zigbee2MQTT on a Raspberry Pi.

Version **1.0.4** (31 December 2026) · [Change log](CHANGELOG.md) · [MIT License](LICENSE)

<p align="center">
<img src="docs/cards.png" width="24%" alt="The cards, with the light on">
<img src="docs/cards-orange.png" width="24%" alt="Bypass, first minute">
<img src="docs/cards-green.png" width="24%" alt="Bypass, after the first minute">
<img src="docs/cards-off.png" width="24%" alt="The light is off">
</p>

<p align="center">
<img src="docs/no-answer.png" width="24%" alt="A device that does not answer">
<img src="docs/signal.png" width="24%" alt="With signal and last update">
<img src="docs/details.png" width="24%" alt="Details of a device">
<img src="docs/indonesian.png" width="24%" alt="In Indonesian">
</p>

<p align="center">
<img src="docs/cards-moving.png" width="24%" alt="Moving a card">
<img src="docs/cards-small.png" width="24%" alt="Cards only as high as needed">
</p>

<p align="center">
<img src="docs/settings.png" width="24%" alt="Settings">
<img src="docs/settings-moved.png" width="24%" alt="Settings after moving a card">
<img src="docs/settings-locked.png" width="24%" alt="Settings while locked">
<img src="docs/settings-indonesian.png" width="24%" alt="Settings in Indonesian">
</p>

*Click a picture to see it in full size. The pictures use pretend devices.*

**On this page:** [About](#about) · [What you need](#what-you-need) · [Install](#install) · [Cards](#cards) · [Light with a timer and bypass](#light-with-a-timer-and-bypass) · [Settings](#settings) · [If it does not connect](#if-it-does-not-connect) · [Safety](#safety) · [Versions](#versions) · [Code](#code) · [Contributors](#contributors) · [License](#license)

## About

Monitor Zigbee is a small Android app with one card for each Zigbee switch and socket. It shows what is on and the power readings, and it turns things on and off. It can also show the timer of one light, and start a longer time for it with a swipe. Hold a card to move it to another place.

| | |
|---|---|
| Works with | Zigbee2MQTT and Mosquitto on a Raspberry Pi, through SSH |
| Phone | Android 8.0 or newer, on the home Wi-Fi |
| Screen | Always in portrait, also when you turn the phone. The cards fill the display, in the order you like. |
| Size | About 210 KB |
| Permission | Network only |
| Language | Indonesia, English, or the same as the phone |
| Internet | Not needed. It talks only to the Pi. |
| Ads, tracking, accounts, Google services | None |
| Runs in the background | No. It is connected only while it is on the screen. |
| Made by | DTA, with code by Claude |
| License | MIT |

**The idea behind it**

- **Simple:** the cards and one Settings screen.
- **Quiet:** extra information comes only when something is wrong, or when you ask for it.
- **No flooding:** it asks as little as possible, and that sends nothing over Zigbee.
- **No wrong counters:** the app is not always open, so it counts nothing by itself. Times come from the Pi or from the socket.
- **Real answers:** a switch changes on the screen after the device says so.

## What you need

**Hardware**

| | Needed | Tested with |
|---|---|---|
| Raspberry Pi | Any model that runs Zigbee2MQTT, on the home network | Raspberry Pi 3 A+ |
| Zigbee coordinator | A USB stick or board that [Zigbee2MQTT supports](https://www.zigbee2mqtt.io/guide/adapters/) | |
| Zigbee devices | Switches, sockets or lights that work with Zigbee2MQTT. Power readings need a socket with a meter. | Tuya wall switches and metering sockets (TS011F) |
| Phone | Android, on the same network by Wi-Fi | An Android emulator, and the phone of the owner |

**Software**

| | Needed | Tested with |
|---|---|---|
| Android | 8.0 or newer | 10 |
| Zigbee2MQTT | A version that publishes `bridge/devices`, so 1.17 or newer | 2.14.1 |
| Mosquitto, or another MQTT broker | MQTT 3.1.1, port 1883. It must accept connections from the Pi itself without a password. | |
| OpenSSH server on the Pi | 5.7 or newer, port 22, with TCP forwarding allowed (this is normal) | |
| Node-RED | Only for the [light with a timer](#light-with-a-timer-and-bypass). Port 1880. | 4.1.20 |

A static IP address for the Pi is best, because the app remembers it.

**To build the app:** JDK 17 and the Android SDK 34. Gradle 8.9 comes with the project.

## Install

1. Make the APK: open this project in Android Studio, or run `./gradlew assembleRelease`. The names of the devices are examples, so [change them to your own](#code) first. Put `app/build/outputs/apk/release/app-release.apk` on the phone and open it.
2. Connect the phone to the home Wi-Fi.
3. Tap the settings icon. Check the address and the user, and press **Ping** to see if the Pi answers.
4. Type the password of the user on the Pi. **Keep password on this phone** is already on.
5. Type the **Bypass key** if you want to swipe the card of the light.
6. Tap **Save and connect**, and then **Lock**, so that nothing is changed by accident.
7. Go back to see the cards. Hold a card to move it, if you like another order.

## Cards

<img src="docs/no-answer.png" width="300" alt="A device that does not answer">
<img src="docs/signal.png" width="300" alt="Cards with the signal and the last update">
<img src="docs/details.png" width="300" alt="Details of a device">
<img src="docs/cards-moving.png" width="300" alt="Moving a card">
<img src="docs/cards-small.png" width="300" alt="Cards only as high as needed">
<img src="docs/indonesian.png" width="300" alt="The cards in Indonesian">

*A device that does not answer, the cards with signal and last update, Details, moving a card, small cards, and in Indonesian.*

| On the card | Meaning |
|---|---|
| Connected to 192.168.1.10 | Above the cards. Tap it to see the name of the Pi, and again for the address. |
| Left, Right, Switch | Tap to turn on or off. It changes after the device answers. Without an answer in 6 seconds it goes back. |
| No status yet | The device and Mosquitto said nothing yet |
| No answer. Heard 4 min ago | In red: the device did not answer the last press. The signal is shown too, until it answers again. |
| Details | Everything the device tells, with the signal and the last update |
| OFF in 0:08:12 | Only the light with a timer: the Pi turns the light off after this time. |
| Bypass 0:44:10 | The same, in the 45 minutes mode |
| Motor running, Motor stopped | Only Pump socket. It runs above 1 A. |
| Power, Current, Voltage, Energy | Only sockets with a meter |
| Countdown 0:10:00 | The timer inside a socket, while it runs. "Countdown below" means that the status is old, so there is less time left. |

**Signal and last update** are in Details. They help when a device does not react. With **Show signal and last update** in Settings they are on the cards too.

| Text | Meaning |
|---|---|
| Signal 58 | The strength of the Zigbee connection, from 0 to 255. Higher is better. |
| Heard 2 min ago | When the device last said something, while the app was open |
| Last saved status | Mosquitto had this status. The device said nothing yet since the app opened. |

**To move a card,** hold it for half a second, anywhere on the card, until it gets a white border. Then move it. The green frame shows whose place it takes. Holding a switch this way does not turn it on or off. The app remembers the order, and new devices come at the end. **To put all cards back,** tap the round arrow behind **Hold a card to move it** in Settings. It is only there after a move.

The app counts no running times, because it is not always open. Between two answers it only moves the seconds of a countdown.

New devices with a switch get a card by themselves. The app stays in portrait. A tablet shows two columns. The cards share the whole display, and scroll if there are too many. Turn off **Fit cards to the screen** in Settings if you like them small.

## Light with a timer and bypass

One light can have a timer on the Pi that turns it off by itself. Here it is the right light of the bathroom. **Bypass** means that it stays on longer, at most 45 minutes. **Swipe its card** left or right:

| The card | Text on it | Meaning | A swipe |
|---|---|---|---|
| <img src="docs/light-off.png" width="260" alt="Off"> | Swipe for bypass | The light is off | Turns it on with bypass |
| <img src="docs/light-white.png" width="260" alt="White"> | Swipe for bypass | On, with the normal timer | Starts the bypass |
| <img src="docs/light-orange.png" width="260" alt="Orange"> | Wait 42 seconds | Bypass, in the first minute | Only says how long to wait |
| <img src="docs/light-green.png" width="260" alt="Green"> | Swipe to turn OFF | Bypass, after the first minute | Turns it off |

<img src="docs/cards-off.png" width="300" alt="The light is off">
<img src="docs/cards.png" width="300" alt="On, with the normal timer">
<img src="docs/cards-orange.png" width="300" alt="Bypass, first minute">
<img src="docs/cards-green.png" width="300" alt="Bypass, after the first minute">

*The same four on the whole screen.*

While you swipe, the card says **Swipe further** and then **Release**. After that, a message says what the light really did:

| Message | Meaning |
|---|---|
| Bathroom ON 45 min | The bypass started |
| Bathroom OFF | The light is off |
| Too early: swipe again after 42 seconds to turn it off | It is still the first minute. Nothing was sent. |
| Bathroom is still ON | The swipe did not turn it off |
| Bathroom: no answer | The Pi or the light did not answer |

The normal switch always works.

**Node-RED does the work.** The app uses two addresses on port 1880:

| Request | Answer |
|---|---|
| `GET /light-timer` | `{"mode":"countdown","left":527000}`: the mode and the time left in milliseconds. The mode is `off`, `countdown`, `retry`, `bypass` or `unknown`. With a key in the header `X-Key` it also says `"key":true` or `false`. |
| `POST /light-timer/button` | Needs the right key in `X-Key`. Starts the bypass, or turns the light off after the first minute. |

The app asks when it opens, after a change or a swipe, and otherwise every 15 seconds. The phone only moves the seconds between two answers.

The 45 minutes and the first minute are also at the top of `Bypass.java`, because orange and green depend on them. Change them there if you change them in Node-RED.

## Settings

<img src="docs/settings.png" width="300" alt="Settings">
<img src="docs/settings-moved.png" width="300" alt="Settings after moving a card">
<img src="docs/settings-locked.png" width="300" alt="Settings while locked">
<img src="docs/settings-indonesian.png" width="300" alt="Settings in Indonesian">

*Settings, after moving a card (with the round arrow), while locked, and in Indonesian.*

| Setting | What it is |
|---|---|
| IP address | Of the Pi, such as `192.168.1.10`. Another SSH port goes behind it: `192.168.1.10:2222`. |
| Ping | Checks if the Pi answers, and if SSH is open. Works also while locked. |
| User | The user on the Pi, such as `pi`. `root` with a password is often not allowed. |
| Zigbee2MQTT topic | The base topic, normally `zigbee2mqtt` |
| Password of this user | The password of that user on the Pi. **Not** the bypass key. |
| Bypass key | The key that Node-RED on the Pi expects. Only for the swipe. |
| Show password and key | Shows what you type |
| Keep password on this phone | On by default. Encrypted. The app then signs in again by itself after a write-protected Pi restarts. |
| Save and connect | Saves, connects, and says if the bypass key is right |
| Lock, Unlock | While locked, the address, user, topic, password and key cannot be changed. The switches and the settings below it keep working. |
| Fit cards to the screen | On by default: the cards share the whole display. Off: they are only as high as needed. |
| Hold a card to move it | On by default. Off: the cards stay where they are. |
| Round arrow | Only after moving a card: puts the cards back in the usual order. |
| Show signal and last update | On the cards. Off by default, because they are always in Details. |
| Language | Same as the phone, English or Indonesia |

At the bottom is the version, such as "DTA build 1.0.4 Thursday, 31 December 2026".

## If it does not connect

| The app says | What to do |
|---|---|
| The Pi does not answer | Check the address and the Wi-Fi, and press Ping |
| The Pi refused this password | Use Show password. It must be the password of that user on the Pi. |
| This Pi accepts only keys | Use **Send command**, and run it on a computer that can already sign in to the Pi |
| The Pi does not know this phone (any more) | The Pi forgot the key at a restart. Type the password again, or keep it on the phone. |
| Connected to the Pi, but Mosquitto does not answer | Mosquitto on the Pi has stopped |
| Zigbee2MQTT is not running | Start it on the Pi |
| Zigbee2MQTT has no devices with a switch | Pair a switch or a socket in Zigbee2MQTT |
| Not sent: no connection | The press did not reach the Pi. Wait for "Connected" and press again. |
| The name of the Pi is not known | Only the address can be shown. Type the password again and press Save and connect, so that the app can ask the name. |
| Type the bypass key in Settings first | The swipe needs the key |
| The bypass key is wrong | Type the key that Node-RED expects |
| Another computer answers at this address | Go on only if you installed the Pi again or replaced it |
| Node-RED on the Pi does not answer | Only the swipe and the timer of the light need it |

## Safety

- **The password** is used to add a key for this phone to `~/.ssh/authorized_keys` on the Pi. It is saved, encrypted by Android, unless you turn off **Keep password on this phone**.
- A write-protected Pi forgets that key at a restart. With a kept password the app adds it again by itself. Without it, sign in again, or sign in once while the Pi is unlocked.
- To block the phone, remove the line that ends with `monitor-zigbee` on the Pi, and change the password if it was kept.
- The key on the Pi can only reach Mosquitto (`127.0.0.1:1883`). It cannot run commands or read files.
- The app remembers the identity of the Pi and warns if another computer answers.
- **Lock** has no PIN. It protects the settings against changes by accident, not against other people.
- The bypass key goes to Node-RED (port 1880) over plain HTTP. It can only press the button of the light timer.
- The only permission is the network. The app is connected only while it is on the screen.

## Versions

Every version and its changes are in [CHANGELOG.md](CHANGELOG.md).

## Code

Plain Java in `app/src/main/java/com/patniknoy/monitorzigbee`. The only library is [JSch](https://github.com/mwiede/jsch), for SSH.

| File | What it does |
|---|---|
| `MainActivity` | The screen with the cards |
| `Card`, `SwitchView` | One card, and a switch |
| `Device` | Reads what Zigbee2MQTT says. **Your own names** are at the top: the usual order of the cards, the light with the timer, and the motor. |
| `Link` | Stays connected |
| `Ssh`, `Mqtt` | The tunnel to the Pi, and the language of Mosquitto |
| `SettingsActivity`, `Store`, `Vault` | Settings, what is saved, and the encryption of the password |
| `Bypass` | The timer and the 45 minutes of the bathroom, through Node-RED |
| `ic_settings`, `ic_reset`, `ic_motor` | The icons, in `app/src/main/res/drawable` |
| `T` | The texts in English and Indonesian |
| `Ping`, `Bounce` | The ping button, and the bounce of a press |


## Contributors

- **DTA** ([patniknoy](https://github.com/patniknoy)): idea, design, choices and testing at home
- **[Claude](https://claude.com)**, an AI made by Anthropic: the code

## License

Monitor Zigbee is under the [MIT License](LICENSE), Copyright (c) 2026 DTA. The code was generated by [Claude](https://claude.com) from the ideas and choices of DTA.

The SSH library JSch has its own BSD-style license, in [LICENSES-LIBRARIES.txt](LICENSES-LIBRARIES.txt).
