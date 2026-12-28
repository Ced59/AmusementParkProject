# Roadmap mobile — Première version publique Android

> Horizon V1 · proposition du 3 décembre 2026. [Index et règles](../mobile-implementation-roadmap.md) · [Matrice exhaustive](06-tracabilite.md) · [Périmètre MOB](../../product/mobile-functional-scope-2026-12-03.md) · [UX](../mobile-ux-ui-design-2026-12-03.md).
>
> 32 lots proposés, 55 exigences MOB affectées. Statut de départ : **non démarré**. Les numéros IMP sont des identifiants de backlog, pas des numéros GitHub. Les versions sont des trains cibles, à ajuster aux releases réelles. Un lot ne démarre qu'après ses dépendances et gates ; tous les lots exécutables appliquent la Definition of Ready/Done et les règles de rollback de l'index. Une PR de cadrage/spike/recette n'est pas une livraison de capacité.

## Cadrage du train 0.6 « Catalogue public » — ouverture du 27 décembre 2026

> Étape de cadrage uniquement (documentation) : aucun code, aucun bump. Gate P franchie le 27/12/2026 (IMP-034) et train 0.3 (refonte graphique) clos le même jour : le prérequis du train 0.6 est rempli. État des lieux relevé sur `master` `fbfe1eac` (post-clôture du train 0.3, PR #1603 ; les fichiers cités ont été vérifiés identiques à ce master). Un lot est ajouté par ce cadrage (IMP-039A, installation express), sans renumérotation. Les arbitrages listés en fin de section restent au propriétaire ; ce cadrage ne les tranche pas.

### État des lieux au 27 décembre 2026

**Surface API en ligne réellement exposée** (lecture publique anonyme, sauf mention contraire ; préfixe `/api` omis) :

| Besoin du train | Endpoints existants | État |
|---|---|---|
| Liste et recherche de parcs | `GET /parks` — pagination, `query`/`name`, `region`, `type`, `audienceClassification`, `countryCode`, `hasValidCoordinates`, `closedFilter`, `status`, `visibleOnly`, `cardView` ; réponse `PagedResponseDto<ParkDto>` (DTO complet : coordonnées, descriptions localisées, `countsByCategory`, résumé horaires, `photoImageId`, `currentLogoImageId`) | Exposé ; l'app n'en consomme qu'un sous-ensemble |
| Recherche transverse | `GET /search` — `query`, `categories[]`, `region`, pagination, langue via `Accept-Language` ; 400 si ni terme ni catégorie | Exposé ; non consommé par l'app |
| Recherche géographique | `GET /parks/geo-search` (`latitude`, `longitude`, rayon, pagination), `GET /parks/map-visible` (points carte et filtres), `GET /parks/{id}/distances`, `GET /parks/{id}/nearby` | Exposés ; non consommés par l'app |
| Fiche parc | `GET /parks/{id}`, `GET /parks/{id}/detail-summary` → `ParkDetailSummaryDto` : parc, **`mainImage` (`ImageDto`)**, références, `rating`, `hasCurrentPricing`, `hasPublicHistory`, compteurs par catégorie | Exposé ; `mainImage` non projeté côté mobile |
| Éléments et standalone | `GET /park-items` (paginé : `parkId`, `search`, `category`, `type`, `zoneId`, `manufacturerId`), `GET /park-items/park/{parkId}`, `GET /park-items/{id}` (+ `siblings`, `related`) ; `GET /standalone-attractions` (+ `map-visible`, `{id}`) | Exposés ; non consommés par l'app |
| Horaires et tarifs | `GET /parks/{parkId}/opening-hours` (`from`/`to` → `ParkOpeningHoursCalendarDto`), `GET /parks/{parkId}/pricing` (→ `ParkPricingDto` public) | Exposés ; non consommés par l'app |
| Classements | `GET /ratings/rankings`, `GET /ratings/rankings/park-items`, `GET /ratings/{targetType}/{targetId}/summary` (publics ; les routes `me/*` sont authentifiées) | Exposés ; non consommés par l'app |
| Capacités mobiles publiques | `GET /public/mobile-capabilities` (flags publics) | Exposé ; consommé par l'app (IMP-012) |
| Packs (régime pilote) | `GET /mobile/offline-packs/catalogue`, `…/{parkId}/{locale}/{tier}/readiness`, `…/{revisionId}/manifest`, `…/chunks/{chunkId}` — accès par grant appareil (clé d'appareil, `generation.json`, admission/epochs/fence DEC-021) | Régime pilote uniquement ; à remplacer par IMP-039 |

**Ce que l'app fait déjà en ligne (0.3.0).** Explorer = recherche texte libre et pagination sur `GET /parks` (`visibleOnly=true`, `cardView=true`, pages de 20) via `PublicCatalogRepository` ; fiche parc = `GET /parks/{id}/detail-summary` réduit aux compteurs par catégorie. La projection mobile versionnée (`MOBILE/contracts/catalog.openapi.json`, modèles générés par `MOBILE/tools/generate_catalog_models.py`) ne couvre que ces deux routes et les champs `id/name/city/countryCode/openingDate/type/isVisible` (+ compteurs) : **aucun filtre natif, aucune coordonnée, aucune image, aucun horaire ni tarif n'atteint l'app aujourd'hui**. Le reste de la surface en ligne de l'app est pilote : packs Essential d'un seul parc (Le Fleury) sous le régime DEC-019/DEC-020/DEC-021 (clé d'appareil, fenêtre d'admission, epochs, fence, scripts opérateur), catalogue local, carte offline, visite et carnet. Aucun de ces mécanismes n'est le régime cible de la V1 publique.

**Photo en ligne.** Le serveur expose déjà `mainImage` dans le detail-summary, mais la projection mobile l'exclut, le domaine `Park` n'a aucun champ image et MOBILE n'a **aucun chargeur d'images**. Le composant `ParkHero` (train 0.3, lot 2) est le point d'intégration unique documenté dans le code : projection contractuelle + chargeur approuvé + image aux droits établis. Le branchement est inscrit à IMP-037 (fiche parc en ligne) ; les packs restent sans média à ce train (photos hors DEC-019, packs étendus = décision droits séparée et ultérieure).

**Fiches IMP-035 à IMP-040.** Toutes présentes dans ce document, statut « à faire », dépendances et critères MOB déjà écrits ; aucune n'est démarrée. Ce cadrage les précise sans les réécrire, sauf ajouts explicitement marqués « Cadrage 27/12/2026 » (IMP-037, IMP-039) et la fiche ajoutée IMP-039A.

### Critères d'acceptation du train — robustesse (exigence propriétaire du 27/12/2026 au soir)

Le propriétaire refuse tout resserrement du périmètre 1.0.0 mais exige une architecture V1 « bien plus robuste que la pilote », après l'incident serving du 27/12/2026 (surface pilote éteinte en silence par un épinglage de version, diagnostic aveugle, scripts opérateur porteurs d'infrastructure). Ces cinq critères s'appliquent à **chaque lot du train**, en plus de ses critères propres ; un lot qui ne peut pas les prouver ne se déclare pas terminé.

| # | Critère | Preuve attendue dans chaque lot concerné |
|---|---|---|
| R1 | **Plages de compatibilité, jamais d'égalités épinglées** entre artefacts indépendants (app, matériel serveur, manifeste, contrat) : toute compatibilité est une plage déclarée une fois, à un seul endroit d'autorité. | Test de contrat/CI vérifiant la plage (bornes acceptées, hors-plage refusé explicitement) ; recherche de la chaîne de version dans le lot, aucun second épinglage introduit. |
| R2 | **Distribution native, aucun script opérateur porteur d'infrastructure** : les opérations de distribution de packs sont des opérations serveur natives, idempotentes et testées (IMP-039) ; aucun script Termux ne doit rester nécessaire à un fonctionnement courant. | Tests serveur d'idempotence et de reprise ; recette du lot sans aucun geste opérateur manuel sur le VPS. |
| R3 | **Échecs nommés, rien d'avalé en silence** : toute vérification qui échoue expose un motif nommé et journalisé, visible dans les diagnostics (contre-exemple pilote : `verifyStored` avalant son exception — copie « inutilisable » sans raison le 27/12/2026). | Tests des motifs d'échec principaux ; diagnostic Dev affichant le motif exact sur un échec provoqué. |
| R4 | **Aucune surface éteinte silencieusement** : un chargement ou une capacité qui échoue laisse la surface visible avec un état explicite (contre-exemple pilote : port pilote `null` avalé, toute la surface packs disparue sans message en 0.3.0). | Test de l'état d'échec par surface touchée ; recette physique incluant le cas d'échec, pas seulement le cas nominal. |
| R5 | **Migrations testées de première classe** : tout changement d'épinglage, de format ou de schéma embarque sa migration dans le même lot, prouvée par tests (migration depuis l'état réel précédent, reprise idempotente). | Tests de migration sur fixture de l'état précédent ; aucune migration laissée à un script ou à une étape manuelle. |

### Ordre des lots et dépendances critiques

Gate P franchie : les dépendances pilote de IMP-035 (IMP-034) et de IMP-039 (IMP-020, IMP-034) sont satisfaites. Ordre d'exécution retenu par ce cadrage :

1. **IMP-035** — socle : il étend la projection contractuelle et le repository en ligne dont dépendent IMP-036 et IMP-037. Premier lot de code du train.
2. **IMP-037** — dépend de IMP-035 ; porte les fiches complètes et le branchement photo en ligne.
3. **IMP-036** — dépend de IMP-035 (+ IMP-024, fait) ; suit IMP-037 dans cet ordre, un intercalage après IMP-035 resterait sans impact de dépendance (simple préférence d'ordre).
4. **IMP-038** — dépend de IMP-037 (+ IMP-023, fait) : la recherche terrain consomme les fiches pratiques complètes.
5. **IMP-039** — dépendances formelles déjà satisfaites (IMP-020, IMP-034) : le chantier serveur de distribution publique peut démarrer en parallèle des lots d'interface, mais son volet client (mises à jour, readiness affichée) se recale sur les surfaces livrées. C'est le lot critique du train au sens R1/R2/R5.
6. **IMP-039A** — installation express (nouveau lot) : dépend de IMP-039 (distribution publique) et de IMP-037 (fiche en ligne portant l'action).
7. **IMP-040** — dépend de IMP-037 (+ IMP-026, fait) ; ferme le train.

Dépendance transverse : chaque extension de la projection mobile (filtres, coordonnées, horaires, image…) régénère la baseline de contrat `MOBILE/contracts/catalog.openapi.json` et les modèles générés **dans le même lot** que le code qui la consomme — fichiers appariés, jamais de lot séparé.

### Précisions de cadrage par lot

- **IMP-035** — Objectif cadré : passer Explorer d'une recherche texte seule à la recherche globale de la fiche, sur les paramètres réellement exposés par `GET /parks` et `GET /search` (type/catégories, région, pays, audience, statut, fermés), standalone consultable via ses routes dédiées sans parc parent fictif ; la projection mobile s'étend en conséquence. Preuves : tests de contrat sur la nouvelle baseline, tests repository (pagination, annulation, filtre invalide, offline partiel), recette physique Android (recherche mondiale réelle, standalone, nouvelles chaînes en 8 langues).
- **IMP-036** — Objectif cadré : brancher `geo-search` et `map-visible` existants ; aucun endpoint serveur à créer sauf écart prouvé au lot. Preuves : tests viewport/bornes et cache, recette physique (point manuel, refus GPS, fallback liste).
- **IMP-037** — Objectif cadré : fiche complète en ligne — horaires (`opening-hours`), tarifs (`pricing`), caractéristiques et restrictions (détail parc et éléments) — **et branchement photo `mainImage`** (voir ajout à la fiche). Preuves : tests dates/fuseaux/devises et valeurs nullables, recette physique sur un parc réel avec photo, horaires et tarifs ; états sans photo et sans horaires explicites (R4).
- **IMP-038** — Selon fiche. Preuves : tests offline sur le catalogue local, recette terrain (liste/carte équivalentes, repères privés).
- **IMP-039** — Objectif cadré étendu (voir ajout à la fiche) : aux mises à jour et à la readiness de la fiche d'origine s'ajoute le **changement de régime** — distribution publique des packs signés sans clé d'appareil, sans fenêtre d'admission, sans epochs ni fence, sans script opérateur ; opérations serveur natives idempotentes et testées (R2), compatibilité par plages (R1), motifs d'échec nommés côté readiness (R3, rejoint MOB-OFF-09). Preuves : tests serveur du nouveau régime (publication, mise à jour, retrait, reprise), recette physique de bout en bout **sans aucun geste Termux**, ancienne révision conservée en cas d'échec.
- **IMP-039A** — Nouveau lot, fiche dédiée ci-dessous (installation express).
- **IMP-040** — Objectif cadré : partage OS des fiches (URL publique localisée) et lecture des classements publics existants (`/ratings/rankings`, `/ratings/rankings/park-items`). Dépendance ouverte : la publication `/.well-known/assetlinks.json` (MOB-APP-08, lot Web séparé toujours ouvert) conditionne la vérification des App Links, pas le partage sortant. Preuves : tests deep link/partage sans donnée privée, recette physique (partage réel, classement identique au Web).

### Arbitrages ouverts (à trancher par le propriétaire, non tranchés par ce cadrage)

- **A-V1-1 — Découpage de IMP-039** : un seul lot, ou subdivision en sous-lots explicites (régime serveur d'abord, client ensuite), comme la Definition of Ready l'autorise pour un changement d'API indépendant ?
- **A-V1-2 — Numérotation de l'installation express** : proposition **IMP-039A** (convention des suffixes : IMP-004A-D, IMP-013A), placé dans le train 0.6 après IMP-039 — à valider.
- **A-V1-3 — Chargeur d'images** : aucun n'existe dans MOBILE ; le choix de la dépendance (ou d'une implémentation maison) pour la photo en ligne d'IMP-037 est un arbitrage propriétaire (licence, poids, performance).
- **A-V1-4 — Sort du régime pilote** : après IMP-039, le régime DEC-021 (admission/epochs/fence, parc Le Fleury) est-il éteint, ou maintenu en parallèle pour le canal APF Dev le temps du train ? La bêta reste fermée jusqu'à 1.0.0 (D-034-1) dans les deux cas.
- **A-V1-5 — Périmètre d'activation de la distribution publique** : mondiale d'emblée, ou parcs qualifiés par readiness d'abord (les autres parcs restant « en ligne seulement », cf. IMP-063 au train 0.9) ?
- **A-V1-6 — Version marketing du train** : la roadmap historique nomme ce train « 0.6 », mais les versions réelles sont à 0.3.0 (le train design n'était pas prévu à l'origine) ; le numéro à réserver au premier lot de code V1 relève du propriétaire, selon la politique de versionnement (MINOR de train). **TRANCHÉ par le propriétaire le 27 décembre 2026 : « On continue dans l'ordre donc 0.4.0 vu qu'on vient de finir le train 0.3.0 » — la version du train V1 est 0.4.0**, en séquence des trains réels (pilote 0.2, design 0.3, V1 0.4) ; la numérotation « 0.6 » de la roadmap historique est abandonnée. Appliqué dès le premier lot de code (IMP-035).
- **A-V1-7 — `assetlinks.json`** : la publication du `/.well-known/` (MOB-APP-08) reste un lot Web séparé non lancé ; IMP-040 peut-il se clore sans elle, ou faut-il la planifier avant ?

## 0.6 — Catalogue public et préparation locale

**Objectif :** Étendre le pilote à la découverte mondiale en ligne, sans promettre offline pour tous les lieux.

**Sortie attendue :** Version interne 0.6 : catalogue/recherche/radar/fiches, capacités par lieu, fonctions pratiques et stockage. Dépend de Gate P.

| Lot | Sujet | Dépendances directes | MOB |
|---|---|---|---:|
| [IMP-035](#imp-035) | Recherche globale et filtres natifs | [IMP-034](01-pilote.md#imp-034) | 2 |
| [IMP-036](#imp-036) | Radar mondial et recherche géographique | [IMP-035](02-android-v1.md#imp-035), [IMP-024](01-pilote.md#imp-024) | 1 |
| [IMP-037](#imp-037) | Horaires, tarifs, caractéristiques et restrictions | [IMP-035](02-android-v1.md#imp-035), [IMP-002](01-pilote.md#imp-002) | 4 |
| [IMP-038](#imp-038) | Recherche terrain, filtres pratiques et repères | [IMP-037](02-android-v1.md#imp-037), [IMP-023](01-pilote.md#imp-023) | 3 |
| [IMP-039](#imp-039) | Mises à jour de packs et readiness détaillée | [IMP-020](01-pilote.md#imp-020), [IMP-034](01-pilote.md#imp-034) | 2 |
| [IMP-039A](#imp-039a) | Installation express d'une visite depuis la fiche en ligne | [IMP-039](02-android-v1.md#imp-039), [IMP-037](02-android-v1.md#imp-037) | 0 |
| [IMP-040](#imp-040) | Partage système et classement public | [IMP-037](02-android-v1.md#imp-037), [IMP-026](01-pilote.md#imp-026) | 2 |

<a id="imp-035"></a>
### IMP-035 — Recherche globale et filtres natifs

- **Statut :** fusionné le 28/12/2026 (PR #1605, master `35a368335`) ; recette physique propriétaire validée le 28/12/2026.
- **Train / horizon :** 0.4 / V1 (numérotation historique « 0.6 » abandonnée, voir A-V1-6).
- **Dépendances directes :** [IMP-034](01-pilote.md#imp-034)
- **ECO :** `ECO-D03`, `ECO-F06`.
- **MOB responsables :** `MOB-EXP-02`, `MOB-EXP-05`.
- **UX concernées (principales) :** `UX-EXP-02`, `UX-EXP-05`.
- **Zones impactées :** MOBILE catalogue ; API Search/Parks/Standalone lecture.

**Travail à réaliser.** Adapter recherche par type/ID, pagination/filtres réellement exposés, standalone avec fiche dédiée et lien officiel, distinction inconnu/non visible ; cache borné, recherche manuelle sans GPS.

**Tests et preuves.** Tests pagination/annulation, types et IDs, offline partiel, filtre invalide, langues/longues chaînes, no N+1.

**Acceptation / condition de passage.** Recherche mondiale en ligne et standalone consultable sans faux parent ; journal standalone reste conditionné à PASS.

**Déploiement, repli et rollback.** Flag filtres par contrat ; repli recherche simple, pas de changement visibilité.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-EXP-02` — Recherche globale et filtres | Recherche vide et résultats partiels explicites ; aucun chargement massif du catalogue. |
| `MOB-EXP-05` — Fiche attraction isolée | Ne pas appeler les routes d'un parc parent fictif ; support du journal à valider séparément. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-036"></a>
### IMP-036 — Radar mondial et recherche géographique

- **Statut :** en cours — PR ouverte, recette physique propriétaire en attente (train réel 0.4.0, pas de bump marketing ; compteurs de build incrémentés).
- **Train / horizon :** 0.4 / V1 (numérotation historique « 0.6 » abandonnée, voir A-V1-6).
- **Dépendances directes :** [IMP-035](02-android-v1.md#imp-035), [IMP-024](01-pilote.md#imp-024)
- **ECO :** `ECO-F06`.
- **MOB responsables :** `MOB-EXP-03`.
- **UX concernées (principales) :** `UX-EXP-03`.
- **Zones impactées :** MOBILE carte et UX-EXP-03 ; API geo-search/map-visible.

**Travail à réaliser.** Carte monde à clusters, rayon/point manuel, carte/liste, GPS facultatif, bornes viewport/zoom/pagination et cache ; pas de collecte permanente. Distances approximatives, pas de trajet routier.

**Réalisation (lot IMP-036).** Le port `CatalogRepository` gagne deux lectures consommées par les mêmes décorateurs (capacité, résilience, diagnostics) : `GET /parks/map-visible` (points minimaux des parcs visibles — identité, nom, ville, pays, statut, position validée ; réponse bornée par le plafond de transport) et `GET /parks/geo-search` (pages de 100 autour d'un centre, rayon parmi 10/25/50/100/250 km, défaut 50 comme le serveur ; un 404 `park.geo-search.empty` = page vide nommée « aucun parc autour », jamais une erreur affichée). Le serveur ne trie pas par distance : les pages sont fusionnées et classées par distance haversine côté client (`RadarStateHolder`), distances toujours libellées « à vol d'oiseau », jamais un trajet. La projection contractuelle gagne les deux routes et le schéma `ParkMapPointDto` (baseline = baseline de master + le seul delta du lot ; `ParkDto` gagne `latitude`/`longitude`, modèles Kotlin régénérés). Écran dédié `features/radar/` (état immuable, holder, logique carte pure testée : clusters par grille de zoom côté client, bornes viewport, anneau du rayon, élément le plus proche d'un tap, zoom d'encadrement) ; centres possibles sans aucune permission : lieu recherché (points `map-visible`), centre de la carte, ou position GPS — le GPS réutilise tel quel la pile premier plan d'IMP-024 (holder + adaptateur Android ; permission uniquement au tap explicite, position en mémoire seule, jamais stockée ni envoyée ; refus/off/no-fix nommés, le radar reste pleinement utilisable). Carte : **OpenStreetMap comme le site** (arbitrage propriétaire du 28/12/2026) — même gabarit de tuiles `https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png` (a/b/c, 256, zoom max 19), attribution « © OpenStreetMap contributors » affichée dans l'écran à côté du crédit APF, MapLibre Native 13.0.2 ; surface **en ligne uniquement**, aucun téléchargement de masse ni pré-chargement de tuiles (politique OSM), seul le cache ambiant du SDK ; la carte pilote hors ligne reste inchangée (frontière DEC-019). Échec ou absence de carte (iOS inclus) → repli liste nommé, mêmes parcs et mêmes actions (R4) ; un échec de recherche géographique ne masque jamais les points déjà chargés. État du radar (ouvert, lieu, centre, source, rayon, mode) porté par `NavigationSnapshot` avec défauts rétrocompatibles et validation par `normalized()`. Aucune exigence MOB n'est soldée par ce lot ; MOB-EXP-03 reste à solder après recette physique complète (point manuel, refus GPS, fallback liste).

**Tests et preuves.** Tests point manuel, refus GPS, absence de données, grand viewport, débit et mémoire, carte inaccessible/list fallback.

**Acceptation / condition de passage.** Radar fonctionne sans permission et sans charger catalogue mondial d'un coup ; serveur sous budget.

**Déploiement, repli et rollback.** Flag radar ; fallback recherche texte et liste, pas de tuile hors droit.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-EXP-03` — Carte du monde / Radar | Sans permission, saisie de ville/point ; distance approximative distinguée d'un trajet. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-037"></a>
### IMP-037 — Horaires, tarifs, caractéristiques et restrictions

- **Statut :** fusionné le 28/12/2026 (PR #1606, master `7d4fa365`) ; recette physique propriétaire validée le 28/12/2026.
- **Train / horizon :** 0.4 / V1 (numérotation historique « 0.6 » abandonnée, voir A-V1-6).
- **Dépendances directes :** [IMP-035](02-android-v1.md#imp-035), [IMP-002](01-pilote.md#imp-002)
- **ECO :** `ECO-D03`, `ECO-F03`.
- **MOB responsables :** `MOB-EXP-07`, `MOB-EXP-08`, `MOB-EXP-09`, `MOB-FAM-02`.
- **UX concernées (principales) :** `UX-EXP-07`, `UX-EXP-06`.
- **Zones impactées :** MOBILE fiches ; API horaires/tarifs/références existants.

**Travail à réaliser.** Calendrier fuseau parc, date/source/validité, prix/devise originale et lien officiel externe ; fiches techniques et restrictions documentées, âge et incertitude, données manquantes ≠ fermé/autorisé. Cache local des champs durables permis.

**Cadrage 27/12/2026 — branchement photo en ligne ajouté au périmètre.** Projeter `mainImage` (déjà exposé par `GET /parks/{id}/detail-summary`, `ParkDetailSummaryDto.MainImage`) dans la projection mobile versionnée (baseline `catalog.openapi.json` et modèles régénérés dans ce lot), introduire le chargeur d'images approuvé par le propriétaire (arbitrage A-V1-3 du cadrage du train) et brancher le hero de fiche (`ParkHero`, point d'intégration unique préparé au train 0.3, lot 2). Photo en ligne uniquement ; les packs restent sans média à ce train (DEC-019).

**Réalisation (lot IMP-037).** Le port `CatalogRepository` gagne quatre lectures consommées par les mêmes décorateurs (capacité, résilience, diagnostics) : `GET /parks/{parkId}/opening-hours` (fenêtre bornée hier → +28 jours UTC ; un 404 = état de contenu vide nommé, un jour non défini = inconnu, jamais fermé — MOB-EXP-07), `GET /parks/{parkId}/pricing` (demandé seulement si le detail-summary annonce `hasCurrentPricing` ; montants affichés tels que publiés, dans la devise du contrat, aucune conversion ; modes Fixed/Range/Dynamic rendus explicitement), `GET /park-items/park/{parkId}` (liste paginée des éléments publics, « afficher plus ») et `GET /park-items/{id}` (fiche élément : description en texte brut, faits techniques structurés métrique d'abord sans conversion, conditions d'accès publiées — provenance/confiance non affichées dans ce lot). La projection contractuelle gagne ces quatre routes et leurs schémas (baseline régénérée dans le lot, modèles Kotlin régénérés) ; les libellés des 31 types `ParkItemTypeDto` et des 9 catégories, reportés d'IMP-035, sont partagés via `itemKindLabel` (design system) entre catalogue pilote hors ligne, fiche parc, fiche élément, fiche standalone et résultats de recherche (un résultat PARK_ITEM ouvre désormais la fiche élément, le parc parent restant joignable depuis cette fiche). Photo : `mainImage` projeté (id + textes alternatifs localisés), URL publique `/images/binary/{id}`, `ParkHero` charge la photo via **Coil 3** (backend réseau Ktor 3, réutilise la pile HTTP existante) avec repli dégradé si absente ou en échec et voile de lisibilité ; **A-V1-3 reste ouvert : ce choix est proposé au propriétaire dans la PR, non tranché par lui**. Aucune exigence MOB n'est soldée par ce lot.

**Tests et preuves.** Tests dates DST/fuseaux, monnaie, nullable, restrictions contradictoires, offline TTL, labels longs ; pas de devis ni verdict sécurité.

**Acceptation / condition de passage.** Infos pratiques lisibles et sourcées, pas de réservation intégrée ni recommandation sécurité.

**Déploiement, repli et rollback.** Flag champs selon qualité ; repli officiel et inconnu.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-EXP-07` — Horaires et saisons | Un jour non renseigné est inconnu, pas fermé ; horaires du jour datés. |
| `MOB-EXP-08` — Tarifs et liens de réservation | Aucune promesse de prix ou disponibilité ; afficher date et conditions ; pas de paiement intégré. |
| `MOB-EXP-09` — Fiches techniques des attractions | Les faits structurés absents ne sont pas déduits d'une description. |
| `MOB-FAM-02` — Restrictions des attractions | Aucun feu vert de sécurité ; consignes du parc priment. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-038"></a>
### IMP-038 — Recherche terrain, filtres pratiques et repères

- **Statut :** à faire.
- **Train / horizon :** 0.6 / V1.
- **Dépendances directes :** [IMP-037](02-android-v1.md#imp-037), [IMP-023](01-pilote.md#imp-023)
- **ECO :** `ECO-C03`, `ECO-F03`.
- **MOB responsables :** `MOB-MAP-06`, `MOB-MAP-07`, `MOB-FAM-01`.
- **UX concernées (principales) :** `UX-VIS-06`, `UX-VIS-07`.
- **Zones impactées :** MOBILE liste/carte/repositories, repères privés.

**Travail à réaliser.** Recherche locale par zone/type/nom et statut fait, WC/restauration/services/accès connus, coordonnée absente visible liste ; repères parking/casier/rendez-vous choisis, privés locaux, supprimer. Pas d'itinéraire ni partage position.

**Tests et preuves.** Tests offline, tri distance approximative, aucun GPS, repères sans envoi réseau, TalkBack et accès WC en peu de gestes.

**Acceptation / condition de passage.** Liste et carte équivalentes ; repères corrigibles et privés.

**Déploiement, repli et rollback.** Flag repères ; fallback liste et journal intacts.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-MAP-06` — Recherche sur carte | Résultats stables offline ; aucun tri par distance prétendument piétonne. |
| `MOB-MAP-07` — Repères personnels | Coordonnées personnelles privées, pas d'envoi serveur automatique. |
| `MOB-FAM-01` — Filtres pratiques | Information inconnue différenciée ; liste alternative à la carte. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-039"></a>
### IMP-039 — Mises à jour de packs et readiness détaillée

- **Statut :** à faire.
- **Train / horizon :** 0.6 / V1.
- **Dépendances directes :** [IMP-020](01-pilote.md#imp-020), [IMP-034](01-pilote.md#imp-034)
- **ECO :** `ECO-B03`, `ECO-B04`.
- **MOB responsables :** `MOB-OFF-08`, `MOB-OFF-09`.
- **UX concernées (principales) :** `UX-OFF-03`, `UX-EXP-04`.
- **Zones impactées :** MOBILE updater/UI, API manifeste/readiness.

**Travail à réaliser.** Mise à jour explicite/option Wi-Fi, ETag, diff/chunks seulement si format prouvé, rollback révision, affichage capacités indépendantes (carte, plan, horaires, live conditionnel). Aucun pack auto volumineux.

**Cadrage 27/12/2026 — changement de régime ajouté au périmètre (décision propriétaire du 27/12/2026).** Ce lot porte aussi la **distribution publique des packs signés**, qui met fin au régime pilote pour la V1 : suppression de la clé d'appareil, de la fenêtre d'admission, des epochs et du fence DEC-021 et des scripts opérateur, remplacés par des opérations serveur natives, idempotentes et testées (critères R1/R2/R5 du cadrage du train). Le cadrage ne modifie pas le régime pilote en place ; son sort après ce lot est l'arbitrage A-V1-4, et le découpage éventuel de ce lot en sous-lots l'arbitrage A-V1-1.

**Tests et preuves.** Tests ancien/nouveau, ETag changé, différence incomplète, offline/droits retirés, update en session, taille/espace.

**Acceptation / condition de passage.** Ancienne révision reste active en échec ; parc online-only clairement distingué.

**Déploiement, repli et rollback.** Flag update différentielle ; full pack borné en repli, garder journal.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-OFF-08` — Mises à jour de packs | Mise à jour incompatible ou interrompue sans dégradation de la visite active. |
| `MOB-OFF-09` — État de disponibilité | Chaque fonction sait pourquoi elle est absente ; pas de faux badge '100 % disponible'. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-039a"></a>
### IMP-039A — Installation express d'une visite depuis la fiche en ligne

- **Statut :** à faire (lot ajouté par le cadrage du train 0.6 du 27/12/2026, sur décision propriétaire du 27/12/2026 ; numérotation proposée, arbitrage A-V1-2).
- **Train / horizon :** 0.6 / V1.
- **Dépendances directes :** [IMP-039](02-android-v1.md#imp-039), [IMP-037](02-android-v1.md#imp-037)
- **ECO :** `ECO-B03`, `ECO-F06`.
- **MOB responsables :** Aucun nouveau MOB affecté à ce stade : capacité d'enchaînement des surfaces existantes (fiche en ligne IMP-037, distribution publique IMP-039, démarrage de visite IMP-027) ; rattachement à la matrice de traçabilité à faire au lot.
- **UX concernées (principales) :** fiche parc en ligne (IMP-037), panneau visite de l'Accueil (train 0.3, lot 3).
- **Zones impactées :** MOBILE fiche parc en ligne, téléchargement de pack et démarrage de visite ; aucun nouvel endpoint attendu (distribution publique d'IMP-039).

**Travail à réaliser.** Depuis la fiche EN LIGNE d'un parc, l'action « Démarrer une visite » déclenche en arrière-plan le téléchargement du pack Essentiel du parc (régime public d'IMP-039), avec progression et annulation, puis ouvre la visite sur le catalogue local ainsi installé. La visite reste **hors-ligne d'abord** par conception : aucune visite ne démarre sans données locales vérifiées. Si le pack est déjà installé et à jour, l'action ouvre directement la visite. En échec de téléchargement, l'échec est nommé et la fiche reste entièrement utilisable en ligne (critères R3/R4 du cadrage du train). Aucun démarrage silencieux : l'action reste un tap explicite de l'utilisateur.

**Tests et preuves.** Tests d'enchaînement (pack absent → téléchargement → visite ; pack présent → visite directe ; échec réseau nommé ; annulation sans état partiel) ; recette physique Android de bout en bout sur un parc réel non installé, carnet et visites existantes intacts.

**Acceptation / condition de passage.** Une visite terrain peut démarrer depuis la découverte en ligne par un seul geste explicite, sans passer par l'écran des téléchargements, et la garantie hors-ligne de la visite est inchangée.

**Déploiement, repli et rollback.** Flag par capacité sur la fiche ; repli = parcours actuel (téléchargement explicite depuis la fiche ou « Moi », démarrage depuis le catalogue local).

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-040"></a>
### IMP-040 — Partage système et classement public

- **Statut :** à faire.
- **Train / horizon :** 0.6 / V1.
- **Dépendances directes :** [IMP-037](02-android-v1.md#imp-037), [IMP-026](01-pilote.md#imp-026)
- **ECO :** `ECO-D03`, `ECO-F06`.
- **MOB responsables :** `MOB-SHARE-01`, `MOB-EXP-10`.
- **UX concernées (principales) :** `UX-SYS-03`, `UX-EXP-08`.
- **Zones impactées :** MOBILE UX-SYS-03/EXP-08 ; API RANK lecture.

**Travail à réaliser.** Partager URL publique localisée via OS sans identifiant session ; affichage classements serveur, preuve/éligibilité/méthodologie, filtres contractuels. L'édition et classement personnel authentifiés viennent après PASS ; pas de score client divergent.

**Tests et preuves.** Tests deep link privé/invalidé, absence d'app, score non éligible, égalité/proof insuffisante, cache daté et offline URL connue.

**Acceptation / condition de passage.** Partage public sans donnée privée, classement et preuve identiques au Web.

**Déploiement, repli et rollback.** Flag classement ; repli lien Web, pas de modification moteur RANK.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-SHARE-01` — Partage système de fiche | Ne partage pas position ni identifiant de session. |
| `MOB-EXP-10` — Classements publics et personnels | Pas de rang inventé pour preuve insuffisante ; aucune fusion votes et tours. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

## 0.7 — Identité et confidentialité

**Objectif :** Connecter le compte Web à une app native, sans supprimer l'usage anonyme.

**Sortie attendue :** Gate identité intermédiaire : flux natif sécurisé, sessions appareil, cache isolé et tests de rotation/révocation. Pas encore de synchronisation de visites.

| Lot | Sujet | Dépendances directes | MOB |
|---|---|---|---:|
| [IMP-041](#imp-041) | Flux identité natif compatible avec les comptes Web | [IMP-034](01-pilote.md#imp-034), [IMP-009](01-pilote.md#imp-009), [IMP-003](01-pilote.md#imp-003) | 0 |
| [IMP-042](#imp-042) | Sessions par appareil et rotation/révocation | [IMP-041](02-android-v1.md#imp-041) | 0 |
| [IMP-043](#imp-043) | Connexion, inscription et fournisseurs externes | [IMP-041](02-android-v1.md#imp-041), [IMP-042](02-android-v1.md#imp-042) | 3 |
| [IMP-044](#imp-044) | Cache privé, isolation et changement de compte | [IMP-043](02-android-v1.md#imp-043), [IMP-017](01-pilote.md#imp-017) | 2 |
| [IMP-045](#imp-045) | Profil, préférences et consentements | [IMP-044](02-android-v1.md#imp-044), [IMP-010](01-pilote.md#imp-010) | 3 |

<a id="imp-041"></a>
### IMP-041 — Flux identité natif compatible avec les comptes Web

- **Statut :** à faire.
- **Train / horizon :** 0.7 / V1.
- **Dépendances directes :** [IMP-034](01-pilote.md#imp-034), [IMP-009](01-pilote.md#imp-009), [IMP-003](01-pilote.md#imp-003)
- **ECO :** `ECO-D01`.
- **MOB responsables :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **UX concernées (principales) :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **Zones impactées :** API Auth/Application/Infrastructure/WebAPI + tests ; ADR identité.

**Travail à réaliser.** Implémenter uniquement écarts constatés : flux code+PKCE navigateur système et redirection validée, state/nonce selon protocole, récupération et confirmation existantes, comptes Web identiques, liens externes vérifiés. Ne pas supposer que cookies Web = OAuth natif ; ne pas intégrer de secret client.

**Tests et preuves.** Tests code reuse/expiration, redirect allowlist, state/PKCE, compte non confirmé, récupération, CSRF/replay, régression login Web/Google ; OpenAPI.

**Acceptation / condition de passage.** Flux natif contractuel sans contournement, Web inchangé, flag désactivé par défaut jusqu'à client prêt.

**Déploiement, repli et rollback.** API additive, flag off et révocation codes ; rollback Web sans invalider comptes existants.

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-042"></a>
### IMP-042 — Sessions par appareil et rotation/révocation

- **Statut :** à faire.
- **Train / horizon :** 0.7 / V1.
- **Dépendances directes :** [IMP-041](02-android-v1.md#imp-041)
- **ECO :** `ECO-D02`.
- **MOB responsables :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **UX concernées (principales) :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **Zones impactées :** API/Core/Application/Infrastructure/WebAPI sessions ; migrations additives.

**Travail à réaliser.** Étendre session existante ou créer registre appareil minimal selon ADR, refresh rotation/réutilisation, révocation, expiration et ownership, limites de débit, purge/retention, migration rétrocompatible ; ne pas exposer tokens ni coordonnée.

**Tests et preuves.** Tests reuse refresh/replay, cross-user, révocation concurrente, expiration, logout, migration Mongo compatible et clients Web existants.

**Acceptation / condition de passage.** Appareil révoqué ne peut écrire à reconnexion, audit minimal et rotation prouvés.

**Déploiement, repli et rollback.** Flag sessions natives, révoquer appareils compromis ; pas de downgrade destructif de schéma.

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-043"></a>
### IMP-043 — Connexion, inscription et fournisseurs externes

- **Statut :** à faire.
- **Train / horizon :** 0.7 / V1.
- **Dépendances directes :** [IMP-041](02-android-v1.md#imp-041), [IMP-042](02-android-v1.md#imp-042)
- **ECO :** `ECO-D01`, `ECO-D02`.
- **MOB responsables :** `MOB-ID-02`, `MOB-ID-03`, `MOB-ID-04`.
- **UX concernées (principales) :** `UX-ID-01`, `UX-ID-02`.
- **Zones impactées :** MOBILE platform/browser/secure storage + UX-ID-01/02.

**Travail à réaliser.** Navigateur système, vérification redirect, échange code et tokens secure storage OS, refresh/retry, annulation, erreurs, Google si flux validé, liaison explicite jamais email non vérifié. Apple requis/condition à revalider pour iOS ; pas de WebView auth. Anonyme toujours accessible.

**Tests et preuves.** Tests login/annulation/expiration, provider indisponible, retour cold/warm, rotation, absence secret/log, Android réel et iOS compilation.

**Acceptation / condition de passage.** Compte existant reconnu, connexion native sûre et aucune import automatique ; échec garde carnet local.

**Déploiement, repli et rollback.** Flag auth, retour anonyme sans purge involontaire ; révocation secure store et runbook.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-ID-02` — Inscription et connexion | Pas de secret client embarqué ni WebView d'identité ; erreur et annulation gérées. |
| `MOB-ID-03` — Identités externes | Pas de fusion sur simple correspondance d'email non vérifiée. |
| `MOB-ID-04` — Sessions et tokens | Après expiration offline, journal local privé selon politique ; aucune écriture serveur non autorisée. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-044"></a>
### IMP-044 — Cache privé, isolation et changement de compte

- **Statut :** à faire.
- **Train / horizon :** 0.7 / V1.
- **Dépendances directes :** [IMP-043](02-android-v1.md#imp-043), [IMP-017](01-pilote.md#imp-017)
- **ECO :** `ECO-D02`, `ECO-D06`.
- **MOB responsables :** `MOB-ID-06`, `MOB-SYNC-08`.
- **UX concernées (principales) :** `UX-ID-02`.
- **Zones impactées :** MOBILE DB/keys/application, UX-ID-02.

**Travail à réaliser.** Partitionner cache/journal/outbox par propriétaire local/serveur ; verrouiller accès en expiration selon ADR, déconnexion avec choix documenté purge/brouillon, jamais envoi sous autre compte ; conserver pack public séparément. Préparer test account switch avec mutations en attente même avant transport sync.

**Tests et preuves.** Tests A/B cross-user, process death, session expire offline, rotation et purge, changement compte avec file, backup OS et accès données ; test refus de purge sans choix.

**Acceptation / condition de passage.** Aucune donnée A visible ou mutation envoyée sous B ; brouillon anonyme explicitement choisi et séparé.

**Déploiement, repli et rollback.** Suspendre sync et isoler DB si incident, pas de wipe automatique ; corriger via migration compatible.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-ID-06` — Isolation des comptes | Aucune donnée A visible/expédiée sous B ; pas de fusion silencieuse. |
| `MOB-SYNC-08` — Sync et changement de compte | Aucune mutation n'est envoyée avec un autre propriétaire, même après relance. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-045"></a>
### IMP-045 — Profil, préférences et consentements

- **Statut :** à faire.
- **Train / horizon :** 0.7 / V1.
- **Dépendances directes :** [IMP-044](02-android-v1.md#imp-044), [IMP-010](01-pilote.md#imp-010)
- **ECO :** `ECO-D06`.
- **MOB responsables :** `MOB-ID-07`, `MOB-ID-08`, `MOB-APP-07`.
- **UX concernées (principales) :** `UX-ME-01`, `UX-ME-04`, `UX-ME-02`.
- **Zones impactées :** MOBILE Moi/réglages, API profil/avatar/langue/préférences existants.

**Travail à réaliser.** Écran Moi mode anonyme/compte, profil/avatar picker OS, langue/thème/units/qualité/Wi-Fi et consentements, permission GPS à l'usage, retrait et politique privée. Ne pas demander push/photo au lancement, n'envoyer que ce que l'utilisateur choisit.

**Tests et preuves.** Tests update profil/locale, refus permission, retrait télémétrie, offline, tokens/logs, changement langue sans perte ; régression API Users.

**Acceptation / condition de passage.** Préférences cohérentes, consentements indépendants, accès anonyme et session non perturbés.

**Déploiement, repli et rollback.** Flag avatar/édition si incident ; réglages locaux restent disponibles.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-ID-07` — Gestion du profil | Permissions et validation serveur ; image choisie et suppression. |
| `MOB-ID-08` — Consentements et confidentialité | Retrait effectif, pas de dark pattern ni accès bloqué à une fonction non dépendante. |
| `MOB-APP-07` — Réglages et préférences | Paramètres persistants ; changement de langue n'efface pas un journal. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

## 0.8 — Synchronisation et Passeport commun

**Objectif :** Établir la cohérence entre Android, Web et serveur avant de connecter toutes les fonctions personnelles.

**Sortie attendue :** Gate intégrité intermédiaire : mutations ordonnées et idempotentes, conflits traités, aucune fuite ni perte ; compte facultatif.

| Lot | Sujet | Dépendances directes | MOB |
|---|---|---|---:|
| [IMP-046](#imp-046) | Contrats de sync, idempotence et versions PASS | [IMP-042](02-android-v1.md#imp-042), [IMP-044](02-android-v1.md#imp-044), [IMP-009](01-pilote.md#imp-009) | 0 |
| [IMP-047](#imp-047) | Outbox persistante et migrations locales | [IMP-046](02-android-v1.md#imp-046), [IMP-044](02-android-v1.md#imp-044) | 2 |
| [IMP-048](#imp-048) | Envoi borné, dépendances et retries | [IMP-047](02-android-v1.md#imp-047), [IMP-046](02-android-v1.md#imp-046), [IMP-043](02-android-v1.md#imp-043) | 2 |
| [IMP-049](#imp-049) | Lecture incrémentale et cohérence bidirectionnelle | [IMP-048](02-android-v1.md#imp-048) | 1 |
| [IMP-050](#imp-050) | Conflits, suppressions et centre de synchronisation | [IMP-049](02-android-v1.md#imp-049) | 2 |
| [IMP-051](#imp-051) | Carnet membre et lectures synchronisées | [IMP-050](02-android-v1.md#imp-050), [IMP-031](01-pilote.md#imp-031) | 1 |
| [IMP-052](#imp-052) | Rattachement anonyme explicite et visite liée | [IMP-051](02-android-v1.md#imp-051), [IMP-050](02-android-v1.md#imp-050) | 2 |
| [IMP-053](#imp-053) | Visites passées et édition des occurrences | [IMP-052](02-android-v1.md#imp-052), [IMP-037](02-android-v1.md#imp-037) | 2 |
| [IMP-054](#imp-054) | Notes temporelles, vote global et classement personnel | [IMP-053](02-android-v1.md#imp-053), [IMP-040](02-android-v1.md#imp-040) | 3 |
| [IMP-055](#imp-055) | Statistiques essentielles et cohérence des compteurs | [IMP-054](02-android-v1.md#imp-054), [IMP-051](02-android-v1.md#imp-051) | 1 |

<a id="imp-046"></a>
### IMP-046 — Contrats de sync, idempotence et versions PASS

- **Statut :** à faire.
- **Train / horizon :** 0.8 / V1.
- **Dépendances directes :** [IMP-042](02-android-v1.md#imp-042), [IMP-044](02-android-v1.md#imp-044), [IMP-009](01-pilote.md#imp-009)
- **ECO :** `ECO-D04`, `ECO-D05`.
- **MOB responsables :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **UX concernées (principales) :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **Zones impactées :** API/Application/WebAPI + tests et ADR sync.

**Travail à réaliser.** Auditer Idempotency-Key/ExpectedVersion existants (portée, rétention, replay, réponse ambiguë, dates partielles/cibles et mapping IDs). Spécifier par agrégat visite, occurrence, note, favoris : versions, dépendances, curseurs opaques, tombstones, erreurs, limites batch, retries, conflits ; réutiliser endpoints existants, nouvel endpoint sync seulement si nécessaire et ADR. Événements non-tour local uniquement si contrat absent, aucun mapping frauduleux.

**Tests et preuves.** Contract tests create/update/delete replay, version obsolète, TTL clés et retry, suppression concurrente, régression PASS/RANK Web, cross-user et charge.

**Acceptation / condition de passage.** Protocole versionné et accepté par test de contrat, décisions exactes par agrégat ; API ne promet pas plus que ce qui est supporté.

**Déploiement, repli et rollback.** API additive flag off, migration explicite si extension ; anciennes routes et Web inchangés.

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-047"></a>
### IMP-047 — Outbox persistante et migrations locales

- **Statut :** à faire.
- **Train / horizon :** 0.8 / V1.
- **Dépendances directes :** [IMP-046](02-android-v1.md#imp-046), [IMP-044](02-android-v1.md#imp-044)
- **ECO :** `ECO-D04`.
- **MOB responsables :** `MOB-SYNC-01`, `MOB-SYNC-07`.
- **UX concernées (principales) :** `UX-SYNC-01`, `UX-SYS-05`.
- **Zones impactées :** MOBILE SQLite, application/ports, migrations et tests.

**Travail à réaliser.** Écrire opération et état local atomiquement, owner/device, clientMutationId, payload/schema/version, dépendance parent, clé stable, erreur expurgée/nextRetry. Migration additive et copie de sécurité bornée, dead-letter durable, isolation stricte.

**Tests et preuves.** Fault injection transaction, kill/reboot, migration avec file active, disque plein, mauvais propriétaire, replay local et restauration.

**Acceptation / condition de passage.** Aucune mutation confirmée perdue, file durable et compatible ; outbox non envoyée si owner/session invalide.

**Déploiement, repli et rollback.** Suspendre worker et conserver file ; rollback app seulement si schéma compatible, sinon forward fix/recovery.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-SYNC-01` — Outbox persistante | Crash après écriture ou réponse perdue ne duplique pas ni ne perd le fait. |
| `MOB-SYNC-07` — Migrations et intégrité | Upgrade avec session active et outbox en attente sans corruption. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-048"></a>
### IMP-048 — Envoi borné, dépendances et retries

- **Statut :** à faire.
- **Train / horizon :** 0.8 / V1.
- **Dépendances directes :** [IMP-047](02-android-v1.md#imp-047), [IMP-046](02-android-v1.md#imp-046), [IMP-043](02-android-v1.md#imp-043)
- **ECO :** `ECO-D04`.
- **MOB responsables :** `MOB-SYNC-04`, `MOB-SYNC-06`.
- **UX concernées (principales) :** `UX-SYNC-01`, `UX-SYNC-02`.
- **Zones impactées :** MOBILE transport/worker + API contrat si écart documenté.

**Travail à réaliser.** Créer parent avant occurrence, IDs locaux ↔ serveur persistés, lots bornés, retry exponentiel jitter et Retry-After, récupération après réponse perdue, 401 réauth/403 rejet/429/5xx traités, réseau/annulation, aucun poll agressif. Tests staging avec données de test isolées.

**Tests et preuves.** Test timeout après commit serveur, 429, 401, 403, 5xx, changement owner, coupure, duplicate replay et ordre ; vérifier quotas et CPU.

**Acceptation / condition de passage.** Aucun double tour/visite après retry, erreurs permanentes conservées ; aucun envoi sous autre compte.

**Déploiement, repli et rollback.** Kill switch push ; conserver outbox et journal, déploiement serveur en avance compatible.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-SYNC-04` — Idempotence et ordre | Timeout ambigu, relecture et retry ne créent pas un deuxième tour. |
| `MOB-SYNC-06` — Contrat de reprise | Respect Retry-After ; pas de boucle ni de perte de texte utilisateur. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-049"></a>
### IMP-049 — Lecture incrémentale et cohérence bidirectionnelle

- **Statut :** à faire.
- **Train / horizon :** 0.8 / V1.
- **Dépendances directes :** [IMP-048](02-android-v1.md#imp-048)
- **ECO :** `ECO-D04`.
- **MOB responsables :** `MOB-SYNC-02`.
- **UX concernées (principales) :** `UX-SYNC-01`.
- **Zones impactées :** MOBILE sync/read cache + API cursor/version/tombstone si requis.

**Travail à réaliser.** Pull par compte avec curseur opaque/ETag et pagination/limites ; appliquer snapshots/deltas transactionnellement, maintenir mapping local, distinguer tombstone et indisponibilité, convergence Web/mobile, reprise après cursor invalide sans supprimer brouillon.

**Tests et preuves.** Deux appareils + Web, modification concurrente, pull interrompu/dupliqué, curseur expiré, tombstone, accès retiré, old app/new server.

**Acceptation / condition de passage.** Convergence déterministe sur scénario validé et pulls complets ; aucune résurrection ni fuite.

**Déploiement, repli et rollback.** Kill switch pull, cache daté et écriture locale conservée ; fallback lecture existante si protocole le permet.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-SYNC-02` — Synchronisation bidirectionnelle | Deux appareils convergent sur scénarios validés ; pas de poll intensif. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-050"></a>
### IMP-050 — Conflits, suppressions et centre de synchronisation

- **Statut :** à faire.
- **Train / horizon :** 0.8 / V1.
- **Dépendances directes :** [IMP-049](02-android-v1.md#imp-049)
- **ECO :** `ECO-D04`.
- **MOB responsables :** `MOB-SYNC-03`, `MOB-SYNC-05`.
- **UX concernées (principales) :** `UX-SYNC-01`, `UX-SYNC-02`.
- **Zones impactées :** MOBILE UX-SYNC-01/02 + tests/API selon contrat.

**Travail à réaliser.** État par mutation/objet local/en attente/en cours/confirmé/conflit/rejet, dernière confirmation, différence locale/serveur et stratégie par agrégat ; union de faits distincts si valide, choix utilisateur pour destructif ; jamais LWW universel. Reprise/annulation/correction selon contrat.

**Tests et preuves.** Tests conflit édition/suppression, mêmes/différents tours, tombstone, erreur permanente, relecture après kill, compteur en attente non nul et a11y.

**Acceptation / condition de passage.** Aucun faux tout synchronisé, conflit explicite et résoluble ou draft conservé.

**Déploiement, repli et rollback.** Stop sync sans effacer file ; UI état local ; pas de merge silencieux.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-SYNC-03` — État visible des changements | Pas de 'tout synchronisé' si outbox non vide ou pull incomplet. |
| `MOB-SYNC-05` — Conflits et suppressions | Modification/suppression concurrente affichée et résolue sans résurrection inattendue. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-051"></a>
### IMP-051 — Carnet membre et lectures synchronisées

- **Statut :** à faire.
- **Train / horizon :** 0.8 / V1.
- **Dépendances directes :** [IMP-050](02-android-v1.md#imp-050), [IMP-031](01-pilote.md#imp-031)
- **ECO :** `ECO-D05`.
- **MOB responsables :** `MOB-PASS-02`.
- **UX concernées (principales) :** `UX-PASS-01`.
- **Zones impactées :** MOBILE Passeport/cache + API PassportVisits/occurrences lecture.

**Travail à réaliser.** Liste et détail PASS paginés, statut visite, cache propriétaire daté, fusion de vue local/serveur par IDs et versions, reprise active sans confusion. Montrer historique commun Web/mobile ; aucun import automatique.

**Tests et preuves.** Tests compte avec/sans visites, cache offline, IDs doublons, archive/delete, pagination, A/B, local vs serveur et accès révoqué.

**Acceptation / condition de passage.** Passeport authentifié correspond au Web après sync et anonyme conserve carnet indépendant.

**Déploiement, repli et rollback.** Flag membre ; afficher journal local et cache sûr si backend indisponible.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-PASS-02` — Passeport du compte | Le Web et le mobile montrent la même vérité après synchronisation. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-052"></a>
### IMP-052 — Rattachement anonyme explicite et visite liée

- **Statut :** à faire.
- **Train / horizon :** 0.8 / V1.
- **Dépendances directes :** [IMP-051](02-android-v1.md#imp-051), [IMP-050](02-android-v1.md#imp-050)
- **ECO :** `ECO-D05`.
- **MOB responsables :** `MOB-ID-05`, `MOB-VIS-09`.
- **UX concernées (principales) :** `UX-ID-03`.
- **Zones impactées :** MOBILE preview import, application/DB/outbox ; API PASS mutations idempotentes.

**Travail à réaliser.** Prévisualiser visites locales, compte destination, doublons/ambiguïtés et sélection ; rattacher seulement après confirmation, mapping local/serveur, résultat par visite, timeout et reprise ; pour nouvelle visite membre créer parent/occurrences via protocole, non-tour incompatible conservé local et expliqué.

**Tests et preuves.** Tests import sélection/annuler/différer, doublon existant, retry ambigu, crash, changement compte, Web confirme une fois ; U05/U06.

**Acceptation / condition de passage.** Une visite rattachée une seule fois, aucun envoi de non-tour en tour, refus sans perte ; sync conforme au propriétaire.

**Déploiement, repli et rollback.** Désactiver rattachement/push via flag, conserver données locales et mapping ; pas de suppression silencieuse.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-ID-05` — Rattacher journal anonyme | Refuser import sans perte locale ; reprise après timeout ambigu. |
| `MOB-VIS-09` — Visite liée au compte | Même import retenté sans doublon ; conflit/visite existante proposé à l'utilisateur. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-053"></a>
### IMP-053 — Visites passées et édition des occurrences

- **Statut :** à faire.
- **Train / horizon :** 0.8 / V1.
- **Dépendances directes :** [IMP-052](02-android-v1.md#imp-052), [IMP-037](02-android-v1.md#imp-037)
- **ECO :** `ECO-D05`.
- **MOB responsables :** `MOB-PASS-03`, `MOB-PASS-04`.
- **UX concernées (principales) :** `UX-PASS-02`, `UX-PASS-03`.
- **Zones impactées :** MOBILE PASS edit + API cibles historiques/visites/occurrences.

**Travail à réaliser.** Créer visite passée avec précision date autorisée, sélection cibles historiques et ambiguïté explicite, batch borné, reorder/édition/suppression occurrence, versions et conflit ; ne pas créer parc parent fictif, utiliser règles historique existantes.

**Tests et preuves.** Tests dates partielles, coaster déplacé/lignée, plusieurs tours, batch partiel, correction Web concurrente, ordre et delete ; U03/U11 partiel.

**Acceptation / condition de passage.** Historique corrigeable, deux tours distincts, aucun jour inventé, cohérence Web après sync.

**Déploiement, repli et rollback.** Flag édition historique ; conserver brouillon local, pas de mutation hors contrat.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-PASS-03` — Enregistrement rétrospectif | Ne pas inventer un jour exact ni utiliser une attraction qui n'existait pas sans traitement explicite. |
| `MOB-PASS-04` — Occurrences multiples | Un tour = un événement, pas un vote ; compteur exact après retry. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-054"></a>
### IMP-054 — Notes temporelles, vote global et classement personnel

- **Statut :** à faire.
- **Train / horizon :** 0.8 / V1.
- **Dépendances directes :** [IMP-053](02-android-v1.md#imp-053), [IMP-040](02-android-v1.md#imp-040)
- **ECO :** `ECO-D05`.
- **MOB responsables :** `MOB-PASS-05`, `MOB-PASS-06`, `MOB-WATCH-03`.
- **UX concernées (principales) :** `UX-PASS-04`, `UX-EXP-08`.
- **Zones impactées :** MOBILE UX-PASS-04/EXP-08 + API PASS/RANK existants.

**Travail à réaliser.** Séparer visite/tour privé et préférence globale, exactitude demi-points, confirmation explicite vote, modification/suppression et état sync ; lire classement personnel/méthode/preuve serveur, suggestions jamais auto-vote. Outbox seulement opérations validées.

**Tests et preuves.** Tests notes privées n'affectent pas rang, plusieurs tours une voix globale, demi-points, retry/conflit et suppression, Web régression.

**Acceptation / condition de passage.** Trois objets métier distincts ; aucun vote implicite ni calcul local divergent.

**Déploiement, repli et rollback.** Flag édition/notes, repli lecture serveur ; conserver brouillon et file.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-PASS-05` — Évaluation temporelle | Une note temporelle ne modifie aucun agrégat de classement global. |
| `MOB-PASS-06` — Préférence globale | Confirmation explicite, correction et suppression ; pas de vote automatique. |
| `MOB-WATCH-03` — Classements personnels | Méthodologie identique au Web ; absence de note distincte de note basse. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-055"></a>
### IMP-055 — Statistiques essentielles et cohérence des compteurs

- **Statut :** à faire.
- **Train / horizon :** 0.8 / V1.
- **Dépendances directes :** [IMP-054](02-android-v1.md#imp-054), [IMP-051](02-android-v1.md#imp-051)
- **ECO :** `ECO-D05`.
- **MOB responsables :** `MOB-PASS-07`.
- **UX concernées (principales) :** `UX-PASS-05`.
- **Zones impactées :** MOBILE Passeport/compteurs ; API stats existante.

**Travail à réaliser.** Parcs/visites/éléments distincts/tours/périodes, compteurs locaux provisoires identifiés, chiffres serveur après confirmation, cache daté ; distinction visite enregistrée vs réelle et données inconnues. Tables accessibles.

**Tests et preuves.** Tests stats de plusieurs tours/cibles, suppression/lignée, anonyme/compte, cache provisoire, Web comparatif, lecteur écran.

**Acceptation / condition de passage.** Chiffres exacts et cohérents après sync, pas de double compte ni prétention d'exhaustivité réelle.

**Déploiement, repli et rollback.** Flag statistiques, repli liste et compteurs locaux étiquetés.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-PASS-07` — Statistiques essentielles | Chiffres locaux provisoires identifiés ; cohérence serveur après sync. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

## 0.9 — Préparation, vie privée et finition

**Objectif :** Relier préparation Web et terrain, finaliser obligations V1 et qualifier plusieurs parcs.

**Sortie attendue :** Gate D complète : preuves sync/cross-user, droits utilisateur, préparation ; candidat Android prêt pour recette store, pas encore publié.

| Lot | Sujet | Dépendances directes | MOB |
|---|---|---|---:|
| [IMP-056](#imp-056) | Favoris et à visiter synchronisés | [IMP-050](02-android-v1.md#imp-050), [IMP-051](02-android-v1.md#imp-051) | 3 |
| [IMP-057](#imp-057) | Checklist, envies et programme local | [IMP-056](02-android-v1.md#imp-056), [IMP-028](01-pilote.md#imp-028) | 2 |
| [IMP-058](#imp-058) | Voyages existants et programme du jour en lecture | [IMP-057](02-android-v1.md#imp-057), [IMP-044](02-android-v1.md#imp-044) | 2 |
| [IMP-059](#imp-059) | Signalement d'erreur catalogue minimal | [IMP-037](02-android-v1.md#imp-037), [IMP-043](02-android-v1.md#imp-043) | 1 |
| [IMP-060](#imp-060) | Export, suppression et purge vérifiée | [IMP-052](02-android-v1.md#imp-052), [IMP-044](02-android-v1.md#imp-044), [IMP-053](02-android-v1.md#imp-053) | 2 |
| [IMP-061](#imp-061) | Aide, incidents et compatibilité publique | [IMP-012](01-pilote.md#imp-012), [IMP-013](01-pilote.md#imp-013), [IMP-045](02-android-v1.md#imp-045) | 2 |
| [IMP-062](#imp-062) | Recette 8 langues, accessibilité et conformité UI | [IMP-058](02-android-v1.md#imp-058), [IMP-054](02-android-v1.md#imp-054), [IMP-061](02-android-v1.md#imp-061) | 1 |
| [IMP-063](#imp-063) | Qualification multi-parcs et coûts réels | [IMP-039](02-android-v1.md#imp-039), [IMP-037](02-android-v1.md#imp-037), [IMP-038](02-android-v1.md#imp-038), [IMP-002](01-pilote.md#imp-002) | 1 |
| [IMP-064](#imp-064) | Recette sécurité et gate D | [IMP-060](02-android-v1.md#imp-060), [IMP-062](02-android-v1.md#imp-062), [IMP-063](02-android-v1.md#imp-063), [IMP-056](02-android-v1.md#imp-056), [IMP-058](02-android-v1.md#imp-058), [IMP-055](02-android-v1.md#imp-055) | 1 |

<a id="imp-056"></a>
### IMP-056 — Favoris et à visiter synchronisés

- **Statut :** à faire.
- **Train / horizon :** 0.9 / V1.
- **Dépendances directes :** [IMP-050](02-android-v1.md#imp-050), [IMP-051](02-android-v1.md#imp-051)
- **ECO :** `ECO-D03`.
- **MOB responsables :** `MOB-WATCH-01`, `MOB-WATCH-02`, `MOB-PRE-01`.
- **UX concernées (principales) :** `UX-COL-01`.
- **Zones impactées :** MOBILE collections/preparation + API UserCollections existant.

**Travail à réaliser.** Deux intentions privées distinctes, UI préparation et accès fiche/pack, état local et mutations idempotentes selon protocole, union ou conflits selon règle approuvée. Visite ne supprime pas automatiquement envie.

**Tests et preuves.** Tests ajouter/retirer, retry/offline, Web modification concurrente, compte A/B et liste vide.

**Acceptation / condition de passage.** Favoris et à visiter convergent avec Web sans stockage serveur concurrent ; mode local anonyme clair.

**Déploiement, repli et rollback.** Flag sync collections ; garder local/outbox, rétablir lecture.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-WATCH-01` — Favoris | Action idempotente et convergente avec le Web. |
| `MOB-WATCH-02` — À visiter | Une visite n'efface pas une envie sans choix ou règle explicitement acceptée. |
| `MOB-PRE-01` — Collections de préparation | Changement local visible et statut sync explicite ; états non confondus. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-057"></a>
### IMP-057 — Checklist, envies et programme local

- **Statut :** à faire.
- **Train / horizon :** 0.9 / V1.
- **Dépendances directes :** [IMP-056](02-android-v1.md#imp-056), [IMP-028](01-pilote.md#imp-028)
- **ECO :** `ECO-D03`.
- **MOB responsables :** `MOB-PRE-02`, `MOB-PRE-03`.
- **UX concernées (principales) :** `UX-TRIP-02`.
- **Zones impactées :** MOBILE DB locale, UX-TRIP-02.

**Travail à réaliser.** Checklist personnelle réutilisable, envies par parc/type/ID/priorité, exclusion, correction et états local/sync selon contrat ; distinguer envie, fait, service ; aucune donnée de groupe importée automatiquement.

**Tests et preuves.** Tests offline/kill, réordonner/cocher, cible supprimée, pack absent, compte changé, contraste.

**Acceptation / condition de passage.** Préparation utilisable localement, jamais de tour induit ; pas de second moteur TRIP.

**Déploiement, repli et rollback.** Flag liste avancée ; conserver données locales et journal.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-PRE-02` — Checklist personnelle | Ne pas demander compte ou permissions pour cocher ; pas de promesse médicale. |
| `MOB-PRE-03` — Liste des envies du parc | Un élément supprimé/fermé ne disparaît pas silencieusement ; proposer correction. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-058"></a>
### IMP-058 — Voyages existants et programme du jour en lecture

- **Statut :** à faire.
- **Train / horizon :** 0.9 / V1.
- **Dépendances directes :** [IMP-057](02-android-v1.md#imp-057), [IMP-044](02-android-v1.md#imp-044)
- **ECO :** `ECO-D03`.
- **MOB responsables :** `MOB-PRE-04`, `MOB-VIS-10`.
- **UX concernées (principales) :** `UX-TRIP-01`, `UX-VIS-10`.
- **Zones impactées :** MOBILE TRIP lecture/cache propriétaire + UX-VIS-10.

**Travail à réaliser.** Adapter TripPlans/TripProgram/participants droits, liste jours et programme daté, sélection et pack, À faire (V1) intégré ; prévu ≠ réalisé et cache privé revalidé après révocation. Pas d'édition ni transition TRIP-PASS automatique V1.

**Tests et preuves.** Tests rôle lecture/absence, invitation/révocation, offline cache, changement compte, fuseau jour, élément prévu non compté.

**Acceptation / condition de passage.** Programme créé sur Web consultable sur mobile selon rôle, journée utilisable hors réseau si cache autorisé.

**Déploiement, repli et rollback.** Flag TRIP lecture ; masquer cache après revalidation interdite, préserver journal.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-PRE-04` — Voyages existants en lecture | Un voyage révoqué n'est plus accessible après revalidation ; affichage offline daté, isolé par compte. |
| `MOB-VIS-10` — Vue du programme du jour | Programme n'impose ni ordre ni objectif ; possibilité d'ignorer ou corriger. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-059"></a>
### IMP-059 — Signalement d'erreur catalogue minimal

- **Statut :** à faire.
- **Train / horizon :** 0.9 / V1.
- **Dépendances directes :** [IMP-037](02-android-v1.md#imp-037), [IMP-043](02-android-v1.md#imp-043)
- **ECO :** `ECO-E04`.
- **MOB responsables :** `MOB-DATA-01`.
- **UX concernées (principales) :** `UX-DATA-01`.
- **Zones impactées :** MOBILE formulaire + API/contact/signalement selon contrat ; admin Web existant.

**Travail à réaliser.** Formulaire cible/type/description bornée/source facultative, brouillon optionnel, anti-abus et confirmation serveur ; réutiliser canal existant si adapté, sinon extension additive. Aucun privilège admin ni mutation directe catalogue.

**Tests et preuves.** Tests validation, spam/429, offline/timeout, cible retirée, erreurs et confidentialité, triage côté Web.

**Acceptation / condition de passage.** Signalement transmis seulement après confirmation, éditorial valide via circuit existant ; pas de correction automatique.

**Déploiement, repli et rollback.** Flag envoi, conserver brouillon ; repli contact officiel.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-DATA-01` — Signaler une erreur de catalogue | Le signalement ne modifie pas directement la fiche ; propriétaire et abus contrôlés. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-060"></a>
### IMP-060 — Export, suppression et purge vérifiée

- **Statut :** à faire.
- **Train / horizon :** 0.9 / V1.
- **Dépendances directes :** [IMP-052](02-android-v1.md#imp-052), [IMP-044](02-android-v1.md#imp-044), [IMP-053](02-android-v1.md#imp-053)
- **ECO :** `ECO-D06`, `ECO-D05`.
- **MOB responsables :** `MOB-ID-09`, `MOB-ID-10`.
- **UX concernées (principales) :** `UX-ME-05`.
- **Zones impactées :** API Users/PASS export/suppression si écart + MOBILE UX-ME-05.

**Travail à réaliser.** Procédure et conséquences, authentification forte/revocation, export données personnelles incluant Passeport selon droit et contrat existant (V1 obligation ; UX export carnet dédiée V2), suppression serveur et purge cache/outbox/sessions à confirmation, packs publics séparés, sauvegardes/retention selon ADR. Offline demande non effectuée.

**Tests et preuves.** Tests export propriétaire et expiration, suppression partielle/timeout, outbox, suppression multi-appareils, cross-user, caches/sauvegardes selon policy ; U13.

**Acceptation / condition de passage.** Aucun faux succès, droits et purge prouvés en ligne, journal local avant choix explicite ; gate D dépend du résultat.

**Déploiement, repli et rollback.** Suspendre sync/accès sur demande, conserver preuve minimale autorisée ; rollback via processus légal/technique sans restaurer compte supprimé.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-ID-09` — Suppression de compte | Une suppression échouée n'est pas présentée comme effective ; traitement outbox et sauvegardes prévu. |
| `MOB-ID-10` — Export et droits utilisateur | Export propriétaire, pas de lien public ni secrets. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-061"></a>
### IMP-061 — Aide, incidents et compatibilité publique

- **Statut :** à faire.
- **Train / horizon :** 0.9 / V1.
- **Dépendances directes :** [IMP-012](01-pilote.md#imp-012), [IMP-013](01-pilote.md#imp-013), [IMP-045](02-android-v1.md#imp-045)
- **ECO :** `ECO-B02`, `ECO-D06`, `ECO-A07`.
- **MOB responsables :** `MOB-APP-09`, `MOB-OPS-09`.
- **UX concernées (principales) :** `UX-ME-03`.
- **Zones impactées :** MOBILE support/version/aide + API flags/runbooks.

**Travail à réaliser.** Aide locale, version et changelog mobile, contact/rapport expurgé volontaire, erreurs, store link si réel, maintenance et min/recommended versions ; runbooks kill switch pack/sync/live, dépendance vulnérable, rollback API, crash/ANR et support.

**Tests et preuves.** Tests ancienne app/maintenance, rapport sans secret ni position, offline, feature disabled, simulation incident et reprise.

**Acceptation / condition de passage.** Utilisateur comprend état/solution, support opérationnel et lecture locale compatible ; pas de mise à jour forcée abusive.

**Déploiement, repli et rollback.** Désactiver fonction à distance, rollback serveur compatible ; app store ne garantit pas downgrade.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-APP-09` — Assistance et mises à jour | Aucune coordonnée précise, token ou contenu privé n'est inclus automatiquement dans un rapport. |
| `MOB-OPS-09` — Support et incidents | Simulation d'arrêt live/sync, app ancienne et API indisponible sans perte du journal. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-062"></a>
### IMP-062 — Recette 8 langues, accessibilité et conformité UI

- **Statut :** à faire.
- **Train / horizon :** 0.9 / V1.
- **Dépendances directes :** [IMP-058](02-android-v1.md#imp-058), [IMP-054](02-android-v1.md#imp-054), [IMP-061](02-android-v1.md#imp-061)
- **ECO :** `ECO-A05`, `ECO-A07`, `ECO-D06`.
- **MOB responsables :** `MOB-OPS-06`.
- **UX concernées (principales) :** `UX-ME-02`.
- **Zones impactées :** MOBILE ressources/tests, docs/evidence.

**Travail à réaliser.** Compléter fr/en/de/nl/it/es/pl/pt, pluriels, devises, dates/fuseaux et longues chaînes ; TalkBack, texte 200 %, insets, faible hauteur, paysage, liste alternative, focus/contraste, états local/sync et permission. Préparer traduction de fiche store et métadonnées.

**Tests et preuves.** Lint clés/locales, pseudo-localisation, tests screenshot/semantics selon outillage, appareils réels, U17/U18, recettage erreurs/états.

**Acceptation / condition de passage.** Aucun libellé tronqué essentiel ni clé brute, navigation adaptée, compréhension des états ; 8 langues validées.

**Déploiement, repli et rollback.** Corriger chaînes ciblées ; pas de fallback silencieux pour données essentielles.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-OPS-06` — Internationalisation | Aucun texte brut de clé ni fausse traduction de données ; offline langue choisie. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-063"></a>
### IMP-063 — Qualification multi-parcs et coûts réels

- **Statut :** à faire.
- **Train / horizon :** 0.9 / V1.
- **Dépendances directes :** [IMP-039](02-android-v1.md#imp-039), [IMP-037](02-android-v1.md#imp-037), [IMP-038](02-android-v1.md#imp-038), [IMP-002](01-pilote.md#imp-002)
- **ECO :** `ECO-B04`, `ECO-C06`.
- **MOB responsables :** `MOB-OPS-10`.
- **UX concernées (principales) :** `UX-OFF-01`.
- **Zones impactées :** API readiness/génération, catalogue via circuit autorisé, docs.

**Travail à réaliser.** Auditer second parc contrasté et standalone si capacité PASS supportée ; matrice indépendante langue/droits/coords/entrées/plan/horaires, taille et génération, cache/pagination et budget VPS. Activer packs uniquement qualifiés ; pas d'exposition de hidden.

**Tests et preuves.** Tests deux parcs, parc incomplet online-only, données/pack retirés et invalidation, source et charge ; U10/U15/U19.

**Acceptation / condition de passage.** Au moins parc pilote + parc contrasté qualifiés selon gate V1, standalone consultation sans faux parent, preuves de coût et droits.

**Déploiement, repli et rollback.** Flag lieu par lieu, retrait de pack à reconnexion, ne pas modifier publication catalogue directement.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-OPS-10` — Readiness multi-parcs | Test sur parc pilote puis deuxième parc différent et cas standalone si supporté ; couverture qualifiée uniquement. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-064"></a>
### IMP-064 — Recette sécurité et gate D

- **Statut :** à faire.
- **Train / horizon :** 0.9 / V1.
- **Dépendances directes :** [IMP-060](02-android-v1.md#imp-060), [IMP-062](02-android-v1.md#imp-062), [IMP-063](02-android-v1.md#imp-063), [IMP-056](02-android-v1.md#imp-056), [IMP-058](02-android-v1.md#imp-058), [IMP-055](02-android-v1.md#imp-055)
- **ECO :** `ECO-D01`, `ECO-D02`, `ECO-D03`, `ECO-D04`, `ECO-D05`, `ECO-D06`, `ECO-A05`.
- **MOB responsables :** `MOB-OPS-07`.
- **UX concernées (principales) :** `UX-SYS-04`.
- **Zones impactées :** MOBILE/API sécurité, tests cross-user et runbooks.

**Travail à réaliser.** Threat model final V1, vérification TLS/stockage privé, liens, auth PKCE, secrets, dépendances/SBOM si retenue, migration, suppression, compte switch, replay et droits TRIP/SHARE. Audit de charge sync, comparaison Web/app, scenarios U05–U16 applicables et preuves export/purge. Sign-off gate D.

**Tests et preuves.** Tests intégration A/B, old/new app/API, token replay/révocation, lost response, retry/tombstone, URI hostile, backups, logs, OWASP selon ADR ; tests backend/frontend si touchés.

**Acceptation / condition de passage.** Gate D explicite sans blocker sécurité/intégrité/confidentialité ; toute régression bloque candidate.

**Déploiement, repli et rollback.** Désactiver auth/sync/feature concernée, conserver local safe ; rollback API compatible et incident documenté.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-OPS-07` — Sécurité applicative | Test cross-user, liens malveillants, token révoqué, backups/restauration et données privées. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

## 1.0 — Candidat, bêta et Google Play

**Objectif :** Publier seulement une application autonome conforme et testée.

**Sortie attendue :** Gate V1 : toutes exigences P+V1 acceptées, gates A/B/C/D, règles Google Play revérifiées, tests réels, droits par lieu, rollout et support. Version 1.0.0 publique uniquement après accord owner.

| Lot | Sujet | Dépendances directes | MOB |
|---|---|---|---:|
| [IMP-065](#imp-065) | Dossier Play Store et release candidate signée | [IMP-064](02-android-v1.md#imp-064), [IMP-061](02-android-v1.md#imp-061) | 1 |
| [IMP-066](#imp-066) | Bêta Android, gate V1 et publication progressive | [IMP-065](02-android-v1.md#imp-065), [IMP-034](01-pilote.md#imp-034) | 1 |

<a id="imp-065"></a>
### IMP-065 — Dossier Play Store et release candidate signée

- **Statut :** à faire.
- **Train / horizon :** 1.0 / V1.
- **Dépendances directes :** [IMP-064](02-android-v1.md#imp-064), [IMP-061](02-android-v1.md#imp-061)
- **ECO :** `ECO-A05`, `ECO-A06`, `ECO-D06`.
- **MOB responsables :** `MOB-OPS-08`.
- **UX concernées (principales) :** `UX-ME-04`.
- **Zones impactées :** MOBILE Android manifest/signing/release, docs store et privacy.

**Travail à réaliser.** Revalider règles actuelles Play (type compte, accès production/tests fermés, target SDK, déclarations permissions/data safety, suppression compte, contenu et éventuelles obligations). Dossier store multilingue, captures honnêtes de version, nom/icône validés, politique confidentialité et support, AAB release signée avec clés protégées, versionCode monotone, provenance/SBOM selon politique. Pas de secrets dans repo.

**Tests et preuves.** Tests package/signature/version, build release/reproductibilité, bundle size réelle, permissions manifest et inventaire SDK, politique données, checks CI et URL support/suppression.

**Acceptation / condition de passage.** Candidate signée et dossier cohérent avec faits ; compte développeur/testeurs/clés/accord de publication à fournir si manquants.

**Déploiement, repli et rollback.** Pas d'upload production automatique ; clés owner, distribution interne protégée, correction/rotation.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-OPS-08` — Conformité et stores | Règles et exigences SDK cibles revérifiées à soumission ; aucune approbation présumée. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-066"></a>
### IMP-066 — Bêta Android, gate V1 et publication progressive

- **Statut :** à faire.
- **Train / horizon :** 1.0 / V1.
- **Dépendances directes :** [IMP-065](02-android-v1.md#imp-065), [IMP-034](01-pilote.md#imp-034)
- **ECO :** `ECO-A06`, `ECO-C06`, `ECO-D06`.
- **MOB responsables :** `MOB-OPS-11`.
- **UX concernées (principales) :** `UX-OPS-01`.
- **Zones impactées :** MOBILE release Android, CI/CD et ops/evidence.

**Travail à réaliser.** Distribution fermée selon règles Play en vigueur, recruter testeurs et documenter résultats réels, scénarios P/V1, tests faibles réseaux, accessibilité huit langues, intégrité, CPU/ANR, installation/migration ancienne build, support et store review. GO explicite propriétaire avant soumission puis staged rollout, suivi incident et vérification fiche/store.

**Tests et preuves.** Recette U01–U20 applicables à V1, preuve signée, deux parcs, droits, check suite et revues verts, test restauration et rollback serveur/kill switch ; aucune donnée de test publique.

**Acceptation / condition de passage.** Publication uniquement si GO, approbation store réelle et vérification disponibilité ; si compte/testeurs/licences absents => blocker, pas de promesse de date.

**Déploiement, repli et rollback.** Halt rollout, kill switch et forward hotfix avec versionCode supérieur ; préserver données (impossible de garantir rollback binaire store).

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-OPS-11` — Bêta et publication Android | Gate P/C/D, scénarios, revues, règles Play vérifiées et aucune perte de données bloquante. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.
