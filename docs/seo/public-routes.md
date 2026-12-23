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
| `/:lang/park/:id/:slug/zones` | `index,follow` sous seuil de valeur, sinon `noindex,follow` | Vue publique des zones du parc. Indexable uniquement si le parc compte au moins deux zones elles-memes indexables dans la langue de la page (voir le seuil du detail de zone). Meme predicat des deux cotes : le front compte les zones indexables de la langue affichee, le sitemap n'emet l'URL de liste que dans les langues ou au moins deux zones passent le seuil. Hors seuil : `noindex,follow`, hors sitemap, sans alternates hreflang ni JSON-LD, jamais 404. |
| `/:lang/park/:id/:slug/zone/:zoneId/:zoneSlug` | `index,follow` sous seuil de valeur, sinon `noindex,follow` | Detail public d'une zone visible. Indexable uniquement si la zone regroupe au moins cinq elements publics et si sa description dans la langue exacte de la page atteint 300 caracteres apres normalisation (meme normalisation que les fiches elements). Meme predicat des deux cotes : le front mesure la description brute de la langue affichee et le nombre d'elements publics de la zone, le sitemap applique le meme calcul par langue. Hors seuil : `noindex,follow`, hors sitemap, sans alternates hreflang ni JSON-LD, jamais 404. |
| `/:lang/park/:id/:slug/weather` | `index,follow` | Meteo publique du parc quand au moins un jour de prevision est reellement disponible. Meme predicat des deux cotes : le front indexe si l'endpoint de prevision retourne au moins un jour, le sitemap inclut la page si le meme calcul (dernier snapshot de prevision, date locale du parc, fenetre de sept jours) retourne au moins un jour. Sans prevision : `noindex,follow`, hors sitemap, sans alternates hreflang ni JSON-LD, jamais 404. |
| `/:lang/park/:id/:slug/opening-hours` | `index,follow` | Horaires publics des que le parc a des donnees d'horaires (regles regulieres, regles hebdomadaires ou exceptions de dates). Aucune fenetre de jours futurs : pas de yo-yo saisonnier entre noindex hivernal et reindexation printaniere (arbitrage du 19 decembre 2026). Meme predicat des deux cotes : le front deduit l'existence de donnees du calendrier charge (premiere date calculee ou regles hebdomadaires), le sitemap utilise le resume d'horaires du parc. Sans donnee : `noindex,follow`, hors sitemap, sans alternates hreflang ni JSON-LD, jamais 404. |
| `/:lang/park/:id/:slug/pricing` | `index,follow` | Tarifs publics quand au moins une offre est disponible. |
| `/:lang/park/:id/:slug/comments` | `index,follow` sous seuil de valeur, sinon `noindex,follow` | Discussion publique a partir de trois commentaires visibles. En dessous : `noindex,follow`, sans alternates hreflang ni JSON-LD, jamais 404. Les pages de discussion ne sont pas emises au sitemap. |
| `/:lang/park/:id/:slug/items` | `noindex,follow` | Exploration publique des elements du parc, toujours en noindex : elle duplique la fiche parc et les zones. La page reste accessible et maillee, hors sitemap, sans alternates hreflang ni JSON-LD, jamais 404. |
| `/:lang/park/:id/:slug/item/:itemId/:itemSlug` | `index,follow` sous seuil de valeur, sinon `noindex,follow` | Detail public d'un element visible. Indexable uniquement si la categorie est `Attraction`, `Show` ou `Animal`, si l'element est publiable (`IsPublishable`), si sa description dans la langue exacte de la page atteint 300 caracteres apres normalisation (entites HTML decodees, balises retirees, espaces collapses) et s'il a une photo publiee ou des caracteristiques techniques structurees (fabricant, modele, materiau, assise, lancement, retenue, duree, capacite, hauteur, longueur, vitesse, chute, inversions, trains, vehicules, places). Un element ferme definitivement ou `NotRelevant` est exclu ; un element retire (`Removed`) reste eligible. Hors seuil : `noindex,follow`, hors sitemap, sans alternates hreflang ni JSON-LD, canonical sur elle-meme, jamais 404. Les alternates d'une fiche indexable sont limites aux langues indexables, `x-default` sur l'anglais s'il est indexable, sinon sur la premiere langue indexable. |
| `/:lang/park/:id/:slug/item/:itemId/:itemSlug/images` | `noindex,follow` | Galerie publique d'un élément visible, toujours en noindex : elle duplique la fiche element. Les images restent decouvrables via la fiche ; la page reste accessible, hors sitemap, sans alternates hreflang ni JSON-LD, jamais 404. |
| `/:lang/park/:id/:slug/item/:itemId/:itemSlug/videos` | `index,follow` | Galerie vidéo publique d'un élément visible à partir de deux vidéos publiées. |
| `/:lang/park/:id/:slug/item/:itemId/:itemSlug/videos/:videoId/:videoSlug` | `index,follow` | Detail public d'une video publiee d'element visible. |
| `/:lang/park/:id/:slug/item/:itemId/:itemSlug/comments` | `index,follow` sous seuil de valeur, sinon `noindex,follow` | Discussion publique d'un element a partir de trois commentaires visibles. En dessous : `noindex,follow`, sans alternates hreflang ni JSON-LD, jamais 404. |
| Routes publiques `history` | `index,follow` sous seuil de substance, sinon `noindex,follow` | Chronologie publique d'un parc, d'un element ou d'une attraction autonome. Pas de seuil sur le seul nombre d'evenements (arbitrage du 19 decembre 2026 : la mediane est de deux evenements, un seuil haut viderait la famille) : la qualification porte sur la substance ecrite. Indexable uniquement si au moins deux evenements sont visibles et si les resumes des evenements, cumules dans la langue exacte de la page, atteignent 300 caracteres apres normalisation (meme normalisation que les descriptions). Les evenements automatiques de cycle de vie n'ont aucun resume et ne qualifient donc jamais une chronologie a eux seuls. Meme predicat des deux cotes : l'API calcule les longueurs cumulees sur l'ensemble des evenements et les expose dans le contrat de la chronologie, le front les consomme sans recalculer ; le sitemap applique le meme calcul par langue. Hors substance : `noindex,follow`, hors sitemap, sans alternates hreflang ni JSON-LD, jamais 404. Les instantanes par annee-cle gardent leur propre porte d'eligibilite (decisions historiques), inchangee. |
| `/:lang/park-operator/:id/:slug` | `index,follow` sous seuil de valeur, sinon `noindex,follow` | Reference publique d'exploitant. Indexable uniquement si au moins trois parcs publiquement decouvrables y sont rattaches et si sa description dans la langue exacte de la page atteint 300 caracteres apres normalisation. Le compteur de parcs publics est expose par l'API dans le contrat de lecture par identifiant ; le front mesure la description brute de la langue affichee. Hors seuil : `noindex,follow`, hors sitemap, sans alternates hreflang ni JSON-LD, jamais 404. |
| `/:lang/park-founder/:id/:slug` | `index,follow` sous seuil de valeur, sinon `noindex,follow` | Reference publique de fondateur. Meme seuil que l'exploitant : au moins trois parcs publiquement decouvrables rattaches et biographie d'au moins 300 caracteres normalises dans la langue exacte de la page. Hors seuil : `noindex,follow`, hors sitemap, sans alternates hreflang ni JSON-LD, jamais 404. |
| `/:lang/park-manufacturer/:id/:slug` | `index,follow` sous seuil de valeur, sinon `noindex,follow` | Reference publique de constructeur. Meme seuil, avec les attractions publiques comme liens : au moins trois attractions rattachees et biographie d'au moins 300 caracteres normalises dans la langue exacte de la page. Hors seuil : `noindex,follow`, hors sitemap, sans alternates hreflang ni JSON-LD, jamais 404. |

Langues servies : `en`, `fr`, `es`, `de`, `it`, `pl`, `nl`, `pt`.

## Regles d'inclusion sitemap

| Type d'URL | Regle |
|---|---|
| Pages statiques | Une URL par langue supportee pour `home`, `parks`, `rankings`, `about`, `contact`, `versions` et `privacy`. |
| Parcs | Le parc doit avoir un `id`, un nom, `IsVisible = true` et un statut admin different de `NotRelevant`. |
| Park items | L'element doit avoir un `id`, un `parkId`, un nom, `IsVisible = true`, un statut admin different de `NotRelevant`, et son parc parent doit respecter les regles publiques des parcs. En plus, par langue emise, il doit passer le seuil de valeur de la fiche element ci-dessus (categorie experience, publiable, description de la langue >= 300 caracteres normalises, photo publiee ou caracteristiques techniques). Le meme predicat gouverne le sitemap, les balises robots/hreflang du front et les soumissions IndexNow des URL de fiche element : aucune resoumission de masse des URL retirees, seule l'ancienne URL d'un element qui sort du seuil est soumise une fois lors de son edition. Compteurs attendus a la premiere regeneration apres deploiement : environ 13 550 URL par langue avant, environ 5 678 par langue apres (mesure du 18 decembre 2026 : 5 613 en polonais a 5 768 en francais, 45 421 au total). |
| Listes d'éléments | Jamais incluse : la page `items` est en noindex complet (voir plus haut). |
| Cartes | Jamais incluse : la page `map` est en noindex complet (voir plus haut). |
| Zones | Par langue emise, chaque detail de zone exige au moins cinq park items publics rattaches et une description d'au moins 300 caracteres normalises dans cette langue ; la page `zones` n'est emise, par langue, que si au moins deux zones du parc sont indexables dans cette langue. Le meme predicat gouverne le sitemap, les balises robots/hreflang du front et les soumissions IndexNow des URL de zones (compteurs calcules depuis les elements publics du parc et les longueurs de description des zones). |
| Images | Jamais incluses : les galeries de parc et d'element sont en noindex complet (voir plus haut). |
| Météo | La page `weather` d'un parc n'est incluse que si le parc est ouvert aux visiteurs, possede des coordonnees exploitables et dispose d'au moins un jour de prevision reel, calcule comme le handler public de prevision (dernier snapshot de prevision, date locale du parc, fenetre de sept jours). Meme predicat cote front, sur les jours retournes par l'endpoint de prevision. |
| Vidéos | Les galeries sont incluses à partir de deux vidéos publiées ; les détails restent filtrés par langue quand une vidéo déclare des langues. |
| Historiques | Une chronologie est incluse, par langue emise, seulement si elle expose au moins deux evenements publics et si les resumes de ses evenements cumulent au moins 300 caracteres normalises dans cette langue. Pour un parc, le groupe d'evenements retenu est celui de la chronologie affichee : ses propres evenements s'il en a, sinon ceux de ses elements. Les instantanes par annee-cle gardent leur porte propre, inchangee. |
| References | Les exploitants et constructeurs `NotRelevant` sont exclus. Par langue emise, chaque reference exige en plus au moins trois liens publics (parcs publiquement decouvrables pour exploitants et fondateurs, attractions publiques pour constructeurs) et une description ou biographie d'au moins 300 caracteres normalises dans cette langue. |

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
| Routes publiques `comments` avec moins de trois commentaires ou une query string | `noindex,follow` | Discussion trop legere ou variante paramétrée sans valeur SEO autonome. |
| `/:lang/park/:id/:slug/item/:itemId/:itemSlug/images?*` | `noindex,follow` | Combinaisons de filtres images non validees comme pages SEO autonomes. |
| `/:lang/park/:id/:slug/item/:itemId/:itemSlug/videos?*` | `noindex,follow` | Combinaisons de filtres videos non validees comme pages SEO autonomes. |
| Routes publiques `history` avec moins de deux evenements, sans substance rédactionnelle (resumes cumules sous 300 caracteres dans la langue) ou avec une query string | `noindex,follow` | Chronologie trop legere, sans recit ecrit, ou variante parametree sans valeur SEO autonome. |
| Collections sous leur seuil de valeur | `noindex,follow` | Moins de deux vidéos, ou liste de zones avec moins de deux zones indexables dans la langue. Les galeries d'images, la carte et la liste d'éléments sont en noindex complet, sans condition de seuil. |
| Zone, reference ou discussion sous leur seuil de valeur | `noindex,follow` | Zone avec moins de cinq elements publics ou description de la langue sous 300 caracteres normalises ; reference avec moins de trois liens publics ou description/biographie de la langue sous 300 caracteres normalises ; discussion avec moins de trois commentaires. Les pages restent accessibles et maillees, sans alternates hreflang ni JSON-LD. |
| Fiche element hors seuil de valeur | `noindex,follow` | Categorie restaurant, boutique, service, transport, hotel ou autre, element non publiable, description de la langue sous 300 caracteres normalises, ni photo ni caracteristiques techniques, element ferme definitivement ou `NotRelevant`, ou query string. La page reste accessible et maillee, sans alternates hreflang ni JSON-LD. |
| Météo, horaires ou tarifs sans donnée publique | `noindex,follow` | Sous-page utile à la navigation mais sans contenu autonome exploitable. |
| `/:lang/not-found` | `noindex,follow` | Page 404 publique. |
| route wildcard publique | `noindex,follow` | Affiche la vraie page 404 publique. |
| `/:lang/park/:id/:slug/history/compare/:fromYear/:toYear` | `noindex,follow` (HTTP 200) | Page de comparaison historique reelle et rendue, mais sans valeur SEO autonome : sa meta `noindex,follow` fait foi et l'en-tete `X-Robots-Tag` dit la meme chose. Elle ne repond plus 404. |
| Segment de langue non supporte (`/:xx/...`, variantes de casse type `/:FR/...`) | HTTP 404, `noindex,follow` | Aucune page reelle sous ce prefixe : la page 404 publique est servie, jamais l'accueil anglais sous la mauvaise URL. |
| Slug d'entite incorrect (fiche parc, zone, element, video, article d'histoire, reference, attraction autonome et leurs sous-pages) | HTTP 301 vers l'URL canonique | Quand l'URL demandee a exactement la meme forme que l'URL canonique et ne differe que par un slug suivant un identifiant d'entite, le serveur repond une redirection permanente vers l'URL canonique au lieu d'un 200 duplique ; les parametres d'URL qui changent le contenu (mois/jour, pagination, filtres) sont conserves sur la destination, les parametres de suivi sont abandonnes. Tout ecart de structure (sous-page, annee, page differente) ne redirige pas : le canonical pointe alors volontairement vers une autre page. |

Precision sur les lignes `?*` du tableau : elles ne visent que les parametres qui changent reellement le contenu (filtres, tri, pagination non validee, options d'historique). Les parametres de suivi (`utm_*`, `fbclid`, `gclid` et les identifiants de clic equivalents) ne changent jamais le contenu : une URL qui ne porte que des parametres de suivi suit exactement la regle de la page sans query string (indexation, alternates hreflang, JSON-LD et canonical normaux, en meta comme en en-tete `X-Robots-Tag`).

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
- `robots.txt` ne reference que `/sitemap.xml` (l'ancienne declaration du fichier texte `sitemap-static-fr.txt` est retiree ; le fichier lui-meme reste servi mais n'est plus annonce), autorise `/api/images/binary/` et exclut le reste de `/api/`.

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

Cas residuel connu, deja present au lot precedent et non corrige ici : le handler `GetPublicSitemapSeedQueryHandler`, sans consommateur identifie, construit encore ses URL selon les anciennes regles (galeries, carte, meteo sans condition de prevision, et desormais aussi zones, historiques et references sans leurs seuils de valeur).

## Deploiement du lot zones, history, references et commentaires

Apres le deploiement du front et de l'API, le snapshot statique du sitemap doit etre regenere manuellement (`POST admin/seo/sitemaps/generate`), comme pour les lots precedents ; entre le deploiement et cette regeneration, l'ancien snapshot liste encore les zones, chronologies et references passees en `noindex`. Aucune resoumission IndexNow de masse des URL retirees : les moteurs recrawleront et constateront le `noindex`, et le resolver IndexNow applique desormais le seuil des zones lors des editions (les URL de zones ne sont soumises, par langue, que si la zone passe le seuil dans cette langue ; la liste des zones n'est soumise que si au moins deux zones du parc y sont indexables). Divergence preexistante documentee, non corrigee par ce lot : le resolver IndexNow emet les URL d'historique sur la seule base des dates de cycle de vie, sans le predicat de substance du sitemap.

Compteurs attendus a la regeneration, calcules depuis la mesure du 18 decembre 2026 et l'etat reel apres le lot collections et meteo (86 822 URL au total, 152 sections) :

| Famille | Avant (par langue) | Apres (par langue) |
|---|---|---|
| Zones (listes + details) | 899 | environ 604 (505 details + 99 listes) |
| References (exploitants, fondateurs, constructeurs) | 855 | environ 103 |
| Chronologies `history` | 1 256 | baisse attendue, non chiffrable sans mesure des resumes d'evenements : seules les chronologies avec recit ecrit subsistent |
| Horaires | 284 | environ 284 (regle alignee, comportement inchange : donnees d'horaires presentes) |
| Commentaires | 0 (jamais au sitemap) | 0 (seuil front uniquement) |
| Total general | 86 822 (8 langues) | environ 78 400 (8 langues) avant l'effet des chronologies, puis baisse supplementaire selon la substance reelle des historiques |

Le plancher de substance des chronologies (300 caracteres de resumes cumules dans la langue) est aligne sur le plancher de paragraphe reel deja applique aux descriptions (fiches elements, zones, references) : c'est le seul plancher de longueur ecrit du dispositif, et les resumes sont des textes courts par nature, la ou le plancher de 500 caracteres de la specification initiale visait le corps entier d'un article. Les articles d'historique gardent leur propre regle (publication), inchangee.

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

Extension video : **emise depuis la 6.1.0**. Les descriptions des 8 videos publiees (7 rattachees a des elements du Le Fleury, 1 a Phantasialand) ont ete saisies dans les 8 langues via le park data editor le 22 decembre 2026, ce qui a debloque l'extension : `video:video` est emis dans les fichiers `park-item-videos` du snapshot, sur les URL des pages de lecture, avec `video:title` et `video:description` localises dans la langue de la page, `video:player_loc` = URL d'integration, `video:thumbnail_loc` = miniature, `video:duration` et `video:publication_date` quand ils existent. Verification publique apres la regeneration du snapshot du 22 decembre 2026 : 64 entrees `video:video` (8 videos x 8 langues) dans `park-item-videos` ; `park-videos` ne porte aucune entree video, aucune video n'etant rattachee au niveau parc. La portee linguistique suit la regle du workflow du park data editor : liste de langues vide = toutes langues (videos sans parole, cas des 8 videos actuelles), liste explicite restreinte pour les videos avec parole ou commentaire. Aucune description n'est generee depuis le titre.

## Deploiement du lot extensions medias des sitemaps

Apres le deploiement de l'API, le snapshot statique du sitemap doit etre regenere manuellement (`POST admin/seo/sitemaps/generate`) ; entre le deploiement et cette regeneration, l'ancien snapshot ne porte aucune extension image. Aucun compteur d'URL ne change : seules les fiches deja presentes gagnent des entrees `image:image`.

Compteurs attendus a la regeneration, mesures le 19 decembre 2026 sur l'API publique (echantillons : 40 parcs, 60 fiches elements) :

| Famille | Images par fiche (mesure) | Entrees image estimees |
|---|---|---|
| Fiches parcs | moyenne 4,6 photos (mediane 5, max 10), plus le logo quand il existe, soit environ 5,5 par fiche | environ 14 000 (326 fiches x 8 langues) |
| Fiches elements indexables | moyenne 1,22 (mediane 1, max 4, 20 % sans image) | environ 55 000 (44 830 URL) |
| Total | | environ 69 000 entrees `image:image`, soit environ +10 Mio sur l'ensemble du snapshot |

## Lot marque, titres et taux de clic — PR 1 (fondation)

Objectif : rendre la marque et l'intention visibles dans les resultats de recherche, sans rien promettre que les donnees ne portent pas. Aucun compteur d'URL ne change ; les regles d'indexation, de canonical et de hreflang des lots precedents sont inchangees, et **aucune regeneration du snapshot sitemap n'est requise** (les titres et descriptions sont rendus par le front, pas par le snapshot).

Regles appliquees par cette PR :

- **Marque** : le nom du site affiche dans les metadonnees est `Amusement Parks Fun` (constante `SITE_NAME` du service SEO frontal) : suffixe de titre de toutes les pages, `og:site_name`, titre par defaut de l'application et textes SEO statiques des 8 langues.
- **Fiche parc** : le nom du parc reste en tete de titre. Le titre annonce une intention seulement quand la donnee correspondante existe reellement sur la fiche elle-meme : tarifs seulement si des offres tarifaires en cours existent (le lien tarifs du modele de vue n'est construit que dans ce cas), horaires seulement si un calendrier d'ouverture exploitable est charge sur la fiche, meteo seulement si une prevision d'au moins un jour est chargee. Titre obtenu : `Nom du parc, lieu : horaires, tarifs et meteo — Amusement Parks Fun` (exemple FR ; memes gabarits dans les 8 langues, ordre fixe horaires, tarifs, meteo). Si le titre complet depasse 78 caracteres, le lieu est retire, puis les intentions sont retirees de la fin (meteo d'abord) ; a defaut, le titre « guide » historique s'applique. La description de repli de la fiche reprend les memes intentions ; quand le parc a une vraie description, c'est elle qui est utilisee, inchangee.
- **Parcs non en exploitation** : le titre et la description restent centres sur le statut de cycle de vie, sans intention horaires/tarifs/meteo.
- **JSON-LD accueil** : la page d'accueil publie en plus `WebSite` (nom, URL racine, langue) et `Organization` (nom, URL racine, logo par defaut). Aucun `sameAs` : aucune URL sociale verifiee n'est portee par le code frontal.
- **JSON-LD fiche parc** : le document du parc gagne `image` quand une photo principale (ou l'image sociale fournie par la page) existe, avec l'URL publique du binaire, la meme que celle declaree par l'extension image des sitemaps (la variante social-preview reste reservee aux balises Open Graph). Toujours aucune donnee inventee : pas d'`openingHoursSpecification` a ce stade, le contrat SEO de la page horaires ne transporte pas encore les regles hebdomadaires structurees.

Suite du lot (PR suivantes) : harmonisation des titres et descriptions des sous-pages parc (horaires, tarifs, meteo, photos, elements, zones) et des pages pays/listes — livree par la PR 2 ci-dessous — puis JSON-LD avance (`openingHoursSpecification` depuis les regles hebdomadaires reelles, `Article` complet).

## Lot marque, titres et taux de clic — PR 2 (sous-pages parc et listes)

Objectif : etendre le standard de la PR 1 aux sous-pages parc et aux listes publiques, en enrichissant les descriptions des seules donnees reelles de chaque page. Aucun compteur d'URL ne change ; les regles d'indexation, de canonical et de hreflang sont inchangees, et **aucune regeneration du snapshot sitemap n'est requise**.

Regles appliquees par cette PR :

- **Separateur et format de titre unifies** : toutes les sous-pages parc (horaires, tarifs, meteo, elements, page « fonctionnalite indisponible ») utilisent le separateur ` — ` et le format entite d'abord `Nom du parc : intention — Amusement Parks Fun`, avec le meme plafond de 78 caracteres que la fiche parc. Quand le titre complet depasse le plafond, une forme courte est utilisee (elements : `Nom du parc : attractions et spectacles`), puis le libelle est tronque proprement. Les titres statiques des listes (parcs, constructeurs) utilisent aussi ` — `.
- **Horaires** : la description annonce la prochaine ouverture reelle quand elle est connue (premier jour ouvert a venir du calendrier charge, avec sa plage horaire quand elle tient dans la limite de 160 caracteres, sans la plage sinon). Sans jour ouvert connu, la description generique s'applique, sans rien annoncer.
- **Tarifs** : la description gagne, dans cet ordre et seulement si les offres existent, le prix d'admission le plus bas reel (plus bas prix en ligne ou au guichet des offres d'entree, formate dans la devise publiee), la mention des pass annuels, puis celle des offres de parking. Chaque ajout n'est fait que s'il tient dans la limite de 160 caracteres, pour ne jamais couper une phrase.
- **Meteo** : le titre annonce le nombre reel de jours de prevision charges ; la description gagne les temperatures du jour (minimale et maximale reelles de la premiere journee chargee) quand elles existent.
- **Elements du parc** : le titre passe au format entite d'abord avec forme courte de repli ; la description annonce le nombre reel d'elements repertories quand la page le connait, sinon la description generique.
- **Zones et photos** : deja au standard (separateur ` — `, entite en tete, compteurs reels portes par les descriptions) ; aucun changement.
- **Liste des parcs** : quand la page validee connait sa couverture reelle (nombre total de parcs et nombre de pays visibles), la description l'annonce (`287 parcs d'attractions, parcs aquatiques et zoos dans 42 pays : ...`, exemple FR) ; sinon, description generique amelioree au standard d'intention de l'accueil, sans vocabulaire d'interface (« parcs visibles »). Il n'existe pas de page pays dediee dans le repertoire public : la couverture pays est portee par cette liste.
- **Pages pays** : aucune route pays n'existe ; rien a harmoniser a ce stade (le lot 7 du plan SEO prevoit la creation de landings pays/region/categorie).

Exemples FR (avant → apres) :

| Page | Avant | Apres |
|---|---|---|
| Horaires | `Dates et horaires de Parc Demo - Amusement Parks Fun` | `Parc Demo : dates et horaires — Amusement Parks Fun`, description + `Prochaine ouverture : samedi 4 juillet.` quand le calendrier la connait |
| Tarifs | `Tarifs et billets de Parc Démo - Amusement Parks Fun` | `Parc Démo : tarifs et billets — Amusement Parks Fun`, description + `Billets dès 49 €. Les pass annuels sont aussi détaillés.` quand les offres existent |
| Meteo | `Météo de Parc Demo - Amusement Parks Fun` | `Parc Demo : météo à 7 jours — Amusement Parks Fun`, description + `Aujourd'hui : 12 °C à 22 °C.` quand la prevision du jour existe |
| Elements | `Attractions, spectacles, restaurants et boutiques à Parc Démo — Amusement Parks Fun` | `Parc Démo : attractions et spectacles — Amusement Parks Fun` (forme courte, plafond 78), description + nombre reel d'elements |
| Liste des parcs | description « Parcours les parcs visibles, ... » | description de couverture reelle quand les compteurs sont connus |

Suite du lot (PR suivante) : JSON-LD avance (`openingHoursSpecification` depuis les regles hebdomadaires reelles, `Article` complet) — livree par la PR 3 ci-dessous.

## Lot marque, titres et taux de clic — PR 3 (JSON-LD avance)

Objectif : completer les donnees structurees des deux pages a plus forte valeur du site, toujours depuis les seules donnees reelles. Aucun compteur d'URL ne change ; les regles d'indexation, de canonical et de hreflang sont inchangees, et **aucune regeneration du snapshot sitemap n'est requise**.

- **JSON-LD fiche parc, `openingHoursSpecification`** : le document du parc gagne une specification par regle hebdomadaire reelle et par plage horaire. La chaine de donnees est celle de la page horaires : le calendrier charge par la fiche parc transporte ses `weeklyRules` (jours de semaine, plages, fermeture), la facade les expose sur le modele de vue de la fiche, et le service SEO les convertit. Regles de conversion, sans aucune donnee inventee :
  - seules les regles ouvertes (`isClosed` faux) avec au moins un jour reconnu et une plage aux heures valides (`HH:mm`, secondes acceptees) produisent une specification ; les jours sont normalises en noms anglais canoniques, dedupliques et remis dans l'ordre de la semaine ; les regles sont triees par leur `sortOrder` ;
  - une fermeture apres minuit (`closesNextDay`) est emise avec ses heures telles quelles, schema.org ne portant pas ce drapeau ;
  - un parc qui n'est pas ouvert aux visiteurs ne publie aucune specification ;
  - un parc qui n'a que des dates ponctuelles (jours calcules, exceptions de dates) sans regle hebdomadaire exploitable ne publie **aucune** specification : plutot rien qu'une regularite hebdomadaire deduite de dates qui ne la prouvent pas.
- **JSON-LD article d'histoire, `Article` complet** : le document gagne `author` et `publisher`, l'`Organization` du site deja publiee sur l'accueil par la PR 1 (meme nom, meme URL racine ; logo en `ImageObject` pour l'editeur), et `mainEntityOfPage` sur l'URL canonique de l'article. Correction de semantique des dates au passage : `datePublished` et `dateModified` sont desormais les horodatages reels du systeme (`createdAtUtc` et `updatedAtUtc` de l'evenement porteur de l'article). L'ancien `datePublished` etait la date historique racontee par l'article, completee au 1er du mois ou de l'annee quand elle etait partielle : un article racontant une ouverture de 1987 se declarait publie en 1987, ce qui est faux. L'image reste emise quand elle existe, inchangee.

Exemple, fiche parc avec regles hebdomadaires reelles (lundi-vendredi 9 h 30-19 h, week-end 10 h-18 h) :

| Avant | Apres |
|---|---|
| document parc sans `openingHoursSpecification` | `openingHoursSpecification` : `[{ "@type": "OpeningHoursSpecification", "dayOfWeek": ["Monday", "Tuesday", "Wednesday", "Thursday", "Friday"], "opens": "09:30", "closes": "19:00" }, { "@type": "OpeningHoursSpecification", "dayOfWeek": ["Saturday", "Sunday"], "opens": "10:00", "closes": "18:00" }]` |

Exemple, article d'histoire racontant un evenement de 1987, enregistre le 1er janvier 2026 et modifie le 2 janvier 2026 :

| Avant | Apres |
|---|---|
| `"datePublished": "1987-05-20T00:00:00.000Z"`, ni `author` ni `publisher` | `"datePublished": "2026-01-01T00:00:00Z"`, `"dateModified": "2026-01-02T00:00:00Z"`, `author` et `publisher` = `Organization` « Amusement Parks Fun » |

Le lot 5 est termine avec cette PR (PR 1 fondation marque et fiche parc, PR 2 sous-pages et listes, PR 3 JSON-LD avance).

## Lot URL et signaux propres (lot 6)

Objectif : supprimer les signaux contradictoires ou dégradés que le site émettait sur ses propres URL, sans toucher aux seuils d'indexation des lots 1 à 3 ni aux titres et JSON-LD du lot 5. Aucun compteur d'URL ne change et **aucune régénération du snapshot sitemap n'est requise**.

- **Paramètres de suivi transparents** : avant ce lot, toute query string sur une page publique connue forçait `X-Robots-Tag: noindex, follow` côté serveur et `noindex` en meta côté client, avec suppression des alternates hreflang et du JSON-LD — y compris pour un simple `?utm_source=...` ou `?fbclid=...` issu d'un partage. Désormais, seuls les paramètres qui changent réellement le contenu dégradent la page : pagination et filtres des annuaires et du plan du site (règles inchangées), options d'historique (`month`, `day`, `includeParkItems`), paramètres inconnus. La liste des paramètres de suivi transparents est partagée (`public-tracking-query-params.ts`) : préfixe `utm_` et identifiants de clic connus (`fbclid`, `gclid`, `dclid`, `gbraid`, `wbraid`, `msclkid`, `twclid`, `ttclid`, `li_fat_id`, `igshid`, `mc_cid`, `mc_eid`, `yclid`, `_yclid`, `gad_source`, `srsltid`). Elle gouverne les trois mêmes endroits qu'avant : l'en-tête SSR, les résolveurs de localisation des annuaires et du plan du site, et les portes d'indexabilité du service SEO.
- **Slug incorrect : 301 au lieu de 200** : les pages d'entité connaissent leur URL canonique (construite depuis le nom réel de l'entité) et l'URL demandée. Quand les deux ont exactement la même forme et ne diffèrent que par un ou plusieurs slugs suivant un identifiant d'entité (UUID, ou GUID 32 hexadécimaux pour les vidéos), le rendu serveur signale une redirection permanente et le serveur répond `301` vers l'URL canonique, sans mettre la mauvaise URL en cache. La règle est volontairement étroite : un écart de structure ne redirige jamais — par exemple une sous-page dont la fonctionnalité est indisponible garde son canonical vers la fiche parc et son 200 en `noindex`. En navigation cliente (SPA), aucun déplacement n'est forcé : le canonical émis reste l'URL correcte. La destination de la redirection conserve les paramètres d'URL qui changent le contenu (mois/jour d'un snapshot historique, pagination, filtres...) : ils choisissent le contenu rendu, le visiteur redirigé doit recevoir le même contenu que celui demandé ; les paramètres de suivi, eux, sont abandonnés.
- **Langue invalide : 404 au lieu de l'accueil anglais** : un segment de langue non supporté, y compris une variante de casse (`/FR/...`), servait l'accueil anglais en 200 sous la mauvaise URL. La garde de langue envoie désormais tout segment invalide vers la page 404 publique, et le statut SSR de ces URL est 404 dès le départ.
- **robots.txt** : seule la déclaration `/sitemap.xml` subsiste ; la ligne `sitemap-static-fr.txt` est retirée (le fichier reste servi, il n'est plus annoncé).
- **Comparaison historique réparée** : `history/compare/:fromYear/:toYear` répondait 404 alors que la page existe et se rend. La route est reconnue : HTTP 200, `noindex,follow` en meta et en en-tête, comme sa propre directive l'a toujours dit.
- **Racine et `Vary: Cookie`** : la réponse de `/` dépend du cookie de préférence de langue (redirection 302 vers l'accueil préféré, ou sélecteur de langue). Elle porte désormais `Vary: Cookie`, pour que les caches partagés ne servent pas une variante à la place de l'autre.
- **Trailing slash** : inchangé. Le slash final est déjà normalisé en production (proxy et routeur) et le canonical émis est toujours sans slash ; aucune redirection applicative n'est ajoutée.

Exemples relevés en production avant le lot, et comportement attendu après déploiement :

| Cas | Avant | Après |
|---|---|---|
| Fiche Europa-Park avec `?utm_source=test&fbclid=abc` | 200 + `X-Robots-Tag: noindex, follow`, meta dégradées | 200, aucun en-tête robots, meta/hreflang/JSON-LD normaux, canonical propre |
| Fiche Europa-Park, slug faux | 200, page servie sans redirection | 301 vers `/fr/park/<id>/europa-park` |
| `/zz/home` et `/FR/home` | 200, accueil anglais servi | 404, page 404 publique |
| Comparaison Fleury `history/compare/2020/2024` | 404 + `noindex, follow` | 200 + `noindex, follow` |
| `robots.txt` | deux lignes `Sitemap:` (`/sitemap.xml` et `/sitemap-static-fr.txt`) | une seule ligne `Sitemap: .../sitemap.xml` |
