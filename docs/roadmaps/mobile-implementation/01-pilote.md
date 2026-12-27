# Roadmap mobile — Pilote technique et terrain

> Horizon P · proposition du 3 décembre 2026. [Index et règles](../mobile-implementation-roadmap.md) · [Matrice exhaustive](06-tracabilite.md) · [Périmètre MOB](../../product/mobile-functional-scope-2026-12-03.md) · [UX](../mobile-ux-ui-design-2026-12-03.md).
>
> 34 lots proposés, 38 exigences MOB affectées. Statut de départ (3 décembre 2026) : **non démarré**. **État au 16 décembre 2026 :** IMP-001 à IMP-020 fusionnés, IMP-021 en cours (draft PR #1445, Gate B non franchie), IMP-022 à IMP-034 à faire ; le [registre de suivi](07-suivi.md) fait foi pour les statuts et les preuves. **État au 27 décembre 2026 :** IMP-001 à IMP-033 fusionnés ; IMP-034 en cours de clôture (rapport de Gate P rédigé, **gate C/P franchie — GO propriétaire du 27/12/2026**, décisions D-034-1 à D-034-3 consignées : aucune bêta avant la 1.0.0, clôture en 0.2.4, prochain train refonte graphique = 0.3). Les numéros IMP sont des identifiants de backlog, pas des numéros GitHub. Les versions sont des trains cibles, à ajuster aux releases réelles. Un lot ne démarre qu'après ses dépendances et gates ; tous les lots exécutables appliquent la Definition of Ready/Done et les règles de rollback de l'index. Une PR de cadrage/spike/recette n'est pas une livraison de capacité.

## 0.0 — Cadrage exécutable et spike

**Objectif :** Lever les risques AVANT le socle durable et établir les décisions encore ouvertes.

**Sortie attendue :** Gate A de faisabilité et de construction interne : dossier, décision propriétaire, prototype release Android réel, compilation commune iOS, ADR, chaîne de signature Dev et qualification contextualisée. [DEC-016](12-imp-007-final-evidence-runbook.md) précise les preuves différées obligatoires avant capacités réelles ; aucun GO opérationnel ou sur simple CI.

| Lot | Sujet | Dépendances directes | MOB |
|---|---|---|---:|
| [IMP-001](#imp-001) | Charte de démarrage et journal des gates | — | 0 |
| [IMP-002](#imp-002) | Audit des contrats et readiness du parc pilote | [IMP-001](01-pilote.md#imp-001) | 0 |
| [IMP-003](#imp-003) | ADR identité, cartographie, pack, contrats et sécurité | [IMP-001](01-pilote.md#imp-001), [IMP-002](01-pilote.md#imp-002) | 0 |
| [IMP-004](#imp-004) | Versionnement indépendant et CI isolée | [IMP-001](01-pilote.md#imp-001) | 0 |
| [IMP-005](#imp-005) | Spike KMP/CMP isolé : Android et iOS | [IMP-004](01-pilote.md#imp-004), [IMP-003](01-pilote.md#imp-003) | 0 |
| [IMP-006](#imp-006) | Spike natif carte, GPS et pack atomique | [IMP-005](01-pilote.md#imp-005), [IMP-002](01-pilote.md#imp-002), [IMP-003](01-pilote.md#imp-003) | 0 |
| [IMP-007](#imp-007) | Mesures, ADR finaux, runbooks et gate A | [IMP-006](01-pilote.md#imp-006), [IMP-005](01-pilote.md#imp-005), [IMP-002](01-pilote.md#imp-002), [IMP-004](01-pilote.md#imp-004), [IMP-003](01-pilote.md#imp-003) | 0 |

<a id="imp-001"></a>
### IMP-001 — Charte de démarrage et journal des gates

- **Statut :** PR #1414 mergée, accord de poursuite reçu ; responsabilités techniques à confirmer (voir [registre de suivi](07-suivi.md)).
- **Livrables :** [charte et protocole de mesure](../../product/mobile-pilot-charter-2026-12-03.md), [journal des gates, décisions et risques](08-journal-gates-risques.md).
- **Train / horizon :** 0.0 / P.
- **Dépendances directes :** référentiels de cadrage déjà mergés, décision propriétaire.
- **ECO :** `ECO-A00`, `ECO-A07`.
- **MOB responsables :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **UX concernées (principales) :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **Zones impactées :** Docs/architecture ; aucun code.

**Travail à réaliser.** Créer charte ECO-A00, nommer responsable produit/technique (accord explicite), identifier appareils, rôles, données/permissions, non-objectifs P, matrice des gates et registre de risques ; noter référentiels MOB/UX approuvés et décisions encore ouvertes. Documenter les budgets proposés, méthode de mesure et coûts maximums à arbitrer.

**Tests et preuves.** Contrôle de liens et couverture MOB/UX/ECO ; revue des non-objectifs et protocole de mesure ; vérification que P n'inclut ni compte, ni push/live, ni GPS de fond.

**Acceptation / condition de passage.** Le propriétaire accepte la charte et la méthode ; les cibles non mesurées restent des hypothèses.

**Déploiement, repli et rollback.** Documentation réversible ; aucun accès prod, aucune release.

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-002"></a>
### IMP-002 — Audit des contrats et readiness du parc pilote

- **Statut :** audit mergé PR #1415 ; choix Le Fleury puis Bellewaerde validé ; qualification technique en attente (données actuelles et droits).
- **Livrable :** [audit des candidats et contrats](09-audit-parcs-pilotes-2026-12-03.md), collecte publique bornée `tools/codex/mobile-pilot-audit.mjs`.
- **Train / horizon :** 0.0 / P.
- **Dépendances directes :** [IMP-001](01-pilote.md#imp-001)
- **ECO :** `ECO-A01`, `ECO-B04`.
- **MOB responsables :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **UX concernées (principales) :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **Zones impactées :** Docs/data ; API lecture contrôlée ; PARK_DATA_EDITOR si correction nécessaire.

**Travail à réaliser.** Inventorier OpenAPI réel/DTO/pagination/locales/enum, flags et données publiques ; choisir un candidat puis un parc contrasté, vérifier coordonnées, entrées, zones, médias, millésimes, horaires, restrictions, attribution et licences (lecture ≠ redistribution offline). Mesurer poids indicatif par langue ; produire matrice factuelle avec trous et coûts. Utiliser uniquement lectures autorisées et circuit officiel si une correction catalogue est nécessaire.

**Tests et preuves.** Échantillons reproductibles, matrice de couverture des champs et des droits, exemples anonymes ; confronter types de cibles PASS/standalone ; comparer API et catalogue sans fan-out ni charge production.

**Acceptation / condition de passage.** Parc pilote explicitement validé avec licence et données exploitables ; absence de licence => substitut autorisé ou NO-GO carte/pack, pas de fausse couverture.

**Déploiement, repli et rollback.** Aucune publication/édition directe ; correction séparée via circuit PARK_DATA_EDITOR, sérialisé selon AGENTS.

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-003"></a>
### IMP-003 — ADR identité, cartographie, pack, contrats et sécurité

- **Statut :** PR #1416 mergée (`e1034f8`), ADR proposés ; décisions finales au spike/gate A.
- **Livrable :** [cinq ADR techniques, threat model et critères de preuve](../../architecture/mobile-technical-adrs-2026-12-03.md).
- **Train / horizon :** 0.0 / P.
- **Dépendances directes :** [IMP-001](01-pilote.md#imp-001), [IMP-002](01-pilote.md#imp-002)
- **ECO :** `ECO-A03`, `ECO-A04`, `ECO-A05`, `ECO-A07`.
- **MOB responsables :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **UX concernées (principales) :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **Zones impactées :** Docs/ADR ; threat model ; aucun secret.

**Travail à réaliser.** Proposer Ktor/génération OpenAPI, Room/SQLite et MapLibre Native à vérifier ; alternatives et coûts de sortie. Décrire OAuth/OIDC code+PKCE système, comptes Web et sessions appareil, rotation/révocation, modèle de menace, collecte/retention/export/suppression, permissions. Définir manifeste signé/vérifié, licences, schemaVersion, invalidation, parcours fallback, stratégie migrations, compatibilité/dépréciation, limites outbox ; vérifier politiques stores et SDK au moment de la décision, sans figer une version non testée.

**Tests et preuves.** Revue scénarios U04/U05/U06/U13/U16/U19 ; mapping exact des contrats existants et écarts, analyse coûts récurrents et sécurité. Relecture owner/technique.

**Acceptation / condition de passage.** ADR proposés avec conditions à mesurer au spike ; aucun fournisseur, secret ou abonnement acheté implicitement.

**Déploiement, repli et rollback.** Pas d'implémentation durable avant gate A ; inconnue bloquante conservée.

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-004"></a>
### IMP-004 — Versionnement indépendant et CI isolée

- **Statut :** PR #1417 mergée (`1760d2f`), preuve mobile-only post-merge à confirmer.
- **Train / horizon :** 0.0 / P.
- **Dépendances directes :** [IMP-001](01-pilote.md#imp-001)
- **ECO :** `ECO-A06`, `ECO-A07`.
- **MOB responsables :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **UX concernées (principales) :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **Zones impactées :** AGENTS.md, .github/workflows, scripts de contrôle ; CI uniquement.

**Travail à réaliser.** PR dédiée pour arbitrer et formaliser l'exception mobile-only à la règle de bump Web. Version marketing mobile, build number monotone par plateforme et tags nommés distincts ; chemins MOBILE/, docs, API et FRONT classifiés. Proposer jobs Android/iOS distincts, contrôle agrégé toujours émis même si un job est ignoré ; ne changer production.yml qu'après tests de garde. Les PR API/Web continuent de respecter la release Web et le déploiement actuel ; distinguer documentation-only.

**Tests et preuves.** Tests de classification de changements (docs-only, mobile-only, API-only, FRONT-only, mixte, suppression/renommage, workflow modifié), check requis non bloqué, workflow_dispatch/rollback/maintenance conservés, aucune signature/secrets sur PR non fiables.

**Acceptation / condition de passage.** Mobile-only n'entraîne pas déploiement VPS ni bump Web après acceptation de la nouvelle règle ; API/Web et rollback continuent de fonctionner ; checks obligatoires jamais contournés.

**Déploiement, repli et rollback.** Avant merge de cette PR, AGENTS actuel s'applique ; retour au workflow antérieur si classification douteuse ; aucun déploiement automatique store.

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-005"></a>
### IMP-005 — Spike KMP/CMP isolé : Android et iOS

- **Statut :** PR #1418 mergée (`022c145f`), CI Android/iOS verte et APK + appel API réel recettés sur Android ; autres preuves de recette ouvertes.
- **Train / horizon :** 0.0 / P.
- **Dépendances directes :** [IMP-004](01-pilote.md#imp-004), [IMP-003](01-pilote.md#imp-003)
- **ECO :** `ECO-A02`, `ECO-A06`.
- **MOB responsables :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **UX concernées (principales) :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **Zones impactées :** MOBILE/experiments/ ou projet jetable ; CI Android et macOS.

**Travail à réaliser.** Créer prototype minimal Kotlin + CMP avec Gradle wrapper et versions stables compatibles vérifiées, hôtes Android/iOS, interfaces de plateforme, appel public ciblé, navigation simple, tests common. Vérifier compilation Android release et iOS sur runner macOS, artefact APK testable/AAB signé interne via environnement protégé. Windows : documenter JDK/Android SDK/Android Studio, installation appareil. Identifier licences des dépendances ; pas de mélange du spike et du socle durable.

**Tests et preuves.** Compilation common et Android, installation release sur appareil réel, compilation iOS, scan dépendances, smoke API et erreur réseau ; vérifier que PR non fiable n'accède à aucune clé.

**Acceptation / condition de passage.** Build Android installable, AAB interne et compilation iOS démontrées (preuves exactes). Provisionnement développeur/signature par le propriétaire si nécessaire ; pas de publication.

**Déploiement, repli et rollback.** Spike isolé et désactivé de distribution publique ; si clé/runner/appareil indisponible, blocker documenté et gate non franchie.

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-006"></a>
### IMP-006 — Spike natif carte, GPS et pack atomique

- **Statut :** candidat partiel, voir [protocole et limites](../../../MOBILE/experiments/imp-005/IMP-006.md).
- **Train / horizon :** 0.0 / P.
- **Dépendances directes :** [IMP-005](01-pilote.md#imp-005), [IMP-002](01-pilote.md#imp-002), [IMP-003](01-pilote.md#imp-003)
- **ECO :** `ECO-A02`, `ECO-A04`.
- **MOB responsables :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **UX concernées (principales) :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **Zones impactées :** MOBILE/experiments ; fixtures/licences autorisées ; aucun endpoint permanent.

**Travail à réaliser.** Comparer SDK natifs/adaptateur Compose, SQLite et lecture pack sur Android ; marqueurs/zones/overlay autorisés, précision, refus/révocation GPS premier plan, carte avion, checksum/corruption/reprise, lecture plan officiel si droit. Démontrer abstraction plateforme et intégration native, stockage sécurisé et lien parc (fixture) ; évaluer iOS par compilation, pas par émulation de preuve terrain.

**Tests et preuves.** Tester mode avion, kill processus, interruption, disque plein, checksum, refus GPS, sortie carte/écran éteint ; compilation iOS adaptateurs ; test lecteur écran et texte agrandi sur Android réel.

**Acceptation / condition de passage.** Choix SDK justifié par mesures et droits, échec explicite si binding/pack/GPS non viable ; aucun GPS permanent.

**Déploiement, repli et rollback.** Conserver le prototype comme evidence, pas d'API prod ni diffusion publique ; changer de candidat seulement via ADR.

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-007"></a>
### IMP-007 — Mesures, ADR finaux, runbooks et gate A

- **Statut :** PR #1425 de clôture ; GO de construction interne conditionnel au merge et à la CI post-merge verte ([DEC-016](12-imp-007-final-evidence-runbook.md)).
- **Train / horizon :** 0.0 / P.
- **Dépendances directes :** [IMP-006](01-pilote.md#imp-006), [IMP-005](01-pilote.md#imp-005), [IMP-002](01-pilote.md#imp-002), [IMP-004](01-pilote.md#imp-004), [IMP-003](01-pilote.md#imp-003)
- **ECO :** `ECO-A00`, `ECO-A01`, `ECO-A02`, `ECO-A03`, `ECO-A04`, `ECO-A05`, `ECO-A06`, `ECO-A07`.
- **MOB responsables :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **UX concernées (principales) :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **Zones impactées :** Docs/evidence, architecture, runbooks ; prototype.

**Travail à réaliser.** Bench release Android milieu de gamme et appareil bas de gamme si disponible, méthode TTID/TTFD, p50/p95 ouverture locale, frame time, mémoire, taille téléchargement, énergie/scénario GPS, réseau et impact VPS estimé/test contrôlé ; fixer seuils et coûts. Clore ADR KMP faisabilité, SDK/DI/HTTP/DB, pack, identité, CI, privacy/SDK, flags, parc et readiness. Préparer matrice de recette et stratégie de rollback, versions SDK/store à revalider. Documenter iOS compilé et gate iPhone ultérieure.

**Tests et preuves.** Evidence commit/build/appareil, résultats bruts et comparaison repos, tests offline/permission, analyse dépendances ; audit licences et signatures ; aucune valeur fictive.

**Acceptation / condition de passage.** Appliquer DEC-016 : GO construction interne après merge #1425 et CI post-merge verte. Les preuves manquantes restent bloquantes pour l'exploitation ou les capacités correspondantes selon le dossier de clôture. Pas de nouvelle capacité réelle non qualifiée ni diffusion publique.

**Déploiement, repli et rollback.** Pas de promotion automatique du spike ; si blocage majeur rouvrir ADR framework, pas de MAUI parallèle.

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

## 0.1 — Socle natif durable

Orientation propriétaire du 5 décembre : cible Android/iOS maintenue, recette physique Android uniquement à ce stade, lancement sans publicité et préparation architecturale de droits optionnels sans SDK de monétisation. Voir [orientation plateformes et monétisation](../../architecture/mobile-monetization-2026-12-05.md).

**Objectif :** Construire un socle reproductible, accessible et compatible avec les évolutions backend.

**Sortie attendue :** Build interne 0.1 navigable et testable, sans promesse de visite terrain ; aucun trafic inutile sur VPS.

| Lot | Sujet | Dépendances directes | MOB |
|---|---|---|---:|
| [IMP-008](#imp-008) | Arborescence KMP et pipeline de build | [IMP-007](01-pilote.md#imp-007) | 1 |
| [IMP-009](#imp-009) | OpenAPI et client Kotlin reproductible | [IMP-008](01-pilote.md#imp-008), [IMP-002](01-pilote.md#imp-002) | 0 |
| [IMP-010](#imp-010) | Thème Compose V6 et composants accessibles | [IMP-008](01-pilote.md#imp-008) | 1 |
| [IMP-011](#imp-011) | Navigation et accueil natifs | [IMP-010](01-pilote.md#imp-010) | 3 |
| [IMP-012](#imp-012) | Capacités, compatibilité et états réseau | [IMP-011](01-pilote.md#imp-011), [IMP-009](01-pilote.md#imp-009) | 2 |
| [IMP-013](#imp-013) | Observabilité privée et budgets de référence | [IMP-012](01-pilote.md#imp-012) | 2 |

<a id="imp-008"></a>
### IMP-008 — Arborescence KMP et pipeline de build

- **Statut :** à faire.
- **Train / horizon :** 0.1 / P.
- **Dépendances directes :** [IMP-007](01-pilote.md#imp-007)
- **ECO :** `ECO-B05`, `ECO-A06`.
- **MOB responsables :** `MOB-OPS-05`.
- **UX concernées (principales) :** `UX-OPS-01`.
- **Zones impactées :** MOBILE/, .github/workflows/mobile* ; pas d'API métier.

**Travail à réaliser.** Créer androidApp, iosApp, shared/commonMain, commonTest, androidMain, iosMain ; frontières domain/application/infrastructure/presentation, injection légère selon ADR, build variant dev/staging/release, configuration sans secret, gradle catalog verrouillé, version mobile et artefacts internes. Réutiliser uniquement résultats du spike validés, pas ses raccourcis.

**Tests et preuves.** Tests architecture/imports (commonMain sans SDK OS), build Android Windows/CI et iOS macOS, tests common, checksum artefacts, release signée dans environnement protégé.

**Acceptation / condition de passage.** APK interne récupérable et installable ; iOS compile sur mêmes contrats ; versions Web et Android/iOS séparées, pas de publication store.

**Déploiement, repli et rollback.** Rollback build via artefact précédent pour testeurs ; clés non dans repo, rotation/runbook ; mobile-only selon ci-policy.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-OPS-05` — Distribution Android et préparation iOS | Pas de publication automatique depuis master Web ; signature et secrets isolés. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-009"></a>
### IMP-009 — OpenAPI et client Kotlin reproductible

- **Statut :** à faire.
- **Train / horizon :** 0.1 / P.
- **Dépendances directes :** [IMP-008](01-pilote.md#imp-008), [IMP-002](01-pilote.md#imp-002)
- **ECO :** `ECO-B01`.
- **MOB responsables :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **UX concernées (principales) :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **Zones impactées :** API/WebAPI OpenAPI + tests contrat ; MOBILE/infrastructure.

**Travail à réaliser.** Exporter spec contrôlée versionnée ; client Kotlin généré (compatibilité KMP vérifiée), adaptateur HTTP pour erreurs ProblemDetails, cancellation, timeout, locales, dates/IDs/enum inconnus ; politique compatibilité et génération reproductible ; diff de contrat et tests consommateurs. Réutiliser routes publiques sans copier entités Mongo ni assemblies .NET.

**Tests et preuves.** Fixtures contractuelles et round-trip JSON, enum inconnu/nullable/Unicode, pagination, erreurs 401/403/429/5xx, test de diff breaking ; vérifier contrats Angular existants inchangés.

**Acceptation / condition de passage.** Client compile sur deux plateformes et appelle endpoint public en staging/contrôle ; génération stable, pas de modification globale de contrôleurs.

**Déploiement, repli et rollback.** API additive uniquement si besoin confirmé ; release Web si API change, retour client précédent compatible.

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-010"></a>
### IMP-010 — Thème Compose V6 et composants accessibles

- **Statut :** à faire.
- **Train / horizon :** 0.1 / P.
- **Dépendances directes :** [IMP-008](01-pilote.md#imp-008)
- **ECO :** `ECO-B05`, `ECO-A07`.
- **MOB responsables :** `MOB-APP-10`.
- **UX concernées (principales) :** `UX-SYS-04`.
- **Zones impactées :** MOBILE/shared presentation, ressources ; sans API.

**Travail à réaliser.** Tokens paper/ink/orange/lime/sky V6 clair/sombre, surfaces 2 dp, sémantiques contraste, cibles tactiles, focus, états, labels ; composants AppScaffold, actions, champs, panneaux, statuts, chips, listes. Huit langues pour ressources P, texte agrandi, insets, TalkBack, système clair/sombre. Pictogramme/wordmark uniquement asset autorisé.

**Tests et preuves.** Tests de tokens et contrastes réels, UI Compose/semantics, 320/360/390/414 dp + paysage/200 % texte et chaînes longues ; pas d'action inaccessible.

**Acceptation / condition de passage.** Composants réutilisables, pas de palette parallèle ; surfaces P navigables au lecteur écran et cible tactile vérifiée.

**Déploiement, repli et rollback.** Désactiver animation non essentielle ; pas de changement design Angular.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-APP-10` — Accessibilité native | Scénarios P/V1 complets sans dépendre de la couleur, du geste complexe ni de la carte seule. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-011"></a>
### IMP-011 — Navigation et accueil natifs

- **Statut :** à faire.
- **Train / horizon :** 0.1 / P.
- **Dépendances directes :** [IMP-010](01-pilote.md#imp-010)
- **ECO :** `ECO-B05`, `ECO-C01`.
- **MOB responsables :** `MOB-APP-01`, `MOB-APP-03`, `MOB-ID-01`.
- **UX concernées (principales) :** `UX-APP-01`, `UX-NAV-01`.
- **Zones impactées :** MOBILE/presentation/application.

**Travail à réaliser.** Cinq destinations Accueil/Explorer/Visite/Passeport/Moi, piles, back/insets, onboarding bref/langue, identité anonyme locale stable, routes et état restauré. Écrans non livrés non actifs : destinations locales utiles, pas de boutons faux. Aucun compte requis ni permission demandée au lancement.

**Tests et preuves.** Tests navigation/reprise, rotation, process death, locale OS non supportée, sans réseau, sans permission et accessibilité ; isolation ID local.

**Acceptation / condition de passage.** Navigation utilisable sur Android, common UI compile iOS ; aucune connexion ni GPS à l'entrée.

**Déploiement, repli et rollback.** Fallback navigation stable ; ne pas créer de compte serveur automatiquement.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-APP-01` — Premier démarrage | Refuser tout onboarding optionnel n'empêche ni recherche ni lecture d'un pack. |
| `MOB-APP-03` — Navigation native | Pas de boucle, perte de saisie ou barre recouvrant les actions ; lecteur d'écran et agrandissement. |
| `MOB-ID-01` — Identité locale anonyme | Refus compte/analytics n'empêche aucune capacité P. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-012"></a>
### IMP-012 — Capacités, compatibilité et états réseau

- **Statut :** à faire.
- **Train / horizon :** 0.1 / P.
- **Dépendances directes :** [IMP-011](01-pilote.md#imp-011), [IMP-009](01-pilote.md#imp-009)
- **ECO :** `ECO-B02`.
- **MOB responsables :** `MOB-APP-05`, `MOB-APP-06`.
- **UX concernées (principales) :** `UX-SYS-01`, `UX-SYS-02`.
- **Zones impactées :** API/Application/WebAPI capacités existantes + MOBILE cache/network.

**Travail à réaliser.** Auditer PublicCapabilities et flags ; étendre rétrocompatiblement pour compatibilité app/pack/schema, maintenance et feature flags. Bootstrap borné uniquement si mesures le justifient, ETag/cache et valeur embarquée sûre. Distinguer réseau, pack, source et sync, laisser journal compatible accessible.

**Tests et preuves.** Tests old client/new server, old server/new client, timeout, 429/Retry-After, API offline, kill switch et config périmée ; intégration Web flags inchangés.

**Acceptation / condition de passage.** API indisponible ne bloque pas lecture locale ; maintenance et incompatibilité explicites ; aucun fan-out initial.

**Déploiement, repli et rollback.** Déployer API additive flag off puis app ; désactiver à distance fonctions incompatibles sans effacer données.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-APP-05` — États réseau | Aucune information locale disponible n'est bloquée par une API indisponible. |
| `MOB-APP-06` — Compatibilité application | Un serveur indisponible ne rend pas illisibles les données locales compatibles. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-013"></a>
### IMP-013 — Observabilité privée et budgets de référence

- **Statut :** à faire.
- **Train / horizon :** 0.1 / P.
- **Dépendances directes :** [IMP-012](01-pilote.md#imp-012)
- **ECO :** `ECO-B06`, `ECO-A07`.
- **MOB responsables :** `MOB-OPS-01`, `MOB-OPS-04`.
- **UX concernées (principales) :** `UX-OPS-01`.
- **Zones impactées :** MOBILE telemetry ; API/ops metrics si extension justifiée.

**Travail à réaliser.** Instrumentation minimale crash/ANR, temps UI et latences p50/p95, app/OS/schema/pack, logs expurgés, métriques backend/CPU/RAM et taux d'échec. Pas d'analytics publicitaire, identifiant exact/coordonnée/token/journal dans logs ; consentement séparé. Ajouter Macrobenchmark/profilage et rapport release, base de tests réutilisable.

**Tests et preuves.** Contrôler payload/logs redacted, opt-out, erreur réseau, rapport de démarrage et mémoire, mesurer overhead et limiter volume ; revue métriques VPS sur scénario contrôlé.

**Acceptation / condition de passage.** Budgets A07 et rapports reproductibles avec matériel ; pas de dépendance payante obligatoire, aucune donnée privée dans télémétrie.

**Déploiement, repli et rollback.** Kill switch collecte, retour diagnostics locaux ; pas de données historiques inventées.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-OPS-01` — Performance appareil | Objectifs initiaux ADR (1,5 s, 60 FPS, 200 ms, 50 Mo) à confirmer ; pas de benchmark fictif. |
| `MOB-OPS-04` — Observabilité privée | Aucun secret, position exacte ou contenu de journal en logs/analytics. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

## 0.2 — Packs offline et contrats de données

**Objectif :** Créer une chaîne de données durable côté serveur, livraison bornée, installation atomique et UX de stockage.

**Sortie attendue :** Gate B : pack qualifié installé sur appareil neuf, mode avion, corruption/échec simulé et ancienne révision restaurée ; tous les critères et CPU mesurés. Version interne 0.2.

| Lot | Sujet | Dépendances directes | MOB |
|---|---|---|---:|
| [IMP-014](#imp-014) | Contrat de manifeste et schéma de pack | [IMP-009](01-pilote.md#imp-009), [IMP-012](01-pilote.md#imp-012), [IMP-002](01-pilote.md#imp-002) | 0 |
| [IMP-015](#imp-015) | Générateur offline préconstruit et stockage objet | [IMP-014](01-pilote.md#imp-014) | 1 |
| [IMP-016](#imp-016) | Readiness et catalogue public des packs | [IMP-015](01-pilote.md#imp-015) | 1 |
| [IMP-017](#imp-017) | Base locale et lecture catalogue offline | [IMP-014](01-pilote.md#imp-014), [IMP-008](01-pilote.md#imp-008) | 1 |
| [IMP-018](#imp-018) | Téléchargements reprenables et vérification | [IMP-016](01-pilote.md#imp-016), [IMP-017](01-pilote.md#imp-017) | 1 |
| [IMP-019](#imp-019) | Installateur atomique et rollback local | [IMP-018](01-pilote.md#imp-018), [IMP-017](01-pilote.md#imp-017) | 1 |
| [IMP-020](#imp-020) | Choix du pack, stockage et fraîcheur | [IMP-019](01-pilote.md#imp-019), [IMP-010](01-pilote.md#imp-010), [IMP-011](01-pilote.md#imp-011) | 3 |
| [IMP-021](#imp-021) | Recette de la chaîne de packs | [IMP-020](01-pilote.md#imp-020), [IMP-015](01-pilote.md#imp-015), [IMP-013](01-pilote.md#imp-013) | 0 |

<a id="imp-014"></a>
### IMP-014 — Contrat de manifeste et schéma de pack

- **Statut :** à faire.
- **Train / horizon :** 0.2 / P.
- **Dépendances directes :** [IMP-009](01-pilote.md#imp-009), [IMP-012](01-pilote.md#imp-012), [IMP-002](01-pilote.md#imp-002)
- **ECO :** `ECO-B03`.
- **MOB responsables :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **UX concernées (principales) :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **Zones impactées :** API/Core/Application + contrats/tests ; MOBILE modèles générés.

**Travail à réaliser.** Définir manifeste contractVersion/schemaVersion/révision/lieu/locale/media tiers/TTL/min-max app, droits, checksums/tailles/chunks, compatibilité, ETag et authenticité selon ADR. Séparer contenu durable/public de journal et cache privé. Définir invalidation, repli et erreurs, contract fixture synthétique versionnée.

**Tests et preuves.** Tests de schéma/compatibilité, hash, signature si ADR, contenu interdit/non visible/locale absente, bornes tailles et zip/path traversal ; diff OpenAPI.

**Acceptation / condition de passage.** Manifestes déterministes et validation commune ; contrat rétrocompatible, aucune donnée privée ni tuile non licenciée.

**Déploiement, repli et rollback.** Contract flag off ; conserver version antérieure lisible et ne pas livrer de pack non qualifié.

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-015"></a>
### IMP-015 — Générateur offline préconstruit et stockage objet

- **Statut :** à faire.
- **Train / horizon :** 0.2 / P.
- **Dépendances directes :** [IMP-014](01-pilote.md#imp-014)
- **ECO :** `ECO-B03`, `ECO-B04`.
- **MOB responsables :** `MOB-OPS-02`.
- **UX concernées (principales) :** `UX-OPS-01`.
- **Zones impactées :** API/Application/Infrastructure, workers, stockage MinIO ; tests et ops.

**Travail à réaliser.** Construire artefact immuable par révision/locale/niveau via job borné et sérialisé, projections catalogue/éléments/zone/coords/médias autorisés, déduplication et checksums ; publication atomique manifeste après chunks ; quotas, nettoyage borné et backpressure, cache/ETag, aucune construction par téléchargement, pas de bulk OSM. Ne pas modifier le catalogue hors circuit.

**Tests et preuves.** Tests déterminisme, jobs concurrents/annulation, interruption avant publication, ressource manquante, droits, contenu caché, quota et charge CPU/RAM/disque sur staging ; pas de perf test massif en prod.

**Acceptation / condition de passage.** Pack prêt préconstruit, poids/temps/CPU mesurés, ancien pack conservé, endpoints bornés ; pas de dépendance facturée non approuvée.

**Déploiement, repli et rollback.** Job/capacité désactivable ; garder révision antérieure, objets orphelins nettoyés bornés ; rollback API compatible.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-OPS-02` — Charge API et stockage | Scénario journée et téléchargement bornés, pas de fan-out massif ni reconstruction par utilisateur. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-016"></a>
### IMP-016 — Readiness et catalogue public des packs

- **Statut :** à faire.
- **Train / horizon :** 0.2 / P.
- **Dépendances directes :** [IMP-015](01-pilote.md#imp-015)
- **ECO :** `ECO-B02`, `ECO-B03`, `ECO-B04`.
- **MOB responsables :** `MOB-OFF-01`.
- **UX concernées (principales) :** `UX-OFF-01`.
- **Zones impactées :** API/Application/WebAPI + MOBILE repository.

**Travail à réaliser.** Exposer catalogue/manifeste uniquement lieux qualifiés et visibles ; matrice par langue, pack, carte, plan, horaires, droits ; identifier parc pilote et version, liens immuables Range/ETag selon stockage ; cacher pack retiré et fournir états inconnus. UI liste disponible réutilise catalogue public et état local.

**Tests et preuves.** Tests droits/visibilité, invalidation et ancienne app, pagination/cache, HEAD/Range si retenu, pas de révélation draft ; cache local et offline.

**Acceptation / condition de passage.** Aucun faux pack ni URL inventée, catalogue cohérent avec source de vérité, charge maîtrisée.

**Déploiement, repli et rollback.** Flag pilot-only ; retirer manifeste/pack via policy et garder journal local ; pas de mutation visibilité publique.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-OFF-01` — Catalogue de packs | Ne pas proposer un pack non qualifié ; distinguer parc en ligne seulement. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-017"></a>
### IMP-017 — Base locale et lecture catalogue offline

- **Statut :** à faire.
- **Train / horizon :** 0.2 / P.
- **Dépendances directes :** [IMP-014](01-pilote.md#imp-014), [IMP-008](01-pilote.md#imp-008)
- **ECO :** `ECO-B03`.
- **MOB responsables :** `MOB-OFF-05`.
- **UX concernées (principales) :** `UX-EXP-04`.
- **Zones impactées :** MOBILE shared/infrastructure SQLite candidate validée ; tests.

**Travail à réaliser.** Créer séparation pack public immuable et DB utilisateur anonyme/privée, repositories lecture locaux et port installateur, requêtes indexées/tri/catégories/langue ; importer pack via format ADR, validation compatibilité et migration. Pas de mélange cache public/privé, pas de SQL dans composables.

**Tests et preuves.** Tests common/Android/iOS compilation, index/latence, corruption/migrations anciennes, locale fallback, lecture mode avion, transaction, données de pack non modifiables.

**Acceptation / condition de passage.** Lecture locale fiche/éléments avec données minimales sans appel réseau ; schéma/version et comportement erreurs documentés.

**Déploiement, repli et rollback.** Conserver ancienne base/pack, migration en copie et recovery ; pas de destruction silencieuse.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-OFF-05` — Lecture locale essentielle | Mode avion après téléchargement : aucun appel nécessaire pour les scénarios P. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-018"></a>
### IMP-018 — Téléchargements reprenables et vérification

- **Statut :** à faire.
- **Train / horizon :** 0.2 / P.
- **Dépendances directes :** [IMP-016](01-pilote.md#imp-016), [IMP-017](01-pilote.md#imp-017)
- **ECO :** `ECO-B03`.
- **MOB responsables :** `MOB-OFF-03`.
- **UX concernées (principales) :** `UX-OFF-03`.
- **Zones impactées :** MOBILE infrastructure/platform + UX-OFF-03.

**Travail à réaliser.** Downloader borné avec taille, stockage, Wi-Fi/choix, ETag et reprise Range validée ; temporaire, progress réel, annulation et retry borné, reprise après kill. Vérifier taille/hash/authenticité et archive avant install ; fichiers non fiables isolés.

**Tests et preuves.** Fixtures 206/200/changement ETag, réseau lent/avion, reprise, timeout, disque plein, checksum, zip slip, pause/annulation et process death.

**Acceptation / condition de passage.** Aucun chunk non vérifié utilisé, progression réelle et transfert reprenable ; pas de téléchargement forcé en cellulaire.

**Déploiement, repli et rollback.** Supprimer temporaires seulement si sûr ; ancien pack actif non touché ; pas de mise à jour automatique.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-OFF-03` — Téléchargement durable | Interrompre/reprendre, corrompre un chunk et remplir le disque sans perdre le pack actif. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-019"></a>
### IMP-019 — Installateur atomique et rollback local

- **Statut :** à faire.
- **Train / horizon :** 0.2 / P.
- **Dépendances directes :** [IMP-018](01-pilote.md#imp-018), [IMP-017](01-pilote.md#imp-017)
- **ECO :** `ECO-B03`.
- **MOB responsables :** `MOB-OFF-04`.
- **UX concernées (principales) :** `UX-OFF-03`.
- **Zones impactées :** MOBILE DB/pack transaction et stockage.

**Travail à réaliser.** Vérifier manifeste et compatibilité, transaction d'import ou copie versionnée, switch atomique pointeur, révision de repli bornée, lock lecture et usage session, nettoyage hors session et recovery après crash. Journal/outbox indépendants.

**Tests et preuves.** Injections panne avant/pendant/après switch, disque plein, crash/kill, migration incompatible, lecture simultanée, ancien pack restauré.

**Acceptation / condition de passage.** Aucune version partielle active, pack précédent lisible après échec ; aucun journal effacé.

**Déploiement, repli et rollback.** Switch inverse vers révision compatible ; conserver sauvegarde bornée ; interdire downgrade DB incompatible.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-OFF-04` — Installation atomique | Après fermeture pendant installation, l'ancienne version reste utilisable ou le pack est clairement absent. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-020"></a>
### IMP-020 — Choix du pack, stockage et fraîcheur

- **Statut :** à faire.
- **Train / horizon :** 0.2 / P.
- **Dépendances directes :** [IMP-019](01-pilote.md#imp-019), [IMP-010](01-pilote.md#imp-010), [IMP-011](01-pilote.md#imp-011)
- **ECO :** `ECO-C02`, `ECO-B03`.
- **MOB responsables :** `MOB-OFF-02`, `MOB-OFF-06`, `MOB-OFF-07`.
- **UX concernées (principales) :** `UX-OFF-02`, `UX-SYS-01`, `UX-OFF-04`.
- **Zones impactées :** MOBILE UX-OFF-01..04 et SYS-01 ; réutiliser manifestes.

**Travail à réaliser.** Choix niveau/langue/taille/droits/espace, progress pause/reprise et date, TTL par donnée, liste installée, suppression confirmée et journal séparé. Si retrait/expiration, afficher âge et restrictions, masquer live périmé, invalider à reconnexion ; ne pas promettre retrait distant instantané offline.

**Tests et preuves.** UI tests choix espace/locale, réseau refusé, pack obsolète/retiré, suppression pendant session, lecteur écran, pas de spinner offline.

**Acceptation / condition de passage.** Le visiteur comprend prêt/partiel/périmé/échec ; aucune action destructive ne supprime journal, données minimales préservées.

**Déploiement, repli et rollback.** Pack désactivable par lieu ; garder lecture durable autorisée et journal selon policy.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-OFF-02` — Choisir un pack | Choix explicite ; pas de téléchargement de toutes les langues/médias. |
| `MOB-OFF-06` — Fraîcheur et invalidation | Un pack ancien ne se présente jamais comme actualisé ; hors ligne, retrait distant non instantané clairement assumé. |
| `MOB-OFF-07` — Gestion du stockage | Suppression pack ne supprime pas le journal, ses références minimales ou une outbox. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-021"></a>
### IMP-021 — Recette de la chaîne de packs

- **Statut :** à faire.
- **Train / horizon :** 0.2 / P.
- **Dépendances directes :** [IMP-020](01-pilote.md#imp-020), [IMP-015](01-pilote.md#imp-015), [IMP-013](01-pilote.md#imp-013)
- **ECO :** `ECO-B01`, `ECO-B02`, `ECO-B03`, `ECO-B04`, `ECO-B05`, `ECO-B06`.
- **MOB responsables :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **UX concernées (principales) :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **Zones impactées :** CI, staging, MOBILE evidence, docs/runbook.

**Travail à réaliser.** Produire et télécharger pack pilote réel autorisé ; mesurer taille par langue/niveau, CPU/RAM/temps/génération et téléchargements, installer appareil neuf, lire offline, simuler corruption/rollback et absence manifeste, vérifier compatibilité app précédente. Mettre à jour readiness et ADR si mesure invalide.

**Tests et preuves.** Scénarios U04/U19, contrat, migration, installation, récupération, appareil release et logs expurgés ; contrôles API/Web verts.

**Acceptation / condition de passage.** GO Gate B owner/tech : pack réellement utilisable et rollback prouvé ; sinon correction ciblée, pas de phase C complète.

**Déploiement, repli et rollback.** Maintenir flag pilote, retirer pack à reconnexion et servir ancien si autorisé ; aucun store.

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

## 0.3 — Exploration et cartographie terrain

**Objectif :** Rendre le parc pilote consultable et navigable en liste/carte sans GPS obligatoire.

**Sortie attendue :** Version interne 0.3 : catalogue pilote, fiche parc/élément, carte offline autorisée, GPS premier plan et plan si droit ; aucune promesse de routage.

| Lot | Sujet | Dépendances directes | MOB |
|---|---|---|---:|
| [IMP-022](#imp-022) | Catalogue pilote et fiches locales | [IMP-021](01-pilote.md#imp-021), [IMP-011](01-pilote.md#imp-011), [IMP-009](01-pilote.md#imp-009) | 4 |
| [IMP-023](#imp-023) | Carte native offline et marqueurs | [IMP-022](01-pilote.md#imp-022), [IMP-019](01-pilote.md#imp-019) | 2 |
| [IMP-024](#imp-024) | GPS premier plan, direction et précision | [IMP-023](01-pilote.md#imp-023) | 2 |
| [IMP-025](#imp-025) | Lecteur natif de plan officiel | [IMP-023](01-pilote.md#imp-023), [IMP-020](01-pilote.md#imp-020) | 1 |
| [IMP-026](#imp-026) | App Links du pilote et repli Web | [IMP-022](01-pilote.md#imp-022), [IMP-004](01-pilote.md#imp-004) | 1 |

<a id="imp-022"></a>
### IMP-022 — Catalogue pilote et fiches locales

- **Statut :** à faire.
- **Train / horizon :** 0.3 / P.
- **Dépendances directes :** [IMP-021](01-pilote.md#imp-021), [IMP-011](01-pilote.md#imp-011), [IMP-009](01-pilote.md#imp-009)
- **ECO :** `ECO-C01`.
- **MOB responsables :** `MOB-EXP-01`, `MOB-EXP-04`, `MOB-EXP-06`, `MOB-APP-04`.
- **UX concernées (principales) :** `UX-EXP-01`, `UX-EXP-04`, `UX-EXP-06`.
- **Zones impactées :** MOBILE catalogue/presentation + API lecture existante.

**Travail à réaliser.** Adapter Parks/detail-summary, map-items et ParkItems selon OpenAPI ; recherche sélection manuelle, liste/catégories, fiches courtes et readiness, ouverture locale depuis pack. Pagination et projection ; afficher type et données inconnues ; aucun faux standalone parent.

**Tests et preuves.** Tests contrat, mode avion avec pack et sans, résultats vides, langues, parc non visible, lecture locale et sémantique.

**Acceptation / condition de passage.** Parc pilote trouvable et fiches utiles en mode avion ; pas de requête par ligne ni de photo externe forcée.

**Déploiement, repli et rollback.** Flag pilote / fallback liste locale et Web si online.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-EXP-01` — Catalogue de découverte | Types et identifiants préservés ; aucune attraction isolée artificiellement rattachée à un parc. |
| `MOB-EXP-04` — Fiche parc | Valeurs inconnues non inventées ; version hors ligne datée, bouton de visite si pack exploitable. |
| `MOB-EXP-06` — Fiche élément terrain | Fiche lisible offline après pack ; masquer ou dater ce qui n'est pas connu. |
| `MOB-APP-04` — Recherche/selection manuelle | L'utilisateur peut ouvrir son parc déjà téléchargé en mode avion. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-023"></a>
### IMP-023 — Carte native offline et marqueurs

- **Statut :** à faire.
- **Train / horizon :** 0.3 / P.
- **Dépendances directes :** [IMP-022](01-pilote.md#imp-022), [IMP-019](01-pilote.md#imp-019)
- **ECO :** `ECO-C03`.
- **MOB responsables :** `MOB-MAP-01`, `MOB-MAP-02`.
- **UX concernées (principales) :** `UX-VIS-02`.
- **Zones impactées :** MOBILE map adapters Android/iOS + packs ressources autorisées.

**Travail à réaliser.** Intégrer SDK validé, style/tuiles offline licenciées, marqueurs types/zone et cluster si justifié, pan/zoom, sélection et fiche rapide, liste alternative accessible. Données géographiques réutilisées ; coordonnées absentes en liste, pas de routes fictives ; attribution visible.

**Tests et preuves.** UI/contrat map markers, avion, zoom/rotation, données incomplètes, carte sombre/claire, mémoire/frame time, lecteur écran via liste ; iOS compile.

**Acceptation / condition de passage.** Carte réellement utilisable offline avec licence/attribution, marqueurs exacts et liste équivalente, budgets respectés.

**Déploiement, repli et rollback.** Flag carte par parc ; repli liste/plan autorisé ; rollback SDK isolé derrière port.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-MAP-01` — Carte native de parc | Fluide sur appareil de référence ; carte accessible offline et liste alternative. |
| `MOB-MAP-02` — Points d'intérêt | Coordonnée inconnue = visible dans liste seulement ; aucune position inventée. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-024"></a>
### IMP-024 — GPS premier plan, direction et précision

- **Statut :** à faire.
- **Train / horizon :** 0.3 / P.
- **Dépendances directes :** [IMP-023](01-pilote.md#imp-023)
- **ECO :** `ECO-C03`.
- **MOB responsables :** `MOB-MAP-03`, `MOB-MAP-04`.
- **UX concernées (principales) :** `UX-VIS-03`, `UX-VIS-04`.
- **Zones impactées :** MOBILE platform adapters/permission, UI.

**Travail à réaliser.** Demande au centrage, position et rayon de précision, choix manuel, centrage volontaire, compas si fiable et distance à vol d'oiseau explicitement nommée. Arrêter updates quand carte invisible, app en fond ou permission révoquée ; position exacte locale uniquement.

**Tests et preuves.** Appareil réel : refus, refus permanent, approximatif, GPS éteint, absence fix, cycle écran/fond ; vérifier consommation et absence d'envoi coordonnée ; tests calcul distance.

**Acceptation / condition de passage.** GPS facultatif et stoppé, carte/liste fonctionnelles, aucune ligne droite présentée comme trajet.

**Déploiement, repli et rollback.** Permission jamais demandée au lancement, feature flag/arrêt adapter ; aucune localisation de fond.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-MAP-03` — Position au premier plan | Refus, précision faible, absence de fix et révocation ne bloquent pas carte ni journal. |
| `MOB-MAP-04` — Direction et distance | Obstacle/lac entre utilisateur et cible ne donne jamais une instruction de traversée. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-025"></a>
### IMP-025 — Lecteur natif de plan officiel

- **Statut :** à faire.
- **Train / horizon :** 0.3 / P.
- **Dépendances directes :** [IMP-023](01-pilote.md#imp-023), [IMP-020](01-pilote.md#imp-020)
- **ECO :** `ECO-C03`.
- **MOB responsables :** `MOB-MAP-05`.
- **UX concernées (principales) :** `UX-VIS-05`.
- **Zones impactées :** MOBILE lecteur PDF/image ; API ParkOfficialMaps existant.

**Travail à réaliser.** Lire plan autorisé et millésime, source, zoom, télécharger uniquement si droit, Range si disponible ; plan séparé de carte géographique ; aucun GPS sur plan non géoréférencé. Liens officiels externes si lecture seule.

**Tests et preuves.** Tests MIME/format/tailles limites, droits absents, millésime, zoom, mode avion et retrait à reconnexion ; accessibilité alternative liste.

**Acceptation / condition de passage.** Plan affiché seulement selon droit, aucune superposition position non validée ; fallback clair.

**Déploiement, repli et rollback.** Masquer téléchargement/lecteur selon droits ; pas de média réel redistribué sans autorisation.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-MAP-05` — Plan officiel du parc | Le plan ne reçoit pas de point GPS sans géoréférencement validé. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-026"></a>
### IMP-026 — App Links du pilote et repli Web

- **Statut :** à faire.
- **Train / horizon :** 0.3 / P.
- **Dépendances directes :** [IMP-022](01-pilote.md#imp-022), [IMP-004](01-pilote.md#imp-004)
- **ECO :** `ECO-C05`.
- **MOB responsables :** `MOB-APP-08`.
- **UX concernées (principales) :** `UX-SYS-03`.
- **Zones impactées :** MOBILE routeur, FRONT ou deploy domain association si nécessaire.

**Travail à réaliser.** Android App Link vers fiche parc publique, association domaine exacte et empreinte certificat, validation ID/type/langue/visibilité et repli Web ; préparer Universal Links sans publication Apple, aucun token/route admin. Tester depuis site et install/non install.

**Tests et preuves.** Tests liens malformés/ID inexistant/privé/offline, cold/warm start, signature et domaine, retour système ; iOS compile.

**Acceptation / condition de passage.** Lien vers parc vérifié sur Android et Web de repli ; aucun accès privé via lien.

**Déploiement, repli et rollback.** Retirer association si nécessaire sans casser URL Web ; changement Web/API respecte version actuelle.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-APP-08` — Liens profonds | Lien invalide, expiré, non visible ou interdit donne un état dédié sans divulgation. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

## 0.4 — Compagnon de visite anonyme

**Objectif :** Livrer la première expérience signature local-first, utilisable sur place.

**Sortie attendue :** Version interne 0.4 : démarrer, ajouter et corriger des événements, pause/fin/réouverture et carnet local sans compte.

| Lot | Sujet | Dépendances directes | MOB |
|---|---|---|---:|
| [IMP-027](#imp-027) | Session locale et démarrage | [IMP-022](01-pilote.md#imp-022), [IMP-017](01-pilote.md#imp-017) | 1 |
| [IMP-028](#imp-028) | Tableau de bord terrain et reprise accueil | [IMP-027](01-pilote.md#imp-027), [IMP-023](01-pilote.md#imp-023), [IMP-011](01-pilote.md#imp-011) | 2 |
| [IMP-029](#imp-029) | Enregistrement rapide des tours | [IMP-028](01-pilote.md#imp-028), [IMP-027](01-pilote.md#imp-027) | 1 |
| [IMP-030](#imp-030) | Expériences non-tour et correction du journal | [IMP-029](01-pilote.md#imp-029) | 2 |
| [IMP-031](#imp-031) | Pause, fin, réouverture et récapitulatif | [IMP-030](01-pilote.md#imp-030) | 3 |
| [IMP-032](#imp-032) | Intégrité et restauration de session | [IMP-031](01-pilote.md#imp-031), [IMP-020](01-pilote.md#imp-020) | 2 |

<a id="imp-027"></a>
### IMP-027 — Session locale et démarrage

- **Statut :** fusionné le 22/12/2026 (PR #1507, candidat 0.2.4/13804 recetté le 21/12/2026) ; reste ouvert : job iOS simulateur en échec (horloge), iOS non validé — voir [registre](07-suivi.md).
- **Train / horizon :** 0.4 / P.
- **Dépendances directes :** [IMP-022](01-pilote.md#imp-022), [IMP-017](01-pilote.md#imp-017)
- **ECO :** `ECO-C04`.
- **MOB responsables :** `MOB-VIS-01`.
- **UX concernées (principales) :** `UX-VIS-01`.
- **Zones impactées :** MOBILE domain/application/SQLite et UI UX-VIS-01.

**Travail à réaliser.** Machine d'état brouillon/active/pause/terminée, stable ID, parc/date locale/fuseau, une session active explicite, persister avant annonce. Contrat local distinct PASS futur ; lien cible par type/ID et état connu ; aucun GPS comme preuve.

**Tests et preuves.** Tests transition et double démarrage, changement jour/fuseau, kill, reprise sans pack/réseau, cible non supportée et migration.

**Acceptation / condition de passage.** Une session locale durable sans compte, pas de double session involontaire ni création automatique.

**Déploiement, repli et rollback.** Fonction locale flag, préserver brouillon et format ; rollback compatible, pas de serveur.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-VIS-01` — Démarrer une visite | Double clic ou reprise après crash ne crée pas deux sessions. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-028"></a>
### IMP-028 — Tableau de bord terrain et reprise accueil

- **Statut :** fusionné le 22/12/2026 (PR #1527, candidat 0.2.4/14091, recette close 8/8 le 22/12/2026 au soir après DEC-021) — voir [registre](07-suivi.md).
- **Train / horizon :** 0.4 / P.
- **Dépendances directes :** [IMP-027](01-pilote.md#imp-027), [IMP-023](01-pilote.md#imp-023), [IMP-011](01-pilote.md#imp-011)
- **ECO :** `ECO-C04`, `ECO-C01`.
- **MOB responsables :** `MOB-VIS-02`, `MOB-APP-02`.
- **UX concernées (principales) :** `UX-VIS-09`, `UX-APP-02`.
- **Zones impactées :** MOBILE UX-VIS-09, APP-02, NAV-01.

**Travail à réaliser.** Vue Carte/Journal (À faire en V1), barre de reprise sur autres destinations, parc actif distinct du parc consulté, état pack/réseau, actions à une main. Accueil priorise reprise sans effacer scroll ni sélection.

**Tests et preuves.** UI back/navigation autre parc, faible hauteur/insets, rotation et process death, session pause, offline, TalkBack ; démarrage local rapide.

**Acceptation / condition de passage.** Reprendre en un geste depuis Accueil, carte et journal accessibles, navigation ne termine pas session.

**Déploiement, repli et rollback.** Repli écran session minimal, conserver état DB ; pas de double barre flottante.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-VIS-02` — Tableau de bord terrain | Les quatre actions principales restent utilisables au soleil et sans réseau. |
| `MOB-APP-02` — Accueil contextuel | Après arrêt forcé, retour à la visite active et état cohérent. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-029"></a>
### IMP-029 — Enregistrement rapide des tours

- **Statut :** fusionné le 22/12/2026 (PR #1532, candidat 0.2.4/14210, recette complète validée) — voir [registre](07-suivi.md).
- **Train / horizon :** 0.4 / P.
- **Dépendances directes :** [IMP-028](01-pilote.md#imp-028), [IMP-027](01-pilote.md#imp-027)
- **ECO :** `ECO-C04`.
- **MOB responsables :** `MOB-VIS-03`.
- **UX concernées (principales) :** `UX-VIS-04`.
- **Zones impactées :** MOBILE domain/application/SQLite + UX-VIS-04.

**Travail à réaliser.** Action sur cible éligible, occurrence ID stable, commit local transaction avant compteur/toast, dédoublonner même événement de geste sans empêcher deux tours intentionnels. Undo lié à ID exact, pas de note globale ni effet classement. Si aucune cible, ouvrir sélection locale.

**Tests et preuves.** Tests double tap/intentions distinctes, insertion échouée, kill après commit, undo exact et reprise, cible inconnue/masquée/standalone non validée.

**Acceptation / condition de passage.** Deux gestes intentionnels = deux tours, retry/événement dupliqué ≠ deux ; aucun succès avant commit.

**Déploiement, repli et rollback.** Conserver journal, désactiver saisie si bug critique et permettre export/recovery ; pas de mutation serveur.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-VIS-03` — Enregistrer un tour | Deux tours successifs distincts ; double événement du même geste dédupliqué. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-030"></a>
### IMP-030 — Expériences non-tour et correction du journal

- **Statut :** fusionné le 23/12/2026 (PR #1537, candidat 0.2.4/14502, recette validée ; risque fuseau DEC-022/R-19 accepté pour le pilote) — voir [registre](07-suivi.md).
- **Train / horizon :** 0.4 / P.
- **Dépendances directes :** [IMP-029](01-pilote.md#imp-029)
- **ECO :** `ECO-C04`.
- **MOB responsables :** `MOB-VIS-04`, `MOB-VIS-05`.
- **UX concernées (principales) :** `UX-VIS-04`, `UX-VIS-11`.
- **Zones impactées :** MOBILE model journal, UI UX-VIS-11.

**Travail à réaliser.** Typologie explicite attraction/tour, spectacle vu, autres faits permis localement, ordre et heure, correction/suppression confirmée. Ne jamais convertir service ou repas en tour ; types hors contrat PASS restent locaux ou feront l'objet d'une extension validée avant sync.

**Tests et preuves.** Tests compteur tours/uniques, heure locale, édition/suppression, service non compté, liste offline/lecteur écran, reprise.

**Acceptation / condition de passage.** Journal cohérent et corrigeable ; aucun gonflement des compteurs ; labels types distincts.

**Déploiement, repli et rollback.** Conserver événements non supportés dans format local ; pas de projection silencieuse vers PASS.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-VIS-04` — Marquer une expérience | Aucune consommation d'un service ne devient un tour d'attraction. |
| `MOB-VIS-05` — Journal de la journée | Après correction et redémarrage, la timeline et le compteur concordent. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-031"></a>
### IMP-031 — Pause, fin, réouverture et récapitulatif

- **Statut :** fusionné le 27/12/2026 (PR #1583, candidat 0.2.4/15135, recette validée par captures) — voir [registre](07-suivi.md).
- **Train / horizon :** 0.4 / P.
- **Dépendances directes :** [IMP-030](01-pilote.md#imp-030)
- **ECO :** `ECO-C04`.
- **MOB responsables :** `MOB-VIS-06`, `MOB-VIS-07`, `MOB-PASS-01`.
- **UX concernées (principales) :** `UX-VIS-12`, `UX-VIS-13`, `UX-PASS-01`.
- **Zones impactées :** MOBILE application/DB/presentation.

**Travail à réaliser.** Transition explicite et confirmation fin, récapitulatif (tours, distincts, durée si connue, timeline), carnet anonyme listé/filtré, détails/reprise ; absence de durée non inventée ; avertir perte appareil/désinstallation.

**Tests et preuves.** Tests pause, fin, réouverture, changement date et back, suppression/correction, reprise process, mode avion, carnet vide.

**Acceptation / condition de passage.** Fin uniquement explicite, carnet consultable et exact, réouverture ne crée pas une nouvelle visite.

**Déploiement, repli et rollback.** Migration additive, rollback vers lecteur compatible ; aucun partage/notation automatique.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-VIS-06` — Fin, pause et reprise | Aucune fin automatique due à sortie GPS, batterie faible ou changement de date. |
| `MOB-VIS-07` — Récapitulatif local | Ne pas confondre durée de présence, durée d'activité et temps d'attente. |
| `MOB-PASS-01` — Carnet anonyme local | Historique consultable sans compte, avertissement désinstallation/perte d'appareil. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-032"></a>
### IMP-032 — Intégrité et restauration de session

- **Statut :** fusionné le 27/12/2026 (PR #1585, candidat 0.2.4/15215, recette post-reboot validée) — voir [registre](07-suivi.md).
- **Train / horizon :** 0.4 / P.
- **Dépendances directes :** [IMP-031](01-pilote.md#imp-031), [IMP-020](01-pilote.md#imp-020)
- **ECO :** `ECO-C04`, `ECO-B06`.
- **MOB responsables :** `MOB-VIS-08`, `MOB-OPS-03`.
- **UX concernées (principales) :** `UX-SYS-05`, `UX-OPS-01`.
- **Zones impactées :** MOBILE tests migration/intégration, recovery, UI.

**Travail à réaliser.** Durcir SQLite/transactions et reprise après fermeture, appareil redémarré, pack supprimé, espace faible, corruption, migrations et identifiants ; sauvegarde/recovery selon ADR et séparation journal/pack. Ajouter scénarios critiques P automatisés et instrumentation.

**Tests et preuves.** Fault injection, reboot/process death sur appareil, disque plein, suppression pack en visite, restauration locale et ancienne révision, test U01–U04.

**Acceptation / condition de passage.** Aucune action confirmée perdue ni doublon dans scénarios critiques ; état récupérable expliqué.

**Déploiement, repli et rollback.** Bloquer mutation si intégrité douteuse, préserver données originales et fournir chemin recovery ; jamais reset destructif automatique.

| Exigence à solder | Critère fonctionnel de référence (source MOB) |
|---|---|
| `MOB-VIS-08` — Restauration et protection | Pas de perte d'action confirmée ; données d'échec récupérables. |
| `MOB-OPS-03` — Tests offline et erreurs | Scénarios P reproductibles sur appareils réels. |

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

## 0.5 — Bêta pilote terrain

**Objectif :** Valider valeur réelle et robustesse avant identité et synchronisation.

**Sortie attendue :** Gate C/P : une bêta terrain anonyme utile, droits et budgets validés, U01–U04/U09/U18/U20 applicables réussis, retour owner. Si simple consultation Web ou perte de données, NO-GO.

| Lot | Sujet | Dépendances directes | MOB |
|---|---|---|---:|
| [IMP-033](#imp-033) | Recette P accessibilité, langues et terrain | [IMP-032](01-pilote.md#imp-032), [IMP-025](01-pilote.md#imp-025), [IMP-024](01-pilote.md#imp-024), [IMP-026](01-pilote.md#imp-026) | 0 |
| [IMP-034](#imp-034) | Bêta fermée anonyme et rapport de gate P | [IMP-033](01-pilote.md#imp-033), [IMP-021](01-pilote.md#imp-021), [IMP-013](01-pilote.md#imp-013) | 0 |

<a id="imp-033"></a>
### IMP-033 — Recette P accessibilité, langues et terrain

- **Statut :** fusionné le 27/12/2026 (PR #1587, candidat 0.2.4/15226 ; recette considérée OK par décision propriétaire du 27/12/2026, grille physique non intégralement exécutée) — voir [registre](07-suivi.md).
- **Train / horizon :** 0.5 / P.
- **Dépendances directes :** [IMP-032](01-pilote.md#imp-032), [IMP-025](01-pilote.md#imp-025), [IMP-024](01-pilote.md#imp-024), [IMP-026](01-pilote.md#imp-026)
- **ECO :** `ECO-C06`, `ECO-A07`.
- **MOB responsables :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **UX concernées (principales) :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **Zones impactées :** MOBILE tests/UX, fixtures autorisées, docs.

**Travail à réaliser.** Valider toutes surfaces P, huit langues pour chaînes présentes, taille texte/contraste, TalkBack et liste, permissions/contextes, soleil/une main, dates et inconnu. U09 pilote : restrictions connues et alternative liste, sans promettre filtres avancés V1. Corriger défauts ciblés.

**Tests et preuves.** Matrice tailles, paysages, 100/130/150/200 %, FR/DE/NL/PL/PT et autres, tests réels GPS/avion/absence pack, temps première action utile.

**Acceptation / condition de passage.** Aucun blocker accessibilité ni tâche essentielle perdue ; preuve réelle distincte du prototype HTML.

**Déploiement, repli et rollback.** Corriger ou désactiver capacité non qualifiée, garder accès liste/journal.

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.

<a id="imp-034"></a>
### IMP-034 — Bêta fermée anonyme et rapport de gate P

- **Statut :** en cours de clôture (27/12/2026) : [rapport de Gate P](15-imp-034-rapport-gate-p.md) rédigé et [procédure de bêta fermée](16-imp-034-beta-fermee-anonyme.md) préparée (non ouverte, et non ouvrable avant la 1.0.0) ; décisions propriétaire D-034-1 à D-034-3 tranchées le 27/12/2026 ; **gate C/P franchie — GO propriétaire du 27/12/2026**, restes R-P1 à R-P12 ouverts comme dettes des trains suivants — voir [registre](07-suivi.md).
- **Train / horizon :** 0.5 / P.
- **Dépendances directes :** [IMP-033](01-pilote.md#imp-033), [IMP-021](01-pilote.md#imp-021), [IMP-013](01-pilote.md#imp-013)
- **ECO :** `ECO-C01`, `ECO-C02`, `ECO-C03`, `ECO-C04`, `ECO-C05`, `ECO-C06`, `ECO-B06`.
- **MOB responsables :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **UX concernées (principales) :** Préparation / recette transverse (pas de nouvelle exigence affectée)..
- **Zones impactées :** MOBILE release interne ; evidence, ops.

**Travail à réaliser.** Distribuer APK/AAB interne/fermée selon compte et procédure approuvés, groupe de testeurs réel ; journée pilote en réseau faible et avion, démarrage, carte, services, +1, journal, fermeture forcée et reprise, mesure batterie/CPU/VPS, satisfaction et utilité vs Web. Documenter incidents, tickets retenus et décision GO/NO-GO.

**Tests et preuves.** Scénarios U01–U04/U09/U18/U20, vidéo/captures app et données agrégées opt-in, budgets gate A, régression Web/API si touchés.

**Acceptation / condition de passage.** Gate C validée explicitement, version 0.5 interne stable ; pas de compte/push/live/routage ni publication publique.

**Déploiement, repli et rollback.** Arrêt distribution, flag par parc et retour artefact précédent compatible ; conserver journaux.

**Clôture :** renseigner SHA, PR réelle, CI/revue, tests et preuve, décision/flags, migration/rollback et statut des exigences dans le registre d'avancement. Ne solder une exigence qu'après preuve de son critère complet.
