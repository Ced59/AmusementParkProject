# IMP-003 — ADR techniques complémentaires du mobile

> 3 décembre 2026 · base `master` [dfed01a](https://github.com/Ced59/AmusementParkProject/tree/dfed01acf4154f3838c4e34419299a62e1f74b6c) · train 0.0 · ECO-A03/A04/A05/A07.
>
> **Statut : propositions pour le spike, pas de choix de SDK/version définitivement validé.** Le framework KMP/CMP est accepté ; Le Fleury et Bellewaerde sont sélectionnés (DEC-006, PR #1415 mergée). IMP-002 a livré l'audit et la sélection, mais les données courantes et droits nécessaires restent à qualifier. Les ADR peuvent être rédigés sans prétendre les connaître ; aucune activation de capacité, publication, dépense ou gate A.
>
> Références : [ADR framework](mobile-framework-decision-2026-12-03.md), [audit Web/API](mobile-existing-capabilities-audit-2026-12-03.md), [MOB](../product/mobile-functional-scope-2026-12-03.md), [UX](../roadmaps/mobile-ux-ui-design-2026-12-03.md), [charte/budgets](../product/mobile-pilot-charter-2026-12-03.md), [audit parcs](../roadmaps/mobile-implementation/09-audit-parcs-pilotes-2026-12-03.md), [IMP-003](../roadmaps/mobile-implementation/01-pilote.md#imp-003), [gates et risques](../roadmaps/mobile-implementation/08-journal-gates-risques.md). Ces référentiels gardent leur autorité sur les horizons et critères d'acceptation.

## 1. Synthèse des décisions proposées

| ADR | Cible à éprouver | Alternative de sortie | Lot de preuve |
|---|---|---|---|
| MOB-ADR-01 | KMP/CMP, Kotlin coroutines/Flow, kotlinx.serialization, Ktor Client (OkHttp Android, Darwin iOS), DI manuelle | Engines Ktor différents ; client Ktor typé écrit à la main si génération incompatible | IMP-005/007/009 |
| MOB-ADR-02 | MapLibre Native, MapLibre Compose si maturité/compatibilité prouvées ; petits fonds locaux OSM autorisés, POI catalogue séparés | Hôtes natifs MapLibre derrière port commun ; liste et lecteur plan autorisé si indisponibilité | IMP-006/007/023 |
| MOB-ADR-03 | Room KMP + BundledSQLiteDriver, bases séparées ; pack déclaratif immuable signé, stockage MinIO et installateur atomique | SQLDelight ou SQLite KMP direct derrière repositories ; format de pack indépendant | IMP-006/007/014–021 |
| MOB-ADR-04 | Flux d'autorisation natif code+PKCE S256 dans navigateur système, réutilisation identité .NET, sessions appareil et stockage sécurisé | Bibliothèque/serveur OAuth/OIDC maintenu compatible .NET, réexaminer avant V1 ; aucun bricolage de cookies Web | IMP-005/007 puis IMP-041–045 (selon fiches) |
| MOB-ADR-05 | Confidentialité par défaut, permission GPS à l'usage, compatibilité additive, outbox versionnée par owner ; threat model et gates | Couper la capacité concernée, lecture locale sûre ; aucune dégradation de sécurité ou intégrité | IMP-007/012/064/066/101 |

Tous les choix secondaires sont **proposés**. Versions Kotlin/CMP/Gradle/JDK/AGP/Xcode/KSP, minimum OS, compile/target SDK et ABI ne sont pas figées ici. Vérifier matrice de compatibilité et licences du graphe exact, construire sur Android + iOS, verrouiller versions et checksums dans IMP-005 ; décision définitive IMP-007. Pas de dépendance payante obligatoire, d'analytics publicitaire, de LLM, de nouvelle instance ni d'abonnement implicite. Ne pas assimiler licence open source à fonds de carte, trafic, stockage ou CI gratuits.

## 2. MOB-ADR-01 — Architecture, réseau et contrat

### Contexte et alternatives

| Option | Avantage pour APF | Risque / arbitrage |
|---|---|---|
| Ktor Client + kotlinx.serialization | API KMP commune, moteurs OS, tests MockEngine, cancellation coroutines | Compatibilité versions/engines à prouver, gérer DTO/erreurs et retries explicitement |
| OpenAPI Generator Kotlin multiplatform | Répétabilité, détection de contrats, moins de saisie DTO | Documentation du template annonce Ktor 1.6.7 et serialization 1.2.1 ; ne pas accepter ces dépendances anciennes par défaut. Compiler génération exacte avant décision |
| Client Ktor typé + modèles générés ou écrits avec tests contractuels | Évite dépendance au runtime généré et fan-out, maîtrise auth/erreurs | Maintenance manuelle et dérive possible ; OpenAPI et tests obligatoires |
| Retrofit / URLSession indépendants | Bonne intégration d'une plateforme | Deux clients et deux mappings, dédoublement ; seulement adaptateurs si nécessité démontrée |
| Koin / injection manuelle | Koin utile si graphe grand ; manuelle explicite, sans runtime supplémentaire | Koin à introduire uniquement si la complexité mesurée le justifie, pas de service locator global |

**Proposition :** Ktor Client commun, moteurs OkHttp/Darwin injectés, coroutines structurées et StateFlow pour états immuables de présentation, kotlinx.serialization, DI manuelle dans composition root de chaque hôte. Material 3 adapté aux tokens V6, navigation CMP à choisir au spike, pas d'injection de SDK plateforme dans le domaine. Ne jamais copier les entités Mongo ni les règles RANK/FIT/PASS dans Kotlin.

```text
MOBILE/
  androidApp/             composition root, activité, permissions, SDK natifs
  iosApp/                 hôte Xcode, composition root, cycle de vie
  shared/src/commonMain/
    domain/               modèles et invariants locaux, ports purs
    application/          use cases, orchestration, policies, ports
    infrastructure/       Ktor, DTO, Room, pack reader, repositories
    presentation/         Compose, état, actions, navigation
  shared/src/commonTest/
  shared/src/androidMain/ adapters OS : engine, fichiers, GPS, stockage clés, carte
  shared/src/iosMain/     adapters OS équivalents
```

Dépendances vers le domaine ; interfaces de fichiers, horloge, réseau, stockage, géolocalisation et carte testables. Pas de ViewModel qui appelle directement API/SQL ; jamais de blocage UI pour le réseau ou la décompression. Use cases d'action terrain indépendants de la session réseau. Sur Android/iOS, adapter lifecycle et annulation de scopes ; tests fakes des ports.

### Contrat HTTP réel et écarts

Inspection statique au commit de base ; Swagger actif uniquement en Development, aucun export OpenAPI courant ni interrogation API réussie dans IMP-002. L'export sera produit dans environnement autorisé (IMP-009), normalisé, versionné avec provenance commit, et contrôlé en CI. Ne pas activer Swagger prod. Génération en CI isolée, outil/version/config verrouillés, diff contrôlé (pas de réécriture manuelle des fichiers générés). Si client généré n'est pas compatible KMP moderne, conserver contrats/modèles reproductibles et client Ktor étroit avec tests de conformité. Un build Android seul ne suffit pas.

| Contrat existant | Utilisation | Adaptation proposée |
|---|---|---|
| GET parks/{id}/detail-summary | Fiche et compteurs | Lire DTO public, locale et absence explicite |
| GET parks/{id}/map-items | Carte et liste alternative | Projette points principaux et zones ; pas entrées/sorties/restrictions complètes |
| GET park-items/park/{id} | Liste paginée, détails | Projection publique Mongo omet AttractionLocations malgré DTO ; ne pas interpréter null comme absence réelle |
| GET park-zones/park/{id} | Zones | ID stable, tri et langue ; pas de polygone présumé |
| GET parks/{id}/official-maps/{mapId}/file | Fichier autorisé online | Range/ETag selon réponse réelle ; métadonnées ne sont pas licence |
| GET parks/{id}/opening-hours, pricing | Pratique V1 | Source, date, fuseau, devise, inconnu distinct de fermé/gratuit |
| GET public/capabilities | Flags | Renvoie tableau PublicFeatureCapabilityDto, no-store ; conserver cette forme Web, nouveau contrat additif mobile si nécessaire |
| POST me/passport/ride-targets:validate | Cibles compte | Authentifié ; pas de contournement P, les cibles locales non-tour restent locales |
| POST/PATCH/DELETE me/passport/visits et occurrences | V1 sync | Idempotency-Key et ExpectedVersion selon opération réelle, audit complet IMP-046 ; pas de sync universelle présumée |

La génération de pack **serveur** privilégiera une projection bornée interne Application/Infrastructure et une seule lecture cohérente par parc/révision, avec AttractionLocations et droits explicites, sans élargir inutilement les listes Web ni multiplier GET par attraction. Vérifier filter visibilité/fermetures, tests Mongo/DTO, écart liste/carte/détail ; si besoin d'API nouvelle, additive et feature flag. Le collecteur IMP-002 reste lecture publique avec couverture fonctionnelle indisponible. Qualification actuelle attendue via export autorisé ou collecte bornée ; pas d'obligation de lancer commande depuis mobile.

### Contrat client, compatibilité et transport

- ID opaques, types explicites, nullable != absent != inconnu. Enums inconnus conservés en valeur de repli sans action destructrice ; dates partielles conservées, DateOnly/fuseau parc distincts de UTC. Ne pas fabriquer date, zone, prix ou position. Séparer DTO réseau, modèle domaine et entités Room.
- `ignoreUnknownKeys` seulement pour l'évolution additive, validation stricte des champs critiques, limites taille/nombre et erreurs de parsing visibles. Pas de trust automatique d'une URL arbitraire issue du catalogue. HTML éventuel nettoyé/rendu texte/formatage natif sûr, aucun script, pas de WebView principale.
- Client unique par session réseau/configuration, base HTTPS fixe et allowlist de ressources ; TLS OS normal sans trust-all, pas de pinning improvisé ; pas de token dans URL, logs, analytics ou redirection externe. Client public sans bearer, client privé scoped ; CDN/MinIO téléchargement séparé et sans auth de compte si public.
- Timeout connect/request/socket bornés (propositions API 10/25/15 s à mesurer ; packs streaming distincts), cancellation si écran quitté, backoff exponentiel jitter borné, Retry-After respecté, 429/5xx réseau et état hors ligne distingués. Réessayer GET sûr seulement ; aucune répétition automatique de mutation sans idempotence contractuelle vérifiée. 401 rafraîchissement single-flight après V1, pas de boucle ; 403 accès retiré, 404 cible absente, 409 conflit, 429 attendre ; mapper ProblemDetails et erreur inconnue sans exposer de détail serveur.
- Pagination 1–100 selon contrat actuel ; recherche debounce et cancellation, projection par parcours, pas de requête par ligne. ETag/If-None-Match quand effectivement supportés ; cache borné et date de fraîcheur. Pas de bootstrap monolithique.
- Compatibilité : serveur additif en premier, ancien client doit ignorer ajout compatible ; changements destructifs nécessitent version de contrat et coexistence/plan de dépréciation approuvé. Bootstrap mobile proposé avec versions min/recommandée par plateforme, contractMajor et packSchemas supportés, maintenance et flags par capacité/parc, temps serveur. Contrat réel IMP-012 ; pas de modification de la réponse tableau actuelle. En cas d'absence/incohérence de config, fonctions réseau nouvelles OFF, journal/pack compatible accessible ; pas de boucle de mise à jour ni minimum distant effaçant données.
- Tests : fixtures des DTO réels et synthétiques (Unicode huit langues, enums futurs, null, identités, dates/fuseaux, ProblemDetails et HTTP), compile Android/iOS, génération reproductible deux fois, diff breaking et tests Angular/.NET. MockEngine et tests engine physiques avec erreur/cancellation. Preuve IMP-005/009 ; pas de version SDK inventée.

## 3. MOB-ADR-02 — Cartographie native et fonds hors connexion

### Choix

| Option | Avantages | Limites et coût de sortie |
|---|---|---|
| MapLibre Native via MapLibre Compose | Rendu natif Android/iOS, style commun, API Kotlin déclarative | Documentation annonce Android/iOS Beta et API évolutive avant 1.0 ; contraintes SDK/ABI à tester ; wrapper substituable |
| MapLibre Native via hôte Android View / iOS UIKit | Contrôle du cycle de vie et fonctions SDK, moins de dépendance au wrapper | Deux adaptateurs natifs, coût d'intégration et accessibilité ; même données et style |
| SDK cartographique commercial | Services carto et offline intégrés selon contrat | Tarification/droits/quota/verrouillage ; non retenu sans accord |
| Leaflet WebView | Réutilisation partielle du site | Hors cible native, lifecycle/offline/performance à risque ; pas de repli de la carte principale |
| Liste + lecteur de plan autorisé | Robuste, accessible, faible coût | Complément indispensable, ne remplace pas la gate cartographique |

**Proposition :** MapLibre Native ; essayer MapLibre Compose derrière composant interne `ParkMapSurface`, port `ParkMapController` et état `MapScene`. Aucune classe SDK dans modèle métier/DB. La documentation actuelle du wrapper indique des contraintes Android (min API 24, compileSdk élevé, runtimes OpenGL/Vulkan et ABI) et iOS (min 15.5, Metal, cibles arm64) ; ce sont contraintes de la version documentée, pas nos minimums. Choisir une release stable/compatible et tester GPU, taille et iOS avant adoption. Android OpenGL/Vulkan : comparer le runtime unique retenu ; ne pas embarquer deux runtimes sans preuve. Si wrapper incompatible, intégrer SDK natifs avec mêmes ports. Pas de dépendance commerciale automatique.

### Fonds et couches

- Carte terrain P : emprise bornée du parc + marge parking/accès à qualifier, zoom limité selon qualité/taille ; fond OSM dérivé d'extrait légalement disponible, attribution visible hors ligne, couches catalogue APF et OSM identifiées séparément. Éviter la reconstitution de chemins à partir d'une carte propriétaire ou de points. Vérifier ODbL (attribution, base dérivée/collective, mise à disposition le cas échéant), droits de sprites/polices/style, autorisation transformations/cache. Une couche distincte techniquement ne prouve pas une qualification juridique.
- **Premier candidat au spike :** petite scène locale avec style et GeoJSON simplifié autorisé (routes/zones/espaces/POI), coordonnées WGS84 GeoJSON longitude/latitude, limites de géométrie/nombre de sommets, sprites et glyphes locaux ou style sans ressource externe. Le moteur supporte les sources GeoJSON, mais résolution des chemins locaux/style/sprites sur chaque OS reste à prouver. Fixture synthétique tant que droit réel absent. Ne pas publier des données de démonstration comme parc réel.
- Si taille/complexité ou style exige des tuiles : comparer source vectorielle préconstruite (p. ex. MBTiles/PMTiles ou région SDK offline). Support local, index, protocole et import **non présumés** équivalents entre Android et iOS ; choisir après spike. Une base interne du SDK n'est pas format d'échange portable. Pas de mini serveur HTTP embarqué permanent sans ADR et preuve de nécessité. Pas de bulk/prefetch sur serveurs publics OSM, raster ou vectoriels. Source autorisée avec droit offline explicite ; préconstruction contrôlée hors requête VPS. Carte monde future distincte (V1, viewport/cache/quotas), pas de téléchargement monde.
- Points principaux, entrées/sorties/PMR et services issus de données qualifiées ; un point valide numériquement n'est pas preuve terrain. Le Fleury d'abord, Bellewaerde ensuite ; zones absentes du Fleury historique, zones riches Bellewaerde : pas d'invention de polygones. Les éléments sans marqueur restent listés. L'utilisateur peut changer parc manuellement.
- Plan officiel PDF/image avec millésime et source dans lecteur distinct ; offline/transformations seulement si autorisés, pas de GPS sur plan non géoréférencé. Liens officiels en repli ; plans et vidéos exclus du pack essentiel par défaut tant que droits non établis. Vidéo en ligne ultérieure selon hosting/licence.
- GPS Android LocationManager ou API plateforme qualifiée (ne pas imposer GMS si non nécessaire), iOS CoreLocation ; demande contextuelle au centrage, gérer approximatif/précis/refus/révocation. Arrêt des updates hors carte visible/foreground ; précision et date du fix, pas d'envoi coordonnée, pas de trajectoire. Distance à vol d'oiseau nommée ; aucune navigation piétonne avant E08. Liste et journal indépendants du SDK.

### Preuve spike et choix de repli

IMP-006 : fixture puis données autorisées, mode avion sans cache online préalable, marqueurs/filtre/zoom/rotation, destruction/recréation hôte, GPS refusé/approximatif, liste TalkBack, ressource manquante, taille réelle de l'artefact, mémoire/frame times, démarrage, batterie ; compiler iOS et documenter limites de test physique. Prouver **aucun accès réseau requis** pour style, tuiles, glyphes, sprites et POI offline. Contrôler que le SDK ne relance pas téléchargement ni télémétrie non consentie. Droits par parc et révision, plan de retrait. Repli liste si carte indisponible ; gate A/P reste bloquée si carte offline non démontrée/licenciée. Décision finale SDK/format à IMP-007 ; adaptateur remplaçable sans toucher journal.

## 4. MOB-ADR-03 — SQLite, format de pack et installation atomique

### Persistance

| Option | Avantage | Limite |
|---|---|---|
| Room KMP + BundledSQLiteDriver | DAOs typés, migrations et observation, même moteur SQLite embarqué Android/iOS | KSP/versions à qualifier, taille binaire et API KMP différentes d'Android historique |
| SQLDelight | SQL explicite, typage généré KMP, contrôle des requêtes | Outillage/migrations à comparer, autre générateur |
| SQLite KMP direct | Peu d'abstractions, contrôle précis | Mapping/migrations/transactions à maintenir ; repli si besoins très limités |

Proposition Room KMP (ligne stable supportée à sélectionner, pas de prerelease imposée), driver embarqué pour comportement commun. DAOs dans infrastructure, transactions pour occurrence/compteur/outbox, indices sur owner/visitId/time/target type/id, pack sur park/item/category/zone. Tests migrations versionnées et schéma exporté ; aucune destructive migration du journal. Chiffrement DB additionnel (SQLCipher ou équivalent) seulement après threat model/mesure et compatibilité KMP ; Room/SQLite seuls **ne chiffrent pas**. Stockage app privé et protection OS au minimum, tokens jamais en DB. Si le risque du cache privé nécessite chiffrement par compte, gate D bloquée avant preuve ; ne pas prétendre protection contre OS/root compromis. Pas d'auto backup opaque de données privées ou clés.

```text
app-private/
  catalog/registry.db              révisions actives, téléchargements, droits
  catalog/<park>/<revision>/       contenu public immuable validé
    catalog.db                     SQLite local généré par import
    map/                           ressources autorisées, aucune donnée privée
  staging/<downloadId>/            chunks temporaires, vérification, reprise
  journal/anonymous.db             journal local, séparé du cache public
  accounts/<opaque-local-owner>/   DB privée + outbox par compte (V1)
  secure storage OS                clés et tokens, jamais dans le pack/JSON
```

Ce schéma est logique, pas format de fichier déjà créé. Le pack de transport est indépendant du schéma Room (éviter exporter une DB spécifique à une version d'ORM). Source de vérité journal = DB locale pour anonyme et modifications en attente ; serveur PASS pour données confirmées. Séparer journal du pack : suppression/retrait de fonds ne détruit pas les expériences. Conserver IDs et libellé minimal autorisé nécessaire à l'historique, retirer média/catalogue non autorisés selon politique ; aucune promesse de conserver contenu révoqué.

### Manifeste de proposition v1 (IMP-014 doit figer schéma et exemples testables)

Payload UTF-8 JSON signé **octets exacts** ; envelope externe `keyId`, `algorithm`, `payloadBase64Url`, `signatureBase64Url` ; candidat ECDSA P-256/SHA-256 (format de signature IEEE P1363 r||s à spécifier/tester) ou Ed25519 si support OS et .NET démontré. Choisir un seul algorithme autorisé par version/profil, jamais négocié par contenu non fiable. Bibliothèques crypto éprouvées, pas de crypto maison. Vérification clé publique embarquée/keyring signé par racine de confiance, rotation avec chevauchement et mise à jour client ; clés privées côté génération/signature protégées et séparées des clés store, pas de clés réelles dans docs/repo. Pas de TOFU ni acceptation de clé depuis manifeste. Signature avant parse métier et allocation, enveloppe taille bornée ; hash SHA-256 des fichiers vérifiés **après** réception, pas de confiance au simple checksum reçu non signé. Format exact, vectors interop .NET/Android/iOS et rotation en IMP-006/014 ; si signature invalide/algorithme inconnu, rejeter. HTTPS en plus, pas en remplacement.

| Champ payload | Rôle / validation |
|---|---|
| contractMajor, schemaVersion, packId, parkId, revisionId | Versions explicites, ID opaque ; révision immuable, aucune réinterprétation d'un ID |
| revisionSequence, createdAtUtc, publishedAtUtc, expiresAtUtc | Anti-rollback pour mises à jour online (sequence monotone par parc/locale/tier) et âge ; repli local précédent autorisé séparément si compatible et non révoqué connu. Clock skew : ne pas considérer donnée fraîche si horloge douteuse |
| locale, tier, fallbackLocales | Un pack essentiel par langue choisie ; fallback explicite, pas de téléchargement huit langues forcé |
| min/max contract/app par plateforme, requiredCapabilities | Compatibilité indépendante Web ; rejet avant import si non supporté |
| readiness (catalog, map, plan, hours, pricing, restrictions, live, routing) | Capacités indépendantes, P sans live/routing ; pas de valeur vrai sans preuve |
| sources/rights/attributions | Ressource, titulaire/identifiant de preuve public, licence/URL, texte attribution, usage offline/transformation, date de vérification/retrait ; pas de documents privés dans manifeste public |
| validityByDataType | Catalogue durable distinct de pratique datée ; TTL par catégorie, aucune heure/attente périmée présentée actuelle |
| chunks[] | ID, rôle, format, path relatif strict, taille transférée, taille max décompressée, sha256 des octets transférés, content type, ordre éventuel, URL HTTPS autorisée ou clé relative, ETag si disponible |
| totalTransferBytes, totalExpandedBytes, requiredFreeBytes | Totaux vérifiés contre limites locales indépendantes ; espace de pic staging + active + previous ; signature ne suffit pas contre fichier démesuré |

Format candidat : JSON/NDJSON UTF-8 versionné (parc, zones, items, points, provenance, métadonnées) compressé gzip par chunks indépendants ; fichiers carte locaux séparés, images optionnelles optimisées/autorisation. Pas de ZIP général dans v1 si non nécessaire ; si introduit, refuser chemins absolus, .., symlinks, doublons, zip bombs et formats inconnus. Limites initiales de travail à éprouver : 256 KiB enveloppe, 128 chunks, 50 Mo transfert essentiel, 150 Mo expansion totale ; un plafond de sécurité peut être supérieur au budget produit mais doit être dur/local et non relevé par serveur. Streaming, pas de chargement mémoire global. Données historiques et médias non nécessaires hors essentiel ; vidéos zéro. Tous chiffres sont proposés, à mesurer. Diagnostic texte Fleury ~127 Ko FR ancien export, ne vaut pas poids d'un pack. Ne pas embarquer ressources non qualifiées.

### Préconstruction, livraison et stockage

```mermaid
flowchart TD
  A[Catalogue visible et droits vérifiés] --> B[Projection Application bornée par parc]
  B --> C[Worker préconstruction et validation]
  C --> D[Chunks immuables dans MinIO]
  D --> E[Manifeste signé publié en dernier]
  E --> F[Client télécharge et vérifie en staging]
  F --> G[Import SQLite et validation carte]
  G --> H[Bascule transactionnelle registre]
  H --> I[Révision active en lecture]
  J[Journal et outbox privés] --- K[DB distincte]
```

Worker côté .NET dans architecture existante (Application use case, Infrastructure stockage/génération, WebAPI lecture), snapshot cohérent des données à une révision ; si catalogue bouge pendant génération, abandon/retry borné ou snapshot cohérent démontré. Pas de verrou long du catalogue ni génération à chaque requête. Queue bornée, une génération concurrente initialement, dédup par park/revision/locale/tier, quotas CPU/RAM/disque/temps, backpressure, retries plafonnés, observabilité agrégée, nettoyage borné des orphelins. Budget gate A/B, aucune nouvelle instance. Publication atomique du manifeste uniquement après vérification objets et droits ; conserver ancienne révision autorisée. MinIO ou endpoint/CDN existant avec chemin immutable, HTTPS, ETag/Range, cache HTTP correct ; manifeste/readiness actualisables avec politique distincte. Ne pas rendre bucket privé public pour convenance. Désactiver parc/capacité indépendamment.

Client : états absent → queued → downloading → paused → verifying → installing → ready ; failed/cancelled/stale/revoked explicites. HEAD/Range seulement si support confirmé ; reprise partielle avec ETag/If-Range, 206 Content-Range exact et longueur, si 200 ou ETag changé repartir sur staging propre, pas de concaténation aveugle ; total limites, checksum après fichier complet ; pas de retry en boucle. Utilisateur choisit taille/langue/Wi-Fi ; pas de téléchargement initial forcé. Annulation garde révision active, nettoie temporaire sûr. Stockage insuffisant = message et choix, pas de suppression journal.

Install : verrou par parc/locale/tier ; créer dossier unique staging sur même filesystem que destination, vérifier signature/compatibilité/taille/hash, importer DB en transaction, valider indices/références/licences/carte complète, fsync/close selon OS, déplacer dossier final immuable, **puis** transaction registre pointant vers dossier déjà complet. La transaction SQLite et le rename ne sont pas une même transaction : protocole de recovery avec marqueur d'installation, ordre durable, checks au démarrage et journal d'install ; si crash avant switch, ancien pointeur reste ; après switch, valider cible ou repli compatible ; orphan nettoyé hors lecture. Reader lease/lock de révision tant que session l'utilise ; pas de suppression pendant lecture. Une révision précédente autorisée si espace disponible ; si impossible conserver ancienne, refuser mise à jour et expliquer. Ne jamais annoncer prêt avant commit. Tests injection kill à toutes les étapes, disk full, checksum faux, erreur DB, concurrent reader et crash, upgrade/migration ; rollback uniquement compatible et autorisé. Ne pas réactiver une révision connue révoquée.

### Fraîcheur et retrait

À reconnexion récupérer readiness/manifest/revocations, comparer séquence et droits, retirer ou isoler ressources invalides et cache dérivé, purger à fin lease selon urgence et policy (si révocation connue, couper affichage immédiatement, purge bornée). Hors réseau retrait distant impossible ; TTL et absence d'information explicites, données à validité stricte masquées après échéance. Maintenir journal personnel indépendamment. Si horloge incohérente ne pas prolonger artificiellement droit/fraîcheur. Révocation keyring et rotation testées, changement de clé compromis via update de confiance ; pas de downgrade non autorisé. Scénarios U04/U16/U19 et BUD-06/07/11 bloquants.

## 5. MOB-ADR-04 — Identité et sessions natives (V1, aucun login pilote)

### État réel du serveur

Sources exactes au commit de base : [AuthController](https://github.com/Ced59/AmusementParkProject/blob/dfed01acf4154f3838c4e34419299a62e1f74b6c/API/AmusementPark.WebAPI/Controllers/AuthController.cs), [RefreshTokenCommandHandler](https://github.com/Ced59/AmusementParkProject/blob/dfed01acf4154f3838c4e34419299a62e1f74b6c/API/AmusementPark.Application/Features/Users/Handlers/RefreshTokenCommandHandler.cs), [RevokeRefreshTokenCommandHandler](https://github.com/Ced59/AmusementParkProject/blob/dfed01acf4154f3838c4e34419299a62e1f74b6c/API/AmusementPark.Application/Features/Users/Handlers/RevokeRefreshTokenCommandHandler.cs), [RefreshTokenCookieService](https://github.com/Ced59/AmusementParkProject/blob/dfed01acf4154f3838c4e34419299a62e1f74b6c/API/AmusementPark.WebAPI/Security/RefreshTokenCookieService.cs), [GoogleExternalIdentityVerifier](https://github.com/Ced59/AmusementParkProject/blob/dfed01acf4154f3838c4e34419299a62e1f74b6c/API/AmusementPark.Infrastructure/Services/Authentication/GoogleExternalIdentityVerifier.cs).

| Existant | Conséquence |
|---|---|
| POST auth/login renvoie access token et pose cookie de refresh | Pas un endpoint d'autorisation code PKCE ni réponse native complète |
| POST auth/refresh-token prend cookie prioritaire ou body fallback, contrôle Origin, renvoie access token et cookie remplacé | Ne pas prendre cookie Web comme contrat mobile sécurisé, absence Origin n'est pas preuve d'autorisation ; pas de réutilisation du body comme contournement |
| POST auth/logout révoque le refresh issu du cookie | Ne prouve pas révocation d'une famille/session appareil ni révocation immédiate JWT déjà émis |
| RefreshTokenCommandHandler hash token, contrôle activité utilisateur, RotateAsync puis nouvelle paire | Réutiliser logique existante ; vérifier atomicité réelle de repository, famille/reuse detection et durée absolue ; rotation seule ne prouve pas compromission familiale traitée |
| GoogleExternalIdentityVerifier valide audience configurée, nonce si fourni, subject/email | Audiences natives, nonce lié à la transaction et linking à vérifier ; pas d'acceptation large ni fusion par email seul |
| Compte Web existant et PASS/TRIP/collections privés | Même utilisateur, mêmes règles serveur, pas de seconde identité |

### Protocole proposé à spécifier en IMP-041/042

Flux OAuth 2.0 authorization code + PKCE S256 (RFC 8252 et 9700) navigateur système Android Custom Tabs/AppAuth candidat, iOS ASWebAuthenticationSession ou bibliothèque maintenue ; pas de WebView, ROPC ni secret client dans binaire. Comparer intégration serveur OAuth/OIDC maintenue compatible .NET et réutilisant services utilisateurs, pas d'implémentation cryptographique/protocole ad hoc ; OpenIddict candidat à auditer (licence, intégration Mongo/stockage/flux et charge), pas de nouveau fournisseur payant ni migration des comptes imposée. Si service existant ne peut fournir flux sûr, reporter login mobile et conserver pilote anonyme, gate V1 bloquée. Choix définitif fournisseur/bibliothèque/contrat au lot identité après spike de faisabilité, pas d'annonce d'OIDC conforme tant que non testé.

```mermaid
sequenceDiagram
  participant A as App native
  participant B as Navigateur système
  participant S as Autorisation APF
  participant I as Identité existante
  A->>A: state et verifier PKCE aléatoires
  A->>B: demande authorize avec challenge S256
  B->>S: connexion/consentement via HTTPS
  S->>I: vérifier utilisateur et fournisseur
  I-->>S: identité serveur vérifiée
  S-->>B: redirection code à usage unique + state
  B-->>A: App Link / Universal Link vérifié
  A->>S: code + verifier + redirect_uri + client_id
  S-->>A: paire access/refresh de session appareil
  A->>A: refresh en stockage sécurisé OS
  A->>S: requête API Bearer access
```

- Client natif public enregistré par plateforme, redirects exacts HTTPS vérifiés (association domaine/empreinte Android, AASA iOS) et validation client_id/redirect URI ; fallback scheme privé uniquement après analyse interception et preuve RFC, pas d'open redirect. State et verifier aléatoires par tentative, stockage temporaire privé, liaison transaction et expiration, consommation unique atomique ; nonce OIDC lié au serveur si ID token utilisé, issuer/audience/signature/exp/nonce vérifiés par bibliothèque. Retour annulé, rejeu, state mismatch et code expiré = échec propre, aucune session créée. Proposition code TTL ≤ 2 min à valider. Aucun token/identité dans deep link ou referrer.
- Session distincte par installation/compte (ID opaque aléatoire, pas d'identifiant matériel), refresh token hashé côté serveur, rotation atomique avec famille/grant et invalidation en cas de réutilisation suspecte conformément RFC ; single-flight côté client, ne pas réutiliser token ambigu en boucle après réponse perdue. Définir récupération : demander réauth si état de rotation incertain, préserver outbox propriétaire. Access court (proposition 10 min), refresh durée glissante plafonnée (proposition 30 j inactivité / 90 j absolus), valeurs à mesurer/aligner existant sans modifier Web implicitement. Révoquer session/appareil/compte, contrôler statut actif/ownership sur endpoints privés ; préciser délai résiduel JWT et besoin de validation serveur pour opérations sensibles, pas de promesse révocation offline immédiate. Réauth avant suppression/export sensible ; aucune action si session incertaine.
- Secure storage : Android Keystore clé non exportable + chiffrement authentifié du blob de refresh (bibliothèque/implémentation maintenue, nonce unique, migration clé et invalidation ; pas de clé dans préférences), iOS Keychain `WhenUnlockedThisDeviceOnly` proposé pour foreground-only, pas de synchronisation iCloud ; si besoin background futur, revoir classe d'accessibilité. Access en mémoire lorsque possible, pas de token en Room, backup, crash report ou logs. Exclure clés/cache privé des backups/transferts OS ; définir explicitement journal anonyme non sauvegardé (perte désinstallation), export futur. Tester verrouillage, clé invalidée, réinstallation iOS/Keychain persistant et rebind propriétaire ; ne pas restaurer session d'une installation inconnue.
- Google : préférer navigateur/fournisseur côté serveur intégré ; réutiliser subject/provider comme identité, audiences natives explicitement allowlist et nonce lié à la transaction si native ID token ; aucune fusion automatique par email non vérifié, liaison compte après preuve/reauth. Apple : si login tiers pour compte principal, vérifier règle 4.8 (option équivalente avec exigences privacy ; Sign in with Apple candidat), exceptions et suppression/révocation Apple au lot iOS ; pas de déclaration que Google seul est suffisant. Email/password/inscription/récupération existantes via parcours système, sans collecte par app hors flux prévu.
- Offline : anonyme utilisable sans serveur ; connexion ne rattache rien automatiquement. Cache compte isolé par owner et état (locked si session/règle de revalidation incertaine), afficher date dernière confirmation, ne pas promettre retrait distant en avion. Déconnexion locale stoppe worker, verrouille/efface cache privé selon choix et garde brouillons non rattachés distincts ; si révocation serveur impossible, état explicite et procédure de révocation à la reconnexion/depuis autre appareil (ne pas conserver refresh actif en clair). Switch A→B : aucun accès ni envoi de A ; nouveau contexte immuable, DB et clés spécifiques. V1 tests cross-user et restauration.

## 6. MOB-ADR-05 — Données privées, synchronisation, sécurité et stores

### Outbox et contrats (proposition, V1 après pilote)

Aucune outbox réseau, compte, push ou sync en P. Modèle local de visite indépendant : visitLocalId/occurrenceLocalId UUID aléatoires, owner local, parc/target type/id, date locale/fuseau/précision, événements typés, état et version. L'écriture et le feedback sont atomiques. Deux gestes distincts = deux occurrences ; retry d'un geste = même ID. Animal/service/spectacle non-tour jamais converti en tour ; contrat PASS/standalone doit être vérifié avant rattachement. Notes privées distinctes du vote global.

| Champ outbox futur | Rôle |
|---|---|
| ownerId local opaque + serverOwnerId, deviceSessionId | Cloisonner compte/installation ; vérification serveur du principal, ne pas croire owner fourni |
| clientMutationId, operationKind, aggregateLocalId, targetType | Identifiant stable de tentative métier et mapping serveur |
| schemaVersion, payload, expectedVersion, dependencies | Payload borné et versionné, parent avant enfants, contrat exact par agrégat |
| createdAtUtc, attemptCount, nextRetryAtUtc, state, lastErrorCode | Retry borné, état visible, aucune donnée sensible dans erreur |
| serverId/version, confirmedAtUtc | Confirmation transactionnelle et mapping persisté, non déduite d'un timeout |

Écrire action et outbox en même transaction ; si perte de réponse après commit, interroger statut/relancer même clé **seulement** si serveur offre idempotence prouvée, sinon conflit/revue. Ne pas recréer une mutation avec nouvelle clé pour masquer timeout. Retention clé >= horizon de retry à négocier ; ne pas répéter après expiration sans réconciliation. ID locaux et serveur distincts, mapping par owner stable, pas de mutation dépendante tant que parent non confirmé. Backoff jitter, Retry-After, limites initiales proposées 20 mutations/lot, 256 KiB/lot, 1 worker/owner, 5 tentatives automatiques avant état action requise (à valider contrat/charge et ne pas supprimer opération). En cas 401 stop et reauth même owner ; 403 rejet, 409 conflit, 429 délai. À toute réponse, revérifier owner et génération de session avant appliquer ; DB A jamais ouverte par B. Kill switch conserve file.

Réutiliser endpoints métier actuels, notamment create/delete visite Idempotency-Key, transitions ExpectedVersion, occurrences et collections ; cartographier garanties opération par opération en IMP-046. Delta/cursor/tombstones uniquement si besoin confirmé ; curseur opaque scoped owner, limites, snapshot paginé cohérent, atomique et reprise sans effacer drafts. Pas de LWW universel. Union des faits distincts seulement après règles PASS ; suppression et édition concurrente à arbitrer, ne pas ressusciter. Import anonyme sélection + preview + owner explicite, résultat par visite, idempotence parent/enfants, non-tour incompatible conservé localement, pas de double enregistrement. U05/U06/U13 et zéro perte/doublon critique avant gate D. Aucune extension sync effectuée dans cette PR.

### Classification des données et permissions

| Donnée | P | V1+ | Retention / repli proposés |
|---|---|---|---|
| Catalogue public/pack | Local public, droits et TTL | Idem, updates contrôlés | Supprimer pack sur choix/retrait connu, une révision autorisée précédente bornée |
| Journal anonyme | Privé local, pas de compte | Rattachement opt-in | Conservé jusqu'à suppression explicite/désinstallation, avertir absence backup ; export dédié selon roadmap |
| Coordonnée GPS précise | En mémoire, uniquement écran carte visible | Idem sauf ADR future explicite | Pas de stockage/trace/envoi P/V1, arrêter à sortie ou refus ; accès liste manuel |
| Compte/cache privé/outbox | Absent | Partition propriétaire, accès conditionné à session | Retention liée au compte et nécessité ; purge à suppression confirmée, cache stale verrouillé si nécessaire ; choix brouillon avant logout |
| Identifiants/session/tokens | Absent, ID local uniquement | Secure storage + hash serveur, scopes et expiration | Révocation/rotation, pas de sauvegarde opaque ni ID matériel |
| Diagnostics | Locaux/agrégés, opt-in si collecte | Consentements et finalités distincts | Proposition 30 j logs techniques expurgés, à justifier ; pas de trace GPS, contenu journal, token, email ou identifiant publicitaire |
| Push, photo, partage, groupe | Non demandé | Lots et consentements séparés | Pas de données privées dans lockscreen ; stockage médias facultatif plus tard, droits et EXIF minimisé |

Aucune permission au lancement en P. GPS foreground contextuel, pas de background/geofence, caméra, micro, contacts, stockage global, notifications, identifiant publicitaire ni accès santé. Fichiers app-private et sélecteur OS lorsque nécessaire. Aucune publicité ni tracking inter-app ; analytics éventuelle opt-in avec inventaire SDK et possibilité de retrait, logs et métriques minimales. Ne pas déclarer « zéro collecte » tant que logs serveurs/CDN/SDK et distribution ne sont pas audités. Utilisateurs mineurs : pas de profilage ni suivi de mineurs, pas d'UGC P/V1, politique d'âge à revalider avant ouverture communautaire. Base légale/finalité et durées exactes à arbitrer avec mainteneur avant V1 ; suppression, accès/export et traitement des sauvegardes documentés, pas de déclaration de conformité juridique sur simple ADR.

### Threat model initial (STRIDE adapté, preuves attendues)

Frontières : appareil (OS/stockage privé), navigateur/redirect, API .NET, worker signature et MinIO/CDN, CI/signature store, sources tierces ; Internet non fiable et contenu catalogue non fiable à parser. Actifs : identité/token, journal privé, outbox, pack et droits, clés de signature, capacité VPS. Menaces et mitigations sont à tester, pas des constats de protection déjà livrée.

| ID | Menace | Mesure proposée | Preuve / gate |
|---|---|---|---|
| TH-01 | Substitution code/redirect, CSRF/rejeu | PKCE S256, state et nonce liés, redirect exact, code unique, navigateur système | Tests mauvais state/redirect, code rejoué et expiry, gate D |
| TH-02 | Token volé/refresh concurrent | Secure storage, rotation/famille, single-flight, expiry et révocation, no logs | Reuse/timeout/2 appareils, gate D |
| TH-03 | Accès A depuis B / IDOR | Owner serveur, isolation DB/keys/outbox, revalidation et cache lock | U06, replay, auth changement compte, gate D |
| TH-04 | Pack forgé/corrompu/downgrade | Signature, keyring/rotation, hash, version et séquence, retrait connu | Vectors .NET/KMP, corruption, mauvaise clé, U04/U19, A/B |
| TH-05 | Archive/path traversal, compression bomb, URL malveillante | Limites locales, allowlist formats/origine, paths stricts, streaming et sandbox | Fixtures hostiles/overflow/redirect, A/B |
| TH-06 | Perte de journal lors crash/migration/retrait | Transactions, registre atomique et recovery, DB distinctes, pas de wipe | Fault injection, U04/U05/U19, B/C/D |
| TH-07 | Faux succès/rejeu de mutation | Idempotence réelle, expectedVersion, états explicites et mapping | Timeout après commit, suppression concurrente, U05, D |
| TH-08 | DoS VPS/stockage/batterie | Préconstruction, quotas, cache/ETag, pagination, retry borné, stop GPS | Mesures BUD et kill switch, A/B/C |
| TH-09 | Divulgation GPS/logs/backup | Local foreground, redact, permissions et backup policy, SDK inventory | Inspection payload, refus et révocation, A/C/D |
| TH-10 | Fuite via deep link, partage ou contenu HTML | Allowlist route/type/id, auth/revalidation, pas de token URL ni scripts | Intent/URI hostile, hidden/private, A/D |
| TH-11 | Chaîne d'approvisionnement / clés CI | Version lock, licences, scan/SBOM, signatures en environnement protégé, aucun secret PR non fiable | Build release et inventaire, A/Store |
| TH-12 | Compte supprimé, sync résurrection | Révocation, arrêt worker, tombstones, suppression confirmée puis purge ; statut partiel visible | U13 et multi-appareils, D |
| TH-13 | App ancienne / flags / panne | Contrat additif, compatibilité et fallback, update non destructive | U16, old/new, A/D |
| TH-14 | Données/droits obsolètes offline | Provenance/TTL/revocation, droit et label explicites, aucune garantie de retrait distant | U19, droit retiré, B/C |
| TH-15 | OS compromis / device partagé | Protection OS, lock compte, aucune garantie contre root/jailbreak, chiffrement local à évaluer | Tests lock/reinstall, revue risques résiduels D |

Pas de compromission acceptable des invariants intégrité/confidentialité/droits. Incident : couper flags spécifiques et suspendre workers, conserver journaux privés sûrs et traces expurgées, révocation de sessions/clés et rotation suivant runbook ; migration forward fix si downgrade incompatible. Pas de restore automatique de compte effacé. CI/revue ne remplace pas recette sécurité ni dispositif légal.

### Publication et vie privée : exigences vérifiées, à revalider

Google Play : exigence target API actuelle à vérifier au choix SDK et à la soumission (ne pas figer aujourd'hui une valeur pour une sortie future), inventaire permissions/SDK/Data Safety, privacy policy et support, suppression compte **dans app et ressource web** si création de compte, vérifier test fermé, signature et compte développeur au lot dédié. Apple : app utile au-delà du Web (4.2), tailles de ressources annoncées avant download imposé, privacy policy et minimisation (5.1), suppression compte depuis app si création (5.1.1(v)), login équivalent conforme 4.8 si tiers et aucune exception applicable. TestFlight/iPhone, privacy manifests/labels et SDK/target Xcode à revérifier IMP-100/101. Pas de compte obligatoire pour le compagnon, aucun push/GPS requis pour le noyau. Aucun tarif/frais/quotas présumé acquis. Aucun achat ou souscription décidé. Les exigences de stores sont évolutives ; cette revue n'est pas une approbation.

## 7. Matrice de preuve des scénarios demandés

| Scénario source | Mécanisme ADR | Essai / assertion | Lot |
|---|---|---|---|
| U04 mise à jour interrompue | staging, manifest/hash et registre durable | interruption réseau/disque/kill/checksum ; ancienne version lisible, journal intact | IMP-006/018–021 |
| U05 reprise au compte | sélection, mapping owner, idempotence | connexion sans import, sélectionner, timeout après commit, Web confirme une fois | IMP-046–053 |
| U06 changement de compte | partitions et session génération | A→B avec file en attente et réponse tardive ; rien de A visible/envoyé sous B | IMP-044/046–053/064 |
| U13 suppression compte | réauth, révocation, purge et tombstone | online confirmation/échec partiel, outbox bloquée, caches/packs séparés | IMP-060/064 |
| U16 version ancienne | compatibilité/bootstrap/flags | ancienne app/maintenance, journal local compatible et aucun loop | IMP-012/061/064 |
| U19 droits retirés | droits/TTL/revocations et lease | pack révoqué en avion puis reconnexion, masquer/retirer, journal préservé | IMP-014–021/063 |

Les références aux lots correspondent au registre d'implémentation ; si un sous-lot est créé, conserver l'ID responsable et la preuve. Les scénarios V1 ne sont pas des obligations d'implémenter identité/sync en P. Tests réels, licences et mesures à obtenir avant gate ; aucune assertion exécutée sur une app native par cette PR.

## 8. Plan de spike et inconnues non bloquantes pour la rédaction

| Décision à clore | Preuve requise | Critère NO-GO / action |
|---|---|---|
| IMP-004 CI et versions | Classification docs/mobile/API/Web/mixte, checks requis et protection clés, coûts/quota macOS | Ne pas changer AGENTS ou déployer Web par mobile-only sans PR dédiée |
| IMP-005 build | Versions compatibles verrouillées, Android release installable, compile iOS, Ktor fixture/public si autorisé, signature interne | Build/SDK incompatible ou quota non approuvé : corriger, pas de scaffold durable |
| IMP-006 carte/pack | GeoJSON local/alternative tuiles, moteur natif, Room, signature/hash interop, offline/permissions/recovery, mesures appareil | Wrapper remplaçable ; si aucune source autorisée ou carte offline, gate A bloquée |
| IMP-007 arbitrage | Budget BUD-01..14, droits et readiness actuels Le Fleury + plan qualification Bellewaerde, choix définitifs, threat model/compat | Pas de GO sur simple CI ; décision et risque ouverts explicitement |
| IMP-009/014 contrats | OpenAPI réel, projection bornée des points, schéma/fixtures exactes | Pas de fan-out, pas d'extension breaking ni données inconnues inventées |
| Identité et sync V1 | Protocole natif réutilisant comptes, tests cross-user, store et suppression | Aucun login P ; si non prouvé, V1 bloquée et usage anonyme préservé |

Le propriétaire a validé le choix des parcs ; relevé JSON courant et autorisations restent à obtenir sans exiger d'exécution mobile. Préparer fixtures synthétiques non distribuées avec assets propres ; ne pas faire passer fixture pour vrai parc. Un relevé GitHub Actions manuel borné pourra être proposé dans une PR appropriée avec revue des quotas et accès réseau, sans secret ni exécution prod implicite ; aucune collecte réelle effectuée ici. Pas de changement API, workflow, AGENTS ou code mobile ; bump Web conforme règle actuelle jusqu'à IMP-004.

## 9. Sources externes vérifiées le 3 décembre 2026

Documentation de référence (les versions affichées peuvent évoluer ; verrouiller la version effectivement testée au spike et conserver références/artefacts dans evidence).

- [Ktor engines](https://ktor.io/docs/client-engines.html) et [Android KMP setup](https://developer.android.com/kotlin/multiplatform/setup) : moteurs KMP Android/iOS. [OpenAPI Kotlin generator](https://openapi-generator.tech/docs/generators/kotlin/) : template multiplatform et versions annoncées ; risque de compatibilité à tester.
- [Room KMP](https://developer.android.com/kotlin/multiplatform/room) et [SQLite KMP](https://developer.android.com/kotlin/multiplatform/sqlite) : DAOs KMP et BundledSQLiteDriver, versions à vérifier.
- [MapLibre Compose overview](https://maplibre.org/maplibre-compose/), [platform setup](https://maplibre.org/maplibre-compose/platform-setup/), [offline](https://maplibre.org/maplibre-compose/offline/), [style sources](https://maplibre.org/maplibre-style-spec/sources/), [Native Android offline](https://maplibre.org/maplibre-native/android/api/-map-libre%20-native%20-android/org.maplibre.android.offline/index.html) : wrapper Beta, contraintes, capacités documentées mais pas preuve APF.
- [OSM droits](https://www.openstreetmap.org/copyright), [politique raster](https://operations.osmfoundation.org/policies/tiles/), [politique vectorielle](https://operations.osmfoundation.org/policies/vector/) : distinguer données et service de tuiles, pas de préchargement public. Droits des parcs dans audit IMP-002.
- [RFC 8252](https://datatracker.ietf.org/doc/rfc8252/), [RFC 9700](https://datatracker.ietf.org/doc/html/rfc9700) : navigateur système, PKCE et rotation/sender constraint. [Android Keystore](https://developer.android.com/privacy-and-security/keystore), [Android backup](https://developer.android.com/identity/data/autobackup), [Apple Keychain accessibility](https://developer.apple.com/documentation/security/restricting-keychain-item-accessibility) : protection OS ; intégration exacte et migrations à tester.
- [Play target API](https://developer.android.com/google/play/requirements/target-sdk), [Play suppression compte](https://support.google.com/googleplay/android-developer/answer/13327111?hl=en), [Apple App Review Guidelines](https://developer.apple.com/app-store/review/guidelines/), [Apple suppression compte](https://developer.apple.com/help/app-review/guideline-reference/5-1-1-account-deletion/) : obligations et revalidation aux lots stores.

**Clôture documentaire :** cinq ADR proposés, mapping contrats et écarts, menace et scénarios traçables ; risques ouverts reportés au spike. Pas de preuve native, pas de licence acquise, pas de gate A, pas de MOB livré. Prochaine PR ciblée : IMP-004, après clôture des contrôles de cette PR.


## Addendum de décision IMP-007 (6 décembre 2026)

[DEC-016 et tableau ADR de clôture](../roadmaps/mobile-implementation/12-imp-007-final-evidence-runbook.md) priment sur les propositions historiques pour la seule construction interne 0.1 : KMP/CMP, Ktor et DI manuelle retenus ; MapLibre Native maintenu derrière port, risques natifs contextualisés uniquement pour le spike ; Room KMP candidat à éprouver, pack signé et PKCE cibles non activées ; privacy et sécurité inchangées. Aucun droit acquis ni autorisation d'exploitation, nouvelle qualification avant utilisation réelle. GO conditionnel au merge #1425 et CI post-merge verte.
