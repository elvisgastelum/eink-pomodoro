package com.elvisgastelum.einkpomodoro.data.db

/** Phase of a pomodoro cycle a session record belongs to. Persisted by [name]. */
enum class SessionPhase { WORK, SHORT_BREAK, LONG_BREAK }

/** How a session ended. Persisted by [name]. */
enum class SessionStatus { COMPLETED, SKIPPED, RESET, MISSED }
