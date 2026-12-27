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

## Périmètre et suites

Le lot 1 pose les **fondations** : chaque écran existant hérite
immédiatement de la palette, des rayons, de la typographie et de la
navigation pilule, sans habillage propre. Les lots suivants du train
habillent les écrans un par un (Accueil, Explorer, fiche parc — hero
photo/dégradé —, visite et journal, carnet, Moi), avec recette physique
du propriétaire à chaque lot visible. Aucune fonction nouvelle, aucun
écran placeholder : seuls les écrans réels sont habillés.
