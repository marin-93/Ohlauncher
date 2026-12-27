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

/** The normalised name from each of its words on: "Anna Dubois" gives "annadubois" and "dubois". */
fun contactSearchKeys(name: String): List<String> {
    val words = name.trim().split(wordSeparatorsRegex)
    return words.indices.map { words.drop(it).joinToString("").normalizeForSearch() }.filter { it.isNotEmpty() }
}

/**
 * True if [query] is the start of any word in a contact's name, also across words:
 * "dub", "anna d" and "annad" all match "Anna Dubois". Single letters never match,
 * they would list half the address book.
 */
fun contactMatches(searchKeys: List<String>, query: CharSequence): Boolean {
    val normalizedQuery = query.normalizeForSearch()
    return normalizedQuery.length >= 2 && searchKeys.any { it.startsWith(normalizedQuery, true) }
}

/** The letter an app is listed under in the A–Z index: "Ärzte" is under A, "1Password" under #. */
fun indexLetter(label: String): String {
    val first = label.trim().normalizeForSearch().firstOrNull()?.uppercaseChar()
    return if (first != null && first.isLetter()) first.toString() else "#"
}
