# M19.1 - Inventaire des routes publiques indexables

## Regle generale

Une route est indexable uniquement si elle expose du contenu public utile a un moteur de recherche. Les routes d'administration, de compte, d'authentification, d'erreur et les routes techniques restent en `noindex` ou sont exclues de `robots.txt` quand c'est pertinent.

## Routes publiques indexables

| Route | Statut | Justification |
|---|---|---|
| `/:lang/home` | `index,follow` | Page d'accueil publique. |
| `/:lang/parks` | `index,follow` | Liste publique des parcs visibles. |
| `/:lang/rankings` | `index,follow` | Classements publics alimentes par les notes visiteurs. |
| `/:lang/about` | `index,follow` | Page publique de presentation du projet. |
| `/:lang/contact` | `index,follow` | Page publique de contact. |
| `/:lang/versions` | `index,follow` | Historique public des versions. |
| `/:lang/privacy` | `index,follow` | Page legale publique utile et accessible. |
| `/:lang/park/:id/:slug` | `index,follow` | Detail d'un parc public visible. |
| `/:lang/park/:id/:slug/images` | `noindex,follow` | Galerie publique du parc, toujours en noindex : elle duplique la fiche parc. Les images restent decouvrables via la fiche ; la page reste accessible et maillee, hors sitemap, sans alternates hreflang ni JSON-LD, canonical sur elle-meme, jamais 404. |
| `/:lang/park/:id/:slug/videos` | `index,follow` | Galerie vidéo publique du parc à partir de deux vidéos publiées. |
| `/:lang/park/:id/:slug/videos/:videoId/:videoSlug` | `index,follow` | Detail public d'une video publiee de parc. |
| `/:lang/park/:id/:slug/map` | `noindex,follow` | Carte publique du parc, toujours en noindex : page-outil sans intention de recherche autonome, qu'elle affiche des reperes interactifs ou des plans officiels. La carte reste presente sur la fiche parc ; la page reste accessible, hors sitemap, sans alternates hreflang ni JSON-LD, jamais 404. |
| `/:lang/park/:id/:slug/zones` | `index,follow` | Vue publique à partir de deux zones visibles contenant des éléments publics. |
| `/:lang/park/:id/:slug/zone/:zoneId/:zoneSlug` | `index,follow` | Detail public d'une zone visible qui contient des elements publics. |
| `/:lang/park/:id/:slug/weather` | `index,follow` | Meteo publique du parc quand au moins un jour de prevision est reellement disponible. Meme predicat des deux cotes : le front indexe si l'endpoint de prevision retourne au moins un jour, le sitemap inclut la page si le meme calcul (dernier snapshot de prevision, date locale du parc, fenetre de sept jours) retourne au moins un jour. Sans prevision : `noindex,follow`, hors sitemap, sans alternates hreflang ni JSON-LD, jamais 404. |
| `/:lang/park/:id/:slug/opening-hours` | `index,follow` | Horaires publics quand des jours d'ouverture sont disponibles. |
| `/:lang/park/:id/:slug/pricing` | `index,follow` | Tarifs publics quand au moins une offre est disponible. |
| `/:lang/park/:id/:slug/comments` | `index,follow` | Discussion publique quand au moins un commentaire est visible. |
| `/:lang/park/:id/:slug/items` | `noindex,follow` | Exploration publique des elements du parc, toujours en noindex : elle duplique la fiche parc et les zones. La page reste accessible et maillee, hors sitemap, sans alternates hreflang ni JSON-LD, jamais 404. |
| `/:lang/park/:id/:slug/item/:itemId/:itemSlug` | `index,follow` sous seuil de valeur, sinon `noindex,follow` | Detail public d'un element visible. Indexable uniquement si la categorie est `Attraction`, `Show` ou `Animal`, si l'element est publiable (`IsPublishable`), si sa description dans la langue exacte de la page atteint 300 caracteres apres normalisation (entites HTML decodees, balises retirees, espaces collapses) et s'il a une photo publiee ou des caracteristiques techniques structurees (fabricant, modele, materiau, assise, lancement, retenue, duree, capacite, hauteur, longueur, vitesse, chute, inversions, trains, vehicules, places). Un element ferme definitivement ou `NotRelevant` est exclu ; un element retire (`Removed`) reste eligible. Hors seuil : `noindex,follow`, hors sitemap, sans alternates hreflang ni JSON-LD, canonical sur elle-meme, jamais 404. Les alternates d'une fiche indexable sont limites aux langues indexables, `x-default` sur l'anglais s'il est indexable, sinon sur la premiere langue indexable. |
| `/:lang/park/:id/:slug/item/:itemId/:itemSlug/images` | `noindex,follow` | Galerie publique d'un élément visible, toujours en noindex : elle duplique la fiche element. Les images restent decouvrables via la fiche ; la page reste accessible, hors sitemap, sans alternates hreflang ni JSON-LD, jamais 404. |
| `/:lang/park/:id/:slug/item/:itemId/:itemSlug/videos` | `index,follow` | Galerie vidéo publique d'un élément visible à partir de deux vidéos publiées. |
| `/:lang/park/:id/:slug/item/:itemId/:itemSlug/videos/:videoId/:videoSlug` | `index,follow` | Detail public d'une video publiee d'element visible. |
| `/:lang/park/:id/:slug/item/:itemId/:itemSlug/comments` | `index,follow` | Discussion publique quand au moins un commentaire est visible. |
| Routes publiques `history` | `index,follow` | Chronologie publique d'un parc, d'un element ou d'une attraction autonome quand au moins deux evenements sont visibles. |
| `/:lang/park-operator/:id/:slug` | `index,follow` | Reference publique d'exploitant. |
| `/:lang/park-founder/:id/:slug` | `index,follow` | Reference publique de fondateur. |
| `/:lang/park-manufacturer/:id/:slug` | `index,follow` | Reference publique de constructeur. |

Langues servies : `en`, `fr`, `es`, `de`, `it`, `pl`, `nl`, `pt`.

## Regles d'inclusion sitemap

| Type d'URL | Regle |
|---|---|
| Pages statiques | Une URL par langue supportee pour `home`, `parks`, `rankings`, `about`, `contact`, `versions` et `privacy`. |
| Parcs | Le parc doit avoir un `id`, un nom, `IsVisible = true` et un statut admin different de `NotRelevant`. |
| Park items | L'element doit avoir un `id`, un `parkId`, un nom, `IsVisible = true`, un statut admin different de `NotRelevant`, et son parc parent doit respecter les regles publiques des parcs. En plus, par langue emise, il doit passer le seuil de valeur de la fiche element ci-dessus (categorie experience, publiable, description de la langue >= 300 caracteres normalises, photo publiee ou caracteristiques techniques). Le meme predicat gouverne le sitemap, les balises robots/hreflang du front et les soumissions IndexNow des URL de fiche element : aucune resoumission de masse des URL retirees, seule l'ancienne URL d'un element qui sort du seuil est soumise une fois lors de son edition. Compteurs attendus a la premiere regeneration apres deploiement : environ 13 550 URL par langue avant, environ 5 678 par langue apres (mesure du 18 decembre 2026 : 5 613 en polonais a 5 768 en francais, 45 421 au total). |
| Listes d'éléments | Jamais incluse : la page `items` est en noindex complet (voir plus haut). |
| Cartes | Jamais incluse : la page `map` est en noindex complet (voir plus haut). |
| Zones | La page `zones` exige au moins deux zones publiques ; chaque détail de zone exige au moins un park item public. |
| Images | Jamais incluses : les galeries de parc et d'element sont en noindex complet (voir plus haut). |
| Météo | La page `weather` d'un parc n'est incluse que si le parc est ouvert aux visiteurs, possede des coordonnees exploitables et dispose d'au moins un jour de prevision reel, calcule comme le handler public de prevision (dernier snapshot de prevision, date locale du parc, fenetre de sept jours). Meme predicat cote front, sur les jours retournes par l'endpoint de prevision. |
| Vidéos | Les galeries sont incluses à partir de deux vidéos publiées ; les détails restent filtrés par langue quand une vidéo déclare des langues. |
| Historiques | Une chronologie est incluse seulement si sa vue canonique expose au moins deux evenements publics. |
| References | Les exploitants et constructeurs `NotRelevant` sont exclus ; les fondateurs publics avec `id` et nom sont inclus. |

## Routes publiques non indexables

| Route | Statut | Justification |
|---|---|---|
| `/:lang/park/:id/:slug/items?*` | `noindex,follow` | Combinaisons de filtres items non validees comme pages SEO autonomes. |
| `/:lang/park/:id/:slug/zones?*` | `noindex,follow` | Combinaisons de filtres zones non validees comme pages SEO autonomes. |
| `/:lang/park/:id/:slug/zone/:zoneId/:zoneSlug?*` | `noindex,follow` | Variante filtree d'une zone publique. |
| `/:lang/park/:id/:slug/map?*` | `noindex,follow` | Variante filtrée ou paramétrée de la carte publique. |
| `/:lang/park/:id/:slug/images?*` | `noindex,follow` | Combinaisons de filtres images non validees comme pages SEO autonomes. |
| `/:lang/park/:id/:slug/videos?*` | `noindex,follow` | Combinaisons de filtres videos non validees comme pages SEO autonomes. |
| `/:lang/park/:id/:slug/weather?*` | `noindex,follow` | Variante filtree ou parametree de la meteo publique. |
| `/:lang/park/:id/:slug/opening-hours?*` | `noindex,follow` | Variante paramétrée des horaires publics. |
| `/:lang/park/:id/:slug/pricing?*` | `noindex,follow` | Variante paramétrée des tarifs publics. |
| Routes publiques `comments` vides ou avec une query string | `noindex,follow` | Discussion sans contenu ou variante paramétrée sans valeur SEO autonome. |
| `/:lang/park/:id/:slug/item/:itemId/:itemSlug/images?*` | `noindex,follow` | Combinaisons de filtres images non validees comme pages SEO autonomes. |
| `/:lang/park/:id/:slug/item/:itemId/:itemSlug/videos?*` | `noindex,follow` | Combinaisons de filtres videos non validees comme pages SEO autonomes. |
| Routes publiques `history` avec moins de deux evenements ou une query string | `noindex,follow` | Chronologie trop legere ou variante parametree sans valeur SEO autonome. |
| Collections sous leur seuil de valeur | `noindex,follow` | Moins de deux vidéos ou zones. Les galeries d'images, la carte et la liste d'éléments sont en noindex complet, sans condition de seuil. |
| Fiche element hors seuil de valeur | `noindex,follow` | Categorie restaurant, boutique, service, transport, hotel ou autre, element non publiable, description de la langue sous 300 caracteres normalises, ni photo ni caracteristiques techniques, element ferme definitivement ou `NotRelevant`, ou query string. La page reste accessible et maillee, sans alternates hreflang ni JSON-LD. |
| Météo, horaires ou tarifs sans donnée publique | `noindex,follow` | Sous-page utile à la navigation mais sans contenu autonome exploitable. |
| `/:lang/not-found` | `noindex,follow` | Page 404 publique. |
| route wildcard publique | `noindex,follow` | Affiche la vraie page 404 publique. |

## Routes privees / techniques non indexables

| Route | Statut | Justification |
|---|---|---|
| `/:lang/admin/**` | `noindex,nofollow` | Back-office prive. |
| `/:lang/profile` | `noindex,nofollow` | Compte utilisateur prive. |
| `/:lang/confirm-account` | `noindex,nofollow` | Parcours auth/email. |
| `/:lang/forgot-password` | `noindex,nofollow` | Parcours auth/email. |
| `/:lang/reset-password` | `noindex,nofollow` | Parcours auth/email. |
| `/api/images/**` | `Allow` dans `robots.txt` | Images publiques utilisées par les pages indexables. |
| `/api/**` | `Disallow` dans `robots.txt` | API technique consommée par le front, hors images publiques. |
| `/robots.txt` | Non applicable | Fichier technique public. |
| `/sitemap.xml` | Non applicable | Sitemap index public, proxifie vers l'API. |
| `/sitemaps/*.xml` | Non applicable | Sections techniques du sitemap, proxifiees vers l'API. |

## Validation attendue

- Les pages publiques indexables recoivent `title`, `description`, `canonical`, `robots=index,follow` et des alternates `hreflang`.
- Les pages publiques indexables dynamiques doivent etre rendues en SSR sur cache miss pour eviter que les robots ne voient uniquement le shell `<app-root>`.
- Les pages privees recoivent `robots=noindex,nofollow`.
- La page 404 publique recoit `robots=noindex,follow`.
- `robots.txt` reference `/sitemap.xml`, autorise `/api/images/` et exclut le reste de `/api/`, admin et compte/auth.

## Deploiement du lot collections et meteo

Apres le deploiement du front et de l'API, le snapshot statique du sitemap doit etre regenere manuellement (`POST admin/seo/sitemaps/generate`), comme pour le lot precedent ; entre le deploiement et cette regeneration, l'ancien snapshot liste encore les galeries, cartes et listes passees en `noindex`. Aucune resoumission IndexNow de masse des URL retirees : les moteurs recrawleront et constateront le `noindex`, et le resolver IndexNow n'emet plus ces URL lors des editions.

Compteurs attendus a la regeneration, calcules depuis la mesure du 18 decembre 2026 et l'etat reel apres le lot fiches elements (104 078 URL au total, 184 sections) :

| Famille | Avant (par langue) | Apres (par langue) |
|---|---|---|
| Images de parcs | 321 | 0 |
| Images d'elements | 1 307 | 0 |
| Cartes de parcs | 208 | 0 |
| Listes d'elements | 321 | 0 |
| Meteo | 287 | environ 287 (parcs avec prevision reelle au moment de la generation ; mesure : 60/60 echantillonnes avec prevision, borne basse environ 270) |
| Total general | 104 078 (8 langues) | environ 86 800 (8 langues), selon la meteo conservee |

Cas residuel connu, deja present au lot precedent et non corrige ici : le handler `GetPublicSitemapSeedQueryHandler`, sans consommateur identifie, construit encore ses URL selon les anciennes regles (galeries, carte, meteo sans condition de prevision).

## Deploiement du seuil de valeur des fiches elements

Apres le deploiement du front et de l'API, le snapshot statique du sitemap doit etre regenere manuellement (`POST admin/seo/sitemaps/generate`) pour aligner le sitemap sur les nouvelles balises robots ; entre le deploiement et cette regeneration, une courte fenetre de divergence subsiste pendant laquelle l'ancien snapshot liste encore des fiches passees en `noindex`. Verifier apres regeneration les compteurs par section et par langue (park-items : environ 13 550 avant, environ 5 678 apres par langue). Cas residuel connu : si le parc parent d'une fiche n'est pas decouvrable publiquement, la fiche est absente du sitemap mais le front peut encore l'emettre en `index,follow` si elle passe le seuil ; ce cas n'est pas corrige par ce lot.

## Extensions image et video des sitemaps

Les pages galeries restent en `noindex` et hors sitemap (voir plus haut) : ce sont les fiches elles-memes qui portent leurs images vers Google Images et Bing Images, via l'extension image du protocole sitemap (`image:image`, namespace `http://www.google.com/schemas/sitemap-image/1.1`, declare sur le `urlset` uniquement quand au moins une URL du fichier porte des images).

| Page porteuse | Images rattachees |
|---|---|
| Fiche parc (`/:lang/park/:id/:slug`) | Images publiees du parc, categories `Park` et `Logo`, proprietaire `Park`. |
| Fiche element indexable (meme predicat de valeur que l'inclusion de l'URL) | Images publiees de l'element, categorie `ParkItem`, proprietaire `ParkItem`. |

Aucune extension n'est emise sur une URL hors sitemap ou sur une sous-page (meteo, horaires, tarifs, listes, galeries). Regles de contenu, sans aucun remplissage invente :

- `image:loc` : URL publique stable du binaire, `/api/images/binary/{id}` (deja autorisee par `robots.txt`).
- `image:caption` : legende localisee de l'image dans la langue exacte de la page ; a defaut, texte alternatif localise. Jamais le nom de fichier ni la description technique de l'image.
- `image:title` : texte alternatif localise, seulement s'il differe de la legende retenue.
- `image:geo_location` : point GPS reel de l'image, sauf le point sentinelle (0, 0).

Le decoupage en fichiers de 1 000 URL est inchange ; le re-decoupage a la volee conserve la declaration du namespace image. Limites protocole (50 000 URL et 50 Mio par fichier) tres loin d'etre atteintes : mesure du 19 decembre 2026, un fichier `park-items` de 1 000 URL pese 277 Kio avant extension et environ 450 Kio apres.

Extension video : **non emise a ce stade**. Les videos publiques existent (9 videos publiees, pages de lecture dediees deja au sitemap) avec titres localises dans les 8 langues, miniatures et URL d'integration, mais **aucune description** (ni simple ni localisee), alors que `video:description` est un champ requis de l'extension video Google. Conception prete a activer des que les descriptions reelles sont saisies : `video:video` sur l'URL de la page de lecture, `video:player_loc` = URL d'integration, `video:thumbnail_loc` = miniature (ou binaire public de l'image miniature), `video:title` et `video:description` localises dans la langue de la page, `video:duration` et `video:publication_date` quand ils existent. Aucune description ne doit etre generee depuis le titre.

## Deploiement du lot extensions medias des sitemaps

Apres le deploiement de l'API, le snapshot statique du sitemap doit etre regenere manuellement (`POST admin/seo/sitemaps/generate`) ; entre le deploiement et cette regeneration, l'ancien snapshot ne porte aucune extension image. Aucun compteur d'URL ne change : seules les fiches deja presentes gagnent des entrees `image:image`.

Compteurs attendus a la regeneration, mesures le 19 decembre 2026 sur l'API publique (echantillons : 40 parcs, 60 fiches elements) :

| Famille | Images par fiche (mesure) | Entrees image estimees |
|---|---|---|
| Fiches parcs | moyenne 4,6 photos (mediane 5, max 10), plus le logo quand il existe, soit environ 5,5 par fiche | environ 14 000 (326 fiches x 8 langues) |
| Fiches elements indexables | moyenne 1,22 (mediane 1, max 4, 20 % sans image) | environ 55 000 (44 830 URL) |
| Total | | environ 69 000 entrees `image:image`, soit environ +10 Mio sur l'ensemble du snapshot |
