/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.data

import kotlinx.serialization.Serializable

@Serializable
enum class BentoCardType {
    VIGILANCE,
    RAIN_WITHIN_HOUR,
    HOURLY_FORECAST,
    DAILY_FORECAST,
    AIR_QUALITY,
    POLLEN,
    SUN_DETAILS,
    RAIN_RADAR,
    EMAGRAM,
    ADDITIONAL_INFOS;

    /**
     * Indique si la carte occupe une position fixe et ne peut pas être déplacée.
     */
    val isFixedPosition: Boolean
        get() = this == VIGILANCE || this == RAIN_WITHIN_HOUR || this == ADDITIONAL_INFOS

    /**
     * Source unique de vérité pour savoir si cette carte peut être réorganisée.
     */
    fun isReorderable(
        isRadarAvailable: Boolean = true,
        isEmagramAvailable: Boolean = true
    ): Boolean {
        if (isFixedPosition) return false
        if (this == RAIN_RADAR && !isRadarAvailable) return false
        if (this == EMAGRAM && !isEmagramAvailable) return false
        return true
    }

    companion object {
        /**
         * Normalise un ordre sauvegardé : dédoublonne, ajoute les nouvelles cartes à leur
         * emplacement par défaut, retire le radar en build FOSS et garantit les positions fixes.
         */
        fun normalizeOrder(
            savedOrder: List<BentoCardType>,
            isFossBuild: Boolean = false
        ): List<BentoCardType> {
            val result = savedOrder.distinct().toMutableList()

            // Ajouter les cartes manquantes
            val missing = entries.filter { it !in result }
            missing.forEach { missingCard ->
                when (missingCard) {
                    RAIN_RADAR -> {
                        val sunIndex = result.indexOf(SUN_DETAILS)
                        if (sunIndex != -1) result.add(sunIndex, missingCard) else result.add(missingCard)
                    }
                    RAIN_WITHIN_HOUR -> {
                        val vigilanceIndex = result.indexOf(VIGILANCE)
                        if (vigilanceIndex != -1) result.add(vigilanceIndex + 1, missingCard) else result.add(missingCard)
                    }
                    EMAGRAM -> {
                        val additionalIndex = result.indexOf(ADDITIONAL_INFOS)
                        if (additionalIndex != -1) result.add(additionalIndex, missingCard) else result.add(missingCard)
                    }
                    else -> result.add(missingCard)
                }
            }

            // Supprimer le radar en mode FOSS
            if (isFossBuild) {
                result.remove(RAIN_RADAR)
            }

            // Forcer VIGILANCE à 0
            val vIdx = result.indexOf(VIGILANCE)
            if (vIdx != 0 && vIdx != -1) {
                result.removeAt(vIdx)
                result.add(0, VIGILANCE)
            }

            // Forcer RAIN_WITHIN_HOUR à 1 (juste après VIGILANCE)
            val rIdx = result.indexOf(RAIN_WITHIN_HOUR)
            if (rIdx != 1 && rIdx != -1) {
                result.removeAt(rIdx)
                result.add(1, RAIN_WITHIN_HOUR)
            }

            // Forcer ADDITIONAL_INFOS à la fin
            val aIdx = result.indexOf(ADDITIONAL_INFOS)
            if (aIdx != -1 && aIdx != result.size - 1) {
                result.removeAt(aIdx)
                result.add(ADDITIONAL_INFOS)
            }

            return result.toList()
        }
    }
}
