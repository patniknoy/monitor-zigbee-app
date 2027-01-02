# Monitor Zigbee

Shows and switches your Zigbee devices from an Android phone. It works with Zigbee2MQTT on a Raspberry Pi.

Version **1.0.8** (31 December 2026) · [Change log](CHANGELOG.md) · [GPL-3.0 License](LICENSE)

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
<img src="docs/cards-moved.png" width="24%" alt="After moving a card, with the round arrow">
<img src="docs/cards-small.png" width="24%" alt="Cards only as high as needed">
</p>

<p align="center">
<img src="docs/connecting.png" width="24%" alt="Connecting, with the last known cards">
<img src="docs/lost.png" width="24%" alt="No connection">
<img src="docs/message.png" width="24%" alt="A message after a swipe">
<img src="docs/glow.png" width="24%" alt="The green light at the end">
</p>

<p align="center">
<img src="docs/pump-30-minutes.png" width="24%" alt="The pump runs for more than 30 minutes">
<img src="docs/pump-1-hour.png" width="24%" alt="The pump runs for more than 1 hour">
</p>

<p align="center">
<img src="docs/settings.png" width="24%" alt="Settings">
<img src="docs/settings-moved.png" width="24%" alt="Settings after moving a card">
<img src="docs/settings-locked.png" width="24%" alt="Settings while locked">
<img src="docs/settings-indonesian.png" width="24%" alt="Settings in Indonesian">
</p>

*Click a picture to see it in full size. The pictures use pretend devices.*

**On this page:** [Features](#features) · [About](#about) · [What you need](#what-you-need) · [Install](#install) · [Cards](#cards) · [Pump](#pump) · [Light with a timer and bypass](#light-with-a-timer-and-bypass) · [Settings](#settings) · [If it does not connect](#if-it-does-not-connect) · [Safety](#safety) · [Versions](#versions) · [Code](#code) · [Contributors](#contributors) · [License](#license)

## Features

**Cards**

- One card for each Zigbee switch and socket. New devices with a switch get a card by themselves.
- Turn things on and off. A switch changes only after the device says so.
- Power, current, voltage and energy of sockets with a meter.
- The time left of the timer inside a socket, while it runs.
- "No answer" on the card if a device does not react.
- Details: everything the device tells, with the signal and the last update. These two can be on the cards, too.
- The last known status shows at once when you open the app.

**Pump**

- How long the motor is running, measured by the Pi, also while the app is closed.
- The whole card is orange after 30 minutes, and deep red after 1 hour.

**Light with a timer**

- The time left until the Pi turns the light off.
- Swipe its card for bypass: the light stays on for 45 minutes. After the first minute, a swipe turns it off.
- The color of the card shows the state: black, white, orange or green. A message says what the light really did.

**Look**

- Hold a card to move it, and put all cards back with one tap.
- The cards fill the display, or are only as high as needed.
- Always in portrait. A tablet shows two columns.
- Works with big letters on the phone.
- A soft green light when you pull past the end of the page.
- English and Indonesian, or the same as the phone.

**Connection and safety**

- Connects through SSH, and connects again by itself.
- Ping checks if the Pi answers and if SSH is open.
- Tap the address above the cards to see the name of the Pi.
- Clear messages on one line that say what is wrong.
- Signs in with its own key. The password is saved encrypted, or not at all if you like.
- Signs in again by itself after a write-protected Pi restarts, if the password is kept.
- Warns if another computer answers at the address of the Pi.
- Lock protects all settings against changes by accident.
- Works without internet, and has no ads, tracking or accounts. The only permission is the network.

## About

Monitor Zigbee is a small Android app with one card for each Zigbee switch and socket. It shows what is on and the power readings, and it turns things on and off. It can also show the timer of one light, and start a longer time for it with a swipe. For a pump it shows how long the motor is running, and its card gets another color if that is too long. Hold a card to move it to another place.

| | |
|---|---|
| Works with | Zigbee2MQTT and Mosquitto on a Raspberry Pi, through SSH |
| Phone | Android 8.0 or newer, on the home Wi-Fi |
| Screen | Always in portrait, also when you turn the phone. The cards fill the display, in the order you like. |
| Size | About 106 KB |
| Permission | Network only |
| Language | Indonesia, English, or the same as the phone |
| Internet | Not needed. It talks only to the Pi. |
| Ads, tracking, accounts, Google services | None |
| Runs in the background | No. It is connected only while it is on the screen, and 10 seconds longer. The screen turns off after the normal time of the phone. |
| Made by | DTA and Claude: [who did what](#contributors) |
| Working time | About 9 hours until version 1.0.8: [how it was measured](#contributors) |
| License | GPL-3.0 |

**The idea behind it**

- **Simple:** the cards and one Settings screen.
- **Quiet:** extra information comes only when something is wrong, or when you ask for it.
- **No flooding:** it asks as little as possible, and that sends nothing over Zigbee.
- **No wrong counters:** the app is not always open, so it counts nothing by itself. Times come from the Pi or from the socket.
- **Nothing jumps:** warnings are short and have their own place, so the cards stay where they are.
- **Real answers:** a switch changes on the screen after the device says so.

## What you need

**Hardware**

| | Needed | Tested with |
|---|---|---|
| Raspberry Pi | Any model that runs Zigbee2MQTT, on the home network | Raspberry Pi 3 A+ |
| Zigbee coordinator | A USB stick or board that [Zigbee2MQTT supports](https://www.zigbee2mqtt.io/guide/adapters/) | |
| Zigbee devices | Switches, sockets or lights that work with Zigbee2MQTT. Power readings need a socket with a meter. | Tuya wall switches and metering sockets (TS011F) |
| Phone | Android, on the same network by Wi-Fi | Emulators with Android 10 and Android 16, and the phone of the owner with Android 16 |

**Software**

| | Needed | Tested with |
|---|---|---|
| Android | 8.0 or newer | 10 and 16 |
| Zigbee2MQTT | A version that publishes `bridge/devices`, so 1.17 or newer | 2.14.1 |
| Mosquitto, or another MQTT broker | MQTT 3.1.1, port 1883. It must accept connections from the Pi itself without a password. | |
| OpenSSH server on the Pi | 5.9 or newer, port 22, with TCP forwarding allowed (this is normal) | |
| Node-RED | Only for the [light with a timer](#light-with-a-timer-and-bypass) and the time of the [pump](#pump). Port 1880. | 4.1.20 |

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
<img src="docs/cards-moved.png" width="300" alt="After moving a card, with the round arrow">
<img src="docs/cards-small.png" width="300" alt="Cards only as high as needed">
<img src="docs/indonesian.png" width="300" alt="The cards in Indonesian">

<img src="docs/connecting.png" width="300" alt="Connecting, with the last known cards">
<img src="docs/lost.png" width="300" alt="No connection">

*A device that does not answer, the cards with signal and last update, Details, moving a card, after moving it (with the round arrow at the top right), small cards, in Indonesian, the first seconds after opening, and without a connection.*

| On the card | Meaning |
|---|---|
| Open Settings to sign in | Nobody signed in on this phone yet |
| Connecting to 192.168.1.10 | The cards are a little gray and show the last known status. The switches do not react yet. |
| Connected to 192.168.1.10 | Above the cards. Tap it to see the name of the Pi, and again for the address. |
| A red text there | No connection for 10 seconds. It keeps trying. See [If it does not connect](#if-it-does-not-connect). |
| Left, Right, Switch | Tap to turn on or off. It changes after the device answers. Without an answer in 6 seconds it goes back. |
| No status yet | Beside Details: the device and Mosquitto said nothing yet |
| No answer | In red beside Details: the device did not answer the last press. Details shows the last update and the signal. |
| Details | Everything the device tells, with the signal and the last update |
| OFF in 0:08:12 | Only the light with a timer: the Pi turns the light off after this time. |
| Bypass 0:44:10 | The same, in the 45 minutes mode |
| Trying to turn OFF again | The time is over, but the light did not turn off yet. The Pi tries again. |
| Motor running 0:12:30 | Only Pump socket: how long the motor is running now. It runs above 1 A. |
| The whole card in orange | The motor is running for more than 30 minutes |
| The whole card in deep red | The motor is running for more than 1 hour |
| Motor running > 0:12:30 | Longer than this: it was already running when Node-RED started. |
| Motor running, without a time | Node-RED does not say the time, or it did not hear the socket for 10 minutes |
| Motor stopped | The motor is not running |
| Motor: not known | The socket did not say its current yet |
| Power, Current, Voltage, Energy | Only sockets with a meter |
| 0:10:00 beside Details | The timer inside a socket, while it runs. "< 0:10:00" means that the status is old, so there is less time left. |
| Timer not known | Only the light with a timer: Node-RED does not answer |

**Signal and last update** are in Details. They help when a device does not react. With **Show signal and last update** in Settings they are on the cards too.

| Text | Meaning |
|---|---|
| Signal 58 | The strength of the Zigbee connection, from 0 to 255. Higher is better. |
| Heard 2 min ago | When the device last said something, while the app was open |
| Last saved status | Mosquitto had this status. The device said nothing yet since the app opened. |

**To move a card,** hold it for half a second, anywhere on the card, until it gets a white border. Then move it. It floats below your finger, and the other cards flow aside. Holding a switch this way does not turn it on or off. The app remembers the order, and new devices come at the end. **To put all cards back,** tap the round arrow at the top right, or the small one in Settings. They are only there after a move. The message "Cards are back in the usual order" shows that it worked.

**At the end of the page** a soft green light shows below your finger when you pull further, on the cards and in Settings.

The app counts no running times, because it is not always open. Between two answers it only moves the seconds of a countdown.

New devices with a switch get a card by themselves. The app stays in portrait. A tablet shows two columns. The cards share the whole display, and scroll if there are too many. Turn off **Fit cards to the screen** in Settings if you like them small.

## Pump

<img src="docs/pump-30-minutes.png" width="300" alt="The pump runs for more than 30 minutes">
<img src="docs/pump-1-hour.png" width="300" alt="The pump runs for more than 1 hour">

*The pump is running for more than 30 minutes, and for more than 1 hour. Before that the card is black with a green motor, as in the other pictures.*

The card of the pump shows how long the motor is running. The color of the whole card is the warning: orange after 30 minutes, and deep red after 1 hour. The texts and the motor icon are black on it, the Details box is white, and the switch has a dark edge. When the motor stops, the card is black again. You only see it when you open the app, because the app sends no notification.

Node-RED on the Pi measures the time, also while the app is closed. It starts again from zero when Node-RED starts. The app asks at the same address as for the [light with a timer](#light-with-a-timer-and-bypass). The answer then has one more part:

`"pump":{"running":true,"ran":750000,"exact":true,"heard":4000}`

| Part | Meaning |
|---|---|
| `running` | If the motor is running |
| `ran` | How long, in milliseconds |
| `exact` | `false`: it was already running when Node-RED started |
| `heard` | How long ago the socket said something, in milliseconds |

Without this part, or without Node-RED, everything else works, and the card shows no time. The 30 minutes, the hour and the two colors are at the top of `Card.java`.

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

<img src="docs/message.png" width="300" alt="A message after a swipe">

*The same four on the whole screen, and a message after a swipe. On a white, orange or green card the switches have a dark edge, so that they are easy to see.*

While you swipe, the card says **Swipe further** and then **Release**. After that, a message says what the light really did:

| Message | Meaning |
|---|---|
| Bathroom ON 45 min | The bypass started |
| Bathroom OFF | The light is off |
| Too early: wait 42 seconds | It is still the first minute. Nothing was sent. |
| Bathroom is still ON | The swipe did not turn it off |
| Bathroom: no answer | The light did not answer |
| Node-RED does not answer | The swipe did not reach the Pi |
| Type the bypass key in Settings | There is no key yet. Nothing was sent. |
| The bypass key is wrong | Type the key that Node-RED expects, in Settings |
| Node-RED has no light timer | Node-RED works, but does not know the address of the button |

The normal switch always works.

**Node-RED does the work.** The app uses two addresses on port 1880:

| Request | Answer |
|---|---|
| `GET /light-timer` | `{"mode":"countdown","left":527000}`: the mode and the time left in milliseconds. The mode is `off`, `countdown`, `retry`, `bypass` or `unknown`. With a key in the header `X-Key` it also says `"key":true` or `false`. |
| `POST /light-timer/button` | Needs the right key in `X-Key`. Starts the bypass, or turns the light off after the first minute. |

The app asks when it opens, at once when the light goes on or off or the pump starts or stops, and again after 2 seconds, after a swipe, and otherwise every 15 seconds while the light is on, or every 60 seconds while it is off. The phone only moves the seconds between two answers. The first minute is not in the answer: the app works it out from the time left.

The 45 minutes and the first minute are also at the top of `Bypass.java`, because orange and green depend on them. Change them there if you change them in Node-RED.

## Settings

<img src="docs/settings.png" width="300" alt="Settings">
<img src="docs/settings-moved.png" width="300" alt="Settings after moving a card">
<img src="docs/settings-locked.png" width="300" alt="Settings while locked">
<img src="docs/settings-indonesian.png" width="300" alt="Settings in Indonesian">
<img src="docs/glow.png" width="300" alt="The green light at the end">

*Settings, after moving a card (with the round arrow), while locked, in Indonesian, and the green light at the end.*

| Setting | What it is |
|---|---|
| IP address | Of the Pi, such as `192.168.1.10`. Another SSH port goes behind it: `192.168.1.10:2222`. |
| Ping | Checks if the Pi answers, and if SSH is open, such as "Ping 4 of 4, 5 ms, SSH open". Works also while locked. |
| User | The user on the Pi, such as `pi`. `root` with a password is often not allowed. |
| Zigbee2MQTT topic | The base topic, normally `zigbee2mqtt` |
| Password of this user | The password of that user on the Pi. **Not** the bypass key. |
| Bypass key | The key that Node-RED on the Pi expects. Only for the swipe. |
| Show password and key | Shows what you type |
| Keep password on this phone | On by default. Encrypted. The app then signs in again by itself after a write-protected Pi restarts. |
| Save and connect | Saves, connects, and says if the bypass key is right. All answers come on the line below it. |
| Lock, Unlock | While locked, no setting can be changed. Only Ping and Unlock work here. The switches on the cards keep working, and so does the round arrow above them. |
| Fit cards to the screen | On by default: the cards share the whole display. Off: they are only as high as needed. |
| Hold a card to move it | On by default. Off: the cards stay where they are. |
| Round arrow | Only after moving a card: puts the cards back in the usual order. The bigger one above the cards does the same. |
| Show signal and last update | On the cards. Off by default, because they are always in Details. |
| Language | Same as the phone, English or Indonesia |

At the bottom is the version, such as "DTA build 1.0.8 Thursday, 31 December 2026".

## If it does not connect

| The app says | What to do |
|---|---|
| The Pi does not answer. Check Wi-Fi | Check the Wi-Fi of the phone and the address, and press Ping |
| Wrong password for pi | Use Show password. It must be the password of that user on the Pi, not the bypass key. |
| The Pi accepts only SSH keys | Use **Send command**, and run it on a computer that can already sign in to the Pi |
| Sign in again in Settings | The Pi forgot this phone at a restart. Type the password again, or keep it on the phone. |
| The key could not be saved on the Pi | The password is right, but the Pi cannot write to its disk |
| The SSH version of the Pi does not fit | Update the OpenSSH server on the Pi |
| Mosquitto does not answer | Mosquitto on the Pi has stopped |
| Mosquitto needs a password | The app does not support that. Let Mosquitto accept connections from the Pi itself. |
| Zigbee2MQTT is not running | Start it on the Pi |
| No devices with a switch | Pair a switch or a socket in Zigbee2MQTT |
| The connection was lost | It connects again by itself |
| Not sent: no connection | The press did not reach the Pi. Wait for "Connected" and press again. |
| The name of the Pi is not known | Only the address can be shown. Type the password again and press Save and connect, so that the app can ask the name. |
| Connected, the bypass key is wrong | Type the key that Node-RED expects |
| Connected, bypass key not checked | Node-RED does not answer. Only the swipe, the timer of the light and the time of the pump need it. |
| Connected, but the password is not kept | This phone cannot encrypt it |
| Connected, but the key is not kept | The same, for the bypass key |
| Fill in the address, user and topic | One of these three is empty |
| Another computer answers here | Go on only if you installed the Pi again or replaced it |

## Safety

- **The password** is used to add a key for this phone to `~/.ssh/authorized_keys` on the Pi. It is saved, encrypted by Android, unless you turn off **Keep password on this phone**.
- A write-protected Pi forgets that key at a restart. With a kept password the app adds it again by itself. Without it, sign in again, or sign in once while the Pi is unlocked.
- To block the phone, remove the line that ends with `monitor-zigbee` on the Pi, and change the password if it was kept.
- The key on the Pi can only reach Mosquitto (`127.0.0.1:1883`). It cannot run commands or read files.
- The app remembers the identity of the Pi and warns if another computer answers.
- **Lock** has no PIN. A swipe over a setting never changes it, only a tap. Lock protects all settings against changes by accident, not against other people.
- The bypass key goes to Node-RED (port 1880) over plain HTTP. It can only press the button of the light timer.
- The only permission is the network. The app is connected only while it is on the screen, and 10 seconds longer.
- The last known status of the cards is saved on the phone, inside the app.

## Versions

Every version and its changes are in [CHANGELOG.md](CHANGELOG.md).

## Code

Plain Java in `app/src/main/java/com/patniknoy/monitorzigbee`. The only library is [JSch](https://github.com/mwiede/jsch), for SSH.

| File | What it does |
|---|---|
| `MainActivity` | The screen with the cards |
| `Board` | All cards together: their places, and moving them |
| `Card`, `SwitchView` | One card, and a switch |
| `GlowScroll`, `Bounce` | Scrolling with the green light at the end, and what a tap looks like |
| `Label`, `Paragraph`, `Field` | Texts that start and end exactly at their letters, and a field to type in |
| `Device` | Reads what Zigbee2MQTT says. **Your own names** are at the top: the usual order of the cards, the light with the timer, and the motor. |
| `Link` | Stays connected |
| `Ssh`, `Mqtt` | The tunnel to the Pi, and the language of Mosquitto |
| `SettingsActivity`, `Store`, `Vault` | Settings, what is saved, and the encryption of the password |
| `Bypass` | The timer and the 45 minutes of the bathroom, and the time of the pump, through Node-RED |
| `ic_settings`, `ic_reset`, `ic_motor` | The icons, in `app/src/main/res/drawable` |
| `T` | The texts in English and Indonesian |
| `Ping` | The ping button |


## Contributors

| Who | Did what |
|---|---|
| **DTA** ([patniknoy](https://github.com/patniknoy)) | The idea and the owner of the app. Decides what it does and how it looks: chooses from the drawings, and says when to build. Runs the Raspberry Pi with Zigbee2MQTT and Node-RED, and tests every version on a real phone at home. Found most of the faults in the look. |
| **[Claude](https://claude.com)**, an AI made by Anthropic | Writes all the code, the tests and the texts in both languages. Makes the drawings, the icons, the README and the change log. Tests every version on emulators with a pretend Pi, and releases it. |

**Working time:** about 9 hours together, from the first line of code until version 1.0.8. That was on 30 December 2026 from 20:09 until 02:00 in the night, and on 31 December 2026 from 06:22 until 08:38, from 09:11 until 09:45 and from 13:05 until 13:35 (Jakarta time). It is measured from the times of the changes on GitHub and of the messages. Waiting for builds is included, and the talk before the first line of code is not.

## License

Monitor Zigbee is under the [GNU General Public License v3.0](LICENSE) (GPL-3.0-only), Copyright (c) 2026 DTA. You can use, change and share it, but if you share it or a changed version, you must do so under the same license and provide the source code. There is no warranty.

The license changed from MIT on 3 January 2027. Copies released under MIT before that date keep the MIT license.

The code was generated by [Claude](https://claude.com) from the ideas and choices of DTA.

The SSH library JSch has its own BSD-style license, in [LICENSES-LIBRARIES.txt](LICENSES-LIBRARIES.txt).
