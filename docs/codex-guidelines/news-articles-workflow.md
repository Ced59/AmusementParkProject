# Articles d'actualité autonomes (fil « Actualités ») — workflow éditorial et technique

Date : 2026-12-28
Lot : 7.2.0
Projet : `amusement-parks.fun`

## 1. Ce que c'est

Le site publie un fil d'actualité autonome : des articles qui ne sont
rattachés ni à un parc, ni à un élément de parc, ni à une attraction
isolée. Le cas type est un fait d'actualité de fête foraine, de parc ou
de loisir qui n'a pas de fiche au catalogue. Un article peut, en plus,
être **lié** à des parcs ou des éléments existants (liens éditoriaux,
jamais une propriété).

- Surface publique : `/{langue}/actualites` (liste paginée, filtre par
  catégorie) et `/{langue}/actualites/{slug}` (article, slug propre à
  chaque langue).
- Bloc « Actualités » sur l'accueil, distinct du bloc « Derniers
  articles » qui, lui, ne montre que des articles d'histoire.
- Section d'administration « Actualités » (liste, édition du contenu
  source français et des champs partagés, publication, retrait,
  suppression d'un brouillon).
- Flux RSS par langue : `GET /news/feed/{langue}.xml` côté API.

## 2. Modèle et cycle de vie

Entité `NewsArticle` (collection Mongo `news-articles`), statuts
`Draft` → `InReview` → `Published` → `Retracted`. La création force le
statut `Draft`. La publication est un **geste explicite et séparé** de
l'enregistrement : elle valide la complétude (voir §4) puis pose
`PublishedAtUtc`. Le retrait est immédiat. La suppression est refusée
pour un article publié (retirer d'abord).

Champs : catégorie (`News`, `Safety`, `Opening`, `Project`, `Industry`,
`Event`), slugs/titres/chapôs/méta-descriptions localisés
(`LocalizedText`, 8 langues), blocs typés (`Heading`, `Paragraph`,
`Quote`, `Image`, `FactBox`, `SourceNote`), **auteur en champ libre**
(`AuthorName`, nom affiché ; la signature nominative ou « rédaction »
se décide à la publication, jamais dans le code), date de l'événement,
lieu structuré (nom, ville, pays), sources structurées (titre, éditeur,
date, URL), image principale avec crédit et marqueur « illustration »,
liens optionnels vers parcs et éléments.

## 3. Alimentation par le park data editor

Famille `park-data-editor/news`, client officiel
`tools/codex/park-data-editor.mjs` :

- `PreviewNewsArticle -InputPath <fichier.json>` : validation complète
  (complétude de publication + conflits de slug) **sans aucun effet de
  bord**. C'est le gate avant tout envoi.
- `ApplyNewsArticle -InputPath <fichier.json>` : crée ou met à jour le
  brouillon (la création reste en `Draft`).
- `PublishNewsArticle -ArticleId <id>` : publication explicite, après
  validation du contenu par le propriétaire.
- `RetractNewsArticle -ArticleId <id>` : retrait explicite.

**Image principale autonome (7.3.0)** : un article peut posséder ses
propres images, sans aucun rattachement à un parc. L'import passe par le
flux photo habituel du client officiel avec la catégorie `NEWS_ARTICLE`
et le type de propriétaire `NEWS_ARTICLE`, l'identifiant de l'article
comme `OwnerId` :

- `ImportPhoto` (source publique, fichier local, métadonnées complètes
  en 8 langues — textes alternatifs, légendes et crédits) téléverse,
  rattache l'image à l'article et pose ses métadonnées.
- L'identifiant d'image obtenu se renseigne ensuite dans le champ
  `HeroImageId` du lot d'article (avec `HeroImageCredit` et le marqueur
  `HeroImageIsIllustration` quand la photo n'est pas celle de
  l'événement), appliqué par un nouvel `ApplyNewsArticle` ciblé.

Ne jamais rattacher une image d'article à un parc ou à un élément qui ne
correspond pas au sujet pour contourner l'import : la propriété
`NEWS_ARTICLE` est la voie normale.

Le format d'entrée est le DTO d'upsert (`NewsArticleUpsertRequestDto`) :
les textes localisés sont des listes `{languageCode, value}`, jamais
des objets indexés par langue. Il n'y a **aucun gate historique** sur
cette famille : un article d'actualité n'est pas un fait d'histoire et
ne passe pas par la validation des timelines.

## 4. Consignes éditoriales « actualité » (permanentes)

- **Sources obligatoires** : au moins une source structurée (titre,
  éditeur, URL) pour publier ; les faits sensibles (accidents, enquêtes,
  mises en cause) exigent une source institutionnelle ou judiciaire
  quand elle existe.
- **Conditionnel tant que ce n'est pas établi** : ce qui relève d'une
  enquête en cours, d'une piste ou d'une déclaration rapportée est écrit
  au conditionnel et attribué (« selon le parquet », « d'après… »).
- **Présomption d'innocence** : une personne gardée à vue, mise en
  examen ou poursuivie n'est jamais présentée comme coupable ; ne pas
  nommer un suspect quand la source officielle ne le nomme pas.
- **Jamais de putaclic** : titre factuel qui dit le sujet, pas de
  superlatif, pas de teasing, pas d'image choc. Pour un drame : ton
  sobre, faits, contexte, sources. C'est le même credo pour la
  publication Facebook (§6).
- **Photo** : crédit obligatoire quand l'image est réutilisée ; si la
  photo n'est pas celle de l'événement, cocher « illustration » — la
  légende publique le dit alors explicitement. Ne jamais laisser croire
  qu'une photo d'illustration montre l'attraction ou le lieu exact de
  l'événement.
- **Pas de formulation « IA »** dans les textes publics, comme partout
  sur le site.
- L'auteur est le champ `AuthorName` de l'article : le renseigner à la
  rédaction, le trancher (nom propre ou « rédaction ») à la publication.

## 5. SEO — règles et garde-fous

- JSON-LD `NewsArticle` sur la page article : auteur = champ de
  l'article (Person) ou l'organisation à défaut, dates éditoriales
  réelles (`datePublished`, `dateModified`), image principale.
- Sitemap Google Actualités : un fichier **par langue**
  `sitemap-news-{langue}.xml`, référencé depuis l'index `/sitemap.xml`,
  avec uniquement les articles **publiés depuis moins de 48 h**
  (fenêtre Google Actualités) et les métadonnées `<news:news>` (nom de
  publication « Amusement Parks Fun », langue, date de publication,
  titre). Au-delà de 48 h, l'article reste dans l'archive par langue
  `news-articles-{langue}.xml` du sitemap classique et dans le fil. La
  clé de section et le nom de fichier restent alignés
  (`sitemap-news`) : c'est ce qui rend la section résoluble par son
  nom de fichier public et récupérable par le snapshot statique SEO.
- Hreflang de l'article : uniquement les langues où l'article a un slug
  **et** un titre publiés ; `x-default` sur le français quand il existe.

### Aucune seconde URL pour les articles d'histoire

Règle permanente (arbitrage du propriétaire, 28 décembre 2026) :

- Les articles d'histoire gardent **une seule URL canonique**,
  `/{langue}/park/.../history/{slug}`, et leur JSON-LD `Article`
  existant. Il n'existe **aucune** route `/actualites/{slug}` pour eux
  et aucun doublon dans les sitemaps : le provider sitemap-news
  n'émet que des `NewsArticle`, l'archive news-articles aussi.
- Le fil `/actualites` et le bloc d'accueil peuvent **mettre en avant**
  un article d'histoire par une carte : la carte pointe vers l'URL
  canonique d'histoire (même mapper que le bloc « Derniers articles »
  de l'accueil). Le fil agrège des **cartes**, il ne duplique pas des
  **pages**. Canonical et hreflang des articles d'histoire sont
  inchangés.
- Les routes `/actualites/{slug}` ne servent **que** les `NewsArticle`
  autonomes.

## 6. Facebook

La publication Facebook d'un article d'actualité est **possible, y
compris pour les drames**, et reste un geste **explicite et séparé** de
la publication de l'article — jamais automatique.

Elle passe par le workflow social générique du park data editor
(`ResolveFacebookPublication` puis `PublishFacebook` sur l'URL publique
`/{langue}/actualites/{slug}`) : le brouillon est résolu depuis l'URL,
le texte est personnalisable, l'image éligible est l'image principale
de l'article (et elle seule), et la reprise après échec ne crée pas de
doublon. Le texte par défaut d'un article d'actualité est factuel
(titre + lien), sans ton festif ; le credo permanent s'applique :
factuel, jamais putaclic, pour tous les sujets.

## 7. Ce qui reste à prouver en production

- Rendu réel des pages liste et article dans les 8 langues (desktop et
  mobile, clair et sombre).
- `sitemap-news-{langue}.xml` servi en public dans la fenêtre de 48 h
  suivant la première publication, et index `/sitemap.xml` statique
  republé avec les sections d'actualités après régénération.
- Publication de bout en bout du premier article via le park data
  editor (Preview → Apply → Publish) et preuve du contenu servi.
- Brouillon Facebook résolu depuis l'URL publique du premier article.
