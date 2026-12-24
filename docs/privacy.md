# Privacy and data

Grapsee Phone is local-first. No account is required, and it has no analytics, ads, internet client, microphone permission, contacts permission or cloud calling server.

**Android role and features:** the user chooses the default phone app in the operating system's picker. Grapsee requests calling and notification permission only through explicit controls, and reads up to 200 recent call-log rows only when the default role and optional call-history permission are held. Restricted caller presentation is respected; the transient history stays in memory and no rows are changed, persisted or sent. Android Telecom provides call state and supported calling-line choices. Call notifications do not include the number or name; full-screen delivery depends on system settings and approval. Revocation disables the corresponding feature. No call is placed simply by opening a screen, importing a URI, selecting a role or granting a permission.

**Local contact detail and My Card:** names and metadata are user-entered and stored only in the app-local container. The app never reads the OS address book, device account or messages. Search examines only local entries/notes and the authorized call-log snapshot. A user-tapped share opens the OS chooser with name/selected contact numbers and email, not notes, history, birthdays or account preferences. Email and birthday actions open a system composer/draft; the user decides whether to send or save.

**Favorites, speed dial and call notes:** assignments, ordering, and optional user-authored notes stay in the app-local container. Opening a message composer does not send a message; call review is required before the calling callback. Grapsee does not modify the Android call log or record calls.

**Saved data:** named numbers use private Android app preferences and backup is disabled; on iOS, the app uses its own backup-excluded, file-protected container. No device contacts are imported. A name and number enter the persistent local list only when you choose Save. Remove deletes only the selected app-local entry; clearing app data or deleting the app removes that list. The OS or carrier may keep its own records.

**Leaving the app:** after explicit number review, the validated number goes to Android Telecom (default role and calling permission) or the supported operating-system phone handler. Real cellular service depends on the carrier. Grapsee does not automatically call, record, classify or report numbers.

**Call history:** the visible app refreshes its read-only call log while opted in and stops observing when backgrounded or access is revoked. No synthetic call log, contacts or carrier labels are compiled into the installable Android app.
