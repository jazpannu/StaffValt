# StaffVault

An Android app for keeping an employee's personal documents (passport, ID, PAN, degrees, bank
details) and service documents (offer letter, contract, payslips, appraisals, relieving letter) in
one locked vault on the phone, with an optional backup to the user's own Google Drive.

## Features

- **Welcome screens:** a fresh install opens with a two-step introduction: what the app does, then
  connecting Google Drive (which can be skipped). People updating the app don't see it.
- Add a document with its type, number, issuing authority, issue and expiry dates, notes, and a
  photo or file (PDF, image, Word).
- **Built-in viewer:** PDFs and photos open inside the app, with pinch, double-tap and button zoom.
  Password-protected PDFs ask for their password on Android 15, and on Android 11 to 14 with recent
  Google Play system updates. Other files (such as Word) can still be opened in another app.
- Search and filter by category and document type.
- **Security:** files are encrypted on the phone (AES-256-GCM, streamed in 64 KB segments) and the
  database is encrypted with SQLCipher. Both keys are random and wrapped by a key in the Android
  Keystore. The app locks with the phone's fingerprint, face or screen lock, hides its contents
  from screenshots and the recent-apps view, and is excluded from Android's own cloud backup.
- **Google Drive backup:** documents upload to a "StaffVault Documents" folder in the user's Drive,
  using the `drive.file` scope (the app sees only files it created). Backups run in the background
  with WorkManager, retry when the network or Drive fails, update the existing Drive file instead
  of making duplicates, and keep one `StaffVault_Catalog_Manifest.json` index up to date.
- **Expiry reminders:** a notification 60, 30 and 7 days before a document expires, and on the day.

## Project layout

```
app/src/main/java/com/pannulabs/staffvalt/
  StaffValtApp.kt          Application; builds the shared objects (AppContainer)
  MainActivity.kt          App lock, notification permission, Compose entry point
  security/                KeyVault (Keystore), StreamingAead (file encryption),
                           EncryptedFileStore, AppLock, FileNames
  data/model/              DocumentEntity (Room), categories and types, ExpiryRules
  data/local/              AppDatabase (SQLCipher), DocumentDao, LegacyDataMigrator,
                           Onboarding (whether the welcome screens are still due)
  data/drive/              GoogleAuthManager (AuthorizationClient), GoogleDriveService (REST)
  data/repository/         DocumentRepository: saving, syncing, sharing, deleting
  sync/                    DriveSyncWorker, SyncScheduler, ExpiryReminderWorker
  ui/                      Compose screens, components, theme, document viewer, VaultViewModel
app/schemas/               Room schema history (used for migrations)
```

## Building

GitHub Actions builds the app on every push to `main` and on pull requests
(`.github/workflows/build-apk.yml`), runs the unit tests, and uploads the APK as an artifact. If the
repository secrets `KEYSTORE_BASE64`, `STORE_PASSWORD` and `KEY_PASSWORD` are set it builds a release
APK signed with the upload key; otherwise a debug APK. `build-release-bundle.yml` builds the signed
AAB for the Play Store when started by hand.

Locally: `gradle :app:assembleDebug` and `gradle :app:testDebugUnitTest` (Gradle 9.3.1, JDK 21,
Android SDK 36).

## Google Drive setup (needed once)

Drive backup only works after an OAuth client is set up in Google Cloud for this app:

1. In Google Cloud Console, enable the **Google Drive API** for your project.
2. Configure the **OAuth consent screen** and add the scope `.../auth/drive.file`. While the app is
   in testing, add your Google account as a test user.
3. Create an **OAuth client ID** of type **Android** with package name `com.pannulabs.staffvalt` and
   the SHA-1 fingerprint of each key that signs the app (the upload key, the Play app-signing key
   from Play Console, and your debug key for local builds).

No client ID goes into the code: Google matches the app by package name and signing fingerprint.

## Database changes

The database has no destructive fallback, so any change to `DocumentEntity` must bump the version in
`AppDatabase` and add a Room migration. Commit the new schema file that the build writes to
`app/schemas/`.

## Upgrading from the first version

On first launch, documents saved by the first (unencrypted) version are moved into the encrypted
vault and the plaintext copies are deleted. The three built-in sample documents are not carried over,
and every document is marked for backup again, because earlier "synced" states could have been
simulated.
