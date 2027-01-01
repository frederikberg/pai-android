# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/),
and this project adheres to [Semantic Versioning](https://semver.org/).

## [Unreleased]

## [0.15.1] - 2027-01-02

### Changed

- Built with AndroidX Core 1.20.

## [0.15.0] - 2026-12-28

### Added

- A message you sent says under itself when it was sent, as an answer already does. Right under a time in the middle
  of the conversation it leaves it out, since that is the same time.

## [0.14.0] - 2026-12-27

### Added

- A dictated message shows a small microphone where each dictation marker stands, in the sent bubble and in the
  outbox; the words after it read as they were spoken. TalkBack says "dictated" at the sign. Session titles and
  previews leave the marker out.
- The session list shows how much a conversation holds ("18k") beside the time, small and quiet, nothing when the
  count is zero.

### Changed

- "Report a problem" is drawn neutral rather than amber, which read as a warning; the colours otherwise follow the
  shared table.
- Hidden sessions are left out of the start screen's waiting count and its waiting card.
- The start screen says "Good afternoon" from noon on; the hour before is still morning.

## [0.13.0] - 2026-12-27

### Changed

- "What PAI did", opened while PAI works, follows along: the newest step and the newest thought are open and in view,
  and the sheet goes on across what PAI writes in between. Scroll away or open a step yourself and it stays as it is
  until you are back at its end. A sheet on older work does not move.
- The app's icon is the pie: on the home screen, as a themed icon, on the start screen, at sign-in and in the status
  bar.
- Todos says "How soon" instead of "Horizon", and "Won't do" instead of "Drop" and "Dropped".

## [0.12.0] - 2026-12-26

### Added

- Quick Actions opens from a long press on the app icon and from a tile in Android's Quick Settings.

## [0.11.0] - 2026-12-26

### Changed

- New session starts as a normal chat again after an ultra-fast one. Ultra-fast stays chosen only while something you
  wrote for it is still waiting.
- An ultra-fast chat shows the hare and "Ultra-fast" in the list, at the top of the chat and above the message box.
- Usage now says how much is used, everywhere: "3% used" instead of "97% left".

### Fixed

- "No memory" no longer stays switched on for the next new session.
- A first message that could not be sent comes back with the kind it was to start as.

## [0.10.1] - 2026-12-26

### Changed

- "Edit" in Quick Actions is in the More menu, so the title is whole on a narrow phone.
- New session leaves its greeting out where large text and the keyboard leave no room for it, instead of showing half.
- The bar of an ultra-fast chat says what is left of the month in amber with no green mark beside it, as Home does.

### Fixed

- A message written without a network goes as soon as the network is back, not up to a minute later.
- A report's page says "Loading the report…" until it is really drawn, not only until it has arrived.
- Settings > Account names the person signed in, not the sign-in provider's number for them.

## [0.10.0] - 2026-12-26

### Changed

- New session holds only what you put there. What goes along stands above the message box, each report or
  question with its own ×, "Take all off" from two on, and always with Undo, which brings back the answer lines.
- A report in no session has a field: writing, speaking or adding a file takes the report into the message of a
  new session. The bar says where a report is, and "Move to…" replaces Transfer and Assign.
- Send waits until the report has reached the server, and sends nothing when it cannot.
- Usage says one thing everywhere, always what is left: Home, the Usage page, a new session, the bar of an
  ultra-fast chat and the mark beside the model name the budget and its share in the same sentence.
- Help and "Report a problem" stand above the settings pages.
- On the phone's own surfaces the Quick Settings tiles say "PAI" under their name, a long press on the icon tells the
  alarm and ultra-fast apart, a pinned camera, alarm or weather shortcut is called "PAI camera" and so on, and Quick
  Actions says "Added" once the tiles are there.
- The bar under a report reads in lines that start at one edge: where the report is with "Move to…" beside it, the
  sentence of a closed session, then the buttons on a line of their own. A closed session offers "Move to…" directly.
- In New session a report's or question's name takes two lines before it is cut, and the block fades at its end while
  a thing is hidden below it. What is left of a budget stands under the model's name, and opening Options puts the
  keyboard away.

### Fixed

- The words about a budget beside a model are dark enough to read, and Home's small tiles show their whole line on a
  narrow phone.
- A report no longer closes the app when the phone, short of memory, ends the process that draws it.
- The refusals under the message box no longer speak of a terminal.
- Replies read aloud keep the right position when one track follows another during offloaded playback (media3 1.11.2).
- A problem report sent from a conversation's menu leads back to the conversation, keeps its words until the page has
  gone, and its thanks stay long enough to be read.
- Making an encryption key says once what went wrong; a key the server refuses at once leaves nothing to finish.
- A session that works on beside its question no longer says that it waits for the answer, and its clock ends after an
  hour. An answer to a question stands in the conversation without its label, and a single answer is one tap.
- A microphone refused once can be allowed from the message box.
- The strip of a ringing alarm has Snooze beside Stop and stands apart from what is under it.
- A search marks the words it found in the sessions' names; "Yours" and "Scheduled" carry a check while they are on.
- The app's own words break at English syllables; what somebody wrote still breaks at German ones.
- A reminder's chip says when it rings, the reminder sheet starts at the todo's own time, and opening the time row
  of "When" sets no time by itself.
- On Home a third large tile takes the whole row, and what the card at the bottom cuts off fades out.
- A tag's "Quiet" switch has a glyph of its own.
- Large text: a row's marks no longer run into its value.

## [0.9.0] - 2026-12-26

### Added

- The whole app is redrawn, and what a guest does on the web or the iPhone can be done here too.
- Home greets by name, says in a line what goes on in each app, shows the one thing that waits for you, and has one
  place to ask something by typing or by voice. Home and up to three of your apps stand in a navigation bar; the Apps
  button opens the others from anywhere.
- Todos is complete: the day, time and length, deadline, repeat, reminders, tags, horizon, files, links, subtasks and
  description of a todo; the desk, the days ahead, search and the logbook; several todos changed at once; a todo's history;
  lists shared with others, views and settings. Every change has an Undo.
- Open items are a tab of Reports: a question is answered on its card and sent with one button, or in your own words.
- Ultra-fast chats for guests, with the choice of where they are kept and how much of the month is left.
- Dictation has a bar with time, level, Cancel and Done, and can write the words down after you stop. The plus brings
  back past messages, the last ten recordings and a temporary note.
- Quick Actions: tiles that do one thing with one tap, yours to arrange and to put on the home screen. "Alarm",
  "New todo" and "Ultra-fast" are also Quick Settings tiles and entries of a long press on the app icon.
- Report a problem with words, dictation and pictures; after a crash the next start offers to send what was noted.
- Alarm can be snoozed, says how long until it rings, and has a page for how long it rings and how often it reminds.
- Sleep mode, guarded by a PIN, puts the sessions away between two times and keeps notifications from this phone;
  "Pause on this phone" holds them back for a while.
- Settings has pages for your account, microphone and dictation, history and this phone.
- Share from another app into a new todo. Pictures on a message show as thumbnails, and a PDF opens inside the app.
- In a conversation a long press copies, selects or shares; searching marks the words it found.
- One sheet holds everything that can be done with a session, exporting from a time and a link to it included.
- Mistral models: the choices of a model stand in groups with who pays, and Usage and the chat say when the shared part of
  Mistral is used up. Settings has a page for the model a new session starts with.
- Sessions can be hidden from the list and shown again. A recording shows on every other screen and leads back to its
  session.

### Changed

- The app has its own look in light and dark: its own colours, typeface and icons, filled fields and buttons, and room for
  large text. The same thing has the same icon, name and colour as on the web and the iPhone.
- A conversation shows answers as plain text, with tables drawn as tables, changed files in colour and formulas as
  readable text. Everything done on the way to an answer is one line that opens to its steps and says what is being done
  while PAI works.
- What a session asks before it goes on looks like every other question. A message that did not get through offers Try
  again or goes back into the message box.
- The session list says in words what each session is doing and is headed by what waits for you, what is pinned, today and
  earlier. Swipe right pins, swipe left closes.
- New session starts with the message and who can read it; the other choices are folded under Options.
- Weather, Usage, Alarm, Notifications, the sign-in screen and the welcome guide are redrawn. Usage says first in one
  sentence how much is left.
- Connecting a calendar starts with your provider and says only what that one needs.
- Times and dates follow the phone's 12 or 24 hour setting everywhere. Long words break at German syllables.

### Fixed

- The first message of a new session stays in sight until its session opens. Without a connection it says what it waits
  for, can be tried again or taken back, and goes out once.
- The large title of an app comes back when its list is scrolled to the top again, and in Todos the small title opens the
  same menu.
- An alarm rings until somebody stops it, and wakes the phone also while other notifications of the app are showing.
- With the keyboard open, the message box and every other field sit directly on it, with no gap and nothing covered.
- A start in dark mode does not flash white.
- A link to a message lands on it also when the app is just starting.
- A long thought of a single paragraph can be opened, and a question at the end of a long answer is not cut off with it.

## [0.8.0] - 2026-12-25

### Changed

- The model pickers (new session, a session's model sheet) show each name with the version it means, such as "Opus · 5.6", and the Default row names what a new session starts on.
- A running session whose model name moved on since it started (its live model is another version of the same family) gets an "Opus · update to 5.6" or "Opus · back to 5.5" row in its model sheet, with a note that switching re-reads the conversation at full price.

## [0.7.0] - 2026-12-22

### Added

- The Calendar section says when a connection has stopped syncing ("Not syncing"), with what to do next.
- A calendar notice opens Todos > Settings > Calendar.
- Reconnecting offers first the calendar that still holds the events of your todos.
- "Make a todo" is offered on every event the server says can become one, a taken-back one included.
- Removing an account asks first; leaving the sign-in with something typed asks once; the app password can be shown.

### Changed

- Undo since lists every change, scrolls, and keeps its count in view; lines show when they happened and what can be
  taken back comes first. Applying a stopped plan says how many todos it changed and opens Recent changes.
- A refused sign-in is explained under the field it is about, above the keyboard. User name and address are sent as typed.
- A connection is named as a calendar ("Calendar “Todos”", "Disconnect the calendar “Todos”?"); its state is one word
  beside the name, folds are rows with a chevron, and Disconnect stands apart from the daily buttons.
- The first line says "N changes are waiting for the calendar, checked …" instead of "Up to date" while writes wait.
- Preview and stopped-plan wording is in the future tense, the preview names calendar, list and tag, and long lists of
  todos to be made arrive folded.

## [0.6.0] - 2026-12-22

### Added

- A timed todo shows how long it lasts after its time (`17:00–18:30`).
- Todos has a Calendar section, reached from the Todos home: connect a CalDAV calendar (Nextcloud, iCloud,
  Fastmail and others), read what will happen before anything is written, and keep an eye on it afterwards
  (sync now, pause, undo a change or everything since a point, disconnect, settle a link that stopped itself).

## [0.5.1] - 2026-12-19

### Changed

- Built with Kotlin 2.5.0, the Compose BOM 2026.12.00 and activity-compose 1.13.1.

## [0.5.0] - 2026-12-18

### Added

- Pictures can go to the model as the text read from them instead of as the picture, so a screenshot of plain text
  costs characters, not image tokens. A tap on a picture's chip in the composer opens "Send as text only"
  with the text that will be sent; "Send pictures as text" in a session's menu makes it the default for the
  pictures added to that session. A picture sent as text says so under itself in the transcript, and its viewer
  shows the text that was sent or reads it on request.

## [0.4.0] - 2026-12-18

### Added

- Settings, Help: what every part of PAI is and what its signs and words mean, worded by the server so the
  web, the iPhone and Android say the same. A short welcome guide opens once after a person first signs in
  on the phone, and Help opens it again.
- Encrypted todos. Settings > Encryption makes the person's encryption key (shown once, to be kept in a
  password manager) or takes one made on another device, and can show it again or remove it from this
  phone. With the key here, an encrypted todo shows its real title and description, its title can be
  edited, one switch on a todo of a personal list encrypts it or turns encryption off (with Undo), and the
  lock beside the add line adds new todos encrypted, without the line ever reaching the server in the
  clear. Without the key, an encrypted todo reads as "Encrypted todo" with a lock and its words cannot be
  changed; ticking, moving and dates work as for any todo.
- Help draws the lock sign. The encrypt switch is refused while a todo's description is not in hand, so it
  is never stored empty, and the welcome guide waits for a later start when a link opened the app.

### Changed

- The session's stop action reads Stop, as on the web and the iPhone, and its confirmation reads Stopped.

### Fixed

- Turning the phone, switching between light and dark or resizing the window no longer counts as leaving the
  app: the live updates stay connected and nothing is sent to the server as if the app had closed.
- A todo added just before leaving its page is no longer lost while the server reads its line, and Undo on a
  tick works after leaving Todos.
- Deleting an alarm says "Deleted" only when the server deleted it, and its Undo works after leaving the Alarm
  app.
- Characters typed quickly into the session search and a subagent's message box are no longer dropped, and
  words typed while a message to a subagent is on its way stay in the box.
- Opening or sharing a large file from a session no longer freezes the screen, and a file the phone cannot
  store says so instead of closing the app.
- Text shared into the app is no longer added to a draft without its files, or twice, when the phone turns
  while the files are read.
- "All as recommended" on a session's open items says how many picks the server refused instead of letting
  them vanish without a word.
- A busy server (it answers 408, 425 or 429) no longer makes a draft count as refused for good or a reply from
  a notification give up at once: both are tried again, like a message.
- A phone is registered for Google's push service once, also when several checks start at the same moment;
  two registrations at once used to show every notification a second time as an unreadable one.
- Several changes to todos made at once, on the screen and in the background, could lose one from the
  queue of changes waiting to be sent.
- A busy server (408, 425 or 429) no longer makes a change to a todo count as refused: it stays queued and is
  sent again, like a draft or a message.

## [0.3.0] - 2026-12-17

### Changed

- Ticking todos one after another no longer moves the list under the thumb: a ticked todo stays where it is,
  drawn done, until three seconds after the last tick, then the ticked rows leave together, as on the web
  and the iPhone. A second tap meanwhile takes the tick back. A repeating todo shows its tick at once and
  then its next day (`next: Tomorrow`) before it moves on, and a tick on a todo's sheet closes the sheet,
  with a haptic for every tick.

### Fixed

- Undo after ticking a repeating todo takes the tick back; it used to send a reopen, which changed nothing
  on a todo the tick had already moved to its next day.
- The file viewer opens on the picture that was tapped when a later message offers the same file again, so
  swiping shows the pictures beside it rather than those beside the file's first appearance.
- A picture rebuilt and offered again under the same path shows its new bytes in every message instead of
  the copy decoded earlier.

## [0.2.2] - 2026-12-15

### Added

- Coming back to the app within 30 seconds of a notification that arrived while it was in the background
  shows that notification's arrival banner once more, as on the web, because the server holds the phone push
  for that long and sends none when the person returns. A server that names no window gets no replay.
- A closed session says why and when it closed in the line above Resume, for example "Closed after sitting
  idle · Dec 15, 2026, 3:12 PM", as on the web. A reason the app does not know still shows the time, and a
  session without one keeps the old line.

## [0.2.1] - 2026-12-15

### Added

- Any user can switch a running session's model from the session header: the model shows as a chip that
  opens a sheet (a Claude session lists its models; an API session also lists the thinking levels of its
  model), as on the iPhone.
- The push registration is checked once a day while the phone is online, so a phone whose app is rarely
  opened renews its relay ticket before it expires.
- Changing one notification's read mark by swipe, long press or accessibility action offers Undo.

### Changed

- Unread-only in Notifications is a switch, and the kind chips say how many are unread.
- Settings > Notifications opens "This phone" with a plain on/off, uses a switch for every kind, explains
  Synced once at the top, and no longer points at a control that is not on the page.
- The sign-out dialog says that unsent messages and drafts on this phone are deleted.
- A report shows a fixed "Loading the report…" line until its page has loaded.

### Fixed

- A ringing alarm takes over the lock screen again: its screen is declared and full-screen alerts are
  requested.
- Swiping a notification or a session row slides the row back instead of leaving its swipe background over it.
- The Todos add bar no longer sits under the navigation bar.

## [0.2.0] - 2026-12-15

### Added

- The Todos app: the person's views and lists, the open todos of a list with their day, deadline and tags,
  ticking a todo done or open again (with Undo), a sheet with a todo's description and subtasks where the
  title can be renamed and a subtask added, and an add line that shows the words the server recognised
  before sending. What the person does is drawn at once and kept in a queue on the phone that sends it in
  order, also after a restart; a refusal takes it back with the server's sentence. A todo notification or
  a Todos link opens the todo.
- A shared header on every app's first screen, in one order: the app's plus, the Apps button (back to
  the list of apps), the Notifications bell with its unread count, then the app's own search, settings
  or menu. Sessions gains Settings in its bar, and its search moves beside the filters; the
  Notifications app has no bell of its own.
- The Reports tile on the start screen shows the number of unread reports, and Settings lists the
  Voices page.
- The Notifications app: agent replies, todo nudges and reports in one list, opened from a bell with
  the unread count on the start screen or from its own tile. A filter bar has an Unread toggle and one
  chip per kind with its unread count, remembered on the phone; a swipe marks a row read or unread, and
  marking what the filter shows as read offers Undo. While the app is open the server pushes nothing and
  a banner shows the arrival; tray notifications offer Reply and Mark read, and one read elsewhere is
  taken back.
- A web app link (`https://pai.frederikberg.com/...`) to a session, the notification centre, Reports, Todos,
  the alarm or the weather opens the app instead of the browser, once Android has verified the
  server's `assetlinks.json`; every other page of the web app stays in the browser.
- Settings pages: Notifications, drawn from the server's list of kinds (a switch per kind that turns it
  off everywhere, a tick per kind for this phone, a mail switch for the kinds that mail, and the
  section that turns push on and asks Android's permission), Appearance (theme and the order of the
  apps, shared with the other devices) and the Location page.
- Settings, Devices and sign-ins: the phones and browsers signed in as the person, with Sign out per
  device (asked first) and Sign out everywhere, and the watch keys (new key shown once with a Copy
  button, revoke). The Notifications page lists the person's other phones and browsers; each opens to
  pause it for 30 minutes, 1 or 3 hours or until 07:00, resume it, see its sleep window and tick the
  kinds that reach it.
- The Usage app, the plan's windows against a steady pace with a guest's share of the week, and the
  usage badge in the session header and on the new-session screen.
- Notifications reach the phone with the app closed: through Google's push service and a push relay
  on phones with Google Play services, through a UnifiedPush helper app otherwise. Each notification
  kind is its own channel in the system settings, a tap opens what the notification is about, and an
  alarm push rings over the lock screen. A section for the Notifications settings page turns them on
  or off for this phone and sends a test.
- The API contract models follow the server's notification kinds (todo and report rows, per-kind unread
  counts, per-device mutes), the Android device kind and the `android` source of alarms and location
  reports, which this app now sends.
- An open item that is not part of a report can be moved to another session or to the next new
  session (Transfer on its card), with an Undo.
- The Alarm app: the armed alarms with arming by time or by duration, delete with undo, and a Stop
  button for a ring; being in the app stops a ring, as on the web and the iPhone. A ringing alarm has
  its own screen that opens over the lock screen from a full-screen notification, and the Alarm
  screen asks for the full-screen permission Android 14 and later requires.
- The Weather app: the next hour and the next twelve hours of rain, the sky, temperature, UV index,
  four days and the radar picture, for the position this phone shares. Only a rough position is sent
  and only the latest one is kept.
- The Location page: which of the person's devices reports their position, and the position kept.
- Replies can be read aloud. A Listen chip under every reply starts it; a bar above the composer shows
  the reply in hand with play, pause and 10 second skips, and opens a full player with a scrubber,
  previous and next reply, autoplay for new replies, speed, and the session's replies with the heard ones
  ticked. Playback goes on with the screen off or the app in the background, and the notification, the
  lock screen and a headset's buttons drive it. With autoplay on, new replies of the open session are
  read aloud with the app out of sight: the app stays awake between replies, with a notification that
  stops the wait. A session with playback on tells the agent to write for the ear, and the plus menu
  beside the composer turns playback on and off.
- A Voices page (settings page "voices") picks the voice and the speed replies are read in, with a Try
  button that plays a sample of the voice.
- Dictation into the composer: the microphone beside the field starts a take whose words appear as they
  are spoken, marked as dictated; a mute button takes Send's place while recording. Recording goes on
  with the screen off or the app in the background, with a notification that stops it, and a reply being
  read aloud pauses. Quiet stretches are withheld, and a stretch the connection missed is transcribed
  from the phone's own copy of the recording.

### Changed

- Picks the server has not taken yet survive the app being killed and are sent again at the next
  start; a sign-out the person chooses removes them like the other unsent work.
- Add to message reads what the message holds from the draft itself, so a line stays known across a
  restart and a line deleted by hand counts as not added. A pick changed after its line was written
  is rewritten where the line stands (Update message).
- Nothing is written to a draft before the first draft listing has answered, and lines added before
  it go on top of the text another device wrote.
- An error the server explains in an object (`{"code", "message"}`) now shows its message instead of the
  bare status line.
- A sign-out the server ends (a credential that lapsed, a device taken off the list) keeps unsent
  messages and unsaved drafts and says on the sign-in screen how many are waiting; signing in again
  with the same account sends them. Signing out yourself, or signing in as a different account,
  removes them.

### Added

- The Reports list: the namespace's reports under Inbox, Unread and Archive, a type filter and search, read and
  unread, archive, mark all read, transfer to a session, the new-session slot or nobody, and delete. It reads again
  when the server signals a change, and going back from a report returns to the same row at the same offset.
- A report opens as its own page. Its page is drawn in a web view that has none of the app's powers (no storage,
  no network but the font hosts, a link leaves only when tapped and confirmed) and talks to the app through the
  report page protocol: a tap on an option of a decision or suggestion is stored on the item and kept until the
  server has it, and Add to message writes the picks as lines into the owner's draft. Under the page sits the
  owner's bar: the session's name, Add to message, Transfer or Assign, and the session's composer (the New Session
  composer while the report waits for the next session; Resume while the session is closed). Swiping left and right
  moves to the report above or below in the list it was opened from; the round Archive button moves on to the next
  one with an Undo; the menu marks read or unread and deletes. A link to a report in a reply opens it in the app.

## [0.1.1] - 2026-12-11

### Fixed

- A first message the server refuses goes back into the new-session draft with the reason, instead of
  holding every later new session behind it.
- A reply's decision place reads the session's open items again after a failed read, instead of
  staying an empty gap until the next reconnect.
- The transcript lets go of the end on any scroll the reader makes, a screen reader's scroll action,
  the keyboard and the mouse wheel included, so arriving rows no longer carry them back down.
- Pulling a message back after the server accepted it no longer leaves a pending bubble beside its
  text in the composer.
- "Add to message" no longer reads as done for an item that has no draft to write into.
- Disk stores for what must survive and for what may be emptied no longer share one instance when
  an area asks for both.
- Feedback text typed in a session is removed at sign-out.
- A draft restored at start is no longer blanked by a composer that opened empty a moment earlier.

## [0.1.0] - 2026-12-11

First release.

### Added

- Signing in through the identity provider in a Chrome Custom Tab, with a token set sealed under a key
  in the Keystore, renewal on refusal, a per-device name on every request, and sign-out that ends the
  phone's sign-in on the server and at the provider.
- The models of the guest-reachable API, checked against a vendored copy of the server's TypeScript
  types, a client for every route the app uses, and the account-wide and per-session event streams
  over server-sent events.
- A start screen of the apps the signed-in person may open, in their order, with settings in its top
  bar; apps whose screens are not built yet say so. Settings has the
  theme, the account and sign-out. `pai://` links open their place in the app, and the launcher offers
  a shortcut for a new session.
- The session list: live rows with a state dot, the order held while the list is touched or scrolled
  away from its top, paging, a cached first page for a cold start, Manual / Scheduled / Both views and
  "hide closed". Pin and unpin by swipe (with Undo), close by swipe after a confirmation, and a
  long-press menu to rename, pin, close, compact and close, delete and resume a session.
- Searching sessions by meaning or by text, with a "less likely" tier, a time window (named or two
  days) and ids matched against what is loaded.
- The open session: its transcript with the person's messages, replies in markdown, tool calls and
  results, thinking, hooks, recorded edits and compaction; pictures and file chips from a reply's
  `pai-file:` lines and a message's attachments, with a viewer that steps through the pictures and
  hands other files to the app that opens them.
- The transcript follows new messages only while the reader is at its end, counts what arrives
  otherwise, keeps the reader's place across leaving and returning and across devices, and opens a
  notification or link at the message it names. It draws the server's pending sends beside the
  phone's own without doubling a send.
- Above the transcript: the session's state, model, tokens, what it has running, a no-memory pill and
  the working folder; the prompt it waits on with its answers, a message that failed to arrive and a
  conversation that moved to another machine. The delivery-failure and terminal-only banners carry an
  Open terminal button.
- Search inside a session by text or kind of message, clone or reset a session from one of its
  messages, send feedback about a session, and export its transcript.
- The composer: text kept as a server draft on every device, sending through an outbox that survives
  the app being closed or killed, undo send, send now, move to background and interrupt, and a resume
  bar on a session that is not running.
- Photos, files, camera pictures and pasted images go onto the draft as soon as they are picked; a
  failed upload travels with the message instead and can be retried.
- The composer marks the skills a prompt runs or mentions, offers a fix for a near miss and completes
  a skill name, and marks Claude Code keywords and `/compact`.
- A new session screen with the kind, model and effort, a folder browser with favourites, the
  no-memory switch and a warning when the machine's Claude sign-in is not usable. Sharing text and
  files from another app puts them on a session's draft, or a new session's.
- Open items: decision and suggestion cards inside a reply, a pin of a session's open items above its
  transcript, and an Open items list grouped by report, session and the next new session. A pick is
  stored on the server, shown at once, and sent again until it lands; Add to message writes the picks
  as answer lines into the session's draft.
- A session's subagents as a list, and a bar under a subagent's transcript to message or stop it.
- A session's terminal: the live pane in colour with scrollback paging, a key bar (arrows, Esc, Ctrl,
  new line) and a field whose text is sent only when asked and kept if the server refuses it. The
  session menu opens it.
