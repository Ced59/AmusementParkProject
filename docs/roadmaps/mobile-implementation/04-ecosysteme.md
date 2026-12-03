# Roadmap mobile — Écosystème et communauté

> Horizon V3 · proposition du 3 décembre 2026. [Index et règles](../mobile-implementation-roadmap.md) · [Matrice exhaustive](06-tracabilite.md) · [Périmètre MOB](../../product/mobile-functional-scope-2026-12-03.md) · [UX](../mobile-ux-ui-design-2026-12-03.md).
>
> 16 lots proposés, 23 exigences MOB affectées. Statut de départ : **non démarré**. Les numéros IMP sont des identifiants de backlog, pas des numéros GitHub. Les versions sont des trains cibles, à ajuster aux releases réelles. Un lot ne démarre qu'après ses dépendances et gates ; tous les lots exécutables appliquent la Definition of Ready/Done et les règles de rollback de l'index. Une PR de cadrage/spike/recette n'est pas une livraison de capacité.

## 2.1 — Communauté encadrée et qualité des données

**Objectif :** Introduire participation publique seulement si la capacité d'exploitation est démontrée.

**Sortie attendue :** Gate F01/E04 : modération, anti-abus et permissions avant contributions ; aucune publication automatique non autorisée.

| Lot | Sujet | Dépendances directes | MOB |
|---|---|---|---:|
| [IMP-102](#imp-102) | Modération, signalement et réputation | [IMP-098](03-enrichissements-ios.md#imp-098), [IMP-099](03-enrichissements-ios.md#imp-099) | 2 |
| [IMP-103](#imp-103) | Avis/commentaires communautaires sous gate | [IMP-102](04-ecosysteme.md#imp-102) | 1 |
| [IMP-104](#imp-104) | Observations d'attente volontaires | [IMP-102](04-ecosysteme.md#imp-102), [IMP-074](03-enrichissements-ios.md#imp-074) | 1 |
| [IMP-105](#imp-105) | Affluence contextualisée autorisée | [IMP-104](04-ecosysteme.md#imp-104), [IMP-075](03-enrichissements-ios.md#imp-075) | 1 |
| [IMP-106](#imp-106) | Mode Terrain éditorial natif et readiness administrable | [IMP-102](04-ecosysteme.md#imp-102), [IMP-063](02-android-v1.md#imp-063) | 2 |

<a id="imp-102"></a>
### IMP-102 — Modération, signalement et réputation

- **Statut :** à faire.
- **Train / horizon :** 2.1 / V3.
- **Dépendances directes :** [IMP-098](03-enrichissements-ios.md#imp-098), [IMP-099](03-enrichissements-ios.md#imp-099)
- **ECO :** `ECO-F01`, `ECO-E04`.
- **MOB responsables :** `MOB-DATA-04`, `MOB-SHARE-06`.
- **UX concernées (principales) :** `UX-DATA-03`.
- **Zones impactées :** API/Application/Infrastructure/admin Web existant + MOBILE signalement.

**Travail à réaliser.** Définir file modération, rôles et audit, provenance/anti-abus, blocage/signalement, droits photos et recours, politique rétention et capacité humaine. Exposer mobile signalement/état sans privilèges ; aucune publication automatique.

**Tests et preuves.** Tests abus/spam, cross-user, modérateur vs visiteur, signalement faux, blocage et recours, confidentialité et temps opérateur.

**Acceptation / condition de passage.** Modération opérable et procédures documentées avant ouverture UGC.

**Déploiement, repli et rollback.** Flag UGC fermé par défaut ; file conservée, retrait rapide contenu illicite selon policy.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-DATA-04` — Modération et réputation | Aucune donnée communautaire n'est publiée automatiquement avant contrôle requis. |
| `MOB-SHARE-06` — Signalements communautaires | Signalement n'efface pas directement le catalogue ; traitement et recours documentés. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-103"></a>
### IMP-103 — Avis/commentaires communautaires sous gate

- **Statut :** à faire.
- **Train / horizon :** 2.1 / V3.
- **Dépendances directes :** [IMP-102](04-ecosysteme.md#imp-102)
- **ECO :** `ECO-F01`.
- **MOB responsables :** `MOB-SHARE-05`.
- **UX concernées (principales) :** `UX-SHR-03`.
- **Zones impactées :** API Comments contrat et modération + MOBILE UX-SHR-03.

**Travail à réaliser.** Confirmer POST actuellement admin/modérateur ; si décision favorable, créer parcours contribution publique autorisé, distinction notes RANK vs commentaire, validation et modération, suppression/rapport/block. Ne pas ouvrir route admin existante.

**Tests et preuves.** Tests rôle, publication/rejet, contenu privé/abus, blocage, suppression et charge.

**Acceptation / condition de passage.** Commentaire public seulement après permission/modération ; règles stores revalidées.

**Déploiement, repli et rollback.** Flag écriture publique, lecture existante seule.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-SHARE-05` — Commentaires et avis publics | Contribution publique seulement après contrat, règles, blocage/signalement et modération validés. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-104"></a>
### IMP-104 — Observations d'attente volontaires

- **Statut :** à faire.
- **Train / horizon :** 2.1 / V3.
- **Dépendances directes :** [IMP-102](04-ecosysteme.md#imp-102), [IMP-074](03-enrichissements-ios.md#imp-074)
- **ECO :** `ECO-F01`, `ECO-E01`, `ECO-E02`.
- **MOB responsables :** `MOB-LIVE-10`.
- **UX concernées (principales) :** `UX-DATA-02`.
- **Zones impactées :** API LIVE source communautaire séparée + MOBILE UX-DATA-02.

**Travail à réaliser.** Saisie volontaire observation horodatée, provenance communautaire distincte, validation/anti-spam, droits et confiance, pas de fusion aveugle avec source officielle, aucune coordonnée brute automatique ; calcul historique seulement si autorisé.

**Tests et preuves.** Tests spoof/replay, TTL, conflit source, modération/quotas, suppression et privacy.

**Acceptation / condition de passage.** Donnée communautaire identifiable, fiable selon gate ; aucun temps présenté officiel sans preuve.

**Déploiement, repli et rollback.** Flag source communautaire, quarantaine et retrait ; official LIVE indépendant.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-LIVE-10` — Contribution attente personnelle | Pas d'envoi de position brute ni fusion aveugle avec source officielle ; modération avant diffusion. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-105"></a>
### IMP-105 — Affluence contextualisée autorisée

- **Statut :** à faire.
- **Train / horizon :** 2.1 / V3.
- **Dépendances directes :** [IMP-104](04-ecosysteme.md#imp-104), [IMP-075](03-enrichissements-ios.md#imp-075)
- **ECO :** `ECO-E01`, `ECO-E02`, `ECO-F01`.
- **MOB responsables :** `MOB-LIVE-11`.
- **UX concernées (principales) :** `UX-LIVE-02`.
- **Zones impactées :** API LIVE analytics bornés + MOBILE UX-LIVE-02.

**Travail à réaliser.** Étudier agrégats autorisés, seuil minimum/anonymisation et évaluation modèle, zones/jours couverture, date/confiance et absence de signal ; pas de suivi individuel ni prédiction sans gate.

**Tests et preuves.** Tests faible échantillon, manque couverture, agrégation non identifiable, benchmark modèle et CPU.

**Acceptation / condition de passage.** Affluence publiée uniquement si droits, qualité et coût validés ; inconnue sinon.

**Déploiement, repli et rollback.** Flag affluence indépendant, retirer résultats faibles.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-LIVE-11` — Affluence contextualisée | Pas d'estimation pour une zone sans couverture ni publication de données individuelles. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-106"></a>
### IMP-106 — Mode Terrain éditorial natif et readiness administrable

- **Statut :** à faire.
- **Train / horizon :** 2.1 / V3.
- **Dépendances directes :** [IMP-102](04-ecosysteme.md#imp-102), [IMP-063](02-android-v1.md#imp-063)
- **ECO :** `ECO-E04`, `ECO-F01`.
- **MOB responsables :** `MOB-DATA-03`, `MOB-DATA-05`.
- **UX concernées (principales) :** `UX-DATA-04`.
- **Zones impactées :** Admin séparé API/Application/FRONT ou client dédié ; aucun privilège public.

**Travail à réaliser.** Étudier besoin réel avant app admin, réutiliser AdminFieldMode/PARK_DATA_EDITOR et contrôles rôle, checklist, preuve/corrections, audit et readiness par capacité/langue/droits/révision ; version public jamais privilégiée. Modifs catalogue exclusivement circuit autorisé et validation.

**Tests et preuves.** Tests rôles, audit, retrait readiness, tentatives endpoint admin depuis app publique, coût ops, publication non automatique.

**Acceptation / condition de passage.** Gestion readiness contrôlée ; si client admin injustifié, décision NO-GO motivée sans fausse livraison.

**Déploiement, repli et rollback.** Désactiver outil natif/admin, maintenir flux Web et droits ; ne pas changer visibilité automatiquement.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-DATA-03` — Mode Terrain éditorial natif | Pas de privilège admin dans build publique ni contournement du flux PARK_DATA_EDITOR. |
| `MOB-DATA-05` — Readiness mobile administrable | Un parc visible mais non qualifié offline reste consultable en ligne sans promesse de pack. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

## 2.2 — Groupes, consentement et découverte

**Objectif :** Partager une journée sans transformer l'app en outil de surveillance.

**Sortie attendue :** Gate F02/F04 : consentement indépendant, protection mineurs, modèles et défis non dangereux.

| Lot | Sujet | Dépendances directes | MOB |
|---|---|---|---:|
| [IMP-107](#imp-107) | Cercles privés et session partagée | [IMP-102](04-ecosysteme.md#imp-102), [IMP-070](03-enrichissements-ios.md#imp-070), [IMP-085](03-enrichissements-ios.md#imp-085) | 2 |
| [IMP-108](#imp-108) | Présence volontaire et compromis de groupe | [IMP-107](04-ecosysteme.md#imp-107), [IMP-078](03-enrichissements-ios.md#imp-078) | 2 |
| [IMP-109](#imp-109) | Localisation temporaire entre adultes consentants | [IMP-108](04-ecosysteme.md#imp-108), [IMP-102](04-ecosysteme.md#imp-102) | 1 |
| [IMP-110](#imp-110) | Geofencing opt-in borné | [IMP-081](03-enrichissements-ios.md#imp-081), [IMP-108](04-ecosysteme.md#imp-108) | 1 |
| [IMP-111](#imp-111) | Objectifs personnels et défis de découverte | [IMP-093](03-enrichissements-ios.md#imp-093), [IMP-107](04-ecosysteme.md#imp-107) | 2 |

<a id="imp-107"></a>
### IMP-107 — Cercles privés et session partagée

- **Statut :** à faire.
- **Train / horizon :** 2.2 / V3.
- **Dépendances directes :** [IMP-102](04-ecosysteme.md#imp-102), [IMP-070](03-enrichissements-ios.md#imp-070), [IMP-085](03-enrichissements-ios.md#imp-085)
- **ECO :** `ECO-F02`.
- **MOB responsables :** `MOB-SHARE-07`, `MOB-VIS-15`.
- **UX concernées (principales) :** `UX-GRP-01`.
- **Zones impactées :** API/Application groupe et permissions + MOBILE UX-GRP-01.

**Travail à réaliser.** Groupes/invitations, départ/retrait, actions/programme choisis, journaux individuels privés par défaut, partage sous-ensemble, réutiliser rôles TRIP si adaptés sans fusion des agrégats. Rétention et quotas.

**Tests et preuves.** Tests A/B/invitation expirée, retrait rôle, conflit, journal privé, modération et offline cache.

**Acceptation / condition de passage.** Quitter groupe n'efface pas histoire individuelle ; consentement et contrôle par membre.

**Déploiement, repli et rollback.** Flag groupes, désactiver invitations/partage, conserver journaux.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-SHARE-07` — Cercles de passionnés | Pas de réseau social public par défaut ; coûts et modération validés. |
| `MOB-VIS-15` — Session partagée | Quitter ou révoquer n'efface pas les historiques personnels. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-108"></a>
### IMP-108 — Présence volontaire et compromis de groupe

- **Statut :** à faire.
- **Train / horizon :** 2.2 / V3.
- **Dépendances directes :** [IMP-107](04-ecosysteme.md#imp-107), [IMP-078](03-enrichissements-ios.md#imp-078)
- **ECO :** `ECO-F02`, `ECO-F03`.
- **MOB responsables :** `MOB-FAM-07`, `MOB-FAM-09`.
- **UX concernées (principales) :** `UX-GRP-03`, `UX-LIVE-04`.
- **Zones impactées :** MOBILE UX-GRP-03/LIVE-04 + API états partagés autorisés.

**Travail à réaliser.** Statut manuel temporaire (ici/pause/rendez-vous), préférences agrégées explicites et compromis, pas de classement des personnes ni exposition contrainte privée ; expiration et retrait.

**Tests et preuves.** Tests expiration, refus, rôle retiré, signal groupe absent, offline, inconnue/préférence privée.

**Acceptation / condition de passage.** Membre choisit son état et peut arrêter, suggestions expliquées ; pas de GPS.

**Déploiement, repli et rollback.** Flag présence et compromis, revenir rendez-vous manuel.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-FAM-07` — Présence de groupe volontaire | Pas de localisation permanente ni lecture automatique du journal personnel. |
| `MOB-FAM-09` — Suggestions de compromis | Pas de classement des personnes, ni exposition d'une contrainte privée. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-109"></a>
### IMP-109 — Localisation temporaire entre adultes consentants

- **Statut :** à faire.
- **Train / horizon :** 2.2 / V3.
- **Dépendances directes :** [IMP-108](04-ecosysteme.md#imp-108), [IMP-102](04-ecosysteme.md#imp-102)
- **ECO :** `ECO-F02`.
- **MOB responsables :** `MOB-FAM-08`.
- **UX concernées (principales) :** `UX-GRP-03`.
- **Zones impactées :** API sessions éphémères + MOBILE permissions/adapter, privacy review.

**Travail à réaliser.** Mini threat model/DPIA si requis, destinataires adultes nommés, opt-in individuel, durée limitée, pause/arrêt et purge, précision minimisée, pas d'historique de trajets, aucun suivi mineur ni activation tierce ; preuve valeur/coût avant lancement.

**Tests et preuves.** Tests refus, expiration, révocation immédiate côté serveur, membre retiré, token, app fond/kill, cross-user, logs et batterie.

**Acceptation / condition de passage.** Aucune localisation publique/permanente, arrêt et durée prouvés ; NO-GO si risque/permission/coût non acceptable.

**Déploiement, repli et rollback.** Kill switch partage et révocation/purge ; conserver rendez-vous sans GPS.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-FAM-08` — Localisation temporaire entre adultes consentants | Un membre ne peut pas activer le partage d'un autre ; pas de suivi de mineur ni historique de trajets. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-110"></a>
### IMP-110 — Geofencing opt-in borné

- **Statut :** à faire.
- **Train / horizon :** 2.2 / V3.
- **Dépendances directes :** [IMP-081](03-enrichissements-ios.md#imp-081), [IMP-108](04-ecosysteme.md#imp-108)
- **ECO :** `ECO-E06`.
- **MOB responsables :** `MOB-MAP-12`.
- **UX concernées (principales) :** `UX-NAT-02`.
- **Zones impactées :** MOBILE platform adapters, privacy/store review, scheduler.

**Travail à réaliser.** Sélection dynamique par parcs choisis/favoris/voyage, durée/rayon/quotas OS vérifiés, permission fond contextuelle et justification stores, événement retardé/inexact, suggestion de démarrage sans preuve ni création automatique. Arrêt et désactivation.

**Tests et preuves.** Tests appareils réels Android/iOS si supportés, refus/revoke, batterie, retards, reboot, limites, sortie/expiration et no auto-visit.

**Acceptation / condition de passage.** Bénéfice supérieur à friction et coût, permission validée ; gate E06 complète ou NO-GO documenté.

**Déploiement, repli et rollback.** Kill switch et désinscription geofences, fallback sélection manuelle.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-MAP-12` — Geofencing opt-in | Refus et événement retardé sans impact ; jamais une preuve de présence. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-111"></a>
### IMP-111 — Objectifs personnels et défis de découverte

- **Statut :** à faire.
- **Train / horizon :** 2.2 / V3.
- **Dépendances directes :** [IMP-093](03-enrichissements-ios.md#imp-093), [IMP-107](04-ecosysteme.md#imp-107)
- **ECO :** `ECO-F04`.
- **MOB responsables :** `MOB-PASS-15`, `MOB-SHARE-08`.
- **UX concernées (principales) :** `UX-PASS-06`.
- **Zones impactées :** MOBILE UX-PASS-06 + backend si partage explicite validé.

**Travail à réaliser.** Objectifs personnels opt-in, diversité région/type/constructeur et historique déclaré, défi découverte non compétitif, désactivation et correction, pas de quotas tours/vitesse, classement public ou récompense consommation.

**Tests et preuves.** Tests correction stats, objectif inconnu, retrait consentement, accessibilité, aucun objectif dangereux ; évaluer valeur.

**Acceptation / condition de passage.** Gamification saine et facultative, aucun signal GPS de preuve ni pression.

**Déploiement, repli et rollback.** Flag objectifs/défis, données carnet intactes.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-PASS-15` — Objectifs et badges personnels | Désactivable, pas de perte de badge punitive, pas de pression dangereuse. |
| `MOB-SHARE-08` — Défis découverte | Pas de classement global par nombre de tours ou récompenses dangereuses. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

## 2.3 — Souvenirs synchronisés et écosystème

**Objectif :** Étendre la mémoire et la préparation à coût maîtrisé, sans nouveaux abonnements imposés.

**Sortie attendue :** Gate F05/F06/F08 selon droit, stockage, valeur et accord ; aucune fonctionnalité payante obligatoire.

| Lot | Sujet | Dépendances directes | MOB |
|---|---|---|---:|
| [IMP-112](#imp-112) | Sauvegarde opt-in des souvenirs | [IMP-095](03-enrichissements-ios.md#imp-095), [IMP-050](02-android-v1.md#imp-050), [IMP-102](04-ecosysteme.md#imp-102) | 1 |
| [IMP-113](#imp-113) | Import d'historique externe fourni par utilisateur | [IMP-094](03-enrichissements-ios.md#imp-094), [IMP-092](03-enrichissements-ios.md#imp-092) | 1 |
| [IMP-114](#imp-114) | Circuits et calendrier personnel | [IMP-070](03-enrichissements-ios.md#imp-070), [IMP-036](02-android-v1.md#imp-036), [IMP-068](03-enrichissements-ios.md#imp-068) | 3 |
| [IMP-115](#imp-115) | Découvertes récurrentes et widget personnel | [IMP-091](03-enrichissements-ios.md#imp-091), [IMP-089](03-enrichissements-ios.md#imp-089), [IMP-114](04-ecosysteme.md#imp-114) | 2 |
| [IMP-116](#imp-116) | Modèle économique éventuel sans coût imposé | [IMP-112](04-ecosysteme.md#imp-112), [IMP-114](04-ecosysteme.md#imp-114) | 1 |
| [IMP-117](#imp-117) | Recette et décision de gate E/F complète | [IMP-106](04-ecosysteme.md#imp-106), [IMP-105](04-ecosysteme.md#imp-105), [IMP-103](04-ecosysteme.md#imp-103), [IMP-109](04-ecosysteme.md#imp-109), [IMP-110](04-ecosysteme.md#imp-110), [IMP-111](04-ecosysteme.md#imp-111), [IMP-112](04-ecosysteme.md#imp-112), [IMP-113](04-ecosysteme.md#imp-113), [IMP-115](04-ecosysteme.md#imp-115), [IMP-116](04-ecosysteme.md#imp-116) | 0 |

<a id="imp-112"></a>
### IMP-112 — Sauvegarde opt-in des souvenirs

- **Statut :** à faire.
- **Train / horizon :** 2.3 / V3.
- **Dépendances directes :** [IMP-095](03-enrichissements-ios.md#imp-095), [IMP-050](02-android-v1.md#imp-050), [IMP-102](04-ecosysteme.md#imp-102)
- **ECO :** `ECO-F05`.
- **MOB responsables :** `MOB-PASS-13`.
- **UX concernées (principales) :** `UX-PASS-08`.
- **Zones impactées :** API stockage média privé/quotas/ACL + MOBILE upload/outbox.

**Travail à réaliser.** Photos explicitement sélectionnées, compression et EXIF minimisés, stockage privé ACL owner, quota/rétention, reprises idempotentes et export/suppression, pas d'upload automatique ni mineurs publics. Estimer MinIO/bande passante avant activer.

**Tests et preuves.** Tests owner, fichier volumineux/mime, retrait/suppression, reprise timeout, quota, EXIF et coûts stockage/CPU.

**Acceptation / condition de passage.** Sauvegarde seulement volontaire, intégrité et privacy prouvées ; aucun coût non approuvé.

**Déploiement, repli et rollback.** Flag upload, préserver local et supprimer serveur selon demande/retention.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-PASS-13` — Sauvegarde des souvenirs | Pas d'upload implicite, données d'autres personnes et mineurs protégées. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-113"></a>
### IMP-113 — Import d'historique externe fourni par utilisateur

- **Statut :** à faire.
- **Train / horizon :** 2.3 / V3.
- **Dépendances directes :** [IMP-094](03-enrichissements-ios.md#imp-094), [IMP-092](03-enrichissements-ios.md#imp-092)
- **ECO :** `ECO-F05`, `ECO-F06`.
- **MOB responsables :** `MOB-PASS-14`.
- **UX concernées (principales) :** `UX-PASS-09`.
- **Zones impactées :** MOBILE UX-PASS-09, API PASS import batch existant.

**Travail à réaliser.** Format documenté, fichier fourni volontairement, mapping ID/lignée/date, preview ambiguïtés/doublons, confirmation lignes résolues, validation et rapport partiel. Aucun scraping de comptes externes.

**Tests et preuves.** Tests format corrompu/zip slip, doublon/retry, date partielle, cible inconnue et import partiel, annulation.

**Acceptation / condition de passage.** Import corrigeable et idempotent sans gonfler compteurs, source conservée.

**Déploiement, repli et rollback.** Flag import, conserver fichier/draft local, pas d'écriture sans confirmation.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-PASS-14` — Import historique externe | Pas d'aspiration de compte tiers ; ambiguïtés nécessitent validation avant écriture. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-114"></a>
### IMP-114 — Circuits et calendrier personnel

- **Statut :** à faire.
- **Train / horizon :** 2.3 / V3.
- **Dépendances directes :** [IMP-070](03-enrichissements-ios.md#imp-070), [IMP-036](02-android-v1.md#imp-036), [IMP-068](03-enrichissements-ios.md#imp-068)
- **ECO :** `ECO-F06`.
- **MOB responsables :** `MOB-EXP-15`, `MOB-PRE-13`, `MOB-WATCH-09`.
- **UX concernées (principales) :** `UX-TRIP-06`.
- **Zones impactées :** MOBILE UX-TRIP-06, TRIP existant et calendrier OS.

**Travail à réaliser.** Suggestions multi-parcs par dates/lieux/distance qualifiée, ordre modifiable, attractions isolées distinctes, export calendrier choisi et lien trajet externe ; pas de réservation ni itinéraire routier fictif.

**Tests et preuves.** Tests distances approximatives, fuseaux, horaire inconnu, ordre conflit, permission calendrier refusée et export choisi.

**Acceptation / condition de passage.** Circuits explicables et modifiables, calendrier sans création implicite.

**Déploiement, repli et rollback.** Flag circuit/export calendrier ; TRIP existant conservé.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-EXP-15` — Destinations et voyage multi-parcs | Pas d'itinéraire routier calculé sans données adaptées ; l'ordre de visite reste modifiable. |
| `MOB-PRE-13` — Circuit multi-parcs | Aucune réservation automatique ni promesse de faisabilité des trajets. |
| `MOB-WATCH-09` — Calendrier personnel | Pas de création d'événement externe sans action explicite. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-115"></a>
### IMP-115 — Découvertes récurrentes et widget personnel

- **Statut :** à faire.
- **Train / horizon :** 2.3 / V3.
- **Dépendances directes :** [IMP-091](03-enrichissements-ios.md#imp-091), [IMP-089](03-enrichissements-ios.md#imp-089), [IMP-114](04-ecosysteme.md#imp-114)
- **ECO :** `ECO-F06`, `ECO-F07`, `ECO-G01`.
- **MOB responsables :** `MOB-WATCH-10`, `MOB-NOT-05`.
- **UX concernées (principales) :** `UX-NOT-02`, `UX-NAT-03`.
- **Zones impactées :** MOBILE widgets OS/UX-NAT-03 ; WATCH notification existant.

**Travail à réaliser.** Digest par cadence/thème opt-in, fréquence bornée, pause et désabonnement ; widget choisi prochaine visite/compteur, donnée locale datée et verrouillage privé, pas de réveil réseau constant. Revalider gate widget pour chaque OS.

**Tests et preuves.** Tests opt-out, fréquence, données privées lockscreen, widget périmé/retiré, battery et quota.

**Acceptation / condition de passage.** Digest utile et facultatif, widget lisible sans révéler donnée privée.

**Déploiement, repli et rollback.** Kill switch digest, retirer widget et jobs.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-WATCH-10` — Découvertes récurrentes | Pas de notification marketing imposée ni fréquence agressive. |
| `MOB-NOT-05` — Widget personnel | Masquer contenu privé si souhaité, pas de réveil réseau constant. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-116"></a>
### IMP-116 — Modèle économique éventuel sans coût imposé

- **Statut :** à faire.
- **Train / horizon :** 2.3 / V3.
- **Dépendances directes :** [IMP-112](04-ecosysteme.md#imp-112), [IMP-114](04-ecosysteme.md#imp-114)
- **ECO :** `ECO-F08`.
- **MOB responsables :** `MOB-OPS-13`.
- **UX concernées (principales) :** `UX-LAB-04`.
- **Zones impactées :** Docs business case, éventuellement flags ; aucun paiement intégré sans nouvelle décision.

**Travail à réaliser.** Évaluer coûts réels VPS/MinIO/cartes/support/stores, alternatives gratuit/affiliation transparente/premium optionnel, indépendance de recommandation et règles stores ; arbitrage owner avant tout SDK publicitaire/paiement. Conserver noyau gratuit selon périmètre.

**Tests et preuves.** Calculs scénarios et seuils, revue privacy et store, vérifier absence d'influence commerciale opaque.

**Acceptation / condition de passage.** Décision explicite financer/NO-GO, pas de monétisation obligatoire ni achat/abonnement implicite.

**Déploiement, repli et rollback.** Aucun service tiers engagé ; flag désactivé, business case versionné.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-OPS-13` — Modèle économique éventuel | Aucun service obligatoire payant avant accord ; pas d'influence commerciale opaque. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-117"></a>
### IMP-117 — Recette et décision de gate E/F complète

- **Statut :** à faire.
- **Train / horizon :** 2.3 / V3.
- **Dépendances directes :** [IMP-106](04-ecosysteme.md#imp-106), [IMP-105](04-ecosysteme.md#imp-105), [IMP-103](04-ecosysteme.md#imp-103), [IMP-109](04-ecosysteme.md#imp-109), [IMP-110](04-ecosysteme.md#imp-110), [IMP-111](04-ecosysteme.md#imp-111), [IMP-112](04-ecosysteme.md#imp-112), [IMP-113](04-ecosysteme.md#imp-113), [IMP-115](04-ecosysteme.md#imp-115), [IMP-116](04-ecosysteme.md#imp-116)
- **ECO :** `ECO-E01`, `ECO-E02`, `ECO-E03`, `ECO-E04`, `ECO-E05`, `ECO-E06`, `ECO-E07`, `ECO-E08`, `ECO-F01`, `ECO-F02`, `ECO-F03`, `ECO-F04`, `ECO-F05`, `ECO-F06`, `ECO-F07`, `ECO-F08`.
- **MOB responsables :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **UX concernées (principales) :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **Zones impactées :** Docs/recette/ops.

**Travail à réaliser.** Consolider preuves E et F par capacité, modération/coûts/consentements/groupe, sources/permissions et charge. Les options non validées restent off avec NO-GO motivé ; ne pas déclarer une capacité livrée par simple étude. Évaluer maintenance iOS et Android séparément.

**Tests et preuves.** Tests régression P/V1/V2, sécurité cross-user/UGC, retrait, geofence, store obligations, coûts réels et incidents.

**Acceptation / condition de passage.** Gate E/F complète uniquement pour lots autorisés et preuves satisfaites ; décisions de non-livraison explicites, pas de lab automatique.

**Déploiement, repli et rollback.** Désactiver fonctions défaillantes, revenir aux usages privés et garder données utilisateur.

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.
