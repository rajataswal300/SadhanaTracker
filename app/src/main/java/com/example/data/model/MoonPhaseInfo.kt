package com.example.data.model

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

data class MoonPhaseInfo(
    val phaseName: String,
    val phaseFraction: Double,
    val illuminationFraction: Double,
    val illuminationPercent: Int,
    val lunarAgeDays: Double,
    val isWaxing: Boolean,
    val nextFullMoonMillis: Long,
    val nextNewMoonMillis: Long,
    val timestampMillis: Long
) {
    val directionLabel: String
        get() = when {
            phaseName == "Full Moon" -> "Peak illumination"
            phaseName == "New Moon" -> "Beginning new cycle"
            isWaxing -> "Waxing — growing brighter"
            else -> "Waning — growing dimmer"
        }
}

object MoonPhaseCalculator {
    const val SYNODIC_MONTH_DAYS = 29.530588853
    private const val MILLIS_PER_DAY = 86_400_000.0
    private const val JULIAN_UNIX_EPOCH = 2_440_587.5
    private const val JULIAN_J2000 = 2_451_545.0

    fun calculate(timestampMillis: Long): MoonPhaseInfo {
        val elongationDeg = computeTrueElongationDegrees(timestampMillis)
        val phaseFraction = elongationDeg / 360.0
        val illuminationFraction = ((1.0 - cos(Math.toRadians(elongationDeg))) / 2.0).coerceIn(0.0, 1.0)
        val illuminationPercent = (illuminationFraction * 100.0).roundToInt().coerceIn(0, 100)
        val lunarAgeDays = (phaseFraction * SYNODIC_MONTH_DAYS).coerceIn(0.0, SYNODIC_MONTH_DAYS)
        val isWaxing = phaseFraction < 0.5

        val phaseName = when {
            phaseFraction < 0.03 || phaseFraction >= 0.97 -> "New Moon"
            phaseFraction < 0.22 -> "Waxing Crescent"
            phaseFraction < 0.28 -> "First Quarter"
            phaseFraction < 0.47 -> "Waxing Gibbous"
            phaseFraction < 0.53 -> "Full Moon"
            phaseFraction < 0.72 -> "Waning Gibbous"
            phaseFraction < 0.78 -> "Last Quarter"
            else -> "Waning Crescent"
        }

        val nextFullMoonMillis = findNextElongationMillis(timestampMillis, targetDegrees = 180.0)
        val nextNewMoonMillis = findNextElongationMillis(timestampMillis, targetDegrees = 0.0)

        return MoonPhaseInfo(
            phaseName = phaseName,
            phaseFraction = phaseFraction,
            illuminationFraction = illuminationFraction,
            illuminationPercent = illuminationPercent,
            lunarAgeDays = lunarAgeDays,
            isWaxing = isWaxing,
            nextFullMoonMillis = nextFullMoonMillis,
            nextNewMoonMillis = nextNewMoonMillis,
            timestampMillis = timestampMillis
        )
    }

    /**
     * Computes true geocentric ecliptic elongation (Moon longitude - Sun longitude) in [0, 360).
     * 0° = New Moon, 90° = First Quarter, 180° = Full Moon, 270° = Last Quarter.
     * Uses Meeus mean arguments with primary lunar & solar anomaly corrections.
     */
    internal fun computeTrueElongationDegrees(timestampMillis: Long): Double {
        val jd = timestampMillis / MILLIS_PER_DAY + JULIAN_UNIX_EPOCH
        val t = (jd - JULIAN_J2000) / 36_525.0
        val t2 = t * t
        val t3 = t2 * t
        val t4 = t3 * t

        // Mean elongation of the Moon (degrees)
        val d = normalizeDegrees(
            297.8501921 + 445_267.111_403_4 * t - 0.001_881_9 * t2 + t3 / 545_868.0 - t4 / 113_065_000.0
        )
        // Sun's mean anomaly (degrees)
        val mSun = normalizeDegrees(
            357.529_109_2 + 35_999.050_290_9 * t - 0.000_153_6 * t2 + t3 / 24_490_000.0
        )
        // Moon's mean anomaly (degrees)
        val mMoon = normalizeDegrees(
            134.963_396_4 + 477_198.867_505_5 * t + 0.008_741_4 * t2 + t3 / 69_699.0 - t4 / 14_712_000.0
        )
        // Moon's argument of latitude (degrees)
        val f = normalizeDegrees(
            93.272_095_0 + 483_202.017_523_3 * t - 0.003_653_9 * t2 - t3 / 3_526_000.0 + t4 / 863_310_000.0
        )

        val dRad = Math.toRadians(d)
        val mSunRad = Math.toRadians(mSun)
        val mMoonRad = Math.toRadians(mMoon)
        val fRad = Math.toRadians(f)

        val sunCorrection = 1.914_602 * sin(mSunRad) + 0.019_993 * sin(2.0 * mSunRad)
        val moonCorrection =
            6.288_774 * sin(mMoonRad) +
                1.274_027 * sin(2.0 * dRad - mMoonRad) +
                0.658_314 * sin(2.0 * dRad) +
                0.213_618 * sin(2.0 * mMoonRad) -
                0.185_116 * sin(mSunRad) -
                0.114_332 * sin(2.0 * fRad)

        return normalizeDegrees(d + moonCorrection - sunCorrection)
    }

    private fun findNextElongationMillis(startMillis: Long, targetDegrees: Double): Long {
        val currentDeg = computeTrueElongationDegrees(startMillis)
        var deltaDeg = normalizeDegrees(targetDegrees - currentDeg)
        // If already essentially at the target, advance to the next cycle (~29.53 days ahead)
        if (deltaDeg < 0.25) {
            deltaDeg += 360.0
        }
        var estimateMillis = startMillis + ((deltaDeg / 360.0) * SYNODIC_MONTH_DAYS * MILLIS_PER_DAY).toLong()

        val meanDegPerDay = 360.0 / SYNODIC_MONTH_DAYS
        repeat(4) {
            val deg = computeTrueElongationDegrees(estimateMillis)
            val errDeg = signedAngleDeltaDegrees(targetDegrees, deg)
            if (abs(errDeg) < 0.01) return estimateMillis
            val adjustDays = errDeg / meanDegPerDay
            estimateMillis += (adjustDays * MILLIS_PER_DAY).toLong()
        }
        return if (estimateMillis <= startMillis) {
            estimateMillis + (SYNODIC_MONTH_DAYS * MILLIS_PER_DAY).toLong()
        } else {
            estimateMillis
        }
    }

    private fun normalizeDegrees(angle: Double): Double {
        val mod = angle - 360.0 * floor(angle / 360.0)
        return if (mod >= 360.0) mod - 360.0 else mod
    }

    private fun signedAngleDeltaDegrees(target: Double, current: Double): Double {
        var diff = normalizeDegrees(target - current)
        if (diff > 180.0) diff -= 360.0
        return diff
    }
}
