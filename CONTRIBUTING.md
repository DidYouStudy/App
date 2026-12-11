<!-- Co-authored-by: Claude Sonnet 5.5 -->
# Contributing

The rules in [AGENTS.md](AGENTS.md) apply to everyone, humans and AI agents. This file adds the
setup and workflow details. You are responsible for every line you submit.

## Workflow

1. Pick a task on the Scrum board and branch from `main`.
2. Implement it following the MVVM rules in `AGENTS.md`, with unit tests for every new class and
   function.
3. Run the checks below, then open a pull request.

### Before you push

```powershell
./gradlew check ktfmtCheck
```

For code covered by `androidTest/` (for example the Firestore repositories), also run the
emulator suite (see [Backend tests](#backend-tests)).

### Commits and pull requests

- Titles are `type(scope): Description`, imperative, at most 50 characters for a commit subject.
  Types are listed in `AGENTS.md`.
- Stage files by name; never `git add .` or `git add -A`.
- Keep pull requests small and focused (over 100 lines is significant; split beyond 1000).
- Fill in every section of `.github/pull_request_template.md`, including AI usage, and link the
  task with `Closes #<issue>`.
- Set the sprint milestone and at least one label, or the `PR metadata` check fails.

### Continuous integration

`.github/workflows/ci.yml` runs on every pull request and on `main`:

| Job | What it does |
|---|---|
| Build, lint and unit tests | `ktfmtCheck assembleDebug lint check`, uploads the debug APK |
| Emulator tests | `connectedDebugAndroidTest` on 3 parallel shards, against the Firebase emulators |
| Analysis | JaCoCo coverage and SonarCloud (`./gradlew sonar`) |
| CI / CI report | Gate job and a summary of failures on the pull request |

Secrets used by CI (maintainers only): `GOOGLE_SERVICES_JSON`, `DEBUG_KEYSTORE_BASE64`,
`MAP_API_KEY`, `GRADLE_ENCRYPTION_KEY`, `SONAR_TOKEN`.

## Local setup

### Firebase config and debug signing

The app uses Firebase; `app/google-services.json` is not committed. Download it from the Firebase
console (Project settings → Your apps → `com.didyoustudy.app`) or get it from a maintainer, and
place it in `app/`. Without it the build fails at `processDebugGoogleServices`.

Debug builds are signed with one shared private key so Google sign-in works for everyone:

1. Get the keystore from a maintainer and save it as `app/private-debug.keystore`.
2. Its alias is `androiddebugkey`, store and key passwords are `android`. Never use it for release
   signing.
3. Run `./gradlew :app:signingReport` and check the debug SHA-1 is
   `22:D4:A2:B7:E3:8E:85:1B:D3:75:FF:97:E8:D3:77:D5:7B:F9:3B:A6`.

Gradle does not fall back to `~/.android/debug.keystore`. If an older debug build is installed,
uninstall it first (this clears its local data). Both files are Git-ignored and must never appear
in commits, logs or pull requests.

### Google Maps key

Put `MAP_API_KEY=<key>` in `local.properties` (or set the `MAP_API_KEY` environment variable). It
is injected into the manifest. Without it the app builds, but the map is blank.

### Java versions

Gradle uses JDK 17 (`gradle/gradle-daemon-jvm.properties`). The Firebase emulators need Java 21+.

## Backend tests

Unit tests use in-memory repositories (for example `InMemoryEventsRepository`) set through the
repository providers. The real-SDK suite runs on an Android emulator against the Firebase Auth,
Firestore and Storage emulators (ports 9099, 8080, 9199). It uses isolated apps for the project
`demo-didyoustudy` through Android's `10.0.2.2`; a debug-only network policy allows HTTP to that
host.

```powershell
firebase emulators:exec --only auth,firestore,storage --project demo-didyoustudy "./gradlew connectedDebugAndroidTest"
```

Install the CLI with `npm install -g firebase-tools`. `firebase emulators:start` runs the
emulators configured in `firebase.json`; they enforce `firestore.rules` and `storage.rules`.
Tests must wait with `waitUntil`, not `Thread.sleep`, and must not depend on the current time.

## Firestore, Storage and rules

- The `(default)` Firestore database is created once in the Firebase console (Build → Firestore
  Database). Until it exists, the app logs `NOT_FOUND: The database (default) does not exist` and
  every read fails.
- `firestore.rules`, `storage.rules` and `firestore.indexes.json` are the source of truth. Change
  them in a pull request, never in the console: the next deploy overwrites console edits. Merging
  does not deploy them.
- Rules are deployed by the manual **Deploy Firebase rules** workflow
  (`.github/workflows/deploy-rules.yml`): Actions → Deploy Firebase rules → Run workflow on
  `main`, optionally with `dry_run`, then a required reviewer approves the `production`
  environment. It does not deploy indexes. To roll back, revert on `main` and run it again.
- Manual fallback: `firebase deploy --only firestore:rules,firestore:indexes --project <project-id>`
  (the id is `project_id` in `app/google-services.json`), and `--only storage` for Storage rules.
- Maintainers: the `production` environment needs the `FIREBASE_SERVICE_ACCOUNT` and
  `FIREBASE_PROJECT_ID` secrets. The service account needs Firebase Rules Admin, Service Usage
  Viewer and Reader. Prove role changes with a dry run.

### Data model

- **Events:** `users/{uid}/events/{eventId}` with `ownerId`, `type`, optional `subject`, UTC
  timestamps `startsAt`, `endsAt`, `createdAt`, `updatedAt`, optional `location` and
  `description`, and ordered `tasks`.
- **Subject suggestions:** `users/{uid}/meta/subjects`, a map keyed by the hex-encoded lowercase
  label; deleting an event keeps its suggestion.
- **Queries** use `startsAt < to` and `endsAt > from`. They need a collection-scoped composite
  index on `events` (`startsAt` ascending, `endsAt` ascending), deployed from
  `firestore.indexes.json`. The emulator does not prove the production index exists.
- **Profile pictures:** `profilePictures/{uid}_a.jpg` or `_b.jpg` in Cloud Storage; a new upload
  goes to the slot the profile does not point to, so the old URL stays valid if saving fails.
  Only the owner can upload (JPEG under 1 MB) or delete. Storage must be enabled in the console
  first (it may require the Blaze plan).
- Malformed event documents fail the read with `INVALID_EVENT_DATA` rather than being skipped.

### Offline behavior

Firestore disk persistence is on. Cached data is readable offline and survives restarts; offline
saves, edits and deletes update the cache and sync on reconnect. Events use last-write-wins.
A successful save or delete means locally accepted, not server-confirmed, and a later server
rejection can roll back a displayed change. An unvisited offline range may appear empty.
Document this in each repository interface's KDoc and cover it with an emulator test that uses
`disableNetwork()`. Rerun the emulator tests after Firestore SDK upgrades.

## Maintainer: shared secrets

1. Generate and back up one shared debug keystore and register its SHA-1/SHA-256 for
   `com.didyoustudy.app` in Firebase. Keep old fingerprints until everyone confirms the new key.
2. Set the repository secrets `DEBUG_KEYSTORE_BASE64` and `GOOGLE_SERVICES_JSON` (both
   Base64-encoded, no newlines). CI fails if either is missing or malformed.
3. Share the two files with teammates privately, never through Git, logs or pull requests.

```bash
base64 -i path/to/file | tr -d '\n' | pbcopy
```

Base64 is encoding, not encryption.
