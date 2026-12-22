# Politique de versioning site et mobile

Date : 2026-12-22. Décision du propriétaire, validée le 22 décembre 2026.
Cette politique est la référence durable pour choisir le niveau d'incrément de version
(MAJOR / MINOR / PATCH) de chaque produit. `AGENTS.md` y renvoie et en résume les règles
opératoires ; en cas d'écart, ce document fait foi pour le niveau d'incrément.

## Contexte

Les mécanismes existants sont conservés : deux manifestes indépendants
(`FRONT/AmusementPark/release-version.json` pour le Web, `MOBILE/release-version.json`
pour le mobile), tags site sans préfixe créés par le workflow `production.yml` sur le
commit mergé, tags `mobile/android/v…` et `mobile/ios/v…` uniquement sur release
plateforme autorisée, garde anti-tag-existant du workflow. Il manquait la grille de
décision du niveau d'incrément : depuis la 6.0.0 (18/10/2026), le site a enchaîné
109 incréments PATCH, y compris pour des fonctionnalités entières, alors que
l'historique antérieur utilisait le MINOR par fonctionnalité et le MAJOR par jalon.
Cette politique rétablit la grille. Aucun renumérotage du passé : les tags et
l'historique publiés restent tels quels.

## Principes

1. **SemVer adapté, un schéma par produit, des numéros indépendants.** Le site et le
   mobile livrent à des rythmes et par des canaux différents ; leurs numéros ne sont
   pas alignés. Le lien entre les deux se fait par les libellés de jalon dans les
   historiques, pas par le numéro.
2. **Le niveau se décide avant le premier push**, jamais pendant : il est écrit dans
   la description de la PR avec sa justification en une ligne (voir « Qui décide »).
3. **Le numéro raconte l'ampleur pour l'utilisateur du produit**, pas le nombre de
   PR : une PR = un bump au plus ; un lot livré en plusieurs PR n'augmente qu'une
   fois, à la PR qui le rend visible ou disponible.
4. **Pas de code livré, pas de bump** : documentation, données et outillage sans
   effet sur le produit livré n'ont pas de numéro de version.
5. Les compteurs techniques (`androidVersionCode`, `iosBuildNumber`, codes du ledger
   de distribution Dev) restent monotones et découplés de la version marketing : ils
   ne se négocient jamais.

## Grille site (Web/API, `FRONT/AmusementPark/release-version.json`)

| Niveau | Quand |
|---|---|
| **MAJOR** (X.0.0) | Rupture : refonte d'identité visuelle globale, changement de contrat API public incompatible, suppression de routes publiques, migration qui change l'expérience ou les URL de façon visible pour tous. Précédent qui fait foi : 6.0.0 « expérience visuelle repensée Playground » (18/10/2026). Le MAJOR reste rare et signifiant : pas de saut de rattrapage comptable. |
| **MINOR** (X.Y.0) | Fonctionnalité nouvelle ou évolution majeure d'une surface existante, visible par les visiteurs ou changeant le comportement d'indexation/découverte : nouvelle page ou famille de pages, nouveau système (hero immersif, paliers responsive), lot SEO qui change la surface indexable ou les signaux envoyés aux moteurs, nouvelle capacité API consommée par le front ou le mobile, nouvelle capacité d'administration (libellé d'historique générique). |
| **PATCH** (X.Y.Z) | Correctif, polish, ajustement sans fonctionnalité nouvelle : bug, contraste, espacement, recadrage, performance interne, robustesse de déploiement, libellé. |

Arbitrages site :

- Un lot qui mélange correctif et fonctionnalité prend le niveau de la fonctionnalité.
- Un correctif qui débloque une surface entière jusque-là cassée se juge à l'effet
  visible, pas à l'intention ; la justification écrite dans la PR tranche.
- SEO : MINOR si le lot change la surface indexable ou les signaux envoyés aux
  moteurs (seuils, sitemaps, noindex) ; PATCH si c'est un ajustement interne sans
  effet sur les URL exposées.
- Admin-only : même grille, libellés d'historique génériques.

## Grille mobile (`MOBILE/release-version.json`)

| Niveau | Quand |
|---|---|
| **1.0.0** | Première publication publique (store ou diffusion publique officielle) de l'application publique `fun.amusementparks`. C'est le seul MAJOR avant publication ; ensuite, MAJOR = rupture (nouvelle identité, abandon d'une plateforme, migration de données locale incompatible). |
| **MINOR** (0.X.0) | Un train fonctionnel ou un jalon produit : nouvelle destination, nouveau système (packs offline, visite, passeport), refonte graphique. |
| **PATCH** (0.X.Y) | Correctif ou ajustement dans le train courant, candidat de recette qui corrige le précédent sans fonctionnalité nouvelle. |

Application immédiate : le train pilote terrain en cours est le train **0.3.0** (il
passe en 0.3.0 à sa prochaine PR code qui touche la version marketing), la refonte
graphique mobile ouvrira **0.4.0** si elle précède la publication, et la publication
de la V1 publique = **1.0.0**.

Règles mobiles conservées : `androidVersionCode` et `iosBuildNumber` du manifeste
sont les baselines de release, incrémentées avant chaque distribution
store/distribuable (les deux quand la release est commune) ; le ledger Dev et ses
codes restent un mécanisme d'allocation interne, jamais réutilisés ; tags
`mobile/android/v…` / `mobile/ios/v…` uniquement sur release autorisée par le
propriétaire ; une PR mobile-only ne touche jamais à la version Web, et
réciproquement.

## Règles par type de PR

| Type de PR | Site | Mobile | Tag / déploiement |
|---|---|---|---|
| Code FRONT et/ou API (fonctionnalité) | MINOR (ou MAJOR si rupture) | — | Tag site au merge, déploiement VPS |
| Code FRONT/API (correctif) | PATCH | — | idem |
| Code mobile seul | aucun bump | Grille mobile (au plus un bump marketing par train/jalon ; les PR intermédiaires d'un train ne bumpent la marketing que si elles ouvrent un jalon) | Pas de tag Web, pas de déploiement VPS ; candidat Dev selon le circuit existant |
| Mixte Web + mobile | Grille site | Grille mobile | Les deux politiques |
| Documentation seule | **aucun bump** | **aucun bump** | Aucun tag, aucun déploiement |
| Données seules (park data editor, backlog, intégrations) | aucun bump | — | Aucun |
| Workflow CI/outillage sans effet sur le produit livré ni sur le déploiement | aucun bump | aucun bump | — |
| Workflow ou configuration de déploiement/production (`production.yml` hors exceptions mobile déjà codifiées, `deploy/`, Docker runtime) | PATCH technique | — | Tag site au merge |
| Sécurité : correctif code | selon l'effet (PATCH par défaut, MINOR si le comportement visible change) | idem mobile | Libellé d'historique générique si le détail est sensible |

Les exceptions déjà codifiées (workflows mobiles dédiés nommés dans `AGENTS.md`,
transitions de classificateur épinglées) restent inchangées.

## Qui décide, et quand

1. L'auteur de la PR propose le niveau dans la description de PR, en une ligne :
   « Version : 6.1.0 (MINOR — nouvelle surface : hero partagé) », ou « Version :
   aucun bump (documentation seule) ». Pas de ligne version = PR non prête.
2. Le niveau est figé avant le premier push du lot : c'est à ce moment que le numéro
   est réservé (voir « Collisions »), pour éviter les renumérotations tardives.
3. Le propriétaire valide le niveau avec le feu vert de push ; en cas de désaccord,
   son niveau l'emporte.
4. La revue vérifie la cohérence niveau/diff : un diff de fonctionnalité avec un
   PATCH annoncé est un finding légitime, et inversement.

## Collisions entre lots parallèles

1. Base de calcul : toujours la version de `origin/master` au moment du push, plus
   les numéros déjà revendiqués par les PR ouvertes.
2. Réservation : le numéro visé est écrit dans le titre ou la description de la PR
   dès sa création. Une PR ouverte avec un numéro revendiqué le possède ; un lot qui
   arrive ensuite prend le numéro libre suivant du même niveau (si 6.1.0 est
   revendiqué, le lot MINOR suivant vise 6.2.0 et le PATCH suivant 6.0.110 ; au merge
   du MINOR, les PATCH en vol se recalculent sur la nouvelle base).
3. Au réalignement : si master a bougé, le numéro est recalculé et l'entrée
   d'historique déplacée, jamais dupliquée. Le workflow bloque de toute façon un
   tag déjà existant (garde-fou conservé).
4. Mobile : même logique sur `MOBILE/release-version.json` ; les codes Dev du ledger
   ne peuvent pas collisionner par construction.

## Point de départ

1. Cette politique s'applique dès la première PR code qui suit son instauration.
2. Le premier lot site de niveau MINOR qui suit l'instauration ouvre la **6.1.0**,
   ce qui solde l'ère « tout-PATCH » (6.0.79 → 6.0.109) sans réécrire l'histoire.
   Pas de 7.0.0 de rattrapage : le prochain MAJOR site se gagnera sur une vraie
   rupture (V1 publique, refonte d'identité).
3. Mobile : 0.3.0 pour le train pilote terrain en cours, 0.4.0 pour la refonte
   graphique si elle précède la publication, 1.0.0 à la première publication
   publique.

## Ce que cette politique ne change pas

- Les deux manifestes et leurs formats, les tags sans préfixe pour le site, les tags
  `mobile/…` pour le mobile, la garde anti-tag-existant du workflow `production.yml`.
- Le circuit APF Dev (ledger, certificat, distribution automatique encadrée).
- L'historique publié des versions et la page `/versions` alimentée par `history`.
- La règle « base = `origin/master` » et l'interdiction de bumper depuis une branche
  locale.
