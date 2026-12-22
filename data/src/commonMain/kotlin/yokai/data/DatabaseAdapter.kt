package yokai.data

import app.cash.sqldelight.ColumnAdapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.UpdateStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.util.*

// TODO: Move to yokai.data.DatabaseAdapter

val updateStrategyAdapter = object : ColumnAdapter<UpdateStrategy, Long> {
    private val enumValues by lazy { UpdateStrategy.entries }

    override fun decode(databaseValue: Long): UpdateStrategy =
        enumValues.getOrElse(databaseValue.toInt()) { UpdateStrategy.ALWAYS_UPDATE }

    override fun encode(value: UpdateStrategy): Long = value.ordinal.toLong()
}

val dateAdapter = object : ColumnAdapter<Date, Long> {
    override fun decode(databaseValue: Long): Date = Date(databaseValue)
    override fun encode(value: Date): Long = value.time
}

private const val LIST_OF_STRINGS_SEPARATOR = ", "
val listOfStringsAdapter = object : ColumnAdapter<List<String>, String> {
    override fun decode(databaseValue: String) =
        if (databaseValue.isEmpty()) {
            listOf()
        } else {
            databaseValue.split(LIST_OF_STRINGS_SEPARATOR)
        }
    override fun encode(value: List<String>) = value.joinToString(separator = LIST_OF_STRINGS_SEPARATOR)
}

val memoAdapter = object : ColumnAdapter<JsonObject, String> {
    override fun decode(databaseValue: String): JsonObject =
        if (databaseValue.isEmpty()) JsonObject(emptyMap()) else Json.decodeFromString(databaseValue)
    override fun encode(value: JsonObject): String = value.toString()
}

/** Same keys as Mihon, which backups share. */
val SManga.Tracker.key: String
    get() = name.lowercase()

fun trackersFromKeys(ids: Map<String, String>): Map<SManga.Tracker, String> =
    SManga.Tracker.entries.mapNotNull { tracker -> ids[tracker.key]?.let { tracker to it } }.toMap()
