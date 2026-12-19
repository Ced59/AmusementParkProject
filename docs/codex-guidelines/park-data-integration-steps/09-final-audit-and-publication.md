# Étape 9 — Audit final et préparation publication

Objectif : vérifier que l’intégration complète est cohérente, fiable, localisée et publiable.

## Export requis

Immédiatement avant de commencer cet audit, obtenir un export complet frais après toutes les étapes appliquées. Dans les deux modes, il s’agit du seul export complet obligatoire du parcours de complétion 0 à 9. Une autorisation de publication donnée plus tard ouvre le contrôle distinct décrit à la fin de cette étape.

## Audit de pertinence

Vérifier :

- le parc est bien dans le périmètre `amusement-parks.fun` ;
- les parkItems sont réellement rattachés au parc ou à son histoire ;
- aucune entité douteuse n’a été enrichie artificiellement ;
- les éléments historiques fermés restent visibles quand ils sont utiles.

## Niveau de qualité attendu

Le résultat d’une commande de complétude vise le niveau `Excellent` du scoring, sans bloqueur de publication. Pour un parc majeur, viser 100 % des critères applicables et expliquer toute valeur inférieure. Pour un parc plus petit, fermé ou en projet, le même niveau de rigueur s’applique sur un périmètre naturellement plus réduit.

Un score élevé ne remplace jamais cet audit. Il est interdit de rendre un critère artificiellement non applicable, d’omettre une entité connue ou de publier un texte faible pour améliorer le score. Une lacune résiduelle n’est acceptable que si la donnée ou l’image reste introuvable après une recherche réelle et si cette limite est précisément documentée.

Même avec un score de 100, l’étape 9 reste incomplète tant que le corpus éditorial n’a pas été relu dans son ensemble. Les contrôles de présence ne détectent ni un paragraphe de secours répété, ni une traduction littérale faible, ni un conseil d’itinéraire injecté dans des dizaines de fiches.

La décision attendue est binaire : **zéro formulation mécanique dans zéro champ public**, pour les huit langues. Une seule phrase transférable à une autre entité par remplacement du nom, du land, de la catégorie ou du type d'offre impose une reprise ciblée de l'étape concernée. Un contrôle automatique silencieux, un score élevé ou des pourcentages moyens ne permettent aucune tolérance.

Cette relecture est effectuée et assumée par Codex dans chacune des huit langues. Une sortie de traduction automatique non réécrite, une validation limitée à des motifs interdits ou une simple comparaison de longueurs bloque la fin de l’étape 9, même lorsque tous les champs sont présents.

## Tableau de couverture obligatoire

Produire les numérateurs, dénominateurs et identifiants manquants pour :

- attractions totales, puis attractions actuelles, annoncées/en construction et définitivement fermées ;
- attractions avec un `attractionDetails.status` lifecycle canonique, et liste des identifiants portant encore une valeur non canonique ;
- attractions avec 8 descriptions naturelles ;
- attractions avec au moins une image fidèle ;
- parkItems fixes géolocalisés / parkItems fixes identifiés, avec la liste nominative et le motif de chaque exception non positionnable ;
- logo officiel présent, courant et sans watermark ajouté ; une exception n'est recevable que pour un très petit parc, après recherche infructueuse documentée et acceptation explicite de la lacune ;
- image principale du parc ;
- photographies générales distinctes du parc : nombre / 5, hors logo et hors gros plans de parkItems ;
- parkItems importants disposant d’au moins 3 photographies distinctes : nombre / total, avec le nombre d’images de chaque identifiant ;
- jalons historiques avec sources et image contextualisée ;
- articles avec sources joignables, localisations attendues et image contextualisée ;
- vidéos rattachées au parc ou à ses éléments : total, puis nombre avec titres et descriptions localisés dans les langues déclarées (`languageCodes`, ou toutes langues si la liste est vide et la vidéo sans parole), durée, date de publication et miniature résolus ;
- attractions définitivement fermées avec statut, période, description, image et jalon applicables ;
- conditions d’accès recherchées pour chaque attraction concernée ;
- tarifs actuels : devise, billets d’entrée, pass annuels et offres de parking, ou non-applicabilité/lacune sourcée ;
- cartes officielles : nombre total, millésime le plus récent, années couvertes, formats, langues et lacunes après recherche des archives officielles ;
- lacunes restantes avec familles de sources consultées et raison de l’absence.

Le tableau est fondé sur le dernier export, pas sur les intentions des lots précédents. Tout écart inexpliqué déclenche une reprise ciblée de l’étape concernée.

## Audit JSON

Vérifier :

- `documentType`, `schemaVersion` et `mode` cohérents ;
- aucune section massive inutile ;
- aucune suppression implicite ;
- aucune donnée existante fiable écrasée ;
- `park.status` est l’une des six valeurs canoniques et correspond aux sources ;
- chaque `items[].attractionDetails.status` renseigné appartient au vocabulaire lifecycle contrôlé `Operating`, `UnderConstruction`, `TemporarilyClosed`, `ClosedDefinitively`, `Removed`, `Planned`, `Unknown` ;
- aucune transformation historique, aucun alias localisé ni aucun résumé du « dernier fait connu » n’est utilisé comme statut d’attraction ;
- un projet créé reste masqué par défaut tant que la revue et la décision de publication ne sont pas terminées ;
- `openingHours` est absent lorsque le statut du parc n’est pas `Operating` ;
- `pricing` est absent lorsque le statut du parc n’est pas `Operating` ;
- les dates ou périodes partielles fiables ont été conservées sans jour ou mois inventé ;
- toutes les clés sont résolues ;
- toutes les dates complètes sont sourcées ;
- les années seules fiables sont renseignées comme années seules, sans `01-01` ni premier jour de mois inventé ;
- `park.audienceClassification` est renseigné avec une valeur canonique, sauf reprise volontaire d’un parc legacy explicitement listé comme correction restante ;
- les notes expliquent les incertitudes.
- aucun champ obligatoire n’est cassé ;
- toute grille `pricing` contient au moins une offre actuelle vérifiée et utilise la propriété canonique, pas l’alias legacy `parkPricing` ;
- aucun doublon constructeur, exploitant ou fondateur n’est créé ;
- les données existantes fiables sont préservées en mode `merge`.
- toutes les valeurs enum utilisées existent dans `park-graph-upsert-enums.md` ;
- aucun alias legacy ou nombre enum n’est utilisé.

### Audit bloquant — statut lifecycle des attractions

Le backend conserve `AttractionDetails.Status` sous forme de chaîne et peut préserver une valeur inconnue pour des raisons de compatibilité. **Le fait qu’un JSON soit accepté techniquement ne valide donc pas la sémantique du statut.** L’étape 9 doit contrôler le contenu du champ indépendamment du Preview.

1. Lister toutes les valeurs distinctes de `items[].attractionDetails.status` avec leur nombre d’occurrences et les IDs concernés.
2. Considérer comme valides uniquement `Operating`, `UnderConstruction`, `TemporarilyClosed`, `ClosedDefinitively`, `Removed`, `Planned`, `Unknown`.
3. Traiter toute autre valeur comme un bloqueur de publication tant que sa signification n’a pas été reclassée.
4. Les alias de langue ou de source se convertissent vers le lifecycle canonique : par exemple `Annoncé` / `Announced` → `Planned`, `Ouvert` → `Operating`, sans conserver l’alias comme valeur stockée.
5. Les transformations historiques ne se convertissent pas en nouveau statut inventé : elles doivent être préservées dans la timeline.

Cas legacy à détecter explicitement, sans s’y limiter : `Retracké`, `Retracked`, `Délocalisé`, `Relocalisé`, `Relocated`, `Rénové`, `Refurbished`, `Rehab`, `Reconstruit`, `Rebuilt`, `Renommé`, `Renamed`, `Rethemé`, `Rethemed`, `Démonté`, `Dismantled`, `Stocké`, `Stored`, `Vendu`, `Sold`, `Transféré`, `Transferred`, `Réinstallé`, `Reinstalled`, `Remplacé`, `Replaced`, `Démoli`, `Demolished`.

Pour chaque cas trouvé :

- déterminer le vrai état courant depuis les sources et l’état physique/exploité de l’attraction ;
- produire une **reprise ciblée de l’étape 3** pour corriger `attractionDetails.status` ;
- vérifier si le fait historique existe déjà avec le bon propriétaire, le bon type, une période fiable et des sources ;
- sinon produire une **reprise ciblée de l’étape 8** qui crée le ou les événements adéquats ;
- ne jamais corriger le statut en faisant disparaître l’information historique.

Règles de cohérence minimales :

- retrack/refurbishment terminé + attraction rouverte → `Operating` avec événement `Retrack`, `Refurbishment` ou `Rehab` ;
- transformation en cours avec attraction fermée au public → généralement `TemporarilyClosed` avec événement correspondant ;
- renommage ou retheming d’une attraction toujours ouverte → `Operating` et événement `Rename`, `ThemeChange` ou `StoryChange` ;
- attraction transférée hors du parc, démontée, stockée ou démolie → `Removed` dans le parc d’origine et événement(s) de relocalisation/démontage/stockage/transfert/démolition ;
- attraction définitivement arrêtée mais encore présente → `ClosedDefinitively` et `DefinitiveClosure` ;
- ancienne attraction remplacée → `ClosedDefinitively` ou `Removed` selon sa présence réelle et `Replacement`; le remplaçant est une autre entité avec son propre lifecycle.

Tant qu’une valeur non canonique reste dans l’export sans exception métier explicitement validée par une évolution du code et des guidelines, la décision finale est **non prêt pour publication**.

## Audit contenu public

Vérifier :

- descriptions naturelles et spécifiques ;
- 8 langues présentes sur les lots complets ;
- pas de restrictions, tarifs, horaires ou notes admin dans les descriptions ;
- pas de formulations interdites ;
- titres et résumés historiques lisibles ;
- articles utiles et non redondants.
- les textes ne contiennent pas “upsert”, “SEO”, “contenu public” ou autre jargon interne.
- le JSON brut ne contient aucune entité HTML de présentation telle que `&rsquo;`, `&#8217;`, `&eacute;` ou `&nbsp;`, ni de référence doublement encodée telle que `&amp;rsquo;`, `&amp;#8217;` ou `&amp;amp;` ; les champs de texte brut, blocs d’articles inclus, ne contiennent aucune entité HTML, et le HTML riche n’emploie que `&amp;`, `&lt;` ou `&gt;` lorsqu’un échappement structurel simple est réellement nécessaire.
- les événements et articles ne contiennent pas “repère documentaire prudent”, “présence publique confirmée”, justification de méthode, note d’audit ou formulation mécanique équivalente.
- les restrictions, tailles, horaires, dates, tarifs et coordonnées sont absents des descriptions narratives.
- les textes alternatifs, légendes et descriptions d’images sont naturels et éditoriaux ; ils ne contiennent aucune formulation technique, mécanique, justificative ou liée à l’outil d’import.
- les descriptions, timelines et articles ne déroulent ni tracé, ni rotations, ni accélérations, ni principe de fonctionnement et ne réinjectent pas vitesse, durée, capacité ou nombre de sièges et de véhicules depuis les données structurées.
- le corpus public stocké utilise de vrais caractères Unicode : aucune entité HTML textuelle (`&rsquo;`, `&#8217;`, `&eacute;`, etc.), aucune séquence de mojibake (`Ã…`, `Â…`, `â€™`, etc.) et aucun caractère de remplacement `�` ne subsistent ; les balises HTML éditoriales autorisées restent inchangées.
- l’appel final de complétude ne renvoie aucun `publicationBlockers`. La clé `public-text.forbidden-editorial-language` est bloquante et plafonne le score à 95 ; elle interdit Preview de publication tant que le corpus concerné n’a pas été réécrit puis contrôlé à nouveau.

### Audit d’encodage et aller-retour UTF-8

Le contrôle d’encodage s’effectue sur les valeurs brutes du dernier export, avant `HtmlDecode`, normalisation du HTML ou extraction du texte visible. Un audit effectué uniquement après décodage masquerait précisément les chaînes qui s’affichent littéralement dans les composants de texte brut. Toute occurrence non autorisée impose une correction ciblée de l’étape qui possède le champ, un nouveau `Preview`/`Apply`, puis un nouveau contrôle brut.

Le contrôle d’encodage est bloquant et porte sur le fichier d’export complet frais, puis sur le JSON final réellement sérialisé. Il parcourt toutes les chaînes publiques dans les huit langues : descriptions, titres, résumés, articles, textes alternatifs, légendes, noms et libellés visibles. Il recherche au minimum les entités HTML nommées ou numériques employées comme texte, `U+FFFD`, les signatures usuelles de double encodage UTF-8 et les pertes de diacritiques. Les URLs et les champs purement techniques sont contrôlés séparément afin de ne pas confondre un séparateur de requête légitime avec une entité affichable. Un rapport lisible par machine, conservé dans le dossier de travail et indiquant zéro occurrence pour chaque famille d’anomalies, est obligatoire avant toute publication des données ou de Facebook ; un simple contrôle visuel ne suffit pas.

Avant `Preview`, reparsir le fichier JSON en UTF-8 et comparer des chaînes sentinelles comportant apostrophes, accents et caractères propres aux huit langues avec les valeurs attendues. Après Apply, la réponse validée et, au plus tard, l’export complet frais de l’étape 9 doivent restituer exactement ces caractères. Toute différence, entité littérale, séquence illisible ou translittération non intentionnelle impose une correction ciblée et un nouvel audit ; ni un score de 100, ni un Preview sans avertissement, ni un affichage correct dans un autre champ ne permettent de continuer.

### Audit transversal anti-gabarit

Auditer ensemble, dans chacune des huit langues : descriptions du parc, zones, parkItems, titres et résumés d’histoire, titres, sous-titres, résumés et paragraphes d’articles, descriptions d’images, textes alternatifs, légendes, titres et descriptions de vidéos.

- normaliser le HTML et comparer les corps après retrait des titres, noms d’entités et balises de mise en forme ;
- signaler les paragraphes identiques et les familles de phrases quasi identiques, même lorsque le `<h2>` ou le nom injecté diffère ;
- relire aussi les phrases uniques : les formulations taxonomiques telles que « appartient à l'univers de », les conclusions sur « l'identité du parc » et les phrases de catégorie telles que « prolonge l'atmosphère par son architecture et son offre » restent bloquantes sans avoir besoin d'un doublon ;
- rechercher les conseils d’itinéraire, les classements internes, les descriptions de « rôle dans la journée », les pauses suggérées entre files et tout remplissage de catégorie ;
- vérifier qu’aucune langue n’est plus générique, plus technique ou moins contextualisée que les autres ;
- vérifier sur le JSON UTF-8 reparsé qu’aucune langue n’a perdu ses diacritiques, transformé sa ponctuation en entités HTML ou subi un double encodage ;
- rechercher par langue les familles de termes liées aux rails, voies, véhicules, sièges, structures, rotations, accélérations et trajectoires, puis relire manuellement chaque groupe dense. Un terme concret isolé peut être légitime ; une accumulation ou une succession opératoire est bloquante.
- rechercher les nombres et unités de vitesse, durée, capacité ou comptage dans les descriptions et articles ; ne conserver que ceux dont la valeur historique ou éditoriale est démontrée.
- relire manuellement les groupes détectés et corriger l’étape 4, 5 ou 7 correspondante avant publication ;
- après correction, contrôler la réponse Apply, mettre à jour l’état consolidé puis exécuter un Preview d’idempotence qui ne doit contenir aucune mutation ; ne relancer un export complet que si une incohérence précise reste impossible à résoudre par ces preuves ou par une lecture ciblée.

### Audit de profondeur et de mise en forme

Pour chaque langue, produire des mesures sur le texte visible après décodage HTML et retrait des balises : minimum, 10e percentile, médiane, 90e percentile et maximum. Les calculer séparément pour le parc, les zones, les parkItems par catégorie, les résumés de timeline et les articles.

- contrôler le nombre de `<h2>`, `<h3>`, `<p>`, listes et blocs d’article, pas seulement la présence d’une valeur HTML ;
- pour un parc majeur, reprendre toute description de parc qui reste une courte introduction plate au lieu du contrat `3 h2 / 5 p` de l’étape 4 ;
- reprendre tout parkItem publiable réduit à `1 h2 / 1 p`, ou nettement sous la bande indicative de 120 à 200 mots sans exception de source documentée ;
- signaler une langue dont le nombre de blocs diffère ou dont la longueur s’effondre par rapport aux sept autres, puis vérifier qu’aucun fait n’a disparu ;
- reprendre les résumés de timeline qui répètent seulement le titre ou restent sous la bande indicative de 25 à 55 mots sans exposer la portée du fait ;
- reprendre les articles durables sous 250 mots ou sans trois sections développées, et les articles de synthèse majeurs qui ne couvrent pas plusieurs périodes ou angles ;
- refuser les blocs vides, les intertitres génériques et tout texte ajouté uniquement pour atteindre un nombre.

Joindre ces distributions et les exceptions justifiées au tableau de couverture. Un score de 100 avec une médiane de descriptions très basse ou une structure uniforme `1 h2 / 1 p` reste un échec de l’étape 9.

Les crédits d’images restent exclus de la comparaison stylistique lorsqu’ils portent légitimement l’auteur, la source ou la licence. Les références globales sont auditées, mais une correction qui affecterait d’autres parcs doit devenir un lot transversal explicite au lieu d’être appliquée silencieusement dans le parc courant.

### Audit articles historiques

Pour chaque article publié ou prêt à publier, vérifier :

- titre spécifique et lisible sur mobile ;
- sous-titre naturel, sans formule générique ;
- sous-titre spécifique au sujet et non partagé comme gabarit avec les autres articles du parc ;
- résumé éditorial utile, pas une note de méthode ;
- paragraphes fluides, factuels et non redondants ;
- profondeur conforme au sujet : au moins 250 mots et trois sections développées pour un article durable de parc majeur, ou exception courte explicitement justifiée ;
- aucune phrase défensive ou méta du type “l’article n’a pas pour but”, “sans dramatisation”, “image contextuelle faute de mieux”, “source faible”, “repère documentaire prudent” ;
- aucune répétition de la description du parc ou du parkItem ;
- les termes sensibles sont nécessaires, sourcés et formulés sobrement ;
- les légendes décrivent l’image affichée et son rapport au sujet, sans justifier l’absence d’une autre image ;
- les incidents ou accidents retenus sur un parkItem ont un article associé et une photo contextualisée quand une image acceptable est trouvable.

Si un article semble écrit comme une note d’audit, une justification de prudence ou une réponse au reviewer, l’étape 9 doit exiger un JSON de correction ciblé avant publication.

## Audit conditions d’accès

Vérifier :

- chaque attraction a été contrôlée pour les conditions d’accès ;
- les conditions trouvées sont dans `items[].attractionDetails.accessConditions[]` ;
- les types et unités utilisent les enums canoniques ;
- les conditions avec accompagnement sont distinguées des tailles ou âges minimum simples ;
- les conditions absentes sont justifiées par une absence de source, pas par un oubli.

## Audit références

Vérifier :

- chaque constructeur lié à un item important a une biographie ou une limite de source documentée ;
- chaque fondateur lié au parc a une biographie ou une limite de source documentée ;
- chaque exploitant lié au parc a une description, des dates ou informations utiles quand elles sont sourçables ;
- les références existantes validées n’ont pas été écrasées ;
- aucun constructeur, exploitant ou fondateur doublon n’a été créé.

## Audit images

Vérifier :

- URLs externes techniquement importables par le flux remote image ;
- propriétaires résolus ;
- aucun warning Preview du type `Remote image ignored: owner could not be resolved` ;
- chaque image de parkItem possède une entrée `items[]` correspondante dans son JSON de livraison ;
- chaque image d’exploitant, de fondateur ou de constructeur possède la référence correspondante dans son JSON de livraison ;
- aucun `ownerKey` basé sur une URL, un nom de fichier, un dossier de galerie ou une valeur devinée ;
- alt texts et crédits localisés ;
- descriptions, alt texts et légendes décrivent la scène et son contexte plutôt que le statut officiel, l’import ou la catégorie technique du média ;
- pas de page HTML, preview non téléchargeable, image trompeuse ou watermark non autorisé ;
- images historiques correctement contextualisées.
- logo officiel actuel distinct de la photo principale, marqué comme logo courant et contrôlé dans l’export ;
- au moins cinq vraies photographies générales distinctes du parc, hors logo, qui montrent le site dans son ensemble ou plusieurs espaces identifiables, ou une exception précisément documentée après recherche ;
- au moins trois photographies distinctes et fidèles pour chaque parkItem important, actuel ou historique, ou une exception précisément documentée après recherche ;
- aucune vue générale n’est comptée à partir d’un gros plan d’attraction, d’une image générique, d’un plan, d’un rendu non photographique ou de fichiers quasi dupliqués ;
- chaque exception aux seuils de cinq ou trois images indique le nombre atteint, les familles de sources vérifiées et la raison factuelle liée à la taille du parc ou à la documentation disponible ;
- au moins une image fidèle par attraction actuelle, annoncée, en construction ou définitivement fermée quand elle est trouvable ;
- chaque fichier inspecté visuellement, sans watermark ou logo incrusté d’un site tiers ;
- chaque absence d’image justifiée par une recherche réelle et non par un simple oubli ;
- chaque jalon et article illustré par une image contextualisée quand elle est trouvable ;
- aucune image secondaire ou historique n’a remplacé par défaut une meilleure image courante.
- toutes les images importées pendant la commande de complétude restent en `isPublished: false` avant l’autorisation explicite.

## Audit vidéos

Vérifier :

- chaque vidéo est rattachée au parc ou à l’élément qu’elle filme réellement ; aucun propriétaire deviné ni rattachement par défaut ;
- le type déclaré est cohérent avec le contenu (vue embarquée, vue externe, visite, documentaire…) et avec le titre localisé ;
- titres et descriptions sont localisés dans les langues déclarées, naturels et spécifiques à chaque vidéo ; aucune description copiée ou paraphrasée du seul titre, aucun gabarit répété entre vidéos ;
- le périmètre linguistique est cohérent avec le contenu : vidéo sans parole en toutes langues (`languageCodes` vide), vidéo avec parole ou commentaire déclarée dans la ou les langues réellement parlées, jamais en toutes langues par défaut ;
- les descriptions ne contiennent que des faits établis (attraction ou lieu, type de vue, parc, format) ; aucune caractéristique technique, sensation ou élément non vérifié ;
- chaque vidéo publiée a ses descriptions localisées complètes dans ses langues déclarées, sa durée, sa date de publication et sa miniature résolues ; une vidéo incomplète reste en `isPublished: false`, avec la lacune consignée ;
- les champs dérivés de l’hébergeur (URL canonique, identifiant externe, miniature importée) correspondent à `originalUrl`.

## Audit cartes officielles

Vérifier séparément des images :

- présence de l’édition actuelle lorsqu’elle est publiée officiellement, puis couverture maximale des anciens millésimes encore retrouvables ;
- année prouvée par le document ou sa page officielle, sans déduction depuis une simple date de téléchargement ;
- unicité de `year + languageCode + format` et stabilité de l’ID de chaque édition ;
- `sourcePageUrl` officiel, `lastVerifiedAtUtc` renseigné et fichier stocké ou URL externe encore joignable ;
- pour un fichier MinIO, cohérence de `storageKey`, `originalFileName`, `contentType` et `sizeInBytes`, puis ouverture anonyme réelle depuis la page publique ;
- texte alternatif naturel et localisé pour chaque carte image visible ;
- toutes les nouvelles éditions restent `isVisible: false` avant l’autorisation explicite ;
- la page carte sélectionne le dernier millésime et bascule sur les cartes officielles lorsqu’aucun parkItem n’est géolocalisable.

Une absence d’archive n’est acceptable qu’avec les familles de sources officielles et archivées consultées. Le nombre de cartes n’entre pas automatiquement dans le score historique de complétude : il reste un indicateur quantitatif et un bloqueur éditorial lorsqu’une édition actuelle manifestement disponible a été omise.

### Audit images utilisées dans les articles

Pour chaque article, contrôler la recherche d’une photographie de l’événement selon la [règle de l’étape 8](08-history-timelines-and-articles.md#photographier-lévénement-raconté), y compris lorsque seule une vue de contexte ou aucune image n’a été retenue. Une photographie acceptable de l’événement disponible mais écartée au profit d’une simple vue générale impose une correction avant publication. Conserver les recherches et les éventuelles exclusions dans le registre interne.

Pour chaque article avec image :

- l’image existe déjà dans l’export ou est créée dans le même JSON ;
- l’article utilise `imageId` quand l’image vient de l’export ;
- `imageKey` est réservé aux images créées dans le même JSON avec un `key` stable ;
- les `images[].key` restent uniques après suppression des espaces de bord et comparaison sans tenir compte de la casse ;
- chaque `mainImageKey`, `imageKey` ou valeur de `imageKeys` correspond exactement à une unique `images[].key` du même JSON ;
- un Preview sans avertissement n’est pas considéré comme une validation de ces clés d’images ;
- la légende est localisée dans les langues du lot ;
- la légende ne contient pas de justification technique, juridique ou documentaire ;
- la photographie représente en priorité l’événement précis raconté, dont le lieu et la période ont été vérifiés ; pour un incendie, une vraie photographie de cet incendie est utilisée lorsqu’elle est disponible et acceptable selon l’étape 5 ;
- pour un accident corporel, aucune image gore ni photographie montrant la personne impactée au moment de l’accident n’est utilisée, même si elle n’est pas identifiable ; une photographie de l’intervention, des suites matérielles ou du lieu respecte également les exclusions d’images humiliantes, intrusives ou centrées sur une victime identifiable ;
- aucune photographie d’un autre événement, reconstitution ou image générée n’est présentée comme une photographie réelle du fait raconté ;
- si l’image est seulement contextuelle, elle doit situer le lieu ou l’attraction sans faire croire qu’elle montre l’événement.

## Audit horaires et événements

Vérifier :

- horaires sourcés et récents pour `Operating` uniquement ;
- horizon officiel entièrement parcouru : première date, dernière date et nombre inclusif de jours couverts ; une première semaine, les seuls jours du mois affiché ou toute autre coupe arbitraire bloquent l’audit lorsque la source propose davantage ;
- zéro date sans règle et zéro chevauchement après développement des règles sur tout l’horizon revendiqué, avec la liste explicite de toute exception réellement portée par le modèle ;
- aucun CTA, calendrier ou donnée « ouvert maintenant » pour `Planned`, `UnderConstruction`, `TemporarilyClosed`, `ClosedDefinitively` ou `Cancelled` ;
- aucun tarif n’est stocké dans `openingHours`, ses libellés ou ses raisons ;
- événements nommés seulement ;
- pas de “ouverture estivale” générique transformée en événement ;
- labels et raisons localisés ;
- `openingHours.labels` et `openingHours.reasons` réservés aux événements nommés, exceptions datées ou informations temporaires vraiment utiles ;
- aucun commentaire général répété sur tous les jours normaux du calendrier ;
- fermetures exceptionnelles distinctes des fermetures définitives.

## Audit tarifs

Pour un parc `Operating`, vérifier la section `pricing` exportée de bout en bout :

- `parkId` correspond au parc audité et `currencyCode` contient trois lettres majuscules ; la devise actuelle est celle réellement publiée par le parc et son code ISO reste visible ;
- `sourceUrl`, `purchaseUrl` et les liens spécifiques pointent vers les pages officielles pertinentes ;
- `lastVerifiedAtUtc` correspond à la vérification réelle et la grille est encore actuelle ;
- les nombres de billets, pass annuels et offres de parking correspondent au registre consolidé ;
- chaque code est stable et unique dans sa collection ;
- chaque billet comporte une `audienceCategory` et des libellés publics compréhensibles ;
- chaque pass possède un nom localisé ; chaque parking possède un libellé localisé ;
- chaque offre possède au moins un prix en ligne ou au guichet sans duplication supposée entre les canaux ;
- `Fixed`, `Range` et `Dynamic` respectent leurs champs, leurs bornes et l’interdiction des montants négatifs ;
- les périodes ne sont pas inversées et les saisons correspondent aux sources ;
- les conditions localisées conservent les restrictions qui changent réellement l’offre ;
- les notes ne contiennent aucune consigne d’audit ou information interne ;
- l’export `Pricing` peut être réinjecté en Preview sans erreur et sans perte fonctionnelle.
- `historicalSnapshots` conserve au plus 25 années uniques, chacune avec sa propre devise, sa source fiable et au moins une offre tarifée ;
- un même produit conserve le même code entre années seulement lorsqu’il reste comparable, et un changement de devise n’est jamais masqué par une conversion implicite ;

Pour tout autre statut, la présence d’une grille actuelle est un bloqueur. Produire une correction ciblée de l’étape 7 sans présenter ces données au public. Une grille absente pour un parc `Operating` n’est acceptable qu’après recherche réelle et avec une lacune explicitement documentée.

## Audit histoire

Vérifier :

- timeline du parc cohérente ;
- timeline des parkItems majeurs cohérente ;
- relocalisations rattachées au bon propriétaire ;
- les transformations qui existaient à tort dans `attractionDetails.status` ont été conservées sous forme de vrais événements et ne se sont pas perdues pendant la correction ;
- articles seulement quand il existe un vrai angle ;
- résumés d’événements écrits pour les visiteurs, pas comme des notes d’audit documentaire ;
- sources présentes sur les événements importants ;
- toutes les URLs de sources d’articles et d’événements répondent au moment de l’audit ;
- aucune source ne pointe vers une 404, 410, erreur serveur, soft-404, page d’accueil de remplacement ou URL inventée ;
- les archives utilisées sont consultables et correspondent bien au contenu cité.
- pour un parc majeur ou historiquement riche, la timeline couvre les grandes périodes, transformations et fermetures documentables ;
- les annonces récentes à effet durable ont été vérifiées et disposent d’un article lorsqu’un développement éditorial est justifié ;
- l’inventaire des attractions définitivement fermées et la timeline se recoupent sans omission emblématique inexpliquée ;
- aucune ouverture, réouverture, fermeture temporaire ou fermeture définitive de parkItem n’est dupliquée dans la timeline du parc, car ces événements sont portés par la timeline du parkItem concerné ;
- chaque jalon visible et article possède une image contextualisée trouvable ou une exception documentée.

### Audit résolution history

Avant publication :

- aucun événement `ParkItem` ne doit dépendre uniquement de `itemKey` ou `parkItemKey` ;
- les événements de parkItem existants doivent contenir `ownerId`, `parkItemId`, `itemId` et `contextParkId` explicites ;
- aucun article ne doit référencer une image par `imageKey` si cette clé n’est pas créée ou enregistrée dans le même JSON ;
- Preview doit retourner 0 erreur et 0 warning bloquant avant Apply ;
- les corrections d’articles après audit restent des reprises ciblées de l’étape 8, pas une nouvelle étape.

## Décision publication

Garder `adminReviewStatus: "ToReview"` tant qu’une relecture humaine reste nécessaire.

La commande `Complète le parc <nom>` s’arrête ici. Elle ne vaut jamais autorisation de publication. Présenter le tableau de couverture, les corrections éventuelles et une décision `prêt pour publication` ; attendre une demande explicite telle que `Publie le parc <nom>`.

Ne pas masquer un parc déjà public pendant un enrichissement courant. Toute dépublication ou masquage d’un contenu public exige une instruction spécifique, sauf correction de sécurité ou obligation légale traitée hors de ce parcours.

Ne passer `isVisible` à `true` que pour les entités :

- pertinentes ;
- sourcées ;
- correctement localisées ;
- sans warning bloquant ;
- prêtes pour le public.

### Après autorisation explicite de publication

1. Avant toute mutation de visibilité, obtenir un nouvel export complet frais du parc par la voie autorisée du mode courant. En mode Codex, contrôler d’abord l’état global des opérations puis utiliser le client `PARK_DATA_EDITOR`. En mode ChatGPT guidé, demander ce nouvel export à l’utilisateur par la surface d’administration prévue, attendre son fichier et ne jamais appeler `park-data-editor/*`. Rapprocher ensuite cet export de l’état audité et des réponses des éventuelles corrections ciblées, puis rejouer tous les contrôles bloquants sur l’état réellement en ligne. Toute différence inexpliquée suspend la publication jusqu’à une correction ciblée et une nouvelle validation. Cet export appartient au flux de publication séparément autorisé et ne remet pas en cause l’unique export complet obligatoire du parcours de complétion 0 à 9.
2. Publier de façon ciblée les images validées, puis les articles et contenus dépendants prêts, pendant que le nouveau parc reste masqué. Réutiliser les IDs d’images exportés ; ne pas réimporter les fichiers.
3. Vérifier les statuts, descriptions, images courantes et sources des parkItems publiables. Ne pas rendre visible un item legacy inconnu au seul motif que la consigne dit « tout publier ».
4. Passer le parc à `Validated` et visible en dernier.
5. Exécuter `HistoryDiagnostics` immédiatement après la mise en visibilité et comparer le résultat aux compteurs consignés à l'étape 8. Lorsqu'une frise de parc était attendue, exiger au moins deux faits publiés et sourcés, dont un jalon majeur, zéro bloqueur, `hasPublicHistory: true`, une réponse HTTP 200 de l'endpoint public de timeline et au moins deux éléments dans sa pagination. Vérifier séparément les historiques des parkItems majeurs et les routes publiques de chaque article attendu. Un simple événement d'ouverture isolé ne doit pas être présenté artificiellement comme une frise complète.
6. Si les événements attendus existent dans l'export mais ne sont pas publiés, effectuer une reprise ciblée de l'étape 8 : contrôler l'état global, exporter uniquement `History`, préparer un document `merge` avec `createIfMissing: false` et `replaceCollections: false`, puis exécuter Preview et Apply en série. La Preview ne doit contenir que les mutations historiques attendues, sans erreur ni warning. Ce rejeu sert à produire ou réparer les révisions HIST canoniques ; il ne crée jamais de second moteur, d'adaptateur de lecture ou d'état legacy. Refaire ensuite le diagnostic et les lectures publiques. Si le verdict reste négatif, suspendre la publication au lieu de masquer l'écart.
7. Contrôler anonymement la fiche publique, le logo, les attractions, les historiques et les articles dans les langues prises en charge. Inspecter aussi le rendu mobile réel des cartes de détails : aucun nom d'enum brut (`RollerCoaster`, `Operating`, etc.), code pays, GUID, ID de référence ou autre valeur technique ne doit être présenté au visiteur. Les constructeurs, exploitants et fondateurs liés doivent afficher leur nom résolu ; si la référence publique ne peut pas être résolue, masquer la ligne plutôt que révéler son ID. Ne pas traduire artificiellement les marques, noms de modèles ou désignations techniques établies comme `Alpine coaster`. Ce contrôle est bloquant avant l'annonce Facebook.
8. Recontrôler le score et lancer un Preview d'idempotence : aucune modification inattendue ne doit rester.

Une défaillance d’une annonce sociale ou d’un service périphérique ne doit pas être confondue avec l’échec de publication des données. Rapporter les deux résultats séparément et ne jamais appeler une route d’administration non autorisée pour compenser.

### Publication Facebook demandée explicitement

La publication du parc ou de ses contenus ne vaut pas demande de publication Facebook. Si l’utilisateur la demande séparément, Codex utilise exclusivement le client `PARK_DATA_EDITOR` : `ResolveFacebookPublication` fournit d’abord le texte automatique et le carrousel paginé des images éligibles, puis `PublishFacebook` envoie le lien.

- sans `Message`, conserver le texte bilingue automatique résolu pour la fiche parc, le parkItem, la vidéo ou la page ;
- avec un texte fourni par l’utilisateur, transmettre ce texte personnalisé ;
- sans `ImageId`, conserver l’image et les règles Open Graph actuelles ;
- avec une image, employer uniquement un ID public renvoyé pour cette même cible : image `PARK` du parc ou image `PARK_ITEM` du parkItem ;
- ne pas publier une seconde fois l’annonce automatique de première mise en visibilité d’un parc sans instruction explicite.

## Sortie attendue

Produire :

- une liste de corrections restantes ;
- ou un dernier JSON upsert ciblé ;
- ou une décision “prêt pour publication” avec risques résiduels.
- toujours le tableau de couverture chiffré et le registre final des lacunes.

Ne pas ouvrir un nouveau chantier de fond à cette étape. Les améliorations non bloquantes deviennent des lots séparés.

À la fin de la réponse, ajouter `Pertinence de la prochaine étape` et indiquer qu’aucune étape officielle ne suit l’étape 9. Dire que le parcours 0 à 9 est terminé ou lister les corrections ciblées restantes. Ne pas proposer une nouvelle étape de workflow : si une correction appartient à une étape déjà parcourue, la nommer comme reprise ciblée de cette étape.
