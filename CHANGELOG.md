# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/),
and this project adheres to [Semantic Versioning](https://semver.org/).

## [Unreleased]

### Added

- An open session hosts what other screens draw: decision blocks in a reply show as their card, the
  session's open items sit in a pin above the transcript, a subagent's session has its message bar in
  place of the composer, and the new-session screen shows the open items its next session takes over.
  The session menu opens the terminal and, while the session has started subagents, their list; the
  delivery-failure and terminal-only banners carry an Open terminal button.
- A session's terminal: the live pane in colour with scrollback paging, a key bar (arrows, Esc, Ctrl,
  new line) and a field whose text is sent only when asked and kept if the server refuses it.
- Signing in through the identity provider in a Chrome Custom Tab, with a token set sealed under a key
  in the Keystore, renewal on refusal, a per-device name on every request, and sign-out that ends the
  phone's sign-in on the server and at the provider.
- The models of the guest-reachable API, checked against a vendored copy of the server's TypeScript types.
- A client for every route a guest may call that the app uses, and the account-wide and per-session
  event streams over server-sent events.
- A start screen of the apps the signed-in person may open, in their order, with the notification
  centre and settings in its top bar; apps whose screens are not built yet say so.
- Settings with the theme and sign-out.
- The session list: live rows with a state dot, the order held while the list is touched or scrolled
  away from its top, paging, a cached first page for a cold start, Manual / Scheduled / Both views and
  "hide closed". Pin and unpin by swipe (with Undo), close by swipe after a confirmation, and a long-press
  menu to rename, pin, close, compact and close, delete and resume a session.
- Searching sessions by meaning or by text, with a "less likely" tier, a time window (named or two days)
  and ids matched against what is loaded.
- `pai://` links open their place in the app; home-screen shortcuts for a new session and the
  notifications.
- Open items: decision and suggestion cards inside a reply, a pin of a session's open items above its
  transcript, and an Open items list grouped by report, session and the next new session. A pick is
  stored on the server, shown at once, and sent again until it lands; Add to message writes the picks as
  answer lines into the session's draft.
- A session's subagents as a list, and a bar under a subagent's transcript to message or stop it.
- The app's contract follows the server's settings registry and push devices; the settings and push
  channel routes the server no longer has are gone from the client.
- The composer: text kept as a server draft on every device, sending through an outbox that survives
  the app being closed or killed, undo send, send now, move to background and interrupt, and a resume
  bar on a session that is not running.
- Photos, files, camera pictures and pasted images go onto the draft as soon as they are picked; a
  failed upload travels with the message instead and can be retried.
- The composer marks the skills a prompt runs or mentions, offers a fix for a near miss and completes
  a skill name, and marks Claude Code keywords and `/compact`.
- A new session screen with the kind, model and effort, a folder browser with favourites, the
  no-memory switch and a warning when the machine's Claude sign-in is not usable.
- Sharing text and files from another app puts them on a session's draft, or a new session's.
- The open session: its transcript with the person's messages, replies in markdown, tool calls and
  results, thinking, hooks, recorded edits and compaction; pictures and file chips from a reply's
  `pai-file:` lines and a message's attachments, with a viewer that steps through the pictures and
  hands other files to the app that opens them.
- The transcript follows new messages only while the reader is at its end, counts what arrives
  otherwise, keeps the reader's place across leaving and returning and across devices, and opens a
  notification or link at the message it names.
- Above the transcript: the session's state, model, tokens, what it has running, a no-memory pill and
  the working folder; the prompt it waits on with its answers, a message that failed to arrive and a
  conversation that moved to another machine.
- Search inside a session by text or kind of message, clone or reset a session from one of its
  messages, send feedback about a session, and export its transcript.

### Fixed

- The transcript draws the server's pending sends beside the phone's own without doubling a send the
  server lists or the transcript already holds.
- The share screen uses the app theme instead of a translucent one.
- Unconfirmed drafts are read back through the store's own IO dispatcher at start-up.
