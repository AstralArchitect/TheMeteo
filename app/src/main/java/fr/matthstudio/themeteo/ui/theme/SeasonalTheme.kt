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
        displayName = "Printemps / Pâques",
        description = "Branches de cerisier sakura et œufs pastel"
    );

    companion object {
        /**
         * Détecte automatiquement le thème festif correspondant à la date fournie.
         */
        fun detectForDate(date: LocalDate = LocalDate.now()): SeasonalTheme {
            val month = date.month
            val day = date.dayOfMonth
            return when {
                (month == Month.DECEMBER && day in 1..28) -> CHRISTMAS
                (month == Month.DECEMBER && day >= 29) || (month == Month.JANUARY && day <= 3) -> NEW_YEAR
                (month == Month.FEBRUARY && day in 10..15) -> VALENTINES
                (month == Month.MARCH && day >= 20) || (month == Month.APRIL && day <= 20) -> SPRING_EASTER
                (month == Month.OCTOBER && day >= 20) || (month == Month.NOVEMBER && day == 1) -> HALLOWEEN
                else -> NONE
            }
        }
    }
}

/**
 * CompositionLocal permettant d'accéder au thème saisonnier actif depuis n'importe quel composable.
 */
val LocalSeasonalTheme = staticCompositionLocalOf { SeasonalTheme.NONE }
