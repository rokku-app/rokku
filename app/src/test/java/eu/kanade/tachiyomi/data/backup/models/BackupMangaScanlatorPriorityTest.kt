package eu.kanade.tachiyomi.data.backup.models

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.encodeToByteArray
import kotlinx.serialization.protobuf.ProtoBuf
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

@OptIn(ExperimentalSerializationApi::class)
class BackupMangaScanlatorPriorityTest {

    @Test
    fun `scanlator priority survives a round trip in order`() {
        val manga = BackupManga(source = 1, url = "/manga/1", scanlatorPriority = listOf("Beta", "Alpha"))

        val restored = ProtoBuf.decodeFromByteArray<BackupManga>(ProtoBuf.encodeToByteArray(manga))

        assertEquals(listOf("Beta", "Alpha"), restored.scanlatorPriority)
    }

    @Test
    fun `backup without the field restores an empty list`() {
        val manga = BackupManga(source = 1, url = "/manga/1")

        val restored = ProtoBuf.decodeFromByteArray<BackupManga>(ProtoBuf.encodeToByteArray(manga))

        assertEquals(emptyList<String>(), restored.scanlatorPriority)
    }
}
