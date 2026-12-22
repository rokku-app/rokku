package eu.kanade.tachiyomi.source

import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga

/**
 * A source that can resolve a URL into a [Resource].
 *
 * @since tachiyomix 1.7
 */
interface ResolvableSource {

    /**
     * Whether the given [url] can be resolved by this source.
     */
    fun isResolvable(url: String): Boolean

    /**
     * Resolves the given [url] into a [Resource].
     *
     * @throws Exception if the resource cannot be resolved.
     */
    suspend fun resolve(url: String): Resource

    sealed interface Resource {

        /**
         * A manga, optionally with a specific chapter of it.
         */
        class Manga(
            val manga: SManga,
            val chapter: SChapter? = null,
        ) : Resource
    }
}
