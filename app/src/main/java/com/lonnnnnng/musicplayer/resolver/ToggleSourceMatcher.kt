package com.lonnnnnng.musicplayer.resolver

import com.lonnnnnng.musicplayer.model.MusicItem
import kotlin.math.abs
import kotlin.math.roundToInt

object ToggleSourceMatcher {
    fun rank(
        original: MusicItem,
        candidates: List<MusicItem>,
    ): List<MusicItem> {
        return candidates
            .asSequence()
            .mapNotNull { candidate ->
                score(original, candidate)?.let { score -> candidate to score }
            }
            .sortedWith(
                compareByDescending<Pair<MusicItem, Int>> { it.second }
                    .thenBy { it.first.source.value }
                    .thenBy { it.first.id },
            )
            .map { it.first }
            .toList()
    }

    private fun score(
        original: MusicItem,
        candidate: MusicItem,
    ): Int? {
        if (original.source == candidate.source && original.id == candidate.id) return null

        val nameSimilarity = textSimilarity(original.name, candidate.name)
        if (nameSimilarity < MIN_NAME_SIMILARITY) return null

        val singerSimilarity = singerSimilarity(original.singers, candidate.singers)
        if (singerSimilarity < MIN_SINGER_SIMILARITY) return null

        val durationSimilarity = durationSimilarity(original.durationMs, candidate.durationMs)
            ?: return null
        val albumSimilarity = albumSimilarity(original.albumName, candidate.albumName)

        return (
            nameSimilarity * 60 +
                singerSimilarity * 25 +
                durationSimilarity * 10 +
                albumSimilarity * 5
            ).roundToInt()
    }

    private fun textSimilarity(
        left: String,
        right: String,
    ): Double {
        val normalizedLeft = left.normalized()
        val normalizedRight = right.normalized()
        if (normalizedLeft.isBlank() || normalizedRight.isBlank()) return 0.0
        if (normalizedLeft == normalizedRight) return 1.0
        if (normalizedLeft.contains(normalizedRight) || normalizedRight.contains(normalizedLeft)) return 0.85

        val leftTokens = normalizedLeft.searchTokens()
        val rightTokens = normalizedRight.searchTokens()
        val intersection = leftTokens.intersect(rightTokens).size
        val union = leftTokens.union(rightTokens).size
        return if (union == 0) 0.0 else intersection.toDouble() / union
    }

    private fun singerSimilarity(
        left: List<String>,
        right: List<String>,
    ): Double {
        val leftSingers = left.map { it.normalized() }.filter { it.isNotBlank() && it != "unknown" }
        val rightSingers = right.map { it.normalized() }.filter { it.isNotBlank() && it != "unknown" }
        if (leftSingers.isEmpty() || rightSingers.isEmpty()) return 0.5
        if (leftSingers.any { leftSinger -> rightSingers.any { it == leftSinger } }) return 1.0
        if (leftSingers.any { leftSinger -> rightSingers.any { it.contains(leftSinger) || leftSinger.contains(it) } }) {
            return 0.85
        }

        val leftTokens = leftSingers.flatMap { it.searchTokens() }.toSet()
        val rightTokens = rightSingers.flatMap { it.searchTokens() }.toSet()
        val union = leftTokens.union(rightTokens).size
        return if (union == 0) 0.0 else leftTokens.intersect(rightTokens).size.toDouble() / union
    }

    private fun durationSimilarity(
        left: Long?,
        right: Long?,
    ): Double? {
        if (left == null || right == null) return 0.5
        val diff = abs(left - right)
        if (diff > MAX_DURATION_DIFF_MS) return null
        return 1.0 - diff.toDouble() / MAX_DURATION_DIFF_MS
    }

    private fun albumSimilarity(
        left: String?,
        right: String?,
    ): Double {
        val normalizedLeft = left?.normalized().orEmpty()
        val normalizedRight = right?.normalized().orEmpty()
        if (normalizedLeft.isBlank() || normalizedRight.isBlank()) return 0.0
        if (normalizedLeft == normalizedRight) return 1.0
        return if (normalizedLeft.contains(normalizedRight) || normalizedRight.contains(normalizedLeft)) 0.75 else 0.0
    }

    private fun String.normalized(): String {
        return lowercase()
            .replace(Regex("""[\s\p{Punct}]+"""), "")
            .trim()
    }

    private fun String.searchTokens(): Set<String> {
        if (isBlank()) return emptySet()
        val wordTokens = split(Regex("""\s+"""))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        return if (wordTokens.size > 1) {
            wordTokens.toSet()
        } else {
            asSequence().map { it.toString() }.toSet()
        }
    }

    private const val MIN_NAME_SIMILARITY = 0.72
    private const val MIN_SINGER_SIMILARITY = 0.45
    private const val MAX_DURATION_DIFF_MS = 5_000L
}
