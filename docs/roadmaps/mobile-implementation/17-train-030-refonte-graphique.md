# Train 0.3 — refonte graphique (mobile)

> Ouvert le 27 décembre 2026, après la clôture du pilote (Gate P franchie,
> GO du propriétaire le 27/12/2026, voir [le rapport de Gate P](15-imp-034-rapport-gate-p.md)).
> Décision D-034-3 : le train de la refonte graphique porte la version
> mobile **0.3** ; le bump est appliqué par son premier lot.
> Direction validée par le propriétaire le 27/12/2026 sur maquettes
> (Space « Maquettes design mobile — Amusement Parks Fun », 6 écrans réels,
> clair + sombre) : cohérence avec la nouvelle identité « fun » du site.
>
> **Statut : train CLOS le 27 décembre 2026.** Les 4 lots sont fusionnés
> et recettés : lot 1 fondations (#1590), lot 2 habillage (#1591),
> lot 3 visite accessible depuis l'Accueil (#1601, remplaçant #1594),
> lot 4 correctif provisioning 0.3.0 (#1596, avec republication serveur
> du pack en r2). Prochain train : **V1**
> ([02-android-v1.md](02-android-v1.md)) — son ouverture intégrera les
> exigences de robustesse consignées après l'incident serving du
> 27/12/2026 et le lot « installation express ».

## Arbitrages du propriétaire (27/12/2026)

1. Rayons de cartes : **22 px** (ceux du site).
2. Navigation basse : **pilule flottante** ; onglet actif en pilule soleil.
3. Bouton principal : **corail** `#ff5a49` — à réévaluer après réalisation.
4. Hero fiche parc : **vraie photo quand elle est disponible**, dégradé
   soleil sinon (les photos restent hors politique DEC-019 : uniquement
   des images dont les droits le permettent).
5. Typographie : **Fredoka embarquée** (titres, boutons, chiffres),
   **Nunito en corps de texte** — mêmes visages que l'identité du site.

## Jetons repris du site

Soleil `#ffc21f`, corail `#ff5a49`, sky `#3ec1f3`, menthe `#2ec4a6`,
nuit `#0e1a33`, encre `#17233f` ; fonds clair `#fdf3dc` / `#fffdf6`,
fonds sombre `#0a1226` / `#13264a` / `#101f42` ; bordures pleines,
ombres franches. Écart assumé pour l'accessibilité : le texte posé sur
les accents (corail, soleil, sky, menthe) est l'encre nuit dans les deux
thèmes — le blanc du site sur corail ne donne que ~3,1:1, sous le seuil
de 4,5:1 gardé par `ApfThemeTest` ; l'encre nuit donne ≥ 5,0:1 partout.

## Lot 1 — fondations (ce lot)

- Bump mobile **0.2.4 → 0.3.0** (`MOBILE/release-version.json`,
  compteurs Android 16 → 17 et iOS 14 → 15 : une version marketing
  nouvelle exige au moins un compteur augmenté).
- Palette clair + sombre remplacée par les jetons ci-dessus
  (`ApfColors.kt`) ; les noms de champs historiques gardent leurs rôles
  (`orange` = accent principal corail, `lime` = accent soleil,
  `sky` = accent sky) et `mint` complète la palette.
- Formes : cartes à **22 dp**, pilules pour boutons, chips et navigation,
  échelle de rayons du thème (10 / 14 / 22 / 32 dp).
- Typographie branchée dans le thème (`ApfTypography.kt`) : Fredoka
  Medium/SemiBold/Bold, Nunito Regular/SemiBold/Bold/ExtraBold, fichiers
  TTF (latin + latin-ext, licence SIL OFL) dans
  `MOBILE/shared/src/commonMain/composeResources/font/`.
- Composants de base aux nouvelles spécifications : bouton principal
  corail en pilule (`ApfAction`), cartes à bordure pleine 2 dp
  (`ApfPanel`), navigation basse en **pilule flottante** avec onglet
  actif soleil (`ApfNavigation`) ; marqueur de carte Android aligné sur
  le corail.
- Contrastes : tous les couples texte/fond et texte-sur-accent des deux
  thèmes ≥ 4,5:1, vérifiés par le calcul WCAG et gardés par
  `ApfThemeTest` mis à jour (valeurs canoniques + menthe).

## Lot 2 — habillage écran par écran (27/12/2026)

Fusionné (PR #1591, merge `0dea95a05`). Version
mobile inchangée (**0.3.0**, compteurs Android 17 / iOS 15 : aucun bump
marketing, le validateur n'exige un compteur que si la version
marketing change ; le canal Dev alloue ses propres codes).

- **Jetons ajoutés** (`ApfColors.kt`) : `strongLine` (contour plein des
  cartes et de la navigation), `shadow` (couleur de l'ombre franche,
  translucide), paires de chips pastel (soleil, sky, corail, menthe —
  fonds translucides et encres pâles en sombre), `timeInk` (heures du
  journal), `panelSoft` (surface secondaire des maquettes) et le hero
  (`heroStart`/`heroEnd`/`heroInk`/`heroMuted`, encre nuit fixe dans les
  deux thèmes comme sur le site). Tous les couples texte/fond restent
  ≥ 4,5:1 et `strongLine` ≥ 3:1, gardés par `ApfThemeTest` étendu
  (valeurs canoniques lot 2 + contrastes des chips composées).
- **Ombre franche** : `Modifier.apfHardShadow` (`ApfShadow.kt`) dessine
  la copie décalée de l'outline, sans flou — appliquée aux cartes
  `ApfPanel` (5 dp), à la navigation pilule (4 dp) et au bouton
  principal (3 dp), comme les maquettes.
- **Accueil** : les deux lignes « à venir » (Visite, Passeport) deviennent
  des mini-lignes à pastille soleil (`UpcomingRow`), libellés et
  comportement inchangés.
- **Explorer** : les parcs passent en `ParkCard` — bandeau signature
  tournant (lime/sky/menthe/orange selon la position, purement
  décoratif), nom en Fredoka, lieu atténué ; testTags
  `catalog:park:<id>` inchangés.
- **Fiche parc** : hero `ParkHero` (voir ci-dessous), compteurs en lignes
  libellé/valeur (`ApfStatRow`) avec nouvelles chaînes courtes
  (`stat_attractions` etc.) dans les 8 langues ; les anciennes chaînes
  combinées devenues orphelines sont retirées des 8 langues.
- **Visite et journal** : état de session en chip colorée par état
  (brouillon sky, en cours menthe, pause soleil, terminée neutre,
  `liveRegion` poli conservé), totaux en lignes libellé/valeur, paire
  d'actions côte à côte quand la visite est active (pause secondaire,
  terminer en action principale), entrées du journal en lignes
  heure/encre sky — nom — chip de type pastel (`VisitEntryRow`).
- **Carnet/récap** : récap entièrement en lignes libellé/valeur (dont
  totaux par type et durée, nouvelles chaînes `stat_*` en 8 langues),
  note « appareil uniquement » en encadré `panelSoft`, entrées partagées
  avec le journal via `VisitEntryRow`.
- **Moi** : sélecteur d'apparence segmenté en pilule
  (`AppearanceSelector`, ordre Clair/Sombre/Système des maquettes,
  testTags `appearance:<NAME>` et sémantique sélectionnable conservés) ;
  action « retirer » du panneau pilote en variante danger.
- **Non-changements délibérés** : `ApfField` garde son patron libellé
  audité en IMP-033 (la recherche pilule des maquettes n'est pas
  adoptée), `VisitResumeBar` inchangée (absente des maquettes),
  `ApfChoiceChip` inchangé (diagnostics et téléchargements). Aucun
  changement fonctionnel, aucun testTag renommé, aucune route touchée.

### Hero fiche parc — verdict photo (précis)

L'arbitrage du propriétaire (27/12/2026) demande la vraie photo quand
elle est disponible, le dégradé sinon. **La photo n'est pas disponible
dans le périmètre pilote actuel**, pour quatre raisons prouvées dans le
code, et le lot livre donc le dégradé + le branchement prêt, sans aucune
source inventée :

1. Le domaine mobile (`Park`/`ParkDetail`) n'a aucun champ image ; les
   modèles générés du catalogue (`CatalogModels.kt`, générateur
   `MOBILE/tools/generate_catalog_models.py`) ne projettent que
   identité, lieu, date, type et compteurs.
2. Le serveur expose bien `mainImage` (`ParkDetailSummaryDto.mainImage`)
   sur `/api/parks/{id}/detail-summary`, mais la projection mobile
   l'exclut délibérément.
3. Aucune bibliothèque de chargement d'images n'existe dans `MOBILE/`
   (ni Coil ni équivalent) : rien ne peut décoder/afficher un bitmap.
4. Hors connexion impossible par construction : le validateur de pack
   rejette les chunks `image` au tier Essential (`essential_media`,
   `PackManifestValidator.kt`) et les photos sont hors politique
   DEC-019 (métadonnées seules).

`ParkHero` est un composant isolé (dégradé soleil `#ffe08a → #ffc21f`,
encre nuit fixe dans les deux thèmes) branché en un point unique de
`ParkDetailScreen` ; sa KDoc consigne les quatre blocages et le
branchement futur (champ domaine + projection générée + chargeur
d'images + décision droits/hors-ligne), qui fera l'objet d'un lot dédié.

## Lot 3 — rendre la visite accessible (27/12/2026)

Fusionné le 27/12/2026 (PR #1601, remplaçant #1594 devenue « dirty »
après un réalignement poussé par le connecteur ; contenu identique à
l'arbre rebasé prouvé). Candidat APF Dev 15606 (SHA-256 `a5132526…`),
CI complète verte sur le head `b46496acd` (run 52164936131), revue
Codex claire. **Re-recette physique validée par le propriétaire le
27/12/2026 à 21 h 44** : panneau « Visite locale » présent sur
l'Accueil (« À venir » disparu), visite démarrée depuis le panneau,
état « Visite en cours » (Ouvrir/Pause/Terminer), carte et points
affichés, tours enregistrés (Rhaegal ×2), récapitulatif cohérent
(2 enregistrements, 2 tours), carnet intact, pack r2 lisible hors
connexion jusqu'au 2027-12-17. Merge squash `d123837a`. Version
mobile inchangée (**0.3.0**, compteurs Android 17 / iOS 15).

Constat, fait à la recette physique du lot 2 : le propriétaire ne
retrouvait **ni où démarrer une visite, ni où voir le rapport**. État
vérifié dans le code : le démarrage d'une visite et le carnet/récap ne
vivent que sur la page locale d'un parc installé (`PilotLocalCatalog`,
atteint depuis « Moi » → panneau des téléchargements → ouverture de la
copie vérifiée), tandis que l'Accueil affichait un panneau « À venir »
dont les lignes Visite et Passeport n'ouvrent rien — reste de l'écran
d'origine, habillé au lot 2.

- **Panneau « À venir » supprimé** de l'Accueil (`HomeScreen`) ;
  composant `UpcomingRow` retiré, clés `upcoming` et `soon_label`
  retirées des 8 langues. Les clés `nav_visit` / `nav_passport` /
  `nav_soon` restent : la barre de navigation s'en sert pour les
  destinations non disponibles. Le Passeport ne réapparaîtra que
  lorsqu'il existera (train V1).
- **Vrai panneau d'entrée visite** sur l'Accueil (`VisitHomePanel`,
  composé par le shell dans le même slot que le tableau de bord) :
  la répartition est une dérivation pure testée (`visitHomeSection`,
  `VisitHomeSectionTest` en commonTest) des états déjà lus par le
  tableau de bord — exactement une surface visible à la fois :
  - **visite existante** — session ouverte (brouillon compris), échec
    de lecture, récapitulatif en attente ou stockage protégé
    (IMP-032) : le tableau de bord seul, le panneau d'entrée ne rend
    rien (aucun doublon, aucun démarrage offert quand le stockage est
    protégé) ;
  - **parc installé utilisable** : le panneau nomme le parc installé
    et son action « Démarrer la visite » navigue vers « Moi » — la
    route réelle de la page locale, prouvée dans le code :
    `PilotLocalCatalog` n'est composé que par `PilotInstalledPanel`,
    lui-même composé uniquement dans `AppearanceScreen` (destination
    « Moi »), et c'est déjà la cible de l'action « Ouvrir la visite »
    du tableau de bord. Aucune session n'est créée depuis l'Accueil :
    le démarrage reste le tap explicite du panneau de session du
    catalogue local vérifié (IMP-027) ;
  - **aucun parc utilisable** (aucune copie, ou copie expirée/retirée/
    inutilisable) : ligne explicative « Installe un parc pour
    démarrer une visite » (nouvelle clé `visit_home_install`, 8
    langues, parité vérifiée : 325 clés × 8) et action vers Explorer,
    dont la fiche publique du parc pilote porte le téléchargement.
  - États non lus (session ou pack pas encore chargés) et composition
    sans port visite : rien n'est affiché — l'Accueil n'annonce jamais
    un état qu'il n'a pas lu.
- **Multi-parcs** : le port pilote actuel est lié à un seul parc
  vérifié (`OfflineDownloads.parkId` / `parkName`) ; « le parc
  installé » n'est donc jamais un choix arbitraire. Si un port
  multi-parcs arrive, la même dérivation sera alimentée par sa liste
  d'installés et mènera à la liste plutôt qu'à un parc choisi.
- **Non-changements délibérés** : modèle de visite, panneaux de la
  page locale (`VisitSessionPanel`, `VisitJournalPanel`,
  `VisitCarnetPanel`), destinations et routes, testTags existants —
  inchangés. Nouveaux testTags : `visit:home`, `visit:home-start`,
  `visit:home-explore`. Aucun jeton de couleur nouveau : le panneau
  réutilise `ApfPanel` / `ApfAction` / textes du thème, couples déjà
  gardés par `ApfThemeTest` (inchangé).
## Lot 4 — correctif provisioning pilote (27/12/2026)

**Symptôme.** Sur les builds 0.3.0 recettés aux lots 1 et 2, toute la
surface pilote a disparu de l'application : panneau des téléchargements,
catalogue local du parc installé, démarrage et reprise de visite, carnet,
et tableau de bord de visite sur l'Accueil. Le propriétaire ne retrouvait
plus où démarrer une visite ni voir le rapport d'une visite terminée —
seuls le catalogue public et les panneaux de test Dev restaient visibles.
Les données de visite ne sont **pas** perdues : les sessions vivent dans
leur propre base, indépendante du pack, et réapparaissent dès que la
surface pilote se recompose.

**Cause racine (prouvée dans le code).** Le matériel public de
provisioning pilote embarqué à la Gate B (DEC-020,
`DevPilotProvisioning.approvedMaterial()`) porte `"appVersion":"0.2.4"`
dans ses trois documents (configuration, autorité UTC, autorité de
retrait). `PilotApprovedConfiguration.read` exige une égalité stricte
entre cette version et la version réelle du build, et chaque autorité
exige la même version que la configuration. Le bump 0.3.0 du lot 1 n'a
pas ré-épinglé le matériel : `DevPilotProvisioning.load("0.3.0")` échoue
donc systématiquement, `rememberAndroidPilotDownloads` retombe à `null`
en silence, et aucune surface pilote n'est composée.

**Angle mort des recettes des lots 1 et 2.** Les recettes physiques des
lots 1 et 2 ont validé le design (palette, navigation, écrans habillés)
sans rouvrir la visite : la surface pilote était déjà invisible en
0.3.0 et personne ne l'a remarqué, faute d'un point de contrôle
« surface pilote présente » dans la grille de recette du train. Ce
point est désormais acquis pour les lots suivants : toute recette d'un
build dont la version change doit vérifier la présence du panneau des
téléchargements et du catalogue local.

**Correctif.** Dans `DevPilotProvisioning.approvedMaterial()` :
`appVersion` passe de `0.2.4` à `0.3.0` dans les trois documents et les
trois épingles (`configurationPin`, `utcAuthorityPin`,
`withdrawalAuthorityPin`) sont recalculées — SHA-256 hexadécimal des
octets exacts de chaque document, sans newline finale. Les octets du
registry sont inchangés, donc le `registrySha256` porté par la
configuration ne change pas. Aucune clé, aucun endpoint, aucun périmètre
ne change : seuls la version et ses empreintes bougent. Le test
`PilotUtcAuthorityTest` fige désormais le nouveau contrat :
`load("0.3.0")` réussit, `load("0.2.4")` échoue. Version mobile
conservée : **0.3.0** (correctif dans le train, aucun bump).

**Migration des reçus persistés (finding Codex P1 sur la PR, corrigé
dans ce même lot).** Les épingles ne servent pas qu'à vérifier les
documents : l'épingle de retrait entre dans l'AAD des reçus de retrait
persistés (`AndroidPilotWithdrawalReceiptStore`,
`IosPilotWithdrawalReceiptStore`), et le couple
configuration:UTC (`receiptBinding`) entre dans l'AAD du reçu d'horloge
authentifiée (`AndroidPilotUtcReceiptStore`). Sans migration, une
installation existante enrôlée en 0.2.4 devenait illisible : historique
de retrait impossible à relire, enrôlement refusé (clé et fichiers déjà
présents), restauration locale de l'ancre UTC perdue — en contradiction
avec la règle de mise à jour en place sans perte de données. Les clés,
elles, ne dépendent pas des épingles (elles n'entrent que dans l'AAD) :
chaque store déclare donc les anciennes liaisons comme sources de
migration — lecture unique sous l'ancienne liaison, re-scellement
immédiat des octets authentiques exacts sous la liaison courante (nouvel
emplacement et nouvelle clé pour les retraits Android, re-liaison du
même enregistrement Keychain sur iOS, nouvelle clé pour le reçu UTC).
Les anciennes épingles sont conservées dans `DevPilotProvisioning`
uniquement comme sources de migration locale : elles ne valident plus
aucun document d'autorité, toujours lus sous les seules épingles
courantes. Tests ajoutés : migration de l'historique engagé et du
sentinel vide (Android), re-liaison de l'enregistrement (iOS), contrat
des épingles legacy figé dans `PilotUtcAuthorityTest`. Le store UTC
Android n'a pas de double de test JVM (AndroidKeyStore) : sa migration
suit le même patron que les retraits et sera prouvée par la recette
physique (restauration locale de l'ancre sur l'installation existante).

**Correctif P2 (revue Codex, même lot).** La première forme de la
migration UTC remplaçait la clé principale avant l'écriture durable du
reçu migré : une interruption entre les deux perdait l'ancre locale. La
migration est désormais étagée (`PilotUtcStagedMigration`) : le reçu
migré est d'abord scellé durablement sous la liaison courante dans une
paire séparée (alias et fichier « staged »), puis seulement promu dans
la paire principale, la paire étagée étant supprimée en dernier. Toute
interruption se reprend à la lecture suivante — avant l'étage, la paire
héritée est intacte ; après l'étage, la promotion repart de la copie
étagée même si la clé principale a déjà été remplacée. L'ordre et la
reprise sont couverts par `PilotUtcStagedMigrationTest` (double en
mémoire reproduisant le remplacement de clé avant écriture) ; le store
lui-même reste sans double JVM (AndroidKeyStore/AtomicFile), limite
inchangée, preuve finale par la recette physique.

**Suite.** Le lot 3 (visite accessible, PR #1594) sera réaligné sur ce
correctif après son merge, puis re-recetté physiquement avec la surface
pilote restaurée.

**Pendant serveur et republication r2 (27/12/2026).** Le correctif
client ne suffisait pas : la vérification « Vérifier la disponibilité »
restait en échec générique sur le build 15523, serving pourtant rouvert
(epoch 6, DEC-021). Diagnostic prouvé le 27/12/2026 depuis le VPS :
catalogue en `appVersion=0.3.0` → **404**, en `appVersion=0.2.4` →
**401 + défi**. Deux verrous côté serveur : (a) le filtre
`OfflinePackDeviceAccess` compare la version demandée à
`generation.json` (`AppVersion` resté 0.2.4) ; (b) le manifeste signé r1
fige la compatibilité **0.2.0-0.2.99** (`PackManifestValidator`, règle
`app_version`), donc même le grant franchi, la lecture du manifeste
refusait 0.3.0.

Décision du propriétaire (27/12/2026, 18:40) : republication du pack en
**r2** avec compatibilité **0.3.0-0.9.99** (Android et iOS) — couvre
tout le pilote jusqu'à la 1.0, évite une republication à chaque train
(voir la note de décision
[18-decision-compatibilite-pack-030-099.md](18-decision-compatibilite-pack-030-099.md)).

Opération exécutée par script opérateur : une première version du
script a échoué sans effet durable (epoch écrite en chaîne par
concaténation JavaScript de `NumberLong` dans mongosh, API en boucle de
crash, état restauré intégralement par script de réparation) ; la
republication a ensuite réussi avec `apf-republication-r2-v2.sh`
(SHA-256 `9a85b7dd9228708a43ef4740b4bf315c3668f59ec5b33f29c638f97e92baa9b2`,
bascules à froid, API arrêtée). Empreinte de projection rejouée sur le
catalogue actuel : `27f4bb0762b1ae959bfcf074762095e5ebfe59caa2d5ea7c4fac7597f1bdb440`
(40 items, 0 zone, 64 points) ; nouvelle approbation r2 (séquence 2,
template r1 hormis révision, dates du jour et compatibilité),
expiration DEC-019 **inchangée au 2027-12-17** (validité 1 an de
l'approbation du parc ; la republication ne rouvre pas une année de
droits) ; `generation.json` `AppVersion` 0.2.4 → 0.3.0 ; publication r2
prouvée en base ; serving rouvert sur r2 (epoch 75) ; discrimination
finale vérifiée par le script : 0.3.0 → 401 + défi, 0.2.4 → 404.

Preuve physique S24 (27/12/2026 au soir, build 15523) : la copie r1
héritée, inutilisable en 0.3.0 (revérification locale rejetée, manifeste
borné 0.2.99), a été retirée ; r2 proposée, téléchargement confirmé et
installé (« Catalogue installé. ») ; résumé Moi ouvrable, visite et
carnet intacts (5 visites). Recette du lot 4 validée par le
propriétaire, PR #1596 mergée (merge `1e7ca0b1`).

**Leçon durable : tout bump de version mobile (même MINOR de train)
exige la vérification conjointe des trois épinglages** — matériel
client embarqué, `generation.json` serveur, plage de compatibilité du
manifeste publié ; si la version sort de la plage publiée, une
republication de pack est requise. Point ajouté à la grille de recette
du train (avec « surface pilote présente » acquis au lot 4).

## Périmètre et suites

Le lot 1 pose les **fondations** : chaque écran existant hérite
immédiatement de la palette, des rayons, de la typographie et de la
navigation pilule, sans habillage propre. Les lots suivants du train
habillent les écrans un par un (Accueil, Explorer, fiche parc — hero
photo/dégradé —, visite et journal, carnet, Moi), avec recette physique
du propriétaire à chaque lot visible. Aucune fonction nouvelle, aucun
écran placeholder : seuls les écrans réels sont habillés.

**Clôture du train (27/12/2026)** : les 4 lots sont fusionnés et
recettés, le train 0.3 est clos. La suite est le **train V1**
([02-android-v1.md](02-android-v1.md) : catalogue public en ligne
d'abord, distribution publique des packs, puis photos dans les packs),
ouvert avec les exigences de robustesse issues de l'incident serving
du 27/12/2026 et le lot « installation express » décidé le même jour.
