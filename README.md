# Happy Silent Roommate

An Android app that provides gentle haptic feedback when speech volume exceeds a configurable threshold during quiet hours.

## Motivation

My roommate is very sensitive to noise, and I sometimes speak louder than I realise in the evening.

The goal of this project is to provide subtle vibration feedback whenever I exceed a configurable sound level, helping me stay aware of my volume without disturbing others.

The app is designed to be privacy-friendly:
- no cloud services
- no audio recordings
- local processing only

## Current Status

🚧 Early development

Completed:
- Android Studio project created, package `io.github.rosale137.happysilentroommate`
- Live microphone level (RMS in dBFS), computed locally, no audio stored
- Oscilloscope view of the last 30 s with the limit and the integration time dragged directly in the plot
- Automatic vibration when the integrated level exceeds the limit; while you stay too loud the
  reminders come faster (adjustable range) and stronger (soft tap, double tap, long buzz)
- Urgency fades slowly once you are quieter, so getting loud again soon continues where it was
- Adjustable hysteresis, shown as a dotted line in the plot
- A coral flash with every buzz (the elephant's sky and the number by default; whole screen or off
  in the settings), plus a buzz counter
- Settings are saved on the phone
- Test-vibration button that plays the three patterns in turn
- Listening in the background (foreground service): keeps going with the screen off, started and
  stopped in the app; the notification shows the buzz count, turns coral while too loud and has a
  Stop button
- The app ignores the microphone while the phone vibrates, so its own buzz never triggers the next one
- Tested on a Pixel 8 with Murena /e/OS (Android 15). With Do Not Disturb on, the phone does not vibrate
- Quiet times: listening starts and stops on its own, up to five times with their own weekdays
  (a time past midnight belongs to the day it starts; overlapping times merge). Two modes to choose in the app: standby (waits in the background with a small notification and
  starts by itself) or reminder (a notification at the start time, one tap starts listening).
  After a phone restart, standby needs one tap on a notification
- App icon: an elephant that may not trumpet (mockups of the other ideas in `docs/mockups/08-app-icon.html`)
- HTML mockups of the planned screens in `docs/mockups` (open `index.html`)
- Less text: the main screen shows only listening and the live level with the plot. Quiet time,
  reminder speed, calm-down margin (hysteresis) and the test vibration are on a settings screen.
  Each "?" gives one or two sentences; "More…" opens a Q&A screen at the matching question
- Opening the app no longer listens by itself: it listens only after Start listening (or during
  the quiet time) and keeps going until Stop. Each start begins from zero (buzz count, plot and
  urgency)
- Elephant mascot (mockup in `docs/mockups/09-elephant.html`): the elephant is the one who gets
  disturbed, the little mouse is you. The mouse tiptoes while it is quiet, hops and sings when it
  gets loud; the elephant follows the alert stages ("Shhh!", trumpets silently, stamps) and calms
  down slowly. The main screen shows the number in the middle with the elephant and the plot above
  and below; in the settings you choose what is shown and which is on top. The animation runs
  only while the app is visible, at 30 frames a second (15 while everything rests)

- The notification shows the elephant's mood as a still picture (small at the side, big when
  expanded), only while the elephant is shown

- Choice of microphone (tested with Bluetooth earbuds; a wired headset is not yet tested): automatic, the
  phone's own, a headset or USB microphone, or (experimental) a Bluetooth headset or speakerphone
  placed somewhere else. Each microphone, and each Bluetooth device by its name, keeps its own
  noise limit and averaging time; a new one starts with the values in use. If the chosen one is
  disconnected, the phone's microphone takes over, a rattle of short pulses tells you (again every
  5 minutes until you close the message), and three short pulses tell you when it is back. The
  number box has a round start/stop button and a symbol for the microphone measuring

- Several quiet times with weekdays (testing stage). Each can start in its own mode and switch
  to a profile while it runs
- Profiles (testing stage), for example Home and Work: noise limits, buzzing, microphone,
  elephant and plot. "Standard" is fixed; the active profile is chosen below the "?" next to the
  number or at the top of the settings. Changes save by themselves

## Planned Features

Built step by step; each step is runnable on its own.

- [x] Microphone level monitoring
- [x] RMS-based volume detection (integrated over an adjustable time)
- [x] Adjustable volume limit
- [x] Vibration feedback when the limit is exceeded
- [x] Reminders that speed up and get stronger while you stay too loud, with hysteresis
- [x] Foreground service, so it keeps listening with the screen off
- [x] Quiet time with automatic start and stop (one daily window)
- [x] Settings screen and in-app help (questions and answers)
- [x] Elephant mascot animation, with a choice of elephant, plot or both
- [x] Elephant pictures in the notification
- [x] Choice of microphone, including Bluetooth, with its own values per microphone
- [x] Several quiet times with weekdays, and profiles
- [ ] More settings: choice of vibration patterns, pause button, units
- [ ] German translation (move the texts into `strings.xml`)
- [ ] Later: only listen when at home (geolocation)

### Optional features to come

- New name: the app texts are no longer only about a roommate, so a more general name may fit
  better, still funny and with "happy" in it. Ideas: Happy Hush (short, fits under the icon),
  Happy Inside Voice ("use your inside voice!"), Happy Hushephant or Happy Whisperphant (the
  elephant in the name), Happy Pssst, Happy Ears. The package name stays, so updates keep the
  settings.

- Fitness band or smartwatch: forward the "too loud" buzz to a band on the wrist, for example
  via [Gadgetbridge](https://gadgetbridge.org/) (works without Google services, so also on
  Murena /e/OS). Useful when the phone is not close enough to feel it.

## Tech Stack

- Kotlin
- Android SDK
- Jetpack Compose
- Android Studio

## Installing

Sideload for now: build with `./gradlew assembleDebug` and install
`app/build/outputs/apk/debug/app-debug.apk` (for example `adb install -r`). It needs only
the microphone, vibration and notification permissions, no Google services, so it also runs on Murena /e/OS.

## Development

Developed by Lena, code and documentation written by Claude Code.

## License

No license yet, all rights reserved.
