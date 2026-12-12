# Fitbakes RPG Android

Native Kotlin + Jetpack Compose client, no WebView in the core app. Original procedural hunter silhouette, rotating rune rings and XP transitions; no third-party art is copied. Rive is an animation reference, not a runtime dependency until original .riv assets exist.

Laravel is the sole durable fitness datastore. Existing accounts sign in via Sanctum (30-day scoped tokens stored encrypted in Android Keystore). The API uses existing controllers, services and policies. Reads refresh on tab change, app resume, manual refresh and after successful mutations. The app requires internet; failed writes are not replayed automatically and no separate local fitness database exists.

Deploy Laravel main with `php artisan migrate --force`. Configure repository Actions variable FITBAKES_BASE_URL to the actual HTTPS origin; the current default is https://www.fitness.baconologies.com and remains unverified. Registration/onboarding and advanced web-only features open the existing website in the external browser.

API contract: /api/mobile/v1/login {email,password} returns token, onboardingRequired. Bearer mobile token required on all other routes. GET status, quests, workouts, workouts/{id}/live, hunter, inventory, gates, health, meals, achievements, calendar and calendar/agenda return JSON. POST quest claim, workouts/create (POST workouts), workout start/sets/complete, hunter stats/skills/titles, inventory equip/unequip, dungeon entry, boss challenge, health logs and meals use existing web validation and server business logic. Successful redirect-based actions return {ok:true,path}; set completion returns actual set and XP. 401 unauthorized, 403 forbidden, 409 onboarding/unavailable, 422 validation and 429 throttled. No automatic retry for writes.

CI runs Laravel mobile contract/dashboard tests, Android unit tests and lint before publishing APK. Production signing requires persistent Actions secrets FITBAKES_KEYSTORE_B64, FITBAKES_KEYSTORE_PASSWORD, FITBAKES_KEY_ALIAS, FITBAKES_KEY_PASSWORD. Without secrets the preview uses a separate debug package. Android asks the user before sideloading a newer signed release. Keep signing material private.

Eight agent role configurations are in .claude/agents. Device QA, live API verification and production deployment are separate from CI checks.

Training-first loop: Home uses server-selected training action (resume active across dates, start today's planned/paused workout, or choose). Train shows active first, planned next, a multi-exercise builder, then completed history. Live view shows the next unlogged set, optional rest timer, server-confirmed inline feedback and completed workout summary. Other RPG features are optional.

Live training: the Android APK bundles the existing public/images/exercises GIF and PNG assets (approximately 55 MB uncompressed) and exports movement cues from the web's exerciseDemos.js at build time using Node.js. No separate animation library or storage service. Exercise demonstrations honor reduced motion by default. Rep counter is manual, not camera/sensor based; active set timer supports start/pause/resume/reset, and overall workout timer uses server started_at. Only explicitly saved sets update the shared Laravel database. The timers are local UI state, not a new server timer schema.
