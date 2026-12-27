# Journal des gates, décisions et risques — Amusement Parks Fun Mobile

> IMP-001 · 3 décembre 2026. [Charte et protocole](../../product/mobile-pilot-charter-2026-12-03.md) · [Roadmap](../mobile-implementation-roadmap.md) · [Registre IMP](07-suivi.md).
>
> État initial (3 décembre 2026) : tous les lots techniques et gates restaient non franchis. Document vivant, compléter par preuves datées et décisions du propriétaire. Ne jamais remplacer une valeur inconnue par un résultat inventé. Un merge de documentation n'est pas une preuve de faisabilité.
>
> **État au 18 décembre 2026 :** Gate A en GO de construction interne conditionnel (DEC-016) ; **Gate B franchie — GO propriétaire du 18 décembre 2026** (IMP-021, PR #1445, candidat APF Dev 0.2.4/12969 recetté physiquement, voir §7) ; gates C/P, D, V1, E, Apple et LAB non franchies ou non engagées. Détail des lots : [registre de suivi](07-suivi.md).

## 1. Journal de décisions

| ID | Décision / question | État initial | Autorité / preuve | Suite |
|---|---|---|---|---|
| DEC-001 | Android-first, iOS préparé dès le spike ; KMP + CMP | Accepté | [ADR framework](../../architecture/mobile-framework-decision-2026-12-03.md), PR #1410 | Réexamen faisabilité IMP-007 |
| DEC-002 | Référentiel 193 MOB, P anonyme et V1 compte facultatif | Base produit acceptée pour exécution | [Périmètre](../../product/mobile-functional-scope-2026-12-03.md), PR #1411 ; roadmap #1413 | Respecter horizons ; arbitrages de détail restent ouverts |
| DEC-003 | UX V6, cinq destinations et mode visite | Accepté | [UX](../mobile-ux-ui-design-2026-12-03.md), PR #1412 | Recette native ultérieure |
| DEC-004 | Roadmap 131 IMP, une PR à la fois | Accepté | [Roadmap](../mobile-implementation-roadmap.md), PR #1413, merge 466726e | Registre vivant |
| DEC-005 | Charte, responsabilités et protocole IMP-001 | Accord de poursuite reçu ; rôles techniques à confirmer | [Charte](../../product/mobile-pilot-charter-2026-12-03.md) | Consigner confirmation des responsabilités avant clôture complète IMP-001 |
| DEC-006 | Parc pilote et second parc contrasté, droits, données | Sélection validée : Le Fleury puis Bellewaerde (03/12/2026) ; qualification ouverte | [Audit IMP-002](09-audit-parcs-pilotes-2026-12-03.md) | Relevé actuel, droits et vérifications ; aucun GO technique |
| DEC-007 | SDK carto/format pack/DB/HTTP/DI | Propositions : MapLibre Native (wrapper à tester), Room KMP, Ktor, DI manuelle, pack signé | [ADR IMP-003](../../architecture/mobile-technical-adrs-2026-12-03.md) | Preuve release et arbitrage IMP-005/006/007 ; coût/licence à qualifier |
| DEC-008 | Auth native PKCE, sessions, vie privée, cache et rétention | Proposition code+PKCE navigateur système, stockage sécurisé et owner isolation | [ADR IMP-003](../../architecture/mobile-technical-adrs-2026-12-03.md) | Pas d'auth en P ; contrats et tests V1, gate D |
| DEC-009 | CI/version mobile indépendante et signature | Politique mergée, preuve native et signature ouvertes | [Politique IMP-004](../../architecture/mobile-ci-versioning-2026-12-04.md) | CI/revue, preuve mobile-only et quotas à confirmer ; aucun store/signature |
| DEC-010 | Appareils Android réels, runner macOS, iPhone, SDK minimums | Ouvert | IMP-005/007 ; iPhone gate Apple | Identifier moyens et quotas avant dépense |
| DEC-011 | Seuils BUD-01..14 et enveloppes de coût | Proposés, non mesurés | Charte §5, IMP-007 | Mesurer, confirmer/ajuster avec justification |
| DEC-012 | Comptes Play/Apple, clés et frais, autorisation distribution | Ouvert | IMP-005/066/101 | Vérifier besoin et règles au lot, aucun achat implicite |
| DEC-013 | Protocole d'événements non-tour et standalone | Ouvert | IMP-002/003 ; contrat PASS V1 | Local uniquement tant que contrat cible non validé |
| DEC-014 | Live, routage, geofencing, UGC, modèle économique | Conditionnel | Gates E/F et LAB | Non-objectifs P ; preuve droits, valeur, coût et consentement avant GO |
| DEC-015 | Diagnostic Dev intégré ; production inaccessible par défaut, activation contrôlée temporaire et révocable à étudier | Orientation propriétaire acceptée 06/12/2026 | [IMP-007 dossier](10-imp-007-qualification-gate-a.md) | IMP-008 séparation Dev, IMP-013 conception privacy et autorisation avant production |

Les décisions acceptées sont celles du cadrage ; elles ne présument ni validation de tous les budgets nouveaux ni preuve technique. Ajouter chaque modification avec date, auteur/autorité, état précédent, motif, lien de preuve et lot concerné.

| DEC-016 | Clôture préparation, MapLibre maintenu, périmètre Gate A de construction limité | Demande de finalisation propriétaire du 06/12/2026 ; GO construction interne conditionnel, #1425 fusionnée le 06/12/2026 | [Dossier final §8](12-imp-007-final-evidence-runbook.md) | Preuves d'exploitation obligatoires avant capacité et gates B/C/P/D/Apple ; aucun GO store ni dérogation droits/privacy/intégrité/sécurité |
| DEC-017 | Présentation mobile par fonctionnalité (écrans, state holders, diagnostics séparés) | Accepté et appliqué les 10/12/2026 | PR #1447 (formalisation) et #1448 (migration), [MOBILE/ARCHITECTURE.md](../../../MOBILE/ARCHITECTURE.md) | Toute nouvelle fonctionnalité suit cette organisation ; ne valide aucun IMP ni aucune gate |
| DEC-018 | Convergence IMP-021 par draft unique alimenté de sous-PR serveur indépendantes | En cours depuis le 09/12/2026 ; écart assumé à la règle « un lot = une PR », tracé au registre | Draft PR #1445 ; sous-PR #1446 à #1467 fusionnées, #1468 ouverte au 16/12/2026 | Gate B reste conditionnée aux droits, au provisionnement et à la recette physique du vrai pack ; ne pas fusionner le draft avant cette validation |
| DEC-019 | Politique de droits Essential métadonnées à validation automatique par parc (A1) | Tranché par le propriétaire le 16/12/2026 : droits considérés acquis par défaut pour chaque parc sur le seul périmètre Essential métadonnées (noms descriptifs tels quels sans logo/charte, coordonnées du catalogue APF — Le Fleury déclaré relevés propres —, lignes internes APF, transformation + offline), attribution « Données Amusement Parks Fan », portée APF Dev privé + diffusion publique ultérieure, validité 1 an renouvelable ; validation automatique par contrôles avant empreinte/approbation, sans questionnaire ; escalade sur exception seulement (source tierce, hors Essential, compteur anomal, demande exploitant, écart manifeste) | Décision propriétaire du 16/12/2026 ; ne crée pas un droit tiers inexistant ; médias/plan/tuiles/descriptions/vidéos hors politique ; première approbation Gate B explicite et prouvée, automatisation complète du registre d'approbation en lot ultérieur après Gate B ; Le Fleury première application | Empreinte A2 puis approbation A3 explicite de la première révision ; R-01 réduit au périmètre Essential, reste ouvert hors Essential ; Gate B non franchie |
| DEC-020 | Autorités pilote UTC et retraits servies par l'API VPS, même hôte que les packs (option A) | Tranché par le propriétaire le 17/12/2026 : abandon de l'exigence d'hôte différent pour les autorités UTC/retraits ; endpoints des trois documents épinglés = `https://amusement-parks.fun/api` ; séparation par clés de signature P-256 distinctes (pack / UTC / retraits), documents et pins exacts inchangés ; risque accepté : une compromission du VPS affecte packs et autorités ensemble, l'indépendance opérationnelle n'est plus revendiquée | Décision propriétaire du 17/12/2026 ; contrôles client retirés : hôte différent du pack et refus des hôtes publics pour les autorités, remplacés par l'égalité exacte avec l'origine pack approuvée et la distinction des clés UTC/retraits | Provisionnement des deux clés autorités sur le VPS (OFF puis activation explicite), remplissage du matériel candidat #1445, CI Android/iOS, recette physique ; Gate B non franchie |
| DEC-021 | Serving pilote permanent : fin de la fenêtre d'admission appareil de 24 h | Tranché par le propriétaire le 22/12/2026 : le service privé de téléchargement des packs pilote passe en régime permanent pour le seul appareil enrôlé, sans réouverture manuelle récurrente. La borne code de validation passe de 24 h à 366 jours (`MaximumDeviceWindow`), alignée sur la validité d'un an de l'approbation des packs (DEC-019) ; l'opérateur pose les trois échéances liées (fenêtre appareil, état de contrôle, permis de service) à l'expiration de l'approbation en vigueur, soit le 17/12/2027 pour `le-fleury-fr-essential-r1`. Protections inchangées : clé appareil P-256 unique contrôlée hors bande, packs signés et approbation exacte liée au permis, autorités UTC/retraits indépendantes (DEC-020), mode privé inactif par défaut hors configuration montée, révocation immédiate par retrait du serving ou fermeture de l'état de contrôle, fence catalogue maintenu (toute écriture catalogue referme l'admission ; réouverture = relance du script opérateur idempotent, sans fenêtre de temps) | Décision propriétaire du 22/12/2026 après échec du retéléchargement du pack pendant la recette IMP-028 (fenêtre D2 expirée le 18/12/2026 à 23 h 47, service fermé depuis) ; remplace la borne « fenêtre de recette de 24 h au plus » du document d'architecture du 16/12/2026 pour le mode monté production ; la distribution publique des packs (IMP-016/018/039) reste la cible V1 et n'est pas modifiée par cette décision | Code + tests (borne 366 jours), script opérateur permanent idempotent, activation VPS par le propriétaire puis retéléchargement du pack en preuve ; Gate B déjà franchie, aucune exigence MOB soldée par cette décision |
| DEC-022 | Correction du journal dans le fuseau de session plutôt que dans le fuseau courant de l'appareil | Risque accepté pour le pilote par le propriétaire le 23/12/2026 : le pilote est mono-parc (Le Fleury, Europe/Paris) et le cas exige un changement de fuseau de l'appareil pendant une session ouverte ; les instants UTC stockés restent exacts, seule la conversion murale d'une correction suit le fuseau courant. Traitement reporté à un lot d'horloge dédié ultérieur, avec la migration v4 prévue par l'arbitrage, plutôt que d'élargir IMP-030 | Décision propriétaire du 23/12/2026 sur le finding Codex P2 « Resolve journal corrections in the session zone » de la PR #1537 ; thread résolu comme arbitrage documenté, pas comme correctif livré | Lot d'horloge dédié ultérieur ; aucune exigence MOB soldée par cette acceptation de risque |

## 2. Registre des gates et responsables

| Gate | Lot | Vérifications incontournables | État | Autorité de passage |
|---|---|---|---|---|
| Cadrage IMP-001 | [IMP-001](01-pilote.md#imp-001) | Charte et protocole acceptés, responsabilités identifiées, contrôle MOB/UX/ECO, PR et revue | À valider | Propriétaire produit et responsable technique à confirmer |
| A | [IMP-007](01-pilote.md#imp-007) | Faisabilité Android/iOS, architecture, signature Dev, sécurité contextualisée, décision de portée ; preuves restantes exigées avant capacités réelles | GO construction interne conditionnel après merge #1425 + CI post-merge verte ; exploitation non qualifiée ([DEC-016](12-imp-007-final-evidence-runbook.md)) | Propriétaire + technique, référent droits pour exploitation |
| B | [IMP-021](01-pilote.md#imp-021) | Pack réel autorisé, appareil neuf, mode avion, reprise, corruption/rollback, budget et ancienne compatibilité | **Franchie — GO propriétaire 18/12/2026** (voir §7) | Propriétaire + technique |
| C/P | [IMP-034](01-pilote.md#imp-034) | Pilote anonyme, valeur terrain, scénarios P/U01–U04/U09/U18/U20, U19 applicable, données, langues, batterie et intégrité | **Franchie — GO propriétaire 27/12/2026** (voir §8) ; restes R-P1 à R-P12 ouverts, acceptés comme dettes des trains suivants | Propriétaire + technique, retours testeurs |
| D | [IMP-064](02-android-v1.md#imp-064) | Auth, idempotence/sync, cross-user, droits/export/suppression, anciens clients et migrations | Non franchie | Propriétaire + technique, confidentialité |
| V1 Android | [IMP-066](02-android-v1.md#imp-066) | Toutes exigences P+V1, deux parcs qualifiés, huit langues, tests réels/fermés, règles Play revérifiées, signature, support, accord avant publication et approbation réelle | Non franchie | Propriétaire, approbation store distincte |
| E partielle / V2 | [IMP-099](03-enrichissements-ios.md#imp-099) | Chaque capacité autorisée et mesurée ; live TTL/source, graphe, push, boussole, coût ; options non qualifiées OFF | Non franchie | Propriétaire + technique, droits |
| Apple | [IMP-101](03-enrichissements-ios.md#imp-101) | iPhone réel, parité P/V1, signatures, TestFlight, identité, permissions/privacy, règles Apple et accord | Non franchie | Propriétaire, approbation store distincte |
| E/F restantes | [IMP-117](04-ecosysteme.md#imp-117) | Modération, consentement, geofencing justifié, exploitation et coût, privacy/UGC, décisions conditionnelles | Non franchie | Propriétaire + technique, exploitation |
| LAB | [Lots conditionnels](05-laboratoire.md) | Business case, preuve valeur, licences, coût, sécurité/permissions, GO/NO-GO distinct | Non engagé | Propriétaire par étude |

Statuts gate : Non franchie / En préparation / Bloquée / GO / NO-GO / Réouverte. Une gate GO porte date, SHA/artefact et preuves, responsable(s), conditions de portée et éventuelles dérogations chiffrées approuvées. Aucun GO sur simple CI, ni gate globale sur option étudiée. Les critères critiques intégrité, droits, confidentialité et sécurité ne sont pas dérogeables.

### 2.1 Preuves attendues par gate

| Preuve | A | B | C | D | Android | iOS |
|---|---|---|---|---|---|---|
| ADR / contrats / compatibilité | Requis | Revalider | Revalider | Requis auth/sync | Revalider | Revalider OS |
| Droits et readiness | Pilote | Pack réel | Terrain | Régression | Second parc | Parité |
| Android release réel | Requis | Requis | Requis | Requis | Requis | Comparatif |
| Compilation iOS/macOS | Requis | Régression selon lot | Régression | Régression | Régression | iPhone + signature réelle |
| Tests offline/kill/restauration | Spike | Critiques pack | Critiques visite | Cross-user/sync | Régression | Régression |
| Métriques BUD | Baseline et seuils acceptés | Pack/VPS | Journée/autonomie/valeur | Sync/charge | Release/qualité | iPhone |
| Conformité, permissions, signature | Dossier/stratégie | Droits | Consentement | Droits utilisateur | Déclarations Play | Déclarations Apple |
| Retours terrain | Protocole | Technique | Réels | Intégrité | Réels/testeurs requis | Réels/TestFlight |
| Autorisation et décision | GO explicite | GO explicite | GO explicite | GO explicite | GO + approbation | GO + approbation |

## 3. Registre des risques

Échelle proposée : criticité C (blocage de gate si avéré), H (risque élevé, plan de réduction obligatoire), M (risque modéré, suivi). Il s'agit d'une qualification initiale qualitative, pas d'une probabilité mesurée. Propriétaire des actions = responsable du lot, titulaire à confirmer avec la charte.

| ID | Risque | Niveau | Action préventive / preuve attendue | Lot | État |
|---|---|---|---|---|---|
| R-01 | Redistribution de fonds/plan/média sans droit | C | Audit usage lecture/offline/transformation, attribution et source ; repli autorisé, NO-GO si carte non qualifiée | IMP-002/003/006/007 | Ouvert, réduit le 16/12/2026 pour le périmètre Essential métadonnées (DEC-019 : politique générale, droits considérés acquis par défaut, validation automatique par parc avec escalade sur exception, attribution arrêtée) ; reste ouvert et critique pour photos, plan officiel, tuiles/fond cartographique, descriptions, vidéos, tier complete et tout contenu hors Essential ; la politique ne crée pas un droit tiers inexistant, toute source tierce signalée rouvre la question pour le parc concerné ; empreinte/approbation de la révision exacte toujours requises avant génération |
| R-02 | Catalogue/coords/entrées/zone incomplets | H | Matrice de readiness par champ et source, liste alternative, correction par circuit officiel | IMP-002/021/034 | Ouvert |
| R-03 | SDK KMP/carto/SQLite iOS incompatibles | C | Spike isolé Android release + iOS compile, alternatives/coût de sortie ADR | IMP-003/005/006/007 | Ouvert, réduit pour KMP/SQLite (trains 0.1/0.2) ; carto réelle et iPhone physique toujours non qualifiés |
| R-04 | Appareils et macOS/signature indisponibles | C | Inventaire moyens et quotas, artefacts signés environnement protégé ; pas de faux benchmark | IMP-004/005/007/101 | Ouvert |
| R-05 | Workflow mobile-only redéploie Web ou casse checks | H | Classification testée, check agrégé, préservation dispatch/rollback et bump Web pour API | IMP-004 | Ouvert, réduit : classification démontrée par les lots 0.1/0.2 sans déploiement VPS parasite consigné |
| R-06 | Surcoût cartes/CI/stockage/stores | H | Inventaire tarifs/quotas vérifiés, nouveaux frais soumis au propriétaire, pack borné | IMP-002/004/007/066/101 | Ouvert |
| R-07 | CPU/RAM/IO du VPS saturés | C | Baseline, jobs préconstruits bornés, cache/ETag, aucun pack par requête ni stress test prod | IMP-007/015/021 | Ouvert |
| R-08 | Batterie, latence, mémoire insuffisantes | H | Release sur Android physique, protocole BUD, GPS stoppé, mesures comparables | IMP-006/007/013/034 | Ouvert |
| R-09 | Pack corrompu, crash ou disque plein | C | Install atomique, validation, rollback, migrations et injection de pannes | IMP-006/018/019/021 | Ouvert : tranches Dev recettées (IMP-018/019), vrai pack et Gate B non prouvés |
| R-10 | Perte ou duplication de journal | C | ID stable, commit local, tests double geste/kill et undo exact | IMP-027 à IMP-032 selon fiche ; IMP-034 | Ouvert |
| R-11 | Absence de valeur vs site Web | H | Parcours comparatif réel et retours, gate C avant compte/sync | IMP-033/034 | Ouvert |
| R-12 | Fuite privée (GPS, log, compte, journal) | C | Permissions progressives, données minimales, stockage séparé et cross-user, threat model | IMP-003/013/064 | Ouvert |
| R-13 | Auth/contrat PASS incompatible, conflit ou retry | C | ADR identité et contrat réel, non-tour local, idempotence, tombstone, pas de LWW universel | IMP-003/002 puis IMP-064 | Ouvert |
| R-14 | Store refusé ou accès compte/testeurs manquants | H | Revalider règles et compte, signatures, testeurs, déclarations, support ; aucune date promise | IMP-066/101 | Ouvert |
| R-15 | Fonction non accessible / longue traduction | H | Composants V6 contrastés, cibles tactiles, liste, TalkBack, 8 langues, texte agrandi | IMP-010/033/064 | Ouvert |
| R-16 | Geofencing/UGC/partage non opérable | H | Hors P ; consentement, modération, coût et stop conditionnel | IMP-099/117 | Différé |
| R-17 | Scope creep et multiplication de PR non indépendantes | H | Registre stable MOB/UX/IMP, une PR à la fois, sous-lot explicite et gates | IMP-001 puis transverse | Ouvert et constaté sur IMP-021 (draft + ~20 sous-PR serveur, DEC-018) ; complexité du serveur de packs devenue poste dominant, à contenir avant le train 0.3 |
| R-18 | Backups/rollback client incompatibles | C | Migration additive et versionnée, restore, forward fix, server compat, pas de wipe | IMP-019/032/064/066 | Ouvert |
| R-19 | Correction du journal résolue dans le fuseau courant de l'appareil plutôt que dans le fuseau de session | M | Risque accepté pour le pilote mono-parc Europe/Paris (DEC-022) ; traitement dans un lot d'horloge dédié ultérieur, avec la migration v4 prévue par l'arbitrage | IMP-030 puis lot d'horloge dédié | Accepté pour le pilote le 23/12/2026, traitement différé |

À chaque gate, réévaluer les risques ouverts : déclencheur constaté, gravité réelle, preuve, action, échéance liée au lot et décision. Un risque différé reste présent. Les risques C bloquent le lot concerné lorsqu'avérés ; un écart de périmètre exige accord et ne vaut pas livraison d'une capacité.

## 4. Fiches d'évidence à renseigner

### ENV / moyens

- Appareil/OS/RAM/écran : **à identifier** ; aucun identifiant sensible.
- Android SDK/JDK/Gradle/Kotlin/CMP/Xcode : **à relever** après vérification compatibilité.
- Artefact/signature/checksum et commit : **à renseigner**.
- Parc/révision/langue/droits : **à qualifier**.
- Baseline réseau/VPS, environnement, outil, paramètres : **à mesurer**.
- Coûts/quota et plafond approuvé : **à vérifier**.

### EVID — mesure / recette

| Champ | Valeur à renseigner |
|---|---|
| ID preuve, UTC, auteur / rôle | — |
| IMP / ECO / MOB / U / BUD | — |
| SHA, PR, CI, artefact et variant | — |
| Environnement et données autorisées | — |
| Méthode, n, conditions, outil/version | — |
| Mesures brutes anonymisées / lien rapport | — |
| Cible approuvée et valeur réelle | — |
| Résultat PASS / FAIL / NON TESTÉ / N/A justifié | — |
| Limites, écart, risque et action | — |
| Décision et responsable | — |

### DEC — passage / blocage

| Champ | Valeur à renseigner |
|---|---|
| Gate, date UTC, décision GO/NO-GO/Bloquée | — |
| Lots, SHA, versions et flags | — |
| Preuves acceptées (liens) | — |
| Invariants critiques vérifiés | — |
| Risques non clos et conditions | — |
| Budget réel vs approuvé / dérogation autorisée | — |
| Signature/accord propriétaire et technique (référence) | — |
| Prochaine action, ou raison du stop | — |

## 5. Historique initial

- 2026-12-03 : choix KMP/CMP, périmètre, UX et roadmap intégrés ; merge roadmap `466726e`. Démarrage IMP-001 autorisé. Aucune mesure, licence, clé, compte store, signature ou build validée par ce journal.
- 3 décembre : accord de poursuivre et audit prioritaire Bellewaerde/Le Fleury demandé par le propriétaire. Version Web 6.0.47 appliquée sur retour Codex P1 (règle AGENTS actuelle) ; CI/revue à clôturer. Confirmation des responsabilités techniques et seuils finaux restent ouverts ; aucune gate technique franchie.

- 2026-12-03 : PR #1414 mergée `d3543a4` après CI et revue ; audit préliminaire IMP-002 enregistré, Le Fleury puis Bellewaerde proposés. L'accès aux réponses publiques JSON actuelles n'a pas abouti depuis l'environnement de travail ; export/collecte actuelle, droits et responsabilités techniques restent à confirmer. Aucune gate technique franchie.

- 2026-12-03 : le propriétaire valide Le Fleury comme premier pilote et Bellewaerde comme second, depuis son téléphone ; aucun lancement de commandes exigé. DEC-006 choix accepté, qualification ouverte. Revue #1415 : omission de AttractionLocations dans la projection publique confirmée ; collecteur v2 rapporte null/indisponible et conserve les compteurs historiques séparés. R-01/R-02 restent ouverts.

- 2026-12-03 : PR #1415 mergée `dfed01a` après CI et revue sans finding. Choix des parcs accepté, données courantes et droits encore ouverts. IMP-003 : cinq ADR proposés, threat model et preuves U04/U05/U06/U13/U16/U19 ; versions, SDK et seuils finaux non actés. Aucune gate technique franchie.

- 2026-12-04 : PR #1416 mergée `e1034f8`, CI 47174208173 success, Codex sans finding. IMP-004 lancé : version mobile 0.0.0 indépendante et CI classifiée ; validation et vérification des quotas en attente. Aucun GO gate A.

- 2026-12-05 : PR #1417 mergée `1760d2f`, CI 47296398966 et revue Codex vertes. IMP-005 : prototype KMP/CMP, deux moteurs Ktor, jobs natifs sur runners standard publics, version mobile 0.0.1/Android 2/iOS 1 ; preuve CI, recette physique, scan du graphe exact et signature interne protégée en attente. Aucun achat ni GO gate A. Une modification de production.yml est un changement CI partagé selon la règle adoptée, donc version Web de transition 6.0.51 ; aucune modification du métier Web/API.

- 2026-12-06 : DEC-016 — clôture de la préparation conditionnelle aux contrôles et au merge #1425 ; choix MapLibre maintenu avec qualification limitée ; liste de preuves différées par lot dans le dossier final. Aucun GO terrain, données non autorisées ni distribution publique.

## 6. Historique 7–16 décembre 2026 (ajouté le 16/12/2026)

- 2026-12-07/08 : train 0.1 fusionné lot par lot (IMP-008 à IMP-013, PR #1427 à #1436), recettes Android physiques acceptées par le propriétaire ; iOS en simulateur CI uniquement, TalkBack/texte 200 % non prouvés physiquement. Aucune exigence MOB déclarée soldée.
- 2026-12-08/09 : train 0.2 construit en tranches Dev recettées (IMP-014 à IMP-020, PR #1437 à #1444) ; readiness et génération de packs fusionnées OFF (#1438/#1441). Version mobile 0.2.4 au 16/12.
- 2026-12-09 : ouverture du draft de convergence IMP-021 (#1445). Gate B explicitement non franchie ; aucun APK de simulation supplémentaire.
- 2026-12-10 : présentation par fonctionnalité formalisée puis appliquée (#1447/#1448, DEC-017) ; correctifs de revue tardive IMP-016 fusionnés (#1446).
- 2026-12-11 au 16 : sous-PR serveur de production directe, rétention/éviction, préconstruction Essential FR et lectures privées Android fusionnées (#1449 à #1467, détail au registre) ; #1468 (nettoyage d'objets orphelins) ouverte au 16/12, configuration désactivée par défaut.
- Au 16/12/2026 : blocages Gate B inchangés dans leur nature — droits et empreinte du contenu réel Le Fleury Essential FR, provisionnement hors Git (signataire, registre, accès séparés), qualification stockage/catalogue, recette du vrai parcours sur APF Dev physique. Aucune activation production, aucun vrai pack diffusé, aucune gate nouvelle franchie.
- 2026-12-16 (soir) : DEC-019 — politique de droits Essential métadonnées tranchée par le propriétaire : droits considérés acquis par défaut pour chaque parc sur ce seul périmètre, validation automatique par parc avec escalade sur exception, attribution « Données Amusement Parks Fan », portée privé + public ultérieur, validité 1 an renouvelable ; Le Fleury première application (coordonnées relevés propres APF, noms descriptifs tels quels). Gate B toujours non franchie : aucune empreinte approuvée, aucun pack généré ou servi, première approbation explicite requise.

## 7. Gate B — GO du 18 décembre 2026

**Décision : Gate B GO, propriétaire, 18 décembre 2026 à 08 h 00
(Europe/Paris)** (« Gate B GO, merge #1445 »), après recette complète
validée le matin même. Recette cœur acceptée le 17 décembre 2026 à
23 h 53. Ce GO franchit la Gate B du train 0.2 (chaîne de packs
offline prouvée sur vrai pack pilote) ; il ne solde aucune exigence MOB
individuelle sans critère complet, ne vaut ni GO opérationnel public, ni
qualification iOS, ni autorisation de publication store/publique.

### Candidat exact recetté

- APF Dev 0.2.4, versionCode **12969**, PR #1445 head exact
  `08263faa87bcbddd0b64e24c4954f6bebab9e11a`. Distribution automatique
  IMP-004D prouvée (run `50168185565`, événement `workflow_run`, sans
  commentaire, dispatch ni approbation d'environnement ; ledger
  `mobile/dev/build/12969`). CI source `50165688101` Required verte ;
  revue Codex exacte sans finding ; 15 threads, 0 non résolu. iOS
  simulateur annulé sur ce head, non compté validé.
- Installation en mise à jour sur le S24 Ultra du propriétaire, sans
  désinstallation ; enrôlement de l'installation réussi (le candidat
  12775, rejeté, échouait à l'enrôlement sur chemin frais).

### Chaîne prouvée (17 décembre 2026)

1. **A2 empreinte** Le Fleury Essential FR :
   `e278ad8eff0bfa151a1414efa20506875b5c77461fc9eccc226338a0118406cd`,
   38 items, 0 zone, 64 points (point sentinelle (0,0) exclu, accepté
   par le propriétaire).
2. **A3 approbation** explicite par l'admin dédié : révision
   `le-fleury-fr-essential-r1`, séquence 1, expiration 17 décembre
   2027, attribution « Données Amusement Parks Fan » (DEC-019).
3. **Provisionnement VPS** : bucket MinIO privé quota 128 Mio, comptes
   bornés writer/reader/maintenance, tests négatifs conformes,
   anonyme 403, clé pack P-256 `apf-pack-2026-01`.
4. **Qualification C** lecture seule : 21 PASS, 0 FAIL, 11 NON-MESURE
   documentées (quota prouvé au provisionnement, pas de baseline
   charge, couverture catalogue partielle).
5. **D1 génération** activée pour Le Fleury seul : révision publiée,
   5 objets, environ 8 Kio. **Autorités pilote option A** (DEC-020,
   clés P-256 distinctes dans l'API VPS) provisionnées puis activées
   (conversion PKCS#8 requise, 200 prouvé).
6. **D2 service ouvert** le 17 décembre 2026 à 22 h 47 UTC : epoch 2,
   fenêtre appareil/état/permis 24 h, fence catalogue actif,
   `CleanupEnabled=true`, admission ouverte en dernier, catalogue gelé
   pendant la recette.
7. **Recette physique** : pack téléchargé et installé depuis l'app
   (« Catalogue installé. »), lecture en mode avion prouvée (résumé
   local vérifié, **38 éléments, 0 zone**, lisible hors connexion
   jusqu'au 17 décembre 2027 — décision durée offline respectée),
   puis le 18 décembre 2026 : suppression du téléchargement et
   retéléchargement de la même révision validés, reboot du téléphone
   puis relecture offline validés. Recette complète validée par le
   propriétaire le 18 décembre 2026 au matin.

### Limites et restes après Gate B

- iOS : simulateur annulé sur le head candidat, aucune qualification
  iPhone physique, liaison appareil iOS plus faible documentée.
  Qualification iOS à reprendre avant toute distribution iOS.
- Non prouvés physiquement : horloge avancée puis réparation en ligne,
  corruption/rollback sur vrai pack, retrait à la reconnexion,
  budgets terrain (BUD). À traiter dans les trains 0.3+ / Gate C.
- Sauvegarde chiffrée hors VPS (clés pack et autorités PKCS#8) :
  transfert et déchiffrement vérifié à confirmer par le propriétaire
  avant suppression des fichiers de travail en clair.
- Packages GHCR `ci-mirror/*` : visibilité privée et accès Actions à
  confirmer, sinon repli amont bruyant.
- Service téléchargements : fenêtre D2 de 24 h expirée le
  18 décembre 2026 à 22 h 47 UTC ; le retéléchargement du pack est
  impossible depuis (constaté en recette IMP-028 le 22/12/2026).
  **DEC-021 (22/12/2026)** : régime pilote permanent — borne code
  relevée à 366 jours, échéances posées à l'expiration de
  l'approbation en vigueur (17/12/2027). Le fence catalogue referme
  toujours l'admission sans réouverture automatique à toute mutation
  catalogue ; la réouverture se fait par relance du script opérateur
  permanent idempotent, sans fenêtre de temps à courir.
- R-01 reste ouvert hors périmètre Essential (photos, plan officiel,
  tuiles, descriptions) ; DEC-019 ne couvre que les métadonnées.

## 8. Gate P — rapport IMP-034 (27 décembre 2026)

Le lot IMP-034 (clôture du pilote) a rédigé le [rapport de Gate P](15-imp-034-rapport-gate-p.md) : état complet du train IMP-022 → IMP-034 avec preuves (PR, candidats APF Dev signés, recettes physiques du propriétaire), capacités validées, et restes ouverts consignés sans être soldés — MOB-APP-08 non soldée (R-P1), iOS non validé et dette horloge du job simulateur (R-P2), DEC-022 / R-19 accepté pour le pilote (R-P3), grille physique IMP-033 considérée OK par décision du propriétaire le 27/12/2026 sans exécution intégrale sur l'appareil (R-P4), second parc Bellewaerde non exercé (R-P5), fond de carte sans tuiles (R-P6), bêta fermée non ouverte (R-P7), version de clôture non arbitrée (R-P8), aucune exigence MOB soldée individuellement (R-P9), diagnostics Dev en anglais (R-P10), restes Gate B (R-P11).

La procédure de bêta fermée anonyme est préparée sur le canal APF Dev existant ([16-imp-034-beta-fermee-anonyme.md](16-imp-034-beta-fermee-anonyme.md)) ; **rien n'a été publié ni ouvert à des tiers**.

**Décisions du propriétaire, 27 décembre 2026 :**
- **D-034-2 — Gate P : GO.** La gate C/P est **franchie**. Les restes R-P1 à R-P12 restent ouverts et sont acceptés comme dettes des trains suivants ; le GO ne les solde pas.
- **D-034-1 — Bêta fermée : aucune ouverture avant la version publique 1.0.0.** Le pilote reste le propriétaire seul ; la procédure préparée reste documentée, explicitement non activée.
- **D-034-3 — Version : clôture du pilote en 0.2.4 conservée** (la fiche visait « 0.5 interne stable »). Le prochain train (refonte graphique) sera le **train 0.3** ; le bump en 0.3 sera appliqué au premier lot de la refonte.
