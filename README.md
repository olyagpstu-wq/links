# Personal Agent — Stage 1 (MVP)

A personal, sideloaded Android assistant that can read your screen and
tap/type/scroll on your behalf, driven by typed or spoken commands.
Built for your own Galaxy A16 5G, not for the Play Store.

## What Stage 1 actually does
- You type or speak a command (e.g. "open Chrome and search for X").
- The app reads what's on screen (text, buttons, inputs).
- It sends that + your command to Google's Gemini API (free tier).
- Gemini replies with ONE structured action (tap/type/scroll/etc).
- The app performs that one action, reads the screen again, and repeats.
- Before anything resembling send/pay/delete, it stops and asks you to confirm.
- You can hit STOP at any time — it finishes the current step and halts.

## What Stage 1 does NOT do yet
- No continuous/background operation — it only acts while this screen is open
  and you pressed Start.
- "open_app" is logged but not actually launched yet (you open the app
  manually, then give the next command) — a 10-line addition for Stage 2.
- No memory of past sessions (no Room database yet).
- No PDF/Excel/PPT-specific tooling on-device — for those, use Claude.ai in
  your browser as discussed; this app is for on-screen phone control only.

## One-time setup (do this once)

### 1. Install Android Studio
- Download from https://developer.android.com/studio (free).
- Install with default options. This alone can take 30–60 minutes depending
  on your internet connection — it's a large download.

### 2. Get a free Gemini API key
- Go to https://aistudio.google.com/app/apikey
- Sign in with any Google account, click "Create API key". It's free up to
  a daily quota, no card required to start.
- Copy the key.

### 3. Open this project
- Open Android Studio → "Open" → select the `PersonalAgent` folder.
- Let it finish "Gradle sync" (first time can take several minutes while it
  downloads dependencies — this needs internet).

### 4. Add your API key
- Open `app/src/main/java/com/personalagent/app/MainActivity.kt`
- Replace `PUT_YOUR_GEMINI_API_KEY_HERE` with the key you copied.

### 5. Connect your phone
- On your Galaxy A16 5G: Settings → About phone → tap "Build number" 7 times
  to enable Developer Options.
- Settings → Developer options → turn on "USB debugging".
- Plug the phone into your PC with a USB cable, allow the debugging prompt
  that appears on the phone.

### 6. Run it
- In Android Studio, select your phone from the device dropdown (top toolbar).
- Click the green ▶ Run button.
- The app installs and opens on your phone.

### 7. Turn on the one permission it needs
- In the app, tap the "Screen access: OFF" chip — this opens
  Settings → Accessibility.
- Find "Personal Agent" in the list, turn it on, confirm the prompt.
- This is a manual, explicit step Android requires from you — the app
  cannot and will not try to turn this on by itself.

## Trying it
- Open Chrome on your phone manually first (Stage 1 doesn't launch apps yet).
- In Personal Agent, type: `search for best biryani in Dhaka`
- Press Start. Watch the activity log — it will show each step
  (observed screen, tapped element, typed text, etc).
- Press STOP at any point to test the interrupt.

## Honest limitations right now
- This is a first build. Expect some trial and error getting Gradle/Android
  Studio set up if this is your first time — that's normal, not a sign
  something is broken.
- The Gemini free tier has a daily request limit; if you hit it, the app
  will show an API error in the log rather than crash silently.
- Accuracy depends entirely on how well Gemini reads the screen elements —
  complex or custom-drawn UI (games, some custom apps) may not expose
  enough accessibility info to control reliably. Standard apps (Chrome,
  Gmail, Settings, most normal apps) work much better.

## Next stages (not built yet, ask to add once Stage 1 works for you)
- Stage 2: actually launch apps (`open_app` wired to `Intent`), Room
  database for task history, a persistent foreground-service indicator.
- Stage 3: your office-task features (summaries, drafting) layered on top,
  reusing the same confirm-before-send safety gate.
