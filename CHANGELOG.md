# Change log

The newest version is on top. The app and the release take their version from here.

## 1.0.3

- New: the card of the bathroom also says in words what the colors mean: "Swipe for bypass", "Wait 42 seconds" or "Swipe to turn OFF".
- The signal and the last update ("Heard 2 min ago", "Last saved status") are now in Details, and hidden on the cards. That makes the cards smaller. New in Settings to show them again: Show signal and last update on the cards.
- When a device does not answer, its card says so in red, with the last update and the signal.
- New in Settings: Language. Indonesia, English, or the same as the phone.
- Keep password on this phone is now on by default. With the address, user and topic already filled in, only the password is needed.
- The hint in the field of the bypass key is no longer cut off.
- License: MIT.

## 1.0.2

- New: swipe the card of the bathroom left or right to turn on the right light with bypass for 45 minutes. After 1 minute, a swipe turns it off.
- New: the color of that card. White: on, with the normal timer. Orange: bypass, too early to turn it off. Green: bypass, a swipe turns it off. A swipe while it is orange only shows how long to wait.
- New: that card shows the timer of the Pi, such as "OFF in 0:08:12" or "Bypass 0:44:10".
- New: the sockets show the countdown of the timer inside them, while it runs.
- New in Settings: Bypass key, the key set in Node-RED. It is kept encrypted. The timer works without it.
- The app counts nothing by itself any more, because it is not always open. Pump socket shows only "Motor running" or "Motor stopped".
- The app asks the Pi as little as possible: at the start, after a change, and otherwise every 15 seconds.
- The password field now says which password it needs.

## 1.0.1

- Sign-in problems now say what is wrong: the Pi refuses the password, accepts only keys, or does not answer.
- If the Pi accepts only keys, the app makes a command that adds the key of this phone.
- Fixed: the password was readable while typing. It is now hidden, with a new option Show password.
- New: Keep password on this phone, encrypted. The app then signs in again by itself after a write-protected Pi restarts.
- New: Ping button for the IP address. It also looks if SSH is open.
- The lock is now a normal button, without a PIN.
- Settings is now an icon: a soft gear.
- Sharper motor icon with straight lines, a new sharp app icon, and smoother text in the switches.
- New: switches, buttons and the settings icon bounce when you press them.
- DTA is named as a contributor.
- Every build now measures the alignment of the texts, icons and boxes.
- All texts in Settings start at the same place, and the build text is "DTA build" with the version and date.

## 1.0.0

- First version: cards with switches, readings, signal and details for the Zigbee devices.
- Bathroom shows how long the right light is on, and Pump socket how long the pump runs.
- Sign-in to the Pi with address, user and password.
