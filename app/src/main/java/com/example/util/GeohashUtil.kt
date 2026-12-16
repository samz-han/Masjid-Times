package com.example.util

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object GeohashUtil {
    private const val BASE32 = "0123456789bcdefghjkmnpqrstuvwxyz"
    private val BITS = intArrayOf(16, 8, 4, 2, 1)

    fun encode(latitude: Double, longitude: Double, precision: Int = 7): String {
        var latMin = -90.0
        var latMax = 90.0
        var lonMin = -180.0
        var lonMax = 180.0
        var isEvenBit = true
        var bit = 0
        var ch = 0
        val geohash = StringBuilder()

        while (geohash.length < precision) {
            if (isEvenBit) {
                val mid = (lonMin + lonMax) / 2.0
                if (longitude >= mid) {
                    ch = ch or BITS[bit]
                    lonMin = mid
                } else {
                    lonMax = mid
                }
            } else {
                val mid = (latMin + latMax) / 2.0
                if (latitude >= mid) {
                    ch = ch or BITS[bit]
                    latMin = mid
                } else {
                    latMax = mid
                }
            }
            isEvenBit = !isEvenBit
            if (bit < 4) {
                bit++
            } else {
                geohash.append(BASE32[ch])
                bit = 0
                ch = 0
            }
        }
        return geohash.toString()
    }

    fun decodeCenter(geohash: String): Pair<Double, Double> {
        var latMin = -90.0
        var latMax = 90.0
        var lonMin = -180.0
        var lonMax = 180.0
        var isEvenBit = true

        for (c in geohash) {
            val cd = BASE32.indexOf(c)
            if (cd == -1) continue
            for (mask in BITS) {
                if (isEvenBit) {
                    val mid = (lonMin + lonMax) / 2.0
                    if ((cd and mask) != 0) lonMin = mid else lonMax = mid
                } else {
                    val mid = (latMin + latMax) / 2.0
                    if ((cd and mask) != 0) latMin = mid else latMax = mid
                }
                isEvenBit = !isEvenBit
            }
        }
        return ((latMin + latMax) / 2.0) to ((lonMin + lonMax) / 2.0)
    }

    fun boundsAndNeighbors(latitude: Double, longitude: Double, precision: Int): List<String> {
        val center = encode(latitude, longitude, precision)
        val (lat, lon) = decodeCenter(center)
        val latStep = 180.0 / 2.0.pow((precision * 5 / 2).toDouble())
        val lonStep = 360.0 / 2.0.pow(((precision * 5 + 1) / 2).toDouble())
        val prefixes = linkedSetOf(center)
        for (dLat in -1..1) {
            for (dLon in -1..1) {
                val nLat = (lat + dLat * latStep).coerceIn(-89.999, 89.999)
                var nLon = lon + dLon * lonStep
                if (nLon > 180.0) nLon -= 360.0
                if (nLon < -180.0) nLon += 360.0
                prefixes.add(encode(nLat, nLon, precision))
            }
        }
        return prefixes.toList()
    }

    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return r * c
    }
}
