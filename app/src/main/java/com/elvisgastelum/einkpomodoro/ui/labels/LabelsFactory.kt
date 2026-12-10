package com.elvisgastelum.einkpomodoro.ui.labels

import com.elvisgastelum.einkpomodoro.data.labels.LabelRepository
import com.elvisgastelum.einkpomodoro.di.AppContainer

/** Builds the labels screen's repository from the container's base pieces. */
internal fun labelRepository(container: AppContainer): LabelRepository =
    LabelRepository(container.labelDao, container.clock)
