# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/),
and this project adheres to [Semantic Versioning](https://semver.org/).

## [Unreleased]

### Added

- Signing in through the identity provider in a Chrome Custom Tab, with a token set sealed under a key
  in the Keystore, renewal on refusal, a per-device name on every request, and sign-out that ends the
  phone's sign-in on the server and at the provider.
- The models of the guest-reachable API, checked against a vendored copy of the server's TypeScript types.
- A client for every route a guest may call that the app uses, and the account-wide and per-session
  event streams over server-sent events.
- A start screen of the apps the signed-in person may open, in their order, with the notification
  centre and settings in its top bar; apps whose screens are not built yet say so.
- Settings with the theme and sign-out.
- `pai://` links open their place in the app; home-screen shortcuts for a new session and the
  notifications.
- The app's contract follows the server's settings registry and push devices; the settings and push
  channel routes the server no longer has are gone from the client.
