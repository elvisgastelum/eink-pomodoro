package com.elvisgastelum.einkpomodoro.domain.timer

/** How the user picked the label of a work session at start. Breaks never carry a label. */
sealed interface LabelChoice {

    /** No choice was made: work takes the default label (the last-used one), if any. */
    data object Default : LabelChoice

    /** An explicit "no label": work records no label even when a default label exists. */
    data object None : LabelChoice

    /** An explicit label; it also becomes the new last-used label. */
    data class Chosen(val labelId: Long) : LabelChoice
}
