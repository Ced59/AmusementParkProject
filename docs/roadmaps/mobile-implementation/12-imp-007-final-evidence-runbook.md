# IMP-007 — Collecte des preuves de qualification restantes

Ce lot ne modifie aucun comportement du candidat APF Dev 0.0.3, aucun secret, aucune version commerciale, aucun déploiement. Gate A fermée tant que les résultats et décisions ne sont pas établis. La PR #1423 est mergée sur `aa860fc96498f374e1087d2835c3404673bf5266` ; candidat physique 10043, 10056 est le même code applicatif reconstruit après correction documentaire. Le [dossier initial](10-imp-007-qualification-gate-a.md) reste la preuve de référence.

## Exécution sans intervention propriétaire sur mobile

Le workflow dédié `.github/workflows/mobile-qualification.yml` utilise uniquement des runners standards d'un dépôt public, permissions contents:read, sans credentials persistés, sans secret de signature, sans compte store, sans modification de données. Le classificateur reconnaît précisément ce workflow comme mobile-only ; aucun contournement du Required CI. Sur ouverture de cette PR, il lance les preuves suivantes :

- Android : 170 GAV effectivement résolus pour le candidat physique, liste issue du rapport CI 47687678618, SHA-256 du rapport b3f64c708dafa52ca24035823995c916b7a7eea8f120c5b907425297f8d93cee et digest de la liste canonique be9bcac9d8759779a261de9938c3b278c5ad73cf11d67ba0d5ac2170ccb41f3b. OSV Maven par version exacte, par lots de 50, statut inconnu en cas d'erreur ou de pagination non traitée. Métadonnées de licence POM exactes (Maven Central/Google, héritage borné, chaîne de sources et hashes). Ce n'est pas un audit de conformité des textes de notices ni du code natif. Toute absence de résultat reste inconnue, tout finding exige analyse et remédiation. Les tests de l'outil sont exécutés avant le scan.
- iOS : résolution des deux configurations Kotlin/Native (appareil et simulateur ARM64) sur le SHA historique exact, sans publication Apple, puis même collecte. Ce n'est pas une nouvelle recette iPhone ni une preuve exhaustive des composants C/C++ embarqués dans le XCFramework.
- Parcs : exécution unique à l'ouverture du collecteur existant IMP-002 en lecture publique, deux parcs seulement, séquentielle, bornée (60 requêtes maximum, 1,2 s minimum entre départs, arrêt sur 429/5xx, sans médias ni raw). Aucun appel administrateur/PARK_DATA_EDITOR, aucune mutation. Les relances de code ne répètent pas automatiquement les lectures de production. Une collecte ultérieure nécessite une décision explicite et le dispatch propriétaire. Le résultat public n'est pas une preuve de droit ni de position fonctionnelle.

Artefacts JSON et rapports de graphe conservés 30 jours. L'échec d'un job de collecte ne constitue pas un échec du build applicatif ; il signifie que cette preuve est manquante ou comporte des résultats à traiter. Les conclusions doivent être consignées avec le run exact, les inconnues, les findings, leur portée et leurs remédiations. Aucun GO sur simple workflow vert.

## Source cartographique : proposition qualifiée sur le principe

[Geofabrik Nord-Pas-de-Calais](https://download.geofabrik.de/europe/france/nord-pas-de-calais/) et [Belgique](https://download.geofabrik.de/europe/belgium.html) offrent des extraits PBF régionaux publics. Le [service](https://download.geofabrik.de/) est gratuit ; l'[ODbL et les conditions d'attribution](https://osmfoundation.org/wiki/Licence/Attribution_Guidelines) restent applicables. Les extraits publics excluent identifiants contributeurs et changesets. Les politiques des [tuiles raster](https://operations.osmfoundation.org/policies/tiles/) et [vectorielles](https://operations.osmfoundation.org/policies/vector/) interdisent de constituer un cache offline par téléchargement massif des services publics.

Choix proposé : extraction bornée depuis un PBF source autorisé, hors VPS, datée et hashée ; séparer géométrie OSM sous ODbL et catalogue APF dont la provenance est vérifiée ; style APF original sans sprite/police tiers non qualifiés ; attribution visible © OpenStreetMap contributors et informations de licence accessibles hors connexion ; distribuer le dérivé OSM sous ODbL et permettre l'accès à la base correspondante selon les obligations applicables. Pas de reproduction de plan officiel, photo ou logo non autorisé. Aucun extrait volumineux téléchargé ici ; aucun coût engagé. Une source disponible ne prouve pas sa couverture effective des parcs ; vérifier l'emprise et les données, puis approuver les règles de redistribution avant le pack réel. La sélection Le Fleury et Bellewaerde reste inchangée.

## Critères restants et décisions

Les preuves de sécurité native, licences exactes et notices, vérification des droits/provenance des POI, couverture fonctionnelle, budgets physiques (TTID/TTFD, énergie 4h, trafic, mémoire 20 cycles, permissions), taille optimisée et baseline VPS restent ouvertes jusqu'à mesure ou arbitrage documenté conforme à la charte. Ne pas déplacer ni lever un invariant de sécurité, droits, intégrité ou privacy par commodité. Pour les mesures matérielles impossibles sans matériel ou recette, préparer une session globale unique plutôt que des demandes répétées. Ne pas engager IMP-008 durable avant décision explicite Gate A par propriétaire et technique.

La règle durable DEC-015 de diagnostics production désactivés par défaut est maintenue. Un écran de licences tiers en production et Dev, offline et distinct des diagnostics, est proposé dans la qualification des dépendances ; il ne rend pas automatiquement conformes les binaires.

## 5. Résultats réels du premier workflow (6 décembre 2026)

Source : [run 47701458680](https://github.com/Ced59/AmusementParkProject/actions/runs/47701458680), HEAD `3318c49f222aec5a9761c0c9b9f9218d474c9ca1`. Trois jobs terminés success ; les rapports ont été téléchargés et lus. Les résultats restent attachés à ce SHA et au candidat historique, même si le workflow est complété.

| Configuration | GAV | OSV match | OSV inconnus | Licences POM déclarées | Source |
|---|---:|---:|---:|---:|---|
| Android release | 170 | 0 | 0 | 170 | [JSON](https://github.com/Ced59/AmusementParkProject/actions/runs/47701458680/artifacts/16009138954), SHA-256 `514e21eddae105e2d56c24c8e29de1c82ecd9b394d942fe1d6aa6bc64fb541f6` |
| iOS appareil ARM64 | 114 | 0 | 0 | 114 | [JSON et graphe](https://github.com/Ced59/AmusementParkProject/actions/runs/47701458680/artifacts/16008139764), SHA-256 JSON `6b09a6176c69aa16d553aa0548ded8e65e6566ca7ed9ba27631e6f09eb4966d0` |
| iOS simulateur ARM64 | 114 | 0 | 0 | 114 | même artefact, SHA-256 JSON `541b0e9f71b1a6ed0b9bc1ce8dad201c07808bd44e4741960325e22f16b9a49d` |

Android : 167 déclarations Apache 2.0, deux BSD-2-Clause (MapLibre OpenGL et gestures), une MIT (SLF4J). Deux déclarations héritées de POM parent. iOS : 114 Apache 2.0 par configuration. Comptage par coordonnée, pas par composant embarqué unique. Pas de preuve qu'OSV couvre chaque composant, ni de conformité des notices du binaire. Les avis OSV sont datés et à recontrôler à chaque changement de graphe. Ce résultat lève le manque de scan GAV exact ; pas le contrôle natif ni les licences de données.

### Parc et données actuelles

[Rapport JSON](https://github.com/Ced59/AmusementParkProject/actions/runs/47701458680/artifacts/16009417647), SHA-256 `44deaef132671132a0c5266f7886a9e6378f10d3ccedff4d503d2970a8ebbba6`. 17 GET publics anonymes entre 21:03:41 et 21:04:00 UTC ; 16 HTTP 200, 1 HTTP 404 (Bellewaerde pricing), aucune mutation ni retry. Collecte complète au sens liste/carte/zones, pas droits ni readiness globale.

| Critère | Le Fleury | Bellewaerde |
|---|---|---|
| Items publics actuels | 38 | 76 |
| Attractions | 25 | 36 |
| Marqueurs principaux valides numériquement | 26/38 (68,4 %) | 35/76 (46,1 %) |
| Marqueurs des attractions | 19/25 (76 %) | 26/36 (72,2 %) |
| Écarts carte/liste | 0 | 0 |
| Zones endpoint | 3 (résumé annonce 0, écart à traiter) | 7 |
| Items affectés à une zone | 0 | 73 |
| Conditions d'accès avec source et date | 44/44 | 0/133 |
| Descriptions présentes par locale | 38/38 dans les 8 locales | 76/76 dans les 8 locales |
| Projection texte fr JSON/gzip | 98823/15028 octets | 249504/44549 octets |
| Pratique | Tarifs 11 offres ; horaires retournés 0, dernière date 01/11/2026 | Horaires 29 jours, tarifs 404 |
| Services essentiels | WC, premiers secours, casiers localisés | Deux parkings, WC/premiers secours non recensés dans cette projection |
| Points fonctionnels | indisponibles | indisponibles |

Les points numériques ne garantissent pas la précision ni l'accessibilité. Pas de données AttractionLocations dans la projection actuelle. Aucun changement de catalogue ici ; utiliser le circuit PARK_DATA_EDITOR pour toute qualification/enrichissement autorisé. Le Fleury prioritaire ; Bellewaerde reste second et doit être complété. La taille texte n'est pas celle du pack réel, ni un budget réseau mesuré. Aucune licence ne découle d'une réponse publique HTTP. Exclure les plans officiels et médias non qualifiés ; fournir une liste alternative.

### Derniers contrôles automatisés ajoutés

Les tags amont MapLibre Android 13.0.2 et iOS 6.31.0 pointent sur `6849681f74d681585629a2438af2a1ed4e12f804` et `01791ad02c1bfe3b22c42a97619b972aba962f82`. Les gitlinks de leurs arbres complets non tronqués et URLs .gitmodules sont archivés dans `MOBILE/qualification/maplibre-source-pins.json` : 79 lignes sources, 46 commits distincts, y compris outils et composants non nécessairement liés au binaire. Un job interroge OSV par SHA Git exact ; absence de match n'est ni preuve d'indexation ni inventaire des binaires. Déterminer le sous-ensemble réellement embarqué et vérifier notices des binaires avant distribution publique.

Le job bundle-size utilise le bundle historique CI exact (SHA-256 vérifié), bundletool 1.18.3 et checksum officiel GitHub a099cfa1543f55593bc2ed16a70a7c67fe54b1747bb7301f37fdfd6d91028e29. Permissions actions:read uniquement pour récupérer cet artefact, clé jetable locale de test, aucune clé Dev/store, aucun APK publié. Il fournit la taille estimée compressée min/max et deux specs Android théoriques, ainsi que le manifeste fusionné réel. Le rapport est une estimation de téléchargement, pas une mesure Play ou installation. L'artefact source expire : ne pas masquer l'échec si absent, reconstruire une nouvelle preuve explicitement identifiée si nécessaire. Les preuves sont à examiner après exécution.

### Décision Gate A à préparer

Le cadrage initial impose aussi les mesures physiques TTID/TTFD, énergie 4h, trafic, mémoire en boucle et permissions, ainsi que droits/qualification des données. Elles ne peuvent pas être déduites des résultats Maven ou de CI. Pour ne pas transformer une validation de faisabilité en blocage artificiel du développement interne, proposition à soumettre au propriétaire : distinguer une autorisation de construction du socle interne 0.1 (fixtures autorisées, capacités non qualifiées OFF, pas de pack réel ni publication), et les gates opérationnelles B/P/Apple avant l'utilisation réelle des données, parcours, budgets terrain et distribution publique. Ce serait un **changement explicite du périmètre Gate A**, pas une preuve rétroactive ni une dérogation aux invariants droits/privacy/intégrité/sécurité. Aucun GO donné par ce document.

## 6. Dernière collecte : verdict et critères de sortie (6 décembre 2026)

[Run 47702171377](https://github.com/Ced59/AmusementParkProject/actions/runs/47702171377), HEAD `b99f00fe1da6c1ded6cb03eda6fc7a20f8bb5112`. CI Production/CD [47702171368](https://github.com/Ced59/AmusementParkProject/actions/runs/47702171368) success, revue Codex sans finding sur ce HEAD. Workflow de qualification failure : Android Maven, iOS et taille du bundle success, contrôle OSV natif failure, nouvelle collecte publique skipped conformément à la limitation volontaire. Résultats des artefacts consignés dans le [compte rendu de PR](https://github.com/Ced59/AmusementParkProject/pull/1425#issuecomment-7465060460) ; aucune nouvelle lecture de production.

- Android 170/170 et iOS 114/114 par configuration : aucun match OSV Maven ; licences POM déclarées. Ne vaut pas certification de sécurité ou conformité des binaires.
- [Bundletool 1.18.3](https://github.com/Ced59/AmusementParkProject/actions/runs/47702171377/artifacts/16009582348), AAB historique : estimations 13 374 288–14 230 175 octets ; arm64/fr 13 945 369, arm32/fr 13 380 215. BUD-04 estimation initiale satisfaite pour le spike seulement. Manifest fusionné : aucune permission BACKGROUND_LOCATION, allowBackup=false, usesCleartextTraffic=false ; preuve dynamique toujours manquante.
- [Rapport natif](https://github.com/Ced59/AmusementParkProject/actions/runs/47702171377/artifacts/16010050379) : SHA-256 JSON `7ded80e58643f850abbf50823649d025ac734980bff995d98d2cab15b2d5a185`, 79 lignes sources, 46 commits distincts, 6 commits avec avis, aucune erreur de collecte. Composants signalés : cpp-httplib, FreeType, glslang, ZipArchive, HarfBuzz, vcpkg Windows. Une correspondance sur gitlink ne prouve pas l'embarquement ou l'exploitabilité. FreeType/HarfBuzz sont des dépendances core avec option de shaping activée par défaut ; glslang conditionné par Vulkan. Ne pas présumer leur absence ni corriger par simple suppression de l'échec du job.
- [Observabilité prod préexistante](https://github.com/Ced59/AmusementParkProject/actions/runs/47688081333/artifacts/16004011663) : deux réponses 200 API health (p95 92,04 ms) et capabilities (p95 95,65 ms). Signal de disponibilité, pas capacité CPU/RAM/disque ni budget de charge.

### Sortie de la qualification sans affaiblissement des garde-fous

1. Pour chaque avis natif, relever l'identifiant OSV, le commit concerné, les cibles/ABI, les options de compilation effectives et la présence du composant dans le binaire livré. Conserver le verdict inconnu tant que la preuve manque. Qualifier un correctif amont, un binaire corrigé reproductible ou une non-applicabilité démontrée ; rescanner le candidat exact après changement. Aucun bypass du job, aucune distribution du composant non qualifié.
2. Pour un éventuel socle 0.1 interne sans MapLibre, exiger un ADR explicite de changement de périmètre et un GO propriétaire + technique. Interfaces et liste/fixtures autorisées uniquement ; absence du SDK et de ses binaires dans le graphe résolu et les artefacts vérifiée en CI. Ne pas confondre désactivation UI et absence d'une dépendance vulnérable embarquée. Aucun fond/pack réel, aucune diffusion publique, aucun changement de données, aucun coût engagé. Cette option ne lève pas les exigences de sécurité, droits, confidentialité et intégrité des fonctionnalités futures.
3. Conserver une recette physique groupée : démarrage réel TTID/TTFD, cycles carte et mémoire, trafic, énergie, permission GPS refusée/approximative/révoquée, accessibilité et interruptions. Les tests de parcours non implémentés ne peuvent pas être déclarés réussis. Consigner également les quotas, coûts, capacité VPS, et droits/provenance des POI avant activation réelle.

**Décision à ce stade : NO-GO pour adoption de MapLibre dans le socle durable et Gate A non franchie selon le périmètre actuel.** IMP-008 reste bloqué jusqu'à correction/qualification ou décision explicite de périmètre. Aucun merge de la PR sur preuve rouge, aucun changement de version, aucune nouvelle distribution APK. Ce compte rendu ne constitue pas un GO et ne prétend pas avoir réexécuté les mesures physiques ou inspecté les binaires natifs.
