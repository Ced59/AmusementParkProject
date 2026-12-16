# Amusement Parks Fun Mobile — Roadmap détaillée d'implémentation

> Proposition v1.0 du 3 décembre 2026, fondée sur `master` [6a5700d](https://github.com/Ced59/AmusementParkProject/tree/6a5700d7eda5e3d3eaab9e215bfa734dbd158f2a). Android d'abord, iOS préparé dès le spike.
>
> **État au 16 décembre 2026** (`master` `9f152d0`, PR #1467) : trains 0.0 et 0.1 terminés, train 0.2 construit et en convergence sur IMP-021 (draft PR #1445), **Gate B non franchie**. 20 lots IMP fusionnés sur 131, 1 en cours, 96 à faire, 14 conditionnels. Aucune exigence MOB n'est déclarée soldée et iOS n'est pas qualifié sur iPhone physique. Le [registre de suivi](mobile-implementation/07-suivi.md) est la référence vivante des statuts ; le présent document reste la référence d'organisation.
>
> Documents d'autorité : [ADR KMP/CMP](../architecture/mobile-framework-decision-2026-12-03.md), [audit Web/API](../architecture/mobile-existing-capabilities-audit-2026-12-03.md), [périmètre fonctionnel MOB](../product/mobile-functional-scope-2026-12-03.md), [conception UX/UI V6](mobile-ux-ui-design-2026-12-03.md), [roadmap ECO et gates](mobile-ecosystem-roadmap.md), [règles du dépôt](../../AGENTS.md), [guide Product Growth](../architecture/product-growth-final-guide-2026-09-30.md).
>
> L'acceptation de cette roadmap ne constate pas de droits, benchmark, compilation native, frais payés, compte développeur, disponibilité production ou publication. Les informations sont des exigences et décisions à vérifier au lot concerné.

## 1. Organisation

**131 lots de travail proposés**, dont 117 lots hors laboratoire (incluant décisions, spikes, code, tests, gates et distribution) et 14 études conditionnelles. 193/193 MOB affectés, 95/95 UX reliées, 50/50 ECO reliés. Un lot IMP est normalement une PR ciblée, mais un lot trop vaste ou un changement d'API indépendant peut être subdivisé en sous-PR explicites avant exécution ; la règle reste un seul lot/PR actif à la fois, sans créer artificiellement 193 PR. Chaque lot a ses dépendances, travaux, surfaces, tests, critères d'acceptation, déploiement et repli. Aucun calendrier fictif ni estimation en jours n'est déduite du nombre de lots.

| Horizon | MOB | Lots | Détail |
|---|---:|---:|---|
| P — Pilote technique et terrain | 38 | 34 | [Ouvrir](mobile-implementation/01-pilote.md) |
| V1 — Première version publique Android | 55 | 32 | [Ouvrir](mobile-implementation/02-android-v1.md) |
| V2 — Enrichissements et iOS | 58 | 35 | [Ouvrir](mobile-implementation/03-enrichissements-ios.md) |
| V3 — Écosystème et communauté | 23 | 16 | [Ouvrir](mobile-implementation/04-ecosysteme.md) |
| LAB — Laboratoire conditionnel | 19 | 14 | [Ouvrir](mobile-implementation/05-laboratoire.md) |

- [Matrice exhaustive MOB → UX → IMP, ECO et scénarios](mobile-implementation/06-tracabilite.md).
- [Registre de suivi persistant et gates](mobile-implementation/07-suivi.md).

Les trains de versions ci-dessous sont **indicatifs**, pas les versions marketing réservées sur les stores. Les horizons du périmètre (P/V1/V2/V3/LAB) décrivent la valeur fonctionnelle ; le train `1.1` est ainsi un enrichissement V2, pas une modification de la V1 initiale. La numérotation publique Android 1.0 est un objectif conditionnel, pas une date.

| Train cible | Horizon | Livrable | Lots | Gate de fin |
|---|---|---|---:|---|
| 0.0 | P | Cadrage exécutable et spike | 7 | Gate A : faisabilité et construction interne conditionnelle selon [DEC-016](mobile-implementation/12-imp-007-final-evidence-runbook.md), sans GO opérationnel ; preuves de droits, budgets et sécurité réelle obligatoires avant capacités et gates suivantes. |
| 0.1 | P | Socle natif durable | 6 | Build interne 0.1 navigable et testable, sans promesse de visite terrain ; aucun trafic inutile sur VPS. |
| 0.2 | P | Packs offline et contrats de données | 8 | Gate B : pack qualifié installé sur appareil neuf, mode avion, corruption/échec simulé et ancienne révision restaurée ; tous les critères et CPU mesurés. Version interne 0.2. |
| 0.3 | P | Exploration et cartographie terrain | 5 | Version interne 0.3 : catalogue pilote, fiche parc/élément, carte offline autorisée, GPS premier plan et plan si droit ; aucune promesse de routage. |
| 0.4 | P | Compagnon de visite anonyme | 6 | Version interne 0.4 : démarrer, ajouter et corriger des événements, pause/fin/réouverture et carnet local sans compte. |
| 0.5 | P | Bêta pilote terrain | 2 | Gate C/P : une bêta terrain anonyme utile, droits et budgets validés, U01–U04/U09/U18/U20 applicables réussis, retour owner. Si simple consultation Web ou perte de données, NO-GO. |
| 0.6 | V1 | Catalogue public et préparation locale | 6 | Version interne 0.6 : catalogue/recherche/radar/fiches, capacités par lieu, fonctions pratiques et stockage. Dépend de Gate P. |
| 0.7 | V1 | Identité et confidentialité | 5 | Gate identité intermédiaire : flux natif sécurisé, sessions appareil, cache isolé et tests de rotation/révocation. Pas encore de synchronisation de visites. |
| 0.8 | V1 | Synchronisation et Passeport commun | 10 | Gate intégrité intermédiaire : mutations ordonnées et idempotentes, conflits traités, aucune fuite ni perte ; compte facultatif. |
| 0.9 | V1 | Préparation, vie privée et finition | 9 | Gate D complète : preuves sync/cross-user, droits utilisateur, préparation ; candidat Android prêt pour recette store, pas encore publié. |
| 1.0 | V1 | Candidat, bêta et Google Play | 2 | Gate V1 : toutes exigences P+V1 acceptées, gates A/B/C/D, règles Google Play revérifiées, tests réels, droits par lieu, rollout et support. Version 1.0.0 publique uniquement après accord owner. |
| 1.1 | V2 | Préparation intelligente et voyage interactif | 6 | Chaque fonction activée séparément après contrat/recette ; transition planifié-réalisé explicite. |
| 1.2 | V2 | Contexte live, boussole et journée enrichie | 8 | Gate E partielle : sources autorisées, provenance, TTL, fallback et recommandations validés ; live optionnel par parc, ne pas bloquer V1. |
| 1.3 | V2 | Cartographie avancée et groupe sur place | 5 | Gate carto E08 : graphe terrain qualifié, alternatives sourcées ; pas de promesse de navigation pour les autres parcs. |
| 1.4 | V2 | Radar, notifications et fidélisation | 6 | Gate E05 : consentement, arrêt et fréquence testés ; pas de deuxième système de notifications. |
| 1.5 | V2 | Passeport enrichi, atlas et partage | 5 | Exports et partages réversibles, statistiques sourcées ; stockage local des souvenirs par défaut. |
| 1.6 | V2 | Exploitation, appareil et contribution encadrée | 3 | Gate V2 par capacité : données/valeur/modération et budgets prouvés ; aucune communauté ouverte sans moyens. |
| 1.7 | V2 | iOS — parité et publication indépendante | 2 | Gate Apple indépendante : build signée sur iPhone, parité P/V1 et fonctions iOS retenues, règles Apple et TestFlight vérifiés ; publication uniquement après GO. |
| 2.1 | V3 | Communauté encadrée et qualité des données | 5 | Gate F01/E04 : modération, anti-abus et permissions avant contributions ; aucune publication automatique non autorisée. |
| 2.2 | V3 | Groupes, consentement et découverte | 5 | Gate F02/F04 : consentement indépendant, protection mineurs, modèles et défis non dangereux. |
| 2.3 | V3 | Souvenirs synchronisés et écosystème | 6 | Gate F05/F06/F08 selon droit, stockage, valeur et accord ; aucune fonctionnalité payante obligatoire. |
| LAB | LAB | Laboratoire et partenariats conditionnels | 14 | Chaque exploration = mini business case + preuve valeur/droits/permissions/coût + décision indépendante. Un prototype ne vaut pas livraison. Si GO, créer roadmap/PR produit séparées et reprendre tests MOB. |

### 1.1 Addendum validé le 5 décembre 2026 — recette Android depuis le téléphone

Le [workflow de recette mobile APF](../architecture/mobile-android-recipe-workflow-2026-12-05.md) est une règle d'exécution complémentaire validée par le propriétaire. Les 131 lots historiques et les matrices MOB/UX/ECO restent inchangés ; quatre sous-lots transversaux supplémentaires sont suivis dans cet addendum, sans renumérotation ni capacité métier nouvelle.

| Sous-lot | Train | Sujet | Dépendance | État |
|---|---|---|---|---|
| IMP-004C | 0.0 | Règles AGENTS, roadmap, livraison et recette physique | IMP-004 | Fusionné le 05/12/2026 ([PR #1420](https://github.com/Ced59/AmusementParkProject/pull/1420)) |
| IMP-004A | 0.0 | Canal APF Dev et signature persistante protégée | IMP-004C, provisionnement propriétaire | Fusionné le 05/12/2026 ([PR #1421](https://github.com/Ced59/AmusementParkProject/pull/1421)) ; installation et mise à jour recettées le 05/12/2026 (builds 10010 puis 10012) |
| IMP-004B | 0.0 | APK direct et compteur de builds ; preuve de mise à jour sans perte | IMP-004A | Fusionné le 05/12/2026 ([PR #1421](https://github.com/Ced59/AmusementParkProject/pull/1421)) ; mise à jour sans désinstallation recettée le 05/12/2026 |
| IMP-004D | 0.0 | Automatisation opt-in de la distribution APF Dev | IMP-004A/B | Fusionné le 05/12/2026 ([PR #1422](https://github.com/Ced59/AmusementParkProject/pull/1422)) ; déclenchement automatique réel restant à prouver explicitement |
| IMP-013A | 0.1 | Diagnostics Dev et export expurgé | IMP-013, IMP-004A/B | Fusionné avec IMP-013 le 08/12/2026 ([PR #1436](https://github.com/Ced59/AmusementParkProject/pull/1436)) ; recette Android acceptée, voir registre |

IMP-006 (#1419) a été suspendu pendant IMP-004C/A/B, puis réaligné sur master et fusionné le 05/12/2026 après recette Android acceptée avec réserve (voir registre). La mise à jour intégrée à APF Dev reste une évolution future non planifiée. Aucun changement de gate, aucune publication ni achat implicite.

## 2. Dépendances et chemin critique

```mermaid
flowchart TD
  A[0.0 ADR et spike Android plus compilation iOS] --> GA{Gate A}
  GA --> B[0.1 Socle KMP et contrats]
  B --> C[0.2 Packs atomiques]
  C --> GB{Gate B}
  GB --> D[0.3 Carte et découverte]
  D --> E[0.4 Visite et carnet local]
  E --> F[0.5 Bêta terrain anonyme]
  F --> GC{Gate C/P}
  GC --> G[0.6 Catalogue et radar]
  G --> H[0.7 Identité]
  H --> I[0.8 Sync et Passeport]
  I --> J[0.9 Préparation, droits, sécurité]
  J --> GD{Gate D}
  GD --> K[1.0 Bêta et Play Store]
  K --> GV{Gate V1 publique}
  GV --> L[1.1 à 1.6 Enrichissements conditionnels]
  L --> M[1.7 iOS parité et store]
  L --> N[2.x Communauté et écosystème]
  M --> GI{Gate Apple indépendante}
  N --> GF{Gates E et F restantes}
  L -.-> LAB[Explorations LAB après prérequis propres]
  N -.-> LAB
```

Le diagramme montre l'ordre recommandé, pas un calendrier ni une exigence de publication iOS avant V3 Android. La matrice des dépendances directes de chaque IMP est la référence d'exécution. Les lots sont ordonnés et contrôlés topologiquement ; aucun lot V1 n'est responsable d'une exigence V2. Une capacité optionnelle bloquée (par exemple live ou graphe) n'est pas réputée livrée et reste hors UI ; une dépendance conditionnelle future peut être remplacée uniquement par une décision documentée qui préserve les critères fonctionnels et les gates. Ne pas bloquer artificiellement la publication iOS du cœur si un enrichissement V2 conditionnel reste NO-GO : arbitrer et versionner explicitement la réduction de périmètre iOS avant les lots iOS. Les lots du laboratoire ne font pas partie du chemin critique.

### 2.1 Parcours de valeur et gates

| Gate | Lot responsable | Conditions incontournables |
|---|---|---|
| A — faisabilité | [IMP-007](mobile-implementation/01-pilote.md#imp-007) | Choix techniques, CI/signature Dev, preuves Android réelles et compilation iOS ; [DEC-016](mobile-implementation/12-imp-007-final-evidence-runbook.md) limite le GO au socle interne après clôture #1425 ; pas de capacité réelle si blocker associé. |
| B — offline | [IMP-021](mobile-implementation/01-pilote.md#imp-021) | Pack autorisé et atomique, installation neuve, reprise, mode avion, rollback, budgets CPU/stockage. |
| C/P — pilote | [IMP-034](mobile-implementation/01-pilote.md#imp-034) | Visite locale anonyme réellement utile, GPS facultatif, journal durable, tests terrain P. Sans compte/push/live/routage. |
| D — identité/sync | [IMP-064](mobile-implementation/02-android-v1.md#imp-064) | Aucune fuite cross-user, perte/doublon critiques, droits/export/suppression, compatibilité Web, offline et conflits. |
| V1 Android | [IMP-066](mobile-implementation/02-android-v1.md#imp-066) | Deux parcs qualifiés dont un contrasté, compte optionnel, support, 8 langues, règles Play vérifiées, tests fermés, signature, accord propriétaire et approbation store réelle. |
| E — contexte | [IMP-099](mobile-implementation/03-enrichissements-ios.md#imp-099) puis [IMP-117](mobile-implementation/04-ecosysteme.md#imp-117) | Provenance, TTL et droits live, recommandations, cartographie, push, détection et géofence uniquement si preuve et décision. E04 admin natif/E06 fond restent V3. |
| Apple | [IMP-101](mobile-implementation/03-enrichissements-ios.md#imp-101) | iPhone réel, parité cœur, Universal Links, signature, TestFlight, identité/privacy/stores conformes ; GO et approbation distincts. |
| F — communauté | [IMP-117](mobile-implementation/04-ecosysteme.md#imp-117) | Modération opérationnelle, consentement et coût, droits, anti-abus, sécurité et valeur démontrée. |
| LAB | [Lots conditionnels](mobile-implementation/05-laboratoire.md) | Chaque exploration : business case, prototype, preuves, GO/NO-GO. Pas de version promise. |

### 2.2 Arbitrages de cohérence avec les sources

- Le pilote P est strictement anonyme. Les sessions appareil et l'outbox durable sont introduites en V1 **après** gate C. Le journal local P n'est pas une preuve de sync.
- La V1 publique comporte les 38 exigences P + 55 V1 (93 exigences cumulées). Le droit d'export global et suppression ID-09/10 est V1 et doit inclure les données personnelles PASS selon contrat ; l'écran d'export dédié PASS-11 reste V2. Le programme TRIP est en lecture V1, édition/transition explicite V2.
- Les restrictions/accessibilité sourcées de base et liste alternative P/V1 ne dépendent pas du futur graphe. La carte mondiale et la carte terrain sont deux surfaces différentes. Aucune navigation piétonne avant graphe validé. MAP-10 V2 n'est activée qu'avec attributs fiables ; perfectionnement V3 reste possible.
- Le standalone est consultable V1 ; prise en charge journal seulement après audit du contrat des types PASS et décision explicite. Ne pas transformer un service ou spectacle en occurrence de tour ; les événements non compatibles restent locaux tant qu'aucune extension métier validée n'existe.
- Le socle sessions par appareil est V1, leur UI de gestion ID-11 V2. Readiness backend et critères V1 précèdent son éventuelle interface admin native V3. Report terrain V1/V2 ne donne aucun privilège d'édition.
- Les notes de tour/visite et le vote global restent trois objets : une voix globale par membre/cible, aucune conversion automatique. Les moteurs RANK/PASS/FIT/TRIP restent côté serveur. Les recommandations locales sont des aides déterministes, pas un nouveau moteur FIT.
- Les gates ECO E/F couvrent plusieurs horizons. E06 premier plan V2, fond V3 ; E04 reporting V1/V2, admin natif éventuel V3 ; G01 widget simple V3 et recherche OS LAB. La gate E/F totale n'est pas réputée franchie en 1.6. Une option écartée exige un NO-GO motivé dans le registre, pas le marquage livré.
- Le public Web reste mondial ; packs, plans, GPS précis, live et routage ont des readiness indépendantes par lieu et droit. Le second parc contrasté est qualifié avant V1. Ne pas inventer données manquantes, temps, itinéraires ou droits.
- La compilation iOS commence en 0.0/0.1, publication en horizon V2 après gate propre. Ni Android ni le Web ne doivent être couplés à une sortie Apple simultanée.

## 3. Architecture d'implémentation et contraintes

La cible est KMP + Compose Multiplatform, `MOBILE/` dans le monorepo. Structure envisagée (ADR à figer après le spike) :

```text
MOBILE/
  androidApp/                    # hôte Android
  iosApp/                        # hôte Xcode
  shared/
    src/commonMain/              # domain/application/infrastructure/presentation
    src/commonTest/
    src/androidMain/             # adaptateurs natifs
    src/iosMain/
  gradle/                        # wrapper / catalog
  settings.gradle.kts
  build.gradle.kts
  release metadata               # format à décider
```

Le backend .NET reste organisé Core/Application/Infrastructure/WebAPI, MongoDB et stockage objet existants ; le frontend Angular reste intact hors modification nécessaire à un contrat ou lien. Le contrat HTTP/OpenAPI est la frontière (pas d'assemblies .NET partagés). Ktor, Room/SQLite, MapLibre Native et adaptateur Compose, coroutines/Flow, kotlinx.serialization, Material 3 adapté V6, DI légère restent **candidats** jusqu'à ADR et preuve au spike. Pas de version d'outil inventée ; vérifier compatibilité, support, licence et exigences stores au moment des lots. Les fichiers de code suivent AGENTS (C#/TS une classe/fichier ; architecture et tests). Aucune migration globale des contrôleurs ni nouveau backend métier.

### 3.1 Règles données offline

Manifeste versionné, révision immuable, langue/niveau, tailles/hash/authenticité et droits, ETag, compatibilité client, chunks préconstruits via job borné/MinIO ; installer en zone temporaire puis bascule atomique, garder une révision de repli compatible et nettoyage borné. Aucun pack reconstruit par requête ; pas de bulk téléchargement tuiles publiques. Séparer SQLite public et données privées/identité/outbox. Retrait distant traité à reconnexion : impossible de garantir retrait immédiat hors ligne. Donnée périmée datée/masquée selon type ; aucune fausse donnée live. Journal durable même pack supprimé. La base locale doit pouvoir migrer sans perte ; ne jamais désinstaller/vider pour « corriger » sans choix utilisateur.

### 3.2 Règles contrats et synchronisation

Examiner routes existantes, OpenAPI et contrôles exacts avant extension. Tests de contrat et compatibilité old/new app/API ; flags par version/capacité/parc, erreur ProblemDetails, pagination/limites, dates et fuseaux, ID/type, enum inconnu, locale. Déployer l'API additive en premier, garder capacité désactivée tant que client/recette pas prêts ; rollback serveur compatible avec applications déjà installées. Outbox atomique, owner + appareil + mutation stable, versions, idempotence, dépendance parent, mapping ID local/serveur, retries bornés avec backoff/jitter et Retry-After, tombstones, stratégie conflits par agrégat, file de rejet visible. Ne pas créer de sync générique si endpoints métier suffisent. Aucun LWW universel ni succès avant confirmation pertinente. Tous les scénarios A/B cross-user, timeout après commit, offline et suppression sont bloquants.

### 3.3 Règles de qualification parc

Aucun nom de pilote choisi dans cette roadmap. Audit public contrôlé et correction exclusivement via circuit PARK_DATA_EDITOR (AGENTS et guidelines : opérations sérialisées, statut préalable, Retry-After, aucune édition directe, aucune visibilité/publication sociale implicite). Readiness séparées : catalogue public, pack, carte, plan, horaires/tarifs, restrictions, live, routage, PASS/standalone. Le parcours liste reste utile sans GPS ou carte. Vérifier coordonnées/entrées/obstacles/attributions et droits offline. Chaque activation parc a un rapport date/révision/langues/droits/poids/coût et repli. Aucune charge production massive.

## 4. Stratégie de versions, CI/CD et déploiement

### 4.1 Règle à modifier explicitement avant code mobile-only

Le `AGENTS.md` actuel exige un bump de `FRONT/AmusementPark/release-version.json` pour chaque PR d'implémentation sauf backlog-only. Le workflow `.github/workflows/production.yml` actuel déclenche CI sur PR/push master et peut construire/déployer le Web/API indépendamment du changement mobile. Au commit de base, version Web observée `6.0.46` ; ne jamais la reprendre comme base d'une future release sans relire master.

**[IMP-004](mobile-implementation/01-pilote.md#imp-004)** est donc une PR isolée qui propose d'ajuster explicitement AGENTS et le workflow, avec tests de classification et de rollback. Tant qu'elle n'est pas acceptée/mergée, appliquer les règles existantes. Ne pas désactiver les checks requis en ignorant tout le workflow par paths ; utiliser une classification fiable et un job d'agrégation toujours émis. Conserver les protections et l'exécution manuelle/rollback de production. Une PR API, FRONT ou deploy suit la version Web courante et les déploiements existants ; une PR strictement mobile après cette décision ne bump pas Web et ne déploie pas le VPS ; une PR doc/backlog n'a pas de bump. Les modifications de workflow sont testées séparément.

### 4.2 Versions mobiles et distribution

- Trains 0.0–0.5 : spike puis builds internes Android. 0.6–0.9 : fonctionnalités V1 après gate P. 1.0.0 : première version publique conditionnelle. 1.1–1.6 : enrichissements, 1.7 cible iOS, 2.x écosystème ; LAB sans version assignée.
- Version marketing mobile et numéro de build monotone **par plateforme**, indépendants du Web. La PR de politique choisit format de métadonnées/changelog localisé et tags distincts (ex. `mobile/android/vX.Y.Z`, `mobile/ios/vX.Y.Z`). Après cette règle, chaque PR qui modifie le binaire incrémente sa version selon le format retenu en relisant master ; patchs et builds réels peuvent faire varier les trains cibles. Ne pas réserver à l'avance versionCode ni numéro App Store.
- CI séparée : tests common, compilation Android release, compile iOS sur macOS tôt, tests UI/migrations/contrat, vérification dépendances, artefacts par commit. Workflows PR non fiables sans accès secrets ; signature/distribution via environnement protégé et validation. Pas d'upload automatique production store sur merge master.
- Pour chaque modification API : compatibilité anciens clients et Angular, migrations additives et tests .NET, version Web/changelog localisé selon AGENTS, CI/production existante, contrôler déploiement et santé. Activer flags progressivement après disponibilité serveur. Pour mobile-only : installer artefact interne, relever version et SHA ; distribution store uniquement lors gate explicite.
- Google Play et Apple : contrôler conditions et SDK cibles actuels, compte développeur, éventuelle période/testeurs requis, droits/permissions, identité, confidentialité et suppression, signature et appareils physiques au lot concerné. Ni frais, ni comptes, ni clés, ni délai d'approbation supposés acquis. Ne pas acheter de matériel Mac avant preuve de besoin ; runner macOS pour compilation, iPhone réel avant diffusion Apple.

## 5. Discipline de PR, Definition of Ready / Done

### Definition of Ready (avant chaque lot)

1. Lire master actuel et AGENTS, la fiche IMP, MOB/UX/ECO concernés, ADR et contrats exacts ; vérifier dépendances mergées/recettées selon gate. Si prérequis absent, noter Bloqué et corriger prérequis plutôt que simuler production.
2. Préciser périmètre et non-objectifs, surfaces et couches, DTO/API/migration, droits/permissions, mode offline/refus, stratégie d'erreur, cas d'usage et tests/fixtures autorisés. Définir risque/rollback, coûts et données ; ne pas exposer de secret.
3. Vérifier que lot est raisonnable pour une PR. Si adaptation serveur, contrat ou migration mérite une PR séparée, créer sous-lot stable lié à IMP, passer avant client et conserver propriétaire MOB. Aucune double implémentation. Une seule PR active à la fois ; pas de gros refactoring, pas de branche générique.
4. Mettre à jour registre En cours avec SHA de départ, dépendances et décision. Les gates et achats/diffusion externe nécessitent autorisation du propriétaire. La roadmap ne vaut pas autorisation de publier.

### Definition of Done (avant merge et avant statut Recetté)

- Branche dédiée depuis master, changement focalisé et tests unitaires/comportement pertinents ; contrat, sécurité/autorisation, i18n/a11y, erreurs offline et migration selon lot. Utiliser fixtures synthétiques ou ressources expressément autorisées, jamais secrets/données de compte réel. Respecter les règles de sécurité Git mémoire et circuit data editor.
- Vérification légère locale si possible ; CI complète appropriée, tests API/Web si touchés, common/Android et compilation iOS selon matrice ; aucune régression/alerte non traitée. Revue Codex et autres contrôles requis terminés, pas de finding bloquant. Ne pas confondre mergeable technique et CI verte.
- PR prête à relire : références IMP/MOB/UX/ECO, impacts et version réelle, tests et résultats honnêtes, limites, flags, migration et plan rollback, aucune suppression injustifiée. Mettre à jour le registre et preuves. Si un test réel est nécessaire mais non fait, statut Merge (pas Recetté) et gate bloquée.
- Merge seulement après contrôles et permission de travail ; vérifier workflow post-merge et santé/déploiement VPS lorsque applicable. Pour mobile, appliquer le workflow de recette validé : fournir l’APK exact, obtenir et tracer l’accord physique Android avant merge lorsque pertinent ; store submission distincte. Ne pas promettre un merge futur non exécuté.
- Critères MOB intégralement validés avant les solder. Ne jamais supprimer des exigences, remplacer une décision sans ADR, ni déclarer un prototype/lab livré. Les nouvelles idées entrent en backlog avec ID et arbitrage ; les changements de scope gardent historique. Un lot documentaire peut se terminer sans preuve appareil, mais ne valide pas gate technique.
- Kill switches indépendants pour packs/live/sync/push/flags par parc ou plateforme, fallback local compatible. Les binaires déjà installés ne peuvent pas toujours être retirés/downgradés : halt rollout, forward hotfix version supérieure, serveur rétrocompatible, migration/recovery de données ; rollback ne restaure pas automatiquement des données légalement supprimées.

### 5.1 Matrice de tests

| Niveau | Exemples | Fréquence/gate |
|---|---|---|
| Common unitaires | date/fuseau, typologie tour, transitions, heuristique, parsing, IDs et erreurs | Chaque changement métier/mobile |
| Intégration SQLite / packs | atomicité, checksum, reprise, migrations, crash, owner, cache | Chaque lot pack/outbox/DB ; gate B/C/D |
| Contrats API / .NET | OpenAPI diff, pagination, auth/roles, idempotence, replay, tombstone, RANK/PASS/TRIP | Tout changement contrat/API, gates D/V1 |
| UI native | navigation, back, permissions, focus, texte, 8 langues, états, liste alternative | Lots UI et gates P/V1/V2 |
| Appareil réel | Android milieu de gamme, release, mode avion, GPS refusé, faible espace/batterie, force kill ; iPhone avant Apple | A, B, P, D/V1 et Apple ; preuve appareil/OS/commit |
| Sécurité et privacy | A/B, token rotation, cache/outbox, export/purge, liens hostiles, logs, SDK et permissions | A05, D, V1, V2 push, V3 UGC/groupe |
| Performance/ops | démarrage p50/p95, 60 FPS cible, 200 ms locale, 50 Mo téléchargement cible, mémoire, réseau, CPU VPS, énergie et charge | Baseline A02/A07 puis B/C/D et release ; objectifs à mesurer/arrêter |
| Recette métier / recherche utilisateur | U01–U20, valeur Companion, répétition d'usage, erreurs et compréhension | Gate par horizon, pas d'invention de résultats |
| Store/distribution | signature, numéros, manifest, metadata, suppression compte, règles/testeurs/approbation réels | A06, Android 1.0 et iOS gate séparée |

Les valeurs 1,5 s de démarrage, 60 FPS, 200 ms local, 50 Mo hors packs sont cibles initiales de l'ADR, pas garanties. Fixer mesure TTID/TTFD et percentiles, mémoire/batterie (scénario et repos comparé), plafonds pack/locale, débit, quotas et CPU/RAM VPS lors de gate A. Les régressions bloquent sauf dérogation mesurée et approuvée. Ne jamais lancer charge lourde production, ni tester à partir d'un faux parc en prétendant résultat réel. En V1, zéro perte/doublon critique et isolation A/B sont exigences, pas moyenne tolérée.

## 6. Risques, dépendances externes et décisions

| Risque / inconnue | Action et lot principal | Condition d'arrêt |
|---|---|---|
| Carte offline et droits | [IMP-002](mobile-implementation/01-pilote.md#imp-002), [IMP-006](mobile-implementation/01-pilote.md#imp-006), [IMP-007](mobile-implementation/01-pilote.md#imp-007) | Pas de source autorisée, modèle trop coûteux ou SDK incompatible |
| Performance et autonomie | [IMP-007](mobile-implementation/01-pilote.md#imp-007), [IMP-013](mobile-implementation/01-pilote.md#imp-013), [IMP-034](mobile-implementation/01-pilote.md#imp-034) | Budget non accepté, GPS fond involontaire, VPS saturé |
| CI et version Web | [IMP-004](mobile-implementation/01-pilote.md#imp-004) | Checks requis ignorés ou déploiement Web cassé |
| Disponibilité Mac/iPhone, clés | [IMP-005](mobile-implementation/01-pilote.md#imp-005), [IMP-100](mobile-implementation/03-enrichissements-ios.md#imp-100) | Compilation iOS absente au spike, test iPhone absent avant Apple |
| Compte Play/Apple et testeurs | [IMP-065](mobile-implementation/02-android-v1.md#imp-065), [IMP-101](mobile-implementation/03-enrichissements-ios.md#imp-101) | Pas de compte/clé/autorisation, exigences non remplies |
| Synchronisation | [IMP-046](mobile-implementation/02-android-v1.md#imp-046), [IMP-064](mobile-implementation/02-android-v1.md#imp-064) | Perte, duplicata, cross-user, conflit silencieux |
| Données incomplètes | [IMP-063](mobile-implementation/02-android-v1.md#imp-063) | Pas de readiness : parc online-only, pas de promesse offline |
| Live et routage | [IMP-073](mobile-implementation/03-enrichissements-ios.md#imp-073), [IMP-083](mobile-implementation/03-enrichissements-ios.md#imp-083) | Source/droit/TTL non qualifié, pas de graphe validé |
| Support/modération | [IMP-102](mobile-implementation/04-ecosysteme.md#imp-102) | Aucun dispositif humain soutenable : UGC fermé |
| Coûts et abonnement | [IMP-007](mobile-implementation/01-pilote.md#imp-007), [IMP-116](mobile-implementation/04-ecosysteme.md#imp-116) | Frais récurrents non acceptés, ne pas engager de service obligatoire |

La durée dépend notamment des données, des droits cartographiques, de la faisabilité native, de la difficulté sync et des testeurs. La roadmap fixe l'ordre et les gates ; elle ne prétend pas connaître une date de sortie. Toute estimation de charge sera établie lot par lot après spike, et révisée selon les preuves. Les services payants et frais stores sont arbitrages explicites, pas des achats.

## 7. Première exécution proposée (historique du 3 décembre 2026)

> Section conservée comme trace du cadrage initial. L'exécution réelle a suivi cet ordre jusqu'à IMP-021 ; voir le [registre de suivi](mobile-implementation/07-suivi.md) pour l'état courant.

Commencer par [IMP-001](mobile-implementation/01-pilote.md#imp-001) (charte, responsable/gates/mesures), puis [IMP-002](mobile-implementation/01-pilote.md#imp-002) (données et parc pilote, contrats et droits) ; poursuivre [IMP-003](mobile-implementation/01-pilote.md#imp-003) et [IMP-004](mobile-implementation/01-pilote.md#imp-004), puis spike [IMP-005](mobile-implementation/01-pilote.md#imp-005)/[IMP-006](mobile-implementation/01-pilote.md#imp-006). Aucun scaffold durable avant [IMP-007](mobile-implementation/01-pilote.md#imp-007). Le prochain lot doit être autorisé et vérifié par le propriétaire ; la fusion de cette roadmap ne lance ni implémentation ni publication.

**État initial (3 décembre 2026) :** documents de choix, audit, périmètre et UX mergés ; aucune exigence MOB déclarée livrée pour l'application native. **État au 16 décembre 2026 :** voir l'en-tête de ce document et le registre de suivi ; toujours aucune exigence MOB déclarée soldée.
