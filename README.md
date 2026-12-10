<img src="assets/icon.svg" width="64" height="64" alt="">

# eink-pomodoro

Created in [T3 Code](https://t3.codes).

## Build

Requirements:

- JDK 17
- Android SDK, platform 36. Set `ANDROID_HOME` or add `sdk.dir` to `local.properties`.

Commands:

```sh
./gradlew assembleDebug assembleRelease
./gradlew lint testDebugUnitTest
```

Release signing is optional. The signing properties file and keystore live outside the repository; pass the properties file path with the Gradle property `releaseSigningProperties` or the environment variable `RELEASE_SIGNING_PROPERTIES` (the Gradle property wins). When neither is set, or the file does not exist, the release APK is unsigned; a file missing any of `storeFile`, `storePassword`, `keyAlias` or `keyPassword` fails the build. See [docs/RELEASING.md](docs/RELEASING.md).

## License

MIT, see [LICENSE](LICENSE).
