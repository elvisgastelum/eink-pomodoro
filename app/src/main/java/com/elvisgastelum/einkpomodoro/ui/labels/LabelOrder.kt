package com.elvisgastelum.einkpomodoro.ui.labels

import com.elvisgastelum.einkpomodoro.data.db.LabelEntity
import java.text.Normalizer
import java.util.Locale

/** Rail letter of the labels whose name does not start with a letter from A to Z or Ñ. */
internal const val OTHER_LABELS_LETTER = "#"

/**
 * [labels] in the Labels screen's A–Z order. Case and accents are ignored ("Éclair" sorts as
 * "eclair"), Ñ is its own letter right after N as in the Spanish alphabet, and names that start
 * with anything else (a digit, a symbol, another script, an emoji) come after Z. Labels whose names
 * compare equal keep their order in [labels]. Only the Labels screen sorts this way: the label pick
 * and the timer keep the repository's creation order.
 */
internal fun sortedByName(labels: List<LabelEntity>): List<LabelEntity> =
    labels.map { it to sortKey(it.name) }
        .sortedWith(compareBy({ letterOf(it.second) == OTHER_LABELS_LETTER }, { it.second }))
        .map { it.first }

/**
 * The rail letter of [name]: its first letter in upper case without accents ("é" is "E"), "Ñ", or
 * [OTHER_LABELS_LETTER] when it does not start with a letter from A to Z or Ñ.
 */
internal fun labelLetter(name: String): String = letterOf(sortKey(name))

/** The first label of each letter in [sorted], which is in [sortedByName] order, with its letter. */
internal fun firstLabelPerLetter(sorted: List<LabelEntity>): List<Pair<String, LabelEntity>> {
    val firsts = LinkedHashMap<String, LabelEntity>()
    for (label in sorted) firsts.putIfAbsent(labelLetter(label.name), label)
    return firsts.map { (letter, label) -> letter to label }
}

private const val COMBINING_TILDE = '̃'

/** Stands for the tilde of ñ in a sort key: above every other character, so "ñ" sorts after "nz". */
private const val N_TILDE = '￿'

/** [name] trimmed, lower case and without accents, except that ñ stays apart from n. */
private fun sortKey(name: String): String {
    val decomposed = Normalizer.normalize(name.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
    return buildString {
        for (char in decomposed) {
            when {
                char == COMBINING_TILDE && lastOrNull() == 'n' -> append(N_TILDE)
                Character.getType(char) == Character.NON_SPACING_MARK.toInt() -> Unit
                else -> append(char)
            }
        }
    }
}

private fun letterOf(sortKey: String): String {
    val first = sortKey.firstOrNull()
    return when {
        first == 'n' && sortKey.getOrNull(1) == N_TILDE -> "Ñ"
        first != null && first in 'a'..'z' -> first.uppercase()
        else -> OTHER_LABELS_LETTER
    }
}
