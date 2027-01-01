/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.utilClasses

import fr.matthstudio.themeteo.data.TemperatureUnit
import fr.matthstudio.themeteo.data.WindUnit
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Utilitaire pour la conversion et le formatage des unités.
 */
object UnitConverter {

    /**
     * Convertit une température de Celsius vers l'unité cible.
     */
    fun convertTemperature(celsius: Float, to: TemperatureUnit): Float {
        return when (to) {
            TemperatureUnit.CELSIUS -> celsius
            TemperatureUnit.FAHRENHEIT -> (celsius * 9 / 5) + 32
            TemperatureUnit.KELVIN -> celsius + 273.15f
        }
    }

    fun convertTemperature(celsius: Int, to: TemperatureUnit): Int {
        return when (to) {
            TemperatureUnit.CELSIUS -> celsius
            TemperatureUnit.FAHRENHEIT -> (celsius.toDouble() * 9.0 / 5.0 + 32.0).roundToInt()
            TemperatureUnit.KELVIN -> (celsius.toDouble() + 273.15).roundToInt()
        }
    }

    /**
     * Arrondit au demi-degré le plus proche (0.5 ou entier), sans biais de -0.
     */
    fun snapToHalf(value: Float): Float {
        if (!value.isFinite()) return value
        val snapped = (value * 2f).roundToInt() / 2f
        return if (kotlin.math.abs(snapped) < 0.25f) 0f else snapped
    }

    /**
     * Retourne le symbole correspondant à l'unité de température.
     */
    fun getSymbol(unit: TemperatureUnit): String {
        return when (unit) {
            TemperatureUnit.CELSIUS -> "C"
            TemperatureUnit.FAHRENHEIT -> "F"
            TemperatureUnit.KELVIN -> "K"
        }
    }

    /**
     * Retourne le symbole correspondant à l'unité de température avec le ° si nécessaire (jamais pour K).
     */
    fun getSymbolWithDegree(unit: TemperatureUnit): String {
        return when (unit) {
            TemperatureUnit.CELSIUS -> "°C"
            TemperatureUnit.FAHRENHEIT -> "°F"
            TemperatureUnit.KELVIN -> "K"
        }
    }

    /**
     * Retourne le symbole compact affiché juste après la valeur (° pour °C/°F, K sans ° pour Kelvin).
     */
    fun getCompactSymbol(unit: TemperatureUnit): String {
        return when (unit) {
            TemperatureUnit.CELSIUS -> "°"
            TemperatureUnit.FAHRENHEIT -> "°"
            TemperatureUnit.KELVIN -> "K"
        }
    }

    /**
     * Formate une valeur numérique en chaîne de caractères lisible.
     */
    fun formatValue(value: Number): String {
        return if (value is Double || value is Float) {
            val symbols = DecimalFormatSymbols.getInstance(Locale.getDefault())
            val df = DecimalFormat("0.#", symbols).apply {
                roundingMode = RoundingMode.HALF_UP
            }
            val raw = value.toDouble()
            if (!raw.isFinite()) {
                return "--"
            }
            val formatted = df.format(BigDecimal.valueOf(raw))
            val minusZero = "${symbols.minusSign}0"
            if (formatted == minusZero) "0" else formatted
        } else {
            value.toString()
        }
    }

    /**
     * Formate une température déjà convertie en gardant la précision .5 ou l'entier.
     */
    fun formatHalfStepValue(value: Float): String {
        if (!value.isFinite()) return "--"
        val snapped = snapToHalf(value)
        val roundedInt = snapped.roundToInt().let { if (it == 0) 0 else it }
        return if (kotlin.math.abs(snapped - roundedInt) < 0.1f) {
            roundedInt.toString()
        } else {
            val symbols = DecimalFormatSymbols.getInstance(Locale.getDefault())
            DecimalFormat("0.0", symbols).format(snapped.toDouble())
        }
    }

    /**
     * Convertit, arrondit éventuellement et formate une température avec son symbole.
     * - Lorsque roundToInt est false : conserve le demi-degré (.5 ou entier).
     * - Pour Kelvin : n'affiche jamais le symbole °, affiche K à la place.
     */
    fun formatTemperature(
        celsius: Float?,
        unit: TemperatureUnit,
        roundToInt: Boolean,
        showUnitSymbol: Boolean = true,
        showDegreeSymbol: Boolean = true
    ): String {
        if (celsius == null || !celsius.isFinite()) return "--"

        val converted = convertTemperature(celsius, unit)
        val formatted = if (roundToInt) {
            converted.roundToInt().let { if (it == 0) 0 else it }.toString()
        } else {
            formatHalfStepValue(converted)
        }

        return if (unit == TemperatureUnit.KELVIN) {
            when {
                showUnitSymbol -> "$formatted K"
                showDegreeSymbol -> "$formatted K"
                else -> formatted
            }
        } else if (showDegreeSymbol) {
            if (showUnitSymbol) {
                "$formatted°${getSymbol(unit)}"
            } else {
                "$formatted°"
            }
        } else {
            if (showUnitSymbol) {
                "$formatted${getSymbol(unit)}"
            } else {
                formatted
            }
        }
    }

    /**
     * Formate une température compacte : "20°" / "20,5°" pour °C/°F, "293 K" / "293,5 K" pour Kelvin.
     */
    fun formatCompactTemperature(
        celsius: Float?,
        unit: TemperatureUnit,
        roundToInt: Boolean
    ): String = formatTemperature(
        celsius = celsius,
        unit = unit,
        roundToInt = roundToInt,
        showUnitSymbol = false,
        showDegreeSymbol = true
    )

    /**
     * Convertit une vitesse de vent de m/s vers l'unité cible (km/h, mph, m/s ou kt).
     */
    fun convertWind(ms: Float, to: WindUnit): Float {
        if (!ms.isFinite()) return Float.NaN
        return when (to) {
            WindUnit.KPH -> ms * 3.6f
            WindUnit.MPH -> ms * 2.2369363f
            WindUnit.MS -> ms
            WindUnit.KTS -> ms * 1.9438445f
        }
    }

    /**
     * Retourne le symbole d'unité de vent standardisé.
     */
    fun getWindSymbol(unit: WindUnit): String = when (unit) {
        WindUnit.KPH -> "km/h"
        WindUnit.MPH -> "mph"
        WindUnit.MS -> "m/s"
        WindUnit.KTS -> "kt"
    }

    /**
     * Formate une vitesse de vent (en m/s) avec son symbole en respectant roundToInt.
     */
    fun formatWind(ms: Float, unit: WindUnit, roundToInt: Boolean = false): String {
        if (!ms.isFinite()) return "--"
        val converted = convertWind(ms, unit)
        val formatted = if (roundToInt) {
            converted.roundToInt().let { if (it == 0) 0 else it }.toString()
        } else {
            formatValue(converted)
        }
        return "$formatted ${getWindSymbol(unit)}"
    }

    /**
     * Convertit une direction en degrés (0-360°) en orientation cardinale (ex: S-O, N, E, etc.).
     */
    fun degreesToCardinal(degrees: Float): String {
        if (!degrees.isFinite()) return "--"
        val normalized = (degrees % 360 + 360) % 360
        return when {
            normalized >= 337.5f || normalized < 22.5f -> "N"
            normalized < 67.5f -> "N-E"
            normalized < 112.5f -> "E"
            normalized < 157.5f -> "S-E"
            normalized < 202.5f -> "S"
            normalized < 247.5f -> "S-O"
            normalized < 292.5f -> "O"
            else -> "N-O"
        }
    }
}

/**
 * Extension pour simplifier l'appel depuis les types Number.
 */
fun Number.toSmartString(): String = UnitConverter.formatValue(this)

/**
 * Formate une hauteur de précipitations :
 * - [0.02, 0.1[ -> "<0.1" (ou "<0,1" selon la locale)
 * - < 0.02 -> "0"
 * - >= 0.1 -> formatage standard à 1 décimale
 */
fun Number.toPrecipString(): String {
    val v = this.toDouble()
    if (!v.isFinite()) {
        return "--"
    }
    if (v >= 0.02 && v < 0.1) {
        return "<${UnitConverter.formatValue(0.1)}"
    }
    if (v < 0.02) {
        return "0"
    }
    return UnitConverter.formatValue(v)
}

/**
 * Formate un cumul journalier de précipitations (pluie en mm ou neige en cm) :
 * - > 2 : arrondi à l'entier le plus proche
 * - <= 2 : formatage standard à 1 décimale
 */
fun Number.toDailyPrecipString(): String {
    val v = this.toDouble()
    if (!v.isFinite()) {
        return "--"
    }
    return if (v > 2.0) {
        v.roundToInt().toString()
    } else {
        UnitConverter.formatValue(v)
    }
}
