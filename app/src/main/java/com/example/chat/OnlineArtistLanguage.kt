package com.example.chat

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/**
 * Онлайн-определение страны/языка исполнителя через Wikidata.
 *
 * Один SPARQL-запрос обрабатывает сразу пачку исполнителей, поэтому библиотека
 * не делает десятки запросов. Результаты (включая «нейтрально») кэшируются.
 */
object OnlineArtistLanguage {
    private const val PREFS = "online_artist_languages"
    private const val KEY_VERSION = "__version"
    private const val VERSION = 1
    private const val ENDPOINT = "https://query.wikidata.org/sparql"
    private const val BATCH_SIZE = 20
    private const val DEEZER_API = "https://api.deezer.com"
    private const val PREFS_TRIED = "online_deezer_tried"

    private const val CODE_RU = "ru"
    private const val CODE_UK = "uk"
    private const val CODE_NEUTRAL = "neutral"

    private val RU_NATIONALITY = listOf("российск", "русск", "russian")
    private val UK_NATIONALITY = listOf("украинск", "українськ", "ukrainian")

    private val RU_COUNTRY = listOf("россия", "российск", "russia", "рсфср", "russian")
    private val UK_COUNTRY = listOf("украина", "українськ", "украинск", "ukraine", "ukrainian")

    private val MUSIC_WORDS = listOf(
        "певец", "певиц", "музыкант", "рэпер", "репер", "групп", "коллектив",
        "композитор", "песенник", "вокалист", "гитарист", "диджей", "ди-джей",
        "исполнител", "музыкальн", "хип-хоп", "рок-групп", "поп-групп",
        "співак", "співач", "музикант", "гурт", "колектив", "композитор",
        "вокаліст", "гітарист", "діджей", "виконав", "музичн", "хіп-хоп",
        "singer", "musician", "rapper", "band", "group", "composer", "vocalist",
        "guitarist", "songwriter", "record producer", "musical", "duo", "trio", "dj"
    )

    private data class Candidate(
        val label: String,
        val description: String,
        val countries: MutableSet<String> = mutableSetOf(),
        val origins: MutableSet<String> = mutableSetOf(),
        val occupations: MutableSet<String> = mutableSetOf()
    )

    fun loadCached(context: Context): Map<String, TrackLanguage> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getInt(KEY_VERSION, 0) != VERSION) {
            prefs.edit().clear().putInt(KEY_VERSION, VERSION).apply()
            return emptyMap()
        }
        val result = HashMap<String, TrackLanguage>()
        for ((key, value) in prefs.all) {
            if (key == KEY_VERSION || value !is String) continue
            when (value) {
                CODE_RU -> result[key] = TrackLanguage.RUSSIAN
                CODE_UK -> result[key] = TrackLanguage.UKRAINIAN
                CODE_NEUTRAL -> result[key] = TrackLanguage.NEUTRAL
            }
        }
        return result
    }

    private fun save(context: Context, values: Map<String, TrackLanguage>) {
        if (values.isEmpty()) return
        val editor = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        for ((key, language) in values) {
            val code = when (language) {
                TrackLanguage.RUSSIAN -> CODE_RU
                TrackLanguage.UKRAINIAN -> CODE_UK
                TrackLanguage.NEUTRAL -> CODE_NEUTRAL
            }
            editor.putString(key, code)
        }
        editor.apply()
    }

    /** Ключи, для которых уже спрашивали язык у Deezer. */
    fun isDeezerTried(context: Context, key: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS_TRIED, Context.MODE_PRIVATE)
        return prefs.getStringSet("tried", emptySet())?.contains(key) == true
    }

    fun markDeezerTried(context: Context, key: String) {
        val prefs = context.getSharedPreferences(PREFS_TRIED, Context.MODE_PRIVATE)
        val set = prefs.getStringSet("tried", emptySet())?.toMutableSet() ?: mutableSetOf()
        set.add(key)
        prefs.edit().putStringSet("tried", set).apply()
    }

    /**
     * Дополнительный резолвер для исполнителей, которые Wikidata не смог классифицировать:
     * берём топ-треки исполнителя с Deezer и определяем язык по названиям.
     * Возвращает только обновления (языки ru/uk).
     */
    fun lookupViaDeezer(context: Context, displayNames: List<String>): Map<String, TrackLanguage> {
        val cached = loadCached(context)
        val toProcess = LinkedHashMap<String, String>()
        for (name in displayNames) {
            val key = normalizeArtistName(name)
            if (key.isBlank()) continue
            if (isDeezerTried(context, key)) continue
            val cachedLang = cached[key]
            if (cachedLang != null && cachedLang != TrackLanguage.NEUTRAL) continue
            toProcess.putIfAbsent(key, repairMojibake(name).trim())
        }
        if (toProcess.isEmpty()) return emptyMap()

        val result = HashMap<String, TrackLanguage>()
        val entries = toProcess.entries.toList()
        for ((index, entry) in entries.withIndex()) {
            if (index > 0) {
                try {
                    Thread.sleep(300)
                } catch (_: InterruptedException) {
                    break
                }
            }
            val lang = queryDeezerArtist(entry.value) ?: continue
            markDeezerTried(context, entry.key)
            if (lang != TrackLanguage.NEUTRAL) result[entry.key] = lang
        }
        if (result.isNotEmpty()) save(context, result)
        return result
    }

    /** Ищет исполнителя на Deezer и определяет язык по его топ-трекам. null — нет данных. */
    private fun queryDeezerArtist(name: String): TrackLanguage? {
        val searchUrl = DEEZER_API + "/search/artist?q=" + URLEncoder.encode(name, "UTF-8") + "&limit=1"
        val searchJson = try {
            JSONObject(httpGet(searchUrl))
        } catch (_: Exception) {
            return null
        }
        val searchData = searchJson.optJSONArray("data") ?: return null
        if (searchData.length() == 0) return null
        val artistId = searchData.optJSONObject(0)?.optString("id")?.takeIf { it.isNotBlank() } ?: return null
        val topUrl = DEEZER_API + "/artist/" + artistId + "/top?limit=30"
        val topJson = try {
            JSONObject(httpGet(topUrl))
        } catch (_: Exception) {
            return null
        }
        val topData = topJson.optJSONArray("data") ?: return null
        var ukrainian = 0
        var russian = 0
        for (i in 0 until topData.length()) {
            val item = topData.optJSONObject(i) ?: continue
            val title = item.optString("title").trim()
            if (title.isEmpty()) continue
            when (detectTextLanguage(title)) {
                TrackLanguage.UKRAINIAN -> ukrainian++
                TrackLanguage.RUSSIAN -> russian++
                else -> {}
            }
        }
        return when {
            ukrainian > russian -> TrackLanguage.UKRAINIAN
            russian > ukrainian -> TrackLanguage.RUSSIAN
            else -> TrackLanguage.NEUTRAL
        }
    }

    /**
     * Ищет исполнителей в Wikidata. Возвращает найденные значения по нормализованным
     * именам. Исполнители, для которых запрос прошёл, но ничего не нашлось, получают
     * NEUTRAL. При сетевой ошибке имя в результат не попадает.
     */
    fun lookupAndCache(context: Context, displayNames: List<String>): Map<String, TrackLanguage> {
        val cached = loadCached(context)
        val pending = LinkedHashMap<String, String>()
        for (name in displayNames) {
            val key = normalizeArtistName(name)
            if (key.isBlank() || cached.containsKey(key) || pending.containsKey(key)) continue
            pending[key] = repairMojibake(name).trim()
        }
        if (pending.isEmpty()) return emptyMap()

        val result = LinkedHashMap<String, TrackLanguage>()
        val entries = pending.entries.toList()
        var firstBatch = true
        for (batch in entries.chunked(BATCH_SIZE)) {
            if (!firstBatch) {
                try {
                    Thread.sleep(1200)
                } catch (_: InterruptedException) {
                    return result
                }
            }
            firstBatch = false
            val names = batch.map { it.value }
            val resolved = try {
                queryBatch(names)
            } catch (_: Exception) {
                null
            } ?: continue

            for ((key, displayName) in batch) {
                result[key] = resolved[displayName] ?: TrackLanguage.NEUTRAL
            }
        }
        save(context, result)
        return result
    }

    private fun queryBatch(names: List<String>): Map<String, TrackLanguage> {
        val values = names.joinToString(" ") { '"' + escapeLiteral(it) + '"' }
        val query = """
            SELECT ?search ?item ?itemLabel ?descRu ?descUk ?descEn ?countryLabel ?originLabel ?occupationLabel WHERE {
              VALUES ?search { $values }
              SERVICE wikibase:mwapi {
                bd:serviceParam wikibase:api "EntitySearch" .
                bd:serviceParam wikibase:endpoint "www.wikidata.org" .
                bd:serviceParam mwapi:search ?search .
                bd:serviceParam mwapi:language "ru" .
                ?item wikibase:apiOutputItem mwapi:item .
              }
              OPTIONAL { ?item schema:description ?descRu . FILTER(LANG(?descRu) = "ru") }
              OPTIONAL { ?item schema:description ?descUk . FILTER(LANG(?descUk) = "uk") }
              OPTIONAL { ?item schema:description ?descEn . FILTER(LANG(?descEn) = "en") }
              OPTIONAL { ?item wdt:P27 ?country . }
              OPTIONAL { ?item wdt:P495 ?origin . }
              OPTIONAL { ?item wdt:P106 ?occupation . }
              SERVICE wikibase:label { bd:serviceParam wikibase:language "ru,uk,en". }
            }
            LIMIT 700
        """.trimIndent()
        val url = ENDPOINT + "?format=json&query=" + URLEncoder.encode(query, "UTF-8")
        val json = JSONObject(httpGet(url))
        val bindings = json.optJSONObject("results")?.optJSONArray("bindings") ?: JSONArray()
        val bySearch = LinkedHashMap<String, LinkedHashMap<String, Candidate>>()

        for (i in 0 until bindings.length()) {
            val row = bindings.optJSONObject(i) ?: continue
            val search = row.optJSONObject("search")?.optString("value") ?: continue
            val itemUrl = row.optJSONObject("item")?.optString("value") ?: continue
            if (search.isBlank() || itemUrl.isBlank()) continue
            val itemKey = itemUrl.substringAfterLast('/')
            val map = bySearch.getOrPut(search) { LinkedHashMap() }
            val candidate = map.getOrPut(itemKey) {
                Candidate(
                    label = row.optJSONObject("itemLabel")?.optString("value").orEmpty(),
                    description = row.optJSONObject("descRu")?.optString("value").orEmpty()
                        .ifBlank { row.optJSONObject("descUk")?.optString("value").orEmpty() }
                        .ifBlank { row.optJSONObject("descEn")?.optString("value").orEmpty() }
                )
            }
            row.optJSONObject("countryLabel")?.optString("value")?.takeIf { it.isNotBlank() }?.let { candidate.countries.add(it) }
            row.optJSONObject("originLabel")?.optString("value")?.takeIf { it.isNotBlank() }?.let { candidate.origins.add(it) }
            row.optJSONObject("occupationLabel")?.optString("value")?.takeIf { it.isNotBlank() }?.let { candidate.occupations.add(it) }
        }

        val result = HashMap<String, TrackLanguage>()
        for (name in names) {
            val candidates = bySearch[name]?.values?.toList().orEmpty()
            result[name] = resolveOne(name, candidates)
        }
        return result
    }

    private fun resolveOne(search: String, candidates: List<Candidate>): TrackLanguage {
        val classified = candidates.mapNotNull { candidate ->
            val language = candidateLanguage(candidate) ?: return@mapNotNull null
            candidate to (language to score(search, candidate))
        }
        if (classified.isEmpty()) return TrackLanguage.NEUTRAL
        val bestScore = classified.maxOf { it.second.second }
        if (bestScore < 40) return TrackLanguage.NEUTRAL
        val bestLanguages = classified
            .filter { it.second.second == bestScore }
            .map { it.second.first }
            .toSet()
        return if (bestLanguages.size == 1) bestLanguages.first() else TrackLanguage.NEUTRAL
    }

    private fun candidateLanguage(candidate: Candidate): TrackLanguage? {
        val description = candidate.description.lowercase(Locale.ROOT)
        val occupations = candidate.occupations.joinToString(" ").lowercase(Locale.ROOT)
        val isMusic = MUSIC_WORDS.any { description.contains(it) } ||
            MUSIC_WORDS.any { occupations.contains(it) }
        if (!isMusic) return null

        val hasRu = RU_NATIONALITY.any { description.contains(it) }
        val hasUk = UK_NATIONALITY.any { description.contains(it) }
        if (hasUk && !hasRu) return TrackLanguage.UKRAINIAN
        if (hasRu && !hasUk) return TrackLanguage.RUSSIAN
        if (hasRu && hasUk) return null

        val countryText = (candidate.countries + candidate.origins)
            .joinToString(" ").lowercase(Locale.ROOT)
        val countryRu = RU_COUNTRY.any { countryText.contains(it) }
        val countryUk = UK_COUNTRY.any { countryText.contains(it) }
        if (countryUk && !countryRu) return TrackLanguage.UKRAINIAN
        if (countryRu && !countryUk) return TrackLanguage.RUSSIAN
        return null
    }

    private fun score(search: String, candidate: Candidate): Int {
        val searchName = normalizeArtistName(search)
        val label = normalizeArtistName(candidate.label)
        var result = 40 // исполнитель уже подошёл по описанию/занятиям
        if (searchName.isNotBlank() && label.isNotBlank()) {
            when {
                label == searchName -> result += 60
                label.contains(searchName) || searchName.contains(label) -> result += 30
                else -> {
                    val searchTokens = searchName.split(' ').filter { it.length >= 3 }.toSet()
                    val labelTokens = label.split(' ').filter { it.length >= 3 }.toSet()
                    if (searchTokens.any { it in labelTokens }) result += 15
                }
            }
        }
        if (candidate.description.isNotBlank()) result += 5
        return result
    }

    private fun escapeLiteral(value: String): String =
        value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ").replace("\r", " ")

    private fun httpGet(urlString: String): String {
        val connection = URL(urlString).openConnection() as HttpURLConnection
        connection.requestMethod = "GET"
        connection.connectTimeout = 10_000
        connection.readTimeout = 30_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "BADPLAYER/1.1 (Android local music player)")
        connection.setRequestProperty("Accept", "application/sparql-results+json")
        try {
            val code = connection.responseCode
            if (code != 200) throw IOException("HTTP $code")
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
