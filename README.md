<!-- Co-authored-by: OpenAI Codex -->
<!-- Co-authored-by: Claude Sonnet 5.5 -->
# DidYouStudy

[![CI](https://github.com/DidYouStudy/App/actions/workflows/ci.yml/badge.svg)](https://github.com/DidYouStudy/App/actions/workflows/ci.yml)
[![Quality Gate](https://sonarcloud.io/api/project_badges/measure?project=DidYouStudy_App&metric=alert_status)](https://sonarcloud.io/project/overview?id=DidYouStudy_App)
[![Coverage](https://sonarcloud.io/api/project_badges/measure?project=DidYouStudy_App&metric=coverage)](https://sonarcloud.io/project/overview?id=DidYouStudy_App)
[![Maintainability](https://sonarcloud.io/api/project_badges/measure?project=DidYouStudy_App&metric=sqale_rating)](https://sonarcloud.io/project/overview?id=DidYouStudy_App)

![Kotlin](https://img.shields.io/badge/Kotlin-2.3-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Android](https://img.shields.io/badge/Android-minSdk%2028-3DDC84?logo=android&logoColor=white)
![Firebase](https://img.shields.io/badge/Firebase-Auth%20%7C%20Firestore%20%7C%20Storage-FFCA28?logo=firebase&logoColor=black)
![Google Maps](https://img.shields.io/badge/Google%20Maps-Compose-4285F4?logo=googlemaps&logoColor=white)
![Gradle](https://img.shields.io/badge/Gradle-AGP%209-02303A?logo=gradle&logoColor=white)

DidYouStudy is an Android study companion for EPFL Bachelor students who juggle several
courses at once. It connects what a student planned, what they actually studied and how it went,
so they spend less effort tracking progress and deciding what to do next.

## What the app does

- **Sign in** with Google (Firebase Authentication) and keep a personal profile, picture and
  preferences.
- **Plan** study sessions, exercises, projects and exams in a calendar, with subjects, locations
  and task checklists.
- **Study together:** create group sessions at a campus location, share them on a map and let
  others join.
- **Track progress:** study logs and statistics per subject, plus a dashboard overview.
- **Stay on schedule** with notifications and imported course schedules.
- **Work offline:** Firestore's disk cache keeps plans readable and editable; changes sync when
  the connection returns.

## Stack and architecture

| Area | Technology |
|---|---|
| Language / UI | Kotlin, Jetpack Compose, Material 3, Navigation Compose |
| Architecture | MVVM: `ui/` (screens and ViewModels), `model/` (repositories and data) |
| Backend | Firebase Auth, Cloud Firestore, Cloud Storage |
| Map and location | Google Maps (`maps-compose`), Fused Location Provider |
| Images | Coil 3 |
| Tests | JUnit, Robolectric, Mockito, Compose UI tests, Kaspresso, Firebase emulators |
| Quality | ktfmt, Android Lint, JaCoCo, SonarCloud |

ViewModels depend on repository interfaces only; Firebase code stays in `model/`. See
[AGENTS.md](AGENTS.md) for the full rules.

### Key components

| Package | Role |
|---|---|
| `model/auth`, `model/profile`, `model/preferences`, `model/settings` | Sign-in, profile and user preferences |
| `model/event`, `model/subject`, `model/studylog`, `model/stats` | Personal events, subjects, study logs and statistics |
| `model/groupsession`, `model/session`, `model/location` | Group sessions, participants and campus locations |
| `model/notification`, `model/connectivity` | Notification scheduling and offline detection |
| `ui/<feature>` | One package per screen (`calendar`, `dashboard`, `eventplanning`, `groupsession`, `stats`, `profile`, `settings`, ...) with its ViewModel |
| `ui/navigation`, `ui/theme`, `ui/sharedComponents` | Navigation graph, design tokens and reusable composables |

Each repository is an interface in `model/<area>/` exposed through a `<Name>RepositoryProvider`,
so tests can swap in an in-memory fake. Each screen is split into a stateful route and a
stateless screen. Firestore security rules are in `firestore.rules` and `storage.rules`.

## Run it locally

**Requirements:** Android Studio (recent stable), JDK 17, an emulator or device on Android 9
(API 28) or newer.

1. Clone the repository and open it in Android Studio.
2. Get `app/google-services.json` (Firebase console → Project settings → Your apps →
   `com.didyoustudy.app`) and put it in `app/`. The build fails without it.
3. Get `app/private-debug.keystore` from a maintainer (the team shares one debug key, which
   Google sign-in relies on). Both files are Git-ignored; never commit them.
4. Optional: add `MAP_API_KEY=<your key>` to `local.properties` so the map is not blank.
5. Run the app:

```powershell
./gradlew installDebug
```

Check your work the same way CI does:

```powershell
./gradlew check ktfmtCheck
```

`./gradlew ktfmtFormat` fixes formatting. Emulator tests, Firebase emulators, signing and rules
deployment are covered in [CONTRIBUTING.md](CONTRIBUTING.md).

## Split-app model
The app relies on Firebase for the parts that need a server: Authentication for accounts,
Cloud Firestore for profiles, events, study logs and group sessions, and Cloud Storage for profile
pictures. Google Maps displays campus locations and group sessions.

## Multi-user support
Each user has an account (Google sign-in), and their personal study data is private by default,
enforced by `firestore.rules`. Students can create group study sessions at a campus location, and
other users can join them, up to 30 members per session.

## Sensor use
- **GPS:** with the user's permission, the map shows their position and the distance to group
  sessions, and can filter sessions by radius.
- **Microphone:** speech dictation fills in the comment of a study session (Android's speech
  recognizer).

## Offline mode
Without a connection, users can still read and edit their plan, track study sessions and see their
statistics from the local cache. An offline banner is shown, and changes synchronize when the
connection returns. Details are in [CONTRIBUTING.md](CONTRIBUTING.md#offline-behavior).

## Figma
For the design of the app, we have created a Figma project which includes mockups and tracks the design work. You can access it using this [link](https://www.figma.com/design/6Gggv7H9nuavBmqqvplxkD/DidYouStudy-?node-id=0-1&t=iAHZkCCt5bS0c0vp-1).

## Architecture Design
You can access the architecture design of the app in the same Figma project, or using the following [link](https://www.figma.com/design/6Gggv7H9nuavBmqqvplxkD/DidYouStudy-?node-id=127-449&t=cvg3umobGP4bajTg-1).


## Contributing

Read [AGENTS.md](AGENTS.md) and [CONTRIBUTING.md](CONTRIBUTING.md) before opening a pull
request.
