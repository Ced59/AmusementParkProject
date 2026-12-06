# IMP-007 — dossier de qualification Gate A (en cours)
 
Base : merge IMP-006 `53a1b71a8ebfc0bd9e5526ad57f16494e46368fb`. Train 0.0, aucun GO Gate A. Ce dossier distingue preuve, déclaration propriétaire, cible et mesure absente. Aucun nouveau frais, aucun stress test production, aucune promotion store.

## 1. Preuves acquises au 06/12/2026

- [PR #1419](https://github.com/Ced59/AmusementParkProject/pull/1419), candidat `61e03f9ce85972d399b83965e92c9d289c5ed5a3`, revue [Codex sans finding](https://github.com/Ced59/AmusementParkProject/pull/1419#issuecomment-7442090526).
- [CI source 47547356186](https://github.com/Ced59/AmusementParkProject/actions/runs/47547356186) : classification, politique version, Android build/tests, iOS simulateur build/tests et Required CI réussis ; Web/API/déploiement ignorés. CI post-merge [47581540776](https://github.com/Ced59/AmusementParkProject/actions/runs/47581540776) réussie, déploiement Web/VPS ignoré conformément au périmètre mobile-only.
- [Distribution 47548502450](https://github.com/Ced59/AmusementParkProject/actions/runs/47548502450), job validation 145762515454 : ligne Validated Dev candidate source_sha 61e03f9ce85972d399b83965e92c9d289c5ed5a3, source_run 47547356186, PR 1419, version 0.0.2, code 10035. Compilation, allocation, signature protégée (job 145763974033) réussies. [Artefact signé](https://github.com/Ced59/AmusementParkProject/actions/runs/47548502450/artifacts/15944458586), APK direct de 60 422 748 octets (publication `archive: false`), échéance 2027-01-04 17:38:13 UTC ; SHA-256 APK `a33cdc9d1eaacf0b1c399101e2aef60f0d62e688740db9a56a1e776657c393d6`, relevé dans le log de signature et identique au digest GitHub ; certificat SHA-256 `4d818f30d8c268f56210c0b6e0d809e642cc430d42ae05ef14d86381df4785ba`.
- [Recette propriétaire](https://github.com/Ced59/AmusementParkProject/pull/1419#issuecomment-7447448384) : mise à jour sans désinstallation, installation pack fictif et carte, mode avion + redémarrage, corruption refusée, rollback simulé, GPS précis (précision annoncée 7 m), effacement affiché, API hors ligne en erreur puis rétablie. Aucun GPS brut ni capture avec coordonnées dans le dossier. Refus permission non effectué, explicitement reporté. Rotation, TalkBack, permission approximative et révocation, observation trafic et arrière-plan non attestés. iPhone physique non testé. Faute SQLite contrôlée, pas un kill pendant écriture, pas disque plein, pas un manifeste signé.
- Identifiant stable `fun.amusementparks.dev`, activité `com.amusementparks.spike.MainActivity`, release sans minification ; debug séparé. SDK 36/min 24 du spike, pas décision de minimum commercial.

## 2. Mesures / budgets

Référence : [charte BUD-01..14](../../product/mobile-pilot-charter-2026-12-03.md). Ne pas assimiler l'APK universel à la taille du téléchargement optimisé par appareil ; 60,42 Mo pour le fichier APK direct est un signal à investiguer face à BUD-04 (50 Mo), pas un résultat bundletool ni un verdict de seuil.

| Budget | Evidence présente | Reste / méthode |
|---|---|---|
| BUD-01 | aucune durée | release réelle, démarrages à froid 20 répétitions, TTID et TTFD distincts ; p50/p95 ; am start -W TotalTime proxy de démarrage, pas TTFD |
| BUD-02 | pack local lisible | chronométrer contenu utile depuis action, 20 répétitions ; fiche/journal futurs : N/A au spike, seuil à confirmer |
| BUD-03 | carte affichée | frame times et jank pendant scénario gestes répété, fréquence écran, pas moyenne FPS seule |
| BUD-04 | taille APK universel direct connue | mesurer taille par appareil via bundletool, taille installée distincte ; APK universel non assimilé à livraison store |
| BUD-05 | non mesuré | PSS repos/carte et 20 cycles carte ; seuil chiffré à arrêter |
| BUD-06 | fixture borné 64 Kio | taille réelle pack autorisé, pic stockage, révision précédente ; ne pas extrapoler fixture |
| BUD-07 | mode avion fonctionnel | vérifier octets et requêtes app, différencier trafic système ; test API unique séparé |
| BUD-08 | GPS ponctuel observé | 4 h scénario vs repos même luminosité/réseau, énergie/charge ; absence GPS hors écran à vérifier |
| BUD-09/10 | aucune nouvelle charge fonctionnelle attendue | baseline VPS agrégée, mesure contrôlée/staging, aucun stress test production ; quotas et coût |
| BUD-11 | simulations corruption/rollback et redémarrage réussis | vraie coupure/stockage plein et pack signé aux lots pack ; journal inexistant |
| BUD-12 | déclaration UI effacement | audit données/permissions/flux et absence de coordonnées/logs ; refus, approx, révocation, arrière-plan à vérifier |
| BUD-13/14 | N/A parcours terrain non construit | confirmer protocole, seuils et échantillon, mesures terrain ultérieures |

### Runbook Android

Sur PC Windows avec platform-tools disponibles et téléphone volontaire, débogage USB explicitement autorisé. Pas de désinstallation, reset, root, modification des permissions par script, récupération de logcat complet ni collecte de coordonnées. Installer au préalable le candidat signé ci-dessus ; noter modèle/OS, fréquence, état thermique, batterie et réseau, garder conditions identiques. Ne pas utiliser émulateur pour prétendre à une mesure physique. Un appareil bas de gamme reste à identifier si disponible (aucun achat).

Depuis PowerShell à la racine du dépôt :

```powershell
adb devices
# Utiliser le serial indiqué par adb localement ; ne pas le publier.
.\MOBILE\experiments\imp-005\scripts\measure-android-startup.ps1 -Serial '<serial>' -Iterations 20
```

Le script ne mesure que le proxy de démarrage à froid Android et PSS après la boucle. Vérifier visuellement l'accueil et distinguer rendu initial / contenu utile (TTFD à instrumenter ou mesurer via trace/vidéo locale). Exécuter également un scénario de carte (20 ouvertures/fermetures avec gestes identiques), collecter PSS au repos puis carte et frame times via outils Android/Perfetto, sans export de traces contenant données privées. Noter fréquence écran et conditions. Aucun seuil validé automatiquement. Pour batterie, comparer deux périodes de 4h sur le même appareil à conditions égales ; aucune estimation sur quelques minutes. Pour taille : télécharger directement le fichier APK signé (artefact `archive: false`, sans extraction), mesurer ses octets, calculer son SHA-256 et le comparer à l'empreinte APK de Delivery evidence et au digest de l'artefact direct ; vérifier la signature via apksigner. Distinguer ces APK directs des archives ZIP des jobs de build CI. Laisser intact le canal Dev.

Refus GPS : Android paramètres application > autorisations > localisation, refuser, ouvrir test GPS, vérifier message et pas de crash, tester approximative/précise et sortie/arrière-plan ; restaurer le choix du propriétaire. Ne pas copier les coordonnées dans les preuves. Tester rotation, texte agrandi et TalkBack. Mesure réseau contrôlée sans interception de secrets ni accès à d'autres applications.

### Format de compte rendu

SHA, version/code, artefact et méthode, modèle/OS (sans serial), conditions, nombre d'échantillons, valeurs brutes agrégées anonymes, p50/p95, erreurs, seuil cible, écart et décision. Mesures absentes = inconnues. Pas de publication de logs bruts.

## 3. ADR et exploitation : arbitrages préparés, non clos

| Sujet | Proposition / preuve | Conditions restantes |
|---|---|---|
| KMP/CMP et Ktor | maintenir choix Android-first ; compilation Android/iOS et API Android du spike | graphe résolu, compatibilité et licences exactes ; SDK commerciaux à décider |
| DI / OpenAPI | DI manuelle et contrat typé, aucun runtime supplémentaire par défaut | génération KMP reproductible au lot IMP-009 ; ne pas figer un outil non testé |
| Carte | adaptateurs natifs MapLibre Android 13.0.2/iOS 6.31.0 derrière port ; liste de repli | audit licences/attributions, données autorisées, mesure release, iPhone ultérieur |
| DB / pack | invariants digest, validation et atomicité prouvés pour fixture ; Room KMP reste candidat | compatibilité Room/BundledSQLite et licence, manifeste réellement signé, reprise et coûts à qualifier |
| Identité | P anonyme ; code+PKCE système pour V1, aucune réutilisation de cookies Web | arbitrage et threat model, aucune activation auth ici |
| CI / signature | canal Dev signé et versionnement isolé prouvés sur candidat ; rollback par artefact antérieur compatible / correctif à code supérieur | preuve post-merge, inventaire quotas, AAB/store distincts, pas de downgrade forcé ni wipe |
| Privacy / flags | permission à l'usage, aucune coordonnée en diagnostic ; capacité non qualifiée OFF | audit statique et observation, aucune exception aux invariants |
| Parc / droits | Le Fleury puis Bellewaerde sélectionnés | droits et readiness actuels à documenter, pas de fond/plan réel redistribué sans droit |

Les versions du spike sont des candidats ; références [ADR IMP-003](../../architecture/mobile-technical-adrs-2026-12-03.md), [charte](../../product/mobile-pilot-charter-2026-12-03.md), [audit parc](09-audit-parcs-pilotes-2026-12-03.md). Revoir les ADR avec preuves et confirmer responsables technique/droits. Inventorier licences exactes et vulnérabilités des graphes résolus Android et iOS, coûts/quota CI, capacité VPS et rétention avant toute dépense. Aucun changement de secret, VPS, Web/API ou store dans cette préparation.

## 4. Gate A — en préparation, pas de GO

Restent bloquants pour clôture : mesures release/budgets, qualification parc et droits, ADR et audit licences/sécurité/permissions, preuve post-merge et coûts/quotas. Revue technique et autorisation propriétaire explicite après preuves. iOS compilation vérifiée ; recette iPhone à la gate Apple. Ne pas lancer IMP-008 durable avant GO. Si blocage majeur, rouvrir ADR framework ; ne pas démarrer MAUI parallèle. Si un test échoue, conserver résultat et écart, limiter le travail à la résolution, ne pas maquiller le statut.

## 5. Candidat APF Dev 0.0.3 — diagnostic Android intégré

Accès depuis l'accueil technique, canal `fun.amusementparks.dev` (et debug exact), pas d'accès iOS/production à ce stade. Mesures sur téléphone sans PC : 20 installations/lectures d'un fixture dans une DB SQLite temporaire séparée, corruption et rollback simulé, PSS processus, caractéristiques non uniques, taille APK installés, proxy premier callback Compose après onCreate, style MapLibre et échantillons FrameMetrics de fenêtre pendant 12 s de gestes. Ces frames ne mesurent pas les FPS GPU de la surface carte. Les instantanés batterie ne prouvent pas l'autonomie. Le rapport texte est partagé uniquement sur action explicite via le sélecteur système, sans coordonnées, identifiants uniques, secrets, logs bruts ni réseau. Pas de modification du pack IMP-006. Les mesures absentes restent inconnues ; le script ADB 10035 reste optionnel pour la baseline historique.

Recette : installer 0.0.3 par-dessus 0.0.2, ouvrir Diagnostic technique, lancer tests locaux, mesurer la carte en la manipulant, exporter le rapport, revenir à l'accueil et contrôler le pack précédent / API. Répéter hors connexion. Vérifier qu'interrompre le test carte en arrière-plan ne produit pas un rapport complet. CI et revue du SHA exact, APK signé Dev, recette physique avant merge. Gate A reste fermée tant que les autres preuves manquent.

### Exigence durable — diagnostics en production
Décision propriétaire du 06/12/2026 : conserver la capacité diagnostique à terme, mais accès production **désactivé par défaut**. IMP-008 doit séparer les outils Dev du socle ; IMP-013 doit concevoir l'observabilité privée et, si retenue, une activation production explicite, temporaire, révocable, autorisée et auditée (aucune activation sur simple geste caché, code statique ou préférence locale). Définir menace, autorisation, expiration, minimisation, consentement et tests de non-accessibilité par défaut avant intégration prod ; pas de secrets embarqués, coordonnées exactes, journal privé ni transfert automatique. Pas de contournement des permissions OS. Pas de fonctionnalité prod activée par ce spike.

## 6. Recette réelle APF Dev 0.0.3 — 6 décembre 2026

Preuves : [PR #1423](https://github.com/Ced59/AmusementParkProject/pull/1423), code testé `65a4c46a24babf4b532bd350d2742d903da8c9a2`, [CI 47687678618](https://github.com/Ced59/AmusementParkProject/actions/runs/47687678618) Android et iOS/Required CI success, [Codex sans finding](https://github.com/Ced59/AmusementParkProject/pull/1423#issuecomment-7462842041). [Distribution 47689035664](https://github.com/Ced59/AmusementParkProject/actions/runs/47689035664), job de validation 146207042969 : source_sha 65a4c46a24babf4b532bd350d2742d903da8c9a2, source_run 47687678618, PR 1423, 0.0.3/10043 ; signature protégée 146208579997 success. [APK signé](https://github.com/Ced59/AmusementParkProject/actions/runs/47689035664/artifacts/16004520947), APK direct de 60 439 132 octets (publication `archive: false`), échéance 2027-01-05 19:08:22 UTC ; SHA-256 APK `e9f9c0f3012632fe6023792661164b97f56274f35004ac01042e4dd5c61b21d8`, relevé dans le log de signature et identique au digest GitHub ; certificat SHA-256 `4d818f30d8c268f56210c0b6e0d809e642cc430d42ae05ef14d86381df4785ba`.

Source terrain : rapport local v1 transmis par Ced, appareil Samsung SM-S928B, Android 17 SDK 37 déclaré par l'appareil, RAM 11084 Mio. Un appareil haut de gamme ; fréquence écran, état thermique et conditions exactes non fournis. Version/canal 0.0.3/10043, fun.amusementparks.dev. Connexion API confirmée par Ced ; diagnostic avion expressément reporté à la recette globale. Mise à jour sans désinstallation et persistance de l'ancien pack sur 0.0.3 non explicitement confirmées ; ne pas les présumer. Les preuves correspondantes 0.0.2 restent acquises. Interruption arrière-plan, refus/révocation GPS non confirmés.

| Mesure | Résultat observé | Portée |
|---|---:|---|
| Taille fichiers APK installés | 60 439 132 octets | universel, hors données ; pas livraison optimisée |
| Activity.onCreate → premier callback Compose | 42 ms | une observation, pas TTID/TTFD ni cold start |
| Fixture | 219 octets | 2 points fictifs |
| Installation SQLite + validation | n=20 ; p50 722 µs ; p95 1186 µs ; max 35172 µs | init DB incluse au premier essai |
| Lecture SQLite + validation | n=20 ; p50 127 µs ; p95 283 µs ; max 412 µs | fixture uniquement |
| Corruption refusée / fixture conservée | true | test automatique |
| Rollback SQLite simulé / fixture conservée | true | injection contrôlée, pas arrêt brutal/disque plein |
| PSS processus après tests | 97636 Kio (95,35 Mio) | instantané ; pas preuve absence de fuite |
| Style MapLibre prêt | 72 ms | style chargé, pas premier rendu GPU |
| FrameMetrics fenêtre | n=188 ; p50 6715 µs ; p95 8287 µs ; max 67234 µs | fenêtre Android, pas FPS GPU ni fréquence réelle |
| Callbacks perdus / plafond | 0 / false | échantillons collectés, pas preuve de zéro jank |
| Batterie | 63 % → 63 % | instantanés ; aucune extrapolation autonomie |

Échantillons bruts en µs, ordre d'acquisition (aucune donnée de localisation) :

- Installation : 35172,1030,1186,761,756,747,752,716,717,751,722,695,753,668,677,676,742,653,654,678
- Lecture : 412,283,150,146,146,151,159,176,140,121,125,122,124,120,130,126,117,112,115,127
- Frames fenêtre : 67234,3760,2685,3534,3483,3512,3660,4084,4270,4046,5010,4338,3841,3947,4350,4455,4090,3907,4234,4343,4402,4115,4457,4339,4121,4195,4073,4167,4102,4309,4113,3916,4037,4073,4175,4670,4522,4267,4316,9453,6559,6809,4658,8003,8118,7878,7983,7874,8291,7584,7525,7675,7870,7802,7846,7894,7866,7930,7901,8195,9215,10838,8148,7982,7858,7998,8173,7888,7860,8258,8253,8034,8022,7935,8150,8150,7922,7759,7976,7861,7924,8123,7922,8075,7932,7760,8072,8150,8032,7921,8133,7962,7845,7869,7833,7967,7985,7836,8287,7935,8172,7992,7943,7920,7804,7849,7828,8000,8084,8042,8614,7829,8137,7848,7970,7960,8018,8174,8061,8131,8295,7943,9515,7889,7857,7915,7894,5762,5936,5656,9388,4779,4424,4555,5139,5729,6722,5598,5733,5725,5938,5265,4745,5629,5473,5587,5530,5026,7347,4415,5250,5288,5808,5029,5230,5457,6283,6810,6128,5009,5323,6726,6573,7208,5457,6452,6645,5886,7186,6305,5635,5826,5828,5188,3940,6032,5257,6318,5554,5994,6451,6715,5833,5333,5269,3397,5831,6098

Le rapport propriétaire confirme que l'écran diagnostic, les tests locaux, la mesure carte et le partage texte fonctionnent. Ce n'est pas une qualification complète de P ni de Gate A.

## 7. Audit complémentaire des binaires et dépendances

Inspection de l'[archive CI 16003728632](https://github.com/Ced59/AmusementParkProject/actions/runs/47687678618/artifacts/16003728632) du code testé, pas d'un build local extrapolé.

- 18 tests Android dans 5 suites XML : AndroidPackDigest 1, DemoMapScene 1, DiagnosticStatistics 2, OfflinePack 5, ParkProbe 9 ; 0 échec, 0 erreur, 0 ignoré.
- CI iOS : Xcode 26.0.1, test Kotlin simulateur arm64 exécuté, build successful, checksum XCFramework MapLibre 6.31.0 vérifié, smoke test simulateur réussi. Aucun test appareil iPhone.
- AAB unsigned exact de CI : 27 559 102 octets (27,56 Mo), SHA-256 e39ecaa3b1378fdd8c92b3b2fa287cc52dac0c2a1fd1f4ce6238cc2eb351a87d. Ce n'est ni un APK installable ni une mesure de téléchargement Play.
- Bibliothèques natives dans AAB (non compressé / compressé, octets) : arm64-v8a 13 347 816 / 4 467 800 ; armeabi-v7a 9 659 980 / 3 957 600 ; x86 13 652 924 / 4 724 362 ; x86_64 13 624 592 / 4 662 791. Le multi-ABI contribue au poids universel ; mesurer avec bundletool avant décision d'optimisation, ne pas supprimer une ABI sans choix de support.
- Graphe Android releaseRuntimeClasspath exporté par CI : android-dependencies.txt, SHA-256 b3f64c708dafa52ca24035823995c916b7a7eea8f120c5b907425297f8d93cee ; extraction des lignes non-contraintes : 170 coordonnées Gradle distinctes (inclut variantes et BOM), aucune ligne FAILED. Ce comptage n'est pas un SBOM de composants uniques.
- Versions résolues principales : Kotlin 2.3.21, CMP 1.10.3, AndroidX Compose 1.10.5, Material3 Android 1.4.0, lifecycle AndroidX 2.10.0, Ktor 3.4.3, OkHttp 5.3.2, Okio 3.16.4, coroutines 1.10.2, serialization 1.10.0, MapLibre OpenGL 13.0.2, GeoJSON/Turf 6.0.1, gestures 0.0.4, Gson 2.10.1, SLF4J 2.0.17, Timber 5.0.1. Room et SQLDelight ne sont pas dans ce spike. Pas de SDK publicitaire identifié dans les coordonnées examinées ; cela ne prouve pas l'absence de télémétrie native.
- [Documentation officielle MapLibre Android](https://maplibre.org/maplibre-native/android/examples/) : BSD-2-Clause pour le SDK Android. Les licences principales du stack Kotlin/AndroidX sont documentées dans le README du spike ; vérifier fichiers LICENSE/NOTICE de chaque composant résolu, y compris le binaire natif iOS et dépendances embarquées. L'AAB contient plusieurs notices AndroidX et metadata dependencies.pb, mais ce n'est pas un audit complet. Le job générique Dependency security reports est skipped sur ce run mobile-only : aucune absence de CVE ne peut être déduite de la CI verte.
- Reste bloquant : inventaire exhaustif licences/NOTICE et vulnérabilités des graphes exacts Android/iOS, provenance native, puis arbitrage des versions et des exceptions. Pas de changement de dépendance sans preuve.

### Audit statique privacy / réseau

Inspection du code du SHA testé : manifest Android INTERNET, ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION, allowBackup=false, usesCleartextTraffic=false, aucune permission background location déclarée par l'app. GPS demandé via bouton, annulation/effacement ON_STOP et onDispose ; iOS requestWhenInUseAuthorization, requestLocation et arrêt/effacement background. Les coordonnées sont affichées localement dans le spike GPS, non sérialisées dans le diagnostic. ParkProbe : un GET HTTPS fixe, pas de redirection automatique, réponse bornée 512 Kio, délais 5/15/10 s, aucune coordonnée dans la requête ; pas d'auth. Scène GeoJSON sans URL distante, diagnostic fixture SQLite séparé, rapport exporté volontairement par ACTION_SEND, modèle et OS non uniques. Ces observations portent sur le code APF ; elles ne certifient pas le comportement transitif des SDK, le manifest fusionné ou le trafic effectif. Refus/révocation/approximation, arrière-plan et trafic restent à vérifier. Aucun rapport avec identifiant unique ou coordonnée stocké au dépôt.

### Droits et stratégie parcs

Sources consultées le 6 décembre :
- [OpenStreetMap droits et licence](https://www.openstreetmap.org/copyright/fr) : données ODbL ; attribution et obligations applicables aux bases dérivées, à distinguer du rendu. Une source d'extrait autorisée, la licence des styles/polices et l'attribution offline doivent être documentées. Pas de téléchargement massif de tuiles publiques.
- [Le Fleury — plan](https://www.lefleury.com/le-parc/) : présence du plan public, pas de preuve de licence de redistribution dans cette source. Aucun droit de copie hors ligne présumé.
- [Bellewaerde — conditions d'utilisation](https://www.bellewaerde.be/park/fr/juridique/conditions-d-utilisation) : usage des éléments du site limité à usage privé/personnel non commercial ; pas d'autorisation de redistribution du plan et des médias dans APF.
- Les données propres APF restent à qualifier champ par champ (provenance, licence, actualité), et les exports historiques ne suffisent pas. Aucun plan, logo, média ou fond réel copié ici. Le Fleury et Bellewaerde restent sélectionnés, non déclarés prêts. Alternative : fond OSM dérivé autorisé + POI APF dont la provenance est validée, plan officiel exclu tant que non autorisé ; lien officiel sans promesse de mode offline pour ce plan. Cette alternative doit être qualifiée et approuvée, pas assimilée à un GO.

## 8. Arbitrages techniques proposés et état Gate A

| Sujet | Proposition retenue pour revue technique | Limite avant GO |
|---|---|---|
| KMP/CMP Android-first | Conserver, deux builds et release Android physique démontrés | versions commerciales, audit de dépendances |
| HTTP/DI | Ktor OkHttp/Darwin + injection manuelle, pas de nouveau runtime obligatoire | génération OpenAPI IMP-009, audit licenses |
| Carte | Adaptateurs MapLibre Native Android/iOS derrière port, style local ; liste fallback | données autorisées, mesure GPU et trafic, iPhone ultérieur |
| Stockage | Atomicité validée fixture Android ; format indépendant de DB | Room KMP non testé ; ne pas figer driver ni migration sans preuve |
| Identité | P anonyme, PKCE navigateur système pour V1, aucune réutilisation cookies | threat model et contrat avant activation |
| Signature | Dev protégé, CI mobile isolée, iOS simulateur non signé commercialement | coûts/quota, signature store distincte |
| Diagnostics | DEC-015, Dev uniquement, prod désactivée par défaut | activation production IMP-013 conditionnelle et auditée |

BUD-02/03/05/11 : indices favorables mais sur fixture et haut de gamme, seuils fonctionnels futurs non validés. BUD-04 : universel >50 Mo mais AAB brut 27,56 Mo ; mesure téléchargement optimisé à obtenir. BUD-01 : proxy seulement. BUD-07 : recette 0.0.2 offline acquise, 0.0.3 reportée. BUD-08/09/10/12 : énergie, baseline VPS/quotas/coûts, trafic réel et permissions encore ouverts. BUD-06/13/14 : pack réel/parcours terrain à qualifier. Aucun budget définitivement accepté sur la seule mesure.

**Gate A : non franchie.** Le diagnostic fonctionne ; les preuves insuffisantes sont identifiées. Les droits, privacy et intégrité ne sont pas dérogeables. Travaux autorisés avant GO : audit dépendances exactes, qualification de source cartographique/POI, collecte contrôlée métriques et arbitrages de périmètre avec propriétaire. Aucun IMP-008 durable, aucun changement VPS, aucune dépense. Le choix de reporter la recette avion 0.0.3 ne vaut pas preuve ni levée de gate. Un GO explicite reste nécessaire après résolution des blockers ou modification explicite et cohérente de la portée de la gate sans déroger aux invariants.
