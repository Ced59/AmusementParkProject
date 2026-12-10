# APF Mobile — application native durable 0.1.0

> **Architecture et conventions obligatoires de présentation :** [ARCHITECTURE.md](ARCHITECTURE.md). L’index des écrans et la migration progressive vers une organisation par fonctionnalité y sont décrits. Le paragraphe historique ci-dessous décrit le premier lot 0.1.0, et non toutes les capacités actuelles.

Android et iOS partagent domaine, cas d'usage, adaptateur HTTP et UI Compose. Le spike historique reste dans experiments/imp-005, sans SDK MapLibre dans ce nouveau binaire. Le premier écran est un catalogue réel en lecture seule : liste paginée, recherche par nom, fiche résumée et compteurs publics. Pas de compte, GPS, télémétrie, pack ni mutation. Démarrage sans réseau, consultation sur action explicite. Aucun jeu de données fictif dans le binaire ; fixtures uniquement en tests. Pas de cache persistant de catalogue dans ce premier lot.

## Build
- Windows JDK 17 / SDK 36 : `gradlew.bat :shared:testDebugUnitTest :androidApp:assembleDevDebug`.
- Linux : `./gradlew :shared:testDebugUnitTest :androidApp:assembleDevRelease`.
- macOS/Xcode : `./scripts/build-ios.sh` (simulateur Dev, pas de publication Apple).
- Dev Android `fun.amusementparks.dev`, debug suffix `.debug`, staging `fun.amusementparks.staging`, production `fun.amusementparks` ; aucune clé dans Gradle. Dev/prod utilisent uniquement les GET publics HTTPS ; staging Android est non configuré et bloque le réseau. L'hôte iOS de recette est explicitement Dev ; provisioning et packaging iOS staging/production restent ultérieurs. Le catalogue de versions directes est épinglé ; inventaire transitif et verrouillage complet à valider sur résolution réelle.

Contrats actuels : GET /api/parks?visibleOnly=true&cardView=true&page=1&size=20&query=... et GET /api/parks/{id}/detail-summary, DTO HTTP ciblés. Client Ktor borné à 512 KiB, sans cookies/identifiants, redirects désactivés, erreurs explicites, annulation propagée. Ce n'est pas le client OpenAPI définitif IMP-009 ; le futur contrat généré remplacera l'adaptateur sans modifier le domaine. Aucun scraping de l'interface web.

## Recette
Mettre à jour APF Dev sans désinstaller, ouvrir, afficher les parcs, chercher Le Fleury et un autre parc, ouvrir une fiche, vérifier les noms et compteurs contre le site, retour, pagination, recherche sans résultat, mode avion (erreur claire, pas de crash), retour réseau et nouvelle recherche. Recette Android explicite sur APK signé du SHA exact. Le thème complet, les ressources multilingues, la navigation durable/restauration, les cartes, packs et permissions, et la recette physique iOS restent à leurs lots.
