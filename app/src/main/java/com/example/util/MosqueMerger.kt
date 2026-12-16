package com.example.util

import com.example.domain.model.Mosque
import java.text.Normalizer

object MosqueMerger {

    private val commonTokens = setOf(
        "masjid", "mosque", "jamia", "jami", "jamiya", "jame", "al", "el",
        "the", "islamic", "center", "centre", "markaz", "eidgah", "musalla", "mussalla"
    )

    fun mergeAndDeduplicate(
        firebaseMosques: List<Mosque>,
        googlePlaces: List<Mosque>,
        centerLat: Double,
        centerLng: Double
    ): List<Mosque> {
        val primaryById = linkedMapOf<String, Mosque>()
        firebaseMosques.forEach { fb ->
            val existing = primaryById[fb.id]
            if (existing == null || priorityRank(fb) < priorityRank(existing)) {
                primaryById[fb.id] = fb.copy(isGooglePlaceResult = false)
            }
        }
        val primaryList = primaryById.values.toList()

        val knownPlaceIds = primaryList
            .mapNotNull { it.googlePlaceId?.trim()?.takeIf(String::isNotBlank) }
            .toSet()

        val seenPlaceIds = mutableSetOf<String>()
        val filteredPlaces = mutableListOf<Mosque>()

        for (place in googlePlaces) {
            val pid = place.googlePlaceId?.trim()?.takeIf(String::isNotBlank)
            if (pid != null) {
                if (pid in knownPlaceIds || !seenPlaceIds.add(pid)) {
                    continue
                }
            }
            val isDuplicateOfFirebase = primaryList.any { fb -> isLikelyDuplicate(fb, place) }
            if (!isDuplicateOfFirebase) {
                filteredPlaces.add(place.copy(isGooglePlaceResult = true))
            }
        }

        return (primaryList + filteredPlaces).sortedBy { m ->
            GeohashUtil.distanceKm(centerLat, centerLng, m.latitude, m.longitude)
        }
    }

    internal fun isLikelyDuplicate(primary: Mosque, candidate: Mosque): Boolean {
        val pId = primary.googlePlaceId?.trim()?.takeIf(String::isNotBlank)
        val cId = candidate.googlePlaceId?.trim()?.takeIf(String::isNotBlank)
        if (pId != null && cId != null && pId == cId) return true

        val distanceMeters = GeohashUtil.distanceKm(
            primary.latitude,
            primary.longitude,
            candidate.latitude,
            candidate.longitude
        ) * 1000.0

        if (distanceMeters > 110.0) return false

        // Extremely close coordinates with any overlapping significant word or very tight (< 25m)
        if (distanceMeters <= 25.0) return true

        return namesAreSimilar(primary.name, candidate.name)
    }

    internal fun namesAreSimilar(a: String, b: String): Boolean {
        val normA = normalizeName(a)
        val normB = normalizeName(b)
        if (normA.isBlank() || normB.isBlank()) return false
        if (normA == normB) return true
        if (normA.length >= 4 && normB.length >= 4 && (normA.contains(normB) || normB.contains(normA))) {
            return true
        }
        val tokensA = normA.split(" ").filter { it.length >= 2 }.toSet()
        val tokensB = normB.split(" ").filter { it.length >= 2 }.toSet()
        if (tokensA.isEmpty() || tokensB.isEmpty()) return false
        val intersection = tokensA.intersect(tokensB).size
        val union = tokensA.union(tokensB).size
        return intersection > 0 && (intersection.toDouble() / union.toDouble()) >= 0.45
    }

    internal fun normalizeName(raw: String): String {
        val decomposed = Normalizer.normalize(raw.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        val cleaned = decomposed
            .replace(Regex("[^\\p{L}\\p{Nd}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val significant = cleaned.split(" ")
            .filter { it.isNotBlank() && it !in commonTokens }
        return if (significant.isNotEmpty()) significant.joinToString(" ") else cleaned
    }

    private fun priorityRank(mosque: Mosque): Int = when {
        !mosque.isGooglePlaceResult && mosque.verificationStatus == "VERIFIED" -> 0
        !mosque.isGooglePlaceResult && mosque.verificationStatus == "PENDING" -> 1
        !mosque.isGooglePlaceResult -> 2
        else -> 3
    }
}
