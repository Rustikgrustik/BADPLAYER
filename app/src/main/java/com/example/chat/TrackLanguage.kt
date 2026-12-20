package com.example.chat

import java.text.Normalizer
import java.util.Locale

/**
 * Язык трека для фильтрации библиотеки.
 *
 * Украинский определяется по буквам і/ї/є/ґ, русский — по ы/э/ё/ъ.
 * Треки без таких букв (английские, инструментальные, нейтральные) видны всегда,
 * пока исполнитель не определён через интернет.
 */
enum class TrackLanguage { RUSSIAN, UKRAINIAN, NEUTRAL }

private val UKRAINIAN_LETTERS = "іїєґІЇЄҐ".toSet()
private val RUSSIAN_LETTERS = "ыэёъЫЭЁЪ".toSet()
private val WORD_SPLIT = Regex("[^\\p{L}\\p{M}]+")

// Слова-маркеры на случай, когда букв-маркеров в названии нет.
private val UKRAINIAN_WORDS = setOf(
    "що", "цей", "ця", "ці", "україна", "українська", "український", "українські",
    "пісня", "мова", "кохання", "немає", "серце", "ніч"
)
private val RUSSIAN_WORDS = setOf(
    "это", "этот", "эта", "эти", "что", "привет", "любовь", "песня",
    "русский", "россия", "очень", "только", "через", "который", "ещё", "еще"
)

/** Чинит кракозябры вида «ÄåÄþËÿ» → «ДиДюЛя». */
fun repairMojibake(text: String): String {
    if (text.isEmpty()) return text
    if (text.any { it in '\u0400'..'\u04FF' }) return text
    if (text.none { it.code in 0x80..0xFF }) return text
    return try {
        val decoded = String(text.toByteArray(Charsets.ISO_8859_1), charset("windows-1251"))
        if (decoded.any { it in '\u0400'..'\u04FF' }) decoded else text
    } catch (_: Exception) {
        text
    }
}

private fun scoreText(text: String, weight: Int): Pair<Int, Int> {
    if (text.isBlank()) return 0 to 0
    val fixed = repairMojibake(text)
    var ukrainian = 0
    var russian = 0
    for (ch in fixed) {
        when (ch) {
            in UKRAINIAN_LETTERS -> ukrainian++
            in RUSSIAN_LETTERS -> russian++
        }
    }
    for (word in fixed.lowercase(Locale.ROOT).split(WORD_SPLIT)) {
        if (word in UKRAINIAN_WORDS) ukrainian += 3
        if (word in RUSSIAN_WORDS) russian += 3
    }
    return ukrainian * weight to russian * weight
}

fun detectTextLanguage(text: String): TrackLanguage {
    val (ukrainian, russian) = scoreText(text, 1)
    return when {
        ukrainian > russian -> TrackLanguage.UKRAINIAN
        russian > ukrainian -> TrackLanguage.RUSSIAN
        else -> TrackLanguage.NEUTRAL
    }
}

fun detectTrackLanguage(track: Track): TrackLanguage {
    var ukrainian = 0
    var russian = 0
    for ((text, weight) in listOf(
        track.name to 3,
        track.artist to 2,
        track.album to 1,
        track.fileName to 1
    )) {
        val (u, r) = scoreText(text, weight)
        ukrainian += u
        russian += r
    }
    return when {
        ukrainian > russian -> TrackLanguage.UKRAINIAN
        russian > ukrainian -> TrackLanguage.RUSSIAN
        else -> TrackLanguage.NEUTRAL
    }
}

fun normalizeArtistName(name: String): String {
    val fixed = repairMojibake(name)
    val noMarks = Normalizer.normalize(fixed, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
    return noMarks.lowercase(Locale.ROOT)
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
}

/** Основной исполнитель без «feat.», «&», «×» и перечислений через запятую. */
fun primaryArtistName(name: String): String {
    var value = repairMojibake(name).trim()
    value = value.replace(Regex("(?i)\\s+(?:feat\\.?|ft\\.?|featuring)\\s+.*$"), "")
    value = value.replace(Regex("\\s*[×]\\s*.*$"), "")
    value = value.replace(Regex("(?i)\\s+[xх]\\s+.*$"), "")
    value = value.replace(Regex("\\s*[,;]\\s*.*$"), "")
    value = value.replace(Regex("(?i)\\s*&\\s*.*$"), "")
    return value.trim().ifBlank { repairMojibake(name).trim() }
}

fun isUnknownArtist(name: String): Boolean {
    val value = normalizeArtistName(name)
    return value.isBlank() || value == "unknown" || value == "unknown artist" ||
        value == "неизвестный исполнитель" || value == "невідомий виконавець"
}

fun artistLookupKeys(name: String): List<String> {
    val keys = linkedSetOf<String>()
    val full = normalizeArtistName(name)
    if (full.isNotBlank()) keys.add(full)
    val primary = normalizeArtistName(primaryArtistName(name))
    if (primary.isNotBlank()) keys.add(primary)
    return keys.toList()
}

fun detectTrackLanguage(track: Track, artistLanguages: Map<String, TrackLanguage>): TrackLanguage {
    val local = detectTrackLanguage(track)
    if (local != TrackLanguage.NEUTRAL) return local
    for (key in artistLookupKeys(track.artist)) {
        val artistLanguage = artistLanguages[key]
        if (artistLanguage != null && artistLanguage != TrackLanguage.NEUTRAL) return artistLanguage
    }
    return TrackLanguage.NEUTRAL
}

/** true, если трек нужно показывать при выбранном языке интерфейса. */
fun isTrackVisibleForLanguage(
    track: Track,
    language: String,
    artistLanguages: Map<String, TrackLanguage> = emptyMap()
): Boolean {
    val trackLanguage = detectTrackLanguage(track, artistLanguages)
    return when (language.lowercase(Locale.ROOT)) {
        "ru" -> trackLanguage != TrackLanguage.UKRAINIAN
        "uk" -> trackLanguage != TrackLanguage.RUSSIAN
        else -> true
    }
}
