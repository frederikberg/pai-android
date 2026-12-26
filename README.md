# PAI for Android

[![CI](https://github.com/frederikberg/pai-android/actions/workflows/ci.yml/badge.svg)](https://github.com/frederikberg/pai-android/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/frederikberg/pai-android)](https://github.com/frederikberg/pai-android/releases)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](https://opensource.org/licenses/MIT)

Native Android client for PAI Cloud, a personal system that runs Claude Code sessions on a cloud
VM and drives them from a phone. This app is the Android front end for it, the sibling of
[pai-ios](https://github.com/frederikberg/pai-ios), and it shows what the server lets a guest of
that system do: the sessions, their transcripts, a composer, and the decisions agents ask for.

It talks to one specific, privately hosted server whose address is compiled in. Signing in works for
people that server's identity provider knows, so for anyone else the repository is mainly something to
read: the parts underneath are worth reusing (below).

## What it does

- **Home.** A greeting, one place to ask something by typing or by voice, the one thing that waits for you (a question, a
  conversation that stands still, an alarm, a late todo), and your apps with a line of what goes on in each. The first
  three stand beside Home in the navigation bar; from any other page the Apps button opens a sheet with all of them.
- **Sessions.** A live list headed by what waits for you, what is pinned, today and earlier. The order holds still while
  the list is touched. Search by meaning or by text; swipe to pin or close; everything else about a session (rename,
  export, model, link, resume, delete) is in one sheet. A new session starts with the message and who can read it.
- **A conversation.** Answers as plain text with tables, coloured changes, pictures and files; everything done on the way
  to an answer is one line that opens to its steps. It keeps your place across leaving, devices and links, can be
  searched, exported, cloned or reset from a message.
- **The message box.** Text is a draft shared with your other devices. Messages go through an outbox on the phone that
  survives the app being killed, with undo, send now and stop. Pictures can go as the text read from them. The plus
  brings back past messages and recordings and holds a temporary note. Another app can share into a session or a todo.
- **Dictation and reading aloud.** Words appear as they are spoken, or after you stop; recording goes on with the screen
  off, and what a lost connection missed is written down from the phone's own copy. Replies can be read aloud, one after
  the other, also with the app out of sight.
- **Reports and open items.** Reports open inside the app, with their questions answered on the page. The questions PAI
  asks appear as cards in the conversation and as a tab of Reports.
- **Todos.** Lists, views, tags, the desk, the days ahead, search and the logbook; every field of a todo, its history and
  Undo for each change; adding by typing, by dictation or in plain words; shared lists, reminders, a calendar connection
  and end-to-end encrypted todos. Changes are drawn at once and go out in order once there is a connection.
- **Alarm, Weather, Usage, Quick Actions.** An alarm that takes the screen until it is stopped or snoozed; the next hours
  and days with the rain radar; how much of the month is left; tiles that do one thing with one tap, also on the home
  screen and in Android's Quick Settings; the page itself opens from a long press on the app icon and from a tile
  there.
- **Notifications.** One list of what waits, by kind, with swipe to mark read. With the app closed they come through
  Google's push service and a relay that carry only a message sealed with a key known to the phone and the server, or
  through a [UnifiedPush](https://unifiedpush.org) helper app such as [ntfy](https://ntfy.sh). The tray offers Reply and
  Mark read. A sleep mode guarded by a PIN keeps the nights quiet.
- **Settings and help.** Which notification reaches which device, signed-in devices, voices, microphone, encryption, the
  order of the apps. A welcome guide, help pages, and "Report a problem" with words, dictation and pictures.
- **Links and shortcuts.** `pai://` links and web app links to a place the app has a screen for open in the app.

## Install

Android 8.0 or newer. People on the server owner's tester list install the app from Google Play through their
invitation link, and Play keeps it up to date. Everybody else downloads the APK of the latest
[release](https://github.com/frederikberg/pai-android/releases) and opens it, or adds the repository to
[Obtainium](https://obtainium.imranr.dev/) to get updates. Updates install over an existing copy
because every release is signed with the same key. Google Play signs with a key of its own, so changing from one
source to the other means uninstalling the app first.

Open the app and sign in; the sign-in runs in the browser against the server's identity provider.
Signing out also ends the phone's sign-in on the server and revokes it at the provider, so the
server's list of signed-in devices no longer shows the phone.

## Known limitations

- **For guests.** Administration and alerts, which only the server's owner has, are not here, nor are a session's terminal
  view and the card table of the web app.
- **Notifications.** On Android 13 and later a phone starts receiving once notifications are turned on in Settings, which
  asks Android's permission. A daily check while the phone is online renews the push relay's ticket before it expires.
- **Full-screen alarms need a permission.** Android 14 and later asks the person to allow full-screen alerts for the app;
  the Alarm screen offers a button to the system page.
- **Settings.** Another device's sleep window is shown, not edited, and a browser cannot be removed from the list of push
  devices here.
- **Location.** The phone shares its approximate position for the weather only while the person has picked it as the
  reporting device, and only while the Weather app is open.
- **Reading aloud.** With the app out of sight, only the session whose screen was open when the app was left is read on.
  The app stays awake for the next reply for two minutes after the last sign that the session is still working, and never
  longer than half an hour.
- **Open items.** Add to message does not see changes made to the draft afterwards.
- **Formulas** are shown as readable text, and code without syntax colours.
- **Sessions.** The list has no machine filter. A new session starts on the server's own machine only.
- **Pulling back a pending message** withdraws every message of that session the server has not delivered yet, not only
  the one pulled.
- In Google Play the app is an internal test: only people the server's owner has put on the tester list can install it.

## What is worth taking from here

| | Where |
|---|---|
| Sign-in with an OpenID Connect provider by hand: PKCE over a Chrome Custom Tab, a token set sealed with a key that never leaves the Keystore, and a refresh that happens once however many requests were refused together | `kit/src/main/kotlin/com/frederikberg/pai/kit/auth/`, `kit/.../session/` |
| An API client that tells a login proxy's bare 403 from the application's own JSON 403, renews the credential once and sends the request again | `kit/.../net/` |
| Server-sent events over OkHttp with reconnect rules that run in virtual time in tests: backoff with jitter, a watchdog for a quiet stream, resume from the last event id | `kit/.../live/` |
| Models that cannot fail a whole decode over one new value, and a test that holds them to the server's TypeScript types | `contract/` |
| A debug server inside the app, debug builds only, so a script can ask the app what it thinks instead of reading pixels | `app/src/debug/` |

## How it is arranged

Three Gradle modules. Anything a plain JUnit test can catch lives in the two JVM modules and runs
in seconds; the Android module is views and wiring.

| Module | What |
|---|---|
| `:contract` | the `@Serializable` models of the API, no behaviour |
| `:kit` | networking, sign-in, event streams, stores, the fixture interceptor |
| `:app` | Compose screens, the constructor wiring, the activities, the debug source set |

## Building

JDK 21 and the Android SDK are all it takes.

```bash
./gradlew ktlintCheck :contract:test :kit:test :app:recordRoborazziDebug :app:lintDebug :app:assembleDebug
```

A debug build started with `--ez fixture_mode true` shows canned data instead of reaching a server.
`docs/development.md` has the setup, how sign-in and the event streams work, the debug server and how
a release is cut.

## Docs

- [docs/development.md](docs/development.md): setup, modules, checks, sign-in, event streams, the API
  contract snapshot, fixture mode, the debug server and releasing.

## License

[MIT](LICENSE). The bundled fonts, Google Sans Flex and Google Sans Code, are under the SIL Open Font License
([licenses](licenses)); the icons are Material Symbols by Google, Apache License 2.0.
