/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import java.time.LocalDate
import java.time.Month

/**
 * Thèmes saisonniers et festifs ajoutant uniquement des éléments décoratifs
 * par-dessus l'interface et le fond météo existants (sans modifier la météo ni les couleurs de fond).
 */
enum class SeasonalTheme(
    val displayName: String,
    val description: String
) {
    NONE(
        displayName = "Classique",
        description = "Apparence standard"
    ),
    CHRISTMAS(
        displayName = "Noël",
        description = "Guirlande de sapin, ampoules lumineuses et houx"
    ),
    HALLOWEEN(
        displayName = "Halloween",
        description = "Citrouilles lumineuses, toiles d'araignée et chauves-souris"
    ),
    NEW_YEAR(
        displayName = "Nouvel An",
        description = "Guirlande d'étoiles dorées et confettis"
    ),
    VALENTINES(
        displayName = "Saint-Valentin",
        description = "Guirlande de cœurs et touches rosées"
    ),
    SPRING_EASTER(
        displayName = "Pâques",
        description = "Branches de cerisier sakura et œufs pastel"
    );

    companion object {
        /**
         * Calcule dynamiquement la date du dimanche de Pâques (calendrier grégorien, algorithme de Meeus/Jones/Butcher).
         */
        fun calculateEasterDate(year: Int): LocalDate {
            val a = year % 19
            val b = year / 100
            val c = year % 100
            val d = b / 4
            val e = b % 4
            val f = (b + 8) / 25
            val g = (b - f + 1) / 3
            val h = (19 * a + b - d - g + 15) % 30
            val i = c / 4
            val k = c % 4
            val l = (32 + 2 * e + 2 * i - h - k) % 7
            val m = (a + 11 * h + 22 * l) / 451
            val month = (h + l - 7 * m + 114) / 31
            val day = ((h + l - 7 * m + 114) % 31) + 1
            return LocalDate.of(year, month, day)
        }

        /**
         * Détecte automatiquement le thème festif correspondant à la date fournie,
         * en calculant dynamiquement les fêtes à date mobile (ex. Pâques).
         */
        fun detectForDate(date: LocalDate = LocalDate.now()): SeasonalTheme {
            val month = date.month
            val day = date.dayOfMonth
            val easterDate = calculateEasterDate(date.year)
            return when {
                // Noël : du 1er au 26 décembre (Avent jusqu'à la Saint-Étienne)
                month == Month.DECEMBER && day in 1..26 -> CHRISTMAS
                // Nouvel An : du 31 décembre au 3 janvier
                (month == Month.DECEMBER && day == 31) || (month == Month.JANUARY && day in 1..3) -> NEW_YEAR
                // Saint-Valentin : du 12 au 15 février
                month == Month.FEBRUARY && day in 12..15 -> VALENTINES
                // Pâques : du Vendredi Saint (J-2) au Lundi de Pâques (J+1), calculé dynamiquement chaque année
                !date.isBefore(easterDate.minusDays(2)) && !date.isAfter(easterDate.plusDays(1)) -> SPRING_EASTER
                // Halloween : du 25 octobre au 1er novembre
                (month == Month.OCTOBER && day in 25..31) || (month == Month.NOVEMBER && day == 1) -> HALLOWEEN
                else -> NONE
            }
        }
    }
}

/**
 * CompositionLocal permettant d'accéder au thème saisonnier actif depuis n'importe quel composable.
 */
val LocalSeasonalTheme = staticCompositionLocalOf { SeasonalTheme.NONE }
