# Development

## Setup

- JDK 21.
- The Android SDK with platform 37 and its build-tools; `ANDROID_HOME` points at it, or
  `local.properties` (gitignored) carries `sdk.dir=<path>`. Gradle installs a missing platform
  once the licences are accepted.
- Nothing else: the Gradle wrapper pins Gradle, and every dependency resolves from Google's Maven
  repository and Maven Central.

## Modules

| Module | Kind | Holds |
|---|---|---|
| `:contract` | JVM | The `@Serializable` models of the server's API and the one JSON configuration (`ContractJson`). No behaviour. |
| `:kit` | JVM | Everything the screens need that is not Android: networking, sign-in, the event streams, stores, and the fixture interceptor that serves canned JSON. |
| `:app` | Android | Compose screens, `AppGraph` (the constructor wiring), the activities, the theme, and the debug source set. |

The split keeps logic where a plain JUnit test reaches it in seconds. A view is thin enough when no
bug in it could be caught by a unit test; the two things that need Android itself (token storage,
the browser leg of sign-in) are interfaces in `:kit` with the real implementation in `:app`.

## Authentication

The server sits behind a login proxy, so a refused request means one of three things, and
`ApiError` tells them apart: a `401` or a bare non-JSON `403` (the proxy rejecting the token) is a
rejected credential; a `403` with a JSON `detail` is the app refusing that one request and leaves the
person signed in; a `401` with the `detail` `device_revoked` (or `device_unrecognised`) means the
server removed this phone from its list of devices, which ends the session without a renewal first
since a new token would belong to the same phone. Every request carries `X-Device-Name`
(`DeviceName` sanitises it to at most 64 characters; `DeviceNames` in `:app` picks it).

- The provider, client id, redirect and scopes are compiled in (`PaiEnvironment`); nothing about the
  sign-in is fetched from the server.
- A signed-in session is an `AuthMode.Oidc` token set. Nothing is renewed ahead of time except a
  token whose provider stated a lifetime; the normal trigger is a refusal. `TokenRefresher` renews
  single-flight (the provider rotates refresh tokens, so two simultaneous renewals would leave one
  caller holding a retired token) and stores the new set before using it. A rejected refresh token
  ends the session; an unreachable provider does not.
- `ApiClient` renews and resends a refused request once; `SseClient` does the same for a stream.
- Two things need Android and are interfaces in `:kit`: `TokenStore` (where the credential survives a
  restart) and `Connectivity` (the device's network path).

## Signing in and the session

`SessionController` (in `:kit`) owns whether the app has a credential and what is built on it: one
`ApiClient`, the event streams (`StreamConnections`) and one `MeStore` per sign-in, closed and
replaced on the next. It is the only place that decides between the signed-out and signed-in screens.

- **Browser sign-in.** The app discovers the provider's endpoints and opens the authorization address
  in a Chrome Custom Tab. The provider redirects to `pai://oauth/callback`, which `RedirectActivity`
  hands to the controller. The controller checks scheme, host and path against the redirect it asked
  for, then `SignInFlow` checks `state` before the code is exchanged. A sign-in the process did not
  survive (killed during the browser leg) reports that it did not complete.
- **Where the credential lives.** `SealedFileTokenStore` writes it to `files/auth.bin`, sealed with
  AES-GCM under a key held in the AndroidKeyStore (`AndroidKeystoreKey`). A file that cannot be
  opened (altered, or its key gone) reads as signed out.
- **Ending the session.** A credential the server refuses for good clears the stored credential and
  shows the sign-in screen with a notice. Signing out does the same without one and then, best effort
  and bounded, with the credential still in memory: ends the phone's own sign-in with
  `POST /api/sign-ins/current/sign-out` (which also drops its push tokens) and asks the provider to
  revoke the sign-in (the `revocation_endpoint` of its discovery document) so the stored refresh token
  stops working. Offline, the phone still signs out at once.
- **What a sign-out leaves.** Copies of server data go at every sign-out. Unsent messages, unsaved
  draft text and typed feedback stay when the server ended the session and the sign-in screen says
  how many are waiting; they go when the person signs out. After a refusal they are sent only for the
  account they belong to: a hash of the account's identity is recorded once the server has said who is
  signed in, and a sign-in as anyone else (or one whose identity cannot be read) removes them first
  (`KeptWork`).

The Robolectric tests cover the screens and the redirect plumbing; the real Keystore and the Custom
Tab need a device or emulator.

## Capabilities

`GET /api/me` says whether the caller is the owner or a guest of one or more namespaces. `MeStore`
turns that into `Capabilities`; until the answer arrives, and for a role the app does not know,
nothing owner-only is offered. The server refuses an owner's routes to a guest regardless.

## Models, Mistral and hidden sessions

`GET /api/session-models` is read through `ModelCatalogStore`. Its `groups` divide the model pickers
(`ModelPicker.sections`, one section per group in the server's order; a model whose engine no group names
follows in a list of its own, and a server that sends no groups gets one list). `mistral_offer` says whether
the Mistral plan's models can be started or switched to now: while it says no, the group stays with the reason
and its rows are drawn but cannot be chosen. A model's `payer_label`, `payer_tag`, `preview` and `preview_note`
are shown as the server words them. `start` is the person's own start model as the server judges it; the
New sessions settings page (listed only where the server declares `start_model`) writes `start_model` and
`start_thinking` in one request.

A guest's `GET /api/usage` carries `guest_mistral` (the guests' common Mistral share, its plan alert,
`available` and `until`), never the owner's `mistral`. A send, create or switch refused with the 409
`guest_mistral_used_up` keeps the text in the message box; a Mistral chat shows the used-up banner while the
offer says so, and Switch to Claude changes the chat's model to the start model, else the server's default.

A session is hidden by `PATCH /api/session/{id}` with `hidden`; its `hidden_at` keeps it out of the list unless
Show hidden is on (kept per phone) or a search is open. Hiding unpins it.

## Event streams

Two streams exist, both over `SseClient` (reconnect with backoff and jitter, `Last-Event-ID` resume,
a watchdog for a stream silent for three pings, renewal on refusal):

- `GET /api/notifications/stream` is account-wide: `sessions` (the session list changed; run the
  incremental sync), `notification`, `read`, and signals only the owner uses. It carries no history.
- `GET /api/session/{id}/stream` is one transcript: `init` pages of history, `batch`, `status`,
  `processing`, `draft`, `arc`. A connection without a resume point replays the whole history, newest
  page first; `StreamConnections.openSession` takes the entry id to resume from instead.

`SessionEvent` and `NotificationEvent` decode a record; an unknown event name or a body that does not
decode is kept as a value rather than dropped or thrown. A 404 or 410 on a stream is reported once
as `StreamGone` and the stream stays closed. The app going to the background pauses every open
stream and the foreground resumes them (`StreamConnections.pause`, `resume`).

## Notifications

Notifications reach the phone one of two ways, decided once at start by `PushBackendChoice`: through
Google's push service when the build carries a Firebase configuration and Google Play services answer,
through a UnifiedPush helper app (distributor) otherwise. Both are a `PushControl` (`:kit`, `push/`),
so the settings section does not know which one it has. Either way the server keeps one subscription
row per phone, of platform `android`, tied to the sign-in that made it: signing out, or the sign-in
being revoked, deletes it on the server.

- **Google's path** (`NativePushController`): the phone asks the server where the relay is
  (`GET /api/push/relay`, which names the relay's address and the app name), takes its push token there
  (`PushRelayClient`, `POST /v1/register`, platform `fcm`) and gets a sealed, expiring ticket. The
  ticket and a 32-byte content key generated on the phone go to `POST /api/push/native` under an
  installation id generated here. The server seals each push with the key and posts it to the relay;
  the relay forwards it as a data-only message, so the app always builds the notification itself.
  `PushEnvelope` opens it (AES-256-GCM, `pai-push-v1:` plus the installation id as authenticated
  data); `PushEnvelopeTest` opens a blob the server's own code sealed. The record holding the key
  (`NativePushRecord`) lives in a file sealed under the AndroidKeyStore, like the sign-in.
- The phone registers by itself once notifications are allowed, unless the person turned them off on
  this phone; it registers again when Google issues a new token (`PaiFcmService.onNewToken`), when the
  ticket has less than 30 days left, and when the server no longer lists it. The same check runs at
  every start of the app and once a day while the phone is online (`RelayRenewalWorker`, WorkManager), so
  a rarely opened app still renews in time. A `background` push
  carries nothing and means an alarm stopped: the app reads the alarms and takes the ring down when
  none rings. Google's service starts only when the app first asks for a token
  (`firebase_messaging_auto_init_enabled` is off in the manifest).
- **The helper-app path** (`PushController`): turning notifications on asks the server for its VAPID
  key and the helper app for an endpoint, which goes to `POST /api/push/subscriptions` with platform
  `android`; the server then sends it Web Push as to a browser. Choosing among several helper apps is a
  system dialog, so this path registers only from the settings section, and re-asserts an existing
  registration on every start. A phone that moves to Google's path drops its helper-app subscription.
- **What a push does** is decided in `:kit` by `PushReceipt.of`, the same for both paths: a payload of
  the `alarm` kind rings (`AlarmRinging`), `alarm_stopped` takes the ring down, everything else is a
  notification whose tap opens the payload's `url` through `DeepLink`. Each notification kind the
  server serves (`GET /api/settings` → `notification_kinds`) is an Android channel of its own, named by
  the server's label (`PushNotifier.syncChannels`), so the system's settings can tune each kind; a
  channel of a kind no longer served is removed. Which kinds reach this phone at all is the server's
  rule: the person's switches and this device's ticks (`PushControl.device`, `setMuted`).
- **Settings** (`:kit` `settings`, `:app` `settings`): `SettingsStore` holds the registry answer
  (`GET /api/settings`: schema, the person's values, `notification_kinds`) and writes one key at a time
  with `PATCH /api/settings/person`, shown at once and put back when refused. `NotificationRows` joins
  the served kinds with the person's switches and this phone's ticks, so every notification row is
  drawn from the list and a kind the server adds needs no change here. The pages are
  `SettingsPage` entries opened as `Route.SettingsPage(id)`. `PushDevicesStore` reads the person's
  push devices (`GET /api/push/devices`) and writes another device's pause and ticks through
  `PATCH /api/push/devices/{id}` (`muted_channels` whole, `paused_until` as an instant with its
  offset, an explicit null to resume), shown at once and put back when refused. `SignInsStore` lists
  and revokes the person's own sign-ins; this phone's own has no sign-out there, and Sign out everywhere
  ends it too, so the next request is answered `device_revoked` and the app returns to its sign-in
  screen. `WatchKeysStore` holds a new key's plain text only until it is acknowledged; the server
  serves it once. Watch keys are offered to a person who has the Alarm app.
- **Sleep mode** (`SleepStore` in `:kit` `settings`): a daily window and a PIN kept on the phone. While it
  is on, the apps about the sessions are filtered out of Home, the navigation bar and the Apps sheet
  (`arrangedApps`), and `nav/SleepGate.kt` leads any session screen back Home; a new route about
  sessions is added to its list. The window goes to this phone's own push device row
  (`sleep`, `sleep_skip_until`), so the server holds pushes back; a refusal takes the change back and
  is shown, a server out of reach is told on the next reconnect.

### The Notifications app and the tray

- **The list** (`NotificationsStore`, `:kit` `notifications/`) holds the rows under the person's filter:
  one kind chip at a time (drawn from the served kinds that have `in_feed`, so a guest's chips follow
  what the server serves them), an Unread toggle, and for the owner a Sessions-only choice between
  scheduled runs and the rest. The filter is kept in the app's `notifications` preferences file, per
  phone; a remembered kind the person is not served reads as All without being forgotten. The list
  request always sends `accept_kinds` (the server serves todo and report rows to a client that asks)
  and `channel`, `scheduled` and `unread` as chosen.
- **Counts** come from the server on every answer and every stream event (`unread`, `unread_by_channel`),
  so the bell, the chips and the hint line ("N more unread in other kinds") agree. While the screen is
  open a live arrival that matches the filter goes to the top and a `read` event re-reads the loaded
  rows' read state (one request, up to 200 rows) without removing any.
- **Mark these read** sends the filter's channel and scheduled choice with `all: true`; the answer's ids
  are what Undo sends to `POST /api/notifications/unread`. A row's own mark is a swipe, the long-press
  menu or an accessibility action, each the reverse of the other.
- **A row's tap** is decided by `NotificationTarget`: a session row opens its session at the anchor, a
  todo or report row opens its `url` through `DeepLink`, and a row with nowhere to go (an alert, a
  deleted todo or report) opens its body in place.
- **Presence**: `PresenceReporter` posts `/api/presence` for this install every 30 s while the app is in
  front and once when it leaves, so the server pushes nothing to any of the person's devices meanwhile,
  nor for `return_window_s` after it left (the server holds the push that long); `ArrivalBanners` shows
  the arrival in the app instead, and again once when the app returns to the front within that window of
  an arrival it received in the background while something is still unread. Both start from `ArrivalBannerOverlay`, which
  is mounted once above the navigation.
- **Tray actions**: a push for a feed row carries Mark read, and Reply when the row has a session
  (`PushNotifier`, handled by `TrayActionReceiver` through `TrayActions`). A reply keeps one message id
  across its retries; one that cannot be sent stays in the notification with its text. The tray's
  notifications are tagged `pai-<notification id>`; when the app comes to the front and on each `read`
  event, those whose row is read are taken back (`TrayReconciliation`), and a row whose state cannot
  be read stays.
- The bell is `NotificationsBell`, a stateless composable a header places; the start screen places it.
- Every app's first screen puts its top-bar buttons through `AppHeaderActions` (`ui/AppHeader.kt`): the
  app's `before` buttons, the Apps button, the bell, then its `after` buttons. The unread count and the
  two destinations come from `LocalAppHeader`, provided once by `AppNavigation`; a screen drawn without
  it (a test of one screen) shows only its own buttons. The Notifications app passes `withBell = false`.
  Sub-screens (a session, a report, a settings page) keep their own bars.

The Firebase project configuration is not in the repository. A build that has `app/google-services.json`
applies the Google services plugin and uses Google's push service where it can; one without compiles
and runs with the helper-app path only, which is what contributors and pull-request checks build. The
release workflow writes the file from the `GOOGLE_SERVICES_JSON` secret (`tooling/google_services.sh`
refuses one that does not name this app).

## Todos

The Todos app (`:kit` `todos/`, `:app` `todos/`) talks to `/api/todos/*`, a family of its own: every write is
one `POST /todos/apply` with a list of ops under a change id the server remembers, and a refusal is
`{error, message}` rather than `{detail}` (`ApiError` reads both, so a refused request is never taken for a
rejected credential).

- **Models** are in `:contract` (`Todos.kt`) and follow the server's OpenAPI document, which is not part of
  the vendored TypeScript snapshot; only the fields the app reads are modelled. Ops are the server's own
  JSON objects, built where they are made and stored as they are.
- **`TodosStore`** holds the person's lists, views and tags (`GET /todos/me`), the pages they open, the desk
  (`GET /todos/today`) and the todo sheets (`GET /todos/todos/<ref>` with its subtasks). A page is named by its key:
  `l/<list id>` runs `list:<id>` as a query, `v/<view id>` runs the saved view, `q/<query>` runs any query (a tag's page
  is `q/tag:<name>`). `loadMore` reads the rows after the first 500; `arrange` groups and sorts a list on this phone.
- **One way to write.** `submit(ops, summary)` queues ops as one change and answers its id, which `undo(id)` takes back.
  The change is laid over everything the store holds at once: `TodosState.drawn` keeps it until a read that began after
  the server took it, and `TodosState.latest(todo)` is a todo with it applied. A screen reads rows through `TodoRows`
  (`sections`, `rowOf`) and the desk through `DeskRows.of`, never the raw answers. A refusal takes the drawing back and
  sets `notice`. Further writes are extension functions beside the store (`TodoDesk.kt`, `TodoBulk.kt`,
  `TodoAdding.kt`); the ops are built in `TodoOps`, whose `Todo.with(op)` says what each does to a row.
- **The tick grace.** `pressTick` is what every ring calls: for `TICK_GRACE_MS` after the last tick the ticked rows stay
  drawn done in place (`ticked`), and a page, desk or sheet read meanwhile only refreshes the rows it already shows; its
  full answer is shown when the grace ends, or at once when the page is left (`endTickGrace`).
- **The queue** of changes is kept per server in the files store (`todos-outbox`), sent in order, resent with the same
  change id after a failure and cleared of a change the server refuses.
- **Adding** (`NewTodo`, `todos/add/`) lays what was chosen over what the server read in the line (`POST /todos/parse`)
  over the defaults of the page it is added on (`AddPlace`), and the chips are read off the resulting op. A line the
  server has not read goes out as typed. Dictated words go through `POST /todos/compose`, which may make several todos,
  sent as one change. The line is kept on the phone until it is added.
- **One todo** (`todos/sheet/`, its route `TodoSheetRoute.kt`) is drawn from `TodoSheetUi`. Its writes are in `TodoEdits.kt`,
  `TodoReminders.kt` and `TodoRepeats.kt`; each is one change that is said with an Undo. A reminder's moment is computed on
  the phone from what it was set as, so it moves with the day before the server answers. The sheets that choose a value
  (`todos/pick/`) hold no store and serve adding and changing several as well.
- **History** (`TodoHistory`, `TodoHistoryLines`, `sheet/TodoHistorySheet.kt`) reads `GET /todos/changes` while its
  sheet is open and keeps nothing on the phone. `TodoHistoryLines` turns a change's events into typed lines the app puts
  into words. Undo is the store's `undo`; the change that made the todo has none, its menu deletes it.
- **A description** is saved with the hash of the text it was written over (`saveBody`). While a save waits in the queue
  a newer text takes its place; one the server refuses because the text changed elsewhere waits in `TodosState.unsaved`,
  on disk, until the person keeps theirs or takes the other. The server's answer to a change carries no description,
  so the one that was read stays until the next read.
- **Files** go up first and are then named by an op (`TodoUploads`); one that did not get through stays in the list for
  another try while the app runs.
- **The page** (`todos/page/`) is stateless and drawn from `TodosPageUi`; `TodosRoute` fills it and hosts what opens over
  it. `TodoRowItem` is the one row, `TodoStyle.kt` the colours, symbols and words of days, `TodoActions` ticking and the
  message with Undo, `todos/pick/` the sheets that choose a day, a reminder, tags or a list.
- **Finding** is `TodoBrowseStore`: the days ahead, the logbook, search, the counts of the views and the people a list
  can be shared with. It writes nothing but what was opened from search. Its answers are laid out with the person's
  changes by `TodoDays` (late first, near days alone, then weeks and months) and read again when `TodosMe.seq` moves;
  until then `TodosState.newer` holds the server's copy of every todo changed lately, so no row steps back. Late todos
  are a query of their own, because `/todos/upcoming` answers them only day by day.
- **Arranging** (`TodoArrange.kt`, `todos/settings/`) changes lists, their people, tags, views and settings with the same
  `submit`. `TodosState.mine` is `/me` with those changes in it, and what every settings page and Go to draw. A form that
  shows its own refusal waits with `settle(changeId)`. A view is put together from a list, tags and days (`ViewFilter`)
  as long as its query says nothing else, and written in the query language otherwise.
- **The server's limits on lists:** only an owner changes a list or its people, so nobody but an owner can leave one, and
  only while another owner stays; an archived list comes back only through Undo.
- **The feed** (`GET /todos/events?wait=25`) runs while a Todos screen is in front and reads the open page, the desk and
  the open todo again when something was written, whoever wrote it.
- A todo is opened by `Route.Todos(todo = <number>)` or `Route.TodosPage(key, todo)`; its sheet shows over the page.
- **Encrypted todos** carry `sealed_title` (and on the sheet `sealed_body`) while the server's `title` is the
  placeholder `Encrypted todo`. `TodosStore` opens every envelope it is shown with the person's key into
  `opened`, held in memory only, so the cached pages and the queue keep envelopes and never the words.
  Renaming an encrypted todo sends `sealed_title`; the menu of the sheet sends `todo.encrypt` or
  `todo.decrypt`; an encrypted add sends the placeholder with `sealed_title` and skips `POST /todos/parse`.
  A change summary never names an encrypted title. Only a todo in a personal list the person writes is
  offered the switch; the server refuses the rest (422 `encrypted`).
- **A timed todo's length** (`when.minutes`, 1..1440) is drawn after its time as an end time (`17:00–18:30`) in every row
  and on the sheet, and chosen in the When sheet.
- **The Calendar section** (`:kit` `CalendarStore`, `:app` `todos/calendar/`) connects the person's CalDAV calendar
  to Todos through `/api/todos/calendar/*`, reached from Todos settings (`Route.TodosCalendar`). `CalendarStore` holds the accounts and links (`GET /todos/calendar`, read again every half
  minute while the app is in front), the connect flow (account, calendar, list and options, then the mandatory
  preview) and the confirmations that need the server's counts first (disconnect with "remove the events", Undo
  since a point). The password is write-only: the sign-in screen keeps it in memory only, `connectAccount`
  sends it and keeps nothing, and the request class prints no password; it is emptied only when the server refused
  it. The preview is read for the choice about events already in the calendar (`POST …/preview?existing=`), again
  whenever that choice changes, and with `pairs` for "Make a todo" so its id is the one the resolve accepts. A start
  refused as `preview_stale` reads the preview again for the same choice and stays on the preview step. A stopped
  link's buttons keep the todos first and name what applying would do; "Make a todo" is offered only where the
  server marks an event `importable`, and its result is read from the answer's own link. The list's tags for the
  tag filter come from `GET /todos/me`. `CalendarLink.stalled_since` (a link that should run and has finished no
  sync for hours) is drawn as an alert and the "Not syncing" state word; `CalendarInfo.todo_events` (optional,
  default 0) preselects the calendar an earlier connection left events in. A calendar notice's link
  `/apps/todos/settings/calendar` opens the section (`TodoPage.Calendar`).

## Encryption

The person's key and the envelope are the server's contract (`docs/architecture/e2e.md` in the backend
repository), implemented in `:kit` `e2e/` with the platform's own AES-GCM, ECDH P-256 and HMAC (HKDF is
written out). `E2EVectorsTest` runs the server's shared test vectors, a byte-identical copy in the kit's
test resources: every envelope opens, every fixed-nonce envelope is reproduced byte for byte, every
malformed one fails at its stage. A change to the vectors there is copied here in the same piece of work.

- **`E2EStore`** (one per sign-in) asks `GET /api/e2e/key` whether the account has a key, makes one
  (`PUT /api/e2e/key`), takes a typed key once the server's `kid` matches it, and removes it from the phone.
  Its `key` is what the Todos store opens and seals with; it is null until the server confirmed the key as
  the account's.
- **On the phone** the key lives in `SealedE2EVault`: one document of the sign-in's files store, sealed under
  the AndroidKeyStore key like the credential, so a chosen sign-out or a sign-in as someone else removes it
  with the rest. A key made here is written before it is uploaded, so an upload whose answer was lost is
  finished with the same key and its text is still shown once.
- **Settings > Encryption** (`app/e2e/`) shows the key once at creation behind "I saved the key", takes a
  pasted key (a password field, so a password manager offers it), shows it again on request, and copies it
  marked sensitive.

## Checks

```bash
./gradlew ktlintCheck                      # style; ktlintFormat fixes what it can
./gradlew :contract:test :kit:test         # JVM tests, seconds
./gradlew :app:recordRoborazziDebug        # every :app unit test, and writes the screenshots
./gradlew :app:lintDebug :app:assembleDebug
tooling/test-release-scripts.sh            # the release scripts against broken input
```

Pull requests run all of these (`.github/workflows/ci.yml`) behind one aggregate check, `CI ok`.

`:app` unit tests run on the JVM under Robolectric with native graphics. The screenshot tests
write their PNGs under `app/build/outputs/roborazzi/`, but only from the record task;
`testDebugUnitTest` alone passes without writing them. Screenshots are recorded for a reader to
look at, not compared against a baseline. `tooling/screenshots.sh` re-records them and copies them
to `docs/images/`.

## The look

`ui/theme` holds the colours (`PaiColors.current`), type (`PaiType`) and radii (`PaiShapes`), `ui/kit` the parts every
screen is made of. A screen is a `PaiScaffold` with a `FirstScreenBar` or a `PushedBar`; it touches no window inset
and no keyboard height itself. `LookGuardTest` refuses outlined boxes, stock chips and icons, endless animations,
wallpaper colours and keyboard room outside those parts.

- Words are divided by English rules, the app's own language. A style for what a person or PAI wrote is `PaiType.row.written`
  (any style has the form), which divides by German rules; fields and message text do it by themselves.
- `tooling/add-icon.sh <name> [fill]` adds a Material Symbols icon as `ic_<name>.xml`.
- A kind of session, an app, a state or an action is drawn and named from `ui/kit/Signs.kt`; a new one is a line in
  the server's `shared/signs.json` first. `SignsTest` holds the table to the vendored copy.
- `recordScreen(name) { … }` in a test with `createEmptyComposeRule()` records a screen in light, in dark and with
  large text on a narrow phone, sheets and menus included.
- `adb shell am start -n com.frederikberg.pai/.debug.PartsActivity` shows the parts in motion on a device (debug
  builds).

## Fixture mode

A debug build started with the launch flag serves sample data from `:kit` instead of reaching a server:
a week in the life of an invented guest, dated relative to today. `Fixtures.interceptor` answers from a
`FixtureWorld`, which remembers what a run writes (todos and undo, messages, read marks, alarms, picks,
settings) until the app process ends. Each area keeps its data and its routes in `<Area>World`; its
`<Area>Fixtures` object holds the same reads at one pinned instant, which unit and screenshot tests decode.
Todos also answers the routes only the iPhone calls (today, upcoming, logbook, search, compose, files).
Fixture mode opens no event stream, so every screen draws completely from what REST answers; the
`working` state below is the exception.

```bash
adb shell am start -n com.frederikberg.pai/.MainActivity --ez fixture_mode true
```

`--es fixture_state <name>` starts the data in another state: `empty`, `offline`, `phone_network` (offline
while the phone is, so losing and finding the network can be tried), `error` (the server answers 500), `ringing` (an alarm that keeps ringing), `over_limit` (usage and guest credit spent) or `working` (a turn runs in the trip conversation and its
steps arrive one after another, `-d pai://session/00000000-0000-4000-8000-0000000000a1`).
The state holds until the process ends, so stop the app (`adb shell am force-stop com.frederikberg.pai`)
before starting it in another. Single sessions are reached by link, `-d pai://session/<id>` with an id
from `SessionsFixtures`: working, waiting on a question, needing attention, starting, closed, a subagent
and an ultra-fast chat.

A `pai://` link opens its place in the app, in fixture mode too (`-d pai://reports`); the forms read
are listed on `DeepLink.parse` in `:kit`.

The manifest claims `https://pai.frederikberg.com` links with `autoVerify` for the paths `DeepLink` opens;
Android verifies them against the server's `/.well-known/assetlinks.json`, which names the release
signing key's fingerprint. A debug build is signed with another key, so its links stay with the browser
until the domain is approved by hand in the app's "Open by default" settings.

The welcome guide never opens by itself in fixture mode; Settings, Help opens it.

Release builds ignore the flag. A fixture report's page is a small stand-in for the server's report kit: it
speaks the page protocol, shows what a page can reach (storage and network are blocked), and has a link out.

## Debug server

A debug build listens on `127.0.0.1:8765` for `/health`, `/state` and `/logs?level=WARN`.

```bash
adb forward tcp:8765 tcp:8765
curl localhost:8765/state
```

The server and its in-memory log live in `app/src/debug/` and are not part of a release build.
Debug builds also accept cleartext HTTP to `127.0.0.1` and `localhost`, so a development server
reached through `adb reverse` works without TLS.

## The API contract

The models in `:contract` mirror the TypeScript types the server's web client is written against. A
snapshot of the declarations they cover is vendored under
`contract/src/test/resources/api-contract/`: `types.ts` (comments dropped), `interfaces/<area>.txt`
(which declarations each area of the app keeps), `guest-routes.txt` (the routes a signed-in guest may
call, then one `PREFIX` line per path prefix the server opens to a guest whole), `signs.json` (the names, icons
and hues all clients share) and `SYNCED_AT` (the commit all of it was taken from).

Both checks are split by area of the app, so an area adds a model or a call in its own files only:

- `ContractTest` holds the serial names of every registered model equal to the fields of its
  interface, the known values of every wire enum equal to the literals of its union, and each area's
  `interfaces/<area>.txt` equal to what that area registers. An area registers its models in its own
  `<Area>Contract` object in `contract/src/test/`; a model no area registers is unchecked.
- `RoutesTest` holds every route the client names to the guest route table, method included, or to one
  of its prefixes. An area lists its calls in its own `<Area>Routes` object in `kit/src/test/`;
  `RecordingApi` there records what a call sends.

```bash
tooling/sync-contract.sh <backend-sha>
```

is the only writer of the snapshot and needs read access to the backend repository (a logged-in
`gh`, or `GH_TOKEN`). A new area is one line in each of `ContractTest`'s and `RoutesTest`'s lists. The Todos models are the
exception: the server declares that family in its OpenAPI document, so they are checked by decoding the
fixtures' answers (`TodosWireTest`) and their routes by `RoutesTest` like the others.

## Releasing

The version is `appVersionName` in `gradle.properties`; the app's `versionCode` is derived from it
(`major * 10000 + minor * 100 + patch`), so every upgrade is accepted by Android.

1. Move the `[Unreleased]` entries of `CHANGELOG.md` into a dated `[X.Y.Z]` section and set
   `appVersionName` to `X.Y.Z`. `tooling/check_release_versions.sh vX.Y.Z` verifies both.
2. Merge that through a pull request once `CI ok` is green.
3. Tag the merge commit, `git tag -a vX.Y.Z -m "Release vX.Y.Z" && git push origin vX.Y.Z`.

The tag runs `.github/workflows/release.yml`: it re-checks the versions, builds the release APK
signed with the keystore held in the repository's Actions secrets, verifies the signature and the
version inside the APK, and publishes a GitHub Release whose notes are the changelog section. A tag
containing `-` is marked as a pre-release.

The same tag then delivers the build to the channels whose credentials the repository holds; a channel
without its credential is skipped with a notice on the run, and the GitHub Release is published before
any of them:

| Channel | Needs | Delivers |
|---|---|---|
| GitHub Release | the keystore secrets | the signed APK, for Obtainium and direct installs |
| Firebase App Distribution | secrets `GOOGLE_SERVICES_JSON` (names the Firebase app; also what gives the build Google's push service) and `FIREBASE_SERVICE_ACCOUNT_JSON` (a service account with the *Firebase App Distribution Admin* role), optional variable `FIREBASE_TESTER_GROUPS` (group aliases, comma-separated) | the APK, with the release notes; the named groups are notified, and without the variable nobody is |
| Google Play internal testing | secret `PLAY_SERVICE_ACCOUNT_JSON` (a Play Developer API service account with release rights), optional variable `PLAY_RELEASE_STATUS` | the app bundle to the internal track |

The release keystore is the Play *upload* key. A release build needs `RELEASE_KEYSTORE_FILE` (a path)
and `RELEASE_KEYSTORE_PASSWORD` in the environment and fails without them rather than producing an
unsigned APK. The key alias is `release`. Debug builds sign with the SDK's debug key.

Updates install over an existing install only when the signature is the same and `versionCode` is
higher, so the keystore is never regenerated casually: a new key means uninstalling the app first.
