package com.elvisgastelum.einkpomodoro.ui.stats

import com.elvisgastelum.einkpomodoro.data.stats.StatsRepository
import com.elvisgastelum.einkpomodoro.di.AppContainer
import com.elvisgastelum.einkpomodoro.domain.timer.ZoneProvider

/*
 * Collaborators of this package are built here from the AppContainer base pieces, because di/ is
 * final and never edited by later stories.
 */

/** Stats repository wired to the real session and label stores, the app clock and system zone. */
fun statsRepository(container: AppContainer): StatsRepository =
    StatsRepository(container.sessionDao, container.labelDao, container.clock, ZoneProvider.SYSTEM)
