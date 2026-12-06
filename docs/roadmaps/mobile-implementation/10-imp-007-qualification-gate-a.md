# IMP-007 — dossier de qualification Gate A (en cours)
 
Base : merge IMP-006 `53a1b71a8ebfc0bd9e5526ad57f16494e46368fb`. Train 0.0, aucun GO Gate A. Ce dossier distingue preuve, déclaration propriétaire, cible et mesure absente. Aucun nouveau frais, aucun stress test production, aucune promotion store.

## 1. Preuves acquises au 06/12/2026

- [PR #1419](https://github.com/Ced59/AmusementParkProject/pull/1419), candidat `61e03f9ce85972d399b83965e92c9d289c5ed5a3`, revue [Codex sans finding](https://github.com/Ced59/AmusementParkProject/pull/1419#issuecomment-7442090526).
- [CI source 47547356186](https://github.com/Ced59/AmusementParkProject/actions/runs/47547356186) : classification, politique version, Android build/tests, iOS simulateur build/tests et Required CI réussis ; Web/API/déploiement ignorés. CI post-merge [47581540776](https://github.com/Ced59/AmusementParkProject/actions/runs/47581540776) en cours lors de la collecte, à vérifier.
- [Distribution 47548502450](https://github.com/Ced59/AmusementParkProject/actions/runs/47548502450), job validation 145762515454 : ligne Validated Dev candidate source_sha 61e03f9ce85972d399b83965e92c9d289c5ed5a3, source_run 47547356186, PR 1419, version 0.0.2, code 10035. Compilation, allocation, signature protégée (job 145763974033) réussies. [Artefact signé](https://github.com/Ced59/AmusementParkProject/actions/runs/47548502450/artifacts/15944458586), archive GitHub de 60 422 748 octets, échéance 2027-01-04 17:38:13 UTC ; digest de l'archive, pas de l'APK : sha256:a33cdc9d1eaacf0b1c399101e2aef60f0d62e688740db9a56a1e776657c393d6.
- [Recette propriétaire](https://github.com/Ced59/AmusementParkProject/pull/1419#issuecomment-7447448384) : mise à jour sans désinstallation, installation pack fictif et carte, mode avion + redémarrage, corruption refusée, rollback simulé, GPS précis (précision annoncée 7 m), effacement affiché, API hors ligne en erreur puis rétablie. Aucun GPS brut ni capture avec coordonnées dans le dossier. Refus permission non effectué, explicitement reporté. Rotation, TalkBack, permission approximative et révocation, observation trafic et arrière-plan non attestés. iPhone physique non testé. Faute SQLite contrôlée, pas un kill pendant écriture, pas disque plein, pas un manifeste signé.
- Identifiant stable `fun.amusementparks.dev`, activité `com.amusementparks.spike.MainActivity`, release sans minification ; debug séparé. SDK 36/min 24 du spike, pas décision de minimum commercial.

## 2. Mesures / budgets

Référence : [charte BUD-01..14](../../product/mobile-pilot-charter-2026-12-03.md). Ne pas assimiler l'archive d'artefact à la taille du téléchargement optimisé par appareil ; 60,42 Mo archive est un signal à investiguer face à BUD-04 (50 Mo), pas un résultat bundletool ni un verdict de seuil.

| Budget | Evidence présente | Reste / méthode |
|---|---|---|
| BUD-01 | aucune durée | release réelle, démarrages à froid 20 répétitions, TTID et TTFD distincts ; p50/p95 ; am start -W TotalTime proxy de démarrage, pas TTFD |
| BUD-02 | pack local lisible | chronométrer contenu utile depuis action, 20 répétitions ; fiche/journal futurs : N/A au spike, seuil à confirmer |
| BUD-03 | carte affichée | frame times et jank pendant scénario gestes répété, fréquence écran, pas moyenne FPS seule |
| BUD-04 | taille archive connue | mesurer APK extrait et taille par appareil via bundletool, taille installée distincte ; APK universel non assimilé à livraison store |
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

Le script ne mesure que le proxy de démarrage à froid Android et PSS après la boucle. Vérifier visuellement l'accueil et distinguer rendu initial / contenu utile (TTFD à instrumenter ou mesurer via trace/vidéo locale). Exécuter également un scénario de carte (20 ouvertures/fermetures avec gestes identiques), collecter PSS au repos puis carte et frame times via outils Android/Perfetto, sans export de traces contenant données privées. Noter fréquence écran et conditions. Aucun seuil validé automatiquement. Pour batterie, comparer deux périodes de 4h sur le même appareil à conditions égales ; aucune estimation sur quelques minutes. Pour taille : extraire le véritable APK signé de l'archive, mesurer octets et conserver SHA-256 APK séparément du digest archive ; vérifier signature via apksigner. Laisser intact le canal Dev.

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
