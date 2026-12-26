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

- **Home.** A greeting, one place to ask something by typing or by voice, and the apps the signed-in person may open,
  in the order they arranged on the server, each with a line of what goes on in it. Up to three of them stand beside
  Home in the navigation bar; from any other page the Apps button opens a sheet with all of them. Every app's first
  screen wears the same header buttons: the app's own, Apps, the Notifications bell, then the app's menu.
- **Settings.** Notifications are drawn from the server's list of kinds: a switch per kind that turns
  it off everywhere (mail included), a tick per kind for this phone, a mail switch where a kind mails,
  and the section that turns push on for this phone. Appearance holds the theme and the order of the
  apps; Location picks the device that reports the position. The Notifications page also lists your
  other phones and browsers: each opens to pause it (30 minutes to 07:00), read its sleep window and
  tick the kinds that reach it. Devices and sign-ins lists where you are signed in, signs one device
  out or all of them, and manages the keys a Garmin watch sets alarms with. **Usage** shows the plan's
  windows against a steady pace, and a guest's share of the week.
- **Help and the welcome guide.** Settings, Help explains every part of PAI, its signs and its words,
  each with the symbol this app draws for it; the words come from the server, the same on the web and
  the iPhone. The first time a person signs in on this phone a short welcome guide opens, a few cards to
  swipe through with Skip on each; once dismissed it stays away for that person here, and Help opens it
  again.
- **Sessions.** A live list: rows follow the server, and the order holds still while the list is
  touched or scrolled away from its top. Search by meaning or by text, Manual / Scheduled / Both views,
  hiding closed sessions, and pin, close, rename, compact and close, delete and resume by swipe or
  long press.
- **The open session.** The transcript with replies in markdown, tool calls and results, thinking,
  hooks, edits and compaction; pictures and files from the session open in a viewer. It follows new
  messages only while you are at its end, keeps your place across leaving, devices and links, and
  searches by text or kind of message. A message can be cloned or reset from, the transcript exported
  and feedback sent.
- **The composer.** Text is kept as a server draft shared with your other devices. Messages go through
  an outbox on the phone that survives the app being closed or killed, with undo send, send now, move to
  background and stop. Photos, camera pictures, files and pasted images attach as soon as they are
  picked. A picture can go to the model as the text read from it instead (tap its chip: "Send as text
  only"; "Send pictures as text" in a session's menu makes it the session's default), which costs
  characters rather than image tokens. Another app can share text and files into a session or a new one.
- **Dictation.** The microphone beside the field dictates into it: the words appear as they are spoken,
  marked as dictated, and recording goes on with the screen off or the app in the background, with a
  notification to stop it. Quiet stretches are not sent, and a stretch the connection missed is
  transcribed from the phone's own copy of the recording once it is back.
- **New session.** The message first, and who can read the chat; kind, model and effort, a folder browser with favourites,
  and the no-memory switch under Options.
- **Open items.** The questions and suggestions agents ask for appear as cards inside replies and as a tab
  of Reports, with one line under a conversation's bar while one waits out of sight. Tapping an answer marks
  it, and a button sends it to the session; a card can also be answered in your own words, made a todo, moved
  to another session or dismissed.
- **Subagents and the terminal.** A session's subagents as a list, with a bar to message or stop one.
  The terminal shows the live pane in colour with scrollback, arrow, Esc, Ctrl and new-line keys, and a
  field whose text is sent only when asked.
- **Notifications with the app closed.** With Google Play services they come through Google's push
  service and a push relay, which carry only a message sealed with a key that exists on the phone and
  the server; without, through a [UnifiedPush](https://unifiedpush.org) helper app such as
  [ntfy](https://ntfy.sh). Each kind of notification is a channel of its own in the system settings, a
  tap opens what it is about, and a ringing alarm takes the screen.
- **Todos.** The person's views and lists, a list's open todos with the day, deadline and tags under each
  title, a tick that marks one done (with Undo) or takes it back, a todo sheet with its description and
  subtasks, and an add line that shows what the server read from the words (a day, a tag) before it is
  sent. Changes are drawn at once and queued on the phone, so a tick or an add made offline goes out
  later, in order; a todo notification or a Todos link opens that todo. Encrypted todos are read and
  written on the phone once the person's key is entered in Settings > Encryption: a switch on a todo of
  a personal list encrypts it, and the lock beside the add line adds new todos encrypted. Days, the desk,
  search, the logbook, settings and editing anything but the title are not built.
- **Notifications app.** One list for the agent replies, todo nudges and reports waiting for you, with a
  bell on the start screen that counts every unread one. All and Unread are chips, the kind is chosen in the
  filter sheet, and the last choice is remembered on this phone. Swiping a row to
  the right marks it read or unread, a tap opens what it is about, and marking what the filter shows as
  read offers Undo. While the app is open the server pushes nothing and a banner shows the arrival
  instead (shown again once when the app comes back within 30 seconds of one that arrived in the
  background); the tray's notifications offer Reply and Mark read, and one read elsewhere is taken back.
- **Links and shortcuts.** `pai://` links and web app links to a place the app has a screen for open
  in the app; the launcher offers a shortcut for a new session.

## Install

Android 8.0 or newer. Download the APK of the latest
[release](https://github.com/frederikberg/pai-android/releases) and open it, or add the repository to
[Obtainium](https://obtainium.imranr.dev/) to get updates. Updates install over an existing copy
because every release is signed with the same key.

Open the app and sign in; the sign-in runs in the browser against the server's identity provider.
Signing out also ends the phone's sign-in on the server and revokes it at the provider, so the
server's list of signed-in devices no longer shows the phone.

## Known limitations

- **Notifications.** On Android 13 and later a phone with Google Play services starts receiving once
  notifications are turned on in Settings, which asks Android's permission; on older Android it
  registers by itself after sign-in. The menu entry "Notification settings" leads to that page. An
  alert's Clear button is the owner's and the web's; here an alert row opens its body. A daily check
  while the phone is online renews the push relay's ticket before it expires, so the app need not be
  opened for push to keep working.
- **Settings.** An other device's sleep window is shown, not edited, and a browser cannot be removed
  from the list of push devices here; a device's kinds are chosen on its own page, with no per-kind
  overview of every device. The Usage page refreshes every half minute and has no pull to refresh.
- **Full-screen alarms need a permission.** Android 14 and later asks the person to allow full-screen
  alerts for the app; the Alarm screen offers a button to the system page.
- **Location.** The phone shares its approximate position for
  the weather only while the person has picked it as the reporting device, and only while the Weather
  app is open.
- **Reading aloud.** With the app out of sight, autoplay hears only the session whose screen was open
  when the app was left; a reply that arrives in a session the person navigated away from is not read.
  The app stays awake for the next reply for two minutes after the last sign that the session is still
  working, and never longer than half an hour; a notification with Stop ends the wait sooner.
- **Open items.** Add to message does not see
  changes made to the draft afterwards, and there is no Update message for a decision line already
  added. A decision picked while the phone is offline is lost if the app is closed before the pick is
  saved, and after a restart Add to message does not know which items it already added.
- **Dictation.** Live only: no batch mode, no list of past recordings and no microphone settings page
  (the silence gate is always on, in its automatic mode). A take the app is killed in loses what the
  connection had not delivered.
- **Signing out by the server.** When the server ends the phone's sign-in, the messages and drafts
  not yet sent are dropped with it.
- **Pulling back a pending message** withdraws every message of that session the server has not
  delivered yet, not only the one pulled.
- **Sessions.** The list has no machine filter. A new session starts on the server's own machine only.
- **Attachments.** The chips on a draft show file names, not thumbnails; a picture can still be sent as
  text from its chip, but the switch shows no picture beside the text, and the session menu that holds the
  default is the list's, not the transcript's.
- The app is not in Google Play.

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
