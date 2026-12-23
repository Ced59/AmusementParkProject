# Étape 4 — Descriptions longues localisées

Objectif : produire les descriptions publiques longues, naturelles et utiles dans les 8 langues, sans saturer le contexte.

## Lire avant de commencer

- `park-data-integration-orchestrator.md`
- `park-graph-upsert-enums.md` si le lot contient aussi des champs structurés

## État de référence requis

Dans les deux modes, utiliser le registre consolidé et les réponses validées de l’inventaire, sans nouvel export complet. Les descriptions doivent viser les IDs, noms, zones et statuts réellement acceptés ; demander une section ciblée seulement si l’un de ces éléments manque réellement.

## Langues attendues

Les 8 langues publiques sont :

- `fr`
- `en`
- `de`
- `nl`
- `it`
- `es`
- `pl`
- `pt`

Reprendre les codes de langue présents dans l’export si l’état existant diffère.

### Responsabilité de traduction

Codex produit et assume lui-même la version finale de chacune des huit langues. Pour chaque bloc, il doit préserver les faits, le temps verbal, les noms propres, la structure HTML, le niveau de détail et la nuance du texte source tout en écrivant dans un idiome naturel pour la langue cible.

Une traduction issue d’un moteur, d’une API, d’un navigateur ou d’un autre générateur ne constitue jamais un contenu terminé. Elle peut seulement servir de comparaison ponctuelle pour un terme ou une variante. Codex doit rédiger ou réécrire substantiellement le texte, puis relire l’intégralité du corpus langue par langue avant tout `Preview`. Copier une sortie automatique, effectuer seulement quelques remplacements de noms propres ou valider le lot sur la seule absence d’erreur JSON est interdit.

La validation personnelle de Codex couvre au minimum : sens et faits inchangés, naturel de chaque phrase, vocabulaire propre au parc, accords et ponctuation, absence de calque du français ou de l’anglais, cohérence des noms officiels et parité de tous les blocs. Si Codex ne peut pas garantir cette qualité dans une langue, le lot reste incomplet et n’est pas appliqué.

### Encodage Unicode obligatoire

Écrire directement en Unicode tout caractère qui doit être lu par le visiteur, dans les huit langues et dans chaque famille de texte : descriptions, noms localisés, titres, sous-titres, résumés, paragraphes, libellés, raisons, conditions, textes d’images et cartes officielles. Une apostrophe typographique doit donc être `’`, jamais `&rsquo;` ou `&#8217;` ; un caractère accentué doit être littéral, jamais une entité telle que `&eacute;`.

Dans un champ de texte brut, aucune entité HTML nommée ou numérique n’est admise. Dans un champ HTML riche, conserver les balises prévues mais écrire aussi la ponctuation et les lettres en Unicode ; seules `&amp;`, `&lt;` et `&gt;` peuvent rester encodées lorsqu’elles sont nécessaires pour représenter littéralement ces signes sans altérer le balisage.

Les textes des blocs d’articles historiques sont des champs de texte brut, car l’interface les affiche par interpolation : ils suivent donc la règle « zéro entité ». Les séquences doublement encodées telles que `&amp;rsquo;`, `&amp;#8217;` ou `&amp;amp;` sont toujours interdites, y compris dans le HTML riche.

Avant chaque `Preview`, analyser le JSON brut, avant tout décodage ou retrait des balises, avec le motif `&(?:#[0-9]+|#x[0-9A-Fa-f]+|[A-Za-z][A-Za-z0-9]+);`, puis rechercher aussi les références masquées derrière `&amp;`. Toute occurrence doit être relue : zéro entité est attendu dans les champs de texte brut et, dans le HTML riche, toute occurrence autre qu’un échappement structurel simple parmi les trois autorisés bloque le lot. Ne jamais considérer un affichage correct dans un autre composant ou un contrôle effectué après `HtmlDecode` comme une preuve de conformité.

Si un script ou un shell oblige ponctuellement à écrire une entité pour éviter un conflit de syntaxe, le script doit la décoder exactement une fois avant la sérialisation JSON. Il faut ensuite reparcourir la valeur réellement sérialisée, pas seulement le littéral du script. Les fichiers de travail, requêtes et registres sont écrits explicitement en UTF-8 ; aucune conversion implicite entre pages de codes, aucun double encodage et aucune réparation par remplacement global ne sont autorisés.

## Découpage anti-saturation

Ordre recommandé :

1. Description du parc seul.
2. Descriptions des zones.
3. ParkItems majeurs par lots de 5 à 8.
4. ParkItems secondaires par lots de 8 à 12.
5. Attractions définitivement fermées et autres items historiques par lots dédiés.
6. Restaurants, boutiques, services, parkings et hôtels par familles.

Ne pas rédiger toutes les descriptions d’un grand parc en une seule réponse.

## Niveau de longueur

- Parc majeur : description riche, structurée en plusieurs paragraphes courts.
- Parc local : description plus courte, mais spécifique et utile.
- Zone : ambiance, rôle dans la visite, repères concrets.
- Attraction : expérience observée, rythme, ambiance, place dans le parc.
- Restaurant, boutique, service : utilité réelle et identité visible, sans phrase vide.
- Référence : biographie réutilisable et non centrée uniquement sur le parc du lot.

### Contrat de profondeur pour un parc majeur

Le format observé sur une fiche de référence riche fournit un seuil de vigilance reproductible, sans devenir un gabarit à copier :

- description du parc : viser environ 280 à 500 mots visibles dans la langue de rédaction, avec au moins 3 intertitres `<h2>` spécifiques et 5 paragraphes `<p>` développés ;
- description d’un parkItem publiable : viser environ 120 à 200 mots visibles dans la langue de rédaction, avec au moins 2 intertitres `<h2>` spécifiques et 3 paragraphes `<p>` développés ;
- conserver la même hiérarchie, les mêmes faits et une profondeur comparable dans les huit langues ; une langue naturellement plus compacte peut compter moins de mots, mais aucun axe ni paragraphe ne doit disparaître ;
**Format court.** Les bandes de longueur sont des signaux d'audit, jamais des objectifs. Quand la matière documentée d'une entité est mince, le format court est un format complet : il ne constitue ni une lacune ni une exception, il n'a pas à être justifié par une recherche supplémentaire et il ne se compense pas par des paragraphes généraux. Le critère n'est pas le nombre de mots mais le test de la phrase « pleine » : chaque phrase doit contenir au moins un élément nommable — un fait, un objet, un lieu, un geste, un nom propre — propre à l'entité. Une phrase qui échoue à ce test se supprime ; elle ne se remplace pas par une autre phrase générale. Une fiche courte dont toutes les phrases sont pleines est livrable en l'état ; une fiche dans la bande dont une phrase est vide ne l'est pas.

Ces nombres sont des signaux d’audit. Atteindre 120 mots avec des généralités, répéter une idée ou étirer une phrase reste un échec éditorial. À l’inverse, une exception sourcée et précisément justifiée vaut mieux qu’un texte artificiel.

### Titres et descriptions de vidéos

Les titres et descriptions de vidéos sont des textes publics au même titre que les descriptions : même responsabilité de traduction assumée par l’opérateur, même encodage Unicode. Contrairement aux descriptions du parc et de ses éléments, une vidéo n’a pas à couvrir les huit langues : sans parole (onride, offride, ambiance), elle vaut pour toutes les langues avec `languageCodes` vide ; avec parole ou commentaire, elle se déclare dans la ou les langues réellement parlées, avec des textes dans ces langues. La charte s’applique à chaque langue déclarée, sans exiger les autres (voir la règle complète dans le workflow API, section « Vidéos dans le graphe parc »). Ce sont des champs de texte brut : la règle « zéro entité HTML » s’y applique intégralement.

La description d’une vidéo est courte mais spécifique : elle dit ce que la vidéo montre réellement — l’attraction ou le lieu filmé, le type de vue (embarquée, externe, visite du lieu), le parc, et le format lorsqu’il est établi. Elle n’est jamais inventée, jamais dérivée mécaniquement du titre et jamais un gabarit répété d’une vidéo à l’autre en ne changeant que le nom de l’attraction. Aucune caractéristique non établie — tracé, sensations détaillées, durée du parcours, élément non visible — ne doit y être affirmée ; les données techniques restent dans les champs structurés de la vidéo.

Le titre localisé, le type déclaré (`OnRide`, `OffRide`, `Walkthrough`, …) et le rattachement (le parc ou l’élément filmé) doivent décrire la même vidéo ; toute incohérence entre ces trois signaux bloque le lot jusqu’à correction.

### Architecture éditoriale attendue

**L'architecture est un défaut, pas un gabarit.** La structure ci-dessous sert de point de départ pour une fiche isolée. À l'intérieur d'un même parc, deux fiches ne doivent pas suivre le même plan : mêmes angles dans le même ordre (identité, puis expérience, puis mémoire, par exemple) valent clonage, même si aucune phrase n'est répétée. Varier l'ordre et le choix des angles d'une fiche à l'autre ; quand une fiche n'a de matière que pour un angle, elle garde cet angle seul plutôt que de rejouer le plan complet. Le contrôle anti-gabarit de l'étape 9 compare aussi les plans : la suite des angles de chaque fiche du parc est relevée et deux plans identiques bloquent le lot comme un paragraphe cloné.

La structure visuelle peut rester cohérente d’une fiche à l’autre, mais chaque contenu développe des angles propres :

1. un premier intertitre qui nomme l’identité, le décor ou la promesse singulière de l’entité ;
2. deux paragraphes complémentaires sur ce que l’on voit, le récit, le mouvement, l’ambiance, les saveurs, les objets ou l’usage réel selon le type ;
3. un second intertitre qui ouvre un autre angle spécifique, par exemple la scénographie, le rapport au paysage, la mémoire du parc ou l’identité du lieu ;
4. un dernier paragraphe qui approfondit cet angle sans conseil d’itinéraire, classement de public ni conclusion passe-partout.

Pour une attraction fermée, les trois paragraphes restent au passé et couvrent l’expérience, l’identité visible et la place historique ou le remplacement documenté. Pour un restaurant, une boutique, un hôtel, un service ou un spectacle, développer le cadre, l’offre réellement identifiable et la personnalité du lieu ; ne jamais allonger une simple liste de produits ou de fonctions.

## Règles rédactionnelles à préserver

Ne pas modifier la charte pour rendre les textes techniques. Les descriptions restent publiques, naturelles et user friendly.

Une description doit aider un visiteur réel à comprendre ce qu’il va voir, l’ambiance du lieu, le type d’expérience proposée, l’identité propre de l’entité et pourquoi elle mérite d’être remarquée.

Elle décrit l’entité, pas l’emploi du temps du lecteur. Le texte peut expliquer un rythme calme, familial ou intense lorsqu’il s’agit d’une caractéristique réelle de l’expérience, mais il ne doit jamais prescrire à quel moment venir, à quel profil réserver l’activité ou comment l’insérer entre deux files.

Le temps verbal et les promesses doivent suivre `park.status` : futur et formulations de projet pour `Planned`/`UnderConstruction`, fermeture temporaire explicite pour `TemporarilyClosed`, passé pour `ClosedDefinitively`, et projet non réalisé pour `Cancelled`. Ne jamais inviter à visiter, annoncer une disponibilité actuelle ou transformer une promesse de projet en équipement existant hors de `Operating`.

Avant de valider une description, se demander : est-ce qu’un visiteur du parc pourrait lire ce texte sur son téléphone et le trouver utile, naturel et agréable ? Si la réponse est non, réécrire.

Priorités en cas de doute :

1. Exactitude factuelle.
2. Utilité visiteur.
3. Clarté mobile.
4. Ton naturel.
5. SEO discret.
6. Structure HTML propre.
7. Cohérence multilingue.

Le style attendu est naturel, éditorial, spécifique au lieu, agréable à lire, orienté visiteur, non mécanique, non cloné d’un parc à l’autre et sans remplissage.

Cette charte s’applique à tout texte public produit dans les étapes suivantes, notamment titres, résumés, articles, textes alternatifs, légendes d’images et titres et descriptions de vidéos. Aucun de ces textes ne doit ressembler à un champ rempli automatiquement, à une fiche technique, à une note de contrôle ou à une explication du processus d’intégration.

La règle porte sur chaque contenu, pas seulement sur les familles de doublons. Des phrases comme « appartient à l'univers de … et à l'identité du parc », « prolonge l'atmosphère de … par son architecture et son offre » ou leurs équivalents traduits ne décrivent pas la scène ni l'expérience : elles sont mécaniques même si elles n'apparaissent qu'une fois. Retirer le nom de l'entité et du land doit laisser une observation concrète, singulière et vérifiable ; sinon le texte est à réécrire.

**Mots-valises.** Les mots qui résument sans montrer — présence, univers, promesse, ambiance, identité, atmosphère, prolonge, s'inscrit, complète, incarne — ne sont admis que si la même phrase nomme l'élément concret et vérifiable qui les justifie : un objet, un lieu, un nom propre, un fait. « Les étangs donnent au lieu une présence particulière » est interdit ; la phrase doit dire ce que les étangs font là (les pédalos y circulent, le mini-golf les borde) ou perdre le mot. Un mot-valise non ancré se réécrit ou se supprime, dans les huit langues.

Une description ne déroule jamais la séquence d’un dispositif. Vitesse, durée, capacité, nombre de sièges ou de véhicules, détail du tracé, enchaînement des inversions, rotations, accélérations, retenues et principe de fonctionnement appartiennent aux champs structurés. Les convertir en phrases complètes ne les rend pas éditoriaux.

**Nommer le type n'est pas de la technique.** Le type d'une attraction, dit dans les mots du visiteur — reverse bungee, mini grande roue, tour de chute, bateau à bascule, train de la mine — fait partie de ce que le visiteur voit et cherche ; il se nomme dès la première phrase de la fiche. Restent interdits dans la prose : les mesures chiffrées (vitesse, durée, capacité, nombre de sièges ou de véhicules) et l'enchaînement mécanique du dispositif. Une fiche qui ne dit jamais ce qu'est l'attraction, et ne parle que de sensations, échoue au même titre qu'une fiche technique.

Un nom physique reste possible lorsqu’il désigne naturellement ce que le visiteur voit ou le sujet même du lieu : un train dans un chemin de fer, un bateau sur une rivière, des voies dans un diorama. En revanche, l’accumulation de termes comme « rails », « tracé », « structure », « véhicule », « siège », « rotation », « accélération » ou leurs équivalents traduits est un signal bloquant. Relire alors le paragraphe en retirant le nom de l’entité : s’il ne reste qu’une explication de mouvement ou de construction, le réécrire autour du décor, du récit, de l’atmosphère, des sensations et de l’héritage.

Interdit dans les descriptions :

- restrictions d’accès ;
- tailles ;
- âge conseillé sous forme réglementaire ;
- tarifs ;
- horaires ;
- dates d’ouverture ;
- détails techniques bruts ;
- coordonnées GPS ;
- notes d’administration ;
- notes de complétude ;
- jargon admin ;
- explication d’upsert, de SEO ou de base de données.

Formulations interdites :

- “ce que ça apporte à la journée” ;
- “ce que ça apporte au groupe” ;
- “comment l’intégrer dans la journée” ;
- “quand cela devient utile” ;
- “pour une fiche visiteur” ;
- “à référencer” ;
- “contenu public” ;
- “élément de parc” ;
- “dans la base” ;
- “upsert” ;
- “SEO” dans un texte public.
- “garde cette attraction pour…” ou “choisis-la si…” ;
- “place-la entre…” ou “intègre-la dans la journée” ;
- “une pause entre les files, véhicules ou grandes attractions” ;
- “une expérience utile pour varier le parcours” ;
- “une place claire dans la visite ou le programme de la journée” ;
- les équivalents traduits de ces consignes ou paragraphes de secours dans les sept autres langues.

Éviter aussi les introductions répétitives : “Situé dans…”, “Cette attraction propose…”, “Idéal pour…”, “Cette zone permet…”.

## Contrôle anti-gabarit sur tout le corpus

La présence de huit textes et de noms différents ne suffit pas. Avant Apply puis à l’étape 9 :

1. retirer temporairement les `<h2>`, le nom de l’entité et les balises de mise en forme pour comparer les corps de texte ;
2. repérer les paragraphes identiques, quasi identiques et les mêmes enchaînements de phrases dans chaque langue ;
3. rechercher les familles de formulations d’itinéraire, de classement interne et de remplissage, pas seulement une liste exacte de mots interdits ;
4. relire manuellement chaque groupe détecté et réécrire avec des faits propres à l’entité ;
5. refaire ce contrôle sur l’export complet frais précédant l’étape 9, car un titre différent peut masquer un corps de paragraphe cloné.

Un même fait peut naturellement employer un vocabulaire proche, mais deux entités distinctes ne doivent pas partager un paragraphe passe-partout. Les traductions allemande et néerlandaise, comme toutes les autres, ne peuvent pas servir de versions de secours plus génériques que le français ou l’anglais.

**Test de transférabilité, paragraphe par paragraphe.** Avant chaque `Preview`, l'opérateur applique le test à chaque paragraphe de chaque fiche du lot, pas au corpus en bloc : retirer le nom de l'entité ; si le paragraphe peut décrire une autre entité de même catégorie par simple remplacement du nom, il est réécrit avant `Preview`. Le résultat est consigné paragraphe par paragraphe dans le registre du lot (fiche, paragraphe, verdict : propre / réécrit). Une attestation globale du type « aucune phrase transférable » ne vaut pas contrôle et ne remplace pas ce relevé.

**L'architecture est un défaut, pas un gabarit.** La structure ci-dessous sert de point de départ pour une fiche isolée. À l'intérieur d'un même parc, deux fiches ne doivent pas suivre le même plan : mêmes angles dans le même ordre (identité, puis expérience, puis mémoire, par exemple) valent clonage, même si aucune phrase n'est répétée. Varier l'ordre et le choix des angles d'une fiche à l'autre ; quand une fiche n'a de matière que pour un angle, elle garde cet angle seul plutôt que de rejouer le plan complet. Le contrôle anti-gabarit de l'étape 9 compare aussi les plans : la suite des angles de chaque fiche du parc est relevée et deux plans identiques bloquent le lot comme un paragraphe cloné.

## Règles par type de description

- Parc majeur : introduction immersive, identité du parc, grandes familles d’expériences, ambiance générale, intérêt pour différents profils de visiteurs, conclusion naturelle.
- Parc local : texte spécifique et utile sans inventer une importance excessive.
- Parc ou item en général : éviter les superlatifs non sourcés, ne pas masquer les incertitudes et ne jamais promettre une expérience non vérifiée.
- Zone : espace vécu, ambiance, décor, rôle dans la visite, points d’intérêt, logique de circulation si utile.
- Attraction : expérience ressentie, observations visibles, rythme, ambiance, place dans le parc, sensations fiables.
- Restaurant, boutique, service : type de lieu, ambiance, utilité réelle, positionnement, particularité visible ou nommable.
- Fondateur, exploitant, constructeur : biographie factuelle, réutilisable, prudente, non centrée artificiellement sur le parc courant.
- Attraction définitivement fermée : raconter naturellement l’expérience qu’elle proposait et sa place dans le parc au passé, sans la présenter comme encore visitable ni réduire le texte à ses dates et caractéristiques.

Les descriptions ou biographies de références peuvent être traitées ici seulement si le lot est explicitement consacré à du texte localisé. Sinon, les compléter à l’étape 5. Dans tous les cas, ne pas considérer une référence importante comme complète si elle n’a pas de biographie ou description fiable dans les 8 langues, sauf absence de sources documentée.

## Exactitude et anti-duplication

- Ne jamais présenter comme certaine une date, un constructeur, une zone, une attraction, une ouverture, une fermeture ou une photo non vérifiée.
- Si une information est incertaine, la documenter dans `metadata.notes` ou l’omettre.
- Ne jamais copier-coller une description d’un parc à l’autre.
- Même pour deux attractions de même type, varier l’angle, le vocabulaire, le rythme, les détails spécifiques et le contexte.
- Le SEO doit rester discret et naturel.

## JSON attendu

Sections possibles :

- `park.descriptions`
- `zones[].descriptions`
- `items[].descriptions`
- `references.*.biography` ou `references.operators[].description` si le lot cible des références

```json
{
  "documentType": "AmusementParkParkGraphUpsert",
  "schemaVersion": "2026-09-05",
  "mode": "merge",
  "metadata": {
    "source": "codex-rich-descriptions",
    "targetParkId": "id-du-parc",
    "targetParkName": "Nom du parc",
    "step": "04-descriptions-items-lot-1",
    "notes": "Lot limité à 6 attractions majeures."
  },
  "identity": {
    "parkId": "id-du-parc",
    "name": "Nom du parc"
  },
  "items": [
    {
      "id": "id-item-exporte",
      "key": "item-key",
      "name": "Nom de l’item",
      "descriptions": [
        { "languageCode": "fr", "value": "<p>Description française naturelle.</p>" },
        { "languageCode": "en", "value": "<p>Natural English description.</p>" }
      ]
    }
  ]
}
```

## Contrôles avant livraison

- Les 8 langues sont présentes pour chaque entité du lot, sauf décision explicitement documentée.
- Les traductions sont naturelles, pas mot à mot.
- Chaque traduction finale a été rédigée ou substantiellement réécrite et validée par Codex ; aucune sortie automatique brute ne subsiste.
- Le français public utilise un ton direct et informel quand le contexte s’y prête.
- Les textes localisés utilisent les accents, diacritiques, ponctuations et caractères propres à chaque langue.
- Le JSON réellement envoyé contient les caractères Unicode attendus et aucune entité HTML textuelle, séquence de mojibake (`Ã…`, `Â…`, `â€™`, etc.) ni caractère de remplacement `�` dans le corpus public.
- Les textes sont reparsés depuis le fichier UTF-8 sérialisé avant `Preview` ; un contrôle limité aux variables en mémoire ou au rendu du navigateur ne suffit pas.
- Aucun texte ne réemploie mécaniquement la même structure d’un item à l’autre.
- Pour un parc majeur, la description du parc respecte normalement `3 h2 / 5 p` et chaque parkItem publiable `2 h2 / 3 p`, avec toute exception plus courte sourcée et inscrite dans les lacunes.
- Le corpus mesure les mots visibles après décodage HTML : signaler les fiches du parc hors de la bande 280–500 mots et les parkItems hors de la bande 120–200 mots, puis relire au lieu de les gonfler mécaniquement.
- Les huit langues conservent la même hiérarchie de blocs et tous les axes factuels ; comparer aussi leurs longueurs relatives pour repérer une traduction amputée.
- Aucun corps de paragraphe n’est dupliqué entre entités après retrait du titre et du nom, sauf citation ou fait commun explicitement justifié.
- Aucune description ne donne de conseil d’itinéraire ou ne classe l’entité selon son utilité dans la journée.
- Le HTML reste simple : `<p>`, `<h2>`, `<h3>`, `<ul>`, `<li>`, `<strong>` si utile, sans structure lourde ou décorative.
- Aucune information structurée ne pollue la narration.
- Un balayage par familles de vocabulaire mécanique est suivi d’une relecture manuelle : un mot concret légitime n’est pas interdit isolément, mais tout groupe dense ou toute succession opératoire est réécrit.
- Aucun nombre de vitesse, durée, capacité, sièges ou véhicules ne subsiste dans la description lorsqu’un champ structuré peut le porter.
- Le texte donne envie de lire sans survente.
- Le texte ne ressemble pas à une fiche interne.
- Toute attraction publiable, y compris annoncée, en construction ou définitivement fermée, possède ses 8 descriptions naturelles, sauf lacune de source précisément documentée.

## Après Apply

Avant le lot de descriptions suivant ou avant les images, contrôler la réponse Apply, reporter ses changements et compteurs dans le registre consolidé et continuer sans export complet ; demander seulement un export ciblé si la réponse est ambiguë ou si un identifiant nouvellement créé est indispensable. L’unique export complet obligatoire reste celui qui précède immédiatement l’étape 9.

À la fin de la réponse, ajouter `Pertinence de la prochaine étape` pour l’étape 5 — Images et références. Si aucune image fiable, créditable ou techniquement importable n’a été trouvée après une recherche réelle, indiquer `probablement inutile` ou `à décider` avec la raison. Si l’étape 5 est `probablement inutile`, appliquer la règle de proche en proche de l’orchestrateur jusqu’à la prochaine étape officielle `utile` ou `à décider`. En mode ChatGPT, attendre la décision utilisateur ; en mode Codex autonome, consigner la non-applicabilité et continuer selon l’orchestrateur.
