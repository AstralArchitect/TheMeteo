/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.utilClasses

import kotlin.math.abs
import kotlin.math.floor

/**
 * Arrondi standard à l'entier le plus proche, au supérieur en valeur absolue lorsque la fraction
 * vaut 0.5 (half away from zero : sign(x) * floor(|x| + 0.5), sans biais de représentation
 * flottante autour de 0.5).
 */
fun round(value: Double): Double {
    if (value.isNaN() || value.isInfinite()) return value
    val ax = abs(value)
    val f = floor(ax)
    val r = if ((ax - f) >= 0.5) f + 1.0 else f
    if (r == 0.0) return 0.0
    return if (value < 0.0) -r else r
}

/**
 * Version Float de l'arrondi standard à l'unité (half away from zero).
 */
fun round(value: Float): Float {
    if (value.isNaN() || value.isInfinite()) return value
    return round(value.toDouble()).toFloat()
}

fun Double.roundToInt(): Int {
    if (isNaN()) throw IllegalArgumentException("Cannot round NaN value.")
    if (this >= Int.MAX_VALUE.toDouble()) return Int.MAX_VALUE
    if (this <= Int.MIN_VALUE.toDouble()) return Int.MIN_VALUE
    return round(this).toInt()
}

fun Float.roundToInt(): Int {
    if (isNaN()) throw IllegalArgumentException("Cannot round NaN value.")
    return toDouble().roundToInt()
}

fun Double.roundToLong(): Long {
    if (isNaN()) throw IllegalArgumentException("Cannot round NaN value.")
    if (this >= Long.MAX_VALUE.toDouble()) return Long.MAX_VALUE
    if (this <= Long.MIN_VALUE.toDouble()) return Long.MIN_VALUE
    return round(this).toLong()
}

fun Float.roundToLong(): Long {
    if (isNaN()) throw IllegalArgumentException("Cannot round NaN value.")
    return toDouble().roundToLong()
}
