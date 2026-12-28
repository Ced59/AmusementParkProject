# APF Mobile — architecture et conventions de présentation

> Décision du 10 décembre 2026, à la demande du propriétaire : formaliser une organisation de la présentation par fonctionnalité. État de référence : `179cc4293cd4ce333792257fd8b64ff58cbaf95c` (master). **Organisation obligatoire pour la présentation.** L'index de la section 3 décrit la migration de la présentation ; cette migration ne valide aucun IMP et ne déclenche aucune publication.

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
│   │   ├── ApfTypography.kt
│   │   └── ApfShadow.kt
│   └── components/ (ApfAction.kt, ApfPanel.kt, ApfField.kt, etc.)
├── features/
│   ├── home/HomeScreen.kt
│   ├── explore/
│   │   ├── ExploreScreen.kt
│   │   ├── ExploreUiState.kt
│   │   └── components/
│   ├── parkdetail/
│   │   ├── ParkDetailScreen.kt
│   │   └── ParkDetailUiState.kt
│   ├── standalone/
│   │   ├── StandaloneScreen.kt
│   │   └── StandaloneUiState.kt
│   ├── catalog/
│   │   ├── CatalogRoute.kt
│   │   ├── CatalogStateHolder.kt
│   │   └── components/
│   └── settings/AppearanceScreen.kt
└── diagnostics/
    ├── DiagnosticsPanel.kt
    ├── PackRecipePanel.kt
    ├── PackManagementRecipePanel.kt
    ├── PilotDevicePanel.kt
    ├── PilotDeviceUiState.kt
    └── PilotDeviceStateHolder.kt
```

Cet arbre décrit la migration actuelle. Les dossiers visit, passport et downloads seront créés à l'arrivée de leurs fonctionnalités. Le catalogue et la fiche partagent volontairement un state holder de session pour préserver la restauration et l'annulation existantes ; les deux écrans consomment des états UI dédiés. Depuis le train 0.3 (lot 1, 27/12/2026), le thème porte la nouvelle identité « fun » alignée sur le site : palette clair/sombre dédiée (`ApfColors.kt`), rayons cartes 22 dp et pilules, et typographie embarquée (`ApfTypography.kt` — Fredoka pour titres, boutons et chiffres, Nunito pour le corps ; TTF latin + latin-ext sous licence SIL OFL dans `composeResources/font/`). Le lot 2 (27/12/2026) ajoute l'habillage écran par écran : ombre franche décalée sans flou (`ApfShadow.kt`, `Modifier.apfHardShadow`), chips pastel à tons (`designsystem/components/ApfTagChip.kt`), lignes libellé/valeur (`ApfStatRow.kt`), carte parc à bandeau signature (`features/catalog/components/ParkCard.kt`) et hero de fiche parc en dégradé soleil (`features/parkdetail/components/ParkHero.kt` — photo réelle non branchée : voir le document du train 0.3, section lot 2, pour les quatre blocages prouvés et le point d'intégration unique prêt). Voir [le document du train 0.3](../../docs/roadmaps/mobile-implementation/17-train-030-refonte-graphique.md).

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

## 3. Index des écrans après migration

Chemins relatifs à [presentation/](shared/src/commonMain/kotlin/apf/mobile/presentation/). Actualiser cet index lors d'un ajout ou déplacement ; les destinations non actives ne sont pas des écrans livrés.

| Écran / rôle | Fichier | Fonction |
| --- | --- | --- |
| Accueil | features/home/HomeScreen.kt | HomeScreen |
| Explorer / recherche / liste | features/explore/ExploreScreen.kt | ExploreScreen |
| Radar mondial / recherche géographique | features/radar/RadarScreen.kt, RadarUiState.kt, RadarStateHolder.kt, RadarMapState.kt, RadarMapStyle.kt, RadarMapSurface.kt (+ actual Android MapLibre / iOS indisponible) | RadarScreen (IMP-036) : recherche géographique autour d'un centre choisi sans permission (lieu recherché via `GET /parks/map-visible`, centre de la carte, ou position GPS premier plan d'IMP-024 réutilisée — refus nommé, position jamais stockée), rayons 10/25/50/100/250 km, résultats `GET /parks/geo-search` paginés, fusionnés et classés par distance à vol d'oiseau (le serveur ne trie pas), carte OpenStreetMap en ligne (même gabarit de tuiles que le site, attribution affichée ; aucun téléchargement de masse, politique OSM) à clusters calculés en code commun pur, anneau du rayon, et repli liste nommé si la carte est indisponible — la carte pilote hors ligne reste sans tuiles (DEC-019) |
| Fiche parc résumée | features/parkdetail/ParkDetailScreen.kt | ParkDetailScreen |
| Fiche élément de parc | features/itemdetail/ItemDetailScreen.kt | ItemDetailScreen |
| Fiche lieu indépendant (standalone) | features/standalone/StandaloneScreen.kt | StandaloneScreen |
| Moi / apparence | features/settings/AppearanceScreen.kt | AppearanceScreen |
| Pilote hors ligne (Dev provisionné) | features/downloads/PilotDownloadPanel.kt, PilotInstalledPanel.kt | PilotDownloadPanel, PilotInstalledPanel |
| État du transfert | features/downloads/PilotDownloadUiState.kt, PilotDownloadStateHolder.kt | StateFlow, consentement et cycle de vie de la fiche |
| Gestion locale | features/downloads/PilotInstalledUiState.kt, PilotInstalledStateHolder.kt | StateFlow, ouverture, retrait et nettoyage, cycle de vie Moi |
| Catalogue local / fiches élément | features/downloads/PilotLocalCatalog.kt | Recherche, filtre catégorie et fiche élément depuis le pack vérifié, hors connexion |
| Carte locale / marqueurs offline | features/downloads/PilotOfflineMap.kt (+ actual Android MapLibre / iOS indisponible), PilotLocalMapState.kt, PilotLocalMapStyle.kt | Bascule Carte/Liste, marqueurs des points « position » du pack vérifié sur fond uni local (aucune tuile ni réseau, droits DEC-019), tap marqueur vers la fiche, liste équivalente, GPS premier plan IMP-024 et repli si carte indisponible |
| Session de visite locale (pilote Dev) | features/visit/VisitSessionPanel.kt, VisitSessionUiState.kt, VisitSessionStateHolder.kt | Session locale (IMP-027) : un seul `VisitSessionStateHolder` (port + ID parc de la composition), consommé par deux surfaces exclusives — panneau de récupération dans « Mes téléchargements » (`existingOnly`, visible dès qu'une session ouverte existe, quel que soit l'état du pack : expiré, retiré ou jamais ouvert ; aucune session existante = rien rendu, aucun démarrage offert) et panneau du catalogue local du pack vérifié (seul endroit où une NOUVELLE session démarre, par tap explicite uniquement). État brouillon/active/pause/terminée persisté avant annonce dans la base dédiée `apf-visit-sessions.db` (hors base pack), reprise après kill par lecture locale seule, stockage SQLite sérialisé exécuté sur un dispatcher de fond injecté (`Dispatchers.IO` par défaut) et jamais sur le thread UI, aucune création automatique, aucun GPS comme preuve ; port `VisitSessions` fourni uniquement par les compositions pilote Dev. Depuis IMP-029, le même port enregistre les tours (occurrences horodatées, table `visit_ride`, schéma base v2 additif) : action « Marquer comme fait » dans la fiche élément du catalogue local pour les attractions du pack vérifié et la session ACTIVE uniquement, commit local avant tout compteur, dédoublonnage par geste (un tap = un `gestureId`, son rejeu rend l'occurrence stockée), annulation du dernier tour par ID exact, compteur total dans le panneau visite ; en pause, aucune action et mention explicite. Depuis IMP-030, le journal généralise les tours en entrées typées `VisitJournalEntry` (table `visit_journal`, schéma base v3 additif, migration v2 → v3 copiant chaque tour en entrée de type `ride`, table `visit_ride` conservée intacte) : la fiche élément de tout item du pack vérifié dont la catégorie se projette sur un type local (Attraction → tour, Spectacle → spectacle vu, Restaurant → repas, Boutique → boutique, Service → service ; catégorie inconnue = aucun enregistrement, jamais de conversion d'un service ou d'un repas en tour) propose l'action d'enregistrement libellée par type, session ACTIVE uniquement ; le panneau journal (`features/visit/VisitJournalPanel.kt`, monté dans le catalogue local sous le panneau de session) affiche la timeline chronologique en heure locale avec libellé de type distinct, compteur de tours séparé du nombre total d'entrées, correction de l'heure locale d'une entrée (conversion par le port via l'horloge injectée, commit avant annonce, timeline relue triée) et suppression d'une entrée par ID exact après confirmation explicite ; le journal d'une session terminée est clos à la correction (carnet = IMP-031). Depuis IMP-031, la fin de visite est explicite et confirmée sur chaque surface (panneau de session et tableau de bord), sans aucune fin automatique (ni sortie GPS, ni batterie faible, ni changement de date, MOB-VIS-06) ; le récapitulatif de la visite qui vient de se terminer est affiché par le panneau carnet (`features/visit/VisitCarnetPanel.kt`, monté dans le catalogue local sous le journal et sur la surface de récupération des téléchargements) et, lorsque la fin a été confirmée depuis l'Accueil, par le tableau de bord lui-même (même bloc de récapitulatif partagé) (compteurs par type d'entrée, tours distincts, lieux distincts, timeline en heure locale, durée affichée uniquement si début et fin réels sont connus — jamais inventée, MOB-VIS-07) puis le carnet anonyme local des visites terminées (MOB-PASS-01) : journal de chaque visite consultable en lecture seule, réouverture explicite d'une visite terminée (même session, même journal, horodatage de fin effacé jusqu'à la prochaine fin explicite ; refusée tant qu'une autre session est ouverte), avertissement que le carnet n'existe que sur l'appareil (désinstallation ou perte = carnet effacé), et rappel doux de visite oubliée (décision du propriétaire du 23 décembre 2026) : une session ouverte commencée un jour local antérieur affiche une mention visible sur le panneau de session et le tableau de bord invitant à la reprendre ou la terminer, sans jamais rien fermer automatiquement ; aucune migration de schéma (la base reste en v3, la réouverture réutilise les colonnes existantes). Depuis IMP-032 (MOB-VIS-08, UX-SYS-05), l'ouverture de la base est durcie : identité (`application_id`), version de schéma et intégrité (`quick_check`) sont vérifiées en lectures seules avant toute écriture, et tout refus est typé — schéma plus récent que le build (base écrite par une version plus récente, cas du rollback) ou base endommagée/étrangère. La composition pilote ne plante alors plus au démarrage : elle fournit un port bloqué (`BlockedVisitSessions`) qui refuse toute lecture et mutation, et le panneau de session affiche uniquement l'état protégé et son chemin de récupération (mettre l'application à jour pour un schéma plus récent ; données préservées sur l'appareil pour une base endommagée) — jamais de réinitialisation automatique ni d'écrasement des données existantes. Les scénarios critiques sont prouvés par injection de fautes sur la connexion factice (échec d'écriture au commit = disque plein : transaction annulée, aucune perte ni doublon ; mort du processus : nouvel exemplaire du store sur la même base restaure exactement l'état commité, sessions ouvertes et carnet) |
| Tableau de bord terrain et reprise (pilote Dev) | features/visit/VisitDashboardPanel.kt, VisitResumeBar.kt, VisitDashboardUiState.kt, VisitDashboardStateHolder.kt, VisitHomePanel.kt, VisitHomeSection.kt | Tableau de bord terrain et reprise accueil (IMP-028) : depuis IMP-028, le `VisitSessionStateHolder` unique est créé et détenu au niveau du shell par `VisitDashboardStateHolder` (composition pilote + scope du shell), qui y ajoute une lecture locale unique de l'état du pack installé (prêt / absent / inutilisable, échéance) ; le holder est chargé dès le démarrage du shell (récupération après kill sans ouvrir aucun écran, MOB-APP-02) et transmis aux surfaces « Moi » via `AppearanceScreen` → `PilotInstalledStateHolder` (qui ne le crée ni ne le ferme plus). Surfaces : carte tableau de bord sur l'Accueil via un slot composé par le shell (`HomeScreen` ne connaît ni session ni pack) — parc de la visite distinct du parc consulté, date locale, état de session, état pack, actions pleine largeur à une main (ouvrir la visite, démarrer un brouillon récupéré, pause, reprendre, terminer), rien rendu sans session ouverte ni récapitulatif en attente (après une fin confirmée depuis l'Accueil, la carte affiche le récapitulatif de la visite terminée jusqu'à sa fermeture ou sa réouverture) — et barre de reprise contextuelle au-dessus de la navigation sur les destinations sans carte ni panneau (Explorer), jamais de double barre ; la navigation ne touche jamais la session et préserve scroll et sélection. Aucun état réseau affiché : aucun port de connectivité n'existe et aucune action du tableau de bord n'en a besoin, tout est local et utilisable sans réseau (MOB-VIS-02). Depuis le train 0.3 lot 3 (27/12/2026), le même slot de l'Accueil porte aussi le panneau d'entrée visite (`VisitHomePanel`), visible uniquement quand le tableau de bord ne rend rien : la répartition est une dérivation pure testée (`visitHomeSection`) des mêmes états — visite existante (session ouverte, échec, récapitulatif en attente, stockage protégé IMP-032) = tableau de bord seul ; parc installé utilisable = nom du parc et action « Démarrer la visite » vers « Moi », route réelle de la page locale du parc (le catalogue local n'est composé que par `PilotInstalledPanel` dans `AppearanceScreen`), sans création depuis l'Accueil (le démarrage reste le tap explicite du catalogue vérifié, IMP-027) ; aucun parc utilisable = ligne « Installe un parc pour démarrer une visite » et action vers Explorer. Le panneau « À venir » non branché de l'Accueil (lignes Visite et Passeport, composant `UpcomingRow`) est supprimé par le même lot : une fonctionnalité n'est annoncée que lorsqu'elle existe. Les destinations et routes ne changent pas |
| Plan officiel / lecteur borné droits | features/downloads/PilotOfficialPlanPanel.kt, PilotOfficialPlanState.kt | Mode Plan du catalogue local : fallback explicite droits absents (plan hors DEC-019, aucun plan réel téléchargé ni affiché), porte droits/format/taille/millésime/source et zoom pour un futur plan autorisé, aucun GPS sur plan non géoréférencé, repli carte/liste équivalents |
| Menu inférieur | navigation/ApfNavigation.kt | ApfNavigation |
| Racine / shell | app/ApfApp.kt, app/ApfShell.kt | ApfApp, ApfShell |
| Session et coordination catalogue | features/catalog/CatalogStateHolder.kt, CatalogRoute.kt | CatalogStateHolder, CatalogRoute |
| Composition des dépendances | app/AppGraph.kt | AppGraph |
| Destinations / restauration | navigation/Destination.kt, NavigationSnapshot.kt | Destination, NavigationSnapshot |
| Liens profonds parc / analyse et routage | navigation/ParkDeepLink.kt, ParkDeepLinkState.kt | Analyse bornée des liens parc publics (hôte exact amusement-parks.fun, 8 langues, type `park` seul, ID borné) et coordination sauvegardable de l'ouverture de la fiche publique via le catalogue : lien en attente, état dédié, restauration après recréation sans rejeu de l'intent consommé (IMP-026, MOB-APP-08) ; association de domaine préparée dans contracts/app-links/, non publiée (hors distribution/ : ce préfixe est réservé à l'infrastructure de distribution de confiance sur master) |
| Liens profonds parc / état dédié | features/deeplink/ParkDeepLinkScreen.kt | ParkDeepLinkScreen : état dédié sans divulgation (lien malformé, parc inconnu, non visible ou interdit) et repli Web vers l'URL publique d'origine, slug conservé (IMP-026, MOB-APP-08) |
| Composants / thème | designsystem/components/, designsystem/theme/ | Composants et palette APF |
| Diagnostic Dev | diagnostics/DiagnosticsPanel.kt | DiagnosticsPanel |
| Recette des packs Dev | diagnostics/PackRecipePanel.kt | PackRecipePanel |
| Recette de gestion Dev | diagnostics/PackManagementRecipePanel.kt | PackManagementRecipePanel |
| Enrôlement appareil pilote Dev | diagnostics/PilotDevicePanel.kt | PilotDevicePanel |
| État de l'enrôlement pilote | diagnostics/PilotDeviceUiState.kt, PilotDeviceStateHolder.kt | StateFlow, tap explicite et annulation |

HOME, EXPLORE et ME sont disponibles dans Destination ; VISIT et PASSPORT ne le sont pas. Les packs de recette utilisent des scénarios synthétiques ; leur présence ne prouve ni disponibilité de packs publics ni qualification de l'intégration utilisateur réelle.

## 4. Exemple de parcours : ouvrir un parc

ExploreScreen émet open(id), ApfShell met à jour NavigationSnapshot et son LaunchedEffect appelle CatalogStateHolder.loadDetail, qui délègue à BrowseParks.detail. AppGraph assemble BrowseParks, le décorateur de diagnostic Dev, ResilientCatalogRepository, CapabilityCatalogRepository et PublicCatalogRepository. Ce dernier utilise PublicHttpClient/Ktor pour GET /api/parks/{id}/detail-summary, valide/mappe les DTO en ParkDetail ; le résultat remonte dans ParkDetailUiState et ParkDetailScreen rend l'état. Le cache catalogue actuel est borné en mémoire, distinct des packs SQLite.

Depuis IMP-035 (train 0.4), le même port `CatalogRepository` porte aussi la liste filtrée (`GET /api/parks` avec les filtres réels du contrat : type, région, code pays, public, statut, parcs fermés — valeurs filaires portées par les énumérations de `application/CatalogFilters.kt`, aucun filtre invalide constructible), la recherche globale (`GET /api/search` ; le mode « tout » envoie toujours l'ensemble complet des catégories du contrat, donc un terme vide y est un parcours légal — parcs d'abord, puis éléments correspondants, dans l'ordre de priorité par type du serveur) et la fiche d'un lieu indépendant (`GET /api/standalone-attractions/{id}`, jamais via un parc parent fictif). L'état de l'explorateur (mode parcs/globale, catégorie, filtres, lieu ouvert) vit dans NavigationSnapshot avec valeurs par défaut rétrocompatibles et validation par `normalized()` : toute valeur inconnue est abandonnée, jamais envoyée. Les échecs restent nommés (`catalogMessage`) sur chaque surface ; un lieu inconnu ou non visible reçoit l'état dédié de StandaloneScreen (HTTP 404), sans divulgation.

Depuis IMP-036 (train 0.4), le port porte aussi le radar mondial : `GET /parks/map-visible` (points minimaux des parcs visibles, position validée, doublons rejetés, ensemble borné par le plafond de transport) et `GET /parks/geo-search` (pages de 100 autour d'un centre validé par `BrowseParks`, rayon restreint aux choix publiés du radar ; le 404 `park.geo-search.empty` du serveur devient une page vide — « aucun parc autour » est un résultat, pas une erreur). Le serveur ne triant pas par distance, `RadarStateHolder` fusionne les pages et classe par distance haversine calculée au mapping (`GeoMath`, domaine) ; les distances sont toujours présentées « à vol d'oiseau ». L'état du radar (ouvert, requête de lieu, centre et sa source, rayon, mode carte/liste) vit dans NavigationSnapshot avec le même patron rétrocompatible. La carte du radar est une surface en ligne OpenStreetMap (style `RadarMapStyle`, gabarit de tuiles aligné sur le site) : aucun téléchargement de masse ni pré-chargement (politique d'usage OSM), seul le cache ambiant du SDK ; elle ne partage rien avec la carte pilote hors ligne, qui reste sans tuiles (DEC-019). Son échec bascule l'écran en liste nommée sans perdre ni les points ni les résultats (R4).

Depuis IMP-037 (train 0.4), le port porte en outre les sections pratiques de la fiche parc — horaires (`GET /api/parks/{parkId}/opening-hours`, fenêtre bornée autour d'aujourd'hui, 404 = section vide nommée, jour non défini ≠ fermé), tarifs (`GET /api/parks/{parkId}/pricing`, seulement si le résumé annonce `hasCurrentPricing`, montants tels que publiés dans la devise du contrat) — la liste paginée des éléments du parc (`GET /api/park-items/park/{parkId}`) et la fiche élément (`GET /api/park-items/{id}`, faits techniques et conditions d'accès ; 404 = état nommé sans divulgation, comme le standalone). Chaque section garde son propre résultat dans `CatalogStateHolder` (un échec de section ne masque jamais les autres, R4) et `NavigationSnapshot` porte `itemId` avec le même patron rétrocompatible que `standaloneId`. Le detail-summary projette désormais `mainImage` : `ParkHero` affiche la photo publique (`/images/binary/{id}`) via Coil 3 (backend Ktor 3) avec repli sur le dégradé validé ; hors ligne, les packs Essential restent sans média (DEC-019). Les libellés localisés des catégories et des 31 types d'éléments sont partagés par `itemKindLabel` (design system).

Le shell conserve la responsabilité des effets liés à la navigation et au scroll (y compris les clés d'annulation et la restauration), le state holder celle des requêtes, des clés de session et des états de résultat. Aucun changement de contrat, de persistance ni de logique métier n'est introduit par cette migration.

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
