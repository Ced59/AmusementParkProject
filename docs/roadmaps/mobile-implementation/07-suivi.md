# Registre de suivi d'implémentation mobile

> Initialisé le 3 décembre 2026, **mis à jour le 18 décembre 2026** (Gate B GO, PR #1445). [Roadmap](../mobile-implementation-roadmap.md). Ce fichier suit les lots et leurs preuves. Les preuves sont à renseigner dans la PR qui réalise chaque lot ; conserver l'historique et les décisions NO-GO (ne jamais effacer les capacités du backlog).
>
> **Synthèse au 18/12/2026 :** 22 lots IMP fusionnés ou en fusion (IMP-001 à IMP-022, #1445 et #1492), IMP-023 à IMP-117 à faire, IMP-118 à IMP-131 conditionnels. **Gate B franchie (GO propriétaire du 18/12/2026, candidat 0.2.4/12969 recetté physiquement), IMP-022 recetté et accepté le 18/12/2026 (candidat 0.2.4/13183), aucune exigence MOB déclarée soldée individuellement, iOS non qualifié sur iPhone physique.**

Statuts : À faire / En cours / Bloqué / PR ouverte / Merge (preuve de code) / Recetté (preuve complète) / NO-GO conditionnel / Remplacé (ADR + lien). Merge seul ne vaut pas publication ou recette. Une exigence MOB reste non livrée si son critère n'est pas satisfait. Garder liens evidence (SHA, run CI, appareil/OS, rapport, tests et preuve droits si applicable), gates et flags, sans données personnelles ou secrets.

| IMP | Train | Sujet | Statut | PR/commit | Evidence / décision / version réelle |
|---|---|---|---|---|---|
| [IMP-001](01-pilote.md#imp-001) | 0.0 | Charte de démarrage et journal des gates | Merge / accord de poursuite reçu | [PR #1414](https://github.com/Ced59/AmusementParkProject/pull/1414), merge `d3543a4` | CI 47140674792 success, revue Codex sans finding sur 8ba29a3 ; responsabilités techniques à confirmer ; Web 6.0.47 ; aucune gate technique GO |
| [IMP-002](01-pilote.md#imp-002) | 0.0 | Audit des contrats et readiness du parc pilote | Merge / sélection validée, qualification ouverte | [PR #1415](https://github.com/Ced59/AmusementParkProject/pull/1415), merge `dfed01a` | CI 47163171980 success et revue Codex sans finding sur 814e053 ; Le Fleury puis Bellewaerde validés ; données courantes/droits à qualifier ; couverture fonctionnelle indisponible |
| [IMP-003](01-pilote.md#imp-003) | 0.0 | ADR identité, cartographie, pack, contrats et sécurité | PR mergée / propositions techniques | [PR #1416](https://github.com/Ced59/AmusementParkProject/pull/1416), `e1034f8` | CI 47174208173 success, revue Codex sans finding sur 59837b4 ; choix finaux et preuves natives au spike/gate A |
| [IMP-004](01-pilote.md#imp-004) | 0.0 | Versionnement indépendant et CI isolée | Fusionné ; classification mobile-only démontrée depuis par les PR mobiles suivantes (post-merge sans déploiement VPS, ex. IMP-008) | [PR #1417](https://github.com/Ced59/AmusementParkProject/pull/1417), `1760d2f` | CI 47296398966 success, revue Codex sans finding ; version Web 6.0.50, version mobile 0.0.0 ; preuve mobile-only confirmée ultérieurement par les lots 0.1/0.2 |
| [IMP-005](01-pilote.md#imp-005) | 0.0 | Spike KMP/CMP isolé : Android et iOS | Merge / Android nominal recetté | [PR #1418](https://github.com/Ced59/AmusementParkProject/pull/1418), `022c145f` | CI 47520178196 success, finding iOS corrigé ; propriétaire confirme APK et API réelle sur Android ; avion, signature AAB et recette iOS physique non acquis ; mobile 0.0.1 |
| [IMP-006](01-pilote.md#imp-006) | 0.0 | Spike natif carte, GPS et pack atomique | Merge / recette Android acceptée avec réserve | [PR #1419](https://github.com/Ced59/AmusementParkProject/pull/1419), `53a1b71` | CI 47547356186, Codex sans finding sur `61e03f9`, APK signé 0.0.2 build 10035 ; [recette propriétaire](https://github.com/Ced59/AmusementParkProject/pull/1419#issuecomment-7447448384) : offline, redémarrage, GPS précis, rollback simulé, API retour ; refus GPS reporté, droits réels et recette iOS physique ouverts ; Gate A fermée |
| [IMP-007](01-pilote.md#imp-007) | 0.0 | Mesures, ADR finaux, runbooks et gate A | PR de clôture #1425 / GO construction interne conditionnel au merge + CI | [#1423](https://github.com/Ced59/AmusementParkProject/pull/1423), [#1424](https://github.com/Ced59/AmusementParkProject/pull/1424), [#1425](https://github.com/Ced59/AmusementParkProject/pull/1425) | [Dossier de clôture §8](12-imp-007-final-evidence-runbook.md#8-clôture-de-la-préparation--décision-de-portée-6-décembre-2026) : preuves, triage MapLibre et décisions ; qualification réelle non soldée, pas de nouveau MOB livré |
| [IMP-008](01-pilote.md#imp-008) | 0.1 | Arborescence KMP et premier catalogue public natif | Fusionné / recette Android acceptée | [#1427](https://github.com/Ced59/AmusementParkProject/pull/1427), `19d45b2` | APF Dev 0.1.0 build 10123, HEAD `e252e137`, CI 47738217524, fixture 47738217577, [recette explicite](https://github.com/Ced59/AmusementParkProject/pull/1427#issuecomment-7480624377) ; post-merge 47810723809 success. Hors connexion, redémarrage et iOS physique non prouvés. Aucun nouveau MOB soldé. |
| [IMP-009](01-pilote.md#imp-009) | 0.1 | OpenAPI et client Kotlin reproductible | Fusionné | [#1428](https://github.com/Ced59/AmusementParkProject/pull/1428) | Export réel CI 47826168529, projection SHA-256 `e0695e5f…`, modèles versionnés, transport Ktor typé ; head `77c366f3ffb3`, CI 47890298325 verte, Codex exact sans finding, APK signé 0.1.1/10280 [run](https://github.com/Ced59/AmusementParkProject/actions/runs/47890524923) ; [recette propriétaire](https://github.com/Ced59/AmusementParkProject/pull/1428#issuecomment-7492347332), merge `296afba5cce1`. CI post-merge 47893493690 verte, VPS ignoré. iOS indépendant non prouvé ; fixture annexe HTTP 429 Maven ; recherche fermés/alias à améliorer, aucun gate supplémentaire soldé. |
| [IMP-010](01-pilote.md#imp-010) | 0.1 | Thème Compose V6 et composants accessibles | Fusionné | [#1431](https://github.com/Ced59/AmusementParkProject/pull/1431) | Head `4cd2a1f8a7d3`, Android 47895305886, iOS 47895305990 et fixture 47895305712 verts, Codex exact sans finding, APK signé 0.1.2/10299 run 47895742851 ; [acceptation propriétaire](https://github.com/Ced59/AmusementParkProject/pull/1431#issuecomment-7493823547), merge `5c2a7c14841c`. TalkBack/200% physique non prouvés, aucun MOB complet soldé. |
| [IMP-011](01-pilote.md#imp-011) | 0.1 | Navigation et accueil natifs | Fusionné | [#1432](https://github.com/Ced59/AmusementParkProject/pull/1432) | Head `345443a9394e`, CI 47904950069 et fixture 47904950090 vertes, Codex exact sans finding, APK signé 0.1.3/10307 run 47905018606 ; [recette propriétaire](https://github.com/Ced59/AmusementParkProject/pull/1432#issuecomment-7494649779), merge `4acd932cd089`. iOS simulateur annulé 47904950264, non qualifié ; post-merge 47908205719 verte. Barre d'état en clair à corriger ; design provisoire. Aucun MOB complet soldé. |
| [IMP-012](01-pilote.md#imp-012) | 0.1 | Capacités, compatibilité et états réseau | Fusionné | [#1433](https://github.com/Ced59/AmusementParkProject/pull/1433) | Android/iOS CI 48047426547/48047426525 vertes, Codex exact `9ed6bb46f16e`, recette physique 0.1.4/10402 signée acceptée (distribution 48050583467), merge `fe8544ea38b1`. API #1435 fusionnée, postmerge 48043429570 verte mais VPS skipped ; activation et disponibilité non démontrées. Aucun MOB complet soldé. |
| [IMP-013](01-pilote.md#imp-013) | 0.1 | Observabilité privée et budgets de référence | Fusionné | [#1436](https://github.com/Ced59/AmusementParkProject/pull/1436) | Candidat 0.1.5/10473 SHA `0b628cd40546`, CI 48062382522, Codex exact sans finding, APK signé 16169775042 ; [recette complète acceptée](https://github.com/Ced59/AmusementParkProject/pull/1436#issuecomment-7517735874), merge `3d7ea995df87`. PSS 111246 KiB, frames n=194 p95 6,514 ms, 0 crash/ANR sur 15 sorties ; SEARCH 117 ms, DETAIL 475 ms (n=1 chacun). TTFD/Macrobenchmark, overhead, VPS et iOS non soldés ; aucun MOB/BUD complet déclaré acquis. |
| [IMP-014](01-pilote.md#imp-014) | 0.2 | Contrat de manifeste et schéma de pack | Fusionné | [#1437](https://github.com/Ced59/AmusementParkProject/pull/1437) | Merge `26fb2fdd`, HEAD `ff1669ef`. Contrat v1, signature ES256-P1363, confiance bornée/rotation, droits/locale/TTL/anti-rollback, contrôle streaming SHA-256. Qualification réelle intégrée et budgets non soldés. |
| [IMP-015](01-pilote.md#imp-015) | 0.2 | Générateur offline préconstruit et stockage objet | Fusionné, OFF | [#1438](https://github.com/Ced59/AmusementParkProject/pull/1438) | Merge `fcc858af`, HEAD `98b8f1ef`, CI 48408208934 success, Codex 7566259983 et threads résolus. V2/V3 Windows deux parcs réels PASS [7553121110](https://github.com/Ced59/AmusementParkProject/pull/1438#issuecomment-7553121110), [7556230260](https://github.com/Ced59/AmusementParkProject/pull/1438#issuecomment-7556230260), runtime `928f8090`. ENOSPC sur volume CI isolé, refus exact 400/IncompleteBody (pas 507), retained et recovery PASS. iOS 48408208850 success. Post-merge master 7a694271 : CI 48424169884 et iOS 48424169830 success. Plan réel, arrêt brutal, charge staging/VPS et MOB/BUD non soldés ; activation OFF. |
| [IMP-016](01-pilote.md#imp-016) | 0.2 | Readiness et catalogue public des packs | Fusionné, OFF ; correctif de revue tardive fusionné | [#1441](https://github.com/Ced59/AmusementParkProject/pull/1441) | HEAD `4a7dc430`, CI 48411761959 et iOS 48411761966 success. Post-merge `7a694271` CI 48424169884/iOS 48424169830 success. Revue tardive P1 [4864873325](https://github.com/Ced59/AmusementParkProject/pull/1441#discussion_r4864873325) et P2 [4864873331](https://github.com/Ced59/AmusementParkProject/pull/1441#discussion_r4864873331) : politique inventaire extraite Core, liens contexte client, tests ajoutés ; correctif fusionné le 10/12/2026 par [#1446](https://github.com/Ced59/AmusementParkProject/pull/1446) (`179cc429`). Windows HTTP NOT_RUN ; production OFF, staging gelé seulement ; raccordement mobile, exhaustivité writers, charge et Gate B non soldés. |
| [IMP-017](01-pilote.md#imp-017) | 0.2 | Base locale et lecture catalogue offline | Fusionné (tranche Dev) | [#1439](https://github.com/Ced59/AmusementParkProject/pull/1439) | 0.2.0/10747 `7aa60165`, [recette 10/10](https://github.com/Ced59/AmusementParkProject/pull/1439#issuecomment-7529519995), merge `b4b7aed0`, CI 48149014421 success. iOS qualification initiale échec zlib, correction [#1440](https://github.com/Ced59/AmusementParkProject/pull/1440) fusionnée le 09/12/2026 ; MOB/BUD non soldés, iOS physique non qualifié. |
| [IMP-018](01-pilote.md#imp-018) | 0.2 | Téléchargements reprenables et vérification | Fusionné (tranche Dev) | [#1442](https://github.com/Ced59/AmusementParkProject/pull/1442) | 0.2.1/10951 `22abe5bb`, CI 48161326697 success, Codex exact 7531252755 sans finding, APK signé 16216977600. [Recette](https://github.com/Ced59/AmusementParkProject/pull/1442#issuecomment-7531660995) : pause 237 B/40 ms, reprise 79 B puis 177 B/15 ms, rejet corruption, nettoyage ; fermeture/Explorer non prouvés séparément. Merge `0f230491`, CI postmerge 48164440098 success ; iOS indépendante non bloquante et non qualifiée physiquement. HTTP local fictif, pas de HTTPS réel/MOB/BUD complet. |
| [IMP-019](01-pilote.md#imp-019) | 0.2 | Installateur atomique et rollback local | Fusionné (tranche Dev) | [#1443](https://github.com/Ced59/AmusementParkProject/pull/1443) | `219e34f6` CI 48176222418 success, Codex exact sans finding 7531721570, APK signé 0.2.2/11083 (48184951725). Recette propriétaire 7545089204 : R1 115 ms, pannes 78/81 ms, R2 62 ms, récupération 32 ms, fallback R1/high-water2 45 ms, reset 22 ms. Fermeture complète/refus réimport/Explorer non prouvés séparément. Merge `c4a4b11e` ; iOS indépendante non bloquante et non qualifiée physiquement. Pas de vrai pack ni MOB/BUD complet soldé. |
| [IMP-020](01-pilote.md#imp-020) | 0.2 | Choix du pack, stockage et fraîcheur | Fusionné (tranche Dev) | [#1444](https://github.com/Ced59/AmusementParkProject/pull/1444) | HEAD `d3a306f1`, CI 48266439408 success, Codex 7545218051, APF Dev 0.2.3/11182 signé, [recette 17/17](https://github.com/Ced59/AmusementParkProject/pull/1444#issuecomment-7549558332), merge `8eb862c1`. Tranche Dev, vrai pack et MOB/BUD non soldés. |
| [IMP-021](01-pilote.md#imp-021) | 0.2 | Recette de la chaîne de packs | Recetté — Gate B GO 18/12/2026 | [#1445](https://github.com/Ced59/AmusementParkProject/pull/1445) | Candidat exact APF Dev 0.2.4/12969, head `08263faa`, distribution automatique IMP-004D prouvée (run `50168185565`), CI source `50165688101` Required verte, revue Codex exacte sans finding, iOS simulateur annulé non validé. Chaîne réelle prouvée le 17/12/2026 : empreinte A2 `e278ad8e…06cd` (38 items, 0 zone, 64 points), approbation A3 `le-fleury-fr-essential-r1` expiration 17/12/2027 (DEC-019), provisionnement VPS borné, qualification C 21 PASS/0 FAIL/11 NON-MESURE, D1 génération Le Fleury, autorités option A (DEC-020), enrôlement S24, D2 service epoch 2 fenêtre 24 h catalogue gelé, pack installé et lu en mode avion (38 éléments, 0 zone, lisible jusqu'au 17/12/2027). Recette cœur acceptée 17/12 23 h 53 ; suppression/retéléchargement même révision et reboot + relecture offline validés le 18/12 au matin. **Gate B GO propriétaire 18/12/2026 08 h 00.** Limites : iOS non qualifié, horloge/corruption/retrait/budgets terrain non prouvés physiquement, aucune exigence MOB soldée individuellement. Détail : [journal §7](08-journal-gates-risques.md). |
| [IMP-022](01-pilote.md#imp-022) | 0.3 | Catalogue pilote et fiches locales | Recetté — accepté 18/12/2026 | [#1492](https://github.com/Ced59/AmusementParkProject/pull/1492) | Catalogue local du pack vérifié : recherche manuelle, filtre catégorie, fiche élément en dialogue (zone/position inconnues explicites), aucun appel par ligne ni photo externe, chaînes 8 langues. Candidat exact APF Dev 0.2.4/13183, head `dc6ef916`, Required CI verte (run `50275729896`), revue Codex exacte sans finding, 3 threads résolus ; distribution par repli manuel documenté (run `50277006399`, automatique sautée sans cause lisible, IMP-004D déjà prouvée à Gate B). Recette physique S24 Ultra en mode avion le 18/12/2026 : recherche « warotte » → La Warotte, filtre Boutique → état vide propre, fiche élément OK, acceptation propriétaire explicite avant merge. Version mobile 0.2.4 conservée (matériel pilote et D2 liés). Aucune exigence MOB soldée individuellement, iOS non qualifié physiquement. |
| [IMP-023](01-pilote.md#imp-023) | 0.3 | Carte native offline et marqueurs | En cours | — | Carte Android MapLibre Native 13.0.2 (qualifié IMP-005) derrière expect/actual : style local fond uni clair/sombre, source GeoJSON des seuls points « position » du pack vérifié (coordonnées APF), cercles colorés par catégorie, labels noms natifs, pan/zoom/rotation, tap marqueur vers la fiche IMP-022, recentrage sur les bornes, attribution « Données Amusement Parks Fan », bascule Carte/Liste avec liste équivalente et repli si échec. **Aucune tuile, aucun plan, aucun réseau carte** : tuiles/plan hors droits Essential DEC-019, fond sans tuiles assumé. Éléments sans position en liste seulement, aucune position inventée, pas de routes. iOS : carte explicitement indisponible + liste (dépendance MapLibre iOS non qualifiée), compilation iOS requise. État pur marqueurs testé en commonTest, chaînes 8 langues. Recette physique candidat en mode avion requise avant merge, aucune exigence MOB soldée individuellement. |
| [IMP-024](01-pilote.md#imp-024) | 0.3 | GPS premier plan, direction et précision | À faire | — | — |
| [IMP-025](01-pilote.md#imp-025) | 0.3 | Lecteur natif de plan officiel | À faire | — | — |
| [IMP-026](01-pilote.md#imp-026) | 0.3 | App Links du pilote et repli Web | À faire | — | — |
| [IMP-027](01-pilote.md#imp-027) | 0.4 | Session locale et démarrage | À faire | — | — |
| [IMP-028](01-pilote.md#imp-028) | 0.4 | Tableau de bord terrain et reprise accueil | À faire | — | — |
| [IMP-029](01-pilote.md#imp-029) | 0.4 | Enregistrement rapide des tours | À faire | — | — |
| [IMP-030](01-pilote.md#imp-030) | 0.4 | Expériences non-tour et correction du journal | À faire | — | — |
| [IMP-031](01-pilote.md#imp-031) | 0.4 | Pause, fin, réouverture et récapitulatif | À faire | — | — |
| [IMP-032](01-pilote.md#imp-032) | 0.4 | Intégrité et restauration de session | À faire | — | — |
| [IMP-033](01-pilote.md#imp-033) | 0.5 | Recette P accessibilité, langues et terrain | À faire | — | — |
| [IMP-034](01-pilote.md#imp-034) | 0.5 | Bêta fermée anonyme et rapport de gate P | À faire | — | — |
| [IMP-035](02-android-v1.md#imp-035) | 0.6 | Recherche globale et filtres natifs | À faire | — | — |
| [IMP-036](02-android-v1.md#imp-036) | 0.6 | Radar mondial et recherche géographique | À faire | — | — |
| [IMP-037](02-android-v1.md#imp-037) | 0.6 | Horaires, tarifs, caractéristiques et restrictions | À faire | — | — |
| [IMP-038](02-android-v1.md#imp-038) | 0.6 | Recherche terrain, filtres pratiques et repères | À faire | — | — |
| [IMP-039](02-android-v1.md#imp-039) | 0.6 | Mises à jour de packs et readiness détaillée | À faire | — | — |
| [IMP-040](02-android-v1.md#imp-040) | 0.6 | Partage système et classement public | À faire | — | — |
| [IMP-041](02-android-v1.md#imp-041) | 0.7 | Flux identité natif compatible avec les comptes Web | À faire | — | — |
| [IMP-042](02-android-v1.md#imp-042) | 0.7 | Sessions par appareil et rotation/révocation | À faire | — | — |
| [IMP-043](02-android-v1.md#imp-043) | 0.7 | Connexion, inscription et fournisseurs externes | À faire | — | — |
| [IMP-044](02-android-v1.md#imp-044) | 0.7 | Cache privé, isolation et changement de compte | À faire | — | — |
| [IMP-045](02-android-v1.md#imp-045) | 0.7 | Profil, préférences et consentements | À faire | — | — |
| [IMP-046](02-android-v1.md#imp-046) | 0.8 | Contrats de sync, idempotence et versions PASS | À faire | — | — |
| [IMP-047](02-android-v1.md#imp-047) | 0.8 | Outbox persistante et migrations locales | À faire | — | — |
| [IMP-048](02-android-v1.md#imp-048) | 0.8 | Envoi borné, dépendances et retries | À faire | — | — |
| [IMP-049](02-android-v1.md#imp-049) | 0.8 | Lecture incrémentale et cohérence bidirectionnelle | À faire | — | — |
| [IMP-050](02-android-v1.md#imp-050) | 0.8 | Conflits, suppressions et centre de synchronisation | À faire | — | — |
| [IMP-051](02-android-v1.md#imp-051) | 0.8 | Carnet membre et lectures synchronisées | À faire | — | — |
| [IMP-052](02-android-v1.md#imp-052) | 0.8 | Rattachement anonyme explicite et visite liée | À faire | — | — |
| [IMP-053](02-android-v1.md#imp-053) | 0.8 | Visites passées et édition des occurrences | À faire | — | — |
| [IMP-054](02-android-v1.md#imp-054) | 0.8 | Notes temporelles, vote global et classement personnel | À faire | — | — |
| [IMP-055](02-android-v1.md#imp-055) | 0.8 | Statistiques essentielles et cohérence des compteurs | À faire | — | — |
| [IMP-056](02-android-v1.md#imp-056) | 0.9 | Favoris et à visiter synchronisés | À faire | — | — |
| [IMP-057](02-android-v1.md#imp-057) | 0.9 | Checklist, envies et programme local | À faire | — | — |
| [IMP-058](02-android-v1.md#imp-058) | 0.9 | Voyages existants et programme du jour en lecture | À faire | — | — |
| [IMP-059](02-android-v1.md#imp-059) | 0.9 | Signalement d'erreur catalogue minimal | À faire | — | — |
| [IMP-060](02-android-v1.md#imp-060) | 0.9 | Export, suppression et purge vérifiée | À faire | — | — |
| [IMP-061](02-android-v1.md#imp-061) | 0.9 | Aide, incidents et compatibilité publique | À faire | — | — |
| [IMP-062](02-android-v1.md#imp-062) | 0.9 | Recette 8 langues, accessibilité et conformité UI | À faire | — | — |
| [IMP-063](02-android-v1.md#imp-063) | 0.9 | Qualification multi-parcs et coûts réels | À faire | — | — |
| [IMP-064](02-android-v1.md#imp-064) | 0.9 | Recette sécurité et gate D | À faire | — | — |
| [IMP-065](02-android-v1.md#imp-065) | 1.0 | Dossier Play Store et release candidate signée | À faire | — | — |
| [IMP-066](02-android-v1.md#imp-066) | 1.0 | Bêta Android, gate V1 et publication progressive | À faire | — | — |
| [IMP-067](03-enrichissements-ios.md#imp-067) | 1.1 | Park Fit individuel et comparaison groupe | À faire | — | — |
| [IMP-068](03-enrichissements-ios.md#imp-068) | 1.1 | Calendrier de préparation, budget et rappels locaux | À faire | — | — |
| [IMP-069](03-enrichissements-ios.md#imp-069) | 1.1 | Contrats TRIP/FIT/collections avancés et conflits | À faire | — | — |
| [IMP-070](03-enrichissements-ios.md#imp-070) | 1.1 | Édition de voyages, participants et préférences | À faire | — | — |
| [IMP-071](03-enrichissements-ios.md#imp-071) | 1.1 | Transition explicite voyage vers Passeport | À faire | — | — |
| [IMP-072](03-enrichissements-ios.md#imp-072) | 1.1 | Préchargement intelligent des packs | À faire | — | — |
| [IMP-073](03-enrichissements-ios.md#imp-073) | 1.2 | Contrat et recette de provenance LIVE | À faire | — | — |
| [IMP-074](03-enrichissements-ios.md#imp-074) | 1.2 | Statuts, temps d'attente et alertes terrain | À faire | — | — |
| [IMP-075](03-enrichissements-ios.md#imp-075) | 1.2 | Historique et prévision conditionnelle | À faire | — | — |
| [IMP-076](03-enrichissements-ios.md#imp-076) | 1.2 | Météo contextuelle et abris documentés | À faire | — | — |
| [IMP-077](03-enrichissements-ios.md#imp-077) | 1.2 | Boussole des envies hors connexion | À faire | — | — |
| [IMP-078](03-enrichissements-ios.md#imp-078) | 1.2 | Que faire maintenant ? avec contexte live | À faire | — | — |
| [IMP-079](03-enrichissements-ios.md#imp-079) | 1.2 | Chronomètre privé et journal enrichi | À faire | — | — |
| [IMP-080](03-enrichissements-ios.md#imp-080) | 1.2 | Spectacles et mode économie | À faire | — | — |
| [IMP-081](03-enrichissements-ios.md#imp-081) | 1.3 | Détection du parc au premier plan | À faire | — | — |
| [IMP-082](03-enrichissements-ios.md#imp-082) | 1.3 | Géoréférencement de plans autorisés | À faire | — | — |
| [IMP-083](03-enrichissements-ios.md#imp-083) | 1.3 | Graphe piéton et qualification terrain | À faire | — | — |
| [IMP-084](03-enrichissements-ios.md#imp-084) | 1.3 | Itinéraire piéton local et variantes documentées | À faire | — | — |
| [IMP-085](03-enrichissements-ios.md#imp-085) | 1.3 | Rendez-vous manuels et partage volontaire | À faire | — | — |
| [IMP-086](03-enrichissements-ios.md#imp-086) | 1.4 | Galeries autorisées, actualités et radar nouveautés | À faire | — | — |
| [IMP-087](03-enrichissements-ios.md#imp-087) | 1.4 | Surveillances et centre de notifications existant | À faire | — | — |
| [IMP-088](03-enrichissements-ios.md#imp-088) | 1.4 | Canal push appareil et envoi borné | À faire | — | — |
| [IMP-089](03-enrichissements-ios.md#imp-089) | 1.4 | Push opt-in, fréquence et destinations | À faire | — | — |
| [IMP-090](03-enrichissements-ios.md#imp-090) | 1.4 | Alertes disponibilité choisies | À faire | — | — |
| [IMP-091](03-enrichissements-ios.md#imp-091) | 1.4 | Accueil personnalisable et découverte explicable | À faire | — | — |
| [IMP-092](03-enrichissements-ios.md#imp-092) | 1.5 | Histoire, lignées et contexte des anciennes visites | À faire | — | — |
| [IMP-093](03-enrichissements-ios.md#imp-093) | 1.5 | Statistiques avancées, crédits et carte personnelle | À faire | — | — |
| [IMP-094](03-enrichissements-ios.md#imp-094) | 1.5 | Export dédié du carnet et transfert contrôlé | À faire | — | — |
| [IMP-095](03-enrichissements-ios.md#imp-095) | 1.5 | Souvenirs privés et carte souvenir | À faire | — | — |
| [IMP-096](03-enrichissements-ios.md#imp-096) | 1.5 | Recaps partageables et comparaison consentie | À faire | — | — |
| [IMP-097](03-enrichissements-ios.md#imp-097) | 1.6 | Gestion des appareils et révocation distante | À faire | — | — |
| [IMP-098](03-enrichissements-ios.md#imp-098) | 1.6 | Signalement terrain structuré et triage | À faire | — | — |
| [IMP-099](03-enrichissements-ios.md#imp-099) | 1.6 | Recette transverse et gates E/F partielles | À faire | — | — |
| [IMP-100](03-enrichissements-ios.md#imp-100) | 1.7 | Adapter les intégrations natives iOS et parité | À faire | — | — |
| [IMP-101](03-enrichissements-ios.md#imp-101) | 1.7 | TestFlight, conformité Apple et publication | À faire | — | — |
| [IMP-102](04-ecosysteme.md#imp-102) | 2.1 | Modération, signalement et réputation | À faire | — | — |
| [IMP-103](04-ecosysteme.md#imp-103) | 2.1 | Avis/commentaires communautaires sous gate | À faire | — | — |
| [IMP-104](04-ecosysteme.md#imp-104) | 2.1 | Observations d'attente volontaires | À faire | — | — |
| [IMP-105](04-ecosysteme.md#imp-105) | 2.1 | Affluence contextualisée autorisée | À faire | — | — |
| [IMP-106](04-ecosysteme.md#imp-106) | 2.1 | Mode Terrain éditorial natif et readiness administrable | À faire | — | — |
| [IMP-107](04-ecosysteme.md#imp-107) | 2.2 | Cercles privés et session partagée | À faire | — | — |
| [IMP-108](04-ecosysteme.md#imp-108) | 2.2 | Présence volontaire et compromis de groupe | À faire | — | — |
| [IMP-109](04-ecosysteme.md#imp-109) | 2.2 | Localisation temporaire entre adultes consentants | À faire | — | — |
| [IMP-110](04-ecosysteme.md#imp-110) | 2.2 | Geofencing opt-in borné | À faire | — | — |
| [IMP-111](04-ecosysteme.md#imp-111) | 2.2 | Objectifs personnels et défis de découverte | À faire | — | — |
| [IMP-112](04-ecosysteme.md#imp-112) | 2.3 | Sauvegarde opt-in des souvenirs | À faire | — | — |
| [IMP-113](04-ecosysteme.md#imp-113) | 2.3 | Import d'historique externe fourni par utilisateur | À faire | — | — |
| [IMP-114](04-ecosysteme.md#imp-114) | 2.3 | Circuits et calendrier personnel | À faire | — | — |
| [IMP-115](04-ecosysteme.md#imp-115) | 2.3 | Découvertes récurrentes et widget personnel | À faire | — | — |
| [IMP-116](04-ecosysteme.md#imp-116) | 2.3 | Modèle économique éventuel sans coût imposé | À faire | — | — |
| [IMP-117](04-ecosysteme.md#imp-117) | 2.3 | Recette et décision de gate E/F complète | À faire | — | — |
| [IMP-118](05-laboratoire.md#imp-118) | LAB | Park Rewind immersif et carte souvenir évolutive | Conditionnel | — | — |
| [IMP-119](05-laboratoire.md#imp-119) | LAB | Park DNA et Passeport universel enrichi | Conditionnel | — | — |
| [IMP-120](05-laboratoire.md#imp-120) | LAB | Comparateur de scénarios de journée | Conditionnel | — | — |
| [IMP-121](05-laboratoire.md#imp-121) | LAB | Intégrations OS et widgets avancés | Conditionnel | — | — |
| [IMP-122](05-laboratoire.md#imp-122) | LAB | Live Activity / notification persistante | Conditionnel | — | — |
| [IMP-123](05-laboratoire.md#imp-123) | LAB | Wear OS / watchOS | Conditionnel | — | — |
| [IMP-124](05-laboratoire.md#imp-124) | LAB | AR pour repères et histoire | Conditionnel | — | — |
| [IMP-125](05-laboratoire.md#imp-125) | LAB | BLE/beacons et indoor | Conditionnel | — | — |
| [IMP-126](05-laboratoire.md#imp-126) | LAB | QR/NFC volontaire et activités partenaires | Conditionnel | — | — |
| [IMP-127](05-laboratoire.md#imp-127) | LAB | Partenariat accessibilité vérifiée | Conditionnel | — | — |
| [IMP-128](05-laboratoire.md#imp-128) | LAB | Portail partenaires et interopérabilité | Conditionnel | — | — |
| [IMP-129](05-laboratoire.md#imp-129) | LAB | Événements et rencontres encadrées | Conditionnel | — | — |
| [IMP-130](05-laboratoire.md#imp-130) | LAB | Média propriétaire | Conditionnel | — | — |
| [IMP-131](05-laboratoire.md#imp-131) | LAB | Billetterie/passes et wallet partenaires | Conditionnel | — | — |

### Convergence IMP-021 — sous-PR consignées au 16 décembre 2026

Le lot IMP-021 est exécuté en draft de convergence ([#1445](https://github.com/Ced59/AmusementParkProject/pull/1445), ouvert le 09/12/2026) alimenté par des sous-PR serveur indépendantes, toutes fusionnées sauf mention contraire. Leur fusion prépare la Gate B sans la franchir : aucun vrai pack qualifié, aucune activation production.

- **Correctifs et présentation (10/12/2026)** : [#1446](https://github.com/Ced59/AmusementParkProject/pull/1446) correctifs de revue tardive IMP-016 ; [#1447](https://github.com/Ced59/AmusementParkProject/pull/1447) architecture de présentation par fonctionnalité formalisée ; [#1448](https://github.com/Ced59/AmusementParkProject/pull/1448) migration des écrans vers cette présentation.
- **Production directe et rétention (11/12/2026)** : [#1449](https://github.com/Ced59/AmusementParkProject/pull/1449) rétention d'une seule révision publiée ; [#1450](https://github.com/Ced59/AmusementParkProject/pull/1450) résolution des demandes de génération ; [#1452](https://github.com/Ced59/AmusementParkProject/pull/1452) recyclage des réservations ; [#1453](https://github.com/Ced59/AmusementParkProject/pull/1453) récupération des réservations terminales ; [#1454](https://github.com/Ced59/AmusementParkProject/pull/1454) journal durable et reprise des enqueues ; [#1455](https://github.com/Ced59/AmusementParkProject/pull/1455) maintenance automatique des réservations ; [#1456](https://github.com/Ced59/AmusementParkProject/pull/1456) inventaire borné du nettoyage. ([#1451](https://github.com/Ced59/AmusementParkProject/pull/1451) est une PR backlog sans rapport, toujours ouverte au 16/12.)
- **Éviction et détachement (11–15/12/2026)** : [#1457](https://github.com/Ced59/AmusementParkProject/pull/1457) sélection bornée des candidats ; [#1458](https://github.com/Ced59/AmusementParkProject/pull/1458) détachement atomique anti-rejeu ; [#1459](https://github.com/Ced59/AmusementParkProject/pull/1459) approbation monotone après détachement ; [#1460](https://github.com/Ced59/AmusementParkProject/pull/1460) autorisations indépendantes d'éviction ; [#1461](https://github.com/Ced59/AmusementParkProject/pull/1461) initialisation désactivée du registre d'éviction ; [#1462](https://github.com/Ced59/AmusementParkProject/pull/1462) revalidation du fence source sous mutex.
- **Préparation Essential FR et lectures privées (15–16/12/2026)** : [#1463](https://github.com/Ced59/AmusementParkProject/pull/1463) fiabilisation CI mobile (fichier de contrôle APF Dev) ; [#1464](https://github.com/Ced59/AmusementParkProject/pull/1464) préconstruction de la révision Essential FR approuvée ; [#1465](https://github.com/Ced59/AmusementParkProject/pull/1465) protection des mutations du catalogue pendant les lectures ; [#1466](https://github.com/Ced59/AmusementParkProject/pull/1466) isolation de la configuration de génération ; [#1467](https://github.com/Ced59/AmusementParkProject/pull/1467) lectures privées Android contrôlées par clé d'appareil (HEAD `9f152d0`).
- **Ouverte au 16/12/2026** : [#1468](https://github.com/Ced59/AmusementParkProject/pull/1468) nettoyage borné et exclusif des objets orphelins (configuration désactivée par défaut, aucun objet supprimé en production par son déploiement).

### Gates

[Journal détaillé des gates, décisions et risques](08-journal-gates-risques.md) — critères, autorités, preuves et décisions. État ci-dessous au 18 décembre 2026.

| Gate | Lot(s) de validation | État au 16/12/2026 | Preuve / décision |
|---|---|---|---|
| A | [IMP-007](01-pilote.md#imp-007) | GO construction interne conditionnel (#1425 fusionnée le 06/12/2026) ; pas de GO opérationnel | [DEC-016 / dossier §8](12-imp-007-final-evidence-runbook.md) |
| B | [IMP-021](01-pilote.md#imp-021) | **Franchie — GO propriétaire 18/12/2026** | Candidat 12969 recetté physiquement, voir ligne IMP-021 et journal §7 |
| C / P | [IMP-034](01-pilote.md#imp-034) | Non franchie | — |
| D | [IMP-064](02-android-v1.md#imp-064) | Non franchie | — |
| Android V1 | [IMP-066](02-android-v1.md#imp-066) | Non franchie | — |
| V2 par capacité / E partielle | [IMP-099](03-enrichissements-ios.md#imp-099) | Non franchie | — |
| iOS | [IMP-101](03-enrichissements-ios.md#imp-101) | Non franchie | — |
| E/F restantes | [IMP-117](04-ecosysteme.md#imp-117) | Non franchie | — |
| LAB | Lots conditionnels indépendants | Non engagé | — |

> Mise à jour #1468 (16/12/2026) : le nettoyage borné et exclusif des objets orphelins est clôturé par la PR [#1468](https://github.com/Ced59/AmusementParkProject/pull/1468) elle-même (configuration désactivée par défaut, aucun objet supprimé en production par son déploiement ; activation toujours soumise à audit des droits, capacité physique et procédure de récupération). La mention « Ouverte » ci-dessus décrit l'état au moment de la synthèse du 16/12.
>
> Note coordonnée (0,0) (16/12/2026) : écart relevé entre l'audit IMP-002, qui exclut (0,0) des points valides, et le lecteur catalogue du pack Essential, qui l'acceptait. La PR portant cette note aligne le code sur l'audit : le lecteur omet (0,0) comme une coordonnée absente (l'élément reste listé, sans point) et le codec refuse toute projection contenant un point (0,0), afin qu'aucun point faux n'entre dans une empreinte approuvée. Gate B toujours non franchie, aucun vrai pack diffusé.

> Droits Essential métadonnées — décision propriétaire A1 / DEC-019 (16/12/2026) : les droits sont considérés acquis par défaut pour chaque parc, pour le seul périmètre Essential métadonnées (nom du parc, des items et des zones, identifiants, taxonomie, ordre/rattachement, coordonnées et points fonctionnels du catalogue APF, transformation + redistribution offline ; aucun média, description, plan, tuile, horaire, tarif ni restriction). Noms autorisés tels quels en usage descriptif, sans logo ni charte exploitant ; coordonnées Le Fleury déclarées relevés propres APF. Attribution : « Données Amusement Parks Fan ». Portée : APF Dev privé et diffusion publique ultérieure (ne vaut pas autorisation de publication immédiate). Validité : 1 an renouvelable, retrait anticipé si changement catalogue significatif ou demande exploitant. Validation automatique par parc, sans questionnaire : contrôles avant empreinte/approbation (périmètre Essential strict, compteurs cohérents, points valides hors (0,0), zones FR si présentes, manifeste offline + transformation + attribution + expiration) ; si tout passe, empreinte et approbation suivent le circuit prévu sans re-questionner les droits. Escalade exception uniquement, avec arrêt et question ciblée au propriétaire : source tierce connue/signalée, contenu hors Essential, compteur anomal, demande exploitant, écart manifeste. Limites : décision propriétaire qui ne crée pas un droit tiers inexistant ; photos, plan, tuiles, descriptions et vidéos hors politique ; première approbation Gate B explicite et prouvée, automatisation complète de l'inscription au registre d'approbation = lot ultérieur après Gate B. Le Fleury est la première application. Gate B non franchie : empreinte A2 non calculée, aucune approbation A3, aucun pack généré ou servi, provisionnement et qualification toujours ouverts.

> Correctifs visite offline (16/12/2026 au soir) : décision propriétaire « lisible jusqu'à expiration du pack » implémentée sur la branche du draft #1445 (bail de visite restaurable, registre v2, réinstallation de la révision exacte après suppression). Non recetté : CI et recette physique S24 Ultra requises avant merge. **Gate B toujours non franchie**, aucun pack réel généré ni servi.

> Candidat Gate B (17/12/2026) : empreinte A2 et approbation A3 Le Fleury Essential FR obtenues, provisionnement et génération D1 du vrai pack prouvés, autorités UTC/retraits provisionnées OFF dans l'API VPS (DEC-020, clés distinctes), matériel public candidat embarqué dans #1445 sortie du draft pour distribution APF Dev automatique (IMP-004D). Service téléchargements D2 et recette physique S24 Ultra restent à prouver. **Gate B toujours non franchie.**
