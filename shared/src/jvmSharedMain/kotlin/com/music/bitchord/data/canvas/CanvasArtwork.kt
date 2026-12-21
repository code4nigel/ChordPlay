package com.music.bitchord.data.canvas

import java.text.Normalizer
import java.util.Locale

/**
 * Which provider a clip came from — read in one place, by
 * [CanvasArtworkPlayer][com.music.bitchord.ui.player.CanvasArtworkPlayer]'s
 * caller, to decide whether the backdrop should keep re-tinting itself off
 * the clip as it loops rather than settling on its first frame. See that
 * call site for why Spotify's Canvas gets the periodic re-tint and the other
 * three don't.
 */
enum class CanvasSource { SPOTIFY, APPLE, OTHER }

/**
 * A looping video that stands in for a track's cover art — what Spotify calls
 * a Canvas and Apple calls motion artwork.
 *
 * [url] is what the player mounts; [fallbackUrl] is tried once if that errors,
 * which is how the Apple provider hands over a second rendition of the same
 * clip when the preferred one won't decode. The three metadata fields are not
 * decoration: providers search by free text and will happily return the wrong
 * album's clip, so [matches] re-checks the answer against what's playing.
 */
data class CanvasArtwork(
    val url: String,
    val fallbackUrl: String? = null,
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val source: CanvasSource = CanvasSource.OTHER,
    val portraitUrl: String? = null,
) {
    /**
     * Whether this clip really belongs to the track we asked about.
     *
     * Title and artists must match exactly once punctuation, case and accents
     * are stripped — a near miss here is a different song by the same artist,
     * which is the one failure mode users notice. The album is only held to
     * that standard when both sides know it: BitChord resolves a track's album
     * asynchronously after the player opens, and a track queued from search
     * may never get one, so requiring it outright would mean no canvas at all
     * for most of a session.
     */
    fun matches(wantTitle: String, wantArtist: String, wantAlbum: String?): Boolean {
        val titleOk = title == null || wantTitle.isBlank() ||
            titlesMatchForCanvas(title, wantTitle)

        val artistOk = artist == null || wantArtist.isBlank() ||
            artistsMatchForCanvas(
                gotArtists = listOf(artist),
                wantArtist = wantArtist,
                gotTitle = title,
                wantTitle = wantTitle,
            )

        val albumOk = album.isNullOrBlank() || wantAlbum.isNullOrBlank() ||
            album.normalizeForMatch() == wantAlbum.normalizeForMatch()

        return titleOk && artistOk && albumOk
    }
}

/**
 * Removes YouTube Music packaging ("| Official Video", bracketed tags,
 * "(Lyrical)") that catalogue services do not include in track metadata.
 */
fun String.cleanedForCanvas(): String = replace(CANVAS_NOISE, " ")
    .substringBefore(" | ")
    .replace(Regex("\\s+"), " ")
    .trim()
    .ifBlank { this }

/**
 * Compares track titles across services after normalizing accents/punctuation
 * and tolerating parenthetical/bracketed feature credits and edition suffixes.
 */
fun titlesMatchForCanvas(gotTitle: String, wantTitle: String): Boolean {
    val gotNorm = gotTitle.normalizeForMatch()
    val wantNorm = wantTitle.normalizeForMatch()
    if (gotNorm.isNotEmpty() && gotNorm == wantNorm) return true

    val gotBase = stripCanvasTitleSuffixes(gotTitle).normalizeForMatch()
    val wantBase = stripCanvasTitleSuffixes(wantTitle).normalizeForMatch()
    return gotBase.isNotEmpty() && gotBase == wantBase
}

/**
 * Compares artist credits across services, accepting tracks where a featured
 * artist appears in the track title (`(feat. ...)`, `(with ...)`) on one
 * platform and in the artist credit list on the other.
 */
fun artistsMatchForCanvas(
    gotArtists: List<String>,
    wantArtist: String,
    gotTitle: String? = null,
    wantTitle: String? = null,
): Boolean {
    val wanted = splitArtists(wantArtist)
    val credited = gotArtists.flatMap(::splitArtists).distinct()
    if (wanted.isEmpty() || credited.isEmpty()) return false
    if (wanted.all { want -> credited.any { it == want } }) return true

    // Primary artist must still be credited directly; only featured artists may
    // come from the title's "(feat. ...)" / "(with ...)" suffix.
    val primaryWanted = wanted.first()
    if (credited.none { it == primaryWanted }) return false

    val creditedWithFeatures = (credited + extractFeaturedArtists(gotTitle) + extractFeaturedArtists(wantTitle)).distinct()
    return wanted.all { want -> creditedWithFeatures.any { it == want } }
}

private fun stripCanvasTitleSuffixes(raw: String): String = raw
    .replace(CANVAS_FEATURE_SUFFIX, " ")
    .replace(CANVAS_EDITION_PAREN_SUFFIX, " ")
    .replace(CANVAS_EDITION_DASH_SUFFIX, " ")
    .replace(Regex("\\s+"), " ")
    .trim()

private fun extractFeaturedArtists(title: String?): List<String> {
    if (title.isNullOrBlank()) return emptyList()
    return CANVAS_FEATURE_EXTRACT.findAll(title)
        .flatMap { match -> splitArtists(match.groupValues[1]) }
        .toList()
}

private val CANVAS_NOISE = Regex(
    """\((?:from|official|lyrical|video|audio)[^)]*\)|\[[^]]*]|""" +
        """\b(?:official (?:video|audio|music video)|lyrical|full song|4k video)\b""",
    RegexOption.IGNORE_CASE,
)

private val CANVAS_FEATURE_SUFFIX = Regex(
    """[\[(]\s*(?:feat\.?|ft\.?|featuring|with)\s+[^)\]]+[\])]""",
    RegexOption.IGNORE_CASE,
)

private val CANVAS_FEATURE_EXTRACT = Regex(
    """[\[(]\s*(?:feat\.?|ft\.?|featuring|with)\s+([^)\]]+)[\])]""",
    RegexOption.IGNORE_CASE,
)

private val CANVAS_EDITION_PAREN_SUFFIX = Regex(
    """[\[(]\s*(?:radio edit|single version|album version|remastered(?:\s+\d{4})?|remaster(?:\s+\d{4})?|explicit|clean|mono|stereo)\s*[\])]""",
    RegexOption.IGNORE_CASE,
)

private val CANVAS_EDITION_DASH_SUFFIX = Regex(
    """\s+-\s+(?:radio edit|single version|album version|remastered(?:\s+\d{4})?|remaster(?:\s+\d{4})?|explicit|clean|mono|stereo)\s*$""",
    RegexOption.IGNORE_CASE,
)

/**
 * Case, accents and punctuation all differ between YouTube Music, Apple and
 * Tidal for the same release — "Beyoncé - CRAZY IN LOVE (feat. JAY-Z)" against
 * "Beyonce Crazy in Love feat Jay Z". Fold all three away before comparing.
 */
fun String.normalizeForMatch(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD)
        .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        .lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9\\s]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

/**
 * One credit string into its individual artists. Every service picks its own
 * separator — commas, ampersands, "feat.", a bare "x" between collaborators —
 * so comparing the joined strings would fail on formatting alone.
 */
fun splitArtists(raw: String): List<String> =
    raw.split(ARTIST_SEPARATORS)
        .map { it.normalizeForMatch() }
        .filter { it.isNotBlank() }

private val ARTIST_SEPARATORS = Regex(
    "(?:\\s*,\\s*|\\s*&\\s*|\\s+×\\s+|\\s+x\\s+|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bfeaturing\\b|\\bwith\\b)",
    RegexOption.IGNORE_CASE,
)
