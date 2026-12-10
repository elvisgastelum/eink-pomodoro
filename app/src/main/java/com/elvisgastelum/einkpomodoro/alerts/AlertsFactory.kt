package com.elvisgastelum.einkpomodoro.alerts

import com.elvisgastelum.einkpomodoro.di.AppContainer
import kotlinx.coroutines.flow.first

/*
 * Collaborators of this package are built here from the AppContainer base pieces, because di/ is
 * final and never edited by later stories.
 */

/** Alerter wired to the real settings, device state, vibrator, chime and notifier. */
fun sessionEndAlerter(container: AppContainer) = SessionEndAlerter(
    settings = { container.settingsRepository.settings.first() },
    device = SystemDeviceAlertState(container.applicationContext),
    vibrator = SystemVibratorCapability(container.applicationContext),
    chime = SystemChimePlayer(container.applicationContext),
    notifier = SessionEndNotifier(container.applicationContext),
)

/** The device vibrator, so settings can show whether vibration is available. */
fun vibratorCapability(container: AppContainer): VibratorCapability =
    SystemVibratorCapability(container.applicationContext)
