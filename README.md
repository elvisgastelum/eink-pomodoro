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

The release APK is unsigned when no `keystore.properties` file exists.

## License

MIT, see [LICENSE](LICENSE).
