# Files that are not in git

Two files are needed by the build and are no longer tracked. They live on the machine that builds the app.

| File | Where it comes from |
| --- | --- |
| `app/google-services.json` | Firebase console -> Project settings -> your Android app -> download `google-services.json`. The build stops at the google-services task without it. |
| `debug.keystore` | The debug signing key, read from the repo root by `app/build.gradle.kts`. If it is missing, recreate it: |

```
keytool -genkeypair -v -keystore debug.keystore -storepass android -keypass android \
  -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
  -dname "CN=Android Debug,O=Android,C=US"
```

Release signing needs no committed key: it reads `KEYSTORE_PATH`, `STORE_PASSWORD` and `KEY_PASSWORD` from the environment.

Both files are still present in older commits. If that matters for the Firebase config, rotate it in the console.
