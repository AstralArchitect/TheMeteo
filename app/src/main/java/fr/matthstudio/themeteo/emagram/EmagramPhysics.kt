/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.emagram

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Moteur thermodynamique pur (sans dépendance Android) pour l'émagramme TheMeteo.
 * Toutes les altitudes sont en mètres AMSL, pressions en hPa, températures en °C et vents en m/s.
 */
object EmagramPhysics {
    private const val RD = 287.05
    private const val RV = 461.5
    private const val CP = 1004.7
    private const val LV = 2.501e6
    private const val EPS = 0.62197
    private const val KAPPA = RD / CP // ~0.28571
    private const val G = 9.80665

    fun esHpa(tC: Double): Double = 6.112 * exp((17.67 * tC) / (tC + 243.5))

    fun dewPointFromTRh(tC: Float, rhPct: Int): Float {
        val rh = rhPct.coerceIn(1, 100) / 100.0
        val gamma = ln(rh) + (17.67 * tC) / (243.5 + tC)
        val td = (243.5 * gamma) / (17.67 - gamma)
        return min(tC, td.toFloat())
    }

    fun mixingRatioKgKg(tOrTdC: Double, pHpa: Double): Double {
        val es = esHpa(tOrTdC)
        return EPS * es / max(1.0, pHpa - es)
    }

    fun tempFromMixingRatio(wKgKg: Double, pHpa: Double): Double {
        val w = max(1e-6, wKgKg)
        val e = (pHpa * w) / (EPS + w)
        val lnTerm = ln(max(1e-6, e / 6.112))
        return (243.5 * lnTerm) / (17.67 - lnTerm)
    }

    private fun moistLapseRateDtDp(tC: Double, pHpa: Double): Double {
        val tK = tC + 273.15
        val ws = mixingRatioKgKg(tC, pHpa)
        val num = RD * tK + LV * ws
        val den = CP + (LV * LV * ws) / (RV * tK * tK)
        return (num / den) / max(1.0, pHpa)
    }

    /**
     * Intégration adiabatique humide pseudo-adiabatique par Runge-Kutta d'ordre 2 (midpoint).
     */
    fun moistAdiabaticStep(tC: Double, pHpa: Double, dpHpa: Double): Double {
        val k1 = moistLapseRateDtDp(tC, pHpa)
        val tMid = tC + 0.5 * dpHpa * k1
        val pMid = max(1.0, pHpa + 0.5 * dpHpa)
        val k2 = moistLapseRateDtDp(tMid, pMid)
        return tC + dpHpa * k2
    }

    fun pressureFromAltIsa(altM: Float): Float {
        val t0 = 288.15
        val l = 0.0065
        val h = altM.toDouble().coerceIn(-500.0, 18000.0)
        return (1013.25 * (1.0 - l * h / t0).pow(5.25588)).toFloat()
    }

    fun altFromPressureIsa(pHpa: Float): Float {
        val p = pHpa.toDouble().coerceIn(50.0, 1100.0)
        return (44330.0 * (1.0 - (p / 1013.25).pow(1.0 / 5.25588))).toFloat()
    }

    /**
     * Interpolation linéaire d'altitude vers un niveau environnemental complet (aimantation sur T).
     */
    fun interpolateEnvAtAlt(levels: List<EmagramLevel>, altM: Float): EmagramLevel {
        require(levels.isNotEmpty()) { "levels must not be empty" }
        val sorted = levels.sortedBy { it.altM }
        if (altM <= sorted.first().altM) return sorted.first()
        if (altM >= sorted.last().altM) return sorted.last()
        for (i in 0 until sorted.size - 1) {
            val a = sorted[i]
            val b = sorted[i + 1]
            if (altM >= a.altM && altM <= b.altM) {
                val span = max(0.01f, b.altM - a.altM)
                val f = ((altM - a.altM) / span).coerceIn(0f, 1f)
                val dDiff = (((b.windDirDeg - a.windDirDeg) + 540f) % 360f) - 180f
                val interpCloud = when {
                    a.cloudPct != null && b.cloudPct != null ->
                        (a.cloudPct + (b.cloudPct - a.cloudPct) * f).roundToInt().coerceIn(0, 100)
                    else -> a.cloudPct ?: b.cloudPct
                }
                val interpT = a.tempC + (b.tempC - a.tempC) * f
                val interpTd = min(interpT, a.dewPointC + (b.dewPointC - a.dewPointC) * f)
                val interpRh = (a.rhPct + (b.rhPct - a.rhPct) * f).roundToInt().coerceIn(1, 100)
                val lnP = ln(a.pressureHpa) + (ln(b.pressureHpa) - ln(a.pressureHpa)) * f
                return EmagramLevel(
                    altM = altM,
                    pressureHpa = exp(lnP),
                    tempC = interpT,
                    dewPointC = interpTd,
                    rhPct = interpRh,
                    windSpeedMs = a.windSpeedMs + (b.windSpeedMs - a.windSpeedMs) * f,
                    windDirDeg = (a.windDirDeg + dDiff * f + 360f) % 360f,
                    cloudPct = interpCloud,
                    isLowRes = f < 0.5f && a.isLowRes || f >= 0.5f && b.isLowRes
                )
            }
        }
        return sorted.last()
    }

    fun interpolateEnvTempAtPressure(levels: List<EmagramLevel>, pHpa: Float): Float {
        if (levels.isEmpty()) return 0f
        val desc = levels.sortedByDescending { it.pressureHpa }
        if (pHpa >= desc.first().pressureHpa) return desc.first().tempC
        if (pHpa <= desc.last().pressureHpa) return desc.last().tempC
        for (i in 0 until desc.size - 1) {
            val a = desc[i]
            val b = desc[i + 1]
            if (pHpa <= a.pressureHpa && pHpa >= b.pressureHpa) {
                val denom = max(1e-6f, ln(a.pressureHpa) - ln(b.pressureHpa))
                val f = (ln(a.pressureHpa) - ln(pHpa)) / denom
                return a.tempC + (b.tempC - a.tempC) * f
            }
        }
        return desc.last().tempC
    }

    fun interpolateAltAtPressure(levels: List<EmagramLevel>, pHpa: Float): Float {
        if (levels.isEmpty()) return altFromPressureIsa(pHpa)
        val desc = levels.sortedByDescending { it.pressureHpa }
        if (pHpa >= desc.first().pressureHpa) {
            val a = desc.first()
            val tMeanK = a.tempC + 273.15
            return (a.altM + (RD * tMeanK / G) * ln(a.pressureHpa / pHpa)).toFloat()
        }
        if (pHpa <= desc.last().pressureHpa) {
            val a = desc.last()
            val tMeanK = a.tempC + 273.15
            return (a.altM + (RD * tMeanK / G) * ln(a.pressureHpa / pHpa)).toFloat()
        }
        for (i in 0 until desc.size - 1) {
            val a = desc[i]
            val b = desc[i + 1]
            if (pHpa <= a.pressureHpa && pHpa >= b.pressureHpa) {
                val denom = max(1e-6f, ln(a.pressureHpa) - ln(b.pressureHpa))
                val f = (ln(a.pressureHpa) - ln(pHpa)) / denom
                return a.altM + (b.altM - a.altM) * f
            }
        }
        return altFromPressureIsa(pHpa)
    }

    fun interpolatePressureAtAlt(levels: List<EmagramLevel>, altM: Float): Float {
        if (levels.isEmpty()) return pressureFromAltIsa(altM)
        val asc = levels.sortedBy { it.altM }
        if (altM <= asc.first().altM) {
            val a = asc.first()
            val tMeanK = a.tempC + 273.15
            return (a.pressureHpa * exp(-G * (altM - a.altM) / (RD * tMeanK))).toFloat()
        }
        if (altM >= asc.last().altM) {
            val a = asc.last()
            val tMeanK = a.tempC + 273.15
            return (a.pressureHpa * exp(-G * (altM - a.altM) / (RD * tMeanK))).toFloat()
        }
        for (i in 0 until asc.size - 1) {
            val a = asc[i]
            val b = asc[i + 1]
            if (altM >= a.altM && altM <= b.altM) {
                val denom = max(0.01f, b.altM - a.altM)
                val f = (altM - a.altM) / denom
                return exp(ln(a.pressureHpa) + (ln(b.pressureHpa) - ln(a.pressureHpa)) * f)
            }
        }
        return pressureFromAltIsa(altM)
    }

    /**
     * Simule la soulée d'une particule depuis un niveau arbitraire (aimanté sur T) avec offset ΔT.
     * Calcule simultanément l'adiabatique sèche, l'iso-rapport de mélange w depuis Td,
     * l'adiabatique humide, la trajectoire complète de la bulle et les indices LCL/CIN/LFC/CAPE/EL.
     */
    fun simulateParcelFromCursor(
        step: EmagramStep,
        cursorAltM: Float,
        tempOffsetC: Float = 0f,
        pMaxPlot: Float = 1000f,
        pMinPlot: Float = 200f
    ): ParcelSimulationResult {
        val levels = step.levels.sortedBy { it.altM }
        val origin = interpolateEnvAtAlt(levels, cursorAltM)
        val clampedOffset = tempOffsetC.coerceIn(-5f, 5f)
        val simT = origin.tempC + clampedOffset
        val simTd = min(origin.dewPointC, simT)
        val p0 = origin.pressureHpa.toDouble()

        val wOrigin = mixingRatioKgKg(simTd.toDouble(), p0)
        val thetaK = (simT + 273.15) * (1000.0 / p0).pow(KAPPA)
        val pRefSurface = max(p0, levels.first().pressureHpa.toDouble())
        val thetaGroundC = (thetaK * (pRefSurface / 1000.0).pow(KAPPA) - 273.15).toFloat()

        // 1. Adiabatique sèche traversant (p0, simT) sur toute la hauteur du graphe
        val dryPoints = mutableListOf<Pair<Float, Float>>()
        var pDry = pMaxPlot.toDouble()
        val dryTop = pMinPlot.toDouble()
        while (pDry >= dryTop) {
            val tDry = thetaK * (pDry / 1000.0).pow(KAPPA) - 273.15
            dryPoints.add(pDry.toFloat() to tDry.toFloat())
            pDry -= 20.0
        }
        if (dryPoints.lastOrNull()?.first != dryTop.toFloat()) {
            val tDry = thetaK * (dryTop / 1000.0).pow(KAPPA) - 273.15
            dryPoints.add(dryTop.toFloat() to tDry.toFloat())
        }

        // 2. Iso-rapport de mélange w passant par (p0, simTd) et montant jusqu'à 300 hPa
        val mixPoints = mutableListOf<Pair<Float, Float>>()
        var pMix = p0
        val mixTop = max(pMinPlot.toDouble(), 300.0)
        while (pMix >= mixTop) {
            val tdMix = tempFromMixingRatio(wOrigin, pMix)
            mixPoints.add(pMix.toFloat() to tdMix.toFloat())
            pMix -= 15.0
        }
        if (mixPoints.lastOrNull()?.first != mixTop.toFloat() && p0 > mixTop) {
            val tdMix = tempFromMixingRatio(wOrigin, mixTop)
            mixPoints.add(mixTop.toFloat() to tdMix.toFloat())
        }

        // 3. Adiabatique humide issue directement de (p0, simT) (utile pour tester l'instabilité conditionnelle locale)
        val moistPoints = mutableListOf<Pair<Float, Float>>()
        var pMoist = p0
        var tMoist = simT.toDouble()
        moistPoints.add(pMoist.toFloat() to tMoist.toFloat())
        while (pMoist > pMinPlot.toDouble()) {
            val nextP = max(pMinPlot.toDouble(), pMoist - 15.0)
            tMoist = moistAdiabaticStep(tMoist, pMoist, nextP - pMoist)
            moistPoints.add(nextP.toFloat() to tMoist.toFloat())
            pMoist = nextP
        }

        // 4. Trajectoire de la bulle soulevée : sèche jusqu'au LCL exact, puis humide jusqu'à 200 hPa
        val parcelPoints = mutableListOf<Pair<Float, Float>>()
        var p = p0
        var tCur = simT.toDouble()
        var saturated = simT - simTd <= 0.05f
        var lclP: Float? = if (saturated) p0.toFloat() else null
        var lclT: Float? = if (saturated) simT else null
        parcelPoints.add(p.toFloat() to tCur.toFloat())

        while (p > pMinPlot.toDouble()) {
            val dp = -8.0
            val nextP = max(pMinPlot.toDouble(), p + dp)
            if (!saturated) {
                val tDryNext = thetaK * (nextP / 1000.0).pow(KAPPA) - 273.15
                val wsNext = mixingRatioKgKg(tDryNext, nextP)
                if (wsNext <= wOrigin) {
                    // Affiner l'intersection LCL par dichotomie entre p et nextP
                    var pHi = p
                    var pLo = nextP
                    repeat(10) {
                        val pMid = 0.5 * (pHi + pLo)
                        val tMid = thetaK * (pMid / 1000.0).pow(KAPPA) - 273.15
                        if (mixingRatioKgKg(tMid, pMid) > wOrigin) pHi = pMid else pLo = pMid
                    }
                    val pLcl = 0.5 * (pHi + pLo)
                    val tLcl = thetaK * (pLcl / 1000.0).pow(KAPPA) - 273.15
                    lclP = pLcl.toFloat()
                    lclT = tLcl.toFloat()
                    parcelPoints.add(lclP to lclT)
                    tCur = moistAdiabaticStep(tLcl, pLcl, nextP - pLcl)
                    saturated = true
                } else {
                    tCur = tDryNext
                }
            } else {
                tCur = moistAdiabaticStep(tCur, p, nextP - p)
            }
            parcelPoints.add(nextP.toFloat() to tCur.toFloat())
            p = nextP
        }

        // 5. Intégration dynamique de CAPE, CIN, LFC et EL
        var cape = 0.0
        var cin = 0.0
        var lfcP: Float? = null
        var elP: Float? = null
        var prevDiff = simT - origin.tempC
        for (i in 0 until parcelPoints.size - 1) {
            val (pa, ta) = parcelPoints[i]
            val (pb, tb) = parcelPoints[i + 1]
            if (pa <= pb) continue
            val tEnvA = interpolateEnvTempAtPressure(levels, pa)
            val tEnvB = interpolateEnvTempAtPressure(levels, pb)
            val diffA = ta - tEnvA
            val diffB = tb - tEnvB
            val avgDiff = 0.5 * (diffA + diffB)
            val dlnP = ln(pa.toDouble() / pb.toDouble())
            val dE = RD * avgDiff * dlnP

            if (avgDiff > 0.0) {
                cape += dE
                if (lfcP == null && i > 0) {
                    val f = if (abs(diffB - diffA) > 1e-4f) (-diffA / (diffB - diffA)).coerceIn(0f, 1f) else 0.5f
                    lfcP = exp(ln(pa) + (ln(pb) - ln(pa)) * f)
                }
                elP = pb
            } else if (lfcP == null && prevDiff <= 0.1f) {
                cin += dE // valeur négative
            }
            prevDiff = diffB
        }

        val lclAltM = lclP?.let { interpolateAltAtPressure(levels, it) }
        val lfcAltM = lfcP?.let { interpolateAltAtPressure(levels, it) }
        val elAltM = if (cape >= 5.0 && elP != null) interpolateAltAtPressure(levels, elP) else null

        return ParcelSimulationResult(
            originAltM = origin.altM,
            originPressureHpa = origin.pressureHpa,
            envTempC = origin.tempC,
            simulatedTempC = simT,
            dewPointC = simTd,
            tempOffsetC = clampedOffset,
            windSpeedMs = origin.windSpeedMs,
            windDirDeg = origin.windDirDeg,
            cloudPct = origin.cloudPct,
            thetaGroundC = thetaGroundC,
            lclPressureHpa = lclP,
            lclAltM = lclAltM,
            lclTempC = lclT,
            lfcAltM = lfcAltM,
            elAltM = elAltM,
            capeJkg = cape.roundToInt().coerceAtLeast(0),
            cinJkg = cin.roundToInt().coerceAtMost(0),
            parcelPoints = parcelPoints,
            dryAdiabatPoints = dryPoints,
            mixingRatioPoints = mixPoints,
            moistAdiabatPoints = moistPoints
        )
    }

    /**
     * Calcule les métriques globales de référence pour le pas horaire (depuis la surface modèle).
     */
    fun computeStepMetrics(step: EmagramStep, modelOrogM: Float? = null): EmagramStepMetrics {
        val levels = step.levels.sortedBy { it.altM }
        if (levels.size < 2) {
            return EmagramStepMetrics(null, null, null, null, null, null, null, null, 0, 0, null, null)
        }
        val sfc = levels.first()

        // 1. Iso 0°C (premier croisement de T=0°C depuis la surface, ou null si déjà <= 0°C)
        var iso0M: Int? = null
        if (sfc.tempC <= 0f) {
            iso0M = sfc.altM.roundToInt()
        } else {
            for (i in 0 until levels.size - 1) {
                val a = levels[i]
                val b = levels[i + 1]
                if (a.tempC >= 0f && b.tempC <= 0f && a.tempC != b.tempC) {
                    val f = a.tempC / (a.tempC - b.tempC)
                    iso0M = (a.altM + (b.altM - a.altM) * f).roundToInt()
                    break
                }
            }
        }

        // 2. Simulation surface brute (offset = 0°C) pour LCL, CAPE, CIN, LFC, EL
        val sim = simulateParcelFromCursor(step, sfc.altM, 0f)

        // 3. CCL & Tcon (intersection de la ligne w au sol avec la courbe T environnementale)
        val wSfc = mixingRatioKgKg(sfc.dewPointC.toDouble(), sfc.pressureHpa.toDouble())
        var cclM: Int? = null
        var cclP: Float? = null
        var cclT: Float? = null
        for (i in 0 until levels.size - 1) {
            val a = levels[i]
            val b = levels[i + 1]
            val dA = mixingRatioKgKg(a.tempC.toDouble(), a.pressureHpa.toDouble()) - wSfc
            val dB = mixingRatioKgKg(b.tempC.toDouble(), b.pressureHpa.toDouble()) - wSfc
            if (dA >= 0.0 && dB <= 0.0 && dA != dB) {
                val f = (dA / (dA - dB)).toFloat()
                cclM = (a.altM + (b.altM - a.altM) * f).roundToInt()
                cclP = exp(ln(a.pressureHpa) + (ln(b.pressureHpa) - ln(a.pressureHpa)) * f)
                cclT = a.tempC + (b.tempC - a.tempC) * f
                break
            }
        }
        val tconC = if (cclP != null && cclT != null) {
            ((cclT + 273.15) * (sfc.pressureHpa.toDouble() / cclP.toDouble()).pow(KAPPA) - 273.15).toFloat()
        } else {
            null
        }

        // 4. Cisaillement vectoriel 0–6 km (au-dessus de la surface du modèle)
        val baseAlt = modelOrogM ?: sfc.altM
        val topTargetAlt = baseAlt + 6000f
        val shear06Ms = if (levels.last().altM >= baseAlt + 2500f) {
            val top = interpolateEnvAtAlt(levels, min(topTargetAlt, levels.last().altM))
            val ux0 = -sfc.windSpeedMs * kotlin.math.sin(sfc.windDirDeg * kotlin.math.PI / 180.0)
            val vy0 = -sfc.windSpeedMs * kotlin.math.cos(sfc.windDirDeg * kotlin.math.PI / 180.0)
            val ux6 = -top.windSpeedMs * kotlin.math.sin(top.windDirDeg * kotlin.math.PI / 180.0)
            val vy6 = -top.windSpeedMs * kotlin.math.cos(top.windDirDeg * kotlin.math.PI / 180.0)
            hypot(ux6 - ux0, vy6 - vy0).toFloat()
        } else {
            null
        }

        // 5. Nébulosité max (%)
        val maxCloudPct = levels.mapNotNull { it.cloudPct }.maxOrNull()

        return EmagramStepMetrics(
            iso0M = iso0M,
            lclM = sim.lclAltM?.roundToInt(),
            cclM = cclM,
            cclPressureHpa = cclP,
            cclTempC = cclT,
            tconC = tconC,
            lfcM = sim.lfcAltM?.roundToInt(),
            elM = sim.elAltM?.roundToInt(),
            capeJkg = sim.capeJkg,
            cinJkg = sim.cinJkg,
            shear06Ms = shear06Ms,
            maxCloudPct = maxCloudPct
        )
    }
}
