package app.olauncher.helper

import java.text.Normalizer

private val diacriticsRegex = Regex("\\p{InCombiningDiacriticalMarks}+")
private val separatorsRegex = Regex("[-_+,.`'\\s\\p{Z}]")

/**
 * True if [appLabel] matches [query] for the app-drawer search: either a plain
 * case-insensitive substring match, or a match once both sides are normalised
 * (diacritics stripped, separator characters removed) — e.g. "cafe" matches
 * "Café", and "googlemaps" matches "Google Maps".
 */
fun appLabelMatches(appLabel: String, query: CharSequence): Boolean {
    if (appLabel.contains(query.trim(), true)) return true
    val normalizedQuery = query.normalizeForSearch()
    return normalizedQuery.isNotEmpty() && appLabel.normalizeForSearch().contains(normalizedQuery, true)
}

private fun CharSequence.normalizeForSearch(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD)
        .replace(diacriticsRegex, "")
        .replace(separatorsRegex, "")

private val wordSeparatorsRegex = Regex("[\\s\\p{Z}-]+")

/**
 * True if [query] is the start of any word in a contact's [name], also across words:
 * "dub", "anna d" and "annad" all match "Anna Dubois". Single letters never match,
 * they would list half the address book.
 */
fun contactNameMatches(name: String, query: CharSequence): Boolean {
    val normalizedQuery = query.normalizeForSearch()
    if (normalizedQuery.length < 2) return false
    val words = name.trim().split(wordSeparatorsRegex)
    return words.indices.any { index ->
        words.drop(index).joinToString("").normalizeForSearch().startsWith(normalizedQuery, true)
    }
}

/** The letter an app is listed under in the A–Z index: "Ärzte" is under A, "1Password" under #. */
fun indexLetter(label: String): String {
    val first = label.trim().normalizeForSearch().firstOrNull()?.uppercaseChar()
    return if (first != null && first.isLetter()) first.toString() else "#"
}
