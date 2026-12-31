# Styles

Ce dossier porte le socle visuel centralisé du design « fun » (design v2).

## Ordre de responsabilité

1. `_design-tokens.scss` : constantes neutres du système (police mono, espacements, transitions, métriques de layout) et mattes fonctionnelles des logos.
2. `_tokens.scss` : déclarations `@font-face` des polices auto-hébergées.
3. `_theme-dark.scss` / `_theme-light.scss` : sélection du thème (`color-scheme` selon la classe portée par `body`).
4. `_design-v2.scss` : fondations du design « fun » (jetons `--v2-*` : palette, typographies, rayons, ombres, palette catégorielle et encres texte) et habillages des surfaces migrées. Chargé en dernier.
5. `_base.scss` / `_layout.scss` / `_typography.scss` : socle transversal.
6. `_navigation.scss`, `_buttons.scss`, `_chips.scss`, `_surfaces.scss`, `_cards.scss`, `_forms.scss`, `_maps.scss`, `_states.scss` : primitives design réutilisables.
7. `_admin-skin.scss` : déclinaison admin dense, définie directement sur les jetons `--v2-*`, sans polluer le public.
8. `_ui-primitives.scss` : adaptations des composants UI internes.

## Règle de migration

Les anciennes familles de jetons du design précédent (`--app-*`, `--ap-*`, `--c-*`, `--font-heading`, `--radius-*`, `--shadow-*`, jetons nus de thème) ont été migrées vers les jetons `--v2-*` puis supprimées en 7.4.0 ; le gate design (`tools/quality/design-preview.test.mjs`) échoue si l'une d'elles réapparaît sous `src/`.
Une page consomme les tokens/primitives, puis ne garde localement que le placement strictement spécifique.

- `_footer.scss` : footer public global, partagé par les layouts publics/account.
