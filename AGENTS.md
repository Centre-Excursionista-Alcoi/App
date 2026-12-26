# AGENTS.md — CEA App developer/agent guide

Practical knowledge for working in this repo: how to spin up a local dev environment, how to drive the
Android app on an emulator from the CLI, how the codebase is organized, and non-obvious gotchas that will
otherwise cost you an hour each. Written after a session that hit most of these the hard way — the "would
have been useful to know beforehand" list is real.

## 1. Project shape

Kotlin Multiplatform monorepo, four Gradle modules (`settings.gradle.kts`):

| Module | What it is |
|---|---|
| `:shared` | Pure data/DTO layer shared by client and server (`data/`, serializers, `DepartmentRole` enum). No platform code. |
| `:composeApp` | The KMP client (Compose Multiplatform): `commonMain` + `androidMain`/`iosMain`/`jvmMain` source sets. This is where almost all client code lives, including Android-specific bits that don't need a full separate app module. |
| `:android` | Thin Android **application** wrapper around `:composeApp` (manifest, launcher activity, debug-only config). Build/install targets go through this module, not `:composeApp` directly. |
| `:server` | Ktor server: routes, Exposed/Postgres persistence, auth, background sync push. |
| `iosApp/` | Xcode project consuming `:composeApp`'s iOS framework. Not a Gradle module. |

Inside `:composeApp/src/commonMain/kotlin/org/centrexcursionistalcoi/app/`:

- `data/` — shared-with-server DTOs actually re-exported from `:shared`, plus client-only view models of data
- `database/` — Room repositories (local persistence), one per entity (`DepartmentsRepository`, `UsersRepository`, ...)
- `network/` — `*RemoteRepository` classes, one per entity, talk to the server over Ktor client
- `sync/` — `BackgroundJob` subclasses + `BackgroundJobCoordinator` (platform expect/actual) driving periodic sync
- `viewmodel/` (+ `viewmodel/management/`) — one ViewModel per screen/feature
- `ui/` — `screen/`, `page/` (incl. `page/main/management/*ListView.kt` — the generic admin CRUD screens), `dialog/`, `reusable/`
- `di/` — Koin wiring, see §3
- `auth/` — `AuthBackend`, session/token handling

Inside `:server/src/main/kotlin/org/centrexcursionistalcoi/app/`:

- `routes/` — one file per entity (`DepartmentRoutes.kt`, `EventsRoutes.kt`, ...), most CRUD goes through the
  generic `provideEntityRoutes` in `routes/RoutesBase.kt`. Paths are Ktor type-safe resources, defined once in
  `:shared`'s `routes/Api.kt` and used by both the server's routes and the app's requests (see §7)
- `security/` — `DepartmentPermissions.kt` (RBAC checks, see §5), session handling
- `database/` — Exposed tables/entities, `Database.kt` (connection config + **migrations** — see §2 gotchas)
- `notifications/`, `integration/` — email/push/Telegram/FEMECV/CEA external integrations

## 2. Local dev environment

### Server

The **easiest correct path** is what `README.md` already documents — don't reinvent it:

```shell
docker compose -f compose.yml -f compose.dev.yml up -d db
```

This starts just Postgres (with `compose.dev.yml` exposing `5432` to the host — the base `compose.yml` also
defines a `redis` service and the server itself as containers, but for active server development you want
Postgres in Docker and the server running on the host via Gradle so you get fast iteration).

Redis is **optional** — `RedisStoreMap` (used for If-Modified-Since caching) falls back to an in-memory map
if `REDIS_ENDPOINT` isn't set. Don't bother starting the `redis` compose service for local dev.

Required env vars for `:server:run` (recommended dev values, from `README.md`):

```
APP_VERSION=0.0.0
KEYS_PATH=./keys
DB_DRIVER=org.postgresql.Driver
DB_URL=jdbc:postgresql://127.0.0.1:5432/postgres
DB_USER=postgres
DB_PASS=1234567890abcdef
ENV=development
```

Then:

```shell
./gradlew :server:run
```

(`:server:run` is the plain Gradle application task — simpler than `installDist` + running the jar by hand,
and it picks up code changes on restart without reinstalling.)

### Local test accounts

The local dev database (`cea-db`) has these accounts, all with password **`DevPassword123`**:

| Email | Name | Groups | Use it to test |
|---|---|---|---|
| `admin@example.com` | Admin Testing | `admin`, `cea_member` | global admin features |
| `user1@example.com` | Regular User One | `cea_member` | a regular member |
| `user2@example.com` | Regular User Two | `cea_member` | a second member (cross-user access) |

None of them belongs to a department yet. They exist only in this machine's database (it's not seeded), and the
passwords only work with **`KEYS_PATH` pointing at `server/keys`** (git-ignored), which holds the `aes.key` they
were encrypted with. Run the server with `KEYS_PATH=$PWD/server/keys` from the repo root: a `KEYS_PATH` anywhere
else generates a new `aes.key`, and every login then fails with `BadPaddingException` (500). If that key is ever
lost, the stored passwords can't be recovered: re-encrypt a new bcrypt hash with the current key (stored as the
base64 text of IV + AES-CBC) directly in `user_references.password` -- `/reset_password` can't help, since it
loads (and fails to decrypt) the old value first.

**Gotchas:**

- **Don't rely on `Database.URL`'s default.** If `DB_URL` is unset, the server falls back to
  `jdbc:sqlite:file:test?mode=memory&cache=shared` (`server/.../database/Database.kt`) — an **in-memory
  SQLite** database with none of the migrations applied in a way that matches Postgres behavior. It throws
  cryptic `ExposedSQLException: no such table` errors. Always set `DB_URL` explicitly for a standalone run.
- **`KEYS_PATH`/AES key: no manual setup needed.** `security/AES.kt`'s `init()` auto-generates
  `$KEYS_PATH/aes.key` on first run if the directory exists (it creates the directory too) — you'll only see
  `FileNotFoundException: /keys/aes.key` if `KEYS_PATH` itself points somewhere unwritable, or is unset (then
  it defaults to the literal `/keys`, which won't exist outside a container).
- `SECRET_ENCRYPT_KEY`/`SECRET_SIGN_KEY` (the WebDAV cookie) fall back to public
  defaults in development and tests, but the server **refuses to start with `ENV=production`** unless both are
  set to non-default values. The access token signing key (`$KEYS_PATH/jwt-es256.key`/`.pub`) is generated on
  first run like `aes.key`; replacing it only forces every client to refresh, it doesn't log anyone out.
- **Generated PDFs are signed** (`pdf/PdfSigner.kt`) with the key and certificate in `$KEYS_PATH/pdf-signing.p12`
  (password in `PDF_SIGNING_PASSWORD`, none if unset). Without that file, a self-signed certificate is generated on
  first run: changes to a PDF are detected, but readers report its signer as unknown. To sign with a certificate
  readers trust (e.g. an electronic seal issued to the club), replace the file and set its password. In tests,
  `PdfSigner` isn't initialised, so PDFs are saved unsigned.
- **Generated documents can be verified at `/verify`** (`verification/DocumentVerification.kt`, `routes/VerifyRoutes.kt`).
  Each memory PDF gets a random code, printed on every page with a link to `/verify?code=...`, and recorded in
  `DocumentVerifications` with the SHA-256 of the file as stored. The page checks a code, an uploaded file, or both, and
  never shows anything from the document itself. `/verify` is a web-only path (the password reset link is not: the app opens its own screen for it): when adding another, add it to both
  `WEB_ONLY_PATHS` (`WellKnownRoutes.kt` for iOS, `MainActivity` for Android), or the app opens the link instead.
- **FEMECV insurances get a certificate the club signs** (`pdf/InsuranceCertificates.kt`, design in
  `InsuranceCertificatePdf.kt`), attached as their document by the sync, only for licenses FEMECV has just answered.
  Never certify an insurance the server hasn't checked (e.g. one the user uploaded). It's generated once: changing
  the design doesn't regenerate existing ones. When FEMECV marks a license as cancelled (`dataBaixa`, never just its
  absence), the sync revokes the certificate (`document_verifications.revoked_at`, shown by `/verify`) and removes it, and marks the insurance `cancelled`: it then counts for nothing
  (`UserInsurance.isActive`, and the server's lending and event checks, which query the table and must filter it).
- **File contents live in object storage, not the database** (`storage/`). With `S3_ENDPOINT`, `S3_BUCKET`,
  `S3_ACCESS_KEY_ID` and `S3_SECRET_ACCESS_KEY` set (Cloudflare R2 in production; `S3_REGION` defaults to `auto`)
  they go to that bucket; without them, a development server stores them in `FILES_PATH` (default `./files`,
  relative to where the server runs: use `FILES_PATH=$PWD/server/files`, git-ignored). The server **refuses to
  start without S3 unless `ENV=development`**, and with only some of the `S3_*` variables set. A dev database's
  files only exist in the `FILES_PATH` it ran with: point it somewhere else and downloads answer 500 ("contents
  missing"). Tests use an in-memory storage (`TestFileStorageExtension`, registered for every test).

### Android client on an emulator

1. **`SERVER_URL` defaults to production** (`https://server.centrexcursionistalcoi.app`, set in
   `composeApp/build.gradle.kts` around the `buildkonfig` block) whenever the env var isn't set at *build*
   time. **This is the single most dangerous gotcha in this repo** — a plain `./gradlew :android:installDebug`
   silently builds an app that talks to the real production server. Always set it explicitly for local
   testing:
   ```shell
   SERVER_URL="http://localhost:8080" ./gradlew :android:installDebug
   ```
   Verify what actually got baked in before trusting a build:
   ```shell
   grep SERVER_URL composeApp/build/generated/source/buildkonfig/androidMain/.../BuildKonfig.kt
   ```
2. **Emulator → host server**: the emulator's `10.0.2.2` alias for the host is flaky in practice; more
   reliable is `adb reverse`:
   ```shell
   adb reverse tcp:8080 tcp:8080
   ```
   then point `SERVER_URL` at `http://localhost:8080` (not `10.0.2.2`).
3. **Cleartext HTTP is blocked by default on Android** — you'll get
   `java.io.IOException: Cleartext HTTP traffic to ... not permitted`. Fix this in the `:android` module's
   **debug-only** source set, not in `:composeApp`'s shared `androidMain` (that would ship cleartext support
   in release builds too):
   - `android/src/debug/res/xml/network_security_config_debug_local.xml` — allow-list `localhost`/`10.0.2.2`
   - `android/src/debug/AndroidManifest.xml` — `<application android:networkSecurityConfig="@xml/network_security_config_debug_local" />`
   Verify it only applies to the debug variant via the merged manifest, not by inspection alone.
4. Install/launch:
   ```shell
   SERVER_URL="http://localhost:8080" ./gradlew :android:installDebug
   adb shell am start -n org.centrexcursionistalcoi.app/.android.MainActivity
   ```
   Note the package/activity split: the Android **package id** is `org.centrexcursionistalcoi.app` (not
   `.android`), but the launcher `MainActivity` lives in the `.android` subpackage. Confirm with:
   ```shell
   adb shell cmd package resolve-activity --brief -c android.intent.category.LAUNCHER org.centrexcursionistalcoi.app
   ```

### Cleaning up

Nothing here auto-stops — when you're done, explicitly tear down what you started:
```shell
docker compose -f compose.yml -f compose.dev.yml down   # or: docker rm -f <container>, if started ad hoc
adb reverse --remove tcp:8080
# kill the :server:run / installDist process if run in the background
```

## 3. Koin dependency injection — current state

DI is annotation-driven via the Koin Compiler Plugin: `@Singleton`, `@KoinViewModel`, `@InjectedParam`,
`@Named`, and the `@Module @ComponentScan(...)` scan modules in `di/AnnotatedModules.kt`. `di/Koin.kt`'s
`initKoin()` wires those scan modules together with `databaseModules()` (manual DSL for `AppDatabase`/its DAOs,
since platform-specific construction doesn't fit component scanning).

**When adding a new injectable class: just annotate it** (`@Singleton` for a class resolved by its own or a
single declared supertype; `@KoinViewModel` for a ViewModel; `@InjectedParam` on a constructor param supplied
at resolution time, not by Koin). A class with exactly one declared supertype auto-binds to that supertype too
— no need for an explicit `binds = [...]`, e.g. `AndroidPathsProvider : PathsProvider` resolves as both types
with a bare `@Singleton`.
**`@InjectedParam`s are matched by type, not position.** A ViewModel with two of the same type (e.g. a space's `Uuid` and a lending's `Uuid?`) gets the first one for both, silently. Wrap them in one parameter class (see `SpaceLendingFormTarget`).

This was disabled for a while (issue #590 — the plugin, then pinned at 1.1.0, crashed on the Kotlin 2.4.20 bump
needed for the SwiftPM migration) in favor of hand-written `di/ManualModules.kt`, replaced by `1.2.1`'s
Kotlin 2.4.20 support. If you're reading old comments/memory referencing `ManualModules.kt` or "edit the
manual module by hand", they're stale — that file no longer exists.

`compileSafety` is off in the `koinCompiler { }` block (`composeApp/build.gradle.kts`) — the plugin's own
compile-time graph verification currently false-positives on this project, reporting real, resolvable
`@Singleton`/`@ComponentScan` classes as missing. This means **a missing or wrong binding fails at runtime
only**, e.g. a `@Named`-qualified job resolved elsewhere by a *different* (base) type than it was registered
under throws `NoDefinitionFoundException` inside whatever calls `get()`/`inject()` for it — for a WorkManager
job specifically, silently, since worker exceptions don't surface anywhere visible. Compile success alone
proves nothing here.

**`composeApp/src/jvmTest/.../di/TestKoinModules.kt`** is the regression test for the whole graph — it calls
`startKoin` for real (scan modules, not manual DSL) and resolves every registered type. When you add a lookup
pattern that differs from how something is *registered* (e.g. resolving a `BackgroundJob` by its base type +
qualifier, the way the real `BackgroundJobWorker` does, rather than by its concrete type), add an explicit
assertion for that exact lookup shape, not just the registration shape — a passing test that only re-derives
how things were registered proves nothing new.

## 4. Driving the Android app from the CLI (adb / uiautomator)

There's no `android` CLI wrapper installed in this environment — everything here is plain `adb` +
`uiautomator`, following a **launch → observe → act → re-observe** loop (credit to the shape of
[takahirom/android-cli-ui-automation-skill](https://github.com/takahirom/android-cli-ui-automation-skill),
adapted to plain `adb`).

### Observe

Screenshot (fast, good for visual confirmation, screenshots are worth attaching to PRs):
```shell
adb exec-out screencap -p > /tmp/screen.png
```

Structured UI dump (needed to get **exact tap coordinates** — don't eyeball them from a screenshot, Compose
layouts don't line up with visual guesses):
```shell
adb shell uiautomator dump /sdcard/dump.xml && adb pull /sdcard/dump.xml /tmp/dump.xml
grep -o 'text="Some Label"[^>]*bounds="[^"]*"' /tmp/dump.xml
```
`bounds="[x1,y1][x2,y2]"` — tap the center: `x=(x1+x2)/2`, `y=(y1+y2)/2`.

### Act

```shell
adb shell input tap <x> <y>
adb shell input text "some text"          # no spaces support directly; see gotcha below
adb shell input keyevent KEYCODE_DEL      # backspace
adb shell input keyevent KEYCODE_MOVE_END
adb shell am start -n <pkg>/<activity>
adb shell am force-stop <pkg>
adb shell pm clear <pkg>                  # wipe app data for a clean-slate test
```

### Gotchas hit this session

- **Compose elements are often `clickable="false"` in the accessibility tree** even though tapping them
  works — Compose semantics don't always mark the exact node clickable; the *parent* container handles the
  gesture. Tap the reported bounds' center anyway; don't filter on `clickable="true"` or you'll miss real
  targets. Conversely, use `clickable="true"` nodes to find icon-only buttons (like a dialog's pencil/edit
  icon) that have no `text` to grep for.
- **Bounds shift between renders** (e.g. an error banner appearing pushes a button down). Always re-dump
  after any state change before reusing coordinates — this is the "re-observe" step, and skipping it is the
  single most common cause of a tap silently landing on the wrong thing.
- **A tap that "does nothing" is usually a coordinate miss, not a broken feature.** Before concluding a
  feature is broken, re-dump and re-check bounds.
- **The email/text field on the login and register screens accepts newlines** — pressing Enter mid-automation
  (or an IME "Done" action) can insert a line break instead of submitting, corrupting whatever you typed next
  into the same field. Filed as a real bug (missing `lineLimits = TextFieldLineLimits.SingleLine` on the
  state-based `OutlinedTextField`s in `ui/screen/LoginScreen.kt`) — until fixed, clear the field fully
  (`KEYCODE_MOVE_END` + repeated `KEYCODE_DEL`) rather than trusting a single field to hold exactly what you
  typed.
- **Session/local-storage state persists across app restarts but not across `pm clear`.** If a change made
  server-side (e.g. via direct DB edit — see §7) doesn't show up after restarting the app, don't assume
  caching is broken — first try `pm clear` + fresh login, since some state (like group/role membership) is
  only refreshed on login, not on every app launch.

## 5. Department-scoped RBAC (server + client)

- `DepartmentRole` enum (`:shared`, `data/DepartmentRole.kt`): `ADMIN` (implies every other role),
  `PEOPLE_MANAGER`, `INVENTORY_MANAGER`, `LENDING_MANAGER`, `MEMORY_MANAGER`, `CONTENT_MANAGER` (gates both
  Events and Posts). Stored as a Postgres `text[]` column on `department_members.roles` — not a join table,
  since the role set is small and closed.
- Central permission API: `server/.../security/DepartmentPermissions.kt` —
  `UserSession.hasDepartmentRole(departmentId, role)`, `assertDepartmentRole()`. Route guards go through this
  rather than duplicating "is manager" checks per route.
- Generic CRUD (`routes/RoutesBase.kt`'s `provideEntityRoutes`) enforces permission in **two phases**: a
  coarse `assertMayWriteAtAll()` (global admin, or holds the role in *any* department) runs before touching
  the request body at all, then a fine-grained per-entity check after. This matters for POST specifically —
  the entity doesn't exist yet when the coarse check runs, so a rejected create must roll back cleanly
  (`onWriteRejected` hook) rather than leaving a half-created row.
- **`GET /{base}/{id}` is only ever as restrictive as `listProvider`.** `provideEntityRoutes` fetches the
  single-item GET's entity via `assertVisibleEntity()`, which checks the id against `listProvider(session)`
  before returning it — so a resource is never individually readable by id if the caller couldn't also see it
  in the list. This was **not always true**: until it was fixed, the single-item GET called
  `entityClass.findById(id)` directly with no check at all, so e.g. a department-private event/post, or an
  inventory item/type (whose list is empty for a non-member), was still fully readable by anyone who knew or
  guessed its UUID. When adding a resource via `provideEntityRoutes`, don't assume the single-item route is
  safe just because `listProvider` is restrictive — that's exactly the assumption that was wrong; the fix is
  in `RoutesBase.kt` itself now, but a hand-written single-item GET route (like `/users/{sub}`, see below)
  still needs its own explicit check.
- **`CustomTableSerializer.extraColumns(entity, session)` must filter itself — nothing upstream does it.** A
  handful of entities (`Departments`, `Events`, `Memories`, `Lendings`) attach extra JSON fields outside their
  own table's columns (e.g. Department's `members` roster) via this interface; `session` is the *viewer's*
  session, passed through from `RoutesBase.kt`'s GET handlers via `Json.encodeEntityToString(..., session)` /
  `encodeEntityListToString(..., session)`. `Departments.extraColumns` is the one that actually needs it: it mirrors `GET /departments/{id}/members`'s
  rule (self / admin / department `PEOPLE_MANAGER` see the roster, everyone else sees nothing) — until fixed,
  it always returned every member's sub/roles/confirmation-status (including pending join requests) to
  literally anyone, since the roster isn't a table column and so was never covered by the generic-GET fix
  above. If you add a new `CustomTableSerializer.extraColumns` that embeds another entity's data (not just the
  current one's own fields), ask whether that embedded data has its own access rule elsewhere in the app —
  if so, re-apply it here explicitly.
- **`FileEntity.rules` (`security/FileReadWriteRules.kt`) is opt-in and nothing sets it by default.**
  `GET /download/{uuid}` requires at least a logged-in session when `rules` is `null` (the common case) —
  that's a safety-net default, not a real permission check, since the interface's own `isPublic()` treats "no
  rules" as public and a good chunk of files (department/event/post/inventory images) are fine being visible
  to any logged-in user. For anything sensitive to a specific user (an insurance document, a memory's PDF or
  attachments), set `rules = FileReadWriteRules(readUsers = listOf(ownerSub), readGroups =
  listOf(ADMIN_GROUP_NAME))` explicitly at the `FileEntity.create(...)` call site (see `ProfileRoutes.kt`'s
  insurance upload, `UserReferenceEntity.refreshFEMECVData()`, and `MemoriesRoutes.kt`'s PDF/attachments for
  the pattern) — nothing infers this from the parent entity's own permissions for you. Known limitation:
  `FileReadWriteRules` only supports flat user/group lists, not department-role checks, so a department
  `MEMORY_MANAGER`/`LENDING_MANAGER` who can see a memory/lending's *data* still can't download its files —
  acceptable (under-granting, not over-granting) but worth knowing if this ever needs closing properly.
- **Create files only with `FileEntity.create`/`newFrom` (or `FileRequestData.newEntity`), never
  `FileEntity.new { }`**: they store the contents (deleted again if the transaction rolls back) and record
  `objectKey`/`size`. `FileEntity.delete()` deletes the contents once the transaction commits. Entities that own
  files (departments, inventory types, events, posts, memories, insurances) delete them in their own `delete()`,
  and `FilesCleanup` deletes whatever nothing references after a day. **Any new reference to `Files` must be added
  to `database/FileReferences.kt`** (`TestFileReferences` fails otherwise), or cleanup would delete files still in
  use. Posts still send `"bytes": ""` for each file (old clients require the field): contents are always
  downloaded from `/download/{uuid}`, which streams them from the storage.
- **Multipart uploads are streamed, never held in memory**: `FileRequestData` writes each part to a temporary
  file (`cea-upload-*` in the system temp directory), which `newEntity()` streams to the storage. The temporary
  file is deleted by `close()`, and in any case once the call has been handled (`plugins/UploadsCleanup.kt`), so an
  early `return` after receiving an upload doesn't leave it behind -- but don't read an upload after its call ends
  (read the stored file instead, like the memory notification email does).
- **Requests carrying files (`RequestWithFiles`, in `:shared`) go as multipart, not Base64 in JSON.** The app's
  `RemoteRepository.createJson`/`update` send any `RequestWithFiles` with file contents as a `request` part (the
  JSON, each file with `part` naming its part instead of `bytes`) followed by one part per file, which the server
  streams (`request/MultipartRequests.kt`; `FileEntity.newFrom`/`replaceContents` resolve `part` through
  `UploadedParts`, set by `ReceivedRequest.withUploads`). Such a request goes as plain JSON only when it carries no
  contents (its files only refer to existing ones by id): the server rejects contents encoded as Base64 in the JSON.
  In tests, `requestWithFilesBody` builds the body the way the app does, and `withUploadedFile` stores a file
  outside a request. A new request with files must implement `RequestWithFiles.mapFiles`, and its route must receive it
  with `receiveRequestWithFiles` (the generic POST/PATCH in `RoutesBase.kt` already do): a multipart body whose
  first part isn't `request` is rejected. Every error path
  must read the rest of a multipart body before responding (`discardRemaining()`), or the connection stalls.
- **A memory comes without its `lending` for anyone who couldn't see that lending** (`MemoryEntity.toData(session)`,
  `LendingEntity.isVisibleTo`, the same rule as `lendingsFor`). Participants tagged in someone else's memory, and memory
  managers, get memories whose lending isn't in their list, and the app's `Memories` table has a foreign key to
  `Lendings`: sending the reference made the sync fail (`FOREIGN KEY constraint failed`). Any new data that points to
  something with a narrower audience must be stripped the same way.
- Client-side gating mirrors this in two places that are easy to forget one of: (1) list/picker screens must
  filter to departments the viewer actually has the relevant role in, not show everything and rely on the
  server to reject; (2) per-item actions (edit/delete on a specific row) must check the viewer's role in
  *that row's* department specifically, not just "has this role somewhere".
- Granting/changing a member's roles: `PATCH /departments/{id}/members/{memberId}/roles`, gated by
  department `ADMIN` specifically (privilege-escalation-capable). Client UI is
  `ui/dialog/DepartmentMemberRolesDialog.kt`.
- **`/users` and `/users/{sub}` visibility rule** (`server/.../routes/UsersRoutes.kt`) — hand-written, not
  routed through `provideEntityRoutes`, so this rule lives only here and must be kept in sync by hand across
  both routes:
  - A session may always see **itself**.
  - Global admin or `USERS_MANAGER_GROUP_NAME` (`session.isUsersManager()`) may see **anyone**.
  - A department `PEOPLE_MANAGER` (or department `ADMIN`, which implies it) may see **members of a
    department they manage** — checked by re-querying `DepartmentMemberEntity.getUserDepartments(session.sub)`
    fresh per request, not by caching a role list.
  - Everyone else gets `Error.EntityNotFound` (**404**), never `Error.PermissionRejected` (403), for a sub
    they can't see — a 403 would confirm the sub exists, which is exactly the leak this route must not have.
  - This is a stricter model than `/members`, which is deliberately public field-stripping
    (`Member.strip()` nulls `nif`/`email`/`status` for non-admin/non-members-manager viewers) rather than
    per-record access control — `/members` is a directory anyone logged in can browse; `/users` is not.
    Don't reach for `.strip()`-style field masking on `UserData` as a substitute for the visibility check
    above; `UserData` has no `.strip()` and isn't meant to.

## 6. Authentication: tokens

- **Clients authenticate with tokens** (`server/.../security/AuthTokens.kt`, routes in `plugins/AuthTokenRoutes.kt`):
  a 10-minute ES256 JWT access token sent as `Authorization: Bearer`, and a rotating refresh token (90 days max,
  30 days idle) exchanged at `POST /auth/refresh`. Sessions live in `auth_sessions`, refresh tokens (hashed) in
  `auth_refresh_tokens`.
- **Nothing in the access token is trusted beyond who and which session**: `getUserSession()` re-reads the session
  and the user on every request, so revocation, `isDisabled` and group changes apply immediately. Don't add
  claims to the JWT to skip that lookup.
- **Each refresh token works once.** Presenting a used one again revokes its whole session (reuse = theft),
  except within a 30-second grace window while its successor is still unused (a lost response). On the client,
  `SessionTokens` serializes refreshes for exactly this reason -- never refresh from anywhere else.
- **There are no session cookies for the app anymore.** Versions before tokens are forced to update, and
  their users have to log in again: the password those versions saved in `CredentialsStore` is no longer used,
  only deleted by the next `saveSession`/`clear`.
- **WebDAV has its own cookie** (`WEBDAV_SESSION`, path `/webdav`, 1 hour), started with HTTP Basic: it grants
  nothing in the rest of the API.
- A password reset revokes every session and deletes the user's WebAuthn credentials (passkeys included: it's also
  how someone who lost their only passkey gets back in).
- **WebAuthn credentials are restore keys or passkeys** (`UserCredentialRecords.kind`). Both sign in through
  `/generate-auth-challenge` + `/auth/webauthn/verify` (`verifyAssertion` in `security/WebAuthn.kt`); only
  passkeys require user verification, and only passkeys are listed in `/profile/security`. Allowed origins are
  the Android `apk-key-hash`es and `https://<rp id>` (iOS).
- **An account may have no password** (an empty `user_references.password`, `UserReferenceEntity.hasPassword`):
  it signs in with passkeys only, and a password login answers `Error.PasswordNotSet`. Removing a passkey or the
  password never leaves an account without a way in (`Error.LastLoginMethod`), and — like setting a password —
  needs a `Reauthentication` (the password, or a fresh passkey sign-in with one of the user's own passkeys).
- **Registering needs the emailed code** (`/register/verification`, `security/RegistrationCodes.kt`), for a
  password (`POST /register`'s `code`) or a passkey (`/register/passkey`) alike: nothing else proves the email
  is the person's. In tests, get a code with `RegistrationCodes.create(email)`; `SoftwareAuthenticator` (test
  sources) creates and signs in with real, software passkeys.
- **Crypto helpers live in `server/.../security/crypto/`**: `Hashing` (SHA-256, constant-time comparison), `RandomValues`
  (tokens, codes and every `SecureRandom` use), `Encoding.kt` (`toBase64Url`/`fromBase64Url`/`toHex`), plus `AES` and
  `Passwords` (BCrypt). Add new hashing, encoding or randomness there instead of calling `MessageDigest`, `SecureRandom`
  or `Base64` directly. (`V5` migration and the email attachment keep their own `Base64`: they're not crypto.)
- **Desktop signs in with a passkey through the browser** (`plugins/BrowserLoginRoutes.kt`, `security/BrowserLogins.kt`,
  `AuthBackend.startBrowserLogin`/`awaitBrowserLogin`/`finishBrowserLogin`). The app `POST`s `/auth/browser`, opens the
  returned `/browser-login?id=...` page, and listens on SSE (`/auth/browser/{id}/events`, secret in the
  `X-Login-Secret` header, never the URL). The page shows a code to compare with the app's, runs WebAuthn from
  `https://<rp id>` (an allowed origin already), and `POST`s the assertion to `.../complete`; the app is then told through
  SSE and redeems the tokens once at `.../redeem`, so they never reach the browser. Requests live in memory only: this
  assumes a single server instance. The SSE server plugin is installed even with push disabled, for this. `/browser-login`
  is a web-only path (see `WEB_ONLY_PATHS`).
- **Payments go through `PaymentProvider`** (`server/.../payment/`), never a provider's SDK or format directly. A provider
  creates an opaque `PaymentReference` with each payment (stored in `Transactions.reference`, looked up by
  `referenceKey`) and gets it back to refund or cancel, so callers never see its order-number format. `PaymentRequest`
  and `Transactions` hold the amount in euro **cents** (`Int`), fixed when the payment starts: prices change over time,
  never recalculate it. `PaymentReference` and `PaymentPayload` are stored with no type tag and told apart by their
  fields (`PaymentReferenceSerializer`/`PaymentPayloadSerializer`: add a branch with a field only the new provider has).
  Providers return only `sanitized()` payloads (card number reduced to its last four digits). A provider that isn't
  configured is just not in `PaymentProviders`: the server starts anyway and anything needing one answers `503`
  (`Error.PaymentGatewayUnavailable`, with `Retry-After`) via `PaymentGatewayUnavailableException`.
- **Redsys** (`payment/redsys/`) charges through its hosted page, so no card or bank data touches the server: the user is
  sent to a signed form (`PaymentSession.Form`) and Redsys reports the result to `POST /payments/redsys/notification`,
  the only thing trusted (never the `URLOK`/`URLKO` return). Signatures are `HMAC_SHA512_V2` (`RedsysSignature`): the
  operation key is the terminal key (first 16 chars) AES-CBC/PKCS5 (zero IV) over the order, and the HMAC is keyed with
  the **Base64 text** of that key (tested against the manual's example). Configure with `REDSYS_MERCHANT_CODE`,
  `REDSYS_TERMINAL`, `REDSYS_SECRET_KEY`, and optionally `REDSYS_ENVIRONMENT` (`test` by default, `production`) and
  `REDSYS_BIZUM=true` (only once the bank enabled Bizum on the terminal). Missing or wrong values never stop the server
  (see `configurePayments`). The public sandbox key (`RedsysConfig.SANDBOX_KEY`) is refused in production. Start a payment
  with `PaymentTransactions.start`, which records it as pending; notifications move it forward through
  `PaymentTransactions.apply` and are idempotent. Refunds and cancellations go server to server through Redsys's REST
  endpoint (`PaymentTransactions.refund`/`cancel`): a payment that can't be voided (Bizum) is refunded instead, and a
  Redsys outage is `PaymentGatewayUnavailableException` (503), not a refusal. Both need the amount, which the provider
  doesn't remember: it comes from the transaction.
- **Everything that happens with the payments gateway is kept in `payment_audit_log`** (`PaymentAuditLog`, written through
  `PaymentAudit`): payments started, every result a provider reports (sanitized payload), status changes, ignored repeats,
  unknown references, rejected notifications, refund/cancel requests and failures, and failing listeners. It is append-only
  (never update or delete rows) and has no foreign keys, so it outlives transactions; trace with `forTransaction` or
  `forReference`. `PaymentTransactions` writes it, in the same database transaction as the change it records; pass the
  `actor` (`PaymentAudit.userActor(sub)`) to `start`/`refund`/`cancel`. Any new payment code path must record its events.
  Admins read it at `GET /payments/audit` (`transaction`, `reference` or `limit` filters) and, per lending, at
  `GET /space_lendings/{id}/payment_audit`, shown in `SpaceLendingDetailsScreen` to admins. `PaymentAuditEntry` and
  `PaymentAuditEvent` are in `:shared`: a new event needs its `payment_audit_event_*` string.
  A payment a manager records by hand (cash, transfer...: `POST /space_lendings/{id}/payment`, `ManualPaymentMethod`) has no
  transaction, so it is audited with a `subject` (`space_lending:<id>`, `PaymentAudit.spaceLendingSubject`) and the lending
  keeps the `manualPaymentMethod`. Only those can be undone (back to pending); the app shows "undo" for them and "refund" for
  payments through the gateway, never both. `privacy.md` says the log is
  kept for legal reasons: update it if what is recorded or for how long changes.
- **Space lendings are paid online once their keys are back** (`POST /space_lendings/{id}/pay`, owner only; the price is the
  lending's stored `totalPrice`, never recomputed). It answers a `PaymentLaunch` whose `url` is `/pay?id=...` (a web-only
  path): the app can't `POST` a provider's form, so that page (`PaymentLaunches`, in memory) submits it from a browser.
  `SpaceLendingPayments` keeps the lending's `paymentStatus` in line with its transactions (paid when one completes,
  refunded when refunded); a manager refunds with `POST /space_lendings/{id}/refund`. `/info` lists `paymentMethods`. In
  the app, `SpaceLendingDetailsScreen` offers card (and Bizum, if listed) to the owner once the keys are back, opens the
  returned URL with the platform's URI handler, and lets them check the result (the server also updates the lending, which
  syncs). A 503 (`ERROR_PAYMENT_GATEWAY_UNAVAILABLE`) is shown as a message (`PaymentIssue`), never the generic error dialog.
- **FEMECV credentials FEMECV rejects are flagged, not retried** (`UserReferences.femecvCredentialsInvalidSince`).
  `FEMECV.login` throws `FEMECVInvalidCredentialsException` (a `FEMECVException`) only for a rejected login; anything else
  (FEMECV down, API changed) stays a plain `FEMECVException` and is retried the next day.
  `UserReferenceEntity.refreshFEMECVData` then flags the user, updates the profile (`ProfileResponse.femecvCredentialsInvalid`: the
  app shows a banner on the home page and an "update credentials" card) and, from then on, does nothing for them, so FEMECV isn't
  hit with a wrong password every day (it could lock the account). The daily sync only reminds them
  (`FEMECV.remindInvalidCredentialsIfDue`: a `PushNotification.FemecvCredentialsInvalid`, at most once every 7 days).
  Entering credentials again (`POST /profile/femecvSync`, after a successful login) or disconnecting clears the flag.
  Tapping the notification opens `Destination.Main(showingFemecvAccount = true)`: the profile, scrolled to the FEMECV card.
- **FEMECV is read through the API of its own app** (`/api.php/api/v1.0`, `integration/FEMECV.kt`): a JSON login that
  answers a token, then the current and past licenses. It's their private API: it can change without notice. Their
  website can't be used (AWS WAF challenge and reCAPTCHA on the login: don't try to get around them), so licenses come
  **without a certificate**. The API doesn't say the insurer or policy: add each season's to `FEMECVInsurance`. The
  answers carry ID and health card numbers and addresses: declare only what's needed, and never log or quote a body.
  A wrong password or an unknown user is a `404` with no body (treated, like a `401`, as a rejected login). A WAF challenge, `403`, `429` or `5xx` is `FEMECVUnavailableException` (`Error.FEMECVUnavailable`,
  503), and the daily sync stops asking after the first one.
- Auth routes are rate-limited per client IP (`plugins/RateLimits.kt`); limits are lifted when `isTesting`.
- In server tests, `loginAsFakeUser()`/`loginAs(user)` start a real session for the user (creating it if needed)
  and make the test client send its access token with every request; `logout()` stops that. To test the token
  routes themselves, log in through `/auth/login` (see `TestAuthTokens`).

## 7. Other gotchas worth knowing upfront

- **API paths are the `Api` resources in `:shared`'s `routes/Api.kt`** — add a route there and use it on both
  sides (`post<Api.X> { }` on the server, `httpClient.post(Api.X())` in the app), never a string path. Two traps:
  a nested resource only gets its outer class's path through a **`parent` property** (`class Join(val parent:
  Id)`) — nesting the class alone makes it a root path (`/join`), silently; and on the server, `post<T>`,
  `patch<T>`, etc. must be imported from `io.ktor.server.resources`, because `io.ktor.server.routing.post<T>`
  also compiles and means something else (a `POST` on the *current* path, with the body received as `T`).
  Everything lives in the `Api` object because several resource names (`Departments`, `Events`, ...) match
  Exposed tables. Ids are `String`s so a malformed one still gets the API's own error, not Ktor's 400. The app's
  HTTP client (and every test client) needs `install(Resources)`: without it, requests throw "Resources plugin is
  not installed". Only non-API routes (`/`, `robots.txt`, `.well-known`, WebDAV, the app-link fallback) and SSE
  (Ktor has no resource-based `sse`) still use string paths.
- **Expose state with explicit backing fields, not a `_private` + public pair**: `val isWorking: StateFlow<Boolean>` then
  `field = MutableStateFlow(false)` on the next line (Kotlin 2.4), and assign through the property inside the class
  (`isWorking.value = true`). Don't write `private val _x = MutableStateFlow(...)` / `val x = _x.asStateFlow()` in new code
  (see `GlobalAsyncErrorHandler`, `SpaceLendingDetailsViewModel`).
- **Icons: `ImageVector` is the type everywhere, and `AppIcon` draws it.** Icons are Material Symbols vectors in
  `ui/icons/materialsymbols/` (`MaterialSymbols.Close`, ...; `ui/icons/material` and `ui/icons/mdi` hold the few that
  Material Symbols lacks, `BrandIcons` the logos), and every API that takes an icon takes an `ImageVector`. **Draw them
  with `AppIcon(imageVector, contentDescription, ...)` (`ui/icons/AppIcon.kt`), not `androidx.compose.material3.Icon`**:
  on iOS (`usesCupertinoIcons`, an `expect` flag in `ui/platform`) it draws the icon's Cupertino glyph from Calf's
  `calf-cupertino-icons` instead (a font of ~1300 SF-style glyphs, drawn with `CupertinoIcon`; they are codepoints, never
  `ImageVector`s), at 20 dp centered in the usual 24 dp box. Every other platform, and any icon without a mapping, is
  drawn as the vector, exactly like `Icon`. Keep `Icon` only where it takes something `AppIcon` doesn't (a `painter`, as in
  `EventsListView`).
  - **To have an icon show as Cupertino on iOS, add a pair to `cupertinoIconMappings`** in
    `ui/icons/CupertinoIconMapping.kt`: `MaterialSymbols.Close to CupertinoIcons.xmark`. Both sides are real references,
    so a renamed or removed icon fails to compile. Find the glyph by name in Calf's `CupertinoIcons` (it follows SF Symbols
    naming, e.g. `house`/`houseFill`, `trash`, `gear`); check it exists and that the meaning matches, not just the shape.
    The lookup is by `ImageVector.name`, which is **not always the file name** (`Person` is named `person`): that is why the
    mapping references the vectors instead of strings, and why a **new icon must keep a name unique among all icons**
    (`TestCupertinoIconMapping` fails when two mapped icons collide; it can't see unmapped ones, so a duplicate name on an
    unmapped icon would silently get a mapped icon's glyph on iOS).
  - **Map only the chrome**: navigation, actions, status and text formatting. Domain icons (hiking, solar, climate,
    brand logos, the MDI power set...) have no Cupertino counterpart and stay vectors on every platform. Don't force a
    loose match: an unmapped icon is fine, a misleading glyph is not. Filled/outlined pairs (`Home`/`HomeFilled`) are two
    icons, so map each to its own glyph (`house`/`houseFill`), and do the same for a new filled twin.
  - They can't be previewed off iOS (`@Preview` and the Android/desktop targets always draw the vectors): check a new
    mapping in the iOS simulator. A mapped icon given a custom size with `Modifier.size(...)` resizes the box, not the
    glyph.
- **Buttons: use `AppButton`, `AppOutlinedButton` and `AppTextButton`** (`ui/reusable/buttons/AppButtons.kt`), never
  Material's `Button`/`OutlinedButton`/`TextButton`/`ElevatedButton`. They are Calf's `AdaptiveButton` (Material 3 on
  Android/desktop; Cupertino, or Liquid Glass on iOS 26+, on iOS) with the look of each Material variant. **Pick the
  variant by the role of the action, not by how it looks on Android**, so the same kind of action looks the same
  everywhere in the app:
  - `AppButton` (filled): *the* action of a screen, form or card, so normally one per group: submit, save, log in, book,
    confirm, "grant permission". Forms in the management lists end with one (not an outlined button).
  - `AppOutlinedButton`: a secondary action in the content: add to calendar, upload an image, copy, call, "view
    document", an action next to a filled one.
  - `AppTextButton`: low emphasis: the buttons of every dialog (confirm *and* cancel/close, `AlertDialog` slots
    included), links ("forgot password", "resend code"), and the actions of a list row (edit, delete, open, close).
  - Next to each other, a dialog or row keeps one level of emphasis (all text); a screen-level pair is filled + outlined
    (or text for the dismissive one: "deny" next to "grant").
  - `destructive = true` for an irreversible action (delete, leave, cancel a booking, refund, reject): the error color, on
    any variant. Don't build it with `ButtonDefaults.*Colors(contentColor = error)` — the buttons take no `colors`,
    `shape`, `border`, `elevation` or `contentPadding`, because Calf ignores them on iOS and the variants set them for
    Material. If a button needs another look, change the variant or add a parameter here, not a one-off.
  - **What iOS shows**: every variant is a pill (Calf's choice). Before iOS 26 only the fill tells them apart (filled vs
    plain colored text, so outlined and text look alike); on iOS 26 filled is tinted glass and the others untinted glass
    with colored text. The outline of `AppOutlinedButton` is Material only.
  - **Clickable areas** (rows, cards, images that aren't buttons) use `Modifier.adaptiveClickable(...)` from Calf, not
    `clickable`: same parameters, but on iOS it scales slightly on press instead of drawing a ripple. Use `selectable` /
    `toggleable` when the area carries selection semantics (the radio rows), and `onClick` on Material cards as it is.
  - A button that only holds an icon is not one of these: use `AdaptiveIconButton` (see the quantity +/− in
    `LendingsPage`), and `FloatingActionButton`s stay Material (Calf has none). Dialogs that are only a title, a message
    and one or two buttons are `MessageDialog`/`JobMessageDialog` instead, which draw their own buttons.
- **Date and time pickers are Calf's** (`AdaptiveDatePicker`, `AdaptiveDateRangePicker`, `AdaptiveTimePicker`, with their
  `rememberAdaptive...State`): on iOS they are the native `UIDatePicker`/calendar views, embedded in Compose. Their states
  keep Material's `selectableDates` and `…Millis` API, so `SelectableDates`/`DatePickerDefaults` are still the Material types.
  The dialog around them (`DatePickerDialog`, an `AlertDialog` with a form) stays Material: Calf has no adaptive version of a
  dialog that holds content.
- **Checkboxes, radio buttons and switches: pick by what the control means.** iOS has no checkbox or radio button, so
  `AppCheckbox` and `AppRadioButton` (`ui/reusable/form/AppSelectionControls.kt`) are Material's everywhere but iOS
  (`usesCupertinoIcons`), where a checkbox is a circle that fills with a checkmark and a radio button is a checkmark beside the
  chosen option (nothing beside the others). Use them for a **tick**: consent ("I accept the conditions"), or a choice in a
  list. A **setting that is on or off** is a switch (`FormSwitchRow`, `SettingsSwitchRow`) on every platform, not a checkbox.
  Both take a null callback to only show the state when the row around them handles the tap. They draw in Material's 48 dp box,
  so a row doesn't change size with the platform; a `Modifier.size(...)` on `AppCheckbox` resizes that box, not the glyph.
- **Text fields: use `AppTextField`** (`ui/reusable/form/AppTextField.kt`, a `String` overload and a `TextFieldState` one), never
  `OutlinedTextField`/`TextField`; for a password, `AppSecureTextField` (same file: obfuscated text, the show/hide button
  with its Cupertino eye on iOS, and the autofill semantics), never `OutlinedSecureTextField`. Calf has no adaptive text
  field, so the look is ours: Material's outlined field on Android/desktop, and on iOS (`usesCupertinoIcons`) a filled rounded
  field with no outline or underline, a ✕ clear button while it is focused and has text (not when `readOnly`, or when the caller
  gives a `trailingIcon`), and a red-tinted fill in error (a border would wrap the supporting text too). The label still floats on iOS so a form keeps its layout, and it is
  still Compose text input, not an embedded `UITextField` (focus, IME and selection are worse through `UIKitView`). The
  tap-to-open fields (dropdowns, pickers, autocomplete) are `readOnly` `AppTextField`s too. They take Material's parameters
  minus `shape` and `colors`: if a field needs another look, change it there or add a parameter, don't restyle it at the call
  site. A `return@OutlinedTextField` label in an `onValueChange` is now `return@AppTextField`. The iOS look is in private `Cupertino*` composables that don't check the platform, so `AppTextField_Cupertino_Preview`
  shows it on any target (the other previews of screens always show Material).
- **A PR check warns when new code skips these components** (`.github/workflows/ui-components.yml`, which runs
  `.github/scripts/check_ui_components.py`): it annotates the lines a PR *adds* that call Material's `Button`,
  `OutlinedButton`, `TextButton`, `IconButton`, `Icon`, `AlertDialog`, `ModalBottomSheet`, `Switch`,
  `CircularProgressIndicator`, the time and date pickers, `Checkbox`, `RadioButton`, `OutlinedTextField`/`TextField` and their secure versions, or `Modifier.clickable`, naming the replacement. It only warns (use
  `--strict` to make it fail), and old code is never reported. When a flagged line is right as it is (an `AlertDialog`
  with a form, a painter-based `Icon`), put `ui-check:ignore` in a comment on that line or the one above, with the reason;
  `ui-check:ignore-file` anywhere in a file skips the file. Run it locally with
  `python3 .github/scripts/check_ui_components.py` (lines added since `origin/master`), `--base <ref>`, `--all` for
  the whole tree, or file names. **When you migrate another component, add it to `RULES` in that script**, so it
  stays enforced.
- **Apostrophes/quotes in `strings.xml` do NOT need Android-resource-style backslash escaping** in this
  Compose Multiplatform resources file — a bare `'` is correct. If you see a literal `\'` rendered on screen
  (rather than a clean apostrophe), that's exactly this mistake. There's already a cleanup script for a
  known-affected file: `scripts/clean-backslash.sh` (currently scoped to
  `composeResources/values-ca/strings.xml`) strips stray backslashes before quotes — a translation pass
  or contributor habit from Android-native `strings.xml` conventions is the usual source.
- **Exposed `text[]` (array) columns are lazy JDBC handles.** Reading a `text[]`-backed property (like
  `DepartmentMemberEntity.roles`) outside the `Database { }` transaction block that fetched the row throws
  "object is already closed". Always read array columns inside the same transaction as the fetch.
- **`RedisStoreMap` (If-Modified-Since caching) is a process-lifetime singleton.** Tests that don't isolate
  it can leak cached state between test cases that otherwise look independent — see the fix in
  `server/src/test/.../ApplicationTestBase.kt` if this resurfaces as a flaky/order-dependent test failure.
- **Logs must not carry personal data.** The server logs at `INFO` by default (`LOG_LEVEL=DEBUG|TRACE` for diagnosing only:
  they log every SQL statement and HTTP exchange). Don't put NIFs, emails or credentials in a log message, and don't log
  an `ExposedSQLException` whole (its message holds the statement's values): log the member number or `sub`, and the SQL state.
- **Stacked PRs**: PRs that build on an unmerged base branch are managed with the `gh stack` extension. **Check it is
  installed first** (`gh stack --help`); if not, ask the user to install it (`gh extension install github/gh-stack`) rather
  than stacking by hand with ordinary base branches. Use `gh stack init`/`add` to create the branches, `gh stack submit` to
  push and open the PRs, `gh stack view` to see the stack, and `gh stack checkout` to switch to one. To group PRs that
  already exist, `gh stack link <pr>...` (bottom to top; a stack number as the first argument appends to that stack).
  When a base branch changes (a lower PR gets new commits, is merged, or `master` moves), run `gh stack sync`, or
  `gh stack rebase`, instead of re-merging `master` into each branch by hand. Check `gh stack sync --help` first when
  unsure what a command will do to the branches.
- **`ADMIN_GROUP_NAME` and department roles are separate systems.** Global admin (`ADMIN_GROUP_NAME = "admin"`
  in `:shared`'s `Constants.kt`, stored in `user_references.groups`) is distinct from per-department
  `DepartmentRole.ADMIN`. A global admin implicitly passes every department permission check; a department
  `ADMIN` role only grants control within that one department.
- **A new single-entity `GET /{base}/{id}` route does not inherit its list route's access restrictions —
  each route enforces its own.** `provideEntityRoutes`'s generic `GET /{base}/{id}` has no extra permission
  check beyond authentication, because for most resources that's correct (any logged-in user may fetch any
  single item). But hand-written route files like `UsersRoutes.kt` are a different case: `GET /users` (list)
  already narrows non-privileged callers down to just themselves, and it is easy to add a matching
  `GET /users/{sub}` that copies the list's *shape* (auth-only, `getUserSessionOrFail()`) without copying its
  *restriction*, silently letting any authenticated caller fetch anyone's full record by sub. There is no
  shared enforcement between routes in Ktor — when adding a single-item GET next to an existing restricted
  list endpoint, re-derive and re-apply that same restriction explicitly; don't assume "it's just a GET,
  the list endpoint already locked this down" carries over.

## 8. Testing cheat sheet

```shell
# Whole-graph Koin resolution test (see §3) — run this after any DI change
./gradlew :composeApp:jvmTest --tests "org.centrexcursionistalcoi.app.di.TestKoinModules"

# Compile-only check for the Android source set (fast; catches most breakage without a full install)
./gradlew :composeApp:compileAndroidMain

# Server test suite
./gradlew :server:test

# Full client JVM test suite
./gradlew :composeApp:jvmTest
```

Prefer `:composeApp:compileAndroidMain` over a full `:android:installDebug` when you just need a compile
sanity check — it's a fraction of the time and doesn't touch the emulator.
