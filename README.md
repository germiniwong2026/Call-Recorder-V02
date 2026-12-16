# Call Recorder (personal-use project)

Automatically records both regular phone calls and WhatsApp calls.

- **Phone calls**: detected via Android's TelephonyManager (a live service,
  not the old broken manifest-receiver approach). Recording starts the
  instant the call connects.
- **WhatsApp calls**: detected by watching for WhatsApp's own ongoing-call
  notification (there's no official API for this — see
  `WhatsAppCallListenerService.kt` for important caveats). Requires turning
  on "Notification access" once, manually, via the button in the app.

Either way, you'll see a notification with a **"Stop Recording"** button
while it's recording — tap it to stop early if you want. The notification
is set to low priority (no sound/vibration) so it's unobtrusive, but — as
explained below — it cannot be removed entirely.

## Important limitations — please read before relying on this

1. **The recording notification cannot be hidden.** Since Android 9, a
   foreground service that uses the microphone must show a persistent
   notification. This project makes it as unobtrusive as possible (low
   importance, no sound, no vibration — it just sits in the shade), but there
   is no supported way to remove it, and this project doesn't attempt one.
   That protection exists so people aren't secretly recorded, which also
   protects *you* legally if you ever need to use the recording as evidence.

2. **On most Android 10+ phones, only your own microphone audio is reliably
   captured** — not the other caller's voice directly from the call audio
   path — unless your device manufacturer exposes that capability. Some
   Honor/Huawei, Samsung, and Xiaomi builds include a manufacturer call
   recorder that *can* capture both sides. **Check Settings → Phone app →
   Call recording on your Honor X9b first** — if MagicOS has it built in,
   it'll likely work better than this project out of the box.

3. **Check your local law before recording calls.** Many countries/states
   require that at least one party (sometimes all parties) consent to being
   recorded. Consider adding a short announcement at call start — I'm happy
   to build that next if you want it.

## Build instructions

1. Install [Android Studio](https://developer.android.com/studio).
2. Open this folder as a project (`File > Open`).
3. Let Gradle sync (it will download the Android Gradle Plugin and
   dependencies — requires internet).
4. Connect your Honor X9b via USB with Developer Options + USB debugging
   enabled, or export a signed APK via `Build > Generate Signed Bundle / APK`.
5. Install the APK, open the app once to grant permissions (microphone,
   phone state, notifications).
6. Make a test call — recording starts automatically and saves to
   `Android/data/com.example.callrecorder/files/Music/CallRecordings/`.

## Project structure

- `PhoneStateReceiver.kt` — detects when a call starts/ends and posts the
  "Start Recording" prompt
- `CallRecordingService.kt` — handles the Start/Stop button taps, does the
  actual recording, and shows the quiet notification
- `MainActivity.kt` — requests permissions, lists saved recordings
