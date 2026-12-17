package eu.kanade.tachiyomi.extension.api

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class NetworkExtensionStoreTest {

    private fun extension(vararg languages: String) = NetworkExtensionStore.StoreExtension(
        name = "Ext",
        packageName = "pkg",
        resources = NetworkExtensionStore.Resources(apkUrl = "https://x/ext.apk", iconUrl = "https://x/ext.png"),
        extensionLib = "1.6",
        versionCode = 1,
        versionName = "1.6.1",
        contentWarning = NetworkExtensionStore.ContentWarning.SAFE,
        sources = languages.mapIndexed { i, lang ->
            NetworkExtensionStore.StoreSource(id = i.toLong(), name = "S$i", language = lang)
        },
    )

    @Test
    fun `bcp 47 multi and undetermined tags map to the app's language codes`() {
        val available = listOf(extension("mul"), extension("und"), extension("pt-BR")).toExtensions("https://x")

        assertEquals(listOf("all", "other", "pt-BR"), available.map { it.lang })
        assertEquals("all", available[0].sources.single().lang)
    }
}
