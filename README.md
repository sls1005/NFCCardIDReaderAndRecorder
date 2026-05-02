# NFC Card ID Reader & Recorder

NFC Card ID Reader & Recorder is a basic tool to read the ID of an NFC tag and copy it to the clipboard. It also records the ID of every NFC tag detected (so that you will have a list of who had arrived and scanned their cards).

It features a traditional terminal-like interface, so it is easy to read the history and process it with another program.

The goal of this app is to simulate a card-reader, so it uses the common little-endian decimal represetation for card IDs (but can also be configured to use hexadecimal).

Furthermore, this app doesn't have an intent filter for NFC, so it will **not** pop up randomly just because someone's card is near you. It only detects NFC tags while in the foreground, and never when it is in the background or not launched yet. Therefore, it will not conflict with your payment apps, and will behave as if it doesn't exist until it's launched.

### Screenshots

![](screenshots/screenshot1.jpg)