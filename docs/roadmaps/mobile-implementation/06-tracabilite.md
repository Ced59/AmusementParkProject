# Matrice de traçabilité mobile — MOB / UX / ECO / IMP

> Générée à partir des référentiels au commit `6a5700d7eda5e3d3eaab9e215bfa734dbd158f2a`. [Index](../mobile-implementation-roadmap.md).
>
> **Lecture des statuts :** la colonne « Statut initial » est l'instantané du 3 décembre 2026 et n'est pas mise à jour lot par lot. L'état vivant des lots et des preuves est dans le [registre de suivi](07-suivi.md). Au 16 décembre 2026, aucune exigence MOB n'est déclarée soldée dans ce registre : un lot fusionné ou recetté en tranche Dev ne solde pas automatiquement les MOB dont il est responsable.
>
> Chaque MOB possède exactement un lot responsable ; autres lots peuvent préparer/compléter le travail. La présence d'un identifiant n'est pas une preuve de livraison. Horizons conservés sans promotion. Les UX sont des surfaces logiques, pas nécessairement des routes. ECO peut être réalisé en plusieurs horizons ; le laboratoire reste conditionnel. Les critères complets sont dans les référentiels sources et recopiés dans chaque lot responsable.

## Contrôle documentaire

| Horizon | MOB source | MOB affectés | Lots IMP |
|---|---:|---:|---:|
| P | 38 | 38 | 34 |
| V1 | 55 | 55 | 32 |
| V2 | 58 | 58 | 35 |
| V3 | 23 | 23 | 16 |
| LAB | 19 | 19 | 14 |
| Total | 193 | 193 | 131 |

**95 UX / 50 ECO** : tous reliés. Dépendances contrôlées dans un ordre topologique, aucune référence inconnue, doublon de propriétaire MOB ou cycle. Ce contrôle statique ne prouve ni disponibilité de données, ni livraison réelle.

## 1. MOB → UX → lot responsable

| MOB | Horizon | Offline source | Intitulé | UX | Train | IMP | Statut initial |
|---|---|---|---|---|---|---|---|
| MOB-APP-01 | P | L | Premier démarrage | UX-APP-01 | 0.1 | [IMP-011](01-pilote.md#imp-011) | À faire |
| MOB-APP-02 | P | L | Accueil contextuel | UX-APP-02 | 0.4 | [IMP-028](01-pilote.md#imp-028) | À faire |
| MOB-APP-03 | P | L | Navigation native | UX-NAV-01 | 0.1 | [IMP-011](01-pilote.md#imp-011) | À faire |
| MOB-APP-04 | P | D | Recherche/selection manuelle | UX-EXP-01 | 0.3 | [IMP-022](01-pilote.md#imp-022) | À faire |
| MOB-APP-05 | P | L | États réseau | UX-SYS-01 | 0.1 | [IMP-012](01-pilote.md#imp-012) | À faire |
| MOB-APP-06 | P | D | Compatibilité application | UX-SYS-02 | 0.1 | [IMP-012](01-pilote.md#imp-012) | À faire |
| MOB-APP-07 | V1 | L | Réglages et préférences | UX-ME-02 | 0.7 | [IMP-045](02-android-v1.md#imp-045) | À faire |
| MOB-APP-08 | P | D | Liens profonds | UX-SYS-03 | 0.3 | [IMP-026](01-pilote.md#imp-026) | À faire |
| MOB-APP-09 | V1 | D | Assistance et mises à jour | UX-ME-03 | 0.9 | [IMP-061](02-android-v1.md#imp-061) | À faire |
| MOB-APP-10 | P | L | Accessibilité native | UX-SYS-04 | 0.1 | [IMP-010](01-pilote.md#imp-010) | À faire |
| MOB-APP-11 | V2 | D | Personnalisation d'accueil | UX-APP-03 | 1.4 | [IMP-091](03-enrichissements-ios.md#imp-091) | À faire |
| MOB-APP-12 | LAB | D | Écosystème OS | UX-NAT-03 | LAB | [IMP-121](05-laboratoire.md#imp-121) | Conditionnel |
| MOB-EXP-01 | P | D | Catalogue de découverte | UX-EXP-01 | 0.3 | [IMP-022](01-pilote.md#imp-022) | À faire |
| MOB-EXP-02 | V1 | D | Recherche globale et filtres | UX-EXP-02 | 0.6 | [IMP-035](02-android-v1.md#imp-035) | À faire |
| MOB-EXP-03 | V1 | D | Carte du monde / Radar | UX-EXP-03 | 0.6 | [IMP-036](02-android-v1.md#imp-036) | À faire |
| MOB-EXP-04 | P | D | Fiche parc | UX-EXP-04 | 0.3 | [IMP-022](01-pilote.md#imp-022) | À faire |
| MOB-EXP-05 | V1 | D | Fiche attraction isolée | UX-EXP-05 | 0.6 | [IMP-035](02-android-v1.md#imp-035) | À faire |
| MOB-EXP-06 | P | L | Fiche élément terrain | UX-EXP-06 | 0.3 | [IMP-022](01-pilote.md#imp-022) | À faire |
| MOB-EXP-07 | V1 | D | Horaires et saisons | UX-EXP-07 | 0.6 | [IMP-037](02-android-v1.md#imp-037) | À faire |
| MOB-EXP-08 | V1 | D | Tarifs et liens de réservation | UX-EXP-07 | 0.6 | [IMP-037](02-android-v1.md#imp-037) | À faire |
| MOB-EXP-09 | V1 | D | Fiches techniques des attractions | UX-EXP-06 | 0.6 | [IMP-037](02-android-v1.md#imp-037) | À faire |
| MOB-EXP-10 | V1 | D | Classements publics et personnels | UX-EXP-08 | 0.6 | [IMP-040](02-android-v1.md#imp-040) | À faire |
| MOB-EXP-11 | V2 | D | Photos et vidéos | UX-EXP-09 | 1.4 | [IMP-086](03-enrichissements-ios.md#imp-086) | À faire |
| MOB-EXP-12 | V2 | O | Actualités contextualisées | UX-EXP-10 | 1.4 | [IMP-086](03-enrichissements-ios.md#imp-086) | À faire |
| MOB-EXP-13 | V2 | D | Histoire et lignées | UX-EXP-11 | 1.5 | [IMP-092](03-enrichissements-ios.md#imp-092) | À faire |
| MOB-EXP-14 | V2 | D | Découverte personnalisée | UX-APP-03 | 1.4 | [IMP-091](03-enrichissements-ios.md#imp-091) | À faire |
| MOB-EXP-15 | V3 | D | Destinations et voyage multi-parcs | UX-TRIP-06 | 2.3 | [IMP-114](04-ecosysteme.md#imp-114) | À faire |
| MOB-OFF-01 | P | D | Catalogue de packs | UX-OFF-01 | 0.2 | [IMP-016](01-pilote.md#imp-016) | À faire |
| MOB-OFF-02 | P | D | Choisir un pack | UX-OFF-02 | 0.2 | [IMP-020](01-pilote.md#imp-020) | À faire |
| MOB-OFF-03 | P | D | Téléchargement durable | UX-OFF-03 | 0.2 | [IMP-018](01-pilote.md#imp-018) | À faire |
| MOB-OFF-04 | P | L | Installation atomique | UX-OFF-03 | 0.2 | [IMP-019](01-pilote.md#imp-019) | À faire |
| MOB-OFF-05 | P | L | Lecture locale essentielle | UX-EXP-04 | 0.2 | [IMP-017](01-pilote.md#imp-017) | À faire |
| MOB-OFF-06 | P | D | Fraîcheur et invalidation | UX-SYS-01 | 0.2 | [IMP-020](01-pilote.md#imp-020) | À faire |
| MOB-OFF-07 | P | L | Gestion du stockage | UX-OFF-04 | 0.2 | [IMP-020](01-pilote.md#imp-020) | À faire |
| MOB-OFF-08 | V1 | D | Mises à jour de packs | UX-OFF-03 | 0.6 | [IMP-039](02-android-v1.md#imp-039) | À faire |
| MOB-OFF-09 | V1 | D | État de disponibilité | UX-EXP-04 | 0.6 | [IMP-039](02-android-v1.md#imp-039) | À faire |
| MOB-OFF-10 | V2 | D | Préchargement intelligent | UX-OFF-05 | 1.1 | [IMP-072](03-enrichissements-ios.md#imp-072) | À faire |
| MOB-OFF-11 | V2 | L | Export/import local contrôlé | UX-ME-09 | 1.5 | [IMP-094](03-enrichissements-ios.md#imp-094) | À faire |
| MOB-MAP-01 | P | L | Carte native de parc | UX-VIS-02 | 0.3 | [IMP-023](01-pilote.md#imp-023) | À faire |
| MOB-MAP-02 | P | L | Points d'intérêt | UX-VIS-02 | 0.3 | [IMP-023](01-pilote.md#imp-023) | À faire |
| MOB-MAP-03 | P | L | Position au premier plan | UX-VIS-03 | 0.3 | [IMP-024](01-pilote.md#imp-024) | À faire |
| MOB-MAP-04 | P | L | Direction et distance | UX-VIS-04 | 0.3 | [IMP-024](01-pilote.md#imp-024) | À faire |
| MOB-MAP-05 | P | L | Plan officiel du parc | UX-VIS-05 | 0.3 | [IMP-025](01-pilote.md#imp-025) | À faire |
| MOB-MAP-06 | V1 | L | Recherche sur carte | UX-VIS-06 | 0.6 | [IMP-038](02-android-v1.md#imp-038) | À faire |
| MOB-MAP-07 | V1 | L | Repères personnels | UX-VIS-07 | 0.6 | [IMP-038](02-android-v1.md#imp-038) | À faire |
| MOB-MAP-08 | V2 | D | Géoréférencement de plans | UX-VIS-05 | 1.3 | [IMP-082](03-enrichissements-ios.md#imp-082) | À faire |
| MOB-MAP-09 | V2 | L | Itinéraire piéton interne | UX-VIS-08 | 1.3 | [IMP-084](03-enrichissements-ios.md#imp-084) | À faire |
| MOB-MAP-10 | V2 | D | Itinéraire adapté | UX-VIS-08 | 1.3 | [IMP-084](03-enrichissements-ios.md#imp-084) | À faire |
| MOB-MAP-11 | V2 | D | Détection du parc | UX-VIS-01 | 1.3 | [IMP-081](03-enrichissements-ios.md#imp-081) | À faire |
| MOB-MAP-12 | V3 | D | Geofencing opt-in | UX-NAT-02 | 2.2 | [IMP-110](04-ecosysteme.md#imp-110) | À faire |
| MOB-MAP-13 | LAB | D | Indoor et position avancée | UX-LAB-03 | LAB | [IMP-125](05-laboratoire.md#imp-125) | Conditionnel |
| MOB-PRE-01 | V1 | D | Collections de préparation | UX-COL-01 | 0.9 | [IMP-056](02-android-v1.md#imp-056) | À faire |
| MOB-PRE-02 | V1 | L | Checklist personnelle | UX-TRIP-02 | 0.9 | [IMP-057](02-android-v1.md#imp-057) | À faire |
| MOB-PRE-03 | V1 | D | Liste des envies du parc | UX-TRIP-02 | 0.9 | [IMP-057](02-android-v1.md#imp-057) | À faire |
| MOB-PRE-04 | V1 | D | Voyages existants en lecture | UX-TRIP-01 | 0.9 | [IMP-058](02-android-v1.md#imp-058) | À faire |
| MOB-PRE-05 | V2 | O | Park Fit individuel | UX-FIT-01 | 1.1 | [IMP-067](03-enrichissements-ios.md#imp-067) | À faire |
| MOB-PRE-06 | V2 | O | Park Fit groupe et comparaison | UX-FIT-02 | 1.1 | [IMP-067](03-enrichissements-ios.md#imp-067) | À faire |
| MOB-PRE-07 | V2 | D | Calendrier et dates possibles | UX-TRIP-03 | 1.1 | [IMP-068](03-enrichissements-ios.md#imp-068) | À faire |
| MOB-PRE-08 | V2 | L | Budget prévisionnel | UX-TRIP-03 | 1.1 | [IMP-068](03-enrichissements-ios.md#imp-068) | À faire |
| MOB-PRE-09 | V2 | D | Éditer un voyage | UX-TRIP-04 | 1.1 | [IMP-070](03-enrichissements-ios.md#imp-070) | À faire |
| MOB-PRE-10 | V2 | O | Coordination avant départ | UX-TRIP-05 | 1.1 | [IMP-070](03-enrichissements-ios.md#imp-070) | À faire |
| MOB-PRE-11 | V2 | D | Transition planifié → visite | UX-TRIP-01 | 1.1 | [IMP-071](03-enrichissements-ios.md#imp-071) | À faire |
| MOB-PRE-12 | V2 | L | Rappels personnels | UX-NAT-01 | 1.1 | [IMP-068](03-enrichissements-ios.md#imp-068) | À faire |
| MOB-PRE-13 | V3 | D | Circuit multi-parcs | UX-TRIP-06 | 2.3 | [IMP-114](04-ecosysteme.md#imp-114) | À faire |
| MOB-VIS-01 | P | L | Démarrer une visite | UX-VIS-01 | 0.4 | [IMP-027](01-pilote.md#imp-027) | À faire |
| MOB-VIS-02 | P | L | Tableau de bord terrain | UX-VIS-09 | 0.4 | [IMP-028](01-pilote.md#imp-028) | À faire |
| MOB-VIS-03 | P | L | Enregistrer un tour | UX-VIS-04 | 0.4 | [IMP-029](01-pilote.md#imp-029) | À faire |
| MOB-VIS-04 | P | L | Marquer une expérience | UX-VIS-04 | 0.4 | [IMP-030](01-pilote.md#imp-030) | À faire |
| MOB-VIS-05 | P | L | Journal de la journée | UX-VIS-11 | 0.4 | [IMP-030](01-pilote.md#imp-030) | À faire |
| MOB-VIS-06 | P | L | Fin, pause et reprise | UX-VIS-12 | 0.4 | [IMP-031](01-pilote.md#imp-031) | À faire |
| MOB-VIS-07 | P | L | Récapitulatif local | UX-VIS-13 | 0.4 | [IMP-031](01-pilote.md#imp-031) | À faire |
| MOB-VIS-08 | P | L | Restauration et protection | UX-SYS-05 | 0.4 | [IMP-032](01-pilote.md#imp-032) | À faire |
| MOB-VIS-09 | V1 | D | Visite liée au compte | UX-ID-03 | 0.8 | [IMP-052](02-android-v1.md#imp-052) | À faire |
| MOB-VIS-10 | V1 | L | Vue du programme du jour | UX-VIS-10 | 0.9 | [IMP-058](02-android-v1.md#imp-058) | À faire |
| MOB-VIS-11 | V2 | L | Chronomètre de file personnel | UX-VIS-14 | 1.2 | [IMP-079](03-enrichissements-ios.md#imp-079) | À faire |
| MOB-VIS-12 | V2 | L | Journal enrichi | UX-VIS-11 | 1.2 | [IMP-079](03-enrichissements-ios.md#imp-079) | À faire |
| MOB-VIS-13 | V2 | D | Mode spectacles | UX-VIS-15 | 1.2 | [IMP-080](03-enrichissements-ios.md#imp-080) | À faire |
| MOB-VIS-14 | V2 | L | Mode économie de batterie | UX-ME-02 | 1.2 | [IMP-080](03-enrichissements-ios.md#imp-080) | À faire |
| MOB-VIS-15 | V3 | D | Session partagée | UX-GRP-01 | 2.2 | [IMP-107](04-ecosysteme.md#imp-107) | À faire |
| MOB-PASS-01 | P | L | Carnet anonyme local | UX-PASS-01 | 0.4 | [IMP-031](01-pilote.md#imp-031) | À faire |
| MOB-PASS-02 | V1 | D | Passeport du compte | UX-PASS-01 | 0.8 | [IMP-051](02-android-v1.md#imp-051) | À faire |
| MOB-PASS-03 | V1 | D | Enregistrement rétrospectif | UX-PASS-02 | 0.8 | [IMP-053](02-android-v1.md#imp-053) | À faire |
| MOB-PASS-04 | V1 | D | Occurrences multiples | UX-PASS-03 | 0.8 | [IMP-053](02-android-v1.md#imp-053) | À faire |
| MOB-PASS-05 | V1 | D | Évaluation temporelle | UX-PASS-04 | 0.8 | [IMP-054](02-android-v1.md#imp-054) | À faire |
| MOB-PASS-06 | V1 | D | Préférence globale | UX-PASS-04 | 0.8 | [IMP-054](02-android-v1.md#imp-054) | À faire |
| MOB-PASS-07 | V1 | D | Statistiques essentielles | UX-PASS-05 | 0.8 | [IMP-055](02-android-v1.md#imp-055) | À faire |
| MOB-PASS-08 | V2 | D | Statistiques avancées | UX-PASS-05 | 1.5 | [IMP-093](03-enrichissements-ios.md#imp-093) | À faire |
| MOB-PASS-09 | V2 | D | Collection de passionné | UX-PASS-06 | 1.5 | [IMP-093](03-enrichissements-ios.md#imp-093) | À faire |
| MOB-PASS-10 | V2 | D | Contexte historique | UX-EXP-11 | 1.5 | [IMP-092](03-enrichissements-ios.md#imp-092) | À faire |
| MOB-PASS-11 | V2 | O | Export du carnet | UX-PASS-07 | 1.5 | [IMP-094](03-enrichissements-ios.md#imp-094) | À faire |
| MOB-PASS-12 | V2 | L | Souvenirs privés | UX-PASS-08 | 1.5 | [IMP-095](03-enrichissements-ios.md#imp-095) | À faire |
| MOB-PASS-13 | V3 | D | Sauvegarde des souvenirs | UX-PASS-08 | 2.3 | [IMP-112](04-ecosysteme.md#imp-112) | À faire |
| MOB-PASS-14 | V3 | D | Import historique externe | UX-PASS-09 | 2.3 | [IMP-113](04-ecosysteme.md#imp-113) | À faire |
| MOB-PASS-15 | V3 | D | Objectifs et badges personnels | UX-PASS-06 | 2.2 | [IMP-111](04-ecosysteme.md#imp-111) | À faire |
| MOB-LIVE-01 | V2 | D | État live du parc | UX-LIVE-01 | 1.2 | [IMP-074](03-enrichissements-ios.md#imp-074) | À faire |
| MOB-LIVE-02 | V2 | D | Temps d'attente actuels | UX-LIVE-01 | 1.2 | [IMP-074](03-enrichissements-ios.md#imp-074) | À faire |
| MOB-LIVE-03 | V2 | D | Alertes temporaires | UX-LIVE-01 | 1.2 | [IMP-074](03-enrichissements-ios.md#imp-074) | À faire |
| MOB-LIVE-04 | V2 | O | Historique et tendances | UX-LIVE-02 | 1.2 | [IMP-075](03-enrichissements-ios.md#imp-075) | À faire |
| MOB-LIVE-05 | V2 | O | Prévision conditionnelle | UX-LIVE-02 | 1.2 | [IMP-075](03-enrichissements-ios.md#imp-075) | À faire |
| MOB-LIVE-06 | V2 | D | Météo contextuelle | UX-LIVE-03 | 1.2 | [IMP-076](03-enrichissements-ios.md#imp-076) | À faire |
| MOB-LIVE-07 | V2 | L | Boussole des envies locale | UX-LIVE-04 | 1.2 | [IMP-077](03-enrichissements-ios.md#imp-077) | À faire |
| MOB-LIVE-08 | V2 | D | Que faire maintenant ? | UX-LIVE-04 | 1.2 | [IMP-078](03-enrichissements-ios.md#imp-078) | À faire |
| MOB-LIVE-09 | V2 | D | Alertes de disponibilité | UX-NOT-01 | 1.4 | [IMP-090](03-enrichissements-ios.md#imp-090) | À faire |
| MOB-LIVE-10 | V3 | D | Contribution attente personnelle | UX-DATA-02 | 2.1 | [IMP-104](04-ecosysteme.md#imp-104) | À faire |
| MOB-LIVE-11 | V3 | O | Affluence contextualisée | UX-LIVE-02 | 2.1 | [IMP-105](04-ecosysteme.md#imp-105) | À faire |
| MOB-LIVE-12 | LAB | D | Optimisation multi-objectifs | UX-LAB-05 | LAB | [IMP-120](05-laboratoire.md#imp-120) | Conditionnel |
| MOB-FAM-01 | V1 | L | Filtres pratiques | UX-VIS-06 | 0.6 | [IMP-038](02-android-v1.md#imp-038) | À faire |
| MOB-FAM-02 | V1 | L | Restrictions des attractions | UX-EXP-06 | 0.6 | [IMP-037](02-android-v1.md#imp-037) | À faire |
| MOB-FAM-03 | V2 | D | Profils de groupe privés | UX-FIT-02 | 1.1 | [IMP-067](03-enrichissements-ios.md#imp-067) | À faire |
| MOB-FAM-04 | V2 | L | Mode journée tranquille | UX-LIVE-04 | 1.2 | [IMP-077](03-enrichissements-ios.md#imp-077) | À faire |
| MOB-FAM-05 | V2 | L | Points de rendez-vous | UX-GRP-02 | 1.3 | [IMP-085](03-enrichissements-ios.md#imp-085) | À faire |
| MOB-FAM-06 | V2 | D | Programme partagé | UX-TRIP-05 | 1.1 | [IMP-070](03-enrichissements-ios.md#imp-070) | À faire |
| MOB-FAM-07 | V3 | D | Présence de groupe volontaire | UX-GRP-03 | 2.2 | [IMP-108](04-ecosysteme.md#imp-108) | À faire |
| MOB-FAM-08 | V3 | O | Localisation temporaire entre adultes consentants | UX-GRP-03 | 2.2 | [IMP-109](04-ecosysteme.md#imp-109) | À faire |
| MOB-FAM-09 | V3 | D | Suggestions de compromis | UX-LIVE-04 | 2.2 | [IMP-108](04-ecosysteme.md#imp-108) | À faire |
| MOB-FAM-10 | LAB | D | Partenariat accessibilité | UX-LAB-04 | LAB | [IMP-127](05-laboratoire.md#imp-127) | Conditionnel |
| MOB-WATCH-01 | V1 | D | Favoris | UX-COL-01 | 0.9 | [IMP-056](02-android-v1.md#imp-056) | À faire |
| MOB-WATCH-02 | V1 | D | À visiter | UX-COL-01 | 0.9 | [IMP-056](02-android-v1.md#imp-056) | À faire |
| MOB-WATCH-03 | V1 | D | Classements personnels | UX-EXP-08 | 0.8 | [IMP-054](02-android-v1.md#imp-054) | À faire |
| MOB-WATCH-04 | V2 | D | Surveillances | UX-COL-02 | 1.4 | [IMP-087](03-enrichissements-ios.md#imp-087) | À faire |
| MOB-WATCH-05 | V2 | D | Centre de notifications | UX-NOT-01 | 1.4 | [IMP-087](03-enrichissements-ios.md#imp-087) | À faire |
| MOB-WATCH-06 | V2 | D | Radar des nouveautés | UX-EXP-10 | 1.4 | [IMP-086](03-enrichissements-ios.md#imp-086) | À faire |
| MOB-WATCH-07 | V2 | D | Carte de progression | UX-PASS-06 | 1.5 | [IMP-093](03-enrichissements-ios.md#imp-093) | À faire |
| MOB-WATCH-08 | V2 | L | Collections thématiques | UX-COL-03 | 1.4 | [IMP-091](03-enrichissements-ios.md#imp-091) | À faire |
| MOB-WATCH-09 | V3 | D | Calendrier personnel | UX-TRIP-06 | 2.3 | [IMP-114](04-ecosysteme.md#imp-114) | À faire |
| MOB-WATCH-10 | V3 | D | Découvertes récurrentes | UX-NOT-02 | 2.3 | [IMP-115](04-ecosysteme.md#imp-115) | À faire |
| MOB-SHARE-01 | V1 | D | Partage système de fiche | UX-SYS-03 | 0.6 | [IMP-040](02-android-v1.md#imp-040) | À faire |
| MOB-SHARE-02 | V2 | O | Récapitulatif partageable | UX-SHR-01 | 1.5 | [IMP-096](03-enrichissements-ios.md#imp-096) | À faire |
| MOB-SHARE-03 | V2 | O | Classements et comparaison consentie | UX-SHR-02 | 1.5 | [IMP-096](03-enrichissements-ios.md#imp-096) | À faire |
| MOB-SHARE-04 | V2 | L | Carte souvenir locale | UX-SHR-01 | 1.5 | [IMP-095](03-enrichissements-ios.md#imp-095) | À faire |
| MOB-SHARE-05 | V3 | O | Commentaires et avis publics | UX-SHR-03 | 2.1 | [IMP-103](04-ecosysteme.md#imp-103) | À faire |
| MOB-SHARE-06 | V3 | O | Signalements communautaires | UX-DATA-03 | 2.1 | [IMP-102](04-ecosysteme.md#imp-102) | À faire |
| MOB-SHARE-07 | V3 | D | Cercles de passionnés | UX-GRP-01 | 2.2 | [IMP-107](04-ecosysteme.md#imp-107) | À faire |
| MOB-SHARE-08 | V3 | D | Défis découverte | UX-PASS-06 | 2.2 | [IMP-111](04-ecosysteme.md#imp-111) | À faire |
| MOB-SHARE-09 | LAB | O | Événements et rencontres | UX-LAB-04 | LAB | [IMP-129](05-laboratoire.md#imp-129) | Conditionnel |
| MOB-ID-01 | P | L | Identité locale anonyme | UX-APP-01 | 0.1 | [IMP-011](01-pilote.md#imp-011) | À faire |
| MOB-ID-02 | V1 | O | Inscription et connexion | UX-ID-01 | 0.7 | [IMP-043](02-android-v1.md#imp-043) | À faire |
| MOB-ID-03 | V1 | O | Identités externes | UX-ID-01 | 0.7 | [IMP-043](02-android-v1.md#imp-043) | À faire |
| MOB-ID-04 | V1 | D | Sessions et tokens | UX-ID-02 | 0.7 | [IMP-043](02-android-v1.md#imp-043) | À faire |
| MOB-ID-05 | V1 | D | Rattacher journal anonyme | UX-ID-03 | 0.8 | [IMP-052](02-android-v1.md#imp-052) | À faire |
| MOB-ID-06 | V1 | L | Isolation des comptes | UX-ID-02 | 0.7 | [IMP-044](02-android-v1.md#imp-044) | À faire |
| MOB-ID-07 | V1 | O | Gestion du profil | UX-ME-01 | 0.7 | [IMP-045](02-android-v1.md#imp-045) | À faire |
| MOB-ID-08 | V1 | D | Consentements et confidentialité | UX-ME-04 | 0.7 | [IMP-045](02-android-v1.md#imp-045) | À faire |
| MOB-ID-09 | V1 | O | Suppression de compte | UX-ME-05 | 0.9 | [IMP-060](02-android-v1.md#imp-060) | À faire |
| MOB-ID-10 | V1 | O | Export et droits utilisateur | UX-ME-05 | 0.9 | [IMP-060](02-android-v1.md#imp-060) | À faire |
| MOB-ID-11 | V2 | O | Appareils et révocation distante | UX-ID-02 | 1.6 | [IMP-097](03-enrichissements-ios.md#imp-097) | À faire |
| MOB-SYNC-01 | V1 | D | Outbox persistante | UX-SYNC-01 | 0.8 | [IMP-047](02-android-v1.md#imp-047) | À faire |
| MOB-SYNC-02 | V1 | D | Synchronisation bidirectionnelle | UX-SYNC-01 | 0.8 | [IMP-049](02-android-v1.md#imp-049) | À faire |
| MOB-SYNC-03 | V1 | D | État visible des changements | UX-SYNC-01 | 0.8 | [IMP-050](02-android-v1.md#imp-050) | À faire |
| MOB-SYNC-04 | V1 | D | Idempotence et ordre | UX-SYNC-01 | 0.8 | [IMP-048](02-android-v1.md#imp-048) | À faire |
| MOB-SYNC-05 | V1 | D | Conflits et suppressions | UX-SYNC-02 | 0.8 | [IMP-050](02-android-v1.md#imp-050) | À faire |
| MOB-SYNC-06 | V1 | D | Contrat de reprise | UX-SYNC-02 | 0.8 | [IMP-048](02-android-v1.md#imp-048) | À faire |
| MOB-SYNC-07 | V1 | L | Migrations et intégrité | UX-SYS-05 | 0.8 | [IMP-047](02-android-v1.md#imp-047) | À faire |
| MOB-SYNC-08 | V1 | D | Sync et changement de compte | UX-ID-02 | 0.7 | [IMP-044](02-android-v1.md#imp-044) | À faire |
| MOB-SYNC-09 | V2 | D | Sync voyages, listes et profils avancés | UX-SYNC-01 | 1.1 | [IMP-069](03-enrichissements-ios.md#imp-069) | À faire |
| MOB-SYNC-10 | V2 | D | Transfert d'appareil | UX-ME-09 | 1.5 | [IMP-094](03-enrichissements-ios.md#imp-094) | À faire |
| MOB-NOT-01 | V2 | D | Push de suivis | UX-NOT-02 | 1.4 | [IMP-089](03-enrichissements-ios.md#imp-089) | À faire |
| MOB-NOT-02 | V2 | L | Notifications locales | UX-NAT-01 | 1.1 | [IMP-068](03-enrichissements-ios.md#imp-068) | À faire |
| MOB-NOT-03 | V2 | D | Paramètres de fréquence | UX-NOT-02 | 1.4 | [IMP-089](03-enrichissements-ios.md#imp-089) | À faire |
| MOB-NOT-04 | V2 | D | Ouvrir la bonne destination | UX-SYS-03 | 1.4 | [IMP-089](03-enrichissements-ios.md#imp-089) | À faire |
| MOB-NOT-05 | V3 | D | Widget personnel | UX-NAT-03 | 2.3 | [IMP-115](04-ecosysteme.md#imp-115) | À faire |
| MOB-NOT-06 | LAB | D | Live Activity / notification persistante | UX-LAB-02 | LAB | [IMP-122](05-laboratoire.md#imp-122) | Conditionnel |
| MOB-NOT-07 | LAB | D | Wear OS / watchOS | UX-LAB-02 | LAB | [IMP-123](05-laboratoire.md#imp-123) | Conditionnel |
| MOB-NOT-08 | LAB | D | QR/NFC volontaire | UX-LAB-02 | LAB | [IMP-126](05-laboratoire.md#imp-126) | Conditionnel |
| MOB-DATA-01 | V1 | D | Signaler une erreur de catalogue | UX-DATA-01 | 0.9 | [IMP-059](02-android-v1.md#imp-059) | À faire |
| MOB-DATA-02 | V2 | O | Signalement structuré de terrain | UX-DATA-02 | 1.6 | [IMP-098](03-enrichissements-ios.md#imp-098) | À faire |
| MOB-DATA-03 | V3 | D | Mode Terrain éditorial natif | UX-DATA-04 | 2.1 | [IMP-106](04-ecosysteme.md#imp-106) | À faire |
| MOB-DATA-04 | V3 | O | Modération et réputation | UX-DATA-03 | 2.1 | [IMP-102](04-ecosysteme.md#imp-102) | À faire |
| MOB-DATA-05 | V3 | D | Readiness mobile administrable | UX-DATA-04 | 2.1 | [IMP-106](04-ecosysteme.md#imp-106) | À faire |
| MOB-DATA-06 | LAB | O | Portail partenaires | UX-LAB-04 | LAB | [IMP-128](05-laboratoire.md#imp-128) | Conditionnel |
| MOB-DATA-07 | LAB | D | Activités partenaires / QR | UX-LAB-04 | LAB | [IMP-126](05-laboratoire.md#imp-126) | Conditionnel |
| MOB-DATA-08 | LAB | O | Média propriétaire | UX-LAB-04 | LAB | [IMP-130](05-laboratoire.md#imp-130) | Conditionnel |
| MOB-OPS-01 | P | L | Performance appareil | UX-OPS-01 | 0.1 | [IMP-013](01-pilote.md#imp-013) | À faire |
| MOB-OPS-02 | P | D | Charge API et stockage | UX-OPS-01 | 0.2 | [IMP-015](01-pilote.md#imp-015) | À faire |
| MOB-OPS-03 | P | L | Tests offline et erreurs | UX-OPS-01 | 0.4 | [IMP-032](01-pilote.md#imp-032) | À faire |
| MOB-OPS-04 | P | D | Observabilité privée | UX-OPS-01 | 0.1 | [IMP-013](01-pilote.md#imp-013) | À faire |
| MOB-OPS-05 | P | D | Distribution Android et préparation iOS | UX-OPS-01 | 0.1 | [IMP-008](01-pilote.md#imp-008) | À faire |
| MOB-OPS-06 | V1 | D | Internationalisation | UX-ME-02 | 0.9 | [IMP-062](02-android-v1.md#imp-062) | À faire |
| MOB-OPS-07 | V1 | L | Sécurité applicative | UX-SYS-04 | 0.9 | [IMP-064](02-android-v1.md#imp-064) | À faire |
| MOB-OPS-08 | V1 | D | Conformité et stores | UX-ME-04 | 1.0 | [IMP-065](02-android-v1.md#imp-065) | À faire |
| MOB-OPS-09 | V1 | D | Support et incidents | UX-ME-03 | 0.9 | [IMP-061](02-android-v1.md#imp-061) | À faire |
| MOB-OPS-10 | V1 | D | Readiness multi-parcs | UX-OFF-01 | 0.9 | [IMP-063](02-android-v1.md#imp-063) | À faire |
| MOB-OPS-11 | V1 | O | Bêta et publication Android | UX-OPS-01 | 1.0 | [IMP-066](02-android-v1.md#imp-066) | À faire |
| MOB-OPS-12 | V2 | O | Publication iOS | UX-OPS-01 | 1.7 | [IMP-101](03-enrichissements-ios.md#imp-101) | À faire |
| MOB-OPS-13 | V3 | D | Modèle économique éventuel | UX-LAB-04 | 2.3 | [IMP-116](04-ecosysteme.md#imp-116) | À faire |
| MOB-LAB-01 | LAB | L | Park Rewind | UX-EXP-11 | LAB | [IMP-118](05-laboratoire.md#imp-118) | Conditionnel |
| MOB-LAB-02 | LAB | L | Carte souvenir évolutive | UX-PASS-06 | LAB | [IMP-118](05-laboratoire.md#imp-118) | Conditionnel |
| MOB-LAB-03 | LAB | D | Park DNA | UX-PASS-06 | LAB | [IMP-119](05-laboratoire.md#imp-119) | Conditionnel |
| MOB-LAB-04 | LAB | D | Passeport universel enrichi | UX-PASS-06 | LAB | [IMP-119](05-laboratoire.md#imp-119) | Conditionnel |
| MOB-LAB-05 | LAB | L | Découverte immersive AR | UX-LAB-03 | LAB | [IMP-124](05-laboratoire.md#imp-124) | Conditionnel |
| MOB-LAB-06 | LAB | D | Assistant de scénarios déterministe | UX-LAB-05 | LAB | [IMP-120](05-laboratoire.md#imp-120) | Conditionnel |
| MOB-LAB-07 | LAB | O | Échange de données inter-applications | UX-LAB-04 | LAB | [IMP-128](05-laboratoire.md#imp-128) | Conditionnel |
| MOB-LAB-08 | LAB | D | Intégrations billeterie/passes | UX-LAB-04 | LAB | [IMP-131](05-laboratoire.md#imp-131) | Conditionnel |

## 2. UX → lots responsables

| UX | Surface | MOB principaux | Lots |
|---|---|---|---|
| UX-APP-01 | Première ouverture | MOB-APP-01, MOB-ID-01 | [IMP-011](01-pilote.md#imp-011) |
| UX-APP-02 | Accueil contextuel | MOB-APP-02 | [IMP-028](01-pilote.md#imp-028) |
| UX-APP-03 | Accueil personnalisé | MOB-APP-11, MOB-EXP-14 | [IMP-091](03-enrichissements-ios.md#imp-091) |
| UX-NAV-01 | Shell et navigation | MOB-APP-03 | [IMP-011](01-pilote.md#imp-011) |
| UX-EXP-01 | Catalogue et choix manuel | MOB-APP-04, MOB-EXP-01 | [IMP-022](01-pilote.md#imp-022) |
| UX-EXP-02 | Recherche et filtres | MOB-EXP-02 | [IMP-035](02-android-v1.md#imp-035) |
| UX-EXP-03 | Radar / carte monde | MOB-EXP-03 | [IMP-036](02-android-v1.md#imp-036) |
| UX-EXP-04 | Fiche parc | MOB-EXP-04, MOB-OFF-05, MOB-OFF-09 | [IMP-022](01-pilote.md#imp-022), [IMP-017](01-pilote.md#imp-017), [IMP-039](02-android-v1.md#imp-039) |
| UX-EXP-05 | Fiche attraction isolée | MOB-EXP-05 | [IMP-035](02-android-v1.md#imp-035) |
| UX-EXP-06 | Fiche élément terrain | MOB-EXP-06, MOB-EXP-09, MOB-FAM-02 | [IMP-022](01-pilote.md#imp-022), [IMP-037](02-android-v1.md#imp-037) |
| UX-EXP-07 | Informations pratiques | MOB-EXP-07, MOB-EXP-08 | [IMP-037](02-android-v1.md#imp-037) |
| UX-EXP-08 | Classements | MOB-EXP-10, MOB-WATCH-03 | [IMP-040](02-android-v1.md#imp-040), [IMP-054](02-android-v1.md#imp-054) |
| UX-EXP-09 | Galerie média | MOB-EXP-11 | [IMP-086](03-enrichissements-ios.md#imp-086) |
| UX-EXP-10 | Actualités et nouveautés | MOB-EXP-12, MOB-WATCH-06 | [IMP-086](03-enrichissements-ios.md#imp-086) |
| UX-EXP-11 | Histoire et Park Rewind | MOB-EXP-13, MOB-PASS-10, MOB-LAB-01 | [IMP-092](03-enrichissements-ios.md#imp-092), [IMP-118](05-laboratoire.md#imp-118) |
| UX-OFF-01 | Packs disponibles | MOB-OFF-01, MOB-OPS-10 | [IMP-016](01-pilote.md#imp-016), [IMP-063](02-android-v1.md#imp-063) |
| UX-OFF-02 | Configurer téléchargement | MOB-OFF-02 | [IMP-020](01-pilote.md#imp-020) |
| UX-OFF-03 | Téléchargement et mise à jour | MOB-OFF-03, MOB-OFF-04, MOB-OFF-08 | [IMP-018](01-pilote.md#imp-018), [IMP-019](01-pilote.md#imp-019), [IMP-039](02-android-v1.md#imp-039) |
| UX-OFF-04 | Stockage et packs installés | MOB-OFF-07 | [IMP-020](01-pilote.md#imp-020) |
| UX-OFF-05 | Préchargement intelligent | MOB-OFF-10 | [IMP-072](03-enrichissements-ios.md#imp-072) |
| UX-VIS-01 | Choisir et démarrer | MOB-MAP-11, MOB-VIS-01 | [IMP-081](03-enrichissements-ios.md#imp-081), [IMP-027](01-pilote.md#imp-027) |
| UX-VIS-02 | Carte terrain | MOB-MAP-01, MOB-MAP-02 | [IMP-023](01-pilote.md#imp-023) |
| UX-VIS-03 | Localisation et précision | MOB-MAP-03 | [IMP-024](01-pilote.md#imp-024) |
| UX-VIS-04 | Fiche rapide et enregistrement | MOB-MAP-04, MOB-VIS-03, MOB-VIS-04 | [IMP-024](01-pilote.md#imp-024), [IMP-029](01-pilote.md#imp-029), [IMP-030](01-pilote.md#imp-030) |
| UX-VIS-05 | Plan officiel | MOB-MAP-05, MOB-MAP-08 | [IMP-025](01-pilote.md#imp-025), [IMP-082](03-enrichissements-ios.md#imp-082) |
| UX-VIS-06 | Liste terrain et filtres pratiques | MOB-MAP-06, MOB-FAM-01 | [IMP-038](02-android-v1.md#imp-038) |
| UX-VIS-07 | Repères personnels | MOB-MAP-07 | [IMP-038](02-android-v1.md#imp-038) |
| UX-VIS-08 | Itinéraire et variantes | MOB-MAP-09, MOB-MAP-10 | [IMP-084](03-enrichissements-ios.md#imp-084) |
| UX-VIS-09 | Tableau de bord / session | MOB-VIS-02 | [IMP-028](01-pilote.md#imp-028) |
| UX-VIS-10 | À faire / programme du jour | MOB-VIS-10 | [IMP-058](02-android-v1.md#imp-058) |
| UX-VIS-11 | Journal en cours | MOB-VIS-05, MOB-VIS-12 | [IMP-030](01-pilote.md#imp-030), [IMP-079](03-enrichissements-ios.md#imp-079) |
| UX-VIS-12 | Pause / fin / reprise | MOB-VIS-06 | [IMP-031](01-pilote.md#imp-031) |
| UX-VIS-13 | Récapitulatif de visite | MOB-VIS-07 | [IMP-031](01-pilote.md#imp-031) |
| UX-VIS-14 | Chronomètre de file | MOB-VIS-11 | [IMP-079](03-enrichissements-ios.md#imp-079) |
| UX-VIS-15 | Spectacles et séances | MOB-VIS-13 | [IMP-080](03-enrichissements-ios.md#imp-080) |
| UX-TRIP-01 | Voyages et détail du jour | MOB-PRE-04, MOB-PRE-11 | [IMP-058](02-android-v1.md#imp-058), [IMP-071](03-enrichissements-ios.md#imp-071) |
| UX-TRIP-02 | Checklist et envies | MOB-PRE-02, MOB-PRE-03 | [IMP-057](02-android-v1.md#imp-057) |
| UX-TRIP-03 | Dates et budget | MOB-PRE-07, MOB-PRE-08 | [IMP-068](03-enrichissements-ios.md#imp-068) |
| UX-TRIP-04 | Éditeur voyage | MOB-PRE-09 | [IMP-070](03-enrichissements-ios.md#imp-070) |
| UX-TRIP-05 | Participants et préférences | MOB-PRE-10, MOB-FAM-06 | [IMP-070](03-enrichissements-ios.md#imp-070) |
| UX-TRIP-06 | Circuits et calendrier | MOB-EXP-15, MOB-PRE-13, MOB-WATCH-09 | [IMP-114](04-ecosysteme.md#imp-114) |
| UX-FIT-01 | Park Fit individuel | MOB-PRE-05 | [IMP-067](03-enrichissements-ios.md#imp-067) |
| UX-FIT-02 | Groupe et comparaison | MOB-PRE-06, MOB-FAM-03 | [IMP-067](03-enrichissements-ios.md#imp-067) |
| UX-PASS-01 | Carnet de visites | MOB-PASS-01, MOB-PASS-02 | [IMP-031](01-pilote.md#imp-031), [IMP-051](02-android-v1.md#imp-051) |
| UX-PASS-02 | Ajouter une visite passée | MOB-PASS-03 | [IMP-053](02-android-v1.md#imp-053) |
| UX-PASS-03 | Détail et édition des occurrences | MOB-PASS-04 | [IMP-053](02-android-v1.md#imp-053) |
| UX-PASS-04 | Évaluations et préférences globales | MOB-PASS-05, MOB-PASS-06 | [IMP-054](02-android-v1.md#imp-054) |
| UX-PASS-05 | Statistiques | MOB-PASS-07, MOB-PASS-08 | [IMP-055](02-android-v1.md#imp-055), [IMP-093](03-enrichissements-ios.md#imp-093) |
| UX-PASS-06 | Atlas, collections et objectifs | MOB-PASS-09, MOB-PASS-15, MOB-WATCH-07, MOB-SHARE-08, MOB-LAB-02, MOB-LAB-03, MOB-LAB-04 | [IMP-093](03-enrichissements-ios.md#imp-093), [IMP-111](04-ecosysteme.md#imp-111), [IMP-118](05-laboratoire.md#imp-118), [IMP-119](05-laboratoire.md#imp-119) |
| UX-PASS-07 | Exporter le carnet | MOB-PASS-11 | [IMP-094](03-enrichissements-ios.md#imp-094) |
| UX-PASS-08 | Souvenirs privés | MOB-PASS-12, MOB-PASS-13 | [IMP-095](03-enrichissements-ios.md#imp-095), [IMP-112](04-ecosysteme.md#imp-112) |
| UX-PASS-09 | Import historique externe | MOB-PASS-14 | [IMP-113](04-ecosysteme.md#imp-113) |
| UX-COL-01 | Favoris et à visiter | MOB-PRE-01, MOB-WATCH-01, MOB-WATCH-02 | [IMP-056](02-android-v1.md#imp-056) |
| UX-COL-02 | Surveillances | MOB-WATCH-04 | [IMP-087](03-enrichissements-ios.md#imp-087) |
| UX-COL-03 | Collections thématiques | MOB-WATCH-08 | [IMP-091](03-enrichissements-ios.md#imp-091) |
| UX-LIVE-01 | État live et attentes | MOB-LIVE-01, MOB-LIVE-02, MOB-LIVE-03 | [IMP-074](03-enrichissements-ios.md#imp-074) |
| UX-LIVE-02 | Historique et prévision | MOB-LIVE-04, MOB-LIVE-05, MOB-LIVE-11 | [IMP-075](03-enrichissements-ios.md#imp-075), [IMP-105](04-ecosysteme.md#imp-105) |
| UX-LIVE-03 | Météo contextuelle | MOB-LIVE-06 | [IMP-076](03-enrichissements-ios.md#imp-076) |
| UX-LIVE-04 | Boussole des envies | MOB-LIVE-07, MOB-LIVE-08, MOB-FAM-04, MOB-FAM-09 | [IMP-077](03-enrichissements-ios.md#imp-077), [IMP-078](03-enrichissements-ios.md#imp-078), [IMP-108](04-ecosysteme.md#imp-108) |
| UX-GRP-01 | Groupe et session partagée | MOB-VIS-15, MOB-SHARE-07 | [IMP-107](04-ecosysteme.md#imp-107) |
| UX-GRP-02 | Rendez-vous | MOB-FAM-05 | [IMP-085](03-enrichissements-ios.md#imp-085) |
| UX-GRP-03 | Présence et partage temporaire | MOB-FAM-07, MOB-FAM-08 | [IMP-108](04-ecosysteme.md#imp-108), [IMP-109](04-ecosysteme.md#imp-109) |
| UX-SHR-01 | Aperçu de partage et carte souvenir | MOB-SHARE-02, MOB-SHARE-04 | [IMP-096](03-enrichissements-ios.md#imp-096), [IMP-095](03-enrichissements-ios.md#imp-095) |
| UX-SHR-02 | Classements et comparaison consentie | MOB-SHARE-03 | [IMP-096](03-enrichissements-ios.md#imp-096) |
| UX-SHR-03 | Commentaires et communauté | MOB-SHARE-05 | [IMP-103](04-ecosysteme.md#imp-103) |
| UX-ID-01 | Connexion et inscription | MOB-ID-02, MOB-ID-03 | [IMP-043](02-android-v1.md#imp-043) |
| UX-ID-02 | Session, changement de compte, appareils | MOB-ID-04, MOB-ID-06, MOB-ID-11, MOB-SYNC-08 | [IMP-043](02-android-v1.md#imp-043), [IMP-044](02-android-v1.md#imp-044), [IMP-097](03-enrichissements-ios.md#imp-097) |
| UX-ID-03 | Rattacher un carnet local | MOB-VIS-09, MOB-ID-05 | [IMP-052](02-android-v1.md#imp-052) |
| UX-SYNC-01 | Synchronisation | MOB-SYNC-01, MOB-SYNC-02, MOB-SYNC-03, MOB-SYNC-04, MOB-SYNC-09 | [IMP-047](02-android-v1.md#imp-047), [IMP-049](02-android-v1.md#imp-049), [IMP-050](02-android-v1.md#imp-050), [IMP-048](02-android-v1.md#imp-048), [IMP-069](03-enrichissements-ios.md#imp-069) |
| UX-SYNC-02 | Résoudre un conflit | MOB-SYNC-05, MOB-SYNC-06 | [IMP-050](02-android-v1.md#imp-050), [IMP-048](02-android-v1.md#imp-048) |
| UX-NOT-01 | Centre de notifications | MOB-LIVE-09, MOB-WATCH-05 | [IMP-090](03-enrichissements-ios.md#imp-090), [IMP-087](03-enrichissements-ios.md#imp-087) |
| UX-NOT-02 | Préférences notifications | MOB-WATCH-10, MOB-NOT-01, MOB-NOT-03 | [IMP-115](04-ecosysteme.md#imp-115), [IMP-089](03-enrichissements-ios.md#imp-089) |
| UX-NAT-01 | Rappels locaux | MOB-PRE-12, MOB-NOT-02 | [IMP-068](03-enrichissements-ios.md#imp-068) |
| UX-NAT-02 | Détection et geofencing | MOB-MAP-12 | [IMP-110](04-ecosysteme.md#imp-110) |
| UX-NAT-03 | Widgets et raccourcis | MOB-APP-12, MOB-NOT-05 | [IMP-121](05-laboratoire.md#imp-121), [IMP-115](04-ecosysteme.md#imp-115) |
| UX-ME-01 | Espace personnel et profil | MOB-ID-07 | [IMP-045](02-android-v1.md#imp-045) |
| UX-ME-02 | Réglages et langue | MOB-APP-07, MOB-VIS-14, MOB-OPS-06 | [IMP-045](02-android-v1.md#imp-045), [IMP-080](03-enrichissements-ios.md#imp-080), [IMP-062](02-android-v1.md#imp-062) |
| UX-ME-03 | Aide, version et incidents | MOB-APP-09, MOB-OPS-09 | [IMP-061](02-android-v1.md#imp-061) |
| UX-ME-04 | Confidentialité et permissions | MOB-ID-08, MOB-OPS-08 | [IMP-045](02-android-v1.md#imp-045), [IMP-065](02-android-v1.md#imp-065) |
| UX-ME-05 | Droits, export global, suppression | MOB-ID-09, MOB-ID-10 | [IMP-060](02-android-v1.md#imp-060) |
| UX-ME-09 | Sauvegarde et transfert | MOB-OFF-11, MOB-SYNC-10 | [IMP-094](03-enrichissements-ios.md#imp-094) |
| UX-DATA-01 | Signaler une erreur | MOB-DATA-01 | [IMP-059](02-android-v1.md#imp-059) |
| UX-DATA-02 | Signalement terrain et observation | MOB-LIVE-10, MOB-DATA-02 | [IMP-104](04-ecosysteme.md#imp-104), [IMP-098](03-enrichissements-ios.md#imp-098) |
| UX-DATA-03 | Signalements et modération | MOB-SHARE-06, MOB-DATA-04 | [IMP-102](04-ecosysteme.md#imp-102) |
| UX-DATA-04 | Mode terrain éditorial / readiness | MOB-DATA-03, MOB-DATA-05 | [IMP-106](04-ecosysteme.md#imp-106) |
| UX-SYS-01 | Réseau et fraîcheur | MOB-APP-05, MOB-OFF-06 | [IMP-012](01-pilote.md#imp-012), [IMP-020](01-pilote.md#imp-020) |
| UX-SYS-02 | Compatibilité / maintenance | MOB-APP-06 | [IMP-012](01-pilote.md#imp-012) |
| UX-SYS-03 | Liens et partage OS | MOB-APP-08, MOB-SHARE-01, MOB-NOT-04 | [IMP-026](01-pilote.md#imp-026), [IMP-040](02-android-v1.md#imp-040), [IMP-089](03-enrichissements-ios.md#imp-089) |
| UX-SYS-04 | Accessibilité et sécurité transverses | MOB-APP-10, MOB-OPS-07 | [IMP-010](01-pilote.md#imp-010), [IMP-064](02-android-v1.md#imp-064) |
| UX-SYS-05 | Restauration et intégrité | MOB-VIS-08, MOB-SYNC-07 | [IMP-032](01-pilote.md#imp-032), [IMP-047](02-android-v1.md#imp-047) |
| UX-OPS-01 | Gates et recette produit | MOB-OPS-01, MOB-OPS-02, MOB-OPS-03, MOB-OPS-04, MOB-OPS-05, MOB-OPS-11, MOB-OPS-12 | [IMP-013](01-pilote.md#imp-013), [IMP-015](01-pilote.md#imp-015), [IMP-032](01-pilote.md#imp-032), [IMP-008](01-pilote.md#imp-008), [IMP-066](02-android-v1.md#imp-066), [IMP-101](03-enrichissements-ios.md#imp-101) |
| UX-LAB-02 | Montres, live activity et QR/NFC | MOB-NOT-06, MOB-NOT-07, MOB-NOT-08 | [IMP-122](05-laboratoire.md#imp-122), [IMP-123](05-laboratoire.md#imp-123), [IMP-126](05-laboratoire.md#imp-126) |
| UX-LAB-03 | Indoor / AR | MOB-MAP-13, MOB-LAB-05 | [IMP-125](05-laboratoire.md#imp-125), [IMP-124](05-laboratoire.md#imp-124) |
| UX-LAB-04 | Partenariats et services avancés | MOB-FAM-10, MOB-SHARE-09, MOB-DATA-06, MOB-DATA-07, MOB-DATA-08, MOB-OPS-13, MOB-LAB-07, MOB-LAB-08 | [IMP-127](05-laboratoire.md#imp-127), [IMP-129](05-laboratoire.md#imp-129), [IMP-128](05-laboratoire.md#imp-128), [IMP-126](05-laboratoire.md#imp-126), [IMP-130](05-laboratoire.md#imp-130), [IMP-116](04-ecosysteme.md#imp-116), [IMP-131](05-laboratoire.md#imp-131) |
| UX-LAB-05 | Comparaison de scénarios | MOB-LIVE-12, MOB-LAB-06 | [IMP-120](05-laboratoire.md#imp-120) |

## 3. ECO → lots et gates

| ECO | Livrable source | Lots concernés |
|---|---|---|
| ECO-A00 | Charte produit, publics, non-objectifs, métriques et responsables | [IMP-001](01-pilote.md#imp-001), [IMP-007](01-pilote.md#imp-007) |
| ECO-A01 | Audit des données, précision, provenance, licences et parc pilote | [IMP-002](01-pilote.md#imp-002), [IMP-007](01-pilote.md#imp-007) |
| ECO-A02 | Spike KMP + CMP Android-first | [IMP-005](01-pilote.md#imp-005), [IMP-006](01-pilote.md#imp-006), [IMP-007](01-pilote.md#imp-007), [IMP-100](03-enrichissements-ios.md#imp-100) |
| ECO-A03 | ADR identité native | [IMP-003](01-pilote.md#imp-003), [IMP-007](01-pilote.md#imp-007) |
| ECO-A04 | ADR cartes et protocole offline | [IMP-003](01-pilote.md#imp-003), [IMP-006](01-pilote.md#imp-006), [IMP-007](01-pilote.md#imp-007) |
| ECO-A05 | Dossier vie privée, sécurité, stores et UGC | [IMP-003](01-pilote.md#imp-003), [IMP-007](01-pilote.md#imp-007), [IMP-062](02-android-v1.md#imp-062), [IMP-064](02-android-v1.md#imp-064), [IMP-065](02-android-v1.md#imp-065) |
| ECO-A06 | Stratégie CI, signature, distribution et versionnement | [IMP-004](01-pilote.md#imp-004), [IMP-005](01-pilote.md#imp-005), [IMP-007](01-pilote.md#imp-007), [IMP-008](01-pilote.md#imp-008), [IMP-065](02-android-v1.md#imp-065), [IMP-066](02-android-v1.md#imp-066), [IMP-100](03-enrichissements-ios.md#imp-100), [IMP-101](03-enrichissements-ios.md#imp-101) |
| ECO-A07 | Stratégie tests, feature flags, observabilité et budgets | [IMP-001](01-pilote.md#imp-001), [IMP-003](01-pilote.md#imp-003), [IMP-004](01-pilote.md#imp-004), [IMP-007](01-pilote.md#imp-007), [IMP-010](01-pilote.md#imp-010), [IMP-013](01-pilote.md#imp-013), [IMP-033](01-pilote.md#imp-033), [IMP-061](02-android-v1.md#imp-061), [IMP-062](02-android-v1.md#imp-062) |
| ECO-B01 | Gouvernance OpenAPI et test de compatibilité | [IMP-009](01-pilote.md#imp-009), [IMP-021](01-pilote.md#imp-021) |
| ECO-B02 | Capacités, compatibilité et bootstrap minimal | [IMP-012](01-pilote.md#imp-012), [IMP-016](01-pilote.md#imp-016), [IMP-021](01-pilote.md#imp-021), [IMP-061](02-android-v1.md#imp-061) |
| ECO-B03 | Format de pack, générateur, stockage et installateur atomique | [IMP-014](01-pilote.md#imp-014), [IMP-015](01-pilote.md#imp-015), [IMP-016](01-pilote.md#imp-016), [IMP-017](01-pilote.md#imp-017), [IMP-018](01-pilote.md#imp-018), [IMP-019](01-pilote.md#imp-019), [IMP-020](01-pilote.md#imp-020), [IMP-021](01-pilote.md#imp-021), [IMP-039](02-android-v1.md#imp-039), [IMP-072](03-enrichissements-ios.md#imp-072) |
| ECO-B04 | Données du parc pilote | [IMP-002](01-pilote.md#imp-002), [IMP-015](01-pilote.md#imp-015), [IMP-016](01-pilote.md#imp-016), [IMP-021](01-pilote.md#imp-021), [IMP-039](02-android-v1.md#imp-039), [IMP-063](02-android-v1.md#imp-063) |
| ECO-B05 | Skeleton mobile à frontières logiques | [IMP-008](01-pilote.md#imp-008), [IMP-010](01-pilote.md#imp-010), [IMP-011](01-pilote.md#imp-011), [IMP-021](01-pilote.md#imp-021) |
| ECO-B06 | Observabilité et mesures de référence | [IMP-013](01-pilote.md#imp-013), [IMP-021](01-pilote.md#imp-021), [IMP-032](01-pilote.md#imp-032), [IMP-034](01-pilote.md#imp-034) |
| ECO-C01 | Découverte et fiche natives du parc pilote | [IMP-011](01-pilote.md#imp-011), [IMP-022](01-pilote.md#imp-022), [IMP-028](01-pilote.md#imp-028), [IMP-034](01-pilote.md#imp-034) |
| ECO-C02 | Gestion utilisateur du pack hors ligne | [IMP-020](01-pilote.md#imp-020), [IMP-034](01-pilote.md#imp-034) |
| ECO-C03 | Carte, filtres et GPS au premier plan | [IMP-023](01-pilote.md#imp-023), [IMP-024](01-pilote.md#imp-024), [IMP-025](01-pilote.md#imp-025), [IMP-034](01-pilote.md#imp-034), [IMP-038](02-android-v1.md#imp-038) |
| ECO-C04 | Session de visite et journal local | [IMP-027](01-pilote.md#imp-027), [IMP-028](01-pilote.md#imp-028), [IMP-029](01-pilote.md#imp-029), [IMP-030](01-pilote.md#imp-030), [IMP-031](01-pilote.md#imp-031), [IMP-032](01-pilote.md#imp-032), [IMP-034](01-pilote.md#imp-034) |
| ECO-C05 | Android App Links et préparation des Universal Links | [IMP-026](01-pilote.md#imp-026), [IMP-034](01-pilote.md#imp-034), [IMP-100](03-enrichissements-ios.md#imp-100) |
| ECO-C06 | Bêta terrain instrumentée | [IMP-033](01-pilote.md#imp-033), [IMP-034](01-pilote.md#imp-034), [IMP-063](02-android-v1.md#imp-063), [IMP-066](02-android-v1.md#imp-066) |
| ECO-D01 | Authentification native | [IMP-041](02-android-v1.md#imp-041), [IMP-043](02-android-v1.md#imp-043), [IMP-064](02-android-v1.md#imp-064) |
| ECO-D02 | Sessions par appareil | [IMP-042](02-android-v1.md#imp-042), [IMP-043](02-android-v1.md#imp-043), [IMP-044](02-android-v1.md#imp-044), [IMP-064](02-android-v1.md#imp-064), [IMP-097](03-enrichissements-ios.md#imp-097) |
| ECO-D03 | Favoris et préparation de visite | [IMP-035](02-android-v1.md#imp-035), [IMP-037](02-android-v1.md#imp-037), [IMP-040](02-android-v1.md#imp-040), [IMP-056](02-android-v1.md#imp-056), [IMP-057](02-android-v1.md#imp-057), [IMP-058](02-android-v1.md#imp-058), [IMP-064](02-android-v1.md#imp-064), [IMP-068](03-enrichissements-ios.md#imp-068), [IMP-069](03-enrichissements-ios.md#imp-069), [IMP-070](03-enrichissements-ios.md#imp-070), [IMP-071](03-enrichissements-ios.md#imp-071) |
| ECO-D04 | Outbox et protocole de synchronisation | [IMP-046](02-android-v1.md#imp-046), [IMP-047](02-android-v1.md#imp-047), [IMP-048](02-android-v1.md#imp-048), [IMP-049](02-android-v1.md#imp-049), [IMP-050](02-android-v1.md#imp-050), [IMP-064](02-android-v1.md#imp-064), [IMP-069](03-enrichissements-ios.md#imp-069) |
| ECO-D05 | Carnet de parcs et visites synchronisées | [IMP-046](02-android-v1.md#imp-046), [IMP-051](02-android-v1.md#imp-051), [IMP-052](02-android-v1.md#imp-052), [IMP-053](02-android-v1.md#imp-053), [IMP-054](02-android-v1.md#imp-054), [IMP-055](02-android-v1.md#imp-055), [IMP-060](02-android-v1.md#imp-060), [IMP-064](02-android-v1.md#imp-064), [IMP-071](03-enrichissements-ios.md#imp-071), [IMP-094](03-enrichissements-ios.md#imp-094) |
| ECO-D06 | Cycle de vie des données personnelles | [IMP-044](02-android-v1.md#imp-044), [IMP-045](02-android-v1.md#imp-045), [IMP-060](02-android-v1.md#imp-060), [IMP-061](02-android-v1.md#imp-061), [IMP-062](02-android-v1.md#imp-062), [IMP-064](02-android-v1.md#imp-064), [IMP-065](02-android-v1.md#imp-065), [IMP-066](02-android-v1.md#imp-066), [IMP-094](03-enrichissements-ios.md#imp-094), [IMP-097](03-enrichissements-ios.md#imp-097), [IMP-101](03-enrichissements-ios.md#imp-101) |
| ECO-E01 | Modèle de provenance et fraîcheur | [IMP-073](03-enrichissements-ios.md#imp-073), [IMP-075](03-enrichissements-ios.md#imp-075), [IMP-099](03-enrichissements-ios.md#imp-099), [IMP-104](04-ecosysteme.md#imp-104), [IMP-105](04-ecosysteme.md#imp-105), [IMP-117](04-ecosysteme.md#imp-117) |
| ECO-E02 | Statuts et temps d’attente autorisés | [IMP-074](03-enrichissements-ios.md#imp-074), [IMP-075](03-enrichissements-ios.md#imp-075), [IMP-090](03-enrichissements-ios.md#imp-090), [IMP-099](03-enrichissements-ios.md#imp-099), [IMP-104](04-ecosysteme.md#imp-104), [IMP-105](04-ecosysteme.md#imp-105), [IMP-117](04-ecosysteme.md#imp-117) |
| ECO-E03 | « Que faire maintenant ? » explicable | [IMP-067](03-enrichissements-ios.md#imp-067), [IMP-077](03-enrichissements-ios.md#imp-077), [IMP-078](03-enrichissements-ios.md#imp-078), [IMP-079](03-enrichissements-ios.md#imp-079), [IMP-080](03-enrichissements-ios.md#imp-080), [IMP-099](03-enrichissements-ios.md#imp-099), [IMP-117](04-ecosysteme.md#imp-117), [IMP-120](05-laboratoire.md#imp-120) |
| ECO-E04 | Administration, modération et extension du Mode Terrain | [IMP-059](02-android-v1.md#imp-059), [IMP-098](03-enrichissements-ios.md#imp-098), [IMP-099](03-enrichissements-ios.md#imp-099), [IMP-102](04-ecosysteme.md#imp-102), [IMP-106](04-ecosysteme.md#imp-106), [IMP-117](04-ecosysteme.md#imp-117) |
| ECO-E05 | Push opt-in | [IMP-087](03-enrichissements-ios.md#imp-087), [IMP-088](03-enrichissements-ios.md#imp-088), [IMP-089](03-enrichissements-ios.md#imp-089), [IMP-090](03-enrichissements-ios.md#imp-090), [IMP-099](03-enrichissements-ios.md#imp-099), [IMP-117](04-ecosysteme.md#imp-117) |
| ECO-E06 | Détection du parc et geofencing borné | [IMP-081](03-enrichissements-ios.md#imp-081), [IMP-099](03-enrichissements-ios.md#imp-099), [IMP-110](04-ecosysteme.md#imp-110), [IMP-117](04-ecosysteme.md#imp-117) |
| ECO-E07 | Météo contextuelle | [IMP-076](03-enrichissements-ios.md#imp-076), [IMP-080](03-enrichissements-ios.md#imp-080), [IMP-099](03-enrichissements-ios.md#imp-099), [IMP-117](04-ecosysteme.md#imp-117) |
| ECO-E08 | Graphe piéton du parc pilote | [IMP-082](03-enrichissements-ios.md#imp-082), [IMP-083](03-enrichissements-ios.md#imp-083), [IMP-084](03-enrichissements-ios.md#imp-084), [IMP-099](03-enrichissements-ios.md#imp-099), [IMP-117](04-ecosysteme.md#imp-117) |
| ECO-F01 | Contributions terrain grand public et réputation | [IMP-102](04-ecosysteme.md#imp-102), [IMP-103](04-ecosysteme.md#imp-103), [IMP-104](04-ecosysteme.md#imp-104), [IMP-105](04-ecosysteme.md#imp-105), [IMP-106](04-ecosysteme.md#imp-106), [IMP-117](04-ecosysteme.md#imp-117), [IMP-129](05-laboratoire.md#imp-129) |
| ECO-F02 | Groupes de visite et localisation partagée | [IMP-085](03-enrichissements-ios.md#imp-085), [IMP-107](04-ecosysteme.md#imp-107), [IMP-108](04-ecosysteme.md#imp-108), [IMP-109](04-ecosysteme.md#imp-109), [IMP-117](04-ecosysteme.md#imp-117), [IMP-129](05-laboratoire.md#imp-129) |
| ECO-F03 | Profils famille, contraintes et accessibilité avancée | [IMP-037](02-android-v1.md#imp-037), [IMP-038](02-android-v1.md#imp-038), [IMP-067](03-enrichissements-ios.md#imp-067), [IMP-068](03-enrichissements-ios.md#imp-068), [IMP-070](03-enrichissements-ios.md#imp-070), [IMP-077](03-enrichissements-ios.md#imp-077), [IMP-084](03-enrichissements-ios.md#imp-084), [IMP-085](03-enrichissements-ios.md#imp-085), [IMP-099](03-enrichissements-ios.md#imp-099), [IMP-108](04-ecosysteme.md#imp-108), [IMP-117](04-ecosysteme.md#imp-117), [IMP-127](05-laboratoire.md#imp-127) |
| ECO-F04 | Gamification saine | [IMP-093](03-enrichissements-ios.md#imp-093), [IMP-111](04-ecosysteme.md#imp-111), [IMP-117](04-ecosysteme.md#imp-117), [IMP-119](05-laboratoire.md#imp-119) |
| ECO-F05 | Photos et souvenirs | [IMP-079](03-enrichissements-ios.md#imp-079), [IMP-095](03-enrichissements-ios.md#imp-095), [IMP-096](03-enrichissements-ios.md#imp-096), [IMP-099](03-enrichissements-ios.md#imp-099), [IMP-112](04-ecosysteme.md#imp-112), [IMP-113](04-ecosysteme.md#imp-113), [IMP-117](04-ecosysteme.md#imp-117) |
| ECO-F06 | Accueil contextuel, personnalisation et recherche géographique | [IMP-035](02-android-v1.md#imp-035), [IMP-036](02-android-v1.md#imp-036), [IMP-040](02-android-v1.md#imp-040), [IMP-072](03-enrichissements-ios.md#imp-072), [IMP-091](03-enrichissements-ios.md#imp-091), [IMP-092](03-enrichissements-ios.md#imp-092), [IMP-093](03-enrichissements-ios.md#imp-093), [IMP-096](03-enrichissements-ios.md#imp-096), [IMP-099](03-enrichissements-ios.md#imp-099), [IMP-113](04-ecosysteme.md#imp-113), [IMP-114](04-ecosysteme.md#imp-114), [IMP-115](04-ecosysteme.md#imp-115), [IMP-117](04-ecosysteme.md#imp-117), [IMP-119](05-laboratoire.md#imp-119) |
| ECO-F07 | Actualités et contenus contextuels | [IMP-086](03-enrichissements-ios.md#imp-086), [IMP-087](03-enrichissements-ios.md#imp-087), [IMP-092](03-enrichissements-ios.md#imp-092), [IMP-099](03-enrichissements-ios.md#imp-099), [IMP-115](04-ecosysteme.md#imp-115), [IMP-117](04-ecosysteme.md#imp-117) |
| ECO-F08 | Affiliations ou premium éventuel | [IMP-116](04-ecosysteme.md#imp-116), [IMP-117](04-ecosysteme.md#imp-117) |
| ECO-G01 | Widgets Android/iOS | [IMP-115](04-ecosysteme.md#imp-115), [IMP-121](05-laboratoire.md#imp-121) |
| ECO-G02 | Live Activities, Dynamic Island et notification persistante | [IMP-122](05-laboratoire.md#imp-122) |
| ECO-G03 | Wear OS/watchOS | [IMP-123](05-laboratoire.md#imp-123) |
| ECO-G04 | Réalité augmentée | [IMP-118](05-laboratoire.md#imp-118), [IMP-124](05-laboratoire.md#imp-124) |
| ECO-G05 | BLE, beacons et positionnement indoor | [IMP-125](05-laboratoire.md#imp-125) |
| ECO-G06 | QR et NFC | [IMP-126](05-laboratoire.md#imp-126) |
| ECO-G07 | Portail et API partenaires | [IMP-127](05-laboratoire.md#imp-127), [IMP-128](05-laboratoire.md#imp-128), [IMP-131](05-laboratoire.md#imp-131) |
| ECO-G08 | Vidéo et contenu propriétaire | [IMP-130](05-laboratoire.md#imp-130) |

## 4. Parcours utilisateurs et signatures

| Parcours | Lots de recette / réalisation principale |
|---|---|
| U01 | [IMP-034](01-pilote.md#imp-034), [IMP-032](01-pilote.md#imp-032) |
| U02 | [IMP-024](01-pilote.md#imp-024), [IMP-033](01-pilote.md#imp-033) |
| U03 | [IMP-029](01-pilote.md#imp-029), [IMP-030](01-pilote.md#imp-030), [IMP-032](01-pilote.md#imp-032), [IMP-053](02-android-v1.md#imp-053) |
| U04 | [IMP-021](01-pilote.md#imp-021), [IMP-039](02-android-v1.md#imp-039), [IMP-034](01-pilote.md#imp-034) |
| U05 | [IMP-052](02-android-v1.md#imp-052), [IMP-064](02-android-v1.md#imp-064) |
| U06 | [IMP-044](02-android-v1.md#imp-044), [IMP-050](02-android-v1.md#imp-050), [IMP-064](02-android-v1.md#imp-064) |
| U07 | [IMP-058](02-android-v1.md#imp-058), [IMP-071](03-enrichissements-ios.md#imp-071) |
| U08 | [IMP-074](03-enrichissements-ios.md#imp-074), [IMP-078](03-enrichissements-ios.md#imp-078) |
| U09 | [IMP-033](01-pilote.md#imp-033), [IMP-037](02-android-v1.md#imp-037), [IMP-038](02-android-v1.md#imp-038), [IMP-084](03-enrichissements-ios.md#imp-084) |
| U10 | [IMP-063](02-android-v1.md#imp-063), [IMP-039](02-android-v1.md#imp-039) |
| U11 | [IMP-053](02-android-v1.md#imp-053), [IMP-092](03-enrichissements-ios.md#imp-092) |
| U12 | [IMP-096](03-enrichissements-ios.md#imp-096) |
| U13 | [IMP-060](02-android-v1.md#imp-060), [IMP-064](02-android-v1.md#imp-064) |
| U14 | [IMP-070](03-enrichissements-ios.md#imp-070), [IMP-107](04-ecosysteme.md#imp-107) |
| U15 | [IMP-035](02-android-v1.md#imp-035), [IMP-063](02-android-v1.md#imp-063), [IMP-046](02-android-v1.md#imp-046) |
| U16 | [IMP-012](01-pilote.md#imp-012), [IMP-061](02-android-v1.md#imp-061), [IMP-064](02-android-v1.md#imp-064) |
| U17 | [IMP-037](02-android-v1.md#imp-037), [IMP-062](02-android-v1.md#imp-062) |
| U18 | [IMP-010](01-pilote.md#imp-010), [IMP-033](01-pilote.md#imp-033), [IMP-062](02-android-v1.md#imp-062) |
| U19 | [IMP-021](01-pilote.md#imp-021), [IMP-039](02-android-v1.md#imp-039), [IMP-063](02-android-v1.md#imp-063) |
| U20 | [IMP-024](01-pilote.md#imp-024), [IMP-034](01-pilote.md#imp-034), [IMP-080](03-enrichissements-ios.md#imp-080) |

| Signature | Lots jalons |
|---|---|
| SIG-01 | [IMP-028](01-pilote.md#imp-028), [IMP-034](01-pilote.md#imp-034), [IMP-052](02-android-v1.md#imp-052) |
| SIG-02 | [IMP-031](01-pilote.md#imp-031), [IMP-055](02-android-v1.md#imp-055), [IMP-093](03-enrichissements-ios.md#imp-093) |
| SIG-03 | [IMP-077](03-enrichissements-ios.md#imp-077), [IMP-078](03-enrichissements-ios.md#imp-078) |
| SIG-04 | [IMP-036](02-android-v1.md#imp-036), [IMP-086](03-enrichissements-ios.md#imp-086), [IMP-091](03-enrichissements-ios.md#imp-091) |
| SIG-05 | [IMP-092](03-enrichissements-ios.md#imp-092), [IMP-118](05-laboratoire.md#imp-118) |
| SIG-06 | [IMP-058](02-android-v1.md#imp-058), [IMP-071](03-enrichissements-ios.md#imp-071) |
| SIG-07 | [IMP-093](03-enrichissements-ios.md#imp-093), [IMP-111](04-ecosysteme.md#imp-111), [IMP-119](05-laboratoire.md#imp-119) |

Les scénarios U01–U20 restent ceux du périmètre ; chaque gate ne recettant que les capacités disponibles dans son horizon doit noter les variantes non encore applicables (U07 transition complète, U08 live, U12 partage, U14 édition groupe). Les scénarios partiels V1 ne sont pas un PASS des variantes V2/V3. Les 95 UX sont couvertes via les affectations MOB ; les surfaces multi-horizon s'enrichissent progressivement.
