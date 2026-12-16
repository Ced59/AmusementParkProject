# APF Mobile — application native durable

> **Architecture et conventions obligatoires de présentation :** [ARCHITECTURE.md](ARCHITECTURE.md). L'index des écrans et l'organisation par fonctionnalité y sont décrits. Statuts, preuves et gates : [registre de suivi](../docs/roadmaps/mobile-implementation/07-suivi.md).

Android et iOS partagent domaine, cas d'usage, adaptateurs et UI Compose (Kotlin Multiplatform + Compose Multiplatform). Le spike historique reste dans `experiments/imp-005`, hors de l'application durable.

**État au 16 décembre 2026** : version mobile `0.2.4` (voir `release-version.json`, versionnée indépendamment du Web). Trains 0.0 (cadrage/spike) et 0.1 (socle natif) terminés ; train 0.2 (packs offline) construit et en convergence sur IMP-021, **Gate B non franchie** : aucun vrai pack public qualifié ni diffusé, readiness des packs OFF par défaut côté serveur.

Capacités présentes dans l'application durable :

- catalogue public réel en lecture seule : liste paginée, recherche par nom, fiche parc résumée et compteurs publics, sur action explicite, sans données fictives dans le binaire (fixtures uniquement en tests) ;
- client OpenAPI reproductible et transport Ktor typé (IMP-009), sans cookies ni identifiants, erreurs explicites et annulation propagée ; aucun scraping de l'interface Web ;
- thème Compose V6, composants accessibles, navigation native et restauration, chaînes localisées en 8 langues ;
- présentation organisée par fonctionnalité (`presentation/features/`, `designsystem/`, `navigation/`, `diagnostics/`) ;
- observabilité privée et diagnostics Dev expurgés (IMP-013/013A), absents des variantes de production ;
- chaîne de packs offline en tranche Dev : contrat de manifeste signé, base locale SQLite, téléchargements reprenables vérifiés, installateur atomique avec rollback, choix/stockage/fraîcheur du pack, panneaux de recette Dev à scénarios synthétiques.

Pas encore présents : carte native, GPS, lecteur de plan officiel, session/journal de visite, compte, synchronisation, notifications — ce sont les trains 0.3 et suivants de la [roadmap](../docs/roadmaps/mobile-implementation-roadmap.md). iOS est compilé et testé en simulateur CI ; **aucune qualification sur iPhone physique** à ce jour.

## Build
- Windows JDK 17 / SDK 36 : `gradlew.bat :shared:testDebugUnitTest :androidApp:assembleDevDebug`.
- Linux : `./gradlew :shared:testDebugUnitTest :androidApp:assembleDevRelease`.
- macOS/Xcode : `./scripts/build-ios.sh` (simulateur Dev, pas de publication Apple).
- Dev Android `fun.amusementparks.dev`, debug suffix `.debug`, staging `fun.amusementparks.staging`, production `fun.amusementparks` ; aucune clé dans Gradle. Le canal de recette signé et sa procédure sont décrits dans [distribution/README.md](distribution/README.md).

## Recette
La recette physique Android suit le [workflow de recette](../docs/architecture/mobile-android-recipe-workflow-2026-12-05.md) : mise à jour APF Dev sans désinstallation, candidat signé identifié par PR/SHA/run, checklist ciblée sur le lot, acceptation explicite du propriétaire avant merge fonctionnel. Une PR purement documentaire n'exige ni APK ni recette physique. Les preuves de chaque lot sont consignées dans le [registre de suivi](../docs/roadmaps/mobile-implementation/07-suivi.md) ; un merge ne vaut ni recette ni passage de gate.
