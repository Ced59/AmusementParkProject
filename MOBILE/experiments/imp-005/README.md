# IMP-005 — prototype jetable Kotlin / Compose Multiplatform

Projet de faisabilité, pas l'application distribuée. Identifiant Android historique `com.amusementparks.spike` remplacé par le canal Dev `fun.amusementparks.dev` (APK release à signer hors Gradle). Le debug de CI utilise `fun.amusementparks.dev.debug`, distinct du canal stable ; l’identifiant simulateur iOS reste celui du spike. Deux écrans communs (test API et à propos), moteurs Ktor OkHttp/Darwin injectés, aucune permission autre qu'Internet Android, aucun compte ni tracking. Aucun appel automatique : un clic = un GET public limité sur le résumé du Fleury, sans authentification ni retry. Erreurs HTTP, réseau, contrat, taille et annulation couvertes par fixtures synthétiques. Aucun changement de catalogue.

## Toolchain candidate

Kotlin 2.3.21, Compose Multiplatform 1.10.3, AGP 8.13.2, Gradle 8.14.3, JDK 17, SDK Android 36/min 24, iOS min 16.0, Xcode 26.0.x, Ktor 3.4.3, serialization 1.10.0, coroutines 1.10.2. Versions candidates jusqu'aux preuves CI et gate A, pas les minimums commerciaux finaux. AGP 8.x et AndroidTarget retenus pour ce spike jetable ; le socle durable évaluera le plugin Android KMP recommandé. Compatibilité : https://kotlinlang.org/docs/multiplatform/multiplatform-compatibility-guide.html ; https://developer.android.com/build/releases/agp-8-13-0-release-notes ; https://kotlinlang.org/docs/multiplatform/whats-new-compose-110.html ; https://ktor.io/docs/releases.html.
Gradle wrapper officiel v8.14.3 : distribution et jar SHA-256 selon https://gradle.org/release-checksums/ ; vérifier jar avant exécution. Dépendances principales Kotlin/CMP/Ktor/AndroidX Apache-2.0 ; inventaire transitif et scan à confirmer sur graphe résolu.

## Windows / Android

Installer Android Studio, JDK 17 (Gradle JDK), Android SDK Platform 36 et platform-tools. Ouvrir ce dossier comme projet Gradle. Depuis PowerShell :
```powershell
cd MOBILE/experiments/imp-005
.\gradlew.bat :shared:testDebugUnitTest :androidApp:assembleDebug :androidApp:assembleRelease :androidApp:bundleRelease
adb devices
adb install -r androidApp/build/outputs/apk/debug/androidApp-debug.apk
```
Le debug APK signé par clé debug est installable séparément ; il ne constitue PAS une mise à jour du canal Dev stable. Release APK/AAB non signés, aucune distribution store. Le test terrain (ouvrir, À propos/Retour, Tester l'API, avion puis retry) doit être réellement exécuté et documenté ; vérifier ID, version, erreurs et absence de permissions sensibles. Le debug APK peut ne pas être réinstallable si signé par une autre clé debug ; ne jamais désinstaller APF Dev stable pour résoudre ce cas. Le prototype historique peut cohabiter jusqu’à validation de la transition. Voir [procédure de signature Dev](../../distribution/README.md). Ne pas installer sur un appareil partagé sans accord.

## macOS / iOS

Xcode 26.0.x et JDK 17 : `./scripts/build-ios.sh` (framework Kotlin, tests common sur simulateur, compilation et liaison hôte SwiftUI, app simulateur non signée). Démarrer un simulateur compatible avec Xcode, puis `xcrun simctl install booted build/ios/Spike.app` et `xcrun simctl launch booted com.amusementparks.spike`. Pas de TestFlight, d'identité de signature ni de preuve iPhone physique. Un échec de liaison ou SDK indisponible bloque la preuve iOS.

## Preuves à obtenir

CI des deux plateformes, dépendances exactes et vulnérabilités, APK sur appareil réel, résultat API réel/avion, AAB release signé dans un environnement protégé explicitement autorisé. Aucun secret de distribution nécessaire ou injecté dans la CI PR. Aucun SDK payant ni nouveau service. Le prototype ne permet pas de déclarer la gate A franchie. Le manifeste mobile partagé pilote la version Android et celle de l'app iOS.
