package com.elvisgastelum.einkpomodoro.notification

import com.elvisgastelum.einkpomodoro.di.AppContainer

/*
 * Collaborators of this package are built here from the AppContainer base pieces, because di/ is
 * final and never edited by later stories.
 */

/** Builder for the ongoing timer notification. */
fun ongoingNotificationBuilder(container: AppContainer) =
    OngoingNotificationBuilder(container.applicationContext)

/** Creates the notification channels; safe to call repeatedly. */
fun ensureNotificationChannels(container: AppContainer) =
    NotificationChannels.ensureCreated(container.applicationContext)
