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
            TemperatureUnit.FAHRENHEIT -> (celsius.toDouble() * 9.0 / 5.0).toInt() + 32
            TemperatureUnit.KELVIN -> celsius + 273
        }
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
     * Retourne le symbole correspondant à l'unité de température avec le ° si nécéssaire
     */
    fun getSymbolWithDegree(unit: TemperatureUnit): String {
        return when (unit) {
            TemperatureUnit.CELSIUS -> "°C"
            TemperatureUnit.FAHRENHEIT -> "°F"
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
            if (raw.isNaN() || raw.isInfinite()) {
                return df.format(raw)
            }
            val formatted = df.format(BigDecimal(value.toString()))
            val minusZero = "${symbols.minusSign}0"
            if (formatted == minusZero) "0" else formatted
        } else {
            value.toString()
        }
    }

    /**
     * Convertit, arrondit éventuellement et formate une température avec son symbole.
     */
    fun formatTemperature(
        celsius: Float?,
        unit: TemperatureUnit,
        roundToInt: Boolean,
        showUnitSymbol: Boolean = true,
        showDegreeSymbol: Boolean = true
    ): String {
        if (celsius == null) return "--"
        
        val converted = convertTemperature(celsius, unit)
        val formatted = if (roundToInt) {
            converted.roundToInt().toString()
        } else {
            formatValue(converted)
        }

        val symbol = getSymbol(unit)

        return if (showDegreeSymbol && symbol != "K") {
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
     * Convertit une vitesse de vent de m/s vers l'unité cible (km/h ou mph).
     */
    fun convertWind(ms: Float, to: WindUnit): Float {
        val kph = ms * 3.6f
        return when (to) {
            WindUnit.KPH -> kph
            WindUnit.MPH -> kph * 0.621371f
        }
    }

    /**
     * Formate une vitesse de vent (en m/s) avec son symbole.
     */
    fun formatWind(ms: Float, unit: WindUnit): String {
        val converted = convertWind(ms, unit)
        val formatted = formatValue(converted)
        val symbol = when (unit) {
            WindUnit.KPH -> "km/h"
            WindUnit.MPH -> "mph"
        }
        return "$formatted $symbol"
    }

    /**
     * Convertit une direction en degrés (0-360°) en orientation cardinale (ex: S-O, N, E, etc.).
     */
    fun degreesToCardinal(degrees: Float): String {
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
    if (v >= 0.02 && v < 0.1) {
        return "<${UnitConverter.formatValue(0.1)}"
    }
    if (v < 0.02) {
        return "0"
    }
    return UnitConverter.formatValue(v)
}
