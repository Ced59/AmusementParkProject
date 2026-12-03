# IMP-002 — Audit des contrats et candidats au pilote

> 3 décembre 2026 · base master `d3543a4` (charte IMP-001, PR #1414 mergée après CI et revue). **Audit préliminaire substantiel ; qualification finale bloquée par données courantes et droits.** Aucun parc déclaré prêt pour un pack ni pour un routage. Accord propriétaire : auditer impérativement Le Fleury et Bellewaerde, proposer mieux si preuves. [Lot](01-pilote.md#imp-002) · [charte](../../product/mobile-pilot-charter-2026-12-03.md) · [registre](07-suivi.md).
>
> Décision propriétaire du 3 décembre 2026 : **Le Fleury premier pilote ; Bellewaerde second parc contrasté.** Sélection validée ; Bagatelle reste en réserve. La qualification technique (relevé actuel, droits, vérifications terrain) reste ouverte, distincte du choix des parcs. Le propriétaire est sur mobile et ne peut pas exécuter les commandes ; aucune exécution manuelle immédiate n'est demandée. Préparer IMP-003 sur cette base, sans déclarer la gate A franchie.

## 1. Sources, méthode et limites

- Référentiel national lu au commit master : [FR.json](../world-integration/countries/FR.json) et [BE.json](../world-integration/countries/BE.json), README/WORKFLOW. Les quatre lieux sont des fiches Park publiées/Validated au relevé du 22 octobre (pas une preuve de complétude actuelle). Bellewaerde Aquapark a un ID distinct.
- Ancien export utilisateur **le-fleury-20260630-134411-park-graph.json** (admin-park-graph-export, UTC 2026-06-30T13:44:11.5003733Z, 731643 octets, SHA-256 `54d6739cb0e4e61a0288c671df4213d924571b336ca7b00e2b0cd095476cacb3`). Lecture JSON intégrale locale.
- Ancien export utilisateur **bellewaerde-20260715-110522-park-graph.json** (admin-park-graph-export, UTC 2026-07-15T11:05:22.0798829Z, taille déclarée 3358922 octets, 58661 lignes). Raw-byte non disponible ; analyse ciblée exhaustive des champs pertinents des items (lignes 1368–15857) et images (15860–30644) via lecture/recherche structurée, métadonnées 58657–58661. Pas de SHA-256 ni mesure brute de texte par langue inventés. Les anciens exports ne sont pas ajoutés au repo (contiennent aussi des éléments non publics et des références média).
- Pages publiques indexées : [Le Fleury](https://amusement-parks.fun/de/park/4e0155db-9dbf-4755-a32f-0cc8950d61c4/le-fleury), [Bellewaerde](https://amusement-parks.fun/fr/park/c31436aa-3df2-42c1-b983-01d820ba1fa1/bellewaerde), [Bagatelle](https://amusement-parks.fun/en/park/34fe89e3-3d5f-44db-9b98-8106e065929a/parc-bagatelle), [La Récré des 3 Curés](https://amusement-parks.fun/en/park/9cebd5ae-dc2c-4c8c-a6a4-d2a2dda33d1c/la-recre-des-3-cures). Consultées le 3 décembre via index web, versions potentiellement anciennes ; horaires, tarifs et météo indexés non traités comme actuels. Aucun recensement exhaustif mondial ni classement absolu.
- Sources exploitants : [Le Fleury / attractions et plan](https://www.lefleury.com/le-parc/), [préparation](https://www.lefleury.com/prepare-ta-journee/), [Bellewaerde / attractions](https://www.bellewaerde.be/park/fr/le-parc/attractions), [zones](https://www.bellewaerde.be/park/fr/le-parc/zones), [application officielle](https://www.bellewaerde.be/park/fr/plus-d-infos/application-bellewaerde), [conditions d'utilisation](https://www.bellewaerde.be/park/fr/juridique/conditions-d-utilisation).
- API : base publique confirmée par `FRONT/AmusementPark/src/environments/environment.prod.ts` (`/api/`). Les GET detail-summary et map-items des deux candidats ont été tentés via outil de consultation, mais non accessibles à cet outil ; accès réseau direct indisponible (DNS). Cela ne démontre ni panne serveur ni 404. **Aucune réponse HTTP JSON actuelle, aucun temps de réponse prod ni OpenAPI exécuté n'a été obtenu.** `Program.cs` active Swagger seulement en Development ; export effectif prévu en IMP-009, à récupérer dans environnement autorisé dès que possible.
- Aucune édition du catalogue, pas d'appel admin, d'auth, de scraping massif, de téléchargement d'image/tuile/plan ni de mutation. Aucun déplacement ni test GPS réel. Le relevé à exécuter est strictement public et borné. Les droits ne se déduisent pas d'un export ou de la disponibilité en ligne.

### 1.1 Règles des compteurs

Un élément est retenu s'il est visible et que son statut AttractionDetails n'est ni ClosedDefinitively ni Relocated. Ce filtre reproduit une approximation du périmètre terrain courant ; ne pas assimiler absence de statut à ouverture certaine, ni utiliser le compteur comme liste de cibles PASS validées. Un point numériquement valide = paire numérique finie dans plages latitude/longitude, excluant (0,0). Point fonctionnel = entrée/sortie/fast-pass/entrée PMR avec paire valide. Un marqueur ou point fonctionnel compte au plus une fois par élément. Cette mesure ne garantit ni position exacte, ni point accessible, ni itinéraire, ni correspondance exacte avec la projection map-items serveur (à confronter). Zone affectée = ID non vide. Conditions d'accès présentes = tableau non vide, distinct de provenance actuelle et de validation de sécurité.

## 2. Identités et présélection

| Parc | ID stable | Inventaire public indexé | Rôle retenu / alternative |
|---|---|---:|---|
| Le Fleury | `4e0155db-9dbf-4755-a32f-0cc8950d61c4` | 38 lieux : 25 attractions, 5 restaurants, 6 services, 1 boutique, 1 spectacle | Premier pilote terrain compact, diversité suffisante et proximité pratique pour le propriétaire |
| Bellewaerde | `c31436aa-3df2-42c1-b983-01d820ba1fa1` | 76 : 36 attractions, 20 animaux, 14 restaurants, 4 boutiques, 2 services ; 7 zones | Second pilote contrasté, zones et espèces, complexité et séparation Aquapark |
| Parc Bagatelle | `34fe89e3-3d5f-44db-9b98-8106e065929a` | 67 : 37 attractions, 10 restaurants, 10 services, 6 boutiques, 2 animaux, 1 spectacle, 1 transport | Candidat de repli régional si droits ou couverture meilleurs |
| La Récré des 3 Curés | `9cebd5ae-dc2c-4c8c-a6a4-d2a2dda33d1c` | 51 : 35 attractions, 6 restaurants, 5 services, 2 boutiques, 1 hôtel, 1 spectacle, 1 transport ; 6 zones | Bon cas supplémentaire, moins pratique pour recettes répétées |

Les deux alternatives sont une présélection fondée sur richesse des fiches consultées, pas un audit complet des graphes ni une affirmation de supériorité cartographique. Le Fleury annonce Tiny Carrousel 2026 et publie un plan sur son site. Bellewaerde présente sept zones, possède une application officielle : excellent comparateur UX, ne pas dupliquer ses fonctionnalités ni récupérer ses données privées. Les inventaires de notre catalogue sont indépendants du nombre de manèges revendiqué par l'exploitant (catégories et dates diffèrent).

## 3. Mesures sur les exports historiques

| Indicateur | Le Fleury 30/06 | Bellewaerde 15/07 |
|---|---:|---:|
| Enregistrements bruts items | 40 | 95 |
| Exclusions pour visibilité ou statut historique | 2 | 19 |
| Retenus | 38 | 76 |
| Attractions retenues | 25 | 36 |
| Marqueur principal valide, toutes catégories | 26 | 33 |
| Marqueur ou point fonctionnel valide, toutes catégories | 27/38 (71,1 %) | 33/76 (43,4 %) |
| Marqueur principal attractions | 19/25 (76 %) | 24/36 (66,7 %) |
| Marqueur ou fonctionnel attractions | 20/25 (80 %) | 24/36 (66,7 %) |
| Entrées attractions | 19/25 (76 %) | 5/36 (13,9 %) |
| Sorties attractions | 18/25 (72 %) | 4/36 (11,1 %) |
| Entrées fast-pass | 0 | 0 |
| Entrées PMR | 0 | 3 |
| Zones | 0 | 7 |
| Affectation zone des éléments retenus | 0/38 | 73/76 (96,1 %) |
| Attractions avec conditions d'accès non vides | 25/25 | 36/36 |
| Accessibilité PMR booléenne renseignée (oui ou non) | 8/25 | 24/36 |
| Caractère indoor booléen renseigné (oui ou non) | 25/25 | 23/36 |
| Descriptions non vides dans huit langues | 38/38 | Non quantifié (lecture partielle des champs) |

Les anciennes conditions ne prouvent pas le nouveau schéma de provenance. Fleury : 60 conditions historiques, aucune sourceUrl/sourceReference au niveau des conditions dans l'export ; Bellewaerde : recherche ciblée de sourceUrl/verifiedAtUtc imbriqués dans les conditions n'en a pas établi. Revalider sur DTO actuel, garder les règles inconnues ou périmées explicitement inconnues. Le parc et les éléments sont issus d'exports de différentes dates. Les compteurs de 38 et 76 concordent avec les anciennes vues publiques, mais cela ne démontre pas des coordonnées actuelles inchangées.

### 3.1 Le Fleury — lacunes à vérifier sur l'état courant

Attractions sans point valide : Blood Bayou, Le Cocoon (0,0), Les mini-karts électriques, L'antre du Cyclope, Tiny Carrousel. Le Léonardo a un point fonctionnel mais pas de marqueur principal : tester la projection réelle. L'épée d'Odin dispose d'une sortie, pas d'entrée dans l'ancien export. Le Drakkar a une entrée, pas de sortie. L'ancien export contient deux enregistrements masqués (ne pas les faire réapparaître dans le pack) et le Bayou Express visible : attention aux identités et alias, pas de fusion automatique.

Services avec point : Aires de pique-nique, Boxes de rangement (Locker), Premiers secours et défibrillateur (FirstAid), Toilettes et tables à langer (Toilets). Services sans point : Moyens de paiement (information, pas nécessairement un lieu physique), Parking Gratuit. Trois restaurants sans point : Le 4 heures, Le Bar, Le Magnus. Zone de spectacle sans point. Pas de zones structurées dans l'export : ne pas inventer des polygones d'après thèmes éditoriaux. 38/38 descriptions en huit langues non vides, pas preuve de qualité de traduction.

### 3.2 Bellewaerde — lacunes à vérifier sur l'état courant

Douze attractions retenues sans point valide : Ballons dansants, Grenouille, Mini-roue, Papillons, Peter Pan, Psssht Station, Rio Do Cacao, Rio Do Café, Timber Trail, Train Express, Tuff-Tuff, Village sur Pilotis. Catégories sans point : 18/20 animaux, 9/14 restaurants, 4/4 boutiques, 12/36 attractions. Services historiques retenus : Parking du Lion et Parking Mexico, tous deux localisés. Vérifier sanitaires et autres équipements réels avant de promettre le parcours services. Les animaux ne sont pas des tours. Le nom, zone ou enclos peuvent suffire à la liste, jamais à une position inventée. 19 éléments historiques visibles définitivement fermés : ne pas les exporter comme expériences courantes. 73/76 éléments rattachés aux sept zones ; les trois sans zone restent explicitement non affectés.

### 3.3 Poids et droits médias

Le Fleury : 171 métadonnées images, taille déclarée totale 572880058 octets ; 158 publiées associées au parc ou à un élément retenu, 500195777 octets (~500 Mo décimaux), 34 propriétaires ParkItem couverts. Sélection naïve du plus petit fichier publié par propriétaire Park/Item : 31198506 octets (~31,2 Mo), avant tuiles, SQLite et overhead ; ni preuve de droit ni prescription de sélection. Les crédits sont tableaux vides dans cet ancien export (171/171), à qualifier sans présumer l'absence de droits. Projection JSON diagnostique parc + zones + 38 éléments : 269323 octets compact toutes langues, 127457 octets avec descriptions principales FR seulement (format diagnostic, certains champs imbriqués peuvent rester multilingues). Ni pack, ni taille téléchargée mesurée.

Bellewaerde : 192 métadonnées images, 371283883 octets déclarés ; 179 publiées Park/ParkItem, 370322366 octets (~370,3 Mo), 78 propriétaires distincts. Ce total **inclut potentiellement des propriétaires historiques** (pas de filtre par item retenu dans ce comptage), contrairement au sous-total Fleury : ne pas comparer comme un indicateur homogène de poids par élément. Le poids de projection textuelle par langue n'a pas été mesuré. Les vidéos du Fleury sont un atout éditorial (liens visibles sur sa fiche et une fiche attraction, et signalement propriétaire), mais les anciens exports étudiés n'ont pas de tableau videos de premier niveau : nombre, hosting et droits actuels inconnus. Le script mesure le nombre de liens vidéo liés aux éléments via pagination ; aucun téléchargement ni intégration offline.

**Pack essentiel recommandé** : données propres du catalogue et points autorisés, texte court localisé, fond cartographique hors ligne autorisé et attribué ; zéro vidéo ; pas d'originaux de galerie ; médias uniquement après qualification des droits, miniature redimensionnée et budget par média/pack ; plan officiel optionnel si autorisé. Cible BUD-06 50 Mo à éprouver, pas de promesse de taille. Estimation de travail uniquement : 40 miniatures à 100–200 ko représenteraient 4–8 Mo, à vérifier sur encodages réels et licences. Tout contenu non autorisé absent du pack. Éviter la génération à la demande sur VPS.

## 4. Contrats API inspectés (source au commit de base)

Routes relatives à `/api/`, code des contrôleurs et DTO sous `API/AmusementPark.WebAPI/`. Anonymous dans les contrôleurs ne prouve pas disponibilité actuelle. Les routes GET ci-dessous sont autorisées à la lecture publique ; pas d'appel admin ni d'écriture. La pagination valide Page >= 1, Size 1–100, default 20, enveloppe Data/Pagination(TotalItems, TotalPages, CurrentPage, ItemsPerPage) nullable. JSON camelCase attendu par client web, vérifier contrat OpenAPI effectif avant génération Kotlin. Enums ParkItemCategory/Type ont JsonStringEnumConverter ; ne pas casser sur valeur inconnue. Id opaque stable et type explicite. Le filtre closedFilter par défaut est OpenOnly ; valider correspondance statuts réels/visibilité ; pas de mélange historique avec actuel.

| Route GET | DTO / champs disponibles | Usage et manque |
|---|---|---|
| parks/{id}/detail-summary | ParkDetailSummaryDto (Park, MainImage, References, Rating, HasCurrentPricing, HasPublicHistory, Stats) ; Stats TotalItems, ZoneCount, MappableItemsCount, OfficialMapsCount et catégories | Fiche courte, comparaison compteurs, pas un manifeste ni licence |
| parks/{id}/map-items | ParkMapItemsDto : Park, Items, UnlocatedItems, Zones, OfficialMaps | Projection carte efficace, pas de fan-out ; ParkMapItemDto point, type, zone, descriptions, AttractionDetails réduit à constructeur/modèle/statut. Ne contient pas les points fonctionnels ni les restrictions complètes ; ne pas déduire qu'item géolocalisé = entrée. UnlocatedItems conserve accès liste |
| park-items/park/{id}?page=1&size=100&includeHidden=false | PagedResponseDto de ParkItemDto ; filtres closedFilter/search/category/type/zoneId | Id/parkId/zoneId/name/category/type/subtype/coords/descriptions, AttractionDetails, MainImageId ; le DTO déclare AttractionLocations mais la projection publique Mongo ne les récupère pas. Utiliser pages et limites, aucun GET par ligne. Contrôle visibilité serveur |
| park-zones/park/{id} | PagedResponseDto de ParkZoneDto : names localisés, slug, latitude/longitude, sortOrder, descriptions | Zones et filtres, pas de polygone ni graphe |
| park-zones/park/{id}/explorer | ParkExplorerDto | Alternative agrégée à comparer en IMP-009 si nécessaire, pas de double chargement systématique |
| parks/{id}/official-maps/{mapId}/file | GET/HEAD fichier, Range/206 selon code ; métadonnées dans ParkOfficialMapDto (année, format, URL, taille, source, langue, vérification) | Pas de géoréférencement ou licence de redistribution explicitement modélisée dans DTO. Aucun téléchargement dans audit |
| parks/{id}/opening-hours?from=...&to=... | ParkOpeningHoursCalendarDto : WeeklyRules, TimeZoneId, SourceUrl, LastVerifiedAtUtc, UpdatedAtUtc, FirstDate/LastDate, Days | Fenêtre bornée 31 jours ; période non couverte/inconnue distincte de fermé ; aucune heure ancienne réputée actuelle |
| parks/{id}/pricing | ParkPricingDto : CurrencyCode, SourceUrl, PurchaseUrl, LastVerifiedAtUtc, AdmissionOffers, AnnualPasses, ParkingOffers, etc. | Présence de tarifs, fraîcheur et devise, pas de réservation, pas de prix déduit |
| images/parks/{id}/park-items | PagedResponseDto de ParkItemImageDto (Image, Item) | Compter par page size=1, total liens d'images d'éléments (pas total galerie du parc). Éviter toutes galeries dans pack |
| videos/parks/{id}/park-items | PagedResponseDto de ParkItemVideoDto (Video, Item), filtres hosting/type/tag/creator | Nombre de liens via pagination, vidéos online selon droits ; hors P |
| public/capabilities | PublicFeatureCapabilityDto[] | Flags existants ; compatibilité client, readiness packs et min version à définir en IMP-003/012 |

AttractionLocationsDto : Entrance, Exit, FastPassEntrance, ReducedMobilityEntrance (points nullables). AttractionDetailsDto : Status, IsIndoor, IsAccessibleForReducedMobility et autres booléens nullables, AccessConditions. AttractionAccessConditionDto : Type/TypeKey, Value/Unit, accompaniment, ProvenanceSchemaVersion=1 exigé en écriture, SourceKind, SourceUrl, SourceReference, CollectedAtUtc, VerifiedAtUtc, SourceConfidence, Scope, EffectiveFrom/To. Ces champs facilitent l'affichage des restrictions datées ; valider provenance, contexte et nullables, pas de verdict sécurité. LocalizedTextDto = LanguageCode + Value ; HTML potentiellement présent, traiter comme texte nettoyé ou rendu natif sûr, pas WebView centrale ni script.

### 4.1 Écart confirmé sur les points fonctionnels

La revue Codex de la PR #1415 a identifié un écart entre DTO et résultat réel de la projection. Vérification du code au commit `d3543a4` : [ParkItemRepository.GetPublicPageByParkIdAsync](https://github.com/Ced59/AmusementParkProject/blob/d3543a47b727d16c543b62f7d0ad5f388da933de/API/AmusementPark.Infrastructure/Persistence/Mongo/Repositories/ParkItemRepository.cs) ne sélectionne pas `AttractionLocations` ; [EntityMongoMappers.ToDomain](https://github.com/Ced59/AmusementParkProject/blob/d3543a47b727d16c543b62f7d0ad5f388da933de/API/AmusementPark.Infrastructure/Persistence/Mongo/Mappers/EntityMongoMappers.cs) conserve null. `map-items` ne les expose pas non plus. Le collecteur v2 publie donc `functionalPointCoverage.state=unavailable`, `markerOrFunctional=null` et les quatre compteurs d'entrées/sorties à null. `withoutMainMarker` désigne uniquement l'absence de marqueur principal valide, pas une absence de tout point. Les mesures historiques sur les exports complets restent inchangées. Prévoir en IMP-003/009/014 une projection bornée pour les packs, avec tests de mapping et compatibilité, ou un export autorisé ; pas de fan-out par attraction ni de régression de la projection Web. Aucun changement de code API dans cette PR.

### 4.2 Cibles de visite

`PassportRideTargetsController` expose validation authentifiée POST `me/passport/ride-targets:validate` (ParkId et ParkItemIds) ; `PassportVisitRideTargetsController` expose POST `me/passport/visits/{visitId}/ride-targets:evaluate`. Contrôles d'autorisation activé/non bloqué ; jamais appeler en anonyme ni contourner. `VisitTargetResolver` résout les IDs via IVisitTargetReadRepository. Ce contrôle statique n'est pas preuve d'éligibilité des 25/36 attractions. Pour P : occurrence locale par cible explicite et type, spectacles/animaux/services non assimilés à tour, historique et standalone séparés. En V1 vérifier contrats et règles exactes sur jeux de test, extension uniquement si nécessaire, pas de création de faux parc. Pas de test authentifié ni de mutation dans IMP-002.

## 5. Droits, carte et sources

| Ressource | État | Condition |
|---|---|---|
| Plan officiel Le Fleury | Offre de téléchargement sur site officiel, droit de redistribution par app **non établi** | Obtenir autorisation explicite du détenteur, ou documenter licence existante, millésime et mode offline/transformations ; lien officiel si permis |
| Plan/photos/textes/vidéos Bellewaerde | [Conditions d'utilisation](https://www.bellewaerde.be/park/fr/juridique/conditions-d-utilisation) limitent copie des contenus au cadre personnel/non commercial et soumettent les autres usages à autorisation | Ne pas inclure les ressources officielles dans pack distribué sans droits séparés établis ; marque/logos et intégration de lien selon conditions ; ne pas confondre fiche factuelle originale et reproduction |
| Images historiques du catalogue | Métadonnées publiques et anciennes photos, droits offline non établis par présence | Inventaire licence, auteur, source, territoire, transformations, attribution et retrait. Ressources propres ou explicitement autorisées en premier |
| Vidéos | Atout ultérieur, droits/hosting non vérifiés | Liens/lecteur selon conditions de la plateforme, pas de fichiers dans pack P |
| OSM données | [ODbL et attribution](https://www.openstreetmap.org/copyright) | Données ouvertes sous obligations : attribution, traitement des bases dérivées/collectives à qualifier ; séparer couche OSM et catalogue propre selon ADR |
| Serveurs de tuiles publics OSM | [Raster](https://operations.osmfoundation.org/policies/tiles/) et [vectoriel](https://operations.osmfoundation.org/policies/vector/) : politiques distinctes ; téléchargement de masse/offline non autorisé sur ces services | Ne pas précharger les tuiles publiques. Étudier extrait géographique borné de données OSM d'une source autorisée, pré-génération locale de petits fonds vectoriels, ou fournisseur explicitement compatible offline ; pas de service payant implicite |
| Chemins / zones / routage | Aucun graphe validé, point ≠ entrée ≠ chemin | Carte 2D et liste P, distance à vol d'oiseau, aucun itinéraire avant qualification E08. Pas de traçage depuis plan propriétaire sans droit |

Les conditions de Bellewaerde constituent un risque identifié, pas une analyse juridique exhaustive ni une conclusion d'absence de toute licence déjà détenue. Demander au propriétaire de consigner les autorisations existantes sans exposer de documents privés inutilement. L'absence de licence pour un plan ou une image n'empêche pas forcément un pilote utilisant données propres et fonds autorisés ; l'absence de toute source cartographique offline autorisée bloque la gate P carto.

## 6. Comparaison et conditions de sélection

| Critère | Le Fleury | Bellewaerde | Bagatelle / Récré |
|---|---|---|---|
| Recettes répétées | Très favorable (proposition propriétaire) | Favorable, second parc | À organiser |
| Richesse historique du catalogue | 38, catégories utiles terrain | 76, diversité et zones | 67 / 51 indexés |
| Géolocalisation historique | Meilleure couverture, entrées/sorties | 33/76, nombreuses lacunes | Non mesurée |
| Services pratiques | Toilettes, premiers secours et casiers localisés dans ancien export | Seulement parkings dans ancien export | À vérifier |
| Zones | Aucune structurée en juin ; bon cas fallback | Sept ; bon test multi-zones | À vérifier |
| Droits plan/media/fond | Non établis | Restrictions officielles et droits non établis | Non établis |
| API actuelle / taille pack | Non mesurées | Non mesurées | Non mesurées |
| Readiness finale | Sélectionné premier pilote ; qualification ouverte | Sélectionné second pilote ; qualification ouverte | Réserve, **NON QUALIFIÉ** |

Le Fleury offre le meilleur compromis observé pour les premières itérations. Bellewaerde permet de tester le comportement en données incomplètes et le multi-zones, pas un prétexte pour prétendre tout localisé. Bagatelle est une alternative régionale intéressante si la couverture actuelle et les droits s'avèrent meilleurs ; La Récré offre une diversité supplémentaire. Aucun meilleur choix démontré à ce stade. Priorité P : compléter ou vérifier les attractions et services **utiles** au scénario, sans bloquer la liste pour des éléments non physiques ; arrêter les seuils de couverture et la source cartographique en Gate A. Tout enrichissement du catalogue doit passer par PARK_DATA_EDITOR et le workflow officiel (réservation/validation et preuve Apply, pas de mutation par script ; ne pas changer visibilité ni publier).

## 7. Relevé courant reproductible

Script [tools/codex/mobile-pilot-audit.mjs](../../../tools/codex/mobile-pilot-audit.mjs) : Node >=18, aucun package, GET anonymes uniquement sur la base de production confirmée ; deux parcs par défaut, deux alternatives sur option ; sériel, délai minimal 1200 ms entre départs, timeout 25 s, au plus 60 requêtes et 3 pages de 100 par endpoint paginé, corps limité à 8 MiB, aucune relance automatique, arrêt sur 429/5xx/401/403/timeout/redirection ou forme non JSON. Retour 404 enregistré comme manque, pas de zéro inventé. Pas de téléchargement binaire ni accès au client PARK_DATA_EDITOR. Le fichier summary.json inclut UTC, URLs, statuts, taille décompressée, SHA-256 des corps, erreurs, complétude, listes sans marqueur principal, géolocalisation principale et provenance, taille projection par locale, compteurs médias et flags. Les tailles ne sont pas des poids réseau ni pack réel. `--save-raw` optionnel sauvegarde les JSON publics dans un dossier local neuf ; ne partager que données autorisées, préférer summary.json. Pas d'envoi automatique. `state=measured` et `complete` concernent uniquement la collecte publique liste/carte/zones ; la couverture des points fonctionnels est explicitement indisponible, et les droits et la qualification pilote restent ouverts. Une page partielle, un endpoint absent ou une incohérence nécessite revue manuelle ; aucune couverture complète n'est déduite d'un échantillon. Ne pas relancer en boucle ; respecter Retry-After et limiter la campagne à une lecture lorsque serveur stable.

```powershell
node tools/codex/mobile-pilot-audit.mjs --self-test
node tools/codex/mobile-pilot-audit.mjs --alternatives --out imp002-audit-20261203
```

Sans `--alternatives`, seuls Le Fleury et Bellewaerde sont interrogés. Le propriétaire pourra lancer depuis son PC avec Node s'il le souhaite ; privilégier un environnement de collecte autorisé sans intervention mobile. Le script ne requiert aucun secret ni jeton. Les 21 assertions métier ont été exécutées sur fixtures dans un moteur JS avec stubs de Buffer/gzip (logique pure, pas de Node/HTTP ni mesure compression réelle) et syntaxe du corps parsée ; `--self-test` Node complet et audit réel restent à exécuter. Ne pas déclarer la CI comme preuve de recette de production. Export OpenAPI effectif en environnement Development/staging autorisé reste un prérequis, jamais activer Swagger prod juste pour l'audit.

## 8. Plan de clôture IMP-002

1. Obtenir summary.json courant et, si nécessaire, exports officiels en lecture depuis le circuit autorisé ; mesurer concordance detail-summary/map-items/list/zone et qualifier erreurs, photos/vidéos et dates. Ne pas utiliser anciens chiffres comme verdict actuel.
2. Contrôler terrain les points essentiels, entrées/sorties, services et zones ; toute correction via PARK_DATA_EDITOR, séparée et approuvée. Vérifier date d'ouverture et accès pour recette future.
3. Inventorier droits des fonds, plans, photos et textes réellement sélectionnés, consigner source et licence/autorisation, choisir solution cartographique avec coûts réels et attribution. Préparer manifest et projection limitée pour spike.
4. Sélection Le Fleury + Bellewaerde déjà validée le 3 décembre 2026 (DEC-006). Consigner preuves de qualification et droits, confirmer responsabilités techniques de la charte, renseigner risques R-01/R-02/R-06/R-07. Aucun nouveau choix à demander sans motif factuel. Aucune gate GO ni exigence MOB soldée à ce stade.

**Statut :** IMP-002 avancé mais bloqué pour clôture/qualification finale (API actuelle et droits). Le lot de cadrage peut être mergé après CI/revue ; ne pas avancer le chemin critique en prétendant qualification réussie. Le choix des parcs est arrêté. Les ADR IMP-003 peuvent être préparés sur hypothèses explicites ; ne pas engager le spike avec un fond ou des données non qualifiés. Les dépendances de qualification restent à satisfaire avant leur usage et la gate A. Aucune donnée prod ni code métier modifié. Incrément Web 6.0.48 selon règle AGENTS actuelle ; IMP-004 devra séparer cycles.
