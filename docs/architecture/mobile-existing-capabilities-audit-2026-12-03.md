# Inventaire de réutilisation Web/API — cadrage mobile

> 3 décembre 2026. Base immuable : [master f8aff8ab](https://github.com/Ced59/AmusementParkProject/tree/f8aff8ab0ee5b78e6fba9615d13d4714de7405b1). Inventaire statique de cadrage, pas une recette exhaustive de production ni un périmètre MVP validé.
>
> Décision de framework : [ADR KMP + CMP](mobile-framework-decision-2026-12-03.md).

## 1. Méthode et changement depuis août

Sources : arborescences des modules Application et Controllers, routes Angular publiques et profil, guide de livraison Product Growth du 30 septembre, lecture ciblée des contrôleurs et de Program.cs. Les routes HTTP ci-dessous sont les chemins déclarés par les contrôleurs, relatifs à la base API, pas des URLs de production testées. La présence de code, d’une route ou de documentation ne garantit ni un flag actif, ni la complétude, ni des droits de redistribution. Aucun appel de charge, aucune lecture de données privées ni aucun accès administrateur de production.

La roadmap d’août indiquait visites/favoris/plans/carnet et live absents. Ce n’est plus vrai dans le code : PASS, SHARE, FIT, WATCH, TRIP, HIST, LIVE, RANK, QUAL et FOUNDATION ont depuis été livrés selon le [guide métier](product-growth-final-guide-2026-09-30.md). La stratégie mobile doit réutiliser ces agrégats et leurs contrôles, puis apporter une expérience terrain.

## 2. Inventaire public et catalogue

Légende : **R** = contrat réutilisable sous réserve de recette ; **A** = adaptation native ou extension de contrat nécessaire ; **W** = plutôt Web/lien profond ; **V** = activation, données ou droits à vérifier. Les catégories ne décident pas du calendrier.

| Capacité Web/API existante | Preuve (contrôleur ou route Angular) | Piste mobile | Statut |
|---|---|---|---|
| Accueil, parcs récents/choisis/aléatoires | ParksController : GET parks/home-featured, home-latest, random-visible ; home | Accueil contextuel, sélections légères | R/A |
| Catalogue parcs, recherche globale et géographique | ParksController : GET parks, parks/geo-search, parks/map-visible ; SearchController GET search | Explorer, radar, filtres et résultats compacts | R/A |
| Attractions isolées | StandaloneAttractionsController : GET standalone-attractions, map-visible, {id} | Découverte sans faux parc parent ; type/ID explicites | R/A |
| Détail parc | ParksController : GET parks/{id}, detail-summary | Fiche courte, données essentielles locales | R |
| Catalogue éléments du parc, détail et relations | ParkItemsController : GET park-items/park/{parkId}, {id}, siblings, related | Recherche et catégories sur place ; attractions, services, commerces et restauration | R/A |
| Carte parcs et éléments | ParksController : GET parks/map-visible, parks/{id}/map-items ; page park/:id/:slug/map | Carte native, clustering, filtres, position | R/A/V |
| Zones/explorateur | ParkZonesController : GET park-zones/park/{parkId}, explorer, {id} | Zones et filtres sur carte ; géométries à auditer | R/A/V |
| Plans officiels annuels | ParkOfficialMapsController : GET/HEAD parks/{parkId}/official-maps/{officialMapId}/file, Range/206 et visibilité | Lecteur natif, téléchargement choisi ; géoréférencement et licence offline non implicites | R/A/V |
| Horaires parc | ParkOpeningHoursController GET parks/{parkId}/opening-hours | Calendrier et horaires du jour, âge de la donnée | R/V |
| Tarifs parc | ParkPricingController GET parks/{parkId}/pricing | Budget, tarifs datés et conditions ; pas de réservation implicite | R/V |
| Météo parc et historique | ParkWeatherController GET parks/{parkId}/weather, historical-comparisons | Météo contextuelle et repli si expirée | R/A/V |
| Horaires, prix, météo standalone | StandaloneAttractionVisitorInformationController GET standalone-attractions/{id}/opening-hours, pricing, weather | Même UX adaptée au type | R/V |
| Proximité et distances | ParksController GET parks/{id}/nearby, distances ; NearbyDestinationsController | Explorer autour d’un lieu ; pas de navigation piétonne interne prouvée | R/A |
| Photos, logos et galeries | ImagesController : current, catégorie, parks/{parkId}/park-items ; pages images | Images dimensionnées, cache et téléchargements bornés | R/A/V |
| Vidéos | VideosController GET videos, parks/{parkId}/park-items, {videoId}, tags | Lecture externe/embarquée selon droits, sans téléchargement automatique | R/W/V |
| Histoires, articles, événements | HistoryController : GET history/parks/{parkId}, park-items/{id}, articles/{eventId}, articles/latest ; StandaloneAttractionHistoryController (présence) | Actualités et historique utiles, lecture approfondie Web possible | R/W |
| Histoire à une date, lignées, comparaison | PublicParkHistoryController : timeline, snapshot, compare ; PublicHistoricalLineageController : lineage | Carnet nostalgique et contexte d’anciennes visites | R/A/W |
| Références opérateur, fondateur, constructeur, pays, types de conditions | Contrôleurs homonymes et routes de références/manufacturers | Filtres, attribution, liens vers le Web | R/W |
| Commentaires | CommentsController GET comments/{targetType}/{targetId}, summary ; POST réservé modérateur/admin dans le code inspecté | Lecture possible ; ne pas promettre de contribution publique | R/V |
| Classements et méthodologie | RatingsController GET ratings/rankings, rankings/park-items ; RatingMethodologiesController | Consultation, score et preuve issus du serveur, pas de recalcul local divergent | R |
| Pages techniques, contact, confidentialité, versions | Routes Angular publiques | Mentions, aide et liens appropriés ; versions mobile distinctes | W/A |

## 3. Inventaire personnel et social

| Capacité | Preuve | Réutilisation / écart mobile |
|---|---|---|
| Compte et identité | AuthController login, refresh-token, logout, external/{provider} ; UsersController inscription, confirmation, reset, DELETE me | Le refresh utilise un cookie avec fallback body ; ne pas supposer un OIDC natif. ADR Authorization Code + PKCE, liens, rotation, sessions et stockage sécurisé à valider |
| Préférences et avatar | UserLanguagePreferencesController, UserAvatarsController, profil Angular | Compte partagé, langue et consentements ; politique de cache privé |
| Passeport visites | PassportVisitsController : GET/POST me/passport/visits, PATCH, complete/reopen/archive/delete | Utiliser l’agrégat existant. Idempotency-Key à la création/suppression, ExpectedVersion dans les transitions ; associer les ID locaux aux ID serveur |
| Tours et occurrences | PassportRideOccurrencesController : occurrences, batch, import, reorder, update/delete | Plusieurs tours par attraction, journal de terrain en un geste. Les écritures idempotentes existantes réduisent le risque de doublons ; ne prouvent pas la synchronisation complète |
| Cibles de visite/tour, existence historique | PassportRideTargetsController, PassportVisitRideTargetsController, PassportHistoricalRideTargetsController, PassportHistoricalExistenceReportsController | Reprendre les validations métier, dates et entités historiques ; traiter les cibles devenues invisibles et les conflits |
| Notes de visite et de tour | PassportVisitAssessmentsController, PassportRideAssessmentsController | Avis temporels privés, distincts des votes globaux |
| Notes globales et classements personnels | RatingsController GET ratings/me, me/rankings/parks, me/rankings/park-items, PUT/DELETE ; PassportRatingSuggestionsController | Une voix par membre et cible ; suggestion explicite, jamais un vote automatique après une visite |
| Statistiques du Passeport et historiques | PassportStatisticsController, PassportScopeStatisticsController, PassportHistoricalStatisticsController ; routes profil passport/statistics, history, items, parks, years | Carnet, compteurs, rétrospectives ; autorité serveur après synchronisation |
| Brouillons sans compte | Routes passport/local et passport/local/:draftId ; guide PASS-18 | Nouveau stockage natif durable ; politique de reprise/reconciliation avec le Web à spécifier |
| Export et suppression Passeport | PassportExportsController POST me/passport/exports, GET {exportId} ; deletion-preview et suppression visite | Réutiliser règles/export, purge locale et gestion des écritures non synchronisées |
| Partage contrôlé | SharePublicationsController preview/publish/rotate-link/delete ; VisitRecapSharesController, YearRecapSharesController, PassportProfileSharesController, UserRankingSharesController | Recaps partageables par URL/snapshot ; preview, révocation et confidentialité inchangées |
| Comparaison de profils et invitations | ProfileComparisonInvitationsController, ProfileComparisonsController ; routes passport/shared/comparisons | Comparaison consentie ; ne pas exposer les données privées |
| Favoris et « à visiter » | UserCollectionsController GET/PUT/DELETE me/collections | Synchronisation multi-appareils, états distincts ; stratégie de conflit à définir |
| Suivis et alertes factuelles | WatchSubscriptionsController me/watch-subscriptions ; UserNotificationsController me/notifications ; NotificationEmailPreferencesController | Réutiliser souscriptions et boîte de notifications ; push natif = canal supplémentaire, pas un deuxième système |
| Park Fit et groupes | PublicParkFitController POST public/park-fit/search, reports ; ParkFitGroupProfilesController me/park-fit/group-profiles | Réutiliser le moteur explicable, profils privés, restriction et provenance ; pas de promesse médicale ou de sécurité |
| Voyage solo/collaboratif | TripPlansController me/trips ; TripProgramController program, parks, days ; TripParticipantsController, invitations, préférences et cohérence | Préparer sur Web, consulter le programme terrain, rôles/conflits inchangés ; éventuellement cache privé |
| Export, activité, transition Passeport | TripExportsController, TripActivityController, TripPassportTransitionsController GET et POST days/{localDate}/confirm | Passage du prévu au réalisé ; la transition explicite existe déjà |

Sources détaillées : [guide Product Growth](product-growth-final-guide-2026-09-30.md), [PASS](../roadmaps/product-growth/02-visit-passport-and-ride-log-roadmap.md), [TRIP](../roadmaps/product-growth/06-collaborative-trip-planning-roadmap.md), [WATCH](../roadmaps/product-growth/05-favorites-watchlists-and-factual-alerts-roadmap.md), [FIT](../roadmaps/product-growth/04-park-fit-recommendation-and-comparison-roadmap.md), [SHARE](../roadmaps/product-growth/03-shareable-recaps-and-comparisons-roadmap.md).

## 4. Live, exploitation et administration

- PublicLiveController expose GET public/live/parks/{parkId}, parks/{parkId}/items, items/{itemId}, history et forecast. Le [guide LIVE](../roadmaps/product-growth/08-live-wait-times-and-crowd-intelligence-roadmap.md) décrit provenance, mapping, collecte bornée, quarantaine, historique autorisé et prévision conditionnelle. Ce n’est pas une preuve que les parcs disposent tous de temps d’attente réels ou qu’ils peuvent être redistribués hors ligne.
- LiveAlertsController expose les abonnements et actions me/live-alerts ; conserver la logique et ajouter, si validé, le canal push. Les valeurs périmées ne deviennent jamais du live.
- PublicCapabilitiesController GET public/capabilities est un point de départ réel pour les feature flags publics, no-store. Versions minimales/recommandées de l’application, compatibilité packs, OS, maintenance et dépréciation restent à spécifier, sans dupliquer les flags existants.
- AdminFieldModeController GET/PUT admin/field-mode/parks/... et routes Web field-mode prouvent un mode terrain administratif ; ne pas ouvrir les routes admin aux visiteurs. Admin historique, live, données, import, images, publication sociale, diagnostics, modération et SEO restent Web par défaut.
- Les flux PARK_DATA_EDITOR, Captain Coaster et les upserts sont des outils de production éditoriale ; aucun secret ou privilège admin ne doit être embarqué dans le mobile public.
- `Program.cs` compose modules Application, Infrastructure, initialisation Mongo, auth, CORS, rate limiting, headers et Swagger (UI en développement). Contrôleurs publics consultés utilisent des politiques OutputCache. Le contrat OpenAPI effectif, ses versions, les DTO et les limites doivent être exportés/validés en environnement contrôlé avant génération Kotlin.
- Le dépôt a des workflows de production, observabilité et backlog, pas de dossier MOBILE dans la racine observée ; pas de preuve de chaîne native, signature ou distribution. La CI mobile doit être isolée. QUAL fournit une base d’observabilité, confidentialité, recherche produit et sécurité.

## 5. Ce qui reste réellement à concevoir côté mobile

| Écart | Nature et dépendances |
|---|---|
| Application native | KMP/CMP, navigation, design system V6 adapté, accessibilité, huit langues, builds séparées |
| Packs offline | Manifeste versionné, chunks et checksums, médias sélectionnés, génération préconstruite, installation atomique, révocation/fraîcheur, migrations, stockage et cache bornés |
| Cartographie terrain | SDK natif, tuiles/données licenciées offline, GPS premier plan, coordonnées/entrées/obstacles ; aucune équivalence automatique plan officiel = carte géoréférencée |
| Session locale | Journal local durable et anonyme, restauration, heure locale/fuseau, historique et compteurs ; pont vers agrégats Passeport existants |
| Sync hors connexion | Outbox, clés d’idempotence, versions, mapping ID local/serveur, changements de compte, conflits, retries et tombstones ; intégrer les contrats existants avant d’ajouter un endpoint de sync |
| Auth native | Flux système et PKCE, comptes existants, sessions appareil, rotation/révocation, secure storage, suppression et export, règles Apple/Google |
| Liens et partage OS | Android App Links vérifiés, Universal Links iOS, mapping routes localisées et repli Web, expiration des invitations et partages |
| Compatibilité app/backend | Versions, caps et flags, test de contrat, politique de dépréciation, mise à jour obligatoire raisonnée |
| Notifications push | FCM/APNs éventuels, consentement granulaire, tokens par appareil, révocation, fréquence ; ne pas recréer les suivis |
| Orientation avancée | Graphe piéton validé, accessibilité, entrées/chemins et fermetures ; pas de routage à vol d’oiseau |
| Contextualisation | Suggestions locales explicables, préférences, visite en cours, disponibilité et fraîcheur ; décider articulation avec Park Fit |
| Fonctions avancées | Geofencing, widgets, localisation partagée, AR, wearables, NFC ; non validés, prototype et analyse des permissions au cas par cas |

## 6. Priorités de cadrage proposées (non arbitrées)

- Avant visite : explorer parcs/standalones, préparation existante, choisir un pack/langue et comprendre sa taille, statut de données et droits.
- Pendant : compagnon terrain, carte offline, GPS facultatif, filtres pratiques (attractions, services, WC, restauration, accessibilité si source), journal en un geste, programme du jour, état live uniquement si autorisé et frais.
- Après : Passeport existant, visites/tours/notes, statistiques et partage réversible, synchronisation lorsque connectivité disponible.
- Web privilégié : articles longs, comparaisons approfondies, administration et édition catalogue. Les liens profonds doivent fonctionner dans les deux sens.
- La bêta technique terrain anonyme est distincte d’une première version publique : le périmètre de la V1 store, la place de l’identité et le nombre de parcs ne sont pas décidés ici.

## 7. Validations manquantes avant périmètre définitif

1. Export OpenAPI contrôlé : DTO exacts, pagination, langues, enum/identifiants, erreurs et auth par route ; génération Kotlin sans référence aux assemblies .NET.
2. Matrice réelle de flags et couverture publique, notamment LIVE, FIT, WATCH, TRIP, PASS et SHARE ; aucune donnée de production n’a été inspectée.
3. Audit d’un parc pilote : coordonnées des éléments, entrées, géométries, droits des médias/plans/fonds, fraîcheur horaires et tarifs, poids réel des ressources. Auditer aussi un standalone représentatif si cette capacité entre dans le périmètre.
4. Clarifier ce qui peut être redistribué hors connexion et ce qui doit rester une lecture en ligne.
5. Parcours des comptes et API de mutation : idempotence exacte, contrôle concurrent, durée des clés, isolation par utilisateur et compatibilité des drafts anonymes.
6. Inventaire de la couverture tests/CI mobile, profils d’appareils, contraintes stores et coût d’exploitation. Pas de benchmark ni compilation native réalisés.
7. Définir avec le propriétaire le périmètre exhaustif avant toute roadmap d’implémentation, avec phases, fonctionnalités signature, non-objectifs, métriques, critères d’acceptation, dépendances et PR indépendantes.

## 8. Sources versionnées

- [Routes Angular](https://github.com/Ced59/AmusementParkProject/blob/f8aff8ab0ee5b78e6fba9615d13d4714de7405b1/FRONT/AmusementPark/src/app/app.routes.ts), [routes profil](https://github.com/Ced59/AmusementParkProject/blob/f8aff8ab0ee5b78e6fba9615d13d4714de7405b1/FRONT/AmusementPark/src/app/features/profile/profile-routing.module.ts).
- [Contrôleurs HTTP](https://github.com/Ced59/AmusementParkProject/tree/f8aff8ab0ee5b78e6fba9615d13d4714de7405b1/API/AmusementPark.WebAPI/Controllers), [modules Application](https://github.com/Ced59/AmusementParkProject/tree/f8aff8ab0ee5b78e6fba9615d13d4714de7405b1/API/AmusementPark.Application/Features), [Program.cs](https://github.com/Ced59/AmusementParkProject/blob/f8aff8ab0ee5b78e6fba9615d13d4714de7405b1/API/AmusementPark.WebAPI/Program.cs).
- [Roadmap historique](../roadmaps/mobile-ecosystem-roadmap.md), [plans officiels](../roadmaps/official-park-maps-5.1-roadmap.md), [guide Product Growth](product-growth-final-guide-2026-09-30.md).

L’inventaire est large mais ne certifie pas tous les endpoints, DTO, états de flags ni les données réelles : ces vérifications constituent les prochaines gates, pas des résultats acquis.
