# Releasing

This document describes how versions are set, how release tags are named, and how release APKs are signed.

## Version scheme

Versions live in `app/build.gradle.kts`, inside `defaultConfig`:

- `versionName` is a semantic version `MAJOR.MINOR.PATCH` (currently `0.1.0`).
- `versionCode` is a positive integer that increases by 1 with every published release. It is never reused and never decreased (currently `1`).

Both values change together, in one commit, before the release is tagged.

## Tag format

Release tags are `vX.Y.Z`, exactly `v` followed by the `versionName` (for example `v0.1.0`). Tags are annotated and point at the commit on `main` that sets that version. Tags are created by the maintainer only.

## Release signing

The keystore and its properties file live outside the repository and are never committed. `.gitignore` ignores `keystore.properties`, `*.jks` and `*.keystore`, but keep the files outside the project tree anyway.

The path to the properties file is given by the Gradle property `releaseSigningProperties` or by the environment variable `RELEASE_SIGNING_PROPERTIES`. The Gradle property wins if both are set; an empty value counts as unset. Use an absolute path: a relative path resolves against the `app/` module directory.

```sh
./gradlew assembleRelease -PreleaseSigningProperties=/Users/you/.config/eink-pomodoro/signing.properties
```

To avoid passing the flag every time, set the property in `~/.gradle/gradle.properties`. Never put it in the project's `gradle.properties`.

Example properties file:

```properties
storeFile=/absolute/path/outside/repo/release.jks
storePassword=changeme-store
keyAlias=release-key
keyPassword=changeme-key
```

- `storeFile` may be an absolute path or a path relative to the properties file's directory.
- `~` is not expanded, so write full paths.

Build behavior:

- Property and variable unset: the release build is unsigned and produces `app-release-unsigned.apk`. CI builds this variant.
- Set, but the file does not exist: Gradle logs a warning and the release build is unsigned.
- Set and the file exists, but a key is missing (`storeFile`, `storePassword`, `keyAlias` or `keyPassword`): the build fails and names the missing keys.

A signed build writes `app/build/outputs/apk/release/app-release.apk`. Verify the signature and certificate with:

```sh
apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
```

Create a keystore once, outside the repository:

```sh
keytool -genkeypair -v -keystore <path outside repo>/release.jks -keyalg RSA -keysize 4096 -validity 10000 -alias <alias>
```

Keep a backup of the keystore and its passwords in a safe place. If the keystore is lost, future updates cannot be installed over existing installs signed with it.
