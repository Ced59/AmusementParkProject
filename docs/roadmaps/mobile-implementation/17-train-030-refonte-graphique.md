# Train 0.3 — refonte graphique (mobile)

> Ouvert le 27 décembre 2026, après la clôture du pilote (Gate P franchie,
> GO du propriétaire le 27/12/2026, voir [le rapport de Gate P](15-imp-034-rapport-gate-p.md)).
> Décision D-034-3 : le train de la refonte graphique porte la version
> mobile **0.3** ; le bump est appliqué par son premier lot.
> Direction validée par le propriétaire le 27/12/2026 sur maquettes
> (Space « Maquettes design mobile — Amusement Parks Fun », 6 écrans réels,
> clair + sombre) : cohérence avec la nouvelle identité « fun » du site.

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

Préparation locale terminée, en attente du push unique du lot. Version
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

## Périmètre et suites

Le lot 1 pose les **fondations** : chaque écran existant hérite
immédiatement de la palette, des rayons, de la typographie et de la
navigation pilule, sans habillage propre. Les lots suivants du train
habillent les écrans un par un (Accueil, Explorer, fiche parc — hero
photo/dégradé —, visite et journal, carnet, Moi), avec recette physique
du propriétaire à chaque lot visible. Aucune fonction nouvelle, aucun
écran placeholder : seuls les écrans réels sont habillés.
