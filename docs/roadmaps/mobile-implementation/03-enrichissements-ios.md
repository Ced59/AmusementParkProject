# Roadmap mobile — Enrichissements et iOS

> Horizon V2 · proposition du 3 décembre 2026. [Index et règles](../mobile-implementation-roadmap.md) · [Matrice exhaustive](06-tracabilite.md) · [Périmètre MOB](../../product/mobile-functional-scope-2026-12-03.md) · [UX](../mobile-ux-ui-design-2026-12-03.md).
>
> 35 lots proposés, 58 exigences MOB affectées. Statut de départ : **non démarré**. Les numéros IMP sont des identifiants de backlog, pas des numéros GitHub. Les versions sont des trains cibles, à ajuster aux releases réelles. Un lot ne démarre qu'après ses dépendances et gates ; tous les lots exécutables appliquent la Definition of Ready/Done et les règles de rollback de l'index. Une PR de cadrage/spike/recette n'est pas une livraison de capacité.

## 1.1 — Préparation intelligente et voyage interactif

**Objectif :** Tirer parti des moteurs FIT et TRIP sans réécrire leurs règles.

**Sortie attendue :** Chaque fonction activée séparément après contrat/recette ; transition planifié-réalisé explicite.

| Lot | Sujet | Dépendances directes | MOB |
|---|---|---|---:|
| [IMP-067](#imp-067) | Park Fit individuel et comparaison groupe | [IMP-066](02-android-v1.md#imp-066) | 3 |
| [IMP-068](#imp-068) | Calendrier de préparation, budget et rappels locaux | [IMP-066](02-android-v1.md#imp-066) | 4 |
| [IMP-069](#imp-069) | Contrats TRIP/FIT/collections avancés et conflits | [IMP-067](03-enrichissements-ios.md#imp-067), [IMP-058](02-android-v1.md#imp-058), [IMP-050](02-android-v1.md#imp-050) | 1 |
| [IMP-070](#imp-070) | Édition de voyages, participants et préférences | [IMP-069](03-enrichissements-ios.md#imp-069) | 3 |
| [IMP-071](#imp-071) | Transition explicite voyage vers Passeport | [IMP-070](03-enrichissements-ios.md#imp-070), [IMP-053](02-android-v1.md#imp-053) | 1 |
| [IMP-072](#imp-072) | Préchargement intelligent des packs | [IMP-070](03-enrichissements-ios.md#imp-070), [IMP-039](02-android-v1.md#imp-039) | 1 |

<a id="imp-067"></a>
### IMP-067 — Park Fit individuel et comparaison groupe

- **Statut :** à faire.
- **Train / horizon :** 1.1 / V2.
- **Dépendances directes :** [IMP-066](02-android-v1.md#imp-066)
- **ECO :** `ECO-F03`, `ECO-E03`.
- **MOB responsables :** `MOB-PRE-05`, `MOB-PRE-06`, `MOB-FAM-03`.
- **UX concernées (principales) :** `UX-FIT-01`, `UX-FIT-02`.
- **Zones impactées :** MOBILE UX-FIT-01/02 ; API PublicParkFit/group profiles existants.

**Travail à réaliser.** Formulaires natifs et résultats expliqués, profils privés minimaux et comparaison 2–4 parcs selon contrat, données manquantes et préférences modifiables. Utiliser moteur FIT serveur, pas de profilage sensible ni verdict sécurité.

**Tests et preuves.** Tests contrat critères/score/exclusion, aucune donnée privée sans droit, comparaison 2/4, réseau absent/flag off et labels longs.

**Acceptation / condition de passage.** Même résultat explicable que Web, choix utilisateur, aucune autorisation de monter déduite.

**Déploiement, repli et rollback.** Flag FIT ; fallback lecture et Web, pas de moteur mobile concurrent.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-PRE-05` — Park Fit individuel | Réutiliser le moteur serveur ; aucun verdict de sécurité ni recommandation opaque. |
| `MOB-PRE-06` — Park Fit groupe et comparaison | Pas de divulgation des profils sans autorisation ni interprétation médicale. |
| `MOB-FAM-03` — Profils de groupe privés | Modification/suppression, données privées séparées ; profil enfant local non identifiant privilégié. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-068"></a>
### IMP-068 — Calendrier de préparation, budget et rappels locaux

- **Statut :** à faire.
- **Train / horizon :** 1.1 / V2.
- **Dépendances directes :** [IMP-066](02-android-v1.md#imp-066)
- **ECO :** `ECO-D03`, `ECO-F03`.
- **MOB responsables :** `MOB-PRE-07`, `MOB-PRE-08`, `MOB-PRE-12`, `MOB-NOT-02`.
- **UX concernées (principales) :** `UX-TRIP-03`, `UX-NAT-01`.
- **Zones impactées :** MOBILE UX-TRIP-03/NAT-01, DB locale et planificateur OS.

**Travail à réaliser.** Calendrier horaires sourcés et date, budget par poste et devise (conversion seulement si source autorisée et datée), rappels locaux choisis avec fuseau et annulation ; pas de ticket ni paiement. Retirer/arrêter rappel à fin session.

**Tests et preuves.** Tests DST/fuseaux, prix inconnu, budget estimé/réel, offline, permission refusée, planification/annulation OS et redémarrage.

**Acceptation / condition de passage.** Budget local modifiable et rappel facultatif exact selon OS ; aucune disponibilité billet inventée.

**Déploiement, repli et rollback.** Flag rappels/adapter OS ; supprimer tâches futures choisies, garder budget.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-PRE-07` — Calendrier et dates possibles | Distinguer historique, prévision et inconnue ; pas de prévision hors horizon. |
| `MOB-PRE-08` — Budget prévisionnel | Séparer chiffres saisis, tarifs datés et conversion indicative ; pas de paiement. |
| `MOB-PRE-12` — Rappels personnels | Refus des notifications sans impact ; heure locale et changement de fuseau testés. |
| `MOB-NOT-02` — Notifications locales | Annulation, changement de fuseau et arrêt session suppriment les rappels obsolètes. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-069"></a>
### IMP-069 — Contrats TRIP/FIT/collections avancés et conflits

- **Statut :** à faire.
- **Train / horizon :** 1.1 / V2.
- **Dépendances directes :** [IMP-067](03-enrichissements-ios.md#imp-067), [IMP-058](02-android-v1.md#imp-058), [IMP-050](02-android-v1.md#imp-050)
- **ECO :** `ECO-D03`, `ECO-D04`.
- **MOB responsables :** `MOB-SYNC-09`.
- **UX concernées (principales) :** `UX-SYNC-01`.
- **Zones impactées :** API/TRIP/FIT/collections existants + MOBILE sync extension.

**Travail à réaliser.** Spécifier opérations avancées par rôle/version, stratégie draft/cache privé, conflits et suppressions ; réutiliser TripPlans/TripProgram/TripParticipants et group profiles, extension seulement si contrat absent ; batch borné et revalidation à reconnexion.

**Tests et preuves.** Tests deux membres/rôles, retrait d'accès, conflit programme, group profile isolé, retries et charge.

**Acceptation / condition de passage.** Contrats supportent édition future sans écrasement ni fuite, aucune nouvelle vérité métier.

**Déploiement, repli et rollback.** Flag mutations avancées, revenir lecture ; outbox conservée par owner.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-SYNC-09` — Sync voyages, listes et profils avancés | Droits révoqués et conflits de groupe traités côté serveur. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-070"></a>
### IMP-070 — Édition de voyages, participants et préférences

- **Statut :** à faire.
- **Train / horizon :** 1.1 / V2.
- **Dépendances directes :** [IMP-069](03-enrichissements-ios.md#imp-069)
- **ECO :** `ECO-D03`, `ECO-F03`.
- **MOB responsables :** `MOB-PRE-09`, `MOB-PRE-10`, `MOB-FAM-06`.
- **UX concernées (principales) :** `UX-TRIP-04`, `UX-TRIP-05`.
- **Zones impactées :** MOBILE UX-TRIP-04/05, API existante.

**Travail à réaliser.** Créer/éditer voyage/jours/candidats, programme et rôles, invitations et préférences, synthèse/cohérence ; draft offline et revalidation ; affichage rôle et conflits visibles. Prévoir programme partagé selon accès.

**Tests et preuves.** Tests accept/refuse token expiré, rôle, édition Web concurrente, offline draft, retrait, invitations privées et lecteur écran.

**Acceptation / condition de passage.** TRIP convergence et autorisation respectées, aucun partage implicite ni programme écrasé.

**Déploiement, repli et rollback.** Flag édition/invitations, repli lecture/preview ; conserver brouillons.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-PRE-09` — Éditer un voyage | Conflits simultanés visibles, jamais d'écrasement silencieux. |
| `MOB-PRE-10` — Coordination avant départ | Réutiliser invitations opaques et permissions ; token expiré sans fuite. |
| `MOB-FAM-06` — Programme partagé | Seuls membres autorisés accèdent ; statut offline et changements concurrents explicites. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-071"></a>
### IMP-071 — Transition explicite voyage vers Passeport

- **Statut :** à faire.
- **Train / horizon :** 1.1 / V2.
- **Dépendances directes :** [IMP-070](03-enrichissements-ios.md#imp-070), [IMP-053](02-android-v1.md#imp-053)
- **ECO :** `ECO-D03`, `ECO-D05`.
- **MOB responsables :** `MOB-PRE-11`.
- **UX concernées (principales) :** `UX-TRIP-01`.
- **Zones impactées :** MOBILE UX-TRIP-01/Visite ; API TripPassportTransitions existant.

**Travail à réaliser.** Ouvrir journée, proposer transition serveur explicite et aperçu, associer session locale et IDs, confirmer uniquement éléments vécus, gestion de visite existante et timeout/retry.

**Tests et preuves.** Tests prévu non réalisé, répétition confirmation, conflit et date/fuseau, offline et Web convergence.

**Acceptation / condition de passage.** Transition idempotente et consentie, pas de doublon visite ou tour.

**Déploiement, repli et rollback.** Flag confirmation transition, conserver session indépendante.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-PRE-11` — Transition planifié → visite | Une confirmation répétée ne crée pas deux visites ; éléments prévus jamais comptés réalisés automatiquement. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-072"></a>
### IMP-072 — Préchargement intelligent des packs

- **Statut :** à faire.
- **Train / horizon :** 1.1 / V2.
- **Dépendances directes :** [IMP-070](03-enrichissements-ios.md#imp-070), [IMP-039](02-android-v1.md#imp-039)
- **ECO :** `ECO-B03`, `ECO-F06`.
- **MOB responsables :** `MOB-OFF-10`.
- **UX concernées (principales) :** `UX-OFF-05`.
- **Zones impactées :** MOBILE scheduler/UX-OFF-05.

**Travail à réaliser.** Proposer packs des voyages proches et favoris, choix Wi-Fi, quota stockage, date/locale/niveau et confirmation ; aucune tâche forcée ni demande permanente GPS.

**Tests et preuves.** Tests absence espace, annulation, voyage retiré, réseau cellulaire, version périmée, tâches OS bornées.

**Acceptation / condition de passage.** Téléchargement explicite et coût borné ; aucun pack inutile téléchargé automatiquement.

**Déploiement, repli et rollback.** Désactiver planification et annuler jobs, packs actifs conservés.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-OFF-10` — Préchargement intelligent | Aucune tâche forcée ni pack inutile hors budget. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

## 1.2 — Contexte live, boussole et journée enrichie

**Objectif :** Proposer des aides de visite réellement utiles, calculs déterministes et données datées.

**Sortie attendue :** Gate E partielle : sources autorisées, provenance, TTL, fallback et recommandations validés ; live optionnel par parc, ne pas bloquer V1.

| Lot | Sujet | Dépendances directes | MOB |
|---|---|---|---:|
| [IMP-073](#imp-073) | Contrat et recette de provenance LIVE | [IMP-066](02-android-v1.md#imp-066), [IMP-002](01-pilote.md#imp-002) | 0 |
| [IMP-074](#imp-074) | Statuts, temps d'attente et alertes terrain | [IMP-073](03-enrichissements-ios.md#imp-073), [IMP-023](01-pilote.md#imp-023) | 3 |
| [IMP-075](#imp-075) | Historique et prévision conditionnelle | [IMP-074](03-enrichissements-ios.md#imp-074) | 2 |
| [IMP-076](#imp-076) | Météo contextuelle et abris documentés | [IMP-066](02-android-v1.md#imp-066), [IMP-037](02-android-v1.md#imp-037) | 1 |
| [IMP-077](#imp-077) | Boussole des envies hors connexion | [IMP-067](03-enrichissements-ios.md#imp-067), [IMP-057](02-android-v1.md#imp-057), [IMP-038](02-android-v1.md#imp-038) | 2 |
| [IMP-078](#imp-078) | Que faire maintenant ? avec contexte live | [IMP-077](03-enrichissements-ios.md#imp-077), [IMP-074](03-enrichissements-ios.md#imp-074), [IMP-076](03-enrichissements-ios.md#imp-076), [IMP-071](03-enrichissements-ios.md#imp-071) | 1 |
| [IMP-079](#imp-079) | Chronomètre privé et journal enrichi | [IMP-066](02-android-v1.md#imp-066), [IMP-053](02-android-v1.md#imp-053) | 2 |
| [IMP-080](#imp-080) | Spectacles et mode économie | [IMP-076](03-enrichissements-ios.md#imp-076), [IMP-024](01-pilote.md#imp-024), [IMP-079](03-enrichissements-ios.md#imp-079) | 2 |

<a id="imp-073"></a>
### IMP-073 — Contrat et recette de provenance LIVE

- **Statut :** à faire.
- **Train / horizon :** 1.2 / V2.
- **Dépendances directes :** [IMP-066](02-android-v1.md#imp-066), [IMP-002](01-pilote.md#imp-002)
- **ECO :** `ECO-E01`.
- **MOB responsables :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **UX concernées (principales) :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **Zones impactées :** API/PublicLive, mapping/provenance existants, contrôles et docs.

**Travail à réaliser.** Vérifier flags, droits, mapping, instant observation/confirmation, source/TTL/confiance et fuseau, historique vs estimation, erreurs et arrêt immédiat. Réutiliser pipeline LIVE existant, pas de scraping opportuniste ni feed universel ; documenter couverture et quotas.

**Tests et preuves.** Tests source absente/quarantaine/TTL, mapping incorrect, non autorisé, flag off, cache et charge, régression Web.

**Acceptation / condition de passage.** Parc/source effectivement autorisés et preuve opérationnelle ; aucun live affiché si gate fermée.

**Déploiement, repli et rollback.** Flag global/source/parc, désactiver et étiqueter historique autorisé.

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-074"></a>
### IMP-074 — Statuts, temps d'attente et alertes terrain

- **Statut :** à faire.
- **Train / horizon :** 1.2 / V2.
- **Dépendances directes :** [IMP-073](03-enrichissements-ios.md#imp-073), [IMP-023](01-pilote.md#imp-023)
- **ECO :** `ECO-E02`.
- **MOB responsables :** `MOB-LIVE-01`, `MOB-LIVE-02`, `MOB-LIVE-03`.
- **UX concernées (principales) :** `UX-LIVE-01`.
- **Zones impactées :** MOBILE UX-LIVE-01 et carte, API lecture PublicLive.

**Travail à réaliser.** Liste et marqueurs, âge/source/confiance, état ouvert/fermé temporaire/définitif/inconnu, polling adaptatif borné en écran visible, messages officiels ; TTL expiré masque live ou historique daté selon droit.

**Tests et preuves.** Tests 0 minute mesurée vs absence, TTL expiré, source arrêtée, offline, dédup, polling et battery/CPU.

**Acceptation / condition de passage.** Live jamais inventé ni périmé présenté frais ; app utile si source indisponible.

**Déploiement, repli et rollback.** Kill switch live/source, stopper polling, repli pack/journal.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-LIVE-01` — État live du parc | Fermeture permanente, temporaire, inconnu et absence de donnée distingués. |
| `MOB-LIVE-02` — Temps d'attente actuels | Une attente expirée ne se présente pas comme live ni zéro minute. |
| `MOB-LIVE-03` — Alertes temporaires | Pas de traitement d'alerte de sécurité comme garantie d'assistance temps réel. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-075"></a>
### IMP-075 — Historique et prévision conditionnelle

- **Statut :** à faire.
- **Train / horizon :** 1.2 / V2.
- **Dépendances directes :** [IMP-074](03-enrichissements-ios.md#imp-074)
- **ECO :** `ECO-E01`, `ECO-E02`.
- **MOB responsables :** `MOB-LIVE-04`, `MOB-LIVE-05`.
- **UX concernées (principales) :** `UX-LIVE-02`.
- **Zones impactées :** MOBILE UX-LIVE-02 ; API history/forecast.

**Travail à réaliser.** Graphiques et tableau accessibles, périodes/coverage, mesures et prévisions séparées, intervalle/confiance/date, gated forecast seulement si modèle/source validés. Pas de faux lissage ni estimation non couverte.

**Tests et preuves.** Tests lacunes, prédiction gate off, timezone et séries, droits historiques, lecteur écran, cache et charge.

**Acceptation / condition de passage.** Prévision visible uniquement si fiable selon gate ; incertitude et lacunes lisibles.

**Déploiement, repli et rollback.** Flag historique/forecast distincts, fallback latest daté.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-LIVE-04` — Historique et tendances | Données partielles et lacunes explicites ; pas de faux lissage. |
| `MOB-LIVE-05` — Prévision conditionnelle | Pas de prédiction si gate modèle/activation fermée ; distingue mesure et prévision. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-076"></a>
### IMP-076 — Météo contextuelle et abris documentés

- **Statut :** à faire.
- **Train / horizon :** 1.2 / V2.
- **Dépendances directes :** [IMP-066](02-android-v1.md#imp-066), [IMP-037](02-android-v1.md#imp-037)
- **ECO :** `ECO-E07`.
- **MOB responsables :** `MOB-LIVE-06`.
- **UX concernées (principales) :** `UX-LIVE-03`.
- **Zones impactées :** MOBILE UX-LIVE-03 ; API ParkWeather existant.

**Travail à réaliser.** Afficher météo/prévision avec provenance/date/horizon et unités, cache TTL, éléments indoor/abris seulement si catalogue qualifié, aucune fermeture déduite. Pas d'appel météo par marqueur.

**Tests et preuves.** Tests fuseau, TTL/absence, unités, offline et charge API.

**Acceptation / condition de passage.** Météo contextualisée, sans fausse certitude ou closure inventée.

**Déploiement, repli et rollback.** Flag météo, données datées ou inconnu.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-LIVE-06` — Météo contextuelle | Météo périmée étiquetée ; aucune déduction automatique qu'une attraction ferme. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-077"></a>
### IMP-077 — Boussole des envies hors connexion

- **Statut :** à faire.
- **Train / horizon :** 1.2 / V2.
- **Dépendances directes :** [IMP-067](03-enrichissements-ios.md#imp-067), [IMP-057](02-android-v1.md#imp-057), [IMP-038](02-android-v1.md#imp-038)
- **ECO :** `ECO-E03`, `ECO-F03`.
- **MOB responsables :** `MOB-LIVE-07`, `MOB-FAM-04`.
- **UX concernées (principales) :** `UX-LIVE-04`.
- **Zones impactées :** MOBILE domain/application/UX-LIVE-04, aucun LLM.

**Travail à réaliser.** Heuristique déterministe avec préférences explicites, réalisé/non réalisé, distance approximative, contraintes documentées et inconnues, options découverte/calme/groupe sans profilage ; 2–3 alternatives et explication, poids configurés et versionnés, choix utilisateur.

**Tests et preuves.** Tests ordre stable, contraintes connues exclues, absence GPS/live, préférences vides, égalités et scénarios offline ; évaluer vs choix manuel.

**Acceptation / condition de passage.** Suggestions utiles sans réseau ni IA payante, aucune recommandation d'incompatibilité connue, raisons visibles.

**Déploiement, repli et rollback.** Flag boussole, repli tri manuel ; pas de calcul serveur coûteux.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-LIVE-07` — Boussole des envies locale | Fonctionne offline sans live, propose une option calme et explique les inconnues. |
| `MOB-FAM-04` — Mode journée tranquille | Ne déduit pas de handicap, de santé ou de capacité physique. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-078"></a>
### IMP-078 — Que faire maintenant ? avec contexte live

- **Statut :** à faire.
- **Train / horizon :** 1.2 / V2.
- **Dépendances directes :** [IMP-077](03-enrichissements-ios.md#imp-077), [IMP-074](03-enrichissements-ios.md#imp-074), [IMP-076](03-enrichissements-ios.md#imp-076), [IMP-071](03-enrichissements-ios.md#imp-071)
- **ECO :** `ECO-E03`.
- **MOB responsables :** `MOB-LIVE-08`.
- **UX concernées (principales) :** `UX-LIVE-04`.
- **Zones impactées :** MOBILE composition de signaux + UX-LIVE-04.

**Travail à réaliser.** Ajouter seulement signaux frais et autorisés : attente, ouverture, programme, temps restant, météo ; options distinctes, raisons, modifier critères et recalcul à la demande ; pas d'optimisation opaque ni trajet non qualifié.

**Tests et preuves.** Tests TTL/absence météo, statut fermé, conflit de critères, offline/permission, comparaison heuristique et UX utilisateur ; mesure CPU.

**Acceptation / condition de passage.** Aucune donnée inventée, alternatives compréhensibles et utilité mesurée ; sans live boussole locale.

**Déploiement, repli et rollback.** Flag facteurs séparés, retour local et filtre manuel.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-LIVE-08` — Que faire maintenant ? | Aucun trajet ou attente inventé ; recalcul sur demande et refus de permission pris en compte. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-079"></a>
### IMP-079 — Chronomètre privé et journal enrichi

- **Statut :** à faire.
- **Train / horizon :** 1.2 / V2.
- **Dépendances directes :** [IMP-066](02-android-v1.md#imp-066), [IMP-053](02-android-v1.md#imp-053)
- **ECO :** `ECO-E03`, `ECO-F05`.
- **MOB responsables :** `MOB-VIS-11`, `MOB-VIS-12`.
- **UX concernées (principales) :** `UX-VIS-14`, `UX-VIS-11`.
- **Zones impactées :** MOBILE DB/UX-VIS-14/VIS-11, contrat PASS si extension nécessaire.

**Travail à réaliser.** Chrono manuel de file privé, date et correction, abandon, événement pause/repas/notes libres selon types validés ; ne pas mélanger temps d'attente public et mesure privée, ne pas importer événement non supporté comme tour.

**Tests et preuves.** Tests kill, horloge changée, pause/abandon, offline, édition et confidentialité, mapping PASS strict.

**Acceptation / condition de passage.** Mesure personnelle corrigible, aucune publication ni fausse occurrence.

**Déploiement, repli et rollback.** Flag chrono/enrichissement, conserver notes locales et migration compatible.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-VIS-11` — Chronomètre de file personnel | Mesure personnelle distincte des temps d'attente publics et de la durée du tour. |
| `MOB-VIS-12` — Journal enrichi | Pas de diagnostic ni de publication automatique ; temps incertains identifiés. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-080"></a>
### IMP-080 — Spectacles et mode économie

- **Statut :** à faire.
- **Train / horizon :** 1.2 / V2.
- **Dépendances directes :** [IMP-076](03-enrichissements-ios.md#imp-076), [IMP-024](01-pilote.md#imp-024), [IMP-079](03-enrichissements-ios.md#imp-079)
- **ECO :** `ECO-E03`, `ECO-E07`.
- **MOB responsables :** `MOB-VIS-13`, `MOB-VIS-14`.
- **UX concernées (principales) :** `UX-VIS-15`, `UX-ME-02`.
- **Zones impactées :** MOBILE UX-VIS-15/ME-02, scheduler et catalogue.

**Travail à réaliser.** Horaires spectacles autorisés et date/source, prochaine séance si connue, rappel facultatif ; mode énergie réduit animations/GPS visible et trafic, aucun suivi fond ; tests sur appareil.

**Tests et preuves.** Tests horaire inconnu/périmé, rappel/annulation, batterie, arrêt GPS, lecture locale.

**Acceptation / condition de passage.** Aucune séance ou siège inventé, fonctions essentielles restent utilisables batterie faible.

**Déploiement, repli et rollback.** Flag spectacles, réduire activité et conserver journal.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-VIS-13` — Mode spectacles | Pas de disponibilité de siège ou horaire inventé ; changement communiqué uniquement si source. |
| `MOB-VIS-14` — Mode économie de batterie | Batterie faible ne désactive pas saisie ni consultation essentielle. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

## 1.3 — Cartographie avancée et groupe sur place

**Objectif :** Proposer l'orientation avancée uniquement après validation de chemins et droits.

**Sortie attendue :** Gate carto E08 : graphe terrain qualifié, alternatives sourcées ; pas de promesse de navigation pour les autres parcs.

| Lot | Sujet | Dépendances directes | MOB |
|---|---|---|---:|
| [IMP-081](#imp-081) | Détection du parc au premier plan | [IMP-024](01-pilote.md#imp-024), [IMP-066](02-android-v1.md#imp-066) | 1 |
| [IMP-082](#imp-082) | Géoréférencement de plans autorisés | [IMP-025](01-pilote.md#imp-025), [IMP-063](02-android-v1.md#imp-063) | 1 |
| [IMP-083](#imp-083) | Graphe piéton et qualification terrain | [IMP-023](01-pilote.md#imp-023), [IMP-002](01-pilote.md#imp-002) | 0 |
| [IMP-084](#imp-084) | Itinéraire piéton local et variantes documentées | [IMP-083](03-enrichissements-ios.md#imp-083), [IMP-082](03-enrichissements-ios.md#imp-082) | 2 |
| [IMP-085](#imp-085) | Rendez-vous manuels et partage volontaire | [IMP-038](02-android-v1.md#imp-038), [IMP-070](03-enrichissements-ios.md#imp-070) | 1 |

<a id="imp-081"></a>
### IMP-081 — Détection du parc au premier plan

- **Statut :** à faire.
- **Train / horizon :** 1.3 / V2.
- **Dépendances directes :** [IMP-024](01-pilote.md#imp-024), [IMP-066](02-android-v1.md#imp-066)
- **ECO :** `ECO-E06`.
- **MOB responsables :** `MOB-MAP-11`.
- **UX concernées (principales) :** `UX-VIS-01`.
- **Zones impactées :** MOBILE GPS adapter / UX-VIS-01.

**Travail à réaliser.** Proposer parc proche à demande utilisateur, précision et parcs contigus, sélection manuelle et confirmation ; aucune session automatique ni permission fond.

**Tests et preuves.** Tests GPS approximatif/refus, parcs voisins, absence coordonnées, écran quitté et battery.

**Acceptation / condition de passage.** Parc proposé expliqué et confirmé, manuel toujours disponible.

**Déploiement, repli et rollback.** Flag détection ; retour recherche manuelle.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-MAP-11` — Détection du parc | Parcs contigus ou GPS imprécis => choix explicite. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-082"></a>
### IMP-082 — Géoréférencement de plans autorisés

- **Statut :** à faire.
- **Train / horizon :** 1.3 / V2.
- **Dépendances directes :** [IMP-025](01-pilote.md#imp-025), [IMP-063](02-android-v1.md#imp-063)
- **ECO :** `ECO-E08`.
- **MOB responsables :** `MOB-MAP-08`.
- **UX concernées (principales) :** `UX-VIS-05`.
- **Zones impactées :** API/catalogue de points de contrôle via circuit existant + MOBILE adapter.

**Travail à réaliser.** Vérifier droits transformation/overlay, modèle points de contrôle, résidu/précision et versions, validation terrain ; superposition GPS seulement si calage validé, plan millésime distinct.

**Tests et preuves.** Tests erreur contrôle, déformation/plan non calé, retrait, modes thème, mesure terrain et précision.

**Acceptation / condition de passage.** Overlay limité aux plans validés et clairement précis/approximatif ; sinon plan séparé.

**Déploiement, repli et rollback.** Flag overlay par plan, lecteur simple en repli.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-MAP-08` — Géoréférencement de plans | Plan déformé ou non validé désactive superposition GPS. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-083"></a>
### IMP-083 — Graphe piéton et qualification terrain

- **Statut :** à faire.
- **Train / horizon :** 1.3 / V2.
- **Dépendances directes :** [IMP-023](01-pilote.md#imp-023), [IMP-002](01-pilote.md#imp-002)
- **ECO :** `ECO-E08`.
- **MOB responsables :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **UX concernées (principales) :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **Zones impactées :** API/Application/Infrastructure ou données pack ; outils éditoriaux existants.

**Travail à réaliser.** Modèle graphe versionné chemins/entrées/obstacles/sens et attributs de pente/escaliers si sourcés, validation terrain et autorité, provenance/retirement ; données ajoutées via flux autorisé, pack licencié, coûts calcul/stockage. Ne pas dériver chemins de coordonnées seules.

**Tests et preuves.** Tests graphe disconnected, obstacle, voie interdite, entrée déplacée, révision et tests parcours réels ; preuve droits.

**Acceptation / condition de passage.** Au moins graphe pilote validé et versionné, sinon NO-GO routage ; état indépendant de carte.

**Déploiement, repli et rollback.** Flag routage et retrait graphe, fallback distance à vol d'oiseau.

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-084"></a>
### IMP-084 — Itinéraire piéton local et variantes documentées

- **Statut :** à faire.
- **Train / horizon :** 1.3 / V2.
- **Dépendances directes :** [IMP-083](03-enrichissements-ios.md#imp-083), [IMP-082](03-enrichissements-ios.md#imp-082)
- **ECO :** `ECO-E08`, `ECO-F03`.
- **MOB responsables :** `MOB-MAP-09`, `MOB-MAP-10`.
- **UX concernées (principales) :** `UX-VIS-08`.
- **Zones impactées :** MOBILE domain/graph/UX-VIS-08 + pack adapté.

**Travail à réaliser.** Routage sur graphe qualifié (algorithme déterministe, poids selon ADR), entrées, chemins et fermetures connues, estimation durée/distance, accessibilité par attributs sourcés et inconnues explicites. Pas de garantie praticable, pas de calcul quand graphe incomplet.

**Tests et preuves.** Tests obstacle/lac, chemin interdit, déconnexion, pente/escaliers inconnus, fermeture et graph versions ; validation terrain et performance offline.

**Acceptation / condition de passage.** Aucun trajet hors graphe validé ; alternative liste/direction approximative, restrictions non garanties.

**Déploiement, repli et rollback.** Flag routage par lieu/révision ; revenir carte/list sans perdre session.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-MAP-09` — Itinéraire piéton interne | Pas de traversée interdite ; chemins inconnus => direction approximative, aucun routage. |
| `MOB-MAP-10` — Itinéraire adapté | Pas de garantie d'accessibilité ni d'itinéraire praticable en absence de données. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-085"></a>
### IMP-085 — Rendez-vous manuels et partage volontaire

- **Statut :** à faire.
- **Train / horizon :** 1.3 / V2.
- **Dépendances directes :** [IMP-038](02-android-v1.md#imp-038), [IMP-070](03-enrichissements-ios.md#imp-070)
- **ECO :** `ECO-F03`, `ECO-F02`.
- **MOB responsables :** `MOB-FAM-05`.
- **UX concernées (principales) :** `UX-GRP-02`.
- **Zones impactées :** MOBILE UX-GRP-02 + système partage local.

**Travail à réaliser.** Choisir lieu/heure/note, partage explicite lien/code si contrat autorisé, affichage local hors connexion et fuseau parc ; aucun suivi individuel, aucune position publique automatique.

**Tests et preuves.** Tests offline, lieu inconnu, heure locale, partage annulation et privacy, accès lien.

**Acceptation / condition de passage.** Rendez-vous utilisable sans GPS permanent, consentement et pas de suivi.

**Déploiement, repli et rollback.** Flag lien ; garder note locale.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-FAM-05` — Points de rendez-vous | Possibilité de fonctionner par affichage du rendez-vous en mode avion. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

## 1.4 — Radar, notifications et fidélisation

**Objectif :** Proposer un canal natif facultatif, réutiliser WATCH et les sources éditoriales.

**Sortie attendue :** Gate E05 : consentement, arrêt et fréquence testés ; pas de deuxième système de notifications.

| Lot | Sujet | Dépendances directes | MOB |
|---|---|---|---:|
| [IMP-086](#imp-086) | Galeries autorisées, actualités et radar nouveautés | [IMP-066](02-android-v1.md#imp-066), [IMP-040](02-android-v1.md#imp-040) | 3 |
| [IMP-087](#imp-087) | Surveillances et centre de notifications existant | [IMP-086](03-enrichissements-ios.md#imp-086), [IMP-043](02-android-v1.md#imp-043) | 2 |
| [IMP-088](#imp-088) | Canal push appareil et envoi borné | [IMP-087](03-enrichissements-ios.md#imp-087), [IMP-042](02-android-v1.md#imp-042), [IMP-073](03-enrichissements-ios.md#imp-073) | 0 |
| [IMP-089](#imp-089) | Push opt-in, fréquence et destinations | [IMP-088](03-enrichissements-ios.md#imp-088), [IMP-087](03-enrichissements-ios.md#imp-087), [IMP-026](01-pilote.md#imp-026) | 3 |
| [IMP-090](#imp-090) | Alertes disponibilité choisies | [IMP-089](03-enrichissements-ios.md#imp-089), [IMP-074](03-enrichissements-ios.md#imp-074) | 1 |
| [IMP-091](#imp-091) | Accueil personnalisable et découverte explicable | [IMP-086](03-enrichissements-ios.md#imp-086), [IMP-087](03-enrichissements-ios.md#imp-087), [IMP-077](03-enrichissements-ios.md#imp-077) | 3 |

<a id="imp-086"></a>
### IMP-086 — Galeries autorisées, actualités et radar nouveautés

- **Statut :** à faire.
- **Train / horizon :** 1.4 / V2.
- **Dépendances directes :** [IMP-066](02-android-v1.md#imp-066), [IMP-040](02-android-v1.md#imp-040)
- **ECO :** `ECO-F07`.
- **MOB responsables :** `MOB-EXP-11`, `MOB-EXP-12`, `MOB-WATCH-06`.
- **UX concernées (principales) :** `UX-EXP-09`, `UX-EXP-10`.
- **Zones impactées :** MOBILE EXP-09/10, API Images/Videos/History existants.

**Travail à réaliser.** Images paginées/attribution/cache borné, liens vidéo Web si adaptés, articles/annonces factuels avec date/source/statut prévu/réalisé, suivi région/parc ; pas de téléchargement vidéo auto.

**Tests et preuves.** Tests droits/retiré, offline, annonce vs ouverture réelle, charge et tailles images, liens localisés.

**Acceptation / condition de passage.** Contenus utiles et sourcés ; aucune rumeur/événement inventé ni coût non approuvé.

**Déploiement, repli et rollback.** Flag média/actu par droit, fallback Web et cache autorisé.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-EXP-11` — Photos et vidéos | Téléchargements médias uniquement autorisés ; pas de préchargement de vidéos en données mobiles. |
| `MOB-EXP-12` — Actualités contextualisées | Ne pas présenter une rumeur comme annonce ; date, source et statut. |
| `MOB-WATCH-06` — Radar des nouveautés | Séparer annonce, date prévue et ouverture confirmée ; pas de rumeurs. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-087"></a>
### IMP-087 — Surveillances et centre de notifications existant

- **Statut :** à faire.
- **Train / horizon :** 1.4 / V2.
- **Dépendances directes :** [IMP-086](03-enrichissements-ios.md#imp-086), [IMP-043](02-android-v1.md#imp-043)
- **ECO :** `ECO-E05`, `ECO-F07`.
- **MOB responsables :** `MOB-WATCH-04`, `MOB-WATCH-05`.
- **UX concernées (principales) :** `UX-COL-02`, `UX-NOT-01`.
- **Zones impactées :** MOBILE UX-COL-02/NOT-01 ; API WatchSubscriptions/UserNotifications.

**Travail à réaliser.** Abonnements/pause/suppression, notification factuelle/live autorisée, lu/non lu et liens, source/date, cache privé et préférences existantes ; ne pas réimplémenter WATCH.

**Tests et preuves.** Tests compte/role, mute, TTL/live, notifications lues Web/mobile, cache, droits et lien expiré.

**Acceptation / condition de passage.** Centre unique Web/mobile, données privées et sources distinctes.

**Déploiement, repli et rollback.** Flag canal UI, repli centre Web ; pas de push avant consentement.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-WATCH-04` — Surveillances | Réutiliser WatchSubscriptions ; pas de nouvelle table de préférences concurrente. |
| `MOB-WATCH-05` — Centre de notifications | Actions convergentes et deep links valides ; aucune donnée d'un autre compte. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-088"></a>
### IMP-088 — Canal push appareil et envoi borné

- **Statut :** à faire.
- **Train / horizon :** 1.4 / V2.
- **Dépendances directes :** [IMP-087](03-enrichissements-ios.md#imp-087), [IMP-042](02-android-v1.md#imp-042), [IMP-073](03-enrichissements-ios.md#imp-073)
- **ECO :** `ECO-E05`.
- **MOB responsables :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **UX concernées (principales) :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **Zones impactées :** API/Application/Infrastructure notifications ; MOBILE token adapter minimal.

**Travail à réaliser.** Ajouter canal FCM puis APNs préparé via port seulement après revue SDK/coût/données, token par appareil et ownership, révocation, minimal payload sans positions/journal, dédup, préférences, fréquence et quotas, retry borné ; environnement de test séparé. Aucun secret serveur dans app.

**Tests et preuves.** Tests opt-in/out, token rotate/revoke, A/B, échec provider/429, dédup/quotas, absence données privées et regression email.

**Acceptation / condition de passage.** Canal serveur flag off par défaut, pas de double notification ni marketing forcé.

**Déploiement, repli et rollback.** Kill switch provider/catégorie, révocation tokens et arrêt job ; centre existant conservé.

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-089"></a>
### IMP-089 — Push opt-in, fréquence et destinations

- **Statut :** à faire.
- **Train / horizon :** 1.4 / V2.
- **Dépendances directes :** [IMP-088](03-enrichissements-ios.md#imp-088), [IMP-087](03-enrichissements-ios.md#imp-087), [IMP-026](01-pilote.md#imp-026)
- **ECO :** `ECO-E05`.
- **MOB responsables :** `MOB-NOT-01`, `MOB-NOT-03`, `MOB-NOT-04`.
- **UX concernées (principales) :** `UX-NOT-02`, `UX-SYS-03`.
- **Zones impactées :** MOBILE UX-NOT-02/SYS-03, permissions OS.

**Travail à réaliser.** Demander permission lors d'activation, catégories/cadence/heures calmes, pause/désinscription, payload minimal et validation deep link/rôle/visibilité à ouverture, pas de détail privé lockscreen. Refus n'affecte pas noyau.

**Tests et preuves.** Tests permission refusée/révoquée, lien invalidé, compte switch, token expiré, fréquence et mode avion, vraie livraison test Android.

**Acceptation / condition de passage.** Opt-in et désinscription effectifs, notifications bornées et destination sûre.

**Déploiement, repli et rollback.** Stop push/catégories et tokens ; centre consultable sans push.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-NOT-01` — Push de suivis | Refus sans impact ; aucun détail privé ou localisation en payload. |
| `MOB-NOT-03` — Paramètres de fréquence | Respect de la préférence et absence de spam ; ne pas demander permission au lancement. |
| `MOB-NOT-04` — Ouvrir la bonne destination | Pas de route admin ni page privée révélée sur écran verrouillé. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-090"></a>
### IMP-090 — Alertes disponibilité choisies

- **Statut :** à faire.
- **Train / horizon :** 1.4 / V2.
- **Dépendances directes :** [IMP-089](03-enrichissements-ios.md#imp-089), [IMP-074](03-enrichissements-ios.md#imp-074)
- **ECO :** `ECO-E02`, `ECO-E05`.
- **MOB responsables :** `MOB-LIVE-09`.
- **UX concernées (principales) :** `UX-NOT-01`.
- **Zones impactées :** MOBILE UX-NOT-01/02 ; API LiveAlerts existants.

**Travail à réaliser.** Abonnement attraction/retour en fonctionnement/seuil attente uniquement source fraîche et autorisée, fréquence/opt-in et âge, notif signal minimal et récupération autorisée.

**Tests et preuves.** Tests source TTL, flag off, seuil répété, désabonnement, timeout et quotas, aucune notif de donnée expirée.

**Acceptation / condition de passage.** Pas de spam ni promesse instantanée ; source et état visibles.

**Déploiement, repli et rollback.** Kill switch live-alert par source/catégorie, annuler jobs.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-LIVE-09` — Alertes de disponibilité | Opt-in et fréquence bornée ; pas de spam ni promesse d'événement immédiat. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-091"></a>
### IMP-091 — Accueil personnalisable et découverte explicable

- **Statut :** à faire.
- **Train / horizon :** 1.4 / V2.
- **Dépendances directes :** [IMP-086](03-enrichissements-ios.md#imp-086), [IMP-087](03-enrichissements-ios.md#imp-087), [IMP-077](03-enrichissements-ios.md#imp-077)
- **ECO :** `ECO-F06`.
- **MOB responsables :** `MOB-APP-11`, `MOB-EXP-14`, `MOB-WATCH-08`.
- **UX concernées (principales) :** `UX-APP-03`, `UX-COL-03`.
- **Zones impactées :** MOBILE APP-03/COL-03, listes privées locales.

**Travail à réaliser.** Suggestions selon envies explicites, proximité et parcs non enregistrés, contrôle modules, reset ; collections thématiques distinctes de favoris, tags/ordre local et export selon format, pas de profilage opaque.

**Tests et preuves.** Tests profil vide, offline, préférences désactivées, cible retirée, absence GPS et non-visité inconnu ; export privé.

**Acceptation / condition de passage.** Utilisateur comprend et désactive la personnalisation ; pas de stockage concurrent pour favoris.

**Déploiement, repli et rollback.** Flag personnalisation, revenir accueil stable.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-APP-11` — Personnalisation d'accueil | L'utilisateur peut réinitialiser et comprendre les suggestions. |
| `MOB-EXP-14` — Découverte personnalisée | Expliquer les facteurs et ne pas assimiler absence de visite enregistrée à absence réelle de visite. |
| `MOB-WATCH-08` — Collections thématiques | Aucun changement des favoris existants ; export et suppression. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

## 1.5 — Passeport enrichi, atlas et partage

**Objectif :** Faire du carnet une raison de revenir hors parc.

**Sortie attendue :** Exports et partages réversibles, statistiques sourcées ; stockage local des souvenirs par défaut.

| Lot | Sujet | Dépendances directes | MOB |
|---|---|---|---:|
| [IMP-092](#imp-092) | Histoire, lignées et contexte des anciennes visites | [IMP-053](02-android-v1.md#imp-053), [IMP-086](03-enrichissements-ios.md#imp-086) | 2 |
| [IMP-093](#imp-093) | Statistiques avancées, crédits et carte personnelle | [IMP-092](03-enrichissements-ios.md#imp-092), [IMP-055](02-android-v1.md#imp-055) | 3 |
| [IMP-094](#imp-094) | Export dédié du carnet et transfert contrôlé | [IMP-060](02-android-v1.md#imp-060), [IMP-093](03-enrichissements-ios.md#imp-093) | 3 |
| [IMP-095](#imp-095) | Souvenirs privés et carte souvenir | [IMP-092](03-enrichissements-ios.md#imp-092), [IMP-053](02-android-v1.md#imp-053) | 2 |
| [IMP-096](#imp-096) | Recaps partageables et comparaison consentie | [IMP-093](03-enrichissements-ios.md#imp-093), [IMP-095](03-enrichissements-ios.md#imp-095), [IMP-087](03-enrichissements-ios.md#imp-087) | 2 |

<a id="imp-092"></a>
### IMP-092 — Histoire, lignées et contexte des anciennes visites

- **Statut :** à faire.
- **Train / horizon :** 1.5 / V2.
- **Dépendances directes :** [IMP-053](02-android-v1.md#imp-053), [IMP-086](03-enrichissements-ios.md#imp-086)
- **ECO :** `ECO-F07`, `ECO-F06`.
- **MOB responsables :** `MOB-EXP-13`, `MOB-PASS-10`.
- **UX concernées (principales) :** `UX-EXP-11`.
- **Zones impactées :** MOBILE UX-EXP-11/PASS détail, API HIST existant.

**Travail à réaliser.** Frises/états à une date/compare et lignée, ancienne visite avec date partielle, ouverture Web du détail ; documenter ambiguïtés et preuves, aucune reconstitution imaginaire ni changement ID automatique.

**Tests et preuves.** Tests parc à date partielle, relocation, éléments disparus, lacunes, historique offline daté, UI accessible.

**Acceptation / condition de passage.** Contexte historique cohérent avec HIST et PASS ; aucun rapprochement silencieux.

**Déploiement, repli et rollback.** Flag historique, fallback lien Web et carnet intact.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-EXP-13` — Histoire et lignées | Préserver dates partielles, preuves et incertitudes ; contenu lourd en ligne ou via Web. |
| `MOB-PASS-10` — Contexte historique | Pas de reconstitution factice ; ouvrir histoire détaillée sur Web. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-093"></a>
### IMP-093 — Statistiques avancées, crédits et carte personnelle

- **Statut :** à faire.
- **Train / horizon :** 1.5 / V2.
- **Dépendances directes :** [IMP-092](03-enrichissements-ios.md#imp-092), [IMP-055](02-android-v1.md#imp-055)
- **ECO :** `ECO-F04`, `ECO-F06`.
- **MOB responsables :** `MOB-PASS-08`, `MOB-PASS-09`, `MOB-WATCH-07`.
- **UX concernées (principales) :** `UX-PASS-05`, `UX-PASS-06`.
- **Zones impactées :** MOBILE UX-PASS-05/06 ; API stats existante.

**Travail à réaliser.** Graphiques/tableaux par période/parc/type/constructeur, crédits selon convention explicite/versionnée et lignée, carte progression par faits déclarés (pas GPS trace), objectifs futurs distincts, filtre et inconnu.

**Tests et preuves.** Tests plusieurs tours/une attraction, lignée ambiguë, données partielles/absence visite, unités et a11y, Web stats.

**Acceptation / condition de passage.** Stats cohérentes avec méthode et explicites ; pas de pression ni ranking de vitesse.

**Déploiement, repli et rollback.** Flag atlas/graphique, conserver liste et stats de base.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-PASS-08` — Statistiques avancées | Éviter double compte des lignées et unités ; expliquer dénominateurs et périodes. |
| `MOB-PASS-09` — Collection de passionné | Crédit = convention personnelle/documentée ; coaster fermé et relocation traités selon règles de lignée. |
| `MOB-WATCH-07` — Carte de progression | Une visite inconnue reste non renseignée ; aucun classement public par défaut. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-094"></a>
### IMP-094 — Export dédié du carnet et transfert contrôlé

- **Statut :** à faire.
- **Train / horizon :** 1.5 / V2.
- **Dépendances directes :** [IMP-060](02-android-v1.md#imp-060), [IMP-093](03-enrichissements-ios.md#imp-093)
- **ECO :** `ECO-D05`, `ECO-D06`.
- **MOB responsables :** `MOB-PASS-11`, `MOB-OFF-11`, `MOB-SYNC-10`.
- **UX concernées (principales) :** `UX-PASS-07`, `UX-ME-09`.
- **Zones impactées :** MOBILE UX-PASS-07/ME-09 ; API PassportExports existant.

**Travail à réaliser.** Export carnet propriétaire, format local portable versionné si droits, preview/import contrôlé (local seulement, pas import tiers V3), reprise nouveau téléphone compte/serveur ; pas de secret ni données d'autre compte, avertir carnet anonyme non sauvegardé perdu.

**Tests et preuves.** Tests fichier corrompu/schema inconnu/owner, export expiré, réimport duplicate, restauration et permissions OS.

**Acceptation / condition de passage.** Export daté/privé, transfert ne perd pas ni ne duplique, pas de promesse de récupération sans sauvegarde.

**Déploiement, repli et rollback.** Flag import/transfer, garder export serveur et données locales originales.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-PASS-11` — Export du carnet | Demande propriétaire authentifiée, export daté et non public par défaut. |
| `MOB-OFF-11` — Export/import local contrôlé | Ne pas importer de secrets, pack tiers non signé/validé ou données privées d'un autre compte. |
| `MOB-SYNC-10` — Transfert d'appareil | Ne pas promettre récupération d'un journal anonyme perdu sans export. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-095"></a>
### IMP-095 — Souvenirs privés et carte souvenir

- **Statut :** à faire.
- **Train / horizon :** 1.5 / V2.
- **Dépendances directes :** [IMP-092](03-enrichissements-ios.md#imp-092), [IMP-053](02-android-v1.md#imp-053)
- **ECO :** `ECO-F05`.
- **MOB responsables :** `MOB-PASS-12`, `MOB-SHARE-04`.
- **UX concernées (principales) :** `UX-PASS-08`, `UX-SHR-01`.
- **Zones impactées :** MOBILE DB/media picker/UX-PASS-08/SHR-01.

**Travail à réaliser.** Photo sélectionnée via picker OS, légende/date/notes, EXIF minimisé, quotas et suppression locale ; carte souvenir image à partir champs choisis et assets autorisés, preview et partage OS volontaire, pas d'upload.

**Tests et preuves.** Tests refus, espace faible, photo/EXIF, suppression, offline, rotation et partage annulation.

**Acceptation / condition de passage.** Souvenirs privés locaux et carte générée seulement avec droits ; aucune publication automatique.

**Déploiement, repli et rollback.** Flag médias/image share, conserver journal et supprimer seulement à choix.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-PASS-12` — Souvenirs privés | Sélection photo système, EXIF/localisation traités, aucun accès global aux photos sans besoin. |
| `MOB-SHARE-04` — Carte souvenir locale | Prévisualisation, sélection des champs, aucune publication automatique. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-096"></a>
### IMP-096 — Recaps partageables et comparaison consentie

- **Statut :** à faire.
- **Train / horizon :** 1.5 / V2.
- **Dépendances directes :** [IMP-093](03-enrichissements-ios.md#imp-093), [IMP-095](03-enrichissements-ios.md#imp-095), [IMP-087](03-enrichissements-ios.md#imp-087)
- **ECO :** `ECO-F05`, `ECO-F06`.
- **MOB responsables :** `MOB-SHARE-02`, `MOB-SHARE-03`.
- **UX concernées (principales) :** `UX-SHR-01`, `UX-SHR-02`.
- **Zones impactées :** MOBILE UX-SHR-01/02 ; API SHARE existant.

**Travail à réaliser.** Preview exacte des champs visite/année/profil, snapshots serveur, publier explicitement/rotation/révocation, invitations comparaison bilatérale et classement. URL localisée/repli Web ; cache et droits inchangés, pas de publication offline.

**Tests et preuves.** Tests preview vs snapshot, owner, token opaque/expiry, retrait et révocation cache, consentement avant comparaison, U12.

**Acceptation / condition de passage.** Seuls champs choisis publics, révocation testée ; aucune donnée privée implicite.

**Déploiement, repli et rollback.** Flag publication et rotation/révocation disponibles ; garder draft privé.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-SHARE-02` — Récapitulatif partageable | Révocation, rotation et cache contrôlés ; pas de donnée privée implicite. |
| `MOB-SHARE-03` — Classements et comparaison consentie | Consentement bilatéral et pas d'exposition avant acceptation. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

## 1.6 — Exploitation, appareil et contribution encadrée

**Objectif :** Consolider les opérations sans ouvrir trop tôt la contribution publique.

**Sortie attendue :** Gate V2 par capacité : données/valeur/modération et budgets prouvés ; aucune communauté ouverte sans moyens.

| Lot | Sujet | Dépendances directes | MOB |
|---|---|---|---:|
| [IMP-097](#imp-097) | Gestion des appareils et révocation distante | [IMP-043](02-android-v1.md#imp-043), [IMP-060](02-android-v1.md#imp-060) | 1 |
| [IMP-098](#imp-098) | Signalement terrain structuré et triage | [IMP-059](02-android-v1.md#imp-059), [IMP-073](03-enrichissements-ios.md#imp-073) | 1 |
| [IMP-099](#imp-099) | Recette transverse et gates E/F partielles | [IMP-067](03-enrichissements-ios.md#imp-067), [IMP-084](03-enrichissements-ios.md#imp-084), [IMP-078](03-enrichissements-ios.md#imp-078), [IMP-089](03-enrichissements-ios.md#imp-089), [IMP-090](03-enrichissements-ios.md#imp-090), [IMP-096](03-enrichissements-ios.md#imp-096), [IMP-094](03-enrichissements-ios.md#imp-094), [IMP-091](03-enrichissements-ios.md#imp-091), [IMP-098](03-enrichissements-ios.md#imp-098), [IMP-097](03-enrichissements-ios.md#imp-097), [IMP-072](03-enrichissements-ios.md#imp-072), [IMP-068](03-enrichissements-ios.md#imp-068), [IMP-080](03-enrichissements-ios.md#imp-080), [IMP-079](03-enrichissements-ios.md#imp-079), [IMP-085](03-enrichissements-ios.md#imp-085) | 0 |

<a id="imp-097"></a>
### IMP-097 — Gestion des appareils et révocation distante

- **Statut :** à faire.
- **Train / horizon :** 1.6 / V2.
- **Dépendances directes :** [IMP-043](02-android-v1.md#imp-043), [IMP-060](02-android-v1.md#imp-060)
- **ECO :** `ECO-D02`, `ECO-D06`.
- **MOB responsables :** `MOB-ID-11`.
- **UX concernées (principales) :** `UX-ID-02`.
- **Zones impactées :** MOBILE UX-ID-02 ; API sessions appareil existant.

**Travail à réaliser.** Afficher sessions et activité non précise, révocation volontaire, distinction offline et prochaine revalidation ; éviter exposer identifiant secret, retour à compte courant.

**Tests et preuves.** Tests A/B, révoquer autre appareil et appareil courant, offline et token rotation, cache purge.

**Acceptation / condition de passage.** Révocation effective à reconnexion, limite offline expliquée.

**Déploiement, repli et rollback.** Flag liste appareil, garder révocation serveur/support.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-ID-11` — Appareils et révocation distante | Appareil révoqué cesse de synchroniser au retour réseau ; limite du offline expliquée. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-098"></a>
### IMP-098 — Signalement terrain structuré et triage

- **Statut :** à faire.
- **Train / horizon :** 1.6 / V2.
- **Dépendances directes :** [IMP-059](02-android-v1.md#imp-059), [IMP-073](03-enrichissements-ios.md#imp-073)
- **ECO :** `ECO-E04`.
- **MOB responsables :** `MOB-DATA-02`.
- **UX concernées (principales) :** `UX-DATA-02`.
- **Zones impactées :** MOBILE UX-DATA-02 + API workflow signalement/admin existant.

**Travail à réaliser.** Proposer horaire/position/photo explicitement, précision/source/date, validation/rate limits, suivi minimal et triage admin. Pas de GPS brut automatique ni modification directe ; données catalogue via PARK_DATA_EDITOR, droit photo et suppression.

**Tests et preuves.** Tests refus photo/GPS, qualité source, spam, offline draft si permis, cross-user, triage et absence de publication auto.

**Acceptation / condition de passage.** Signalement modéré et traçable, charge opérable ; aucune donnée privée publiée.

**Déploiement, repli et rollback.** Flag envoi et file modération ; repli contact.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-DATA-02` — Signalement structuré de terrain | Aucune collecte GPS automatique ; pas d'acceptation sans validation. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-099"></a>
### IMP-099 — Recette transverse et gates E/F partielles

- **Statut :** à faire.
- **Train / horizon :** 1.6 / V2.
- **Dépendances directes :** [IMP-067](03-enrichissements-ios.md#imp-067), [IMP-084](03-enrichissements-ios.md#imp-084), [IMP-078](03-enrichissements-ios.md#imp-078), [IMP-089](03-enrichissements-ios.md#imp-089), [IMP-090](03-enrichissements-ios.md#imp-090), [IMP-096](03-enrichissements-ios.md#imp-096), [IMP-094](03-enrichissements-ios.md#imp-094), [IMP-091](03-enrichissements-ios.md#imp-091), [IMP-098](03-enrichissements-ios.md#imp-098), [IMP-097](03-enrichissements-ios.md#imp-097), [IMP-072](03-enrichissements-ios.md#imp-072), [IMP-068](03-enrichissements-ios.md#imp-068), [IMP-080](03-enrichissements-ios.md#imp-080), [IMP-079](03-enrichissements-ios.md#imp-079), [IMP-085](03-enrichissements-ios.md#imp-085)
- **ECO :** `ECO-E01`, `ECO-E02`, `ECO-E03`, `ECO-E04`, `ECO-E05`, `ECO-E06`, `ECO-E07`, `ECO-E08`, `ECO-F03`, `ECO-F05`, `ECO-F06`, `ECO-F07`.
- **MOB responsables :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **UX concernées (principales) :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **Zones impactées :** Tests/ops/docs ; aucune capacité supplémentaire.

**Travail à réaliser.** Rejouer scénarios V2, mesurer adoption/utilité vs V1, coûts stockage/CPU et batterie, vie privée/notifications, cache et conflits TRIP, partage, droits et graphe. E04 admin natif et E06 geofencing fond restent V3 ; Gate E complète pas déclarée avant décision correspondante. Identifier chaque fonction conditionnelle non qualifiée et garder off.

**Tests et preuves.** Recette live TTL, refus push/GPS, parcours voyage, atlas, partage, export, route terrain, accessibilité, budget, migration et rollbacks.

**Acceptation / condition de passage.** Chaque fonction activée possède preuve et kill switch, aucune dépendance conditionnelle bloque noyau ; statut détaillé E/F et décision owner.

**Déploiement, repli et rollback.** Couper capacité défaillante, retour V1 stable/forward fix ; pas de gate globale fictive.

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

## 1.7 — iOS — parité et publication indépendante

**Objectif :** Porter le cœur Android déjà éprouvé, sans réécrire le backend ni attendre toutes les expérimentations.

**Sortie attendue :** Gate Apple indépendante : build signée sur iPhone, parité P/V1 et fonctions iOS retenues, règles Apple et TestFlight vérifiés ; publication uniquement après GO.

| Lot | Sujet | Dépendances directes | MOB |
|---|---|---|---:|
| [IMP-100](#imp-100) | Adapter les intégrations natives iOS et parité | [IMP-099](03-enrichissements-ios.md#imp-099), [IMP-008](01-pilote.md#imp-008) | 0 |
| [IMP-101](#imp-101) | TestFlight, conformité Apple et publication | [IMP-100](03-enrichissements-ios.md#imp-100) | 1 |

<a id="imp-100"></a>
### IMP-100 — Adapter les intégrations natives iOS et parité

- **Statut :** à faire.
- **Train / horizon :** 1.7 / V2.
- **Dépendances directes :** [IMP-099](03-enrichissements-ios.md#imp-099), [IMP-008](01-pilote.md#imp-008)
- **ECO :** `ECO-A02`, `ECO-A06`, `ECO-C05`.
- **MOB responsables :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **UX concernées (principales) :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **Zones impactées :** MOBILE/iosApp, iosMain, CI macOS.

**Travail à réaliser.** Reprendre commonMain/CMP, adaptateurs réels carte offline, GPS permission premier plan, fichiers/SQLite et migrations, secure storage/keychain, navigateur système, Universal Links, safe areas/back/VoiceOver, sélecteur photo, notifications si V2 retenu ; aucune implémentation Android transposée aveuglément. Vérifier Apple login et identité selon règles actuelles.

**Tests et preuves.** iPhone réel, compilation/signature Xcode, P/V1 U01–U20 applicables, UI/safe area, mode avion, process kill, cross-user, appareil révoqué ; comparer budgets Android/iOS.

**Acceptation / condition de passage.** Parité cœur P/V1 réellement prouvée, différences OS documentées ; V2 optionnels flag off si non testés.

**Déploiement, repli et rollback.** Flag par plateforme ; ne pas bloquer Android ; no-go Apple si matériel/compte/SDK indisponible.

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-101"></a>
### IMP-101 — TestFlight, conformité Apple et publication

- **Statut :** à faire.
- **Train / horizon :** 1.7 / V2.
- **Dépendances directes :** [IMP-100](03-enrichissements-ios.md#imp-100)
- **ECO :** `ECO-A06`, `ECO-D06`.
- **MOB responsables :** `MOB-OPS-12`.
- **UX concernées (principales) :** `UX-OPS-01`.
- **Zones impactées :** MOBILE iOS release, CI, docs stores.

**Travail à réaliser.** Revalider exigences App Store en vigueur (compte, certificats/profils, privacy manifest/labels, SDK, permissions, suppression, login), version marketing/build monotone et signature protégée ; distribution TestFlight, tests physiques et revue, captures honnêtes et support, GO owner avant soumission/rollout.

**Tests et preuves.** Tests IPA signée, configuration entitlements/Universal Links, TestFlight, privacy inventory et sécurité, app migration/rollback, accès réel store si approuvé.

**Acceptation / condition de passage.** Publication iOS seulement après approbation et vérification réelles, Android inchangé ; aucun frais engagé sans accord.

**Déploiement, repli et rollback.** Stop rollout, kill switch plateforme et hotfix build supérieur ; pas de promesse downgrade store.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-OPS-12` — Publication iOS | Parité du cœur P/V1, adaptation des fonctionnalités OS et gate Apple indépendante. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.
