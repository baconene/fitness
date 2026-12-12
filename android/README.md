# Fitbakes Android

Native Android status screen + same-origin Laravel/Inertia WebView for the existing interactive modules. No second user database. Session cookies stay in Android's WebView cookie store; the native status endpoint uses the same session and returns 401 (unauthenticated), 409 (onboarding required) or 200 (status). Health data is not cached locally. Internet is required.

Default server: https://www.fitness.baconologies.com (deployment must be verified). Override using repository Actions variable FITBAKES_BASE_URL with the canonical HTTPS origin. Deploy Laravel main first.

Build: JDK 17, Android SDK 35, Gradle 8.9; gradle -p android :app:assembleDebug.

Every main push runs Android APK workflow. Without signing secrets, CI publishes a debug preview with a separate app ID. For production, create a private persistent Android signing keystore, back it up securely, and configure Actions secrets FITBAKES_KEYSTORE_B64 (base64 keystore), FITBAKES_KEYSTORE_PASSWORD, FITBAKES_KEY_ALIAS, FITBAKES_KEY_PASSWORD. Never commit signing keys. The production app checks latest signed release on resume, offers download when versionCode increases, and relies on Android's installer confirmation. Silent updates are not supported for ordinary sideloaded apps. Preview and stable are distinct installations; preview debug certificates may change between builds.

Five reusable Claude agent definitions live in .claude/agents/fitness-*.md; these are role configurations, not independently running services.

QA: verify login/registration, onboarding, status, navigation, workout completion, quest claim, meal logging, offline retry, keyboard/insets, TalkBack, reduced motion and update install on a real device. Laravel tests: php artisan test --filter=HunterDashboardTest.
