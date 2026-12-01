# Recall

A spaced-repetition flash-card app for Android. SM-2 scheduling, AI-friendly JSON import/export,
Markdown deep dives, and sync through your own Firebase project.

> [!IMPORTANT]
> **This is a self-hosted template, not a hosted service.**
>
> I built Recall for my own use and publish the source so you can run your own copy.
>
> - There is **no public instance**, no sign-up, and no account you can use.
> - I **do not provide** Firebase credentials, API keys, or access to my project.
> - I **do not publish an APK** for general use. You build the app yourself.
> - It is provided **as-is**: no uptime, support, or update guarantee.
>
> To use Recall you need a **Firebase project you own**. The app is gated behind Firebase Auth, so
> it does not run without one. The steps below walk you through it.

**Status:** personal project. Android only. Firebase Auth + Firestore are required.

## What's inside

- **Home & Review** — SM-2 review queue, due/new counts, streak tracking, tag filtering and 3D flip
  cards
- **Ask an AI & Import** — copyable prompts for links or topics, an Android share-sheet receiver
  (`Import flash cards`), a live merge preview that preserves review progress, and JSON
  export/backup
- **Deep dives** — Markdown write-ups stored per card (`Go deeper` / `In depth`)
- **Offline-first sync** — a local Room database plus Cloud Firestore, scoped per authenticated user
  under `users/{uid}/flashcards_*`
- **Reminders** — a configurable daily notification when cards are due

## Architecture

```
Android app ──► Room database (always, offline-first)
     │
     └────────► your Firebase project
                  ├─ Authentication (email + password)
                  └─ Cloud Firestore  users/{uid}/flashcards_*
```

The local Room database is the offline cache; Firestore is the shared source of truth. Signing in
on a second device restores the same decks and review progress.

## Requirements

| | Required | Notes |
|---|---|---|
| JDK | 17 | Bundled with Android Studio |
| Android Studio | Latest stable | Or the command-line SDK |
| Android device | 8.0+ (`minSdk` 26) | `targetSdk` 36 |
| Gradle | 9.9.1 | Wrapper included |
| Firebase project | **Required** | Auth + Firestore |
| Firebase CLI | Optional | To deploy rules |

Firebase's free Spark plan is enough for personal use. See
[Firebase pricing](https://firebase.google.com/pricing) for the current quotas.

## Build and install

```bash
git clone https://github.com/muthhukumar/recall-oss.git
cd recall-oss

# Recommended: change app/build.gradle.kts
#   applicationId = "com.muthukumar.recall"
# to something you own. If you register a Firebase Android app, use the same ID there.

./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The build succeeds without `google-services.json`, but the app cannot sign in or load any data.
Complete the Firebase steps below before installing.

## Connect your own Firebase project

1. Create a project at <https://console.firebase.google.com>.
2. **Add an Android app** using your `applicationId`.
3. Add the SHA-1 and SHA-256 of your debug and release keystores:

   ```bash
   ./gradlew signingReport
   ```

4. Download `google-services.json` to `app/google-services.json`. It is git-ignored.
5. In **Authentication → Sign-in method**, enable **Email/Password**.
6. Create a **Firestore** database in production mode.
7. Deploy the rules in `firestore.rules`:

   ```bash
   firebase login
   firebase use --add          # select your project
   firebase deploy --only firestore:rules
   ```

   Or paste the file into the Firestore console. There is no `firebase.json` in this repo, so
   `--only firestore:rules` needs one; adding a two-line `firebase.json` is the simplest fix.

8. Build again. Sign-up and sync now use your project.

**Do not** reuse my project. I do not publish its credentials, and even if I did, its rules only
allow my account.

## Configuration

| Setting | Where | Default | Notes |
|---|---|---|---|
| `applicationId` | `app/build.gradle.kts` | `com.muthukumar.recall` | Change it; must match your Firebase Android app |
| Firebase config | `app/google-services.json` | none | Yours, git-ignored |
| Firestore rules | `firestore.rules` | single-user | Review before letting anyone else use your project |
| Daily reminder | In-app settings | off | Local alarm, no server needed |

## Data ownership

- **You own your data.** Cards live in Room on the device and, if you enable Firebase, in your
  project under your Google account.
- I cannot see or recover anything. There is no server of mine in the path.
- Use **Settings → Export** (JSON) before uninstalling; local data is otherwise lost.
- If you let other people use your Firebase project, their data is your responsibility.

## Troubleshooting

| Symptom | Cause | Fix |
|---|---|---|
| `File google-services.json is missing` | Firebase not configured | Add `app/google-services.json`; the app cannot run without it |
| `No matching client found for package name` | `applicationId` ≠ Firebase app | Re-register the app or fix the ID |
| `PERMISSION_DENIED` in Firestore | Rules not deployed | `firebase deploy --only firestore:rules` |
| Sign-in fails | Email/Password provider off | Enable it in Authentication → Sign-in method |
| Sync works in debug, not release | Release SHA not registered | Add the release SHA-1/SHA-256 in Firebase |
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | Same app ID, different key | Uninstall or change `applicationId` |

## License

MIT. See [LICENSE](LICENSE). Bundled third-party assets and their licenses are listed in
[NOTICE](NOTICE).

The license covers the code. If you publish your own build, please use a different app name and
icon so users do not confuse it with mine.

## Security

Please **do not open public issues for vulnerabilities**. Report them privately with GitHub's
[private vulnerability reporting](../../security/advisories/new). I do not run a public instance,
so reports should be about the code itself.

Your real security boundary is your Firestore rules, not the Firebase config. The config is
embedded in every APK and is not a secret; lock the rules to your UID.

## Contributing

This is a personal project published as a template. **I am not accepting pull requests or feature
requests**, and issues are not monitored. Fork it and make it your own. That is what it is for.
