# TheMeteo — Application Android

## Présentation de l'application
TheMeteo est un projet développé et maintenu par **AstralArchitect**. C'est une application météo pour téléphone Android qui a comme philosophie : *« La météo détaillée mais compréhensible par tous. »*

### Pourquoi avoir développé cette application
Aujourd'hui, il existe plein d'applications de prévision météorologique. Étant un ancien utilisateur de celles-ci mais passionné de météo, j'ai fait un constat : il existe peu, voire pas, d'applications de météo qui soient simples d'utilisation, détaillées, fidèles et **SANS PUB**.

J'ai donc décidé de programmer ma propre application — ainsi que son [backend dédié](https://github.com/AstralArchitect) pour traiter directement les données des modèles officiels sans dépendre d'un serveur coûteux.

### Quels en sont les principes
Aucun modèle météorologique ne peut fournir des prévisions fiables à l'heure près à 15 jours d'échéance. Beaucoup d'applications font le choix de les afficher quand même ; pas TheMeteo.

L'application découpe la prévision en **3 horizons**, chacun présenté de la manière la plus honnête et lisible possible :
- **Court terme (J+0 à J+1)** : prévisions heure par heure haute résolution (AROME 0,025° + PE-AROME sur la France, IFS 0,25° dans le reste du monde), sur une fenêtre universelle de `-12 h` à `+60 h` autour de 00:00 UTC afin de couvrir tous les fuseaux horaires.
- **Moyen terme (J+2 à J+8)** : prévisions issues des 50 membres d'IFS Ensemble (pas de 3 h), avec visualisation de la tendance médiane et de l'incertitude (**centiles P10 / P50 / P90**).
- **Long terme (J+8 à J+14)** : prévisions issues d'AIFS-ENS regroupées par clustering en **scénarios** probabilisés (jusqu'à 3 scénarios distincts affichés par jour).

Pour rester accessible à tous sans brider les passionnés, l'interface propose un **Mode Expert** activable dans les paramètres : désactivé par défaut pour garder des courbes épurées, il révèle lorsqu'il est activé les centiles P10/P90, le 90e centile de précipitations (Q90), la couverture nuageuse détaillée par étage (bas / moyen / haut) ainsi que le détail avancé des scénarios long terme.

## Identité visuelle
TheMeteo arbore une identité visuelle baptisée **Hardware Cloud** :
- La moitié gauche du nuage laisse apparaître des pistes de circuits imprimés, évoquant la puissance de calcul et les modèles numériques derrière chaque prévision.
- La moitié droite conserve la forme organique du nuage, rappelant que la technique reste au service de la compréhension de la nature, accompagnée de la signature « A » d'AstralArchitect.
- L'icône supporte les **icônes adaptatives et monochromes** d'Android (Material You).

## Fonctionnalités

### 1. Écran principal personnalisable (Bento)
L'écran principal s'adapte dynamiquement aux conditions météo et à l'heure du jour. Il est organisé sous forme de cartes **Bento** dont l'ordre est librement personnalisable :
- **Conditions actuelles** : température, ressenti, icône animée (Lottie) et description synthétique.
- **Alertes de vigilance (Météo-France)** : affichage des vigilances pertinentes sur les départements français, avec détail des phénomènes, niveaux et plages horaires au clic.
- **Pluie dans l'heure** : suivi minute par minute des précipitations imminentes lorsque disponibles.
- **Prévisions horaires & journalières** : aperçu rapide de la journée et des jours suivants, avec accès direct aux graphiques détaillés.
- **Astronomie (Soleil & Lune)** : lever/coucher, durée du jour, phase et illumination lunaires, trajectoire solaire sinusoïdale (y compris aux latitudes polaires) et boussole interactive (`SunMoonCompass`) utilisant les capteurs du téléphone.
- **Qualité de l'air & Pollen** : indice AQI (norme européenne FRA/EUR ou universelle Google au choix), détail par polluant, recommandations de santé et prévisions polliniques sur 3 jours.
- **Mini-carte radar** : aperçu des pluies autour du lieu sélectionné avec ouverture en plein écran.
- **Informations complémentaires** : pression, humidité, point de rosée, vent et rafales, couverture nuageuse, probabilités de pluie et d'orage.

### 2. Prévisions sur 14 jours & graphiques détaillés
- **Vue journalière (`DayChooserActivity`)** : liste lisible sur 14 jours regroupant température min/max, icône météo, cumuls de précipitations et rafales, avec accès direct aux graphiques de chaque journée.
- **Graphiques interactifs (`DayGraphsActivity`)** :
  - *Court terme (J+0 à J+1)* : température, température ressentie, probabilité de précipitations, précipitations (avec pluie/neige séparées si pertinent et Q90 en mode expert), vitesse/direction/rafales de vent, humidité, point de rosée, couverture nuageuse (totale ou par étage bas/moyen/haut en mode expert) et pression atmosphérique.
  - *Moyen terme (J+2 à J+8)* : courbes lissées par pas de 3 h avec affichage des **centiles P10 / P50 / P90** en mode expert pour la température, le ressenti, le vent, les rafales, l'humidité, la nébulosité et la pression, ainsi que les probabilités et cumuls de précipitations.
  - *Long terme (J+8 à J+14)* : vue dédiée (`LongTermDay`) présentant jusqu'à **3 scénarios probabilisés** par journée afin de visualiser concrètement les évolutions possibles.

### 3. Radar de pluie interactif
- Carte fluide (`RainMapActivity`, basée sur `osmdroid` et les fonds CartoDB clair/sombre) superposée aux tuiles **RainViewer**.
- Animation temporelle (Play/Pause) et curseur manuel pour parcourir l'historique récent et l'évolution à court terme des précipitations, avec légende d'intensité intégrée.

### 4. Gestion des lieux & géolocalisation
- Liste de **lieux favoris** réorganisables avec aperçu immédiat de leur météo et sélection d'un lieu par défaut.
- **Position GPS dynamique** : adaptation automatique de la précision selon la permission accordée (exacte ou approximative) avec repli sur la dernière position connue.
- **Recherche de ville** par autocomplétion ou sélection précise sur carte (**Google Maps**).

### 5. Widgets d'écran d'accueil
Trois widgets développés avec **Jetpack Glance**, redimensionnables et personnalisables via un écran de configuration dédié (`WidgetSettingsActivity` : choix du lieu, thème, transparence, etc.) :
- **Widget météo actuelle** (`WeatherWidget`) : format compact 2×1 affichant les conditions actuelles.
- **Widget journalier** (`DailyWeatherWidget`) : format 3×2 centré sur la prévision du jour.
- **Widget Aujourd'hui & Demain** (`TodayTomorrowWeatherWidget`) : format étendu 4×3 offrant un résumé détaillé d'aujourd'hui et de demain.

### 6. Notifications météo en arrière-plan
Gérées via **WorkManager** (`WeatherNotificationWorker`) et activables indépendamment dans les paramètres :
- **Alertes de pluie** : prévient à l'approche d'un épisode pluvieux.
- **Alertes de vigilance** : notifie les changements de niveau de vigilance Météo-France sur vos lieux suivis.

### 7. Paramètres & personnalisation
- **Thème** : fixe, **Système (Material You)** ou **Météo dynamique**.
- **Mode Expert** : bascule instantanée entre affichage simplifié et courbes avancées (centiles P10/P90, Q90, nébulosité par étage).
- **Unités** : température (`°C`, `°F`, `K`), vent (`km/h`, `mph`), arrondi des valeurs à l'entier.
- **Norme AQI** : Européenne (FRA/EUR) ou Universelle (Google).
- **Écran par défaut** : ouverture sur la vue *Actuel* ou *Journalier*, activation/désactivation des icônes animées.
- **Vie privée** : les rapports de plantage Firebase Crashlytics sont **strictement opt-in** (désactivés par défaut et totalement absents des builds `debug`, `releaseNoFirebase` et `foss`).

## Fonctionnement côté client

Plutôt que d'interroger une API traditionnelle payante, l'application exploite directement les fichiers binaires générés par le backend sur **Cloudflare R2** (`arome_short_term.bin`, `ifs_short_term.bin`, `global_extended_forecast.bin` et leurs fichiers `*_metadata.json`).

```text
  ┌───────────────────────────┐
  │ Cloudflare R2 (CDN)       │  *_metadata.json + 3 fichiers .bin
  └────────────┬──────────────┘
               │ 1. Lecture des métadonnées (grille, run UTC)
               │ 2. Calcul de l'offset exact en O(1) depuis Lat/Lon
               │ 3. Requête HTTP Range (quelques Ko seulement)
               ▼
  ┌───────────────────────────┐
  │ Application Android       │  Décodage Protobuf 3 (Float16 / Int8)
  │ WeatherService            │  Cache LRU RAM + disque (NewWeatherCache)
  └───────────────────────────┘
```

- **Ultra-léger sur le réseau** : grâce à la taille fixe de chaque point dans les fichiers binaires, l'application calcule l'offset exact correspondant aux coordonnées GPS et ne télécharge que quelques kilo-octets par requête **HTTP Range**, même avec une connexion faible.
- **Mode hors-ligne & cache intelligent** : [`NewWeatherCache`](app/src/main/java/fr/matthstudio/themeteo/NewWeatherCache.kt) combine un cache LRU en mémoire vive et une persistance sur disque indexée par point de grille et heure de run UTC, permettant un affichage instantané au lancement et en cas de perte réseau.
- **Contrat binaire** : la structure exacte des payloads Protobuf 3 (données packées en `Float16` IEEE 754 et entiers 8 bits) est définie dans [`app/src/main/proto/themeteo.proto`](app/src/main/proto/themeteo.proto) et décodée par [`BinaryDecoder.kt`](app/src/main/java/fr/matthstudio/themeteo/BinaryDecoder.kt).

## Architecture du projet

L'application est entièrement écrite en **Kotlin** avec **Jetpack Compose** (Material 3) selon une architecture **MVVM** découpée par fonctionnalité.

### Stack technique
- **UI** : Jetpack Compose, Material 3, Lottie (icônes animées), Coil
- **Widgets** : Jetpack Glance (`androidx.glance:glance-appwidget`)
- **Réseau & sérialisation** : Ktor Client (OkHttp), Protobuf Lite (`protobuf-kotlin-lite`), Kotlinx Serialization
- **Persistance & arrière-plan** : Jetpack DataStore (Preferences), cache disque/LRU maison, WorkManager
- **Cartes & localisation** : `osmdroid` (radar RainViewer), Google Maps Compose (sélection de lieu), Play Services Location

### Structure principale (`app/src/main/java/fr/matthstudio/themeteo/`)
- `forecastMainActivity/` : écran principal Bento, dialogues détaillés (soleil/lune, qualité de l'air, pollen, vigilance) et ViewModel.
- `dayChoserActivity/` : vue liste des prévisions sur 14 jours.
- `dayGraphsActivity/` : graphiques court terme, courbes P10/P50/P90 moyen terme et vue scénarios long terme (`LongTermDay.kt`).
- `rainMapActivity/` : carte radar interactive RainViewer.
- `widget/` : les 3 widgets Glance (`WeatherWidget`, `DailyWeatherWidget`, `TodayTomorrowWeatherWidget`) et leur gestion de cache.
- `notifications/` : worker de suivi météo en arrière-plan et gestion des alertes.
- `utilsActivities/` : écran de lancement/onboarding, paramètres, configuration des widgets et crédits.
- `data/` & `utilClasses/` : repositories DataStore, géolocalisation, calculs astronomiques (`SunCalculator`, `MoonCalculator`), convertisseurs d'unités et modèles environnementaux.
- `WeatherService.kt`, `BinaryDecoder.kt`, `NewWeatherCache.kt` : couche réseau HTTP Range, décodage binaire Protobuf et gestion du cache.

## Compilation et variantes de build

### Prérequis
- **Android Studio** (version récente prenant en charge AGP et Kotlin 2.x)
- **JDK 17**
- Android **minSdk 26** (Android 8.0) — **targetSdk / compileSdk 37**

### Configuration des clés API
Le projet utilise le *Secrets Gradle Plugin*. Si aucun fichier `local.properties` ne fournit de clés privées, les valeurs vides par défaut de [`secrets.defaults.properties`](secrets.defaults.properties) sont utilisées afin que le projet compile sans erreur :

```properties
MAPS_API_KEY=...
METEO_FRANCE_VIGILANCE_API_KEY=...
CARTODB_API_KEY=...
```

> [!NOTE]
> Les prévisions météo principales (AROME, IFS, AIFS-ENS via le backend R2) fonctionnent sans aucune clé privée. Les clés ci-dessus ne concernent que les fonctionnalités complémentaires (Google Maps, vigilance Météo-France, tuiles CartoDB).

### Variantes de build
Quatre variantes sont définies dans [`app/build.gradle.kts`](app/build.gradle.kts) :
- `debug` : version de développement (suffixe `.debug`, Firebase désactivé).
- `release` : version de production minifiée avec R8 (Firebase Crashlytics opt-in).
- `releaseNoFirebase` : version release compilée sans Firebase ni Google Services (`FIREBASE_ENABLED = false`).
- `foss` : variante dédiée aux distributions libres (basée sur `releaseNoFirebase`, sans Firebase ni clés privées obligatoires).

Exemples de commandes Gradle :

```bash
# Compiler la version de développement
./gradlew :app:assembleDebug

# Compiler la version FOSS (sans Firebase ni clés privées)
./gradlew :app:assembleFoss
```

## Licence et sources de données

- **Code source** : distribué sous licence [GNU GPL v3](LICENSE) — Copyright (C) 2026 AstralArchitect.
- **Logo et identité visuelle** : tous droits réservés à AstralArchitect.
- **Sources de données** :
  - Prévisions météorologiques : [Météo-France](https://meteofrance.com/) (AROME / PE-AROME / Vigilance / Pluie dans l'heure) et [ECMWF](https://www.ecmwf.int/) (IFS / IFS Ensemble / AIFS-ENS)
  - Qualité de l'air, pollen et cartographie de sélection : Google Maps Platform
  - Radar de précipitations : [RainViewer](https://www.rainviewer.com/)
