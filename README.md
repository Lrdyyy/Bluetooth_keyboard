# BT Keyboard (Android)

Turns an Android phone (Android 9+) into a **real Bluetooth keyboard**.
Pairs like any store-bought keyboard with an iPad, iPhone, Windows/Mac laptop, Android TV, or smart TV, and the other device needs no app.

## Get the APK (no Android Studio needed)
1. Create a new GitHub repo and upload this folder (keep the `.github` folder).
2. Open the repo's **Actions** tab. The "Build APK" workflow runs automatically, or you can click *Run workflow*.
3. When it finishes, open the run and download **BTKeyboard-debug-apk** (it's a zip with `app-debug.apk` inside).
4. Copy the APK to your phone, open it, and allow "Install unknown apps."

Or open the folder in **Android Studio** and press Run.

## Use it
1. Open BT Keyboard on the phone and allow the Bluetooth permissions.
2. Tap **Make discoverable**.
3. On the iPad or laptop, go to **Settings → Bluetooth** and tap the phone's name. Confirm the pairing on both devices.
4. The device shows up under *Paired devices*. Tap it if it isn't already connected (✅).
5. Type in the text box. Each key is sent live, autocorrect fixes included.
   Use the buttons for Esc, Tab, ⌫, arrows, ⌘C/⌘V (iPad/Mac), Ctrl+C/Ctrl+V (Windows), and ⌘Space (iPad search).

To switch targets, tap a different paired device. The phone connects to one host at a time.

## Notes / limits
- **iPhone or iPad as the keyboard isn't possible.** Apple blocks apps from acting as Bluetooth keyboards. Only Android can do this.
- Some phone brands disable the Bluetooth HID Device profile. If the app shows "refused to register", that phone can't do it. Most Pixel, Samsung (One UI 2+), Xiaomi and Oppo phones work.
- Uses the US key layout. Emoji and non-Latin characters are skipped.
- If the iPad's on-screen keyboard disappears while connected, that's normal because iPadOS sees a hardware keyboard.
- Keep the app open while typing. Closing it unregisters the keyboard.
