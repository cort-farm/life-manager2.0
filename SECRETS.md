# Files that stay in git

`app/google-services.json` and `debug.keystore` are tracked on purpose. The APK is built by GitHub Actions and downloaded from there, so a clean runner has to find both files in the checkout.

- `debug.keystore` is the standard Android debug signing key (alias `androiddebugkey`, password `android`). It is not a secret: it signs debug builds only, and anyone can generate an identical one. `app/build.gradle.kts` reads it from the repo root.
- `app/google-services.json` holds the Firebase client configuration, including a client API key. A Firebase client API key identifies the project and is public by design; it is protected by the Firestore rules and by the app's package name and signing certificate, not by being hidden. It is not a server key and must never be used as one.

Release signing needs no committed key: it reads `KEYSTORE_PATH`, `STORE_PASSWORD` and `KEY_PASSWORD` from the environment. Real release keys, service-account JSON and any server-side Firebase credentials must never be committed, which is why `*.jks` is ignored.
