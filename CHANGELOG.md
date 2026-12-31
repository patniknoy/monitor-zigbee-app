# Change log

The newest version is on top. The app and the release take their version from here.

## 1.0.8

- The warning of the pump is much easier to see: after 30 minutes its whole card is orange, and after 1 hour deep red. Before, only the motor icon, the text and the time changed.
- On both colors the texts and the motor icon are black, the Details box is white, and the switch has a dark edge, the same as on the card of the light.

## 1.0.7

- The pump card shows how long the motor is running. The time comes from the Pi, so it is right also if the app was closed.
- A warning on that card: after 30 minutes the motor icon, the text and the time are orange, and after 1 hour they are red.
- The Pi is asked for that time at once when the pump starts or stops, and again after 2 seconds.

## 1.0.6

- After you move a card, a round arrow shows at the top right, as big as the settings icon. Tap it, and the cards glide back to the usual order.
- A swipe over a setting, button or switch does nothing any more. Only a real tap counts. Before, a short swipe could change a setting by accident.
- Lock protects all settings now. Only Ping and Unlock still work.
- A soft green light at the top or bottom when you pull past the end. It follows your finger.
- The dark edge around the switches is always on when the card is white, orange or green, so its setting is gone.
- The timer of the light is asked from the Pi at once when the light goes on or off, and again after 2 seconds. While the light is off, it is asked only once a minute.
- With big letters on the phone, nothing stands over something else any more.
- Tested on Android 16, too.

## 1.0.5

- Moving a card is smooth now: it floats below your finger, the others flow aside as far as you push them, and it glides softly into its place.
- The last known cards show at once when you open the app, a little gray until the Pi answers.
- No false error at the start: first "Connecting to", and the red error only after 10 seconds. A wrong password still shows at once.
- No flicker any more when the app connects again. After a short trip to Settings it does not have to connect again.
- The time left of the light is much bigger. The timer of a socket is bigger too, and stands beside Details.
- Every text, box and icon lines up exactly, on the cards and in Settings. The room between the lines is the same on every card.
- Warnings and answers are short and always on one line, so nothing moves. "No answer" stands beside Details, and the answer of Ping where "Signed in" stands.
- Messages over the cards have bigger letters.
- New in Settings: Dark edge on switches. It is on, and makes the switches easier to see on a white, orange or green card.
- Better texts in English and Indonesian.
- A fast double tap on the settings icon opens Settings only once.
- The app is smaller, because unused parts of the SSH library are gone.

## 1.0.4

- The cards now fill the whole display, with no empty room at the bottom. If they do not fit, the screen scrolls.
- New in Settings: Fit cards to the screen. It is on. When it is off, the cards are only as high as needed.
- New: hold a card for half a second and move it to another place. The app remembers the order. New in Settings: Hold a card to move it. It is on.
- After a move, a round arrow stands behind that setting. Tap it to put the cards back in the usual order.
- The app now always stays in portrait, also when you turn the phone.
- Taller and wider switches.
- The settings icon is bigger and stands right after the address.
- New: tap the address to see the name of the Pi, and again to see the address. The app asks the name when it signs in with the password, or else asks the router.
- The Details box is smaller and further away from the switch below it.
- Settings now fits on one screen of most phones, with shorter texts and the build text in the center. Ping stands beside the address, the user beside the topic, and Lock beside Save and connect. On a small phone it scrolls.
- All texts in Settings now have the same letters.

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
