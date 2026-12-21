# Privacy and data

Grapsee Phone doesn't ask for microphone, camera, contacts, call-log or phone-state access. It has no account, analytics SDK, ad SDK, web view, internet client or custom calling server. No normal workflow imports another app's contacts. A name and number enter the persistent list only when you choose **Save**.

**Stored locally:** on Android, named numbers use private app preferences and Android backup is disabled in the manifest. On iOS, named numbers use an app-support JSON file; the folder is marked excluded from backup and file writes request complete file protection. These are OS facilities, not a promise of a separate encrypted vault. The Android OS may temporarily restore the visible keypad draft with the activity's saved state. iOS keeps its unsaved draft in view state.

**Leaving the app:** after your confirmation, only the validated number is included in the operating system's phone handoff. The system dialer or carrier may retain information under their own policies. Handoff does not tell Grapsee Phone that a call occurred, connected or ended. The app never saves a call history.

Use **Remove** under Saved for an individual entry. On Android, clearing app storage also removes the entire saved list. On iOS, delete (rather than offload) the app to remove its local container. These actions cannot erase data that your system phone app or carrier has retained. Keyboard, screen capture, device management, and operating-system behavior are outside the app's control.
