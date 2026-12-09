package com.example.chat.ui

import com.example.chat.Track

/**
 * Локальный «умный» поиск по медиатеке.
 *
 * Понимает:
 *  - «как у <исполнитель>», «в стиле <исполнитель>», «похожее на <исполнитель>»;
 *  - настроение: «спокойное», «грустное», «весёлое», «для ночи», «про любовь»;
 *  - длину: «короткое», «длинное».
 *
 * Работает только по метаданным (название, исполнитель, альбом), без интернета.
 */
object SmartSearch {

    private val likeIntent = Regex(
        """(?:как у|як у|похожее на|похожие на|похожая на|похож на|схоже на|схожі на|в стиле|в стилі|типа|like)\s+(.+)"""
    )

    private data class Mood(val triggers: List<String>, val words: List<String>)

    private val moods = listOf(
        Mood(
            triggers = listOf("спокой", "спокійн", "тих", "медля", "calm", "soft"),
            words = listOf(
                "спокой", "спокійн", "тих", "нежн", "ніжн", "люб", "love", "calm", "soft",
                "dream", "сон", "луна", "місяц", "piano", "acoustic", "роман", "romance",
                "медля", "slow", "lullaby", "колыбель", "колиск"
            )
        ),
        Mood(
            triggers = listOf("груст", "сумн", "печаль", "тоск", "sad", "cry"),
            words = listOf(
                "груст", "сумн", "печаль", "слез", "сльоз", "боль", "біль", "прощай",
                "прощав", "одинок", "самот", "sad", "cry", "tears", "lonely", "alone",
                "холод", "осень", "осін", "дожд", "дощ", "rain", "потер", "втрат"
            )
        ),
        Mood(
            triggers = listOf("весел", "радост", "танц", "праздн", "свят", "happy", "dance", "party"),
            words = listOf(
                "весел", "радіс", "танц", "праздн", "свят", "happy", "dance", "party",
                "sun", "солн", "сонц", "лето", "літо", "summer", "друж", "jump", "прыг", "стриб"
            )
        ),
        Mood(
            triggers = listOf("энерг", "енерг", "быстр", "швидк", "драйв", "power", "fast"),
            words = listOf(
                "энерг", "енерг", "быстр", "швидк", "драйв", "rock", "рок", "phonk",
                "remix", "dance", "drum", "bass", "power", "fire", "огон", "вогн"
            )
        ),
        Mood(
            triggers = listOf("ноч", "ніч", "night"),
            words = listOf(
                "ноч", "ніч", "night", "луна", "місяц", "moon", "сон", "dream", "dark",
                "тьма", "темн", "звезд", "зірк", "star"
            )
        ),
        Mood(
            triggers = listOf("любов", "кохан", "love"),
            words = listOf("люб", "love", "сердц", "серц", "heart", "kiss", "поцел", "цілу")
        ),
        Mood(
            triggers = listOf("дожд", "дощ", "rain", "осен", "осін", "autumn"),
            words = listOf("дожд", "дощ", "rain", "осен", "осін", "autumn", "груст", "сумн", "sad")
        )
    )

    private val shortTriggers = listOf("коротк", "короткое", "короткие", "short")
    private val longTriggers = listOf("длинн", "длинное", "длинные", "долг", "long")

    private val stopWords = setOf(
        "что", "нибудь", "хочу", "послушать", "включи", "дай", "мне", "пожалуйста",
        "треки", "трек", "музыку", "музыка", "песню", "песни", "что-то", "что-нибудь",
        "щось", "послухати", "увімкни", "мені", "будь", "ласка", "пісню", "пісні",
        "музику", "треки", "трек", "something", "want", "listen", "play", "some",
        "music", "song", "please", "the", "a", "an", "и", "в", "на", "для", "of", "to"
    )

    fun search(tracks: List<Track>, query: String): List<Track> {
        val q = normalize(query)
        if (q.isBlank()) return emptyList()

        likeIntent.find(q)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() }?.let { artistQuery ->
            val byArtist = tracks.filter { track ->
                val artist = normalize(track.artist)
                artist.isNotBlank() && (artist.contains(artistQuery) || artistQuery.contains(artist))
            }.sortedWith(compareBy({ it.artist.lowercase() }, { it.name.lowercase() }))
            if (byArtist.isNotEmpty()) return byArtist
            return generalSearch(tracks, artistQuery)
        }

        if (shortTriggers.any { q.contains(it) }) {
            return tracks.filter { it.duration in 1..150 }.sortedBy { it.duration }
        }
        if (longTriggers.any { q.contains(it) }) {
            return tracks.filter { it.duration >= 300 }.sortedByDescending { it.duration }
        }

        val matchedMoods = moods.filter { mood -> mood.triggers.any { q.contains(it) } }
        if (matchedMoods.isNotEmpty()) {
            val words = matchedMoods.flatMap { it.words }.distinct()
            val scored = tracks.mapNotNull { track ->
                val title = normalize(track.name)
                val artist = normalize(track.artist)
                val album = normalize(track.album)
                var score = 0
                for (word in words) {
                    if (title.contains(word)) score += 3
                    if (artist.contains(word)) score += 2
                    if (album.contains(word)) score += 1
                }
                if (score > 0) track to score else null
            }.sortedWith(
                compareByDescending<Pair<Track, Int>> { it.second }
                    .thenBy { it.first.artist.lowercase() }
                    .thenBy { it.first.name.lowercase() }
            ).map { it.first }
            if (scored.isNotEmpty()) return scored
        }

        return generalSearch(tracks, q)
    }

    private fun generalSearch(tracks: List<Track>, query: String): List<Track> {
        val q = normalize(query)
        val rawTokens = q.split(' ').filter { it.isNotBlank() }
        var tokens = rawTokens.filter { it.length > 1 && it !in stopWords }
        if (tokens.isEmpty()) tokens = rawTokens
        if (tokens.isEmpty()) return emptyList()

        return tracks.mapNotNull { track ->
            val title = normalize(track.name)
            val artist = normalize(track.artist)
            val album = normalize(track.album)
            val all = "$title $artist $album"
            if (!tokens.all { all.contains(it) }) return@mapNotNull null
            var score = 0
            for (token in tokens) {
                if (title.contains(token)) score += 3
                if (artist.contains(token)) score += 2
                if (album.contains(token)) score += 1
            }
            track to score
        }.sortedWith(
            compareByDescending<Pair<Track, Int>> { it.second }
                .thenBy { it.first.artist.lowercase() }
                .thenBy { it.first.name.lowercase() }
        ).map { it.first }
    }

    private fun normalize(value: String): String =
        value.lowercase()
            .replace('ё', 'е')
            .replace('ї', 'і')
            .replace('є', 'е')
            .replace('ґ', 'г')
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()
}
