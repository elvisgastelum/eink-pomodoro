package com.elvisgastelum.einkpomodoro.ui.timer

import com.elvisgastelum.einkpomodoro.ui.designsystem.components.monogramLetters

/**
 * Two-letter monograms for [labels], unique within the list (compared case-insensitively) and in
 * the same order.
 *
 * Each label starts with [monogramLetters]. When an earlier label already took those letters, the
 * label's uppercased first letter is paired with the first later letter of the label (lowercase,
 * letters only, scanned in order) that makes the pair unique. If no letter does, the plain
 * [monogramLetters] are kept.
 */
internal fun uniqueMonograms(labels: List<String>): List<String> {
    val taken = mutableSetOf<String>()
    return labels.map { label ->
        val plain = monogramLetters(label)
        var pick = plain
        if (plain.lowercase() in taken) {
            val letters = label.filter { it.isLetter() }
            if (letters.isNotEmpty()) {
                val first = letters[0].uppercaseChar()
                val alternative = letters.drop(1)
                    .map { "$first${it.lowercaseChar()}" }
                    .firstOrNull { it.lowercase() !in taken }
                if (alternative != null) pick = alternative
            }
        }
        taken += pick.lowercase()
        pick
    }
}
