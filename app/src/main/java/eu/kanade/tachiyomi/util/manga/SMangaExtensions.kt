package eu.kanade.tachiyomi.util.manga

import eu.kanade.tachiyomi.source.model.SManga

/** The title is lateinit and some extensions return results without setting it. */
val SManga.titleOrNull: String?
    get() = try {
        title
    } catch (_: UninitializedPropertyAccessException) {
        null
    }
