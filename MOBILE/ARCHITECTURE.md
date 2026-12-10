# APF Mobile — architecture et conventions de présentation

> Décision du 10 décembre 2026, à la demande du propriétaire : formaliser une organisation de la présentation par fonctionnalité. État de référence : `179cc4293cd4ce333792257fd8b64ff58cbaf95c` (master). **Cible obligatoire pour les nouveaux développements de présentation ; migration progressive de l'existant.** Ce document ne réalise aucune migration, ne valide aucun IMP et ne déclenche aucune publication.

## 1. Vue d'ensemble

APF Mobile partage son domaine, sa logique applicative et ses interfaces Compose entre Android et iOS, grâce à Kotlin Multiplatform et Compose Multiplatform. Il consomme l'API .NET existante ; il ne s'agit pas d'une WebView du site Angular. Les choix de framework et ADR restent décrits dans [la décision framework](../docs/architecture/mobile-framework-decision-2026-12-03.md) et [les ADR techniques](../docs/architecture/mobile-technical-adrs-2026-12-03.md). Les règles de contribution sont dans [AGENTS.md](../AGENTS.md).

| Emplacement | Responsabilité |
| --- | --- |
| `androidApp/` | Hôte Android, MainActivity, manifestes, flavors Dev/Staging/Production, packaging |
| `iosApp/` | Hôte Swift qui affiche le contrôleur Compose |
| `shared/src/commonMain/kotlin/apf/mobile/` | Domaine, application, infrastructure portable, présentation |
| `shared/src/androidMain/`, `iosMain/` | Adaptateurs propres aux OS (HTTP, stockage, cryptographie, etc.) |
| `shared/src/commonMain/composeResources/` | Ressources et chaînes localisées |
| `shared/src/commonTest/`, `androidUnitTest/`, `iosTest/` | Tests communs et spécifiques aux plateformes |
| `contracts/`, `tools/` | Contrats versionnés et génération/validation reproductibles |
| `experiments/` | Prototypes historiques, pas l'application courante |
| `qualification/`, `distribution/`, `scripts/` | Qualification, distribution Dev et scripts de build |

La Clean Architecture reste organisée en quatre packages dans commonMain, et non quatre modules Gradle distincts :

- `domain/` : modèles et invariants métier, sans Compose, Ktor ou dépendance OS.
- `application/` : cas d'usage, interfaces/ports, orchestration et politiques applicatives ; ne dépend pas de l'infrastructure ni de la présentation.
- `infrastructure/` : implémentations des ports, clients HTTP, DTO/mapping, packs et stockage.
- `presentation/` : UI Compose, état de présentation, navigation ; composition root autorisé à assembler les implémentations.

```mermaid
flowchart TD
    UI[Presentation : écrans et state holders] --> APP[Application : cas d'usage et ports]
    APP --> DOM[Domain : modèles et invariants]
    INF[Infrastructure : implémentations] --> APP
    INF --> DOM
    GRAPH[Composition root : AppGraph] --> UI
    GRAPH --> INF
    OS[Adaptateurs Android et iOS] --> INF
```

Le contrôle Gradle existant `verifyArchitecture` protège certains imports et participe aux tests ; il n'est pas une preuve exhaustive des frontières. L'injection reste manuelle ; aucune nouvelle bibliothèque DI/navigation n'est imposée par cette décision.

## 2. Organisation cible de la présentation

Chemin de base : `shared/src/commonMain/kotlin/apf/mobile/presentation/` (les packages Kotlin correspondent aux répertoires).

```text
presentation/
├── app/
│   ├── ApfApp.kt
│   ├── ApfShell.kt
│   └── AppGraph.kt
├── navigation/
│   ├── Destination.kt
│   ├── ApfNavigation.kt
│   └── NavigationSnapshot.kt
├── designsystem/
│   ├── theme/
│   │   ├── ApfTheme.kt
│   │   ├── ApfColors.kt
│   │   └── ApfTypography.kt
│   └── components/
│       ├── ApfAction.kt
│       ├── ApfPanel.kt
│       ├── ApfField.kt
│       └── ApfListEntry.kt
├── features/
│   ├── home/
│   │   └── HomeScreen.kt
│   ├── explore/
│   │   ├── ExploreScreen.kt
│   │   ├── ExploreViewModel.kt
│   │   └── ExploreUiState.kt
│   ├── parkdetail/
│   │   ├── ParkDetailScreen.kt
│   │   ├── ParkDetailViewModel.kt
│   │   ├── ParkDetailUiState.kt
│   │   └── components/
│   ├── settings/
│   │   └── AppearanceScreen.kt
│   ├── visit/
│   ├── passport/
│   └── downloads/
└── diagnostics/
    ├── DiagnosticsPanel.kt
    ├── PackRecipePanel.kt
    └── PackManagementRecipePanel.kt
```

Cet arbre est **une cible**, pas l'arborescence déjà réalisée. Les dossiers visit, passport et downloads ne sont créés qu'à l'arrivée de leurs fonctionnalités. Les noms de fichiers des futurs state holders sont indicatifs : un ViewModel Kotlin/CMP ou un state holder explicite convient si son cycle de vie est maîtrisé. Le nom `ApfAction` existant est conservé plutôt qu'un renommage gratuit en ApfButton.

### Règles obligatoires

| Zone | Contenu / responsabilité |
| --- | --- |
| app | Composition root, shell, dépendances, coordination globale minimale ; pas de rendu détaillé des fonctionnalités |
| navigation | Destinations, navigation, restauration et retour ; pas de contenu d'écran |
| designsystem/theme | Tokens, palettes, typographie, formes et thèmes |
| designsystem/components | Composants Compose réellement réutilisables, sans logique métier |
| features/<feature> | Écran dédié, état et logique de présentation propres au parcours, composants spécifiques |
| diagnostics | Interfaces de recette et diagnostic strictement techniques ; accès Dev uniquement |

Un écran principal a son propre fichier `<Feature>Screen.kt`. Un composant privé très simple peut rester près de l'écran qui l'utilise ; extraire lorsqu'il a une responsabilité significative ou qu'il est réutilisé. Ne pas produire de dossiers vides, classes sans responsabilité ou wrappers de pure délégation. Une fonctionnalité ne dépend pas directement des détails internes d'une autre ; utiliser la navigation, les cas d'usage ou un composant commun adapté.

### État et flux unidirectionnel (MVVM pragmatique)

```mermaid
flowchart TD
    SCREEN[Screen : rendu Compose] -->|Actions utilisateur| HOLDER[ViewModel ou state holder]
    HOLDER -->|UiState immuable| SCREEN
    HOLDER --> USECASE[Cas d'usage Application]
    USECASE --> PORT[Port repository]
    REPO[Repository Infrastructure] -. implémente .-> PORT
    USECASE -->|Résultat| HOLDER
```

- Pour un écran non trivial : `<Feature>Screen.kt`, `<Feature>UiState.kt`, `<Feature>ViewModel.kt` ou un state holder nommé explicitement. Les actions peuvent être des callbacks ou un type dédié lorsque leur nombre/complexité le justifie.
- Le state holder orchestre les cas d'usage injectés, expose un état observable (par exemple StateFlow) et maîtrise annulation, concurrence et cycle de vie. Un état local purement visuel peut rester dans le composable via remember/mutableStateOf ; un écran statique n'a pas besoin de ViewModel vide.
- Les composables rendent un état et remontent les actions ; pas d'appel direct à Ktor, SQLite, fichiers, cryptographie ou SDK OS. Les règles métier restent dans Domain/Application, les détails techniques dans Infrastructure.
- Représenter explicitement chargement, contenu, vide, erreur, restrictions et fraîcheur/hors connexion lorsque pertinents. Ne jamais présenter une donnée périmée comme actuelle.
- Conserver les ressources localisées (huit langues), les composants APF, l'accessibilité, les test tags et les thèmes ; aucun texte d'interface nouveau codé en dur.
- Pas de nouvelles dépendances lourdes, de modification de contrat, de persistance ou de flux réseau par simple déplacement de fichiers.

## 3. Index des écrans : état réel au commit de référence

Les chemins ci-dessous sont relatifs à [presentation/](shared/src/commonMain/kotlin/apf/mobile/presentation/). Actualiser cet index lors d'un ajout ou déplacement ; les destinations non actives ne sont pas des écrans livrés.

| Écran / rôle | Emplacement actuel | Fonction | Destination cible |
| --- | --- | --- | --- |
| Accueil | ApfNavigation.kt | HomeScreen | features/home/HomeScreen.kt |
| Explorer / recherche / liste | ApfApp.kt | CatalogScreen (branche liste) | features/explore/ExploreScreen.kt |
| Fiche parc résumée | ApfApp.kt | CatalogScreen (branche détail) | features/parkdetail/ParkDetailScreen.kt |
| Moi / apparence | ApfNavigation.kt | AppearanceScreen | features/settings/AppearanceScreen.kt |
| Menu inférieur | ApfNavigation.kt | ApfNavigation | navigation/ApfNavigation.kt |
| Racine / shell / session | ApfApp.kt | ApfApp, ApfShell, CatalogSession | app/ ; état du catalogue dans sa feature |
| Composition des dépendances | AppGraph.kt | AppGraph | app/AppGraph.kt |
| Destinations / restauration | Destination.kt, NavigationSnapshot.kt | Destination, NavigationSnapshot | navigation/ |
| Composants / thème | ApfComponents.kt, ApfTheme.kt | Composants et palette APF | designsystem/ |
| Diagnostic Dev | DiagnosticsPanel.kt | DiagnosticsPanel | diagnostics/DiagnosticsPanel.kt |
| Recette des packs Dev | PackRecipePanel.kt | PackRecipePanel | diagnostics/PackRecipePanel.kt |
| Recette de gestion Dev | PackManagementRecipePanel.kt | PackManagementRecipePanel | diagnostics/PackManagementRecipePanel.kt |

HOME, EXPLORE et ME sont disponibles dans Destination ; VISIT et PASSPORT ne le sont pas. Les packs de recette utilisent des scénarios synthétiques ; leur présence ne prouve ni disponibilité de packs publics ni qualification de l'intégration utilisateur réelle.

## 4. Exemple de parcours : ouvrir un parc

Aujourd'hui : CatalogScreen appelle open(id), ApfShell met à jour NavigationSnapshot et son LaunchedEffect lance BrowseParks.detail. AppGraph assemble BrowseParks, le décorateur de diagnostic Dev, ResilientCatalogRepository, CapabilityCatalogRepository et PublicCatalogRepository. Ce dernier utilise PublicHttpClient/Ktor pour GET /api/parks/{id}/detail-summary, valide/mappe les DTO en ParkDetail ; le résultat remonte et Compose recompose l'UI. Le cache catalogue actuel est borné en mémoire, distinct des packs SQLite.

Après migration : ExploreScreen émet la sélection, la navigation transmet l'identifiant, ParkDetailViewModel (ou state holder) exécute le même cas d'usage, ParkDetailScreen rend son UiState. Cette description n'autorise aucun changement du comportement réseau, du cache ou de la restauration.

## 5. Migration progressive et critères de revue

1. Pour toute nouvelle fonctionnalité, appliquer immédiatement l'organisation cible. Ne pas ajouter de nouvelles responsabilités écran dans les fichiers historiques ApfApp.kt ou ApfNavigation.kt.
2. Préparer avec le propriétaire des PR de refactorisation ciblées, coordonnées avec les IMP ouverts ; éviter les déplacements concurrents. Ne pas bloquer arbitrairement un lot de recette en cours ni mélanger une migration générale avec une évolution fonctionnelle.
3. Extraire d'abord la composition et la navigation, puis les écrans et leurs états par tranches indépendantes ; l'ordre peut être adapté aux dépendances et aux PR en cours. Déplacer les diagnostics et le design system sans duplication d'implémentation. Préserver les contrats et les imports multiplateformes.
4. Mettre à jour les packages, tests correspondants et l'index. Conserver le retour système, la restauration après réouverture, les positions de scroll, la recherche/pagination, la fiche sélectionnée, l'annulation des requêtes, les états d'erreur/cache, l'accessibilité, les traductions et les limites Dev/Production.
5. Contrôler les frontières via verifyArchitecture, ajouter des tests d'état et de navigation pour les changements concernés, vérifier CI Android et iOS selon AGENTS.md. Appliquer la [recette Android](../docs/architecture/mobile-android-recipe-workflow-2026-12-05.md) dès que le changement nécessite une acceptation physique ; ne jamais déduire une recette iOS d'un résultat Android. Une PR purement documentaire n'exige pas de nouvel APK.
6. Déclarer explicitement toute exception à l'arborescence cible dans la PR, avec raison et suivi si nécessaire. Aucun bump Web ni déploiement VPS pour une documentation pure. Ne pas modifier le versionnement mobile pour cette décision documentaire.

## 6. Prise en main

Ouvrir le dossier MOBILE dans Android Studio, utiliser le Gradle Wrapper. Les modules Gradle actuels sont :shared et :androidApp. Pour les commandes et prérequis, voir [README](README.md) et [CI/versionnement](../docs/architecture/mobile-ci-versioning-2026-12-04.md).

Repères pour un développeur .NET / Angular : un composable est une fonction de rendu déclaratif, un Modifier décrit le layout/style, mutableStateOf est analogue à un signal, les paramètres/callbacks à des inputs/outputs, suspend aux opérations asynchrones et AppGraph à une composition root. Les analogies ne sont pas des équivalences techniques strictes.
