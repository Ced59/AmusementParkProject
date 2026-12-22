# IMP-004 — Politique CI et versionnement indépendant Web/mobile

Date : 2026-12-04. Proposition d'implémentation, à valider sur la PR et sur des exécutions réelles. Aucun GO gate A.

## Versions et distribution

- Web/API : source inchangée `FRONT/AmusementPark/release-version.json`, tags Web existants, Docker/GHCR et VPS.
- Mobile : `MOBILE/release-version.json`, version marketing indépendante, initiale 0.0.0 (non distribuée), Android versionCode et iOS build number initialisés à 1. Les compteurs ne décroissent jamais, une version marketing nouvelle exige au moins un compteur augmenté. Au moment d'une distribution, incrémenter chaque plateforme effectivement distribuée ; la future CI de distribution vérifiera l'unicité et la cohérence avec les stores.
- Tags réservés `mobile/android/v<version>-<versionCode>` et `mobile/ios/v<version>-<buildNumber>`. Aucun tag mobile automatique à la fusion, aucune publication Play/App Store. Aucune signature ni clé dans ce lot.
- Cette PR de transition modifie le workflow et applique encore le bump Web 6.0.50 sur la base 6.0.49. Les PR mobile-only suivantes ne touchent plus à la version Web.

## Matrice

| Changements | Tests Web/API | Images GHCR / VPS (push autorisé) | Contrôle mobile |
| --- | --- | --- | --- |
| MOBILE/ seul, documentation mobile Markdown dédiée | Non | Non | Oui |
| MOBILE/ + documentation partagée | Oui | Non | Oui |
| Documentation Markdown, README, AGENTS, JSON backlog mondial | Oui (gates documentaires conservées) | Non | Non |
| API, FRONT, deploy, workflow, chemin partagé/inconnu | Oui | Oui | Non sauf MOBILE/ |
| Mixte Web/mobile | Oui | Oui | Oui |
| workflow_dispatch | Oui | Comportement existant, déploiement si explicitement demandé | Non |

Le workflow reste déclenché sur chaque PR/push master/main, sans paths-ignore. Diff Git complet et borné, sans détection de renommage pour examiner les deux chemins. Les erreurs de classification échouent plutôt que d'ignorer les tests ; un bump Web accidentel avec uniquement MOBILE/ et des docs est rejeté. Le job Required CI agrège les résultats attendus, y compris les skips légitimes. Les noms des anciens jobs restent identiques. La configuration réelle des checks requis du dépôt doit être vérifiée ; ne pas retirer les protections existantes.

## Déploiement et repli

Les inputs deploy, application_rollback_checkpoint et shared_infrastructure_maintenance, environnement production et sérialisation des déploiements sont conservés. Une fusion mobile/docs-only survenant pendant un déploiement Web ne rend pas les images Web obsolètes : contrôle d'ascendance et diff depuis le commit à déployer ; un changement Web ou une branche non descendante conserve le skip de fraîcheur. Le dispatch manuel conserve la vérification d'égalité exacte du HEAD. Si le classificateur échoue, pas de déploiement.

Rollback de la politique CI : revenir par PR aux versions précédentes de production.yml et AGENTS.md, conserver la traçabilité mobile et ne pas réutiliser de numéros distribués. Ne pas restaurer une version Web déjà taguée. Procédure de rollback applicatif inchangée.

## Jobs natifs proposés pour IMP-005

| Job | Runner | Périmètre |
| --- | --- | --- |
| Android build/tests | Ubuntu | Gradle wrapper, tests common, compilation Android, artefacts non signés ou debug |
| iOS compile/tests | macOS | Compilation common/iOS et simulateur, sans signature ; opt-in après confirmation de quota/coût |
| Distribution Android / iOS | Environnement protégé, dispatch explicite | Build signé, numéros monotones, tags et publication seulement sur autorisation |

Le job Mobile version and policy actuel tourne sous Linux et ne lance aucun SDK. IMP-005 ajoutera les jobs natifs à l'agrégat Required CI, avec chemins et versions réels du spike. Les PR non fiables ne doivent recevoir aucune clé ou secret de distribution ; pas de pull_request_target pour exécuter leur code. Les quotas GitHub Actions, stockage d'artefacts et disponibilité macOS ne sont pas accessibles via les outils utilisés : aucun runner payant ni achat activé, vérifier le budget avant activation. Ne pas prétendre avoir compilé Android/iOS.

## Preuves et suivi

Tests Node du classificateur, des numéros de version, cas de renommage/suppression dans un dépôt Git temporaire. CI Web complète attendue pour cette PR de transition. Vérification du check agrégé, de la revue Codex, du déploiement de transition et d'une PR mobile-only de preuve après merge (ou sur IMP-005) encore nécessaire. Aucune exécution de rollback réel ni modification VPS volontaire pour le test.

## Mise en œuvre IMP-005 (2026-12-05)

PR #1417 fusionnée `1760d2f` (CI 47296398966 et revue Codex sans finding). Les deux jobs natifs s'ajoutent à Required CI et sont requis pour tout changement MOBILE/. Le dépôt est public et les runners standard GitHub hébergés sont gratuits selon https://docs.github.com/en/actions/concepts/billing-and-usage ; runners Linux et macOS standard, jamais larger/self-hosted payants, garde sur visibilité publique, timeout et artefacts Android à rétention 3 jours. Si le dépôt devient privé, les jobs natifs sont bloqués et l'agrégat échoue au lieu d'autoriser une validation fictive. Aucune clé de signature de distribution, publication ou compte store. Les quotas de stockage réels ne sont pas inspectables ici.

La PR IMP-005 modifie le workflow partagé, classé Web par IMP-004 ; bump Web technique 6.0.51 sans code métier Web/API, plus version mobile indépendante 0.0.1. Les changements ultérieurs purement MOBILE/ (et docs mobile) ne lancent que les checks de classification/version et les builds natifs, pas Docker/VPS. Preuve réelle mobile-only encore à faire. La CI native ne remplace ni recette physique ni signature protégée ni scan complet des dépendances.


## Addendum Android-first — optimisation du pipeline avant IMP-008 (7 décembre 2026)

Décision du propriétaire : Android est le chemin critique de la recette, iOS reste une cible développée simultanément. Le classificateur ne dispense iOS que si toutes les modifications mobiles sont exclusivement dans androidApp ou les source sets Android du shared (y compris les deux chemins historiques/durables) et qu'il n'y a pas de changement Web. Common, iOS, versions, Gradle partagé et chemins inconnus déclenchent encore iOS ; le job Required CI vérifie son succès ou son skip légitime. Les builds natifs restent sur runners publics standard, sans achat. Gradle et toolchain Kotlin Native mis en cache dans les builds non privilégiés ; archive MapLibre historique mise en cache avec SHA-256 systématiquement contrôlé ; préboot du simulateur en parallèle du build, puis test de lancement inchangé. Gains à mesurer sur les runs réels ; premier cache froid peut ne pas accélérer. Les caches ne contiennent ni clé Dev ni secret.

Le circuit Dev anticipé contrôle les jobs Android et revue exacte avant construction sans secrets, réserve et revalide depuis master ; voir `MOBILE/distribution/README.md`. Aucune dérogation au merge sur CI complète des contrôles applicables. Aucune publication Apple ni coût. Transition exceptionnelle du fichier partagé production.yml, bornée à deux blobs Git exacts `8c148c71eb63dc5638714f89526b4e6585072182` → `7216c9d0d65ae22437bd1370defa3cc80ce3aa4e`, avec Web CI maintenue via fichiers du classificateur, **sans déploiement Web/VPS ni changement de version Web** ; tout autre changement du workflow partagé reste Web, tout fichier Web concomitant conserve son traitement Web. Contrat durable : root MOBILE/, shared:testDebugUnitTest, flavors dev/staging/production avec buildTypes debug/release, build Dev unsigned et AAB, smoke iOS `build/ios/APF.app/APF` avec bundle `fun.amusementparks.dev`. IMP-008 doit fournir ce contrat. Les anciennes preuves du spike sont conservées.

## 7 décembre 2026 — séparation de la qualification iOS

Décision du propriétaire : conserver les mêmes tests natifs iOS, les déclencher indépendamment sur PR/push selon le classificateur et autoriser une relance manuelle. Le résultat du workflow iOS reste visible (succès, échec, annulation, attente) et n'entre plus dans Required CI ni dans la distribution Android Dev. Le nouveau job Linux `iOS qualification routing` vérifie le routage, jamais la réussite iOS. Le signataire master exige ce job et les gardes Android existantes et rejette un run combiné ancien. Transition exacte `87b91f467b63bde28dda1595e9d673f031a8060a` → `e3dd03d25fe294fffafff2a2653b7610158e1586` de production.yml : Web CI conservée via le classificateur, aucun déploiement VPS ni bump Web pour ce bootstrap. Les changements Web concomitants restent Web. Aucun secret, runner payant, store ni recette physique iOS revendiquée.

## Addendum 22 décembre 2026 — politique de versioning unifiée

Le niveau d'incrément de la version marketing mobile (MINOR par train fonctionnel ou
jalon produit, PATCH par correctif dans le train courant, `1.0.0` réservé à la première
publication publique) est désormais défini par la politique de versioning site et
mobile : [release-versioning-policy-2026-12-22.md](release-versioning-policy-2026-12-22.md).
Le présent document reste la référence pour la mécanique CI, le classificateur de
périmètre et les compteurs (`androidVersionCode`, `iosBuildNumber`, ledger Dev),
qui sont inchangés. Application : le train pilote terrain en cours est le train
0.3.0, la refonte graphique mobile ouvrira 0.4.0 si elle précède la publication.
