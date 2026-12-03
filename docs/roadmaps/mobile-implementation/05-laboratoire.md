# Roadmap mobile — Laboratoire conditionnel

> Horizon LAB · proposition du 3 décembre 2026. [Index et règles](../mobile-implementation-roadmap.md) · [Matrice exhaustive](06-tracabilite.md) · [Périmètre MOB](../../product/mobile-functional-scope-2026-12-03.md) · [UX](../mobile-ux-ui-design-2026-12-03.md).
>
> 14 lots conditionnels, 19 exigences MOB affectées. Statut de départ : **non démarré**. Les numéros IMP sont des identifiants de backlog, pas des numéros GitHub. Les versions sont des trains cibles, à ajuster aux releases réelles. Un lot ne démarre qu'après ses dépendances et gates ; tous les lots exécutables appliquent la Definition of Ready/Done et les règles de rollback de l'index. Une PR de cadrage/spike/recette n'est pas une livraison de capacité.

## LAB — Laboratoire et partenariats conditionnels

**Objectif :** Préserver toutes les pistes sans calendrier ni obligation de développement.

**Sortie attendue :** Chaque exploration = mini business case + preuve valeur/droits/permissions/coût + décision indépendante. Un prototype ne vaut pas livraison. Si GO, créer roadmap/PR produit séparées et reprendre tests MOB.

| Lot | Sujet | Dépendances directes | MOB |
|---|---|---|---:|
| [IMP-118](#imp-118) | Park Rewind immersif et carte souvenir évolutive | [IMP-092](03-enrichissements-ios.md#imp-092), [IMP-093](03-enrichissements-ios.md#imp-093) | 2 |
| [IMP-119](#imp-119) | Park DNA et Passeport universel enrichi | [IMP-093](03-enrichissements-ios.md#imp-093), [IMP-092](03-enrichissements-ios.md#imp-092) | 2 |
| [IMP-120](#imp-120) | Comparateur de scénarios de journée | [IMP-078](03-enrichissements-ios.md#imp-078), [IMP-084](03-enrichissements-ios.md#imp-084) | 2 |
| [IMP-121](#imp-121) | Intégrations OS et widgets avancés | [IMP-115](04-ecosysteme.md#imp-115) | 1 |
| [IMP-122](#imp-122) | Live Activity / notification persistante | [IMP-089](03-enrichissements-ios.md#imp-089), [IMP-079](03-enrichissements-ios.md#imp-079), [IMP-100](03-enrichissements-ios.md#imp-100) | 1 |
| [IMP-123](#imp-123) | Wear OS / watchOS | [IMP-066](02-android-v1.md#imp-066) | 1 |
| [IMP-124](#imp-124) | AR pour repères et histoire | [IMP-118](05-laboratoire.md#imp-118), [IMP-084](03-enrichissements-ios.md#imp-084) | 1 |
| [IMP-125](#imp-125) | BLE/beacons et indoor | [IMP-084](03-enrichissements-ios.md#imp-084) | 1 |
| [IMP-126](#imp-126) | QR/NFC volontaire et activités partenaires | [IMP-102](04-ecosysteme.md#imp-102) | 2 |
| [IMP-127](#imp-127) | Partenariat accessibilité vérifiée | [IMP-084](03-enrichissements-ios.md#imp-084) | 1 |
| [IMP-128](#imp-128) | Portail partenaires et interopérabilité | [IMP-106](04-ecosysteme.md#imp-106), [IMP-113](04-ecosysteme.md#imp-113) | 2 |
| [IMP-129](#imp-129) | Événements et rencontres encadrées | [IMP-107](04-ecosysteme.md#imp-107), [IMP-102](04-ecosysteme.md#imp-102) | 1 |
| [IMP-130](#imp-130) | Média propriétaire | [IMP-112](04-ecosysteme.md#imp-112), [IMP-086](03-enrichissements-ios.md#imp-086) | 1 |
| [IMP-131](#imp-131) | Billetterie/passes et wallet partenaires | [IMP-128](05-laboratoire.md#imp-128) | 1 |

<a id="imp-118"></a>
### IMP-118 — Park Rewind immersif et carte souvenir évolutive

- **Statut :** à faire / expérimentation conditionnelle, aucune implémentation engagée.
- **Train / horizon :** LAB / LAB.
- **Dépendances directes :** [IMP-092](03-enrichissements-ios.md#imp-092), [IMP-093](03-enrichissements-ios.md#imp-093)
- **ECO :** `ECO-G04`.
- **MOB responsables :** `MOB-LAB-01`, `MOB-LAB-02`.
- **UX concernées (principales) :** `UX-EXP-11`, `UX-PASS-06`.
- **Zones impactées :** Prototype isolé, HIST et plans autorisés.

**Travail à réaliser.** Étudier navigation temporelle états/lignées, plans historiques autorisés et zones explorées dérivées du journal, pas trace GPS ; comparer UX actuelle à expérience historique, preuve et souvenir distincts.

**Tests et preuves.** Prototype sur sources historiques vérifiées, dates partielles, droits/transformation, accès 2D et test utilisateur.

**Acceptation / condition de passage.** GO seulement si utilité/droits/couverture, pas de reconstitution inventée ; sinon NO-GO conservé.

**Déploiement, repli et rollback.** Aucun déploiement public, assets licenciés seulement.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-LAB-01` — Park Rewind | Distinguer souvenir déclaré, fait historique et lacune ; aucun itinéraire historique inventé. |
| `MOB-LAB-02` — Carte souvenir évolutive | Zones approximatives et données privées ; aucune mesure de présence implicite. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Décision GO/NO-GO d'exploration, pas de statut livré sur une étude.

<a id="imp-119"></a>
### IMP-119 — Park DNA et Passeport universel enrichi

- **Statut :** à faire / expérimentation conditionnelle, aucune implémentation engagée.
- **Train / horizon :** LAB / LAB.
- **Dépendances directes :** [IMP-093](03-enrichissements-ios.md#imp-093), [IMP-092](03-enrichissements-ios.md#imp-092)
- **ECO :** `ECO-F04`, `ECO-F06`.
- **MOB responsables :** `MOB-LAB-03`, `MOB-LAB-04`.
- **UX concernées (principales) :** `UX-PASS-06`.
- **Zones impactées :** Prototype local, PASS/HIST existants.

**Travail à réaliser.** Profil de goûts explicable à partir faits/notes choisis, conventions crédit et lignées versionnées, comparaisons volontaires et incertitude ; éviter profilage sensible et faible échantillon trompeur.

**Tests et preuves.** Jeu d'évaluation déterministe, biais/absence de données, privacy et compatibilité PASS.

**Acceptation / condition de passage.** Valeur au-delà stats simples et règles de crédit acceptées, pas de score public imposé.

**Déploiement, repli et rollback.** Isolé, aucune migration PASS sans nouvelle PR.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-LAB-03` — Park DNA | Pas de profilage sensible ni vérité fondée sur faible échantillon. |
| `MOB-LAB-04` — Passeport universel enrichi | Méthode de crédit versionnée et incertitudes ; validation contre PASS/HIST. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Décision GO/NO-GO d'exploration, pas de statut livré sur une étude.

<a id="imp-120"></a>
### IMP-120 — Comparateur de scénarios de journée

- **Statut :** à faire / expérimentation conditionnelle, aucune implémentation engagée.
- **Train / horizon :** LAB / LAB.
- **Dépendances directes :** [IMP-078](03-enrichissements-ios.md#imp-078), [IMP-084](03-enrichissements-ios.md#imp-084)
- **ECO :** `ECO-E03`.
- **MOB responsables :** `MOB-LIVE-12`, `MOB-LAB-06`.
- **UX concernées (principales) :** `UX-LAB-05`.
- **Zones impactées :** Prototype déterministe local/mesures.

**Travail à réaliser.** Comparer options calme/courte/intense/groupe sous chemins, horaires, préférences, inconnues et temps restant ; benchmark contre heuristique simple. Pas de LLM obligatoire ni promesse optimum.

**Tests et preuves.** Fixtures autorisées et tests contraintes, chemins/TTL manquants, comparaison temps/qualité/coût, explication.

**Acceptation / condition de passage.** GO si amélioration mesurée et coût faible ; sinon conserver boussole.

**Déploiement, repli et rollback.** Aucun calcul lourd serveur par défaut, flag expérimental off.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-LIVE-12` — Optimisation multi-objectifs | Pas de promesse de journée optimale, benchmark contre heuristique simple et explicabilité obligatoire. |
| `MOB-LAB-06` — Assistant de scénarios déterministe | Résultat calculé avec données vérifiables, tests et explication ; aucune promesse de trajet/attente. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Décision GO/NO-GO d'exploration, pas de statut livré sur une étude.

<a id="imp-121"></a>
### IMP-121 — Intégrations OS et widgets avancés

- **Statut :** à faire / expérimentation conditionnelle, aucune implémentation engagée.
- **Train / horizon :** LAB / LAB.
- **Dépendances directes :** [IMP-115](04-ecosysteme.md#imp-115)
- **ECO :** `ECO-G01`.
- **MOB responsables :** `MOB-APP-12`.
- **UX concernées (principales) :** `UX-NAT-03`.
- **Zones impactées :** Prototype Android/iOS natif.

**Travail à réaliser.** Étudier raccourcis app, recherche OS et partage natif uniquement contenus explicitement autorisés ; privacy lockscreen/indexation et frais de maintenance.

**Tests et preuves.** Tests contenu privé non indexé, action raccourci, données anciennes, battery et version OS.

**Acceptation / condition de passage.** Utilité et confidentialité prouvées, sinon pas de lancement.

**Déploiement, repli et rollback.** Pas d'indexation privée ni dépendance store obligatoire.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-APP-12` — Écosystème OS | Aucune donnée de visite privée indexée ou affichée sur écran verrouillé sans choix. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Décision GO/NO-GO d'exploration, pas de statut livré sur une étude.

<a id="imp-122"></a>
### IMP-122 — Live Activity / notification persistante

- **Statut :** à faire / expérimentation conditionnelle, aucune implémentation engagée.
- **Train / horizon :** LAB / LAB.
- **Dépendances directes :** [IMP-089](03-enrichissements-ios.md#imp-089), [IMP-079](03-enrichissements-ios.md#imp-079), [IMP-100](03-enrichissements-ios.md#imp-100)
- **ECO :** `ECO-G02`.
- **MOB responsables :** `MOB-NOT-06`.
- **UX concernées (principales) :** `UX-LAB-02`.
- **Zones impactées :** Prototype plateforme isolé.

**Travail à réaliser.** Session courte active et action rapide avec arrêt fiable, consentement et durée limitée, aucun GPS/foreground service artificiel, OS et store exigences revalidées.

**Tests et preuves.** Tests fin session, kill/reboot, écran verrouillé, arrêt, battery et privacy.

**Acceptation / condition de passage.** Bénéfice supérieur à notification simple ; gate propre avant publication.

**Déploiement, repli et rollback.** Kill switch et fin activité, aucune tâche permanente.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-NOT-06` — Live Activity / notification persistante | Arrêt fiable, pas de service de fond artificiel ni consommation GPS permanente. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Décision GO/NO-GO d'exploration, pas de statut livré sur une étude.

<a id="imp-123"></a>
### IMP-123 — Wear OS / watchOS

- **Statut :** à faire / expérimentation conditionnelle, aucune implémentation engagée.
- **Train / horizon :** LAB / LAB.
- **Dépendances directes :** [IMP-066](02-android-v1.md#imp-066)
- **ECO :** `ECO-G03`.
- **MOB responsables :** `MOB-NOT-07`.
- **UX concernées (principales) :** `UX-LAB-02`.
- **Zones impactées :** Prototype hôte wearable, sync/ports.

**Travail à réaliser.** Ajouter un tour choisi ou voir envie depuis montre, idempotence et reconnexion, partage du moins de logique possible, budgets et appareils nécessaires à arbitrer.

**Tests et preuves.** Tests offline/duplicate, montre déconnectée, action propriétaire, compatibilité OS et autonomie.

**Acceptation / condition de passage.** Valeur prouvée et budget maintenance accepté ; cœur mobile indépendant.

**Déploiement, repli et rollback.** Aucune app montre publiée sans gate.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-NOT-07` — Wear OS / watchOS | Chaque action est idempotente, pas de dépendance à la montre pour le cœur du produit. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Décision GO/NO-GO d'exploration, pas de statut livré sur une étude.

<a id="imp-124"></a>
### IMP-124 — AR pour repères et histoire

- **Statut :** à faire / expérimentation conditionnelle, aucune implémentation engagée.
- **Train / horizon :** LAB / LAB.
- **Dépendances directes :** [IMP-118](05-laboratoire.md#imp-118), [IMP-084](03-enrichissements-ios.md#imp-084)
- **ECO :** `ECO-G04`.
- **MOB responsables :** `MOB-LAB-05`.
- **UX concernées (principales) :** `UX-LAB-03`.
- **Zones impactées :** Prototype AR isolé et fallback 2D.

**Travail à réaliser.** Repères POI/historiques autorisés à l'arrêt, sécurité, alternative carte/list, permissions caméra au besoin, matériel et licences vérifiés ; aucune utilisation dangereuse en mouvement.

**Tests et preuves.** Tests précision, environnement, refus caméra, accessibility, batterie/valeur vs carte.

**Acceptation / condition de passage.** GO uniquement si bénéfice et sécurité démontrés, pas d'AR obligatoire.

**Déploiement, repli et rollback.** Flag off, retour 2D.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-LAB-05` — Découverte immersive AR | Ne fonctionne pas en mouvement si risque ; valeur supérieure à carte démontrée. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Décision GO/NO-GO d'exploration, pas de statut livré sur une étude.

<a id="imp-125"></a>
### IMP-125 — BLE/beacons et indoor

- **Statut :** à faire / expérimentation conditionnelle, aucune implémentation engagée.
- **Train / horizon :** LAB / LAB.
- **Dépendances directes :** [IMP-084](03-enrichissements-ios.md#imp-084)
- **ECO :** `ECO-G05`.
- **MOB responsables :** `MOB-MAP-13`.
- **UX concernées (principales) :** `UX-LAB-03`.
- **Zones impactées :** Prototype partenaire, matériel et adaptateur natif.

**Travail à réaliser.** Partenaire autorisé, installation/maintenance financées et responsabilité, précision mesurée en intérieur, minimisation et pas de collecte permanente ; analyse SDK/store.

**Tests et preuves.** Tests calibration, dérive, perte signal, permission/refus, battery/coût.

**Acceptation / condition de passage.** GO seulement avec partenaire, précision et coût acceptés.

**Déploiement, repli et rollback.** Aucun matériel/abonnement acheté sans accord, carte/liste repli.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-MAP-13` — Indoor et position avancée | Précision mesurée, accès et maintenance autorisés ; pas de collecte permanente. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Décision GO/NO-GO d'exploration, pas de statut livré sur une étude.

<a id="imp-126"></a>
### IMP-126 — QR/NFC volontaire et activités partenaires

- **Statut :** à faire / expérimentation conditionnelle, aucune implémentation engagée.
- **Train / horizon :** LAB / LAB.
- **Dépendances directes :** [IMP-102](04-ecosysteme.md#imp-102)
- **ECO :** `ECO-G06`.
- **MOB responsables :** `MOB-NOT-08`, `MOB-DATA-07`.
- **UX concernées (principales) :** `UX-LAB-02`, `UX-LAB-04`.
- **Zones impactées :** Prototype tags autorisés + validation liens.

**Travail à réaliser.** Tags signés/validés, ouverture fiche ou interaction choisie, anti-abus et partenariat physique ; pas de preuve présence ni exécution URL arbitraire, aucun ticket copié.

**Tests et preuves.** Tests tag invalide/hostile/replay, consentement, offline et parcours retour.

**Acceptation / condition de passage.** GO seulement droits et bénéfice validés, aucun scan automatique.

**Déploiement, repli et rollback.** Désactiver résolution tags, liens Web publics restent.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-NOT-08` — QR/NFC volontaire | Pas de preuve automatique de visite ni exécution d'URL arbitraire. |
| `MOB-DATA-07` — Activités partenaires / QR | Pas de dépendance commerciale pour utiliser le noyau. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Décision GO/NO-GO d'exploration, pas de statut livré sur une étude.

<a id="imp-127"></a>
### IMP-127 — Partenariat accessibilité vérifiée

- **Statut :** à faire / expérimentation conditionnelle, aucune implémentation engagée.
- **Train / horizon :** LAB / LAB.
- **Dépendances directes :** [IMP-084](03-enrichissements-ios.md#imp-084)
- **ECO :** `ECO-F03`, `ECO-G07`.
- **MOB responsables :** `MOB-FAM-10`.
- **UX concernées (principales) :** `UX-LAB-04`.
- **Zones impactées :** Étude partenaire et données contrôlées.

**Travail à réaliser.** Parc partenaire fournit cheminements/équipements vérifiés, contact officiel et mise à jour ; responsabilité et données inconnues explicites, aucune garantie de sécurité ni transfert secours.

**Tests et preuves.** Audit source/contrat et validation terrain avec utilisateurs volontaires, minimisation.

**Acceptation / condition de passage.** GO si données fiables, responsabilité claire et coût supportable.

**Déploiement, repli et rollback.** Masquer données non validées, consulter parc directement.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-FAM-10` — Partenariat accessibilité | Validation éditoriale et technique ; pas de responsabilité de secours transférée à l'app. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Décision GO/NO-GO d'exploration, pas de statut livré sur une étude.

<a id="imp-128"></a>
### IMP-128 — Portail partenaires et interopérabilité

- **Statut :** à faire / expérimentation conditionnelle, aucune implémentation engagée.
- **Train / horizon :** LAB / LAB.
- **Dépendances directes :** [IMP-106](04-ecosysteme.md#imp-106), [IMP-113](04-ecosysteme.md#imp-113)
- **ECO :** `ECO-G07`.
- **MOB responsables :** `MOB-DATA-06`, `MOB-LAB-07`.
- **UX concernées (principales) :** `UX-LAB-04`.
- **Zones impactées :** Business case/API contrat isolé.

**Travail à réaliser.** Contrats, comptes dédiés, provenance officielle, quotas, audit et droits diffusion ; interop avec exports personnels et formats ouverts/partenaires consentants, preview mapping, pas de scraping ni accès tiers non autorisé.

**Tests et preuves.** Threat model, test rôles/quotas/revocation, données et droits, coût support.

**Acceptation / condition de passage.** GO seulement avec partenaire et contrat financé ; aucun contournement éditorial.

**Déploiement, repli et rollback.** Pas de portail public sans gate ; révocation et fermeture accès.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-DATA-06` — Portail partenaires | Aucune source partenaire ne contourne validation ni obligations légales. |
| `MOB-LAB-07` — Échange de données inter-applications | Pas de scraping de comptes ou accès non autorisé ; preview et mapping. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Décision GO/NO-GO d'exploration, pas de statut livré sur une étude.

<a id="imp-129"></a>
### IMP-129 — Événements et rencontres encadrées

- **Statut :** à faire / expérimentation conditionnelle, aucune implémentation engagée.
- **Train / horizon :** LAB / LAB.
- **Dépendances directes :** [IMP-107](04-ecosysteme.md#imp-107), [IMP-102](04-ecosysteme.md#imp-102)
- **ECO :** `ECO-F01`, `ECO-F02`.
- **MOB responsables :** `MOB-SHARE-09`.
- **UX concernées (principales) :** `UX-LAB-04`.
- **Zones impactées :** Étude et prototype privé.

**Travail à réaliser.** Coordination adulte/partenaire si règles de sécurité, modération et responsabilités établies, pas de mise en relation mineurs/inconnus ni localisation publique précise.

**Tests et preuves.** Analyse risques, signalement, consentement, refus/retour et capacité humaine.

**Acceptation / condition de passage.** GO seulement sécurité/opérations prouvées ; sinon conserver non planifié.

**Déploiement, repli et rollback.** Aucune ouverture publique par prototype.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-SHARE-09` — Événements et rencontres | Pas de rencontre de mineurs avec inconnus ni partage public de localisation précise. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Décision GO/NO-GO d'exploration, pas de statut livré sur une étude.

<a id="imp-130"></a>
### IMP-130 — Média propriétaire

- **Statut :** à faire / expérimentation conditionnelle, aucune implémentation engagée.
- **Train / horizon :** LAB / LAB.
- **Dépendances directes :** [IMP-112](04-ecosysteme.md#imp-112), [IMP-086](03-enrichissements-ios.md#imp-086)
- **ECO :** `ECO-G08`.
- **MOB responsables :** `MOB-DATA-08`.
- **UX concernées (principales) :** `UX-LAB-04`.
- **Zones impactées :** Étude éditoriale/stockage, aucun tournage présumé.

**Travail à réaliser.** Vérifier droits, hébergement, coût bande passante, accès, sous-titres, suppression et production ; modèle de publication/retirement contrôlé.

**Tests et preuves.** Calcul coût, licences et test lecteur/alternatives accessibles.

**Acceptation / condition de passage.** GO si budget et droits acceptés, pas de vidéo lourde par défaut.

**Déploiement, repli et rollback.** Aucun achat/hébergement supplémentaire sans accord.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-DATA-08` — Média propriétaire | Coût de bande passante, droits, retrait et stockage approuvés. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Décision GO/NO-GO d'exploration, pas de statut livré sur une étude.

<a id="imp-131"></a>
### IMP-131 — Billetterie/passes et wallet partenaires

- **Statut :** à faire / expérimentation conditionnelle, aucune implémentation engagée.
- **Train / horizon :** LAB / LAB.
- **Dépendances directes :** [IMP-128](05-laboratoire.md#imp-128)
- **ECO :** `ECO-G07`.
- **MOB responsables :** `MOB-LAB-08`.
- **UX concernées (principales) :** `UX-LAB-04`.
- **Zones impactées :** Étude contrat et prototype liens autorisés.

**Travail à réaliser.** Étudier lecture/ouverture de ticket fournisseur autorisé, wallet si partenariat, pas de stockage QR sensible ni paiement, revue sécurité et règles stores. Toute vente/paiement requiert nouvelle décision.

**Tests et preuves.** Tests lien/ticket expiré, privacy, droits et sécurité, coût/partenaire.

**Acceptation / condition de passage.** GO seulement partenariat/flux autorisés et sécurité validée ; noyau indépendant.

**Déploiement, repli et rollback.** Aucun paiement ni billet réel créé ou stocké.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-LAB-08` — Intégrations billeterie/passes | Pas de copie de QR sensibles, pas de vente ni stockage de paiement sans nouvelle décision. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Décision GO/NO-GO d'exploration, pas de statut livré sur une étude.
