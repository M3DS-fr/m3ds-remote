package fr.m3ds.remote

/** Une tuile de raccourci : nom affiché, lien envoyé au Player, paquet Android (si connu). */
data class Tile(val name: String, val link: String, val pkg: String?)

object TilePresets {
    val ALL = listOf(
        Tile("Netflix", "https://www.netflix.com/title", "com.netflix.ninja"),
        Tile("YouTube", "https://www.youtube.com", "com.google.android.youtube.tv"),
        Tile("myCANAL", "market://launch?id=com.canal.android.canal", "com.canal.android.canal"),
        Tile("Prime Video", "https://app.primevideo.com", "com.amazon.amazonvideo.livingroom"),
        Tile("Disney+", "https://www.disneyplus.com", "com.disney.disneyplus"),
    )

    /** Les 4 tuiles de la v0.1.0. */
    val DEFAULTS = ALL.take(4)

    fun byPackage(pkg: String): Tile? = ALL.firstOrNull { it.pkg == pkg }
}

/** Devine un nom lisible à partir d'un identifiant d'appli ou d'un lien. */
fun guessName(id: String): String {
    val s = id.substringAfter("://").substringAfter("id=")
    val skip = setOf("com", "fr", "tv", "org", "net", "www", "android", "app", "google", "http", "https")
    val base = s.split('.', '/', '?', '=').firstOrNull { it.isNotBlank() && it.lowercase() !in skip } ?: id
    return base.replaceFirstChar { it.uppercase() }
}

/** Liens M3DS affichés dans l'appli. */
object M3dsLinks {
    const val KOFI = "https://ko-fi.com/m3dslab"
    const val LINKTREE = "https://linktr.ee/maker3dservices"
    const val GITHUB = "https://github.com/m3ds-fr/m3ds-remote"
}
