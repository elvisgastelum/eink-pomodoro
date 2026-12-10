package com.elvisgastelum.einkpomodoro.data.settings

/** Which color scheme the app renders with. */
enum class ThemeMode {
    /** Always the light scheme. This is the default. */
    Light,

    /** Always the dark scheme. */
    Dark,

    /** Follow the system night-mode setting. */
    FollowSystem,
}
