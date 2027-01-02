# Workflow API autonome réservé à Codex et Muse

Version : **2026-12-23-r9**

Rôle : **PARK_DATA_EDITOR**

Clients officiels : `tools/codex/park-data-editor.ps1` (Windows) et `tools/codex/park-data-editor.mjs` (Linux, zéro dépendance)

Ce document complète le parcours officiel des étapes 0 à 9 lorsque **Codex** ou **Muse** exécute lui-même les exports, Preview, Apply, contrôles et uploads par API. Il ne remplace aucune règle éditoriale ou métier des fichiers `park-data-integration-steps/`.

Dans ce document, « l’opérateur », c’est Codex ou Muse : les deux seuls à pouvoir utiliser un jeton `PARK_DATA_EDITOR`, avec le même périmètre et les mêmes garde-fous. Quand le texte dit « Codex », il vaut pour les deux, sauf pour tout ce qui touche au coffre Windows et aux actions `SaveAccountCredential`, `RegisterAccount`, `CreateToken`, `SaveToken` et `ClearToken`, réservées au client PowerShell. Muse, lui, ne voit jamais le mot de passe du compte : il reçoit son jeton uniquement par la remise chiffrée décrite en annexe, et ne crée ni ne renouvelle de jeton. Publier un parc, un article ou un message Facebook demande toujours une instruction explicite séparée du propriétaire, quel que soit l’opérateur.

## Le parcours en résumé

Pour compléter un parc par l’API :

1. Obtenir un jeton : le chemin normal ci-dessous, le cycle de vie complet en annexe.
2. Vérifier l’état global avec `Status` avant toute opération coûteuse.
3. Travailler étape par étape selon la boucle des étapes : état local tenu à jour, JSON limité à l’étape, `Preview`, lecture complète, `Apply` avec le reçu.
4. Juste avant l’étape 9, faire l’unique export complet du parcours : c’est l’état de référence de l’audit final.
5. Auditer, puis s’arrêter. La publication demande une instruction séparée.

Le reste du document détaille chaque point, dans l’ordre où l’opérateur en a besoin.

## Sommaire

- [Index des blocages fréquents](#index-des-blocages-fréquents)
- [Contrat de la commande `Complète le parc <nom>`](#contrat-de-la-commande-complète-le-parc-nom)
- [Isolation du workflow ChatGPT](#isolation-du-workflow-chatgpt)
- [Ce que le serveur garantit](#ce-que-le-serveur-garantit)
- [Compte et jeton, le chemin normal](#compte-et-jeton-le-chemin-normal)
- [Routes API autorisées](#routes-api-autorisées)
- [Travailler à plusieurs sur le même serveur](#travailler-à-plusieurs-sur-le-même-serveur)
- [Exporter un parc](#exporter-un-parc)
- [La boucle des étapes](#la-boucle-des-étapes)
- [Parcours par étape](#parcours-par-étape)
  - [Étape 5 : les images](#étape-5--les-images)
  - [Étape 7 : les tarifs](#étape-7--les-tarifs)
  - [Étape 8 : ouvrir le gate historique](#étape-8--ouvrir-le-gate-historique)
- [Opérations transverses](#opérations-transverses)
  - [Vidéos dans le graphe parc](#vidéos-dans-le-graphe-parc)
  - [Suppression contrôlée](#suppression-contrôlée)
- [Audit final](#audit-final)
- [Opérations à la demande](#opérations-à-la-demande)
  - [Publication Facebook](#publication-facebook)
- [Annexe : cycle de vie du jeton](#annexe--cycle-de-vie-du-jeton)

## Index des blocages fréquents

| Symptôme | Cause probable | Où regarder |
|---|---|---|
| `429` avec `park-data-editor.operation-busy` | une opération coûteuse est déjà en cours | [Travailler à plusieurs sur le même serveur](#travailler-à-plusieurs-sur-le-même-serveur) |
| `401` inattendu | jeton expiré, révoqué, ou rôle retiré | [Annexe : cycle de vie du jeton](#annexe--cycle-de-vie-du-jeton) |
| HTTP 413 sur un upload ou un gros document | enveloppe limitée à 1 Mio, image source au-delà de 960 Kio | [Étape 5 : les images](#étape-5--les-images) ; [Étape 8, méthode](#méthode) |
| Reçu de Preview refusé à l’Apply | reçu de plus de 30 minutes, ou JSON modifié depuis le Preview | [La boucle des étapes](#la-boucle-des-étapes), point 9 |
| Réponse d’Apply perdue | coupure réseau après l’envoi | [La boucle des étapes](#la-boucle-des-étapes), point 10 ; [Exporter un parc](#exporter-un-parc) |
| Faits d’histoire bloqués en brouillon | fiche sujet invisible ou non validée | [Étape 8, pièges connus](#pièges-connus) |

## Contrat de la commande `Complète le parc <nom>`

Cette commande courte autorise l’opérateur à :

- rechercher le parc et ses doublons ;
- exécuter toutes les étapes 0 à 9 applicables, en autant de lots que nécessaire ;
- rechercher les données actuelles, tarifaires, historiques et récentes ;
- exécuter Preview et Apply, importer les images, contrôler chaque réponse, tenir un état local consolidé et corriger jusqu’à un audit final propre, précédé d’un export complet récent ;
- fournir un tableau de couverture chiffré et un état `prêt pour publication`.

Elle ne l’autorise pas à publier le parc, ses nouveaux contenus ou ses images, ni à supprimer, masquer un parc déjà public, nettoyer une entité ancienne ambiguë, gérer des utilisateurs ou appeler une route d’administration hors des routes autorisées. La publication exige une nouvelle instruction explicite, après l’audit de l’étape 9.

L’opérateur enchaîne les étapes sans demander à l’utilisateur de relancer quoi que ce soit. Une étape non applicable est consignée, puis on passe à la suivante. On ne s’arrête que pour quatre raisons : une décision qui revient au propriétaire, une identité ambiguë, un droit technique manquant, ou un blocage incorrigible dans le périmètre autorisé.

## Isolation du workflow ChatGPT

Ce complément est réservé à Codex et Muse authentifiés avec un jeton technique `PARK_DATA_EDITOR`.

ChatGPT conserve le workflow existant : l’utilisateur lui fournit les exports actualisés, ChatGPT livre les JSON limités, et les images externes continuent à passer par les champs d’images distantes du Park Graph Upsert et son processeur actuel. ChatGPT ne doit ni utiliser le client technique, ni télécharger localement une image, ni appeler les endpoints `park-data-editor/*`.

Seuls les outils changent, pas les exigences : logo, couverture des attractions, inventaire historique, contextualisation des images, localisation et charte éditoriale sont les mêmes dans les deux parcours.

## Ce que le serveur garantit

- Le jeton est opaque, aléatoire et stocké uniquement sous forme de hash côté serveur.
- Sa durée est comprise entre 1 et 90 jours, avec au plus 3 jetons actifs par compte.
- Chaque requête recharge le jeton et le compte : expiration, révocation, blocage du compte ou retrait du rôle coupent donc l’accès immédiatement.
- Le principal issu du jeton ne reçoit que le rôle `PARK_DATA_EDITOR`, jamais `ADMIN` ni `USER`.
- Le jeton est refusé par défaut sur toute route non explicitement ouverte à ce mécanisme.
- Toutes ses requêtes, y compris les lectures, refus et erreurs HTTP, sont écrites dans l’audit avec l’utilisateur, le jeton, l’adresse IP, le User-Agent, le statut et le trace ID.
- Un administrateur peut voir et révoquer un jeton, ou tous les jetons du compte, depuis la fiche utilisateur. Retirer le rôle est un coupe-circuit supplémentaire immédiat.
- Le secret en clair n’est retourné qu’une fois. Sur Windows, le client le conserve hors du dépôt, avec le chiffrement lié à l’utilisateur courant. Le mode cloud temporaire décrit en annexe remet uniquement un paquet chiffré et n’enregistre le jeton déchiffré que dans `/dev/shm`, pour la session.
- Les identifiants du compte technique sont conservés séparément, avec le même chiffrement Windows, afin de permettre un renouvellement explicite sans navigateur. Ils ne sont jamais placés dans le dépôt, un fichier JSON, une ligne de commande en clair ou une sortie de log.

## Compte et jeton, le chemin normal

Le compte déjà provisionné pour ce parcours est `admin@amusement-parks.fun`, auquel le propriétaire attribue le droit spécifique `PARK_DATA_EDITOR`. Ne jamais lancer `RegisterAccount` pour cette adresse existante, et ne jamais inscrire son mot de passe ou un jeton dans le dépôt.

Le compte peut disposer d’autres droits dans l’application, mais le principal construit à partir du jeton reste limité à `PARK_DATA_EDITOR` : l’opérateur n’utilise donc jamais ses éventuels droits d’administration par un autre canal.

Au début d’une commande de complétude (parcours Windows/Codex) :

1. Utiliser d’abord le jeton technique déjà chiffré localement, et vérifier l’accès avec une lecture autorisée comme `SearchParks`.
2. Si aucun jeton local n’existe, si son expiration naturelle est connue ou si un nouveau jeton a été explicitement demandé, utiliser `CreateToken`. Le client se connecte alors avec les identifiants de `admin@amusement-parks.fun` conservés dans le coffre local Windows, obtient un JWT court, crée un jeton `PARK_DATA_EDITOR`, le chiffre localement et n’en affiche jamais la valeur.
3. Si les identifiants ne sont pas enregistrés localement, demander leur amorçage sécurisé avec `SaveAccountCredential` plutôt que de demander un mot de passe dans la conversation ou de l’ajouter à une commande en clair.
4. Sur un `401` inattendu, une révocation ou un retrait de rôle, s’arrêter et signaler le blocage. Ne pas recréer automatiquement un jeton : cela pourrait contourner une décision de sécurité du propriétaire.

Pour Muse, ce chemin se réduit à la remise chiffrée : aucun coffre Windows, aucun mot de passe, aucune création ni renouvellement de jeton par le client. Un jeton absent, expiré ou révoqué impose une nouvelle remise du propriétaire. L’amorçage d’un compte, la remise chiffrée et la révocation sont détaillés en [annexe](#annexe--cycle-de-vie-du-jeton).

## Routes API autorisées

| Besoin | Route |
|---|---|
| Vérifier l’activité globale avant une opération coûteuse | `GET park-data-editor/operations/status` |
| Rechercher un parc, y compris masqué ou fermé | `GET park-data-editor/parks` |
| Rechercher une attraction autonome, y compris masquée, par nom et pays | `GET park-data-editor/standalone-attractions` |
| Exporter le graphe courant | job `POST admin/park-graph-upserts/bulk/export-jobs`, suivi puis téléchargement reprenable |
| Prévisualiser/appliquer un lot limité | `POST admin/park-graph-upserts/preview` puis `apply` |
| Prévisualiser/appliquer une suppression contrôlée explicitement autorisée | mêmes routes via `PreviewDeletion` puis `ApplyDeletion` |
| Lire l’historique d’intégration | `GET admin/park-graph-upserts/history` |
| Contrôler la complétude courante ou projetée pour publication | `GET park-data-editor/parks/{id}/data-completeness` |
| Contrôler la complétude propre d’une attraction autonome | `GET park-data-editor/standalone-attractions/{id}/data-completeness` |
| Diagnostiquer l'éligibilité publique de l'historique d'un parc | `GET park-data-editor/parks/{id}/history-diagnostics` |
| Téléverser/rattacher/documenter une image de parc | `park-data-editor/images/*` |
| Préparer puis publier explicitement un lien Facebook | `GET park-data-editor/social-publications/facebook/draft`, puis `POST park-data-editor/social-publications/facebook` |
| Supprimer une publication Facebook manuelle créée par le même compte | `DELETE park-data-editor/social-publications/facebook/{publicationId}` via `DeleteOwnFacebookPublication` |
| Révoquer le jeton courant | `DELETE park-data-editor/tokens/current` |

Le rôle n’ouvre pas la gestion des utilisateurs, l’audit, la sécurité, les autres opérations de réseaux sociaux, le SEO, les sources de données, une route générale de suppression ou les autres fonctions d’administration. Il permet uniquement de retirer ses propres publications Facebook manuelles et d’appliquer le lot contrôlé `suppr` d’un parc, limité aux images, vidéos, parkItems, zones et au parc cible lui-même lorsqu’ils sont explicitement identifiés et autorisés. La suppression du parc parent est refusée tant qu’il est visible, qu’il n’est pas classé `NotRelevant` ou qu’une dépendance contrôlée subsiste.

`SearchParks` accepte `-Page` et `-PageSize` pour parcourir l’inventaire complet page par page. La taille de page est limitée à 50, et chaque page doit être traitée avant d’appeler la suivante.

`SearchStandaloneAttractions` recherche également les brouillons et les fiches classées `NotRelevant`. Utiliser `-Query` pour le nom, éventuellement `-CountryCode PT`, puis parcourir toutes les pages avec `-Page` et `-PageSize`. Une recherche publique vide ou un résultat vide de `SearchParks` ne prouve pas l’absence d’une attraction autonome masquée. Avant une création, rechercher ses variantes de nom et résoudre les IDs existants ; `Preview` ne déduplique pas ces fiches par leur seul nom.

```powershell
.\tools\codex\park-data-editor.ps1 -Action SearchStandaloneAttractions `
  -Query 'DreamFly' -CountryCode PT -Page 1 -PageSize 50
```

`Completeness` renvoie le score de l’état réellement publié, par défaut. Pour la reprise d’un parc déjà visible sélectionné dans le backlog, `-ProjectForPublication` simule le score obtenu après validation du parc et publication des médias et articles déjà intégrés :

```powershell
.\tools\codex\park-data-editor.ps1 -Action Completeness -ParkId '<park-id>' -ProjectForPublication
```

Pour une attraction autonome, remplacer `-ParkId` par `-StandaloneAttractionId`. Fournir exactement un de ces deux identifiants ; le client refuse une cible absente ou ambiguë avant tout appel. Le calcul utilise les données natives de cette attraction, sans parc parent ni données de l’ancien parc :

```powershell
.\tools\codex\park-data-editor.ps1 -Action Completeness `
  -StandaloneAttractionId '<standalone-attraction-id>' -ProjectForPublication
```

La projection autonome prend en compte les médias, événements, articles et constructeur masqués déjà rattachés à cette cible, sans les publier. L’export autonome complet comprend aussi les références liées et leurs métadonnées d’images, pour permettre l’audit du corpus actuel. Les [critères et limites du score autonome](standalone-attraction-data-integration.md#contrôle-de-complétude) restent distincts de la vérification éditoriale manuelle.

`HistoryDiagnostics` expose, par le même jeton technique, les compteurs de faits publiés, sourcés et majeurs, ainsi que le verdict de publication de la frise. Il sert lorsqu’un parc possède des événements d’historique mais que son lien public reste absent :

```powershell
.\tools\codex\park-data-editor.ps1 -Action HistoryDiagnostics -ParkId '<park-id>'
```

C’est une lecture seule : elle ne change aucune visibilité, ne publie rien, et ne rend pas une fiche `NotRelevant` publiable. Elle sert de feu vert uniquement après un audit final sans bloqueur — et le score doit être recalculé après la publication effective, pas avant.

## Travailler à plusieurs sur le même serveur

Plusieurs instances Codex ou Muse peuvent partager le même serveur sans partager leur état local. Avant tout export, Preview, Apply, import d’image ou autre demande coûteuse, chaque instance interroge donc l’état global avec le client officiel :

```powershell
.\tools\codex\park-data-editor.ps1 -Action Status
```

La réponse agrège les requêtes et exports actifs de **tous** les jetons `PARK_DATA_EDITOR`, sans exposer leur identifiant, leur libellé ou un secret. `initiatedByCurrentToken` sert seulement au diagnostic : une opération externe et une opération du jeton courant imposent exactement la même attente.

Cinq règles strictes — le serveur les impose de toute façon, les connaître évite les refus :

1. Une instance, Codex ou Muse, n’émet jamais deux appels `PARK_DATA_EDITOR` en parallèle.
2. Si `isBusy` vaut `true` ou si `canStartResourceIntensiveOperation` vaut `false`, aucune nouvelle demande coûteuse : attendre au minimum `recommendedPollIntervalSeconds`, puis relire l’état.
3. Le suivi de l’état global et celui d’un job d’export sont espacés d’au moins cinq secondes. Pas de boucle rapide, de pollers multiples ni de second export « de secours ».
4. Tout `429` avec le code `park-data-editor.operation-busy` impose d’honorer `Retry-After`. Les reprises restent séquentielles ; augmenter le nombre d’instances ou changer de jeton pour contourner le refus est interdit.
5. Après une coupure ou une réponse perdue, vérifier d’abord cet état, puis le job d’export ou l’historique d’intégration concerné. Ne jamais rejouer aveuglément une mutation potentiellement acceptée.

Le serveur rend ces règles contraignantes : au plus deux requêtes techniques ordinaires peuvent être actives, un seul traitement coûteux peut s’exécuter, un seul export peut être en file ou en cours, et les dépassements sont refusés immédiatement, sans file d’attente HTTP. L’endpoint d’état est lui-même limité par jeton. Le client officiel effectue l’attente préalable pour les exports, Preview, Apply et uploads, respecte les `429` et sonde les jobs d’export toutes les cinq secondes.

## Exporter un parc

`ExportPark` lance le job d’export groupé pour un seul identifiant, attend la fin, télécharge le fichier par plages d’octets (avec reprise en cas de coupure), vérifie sa taille et son JSON, puis en extrait le document du parc. Ce que l’opérateur reçoit est donc un document `AmusementParkParkGraphUpsert` d’un parc unique : l’enveloppe du job groupé ne sort pas du client.

```powershell
.\tools\codex\park-data-editor.ps1 -Action ExportPark `
  -ParkId 'park-id' `
  -Sections ParkBasics,Items,Images `
  -OutputPath .\work\park-items-images.json
```

Une attraction autonome utilise l’export officiel dédié. Le client attend la disponibilité globale, vérifie le type du document et son identifiant, puis ne remplace le fichier de sortie qu’après ces contrôles :

```powershell
.\tools\codex\park-data-editor.ps1 -Action ExportStandaloneAttraction `
  -StandaloneAttractionId 'standalone-attraction-id' `
  -OutputPath .\work\standalone-attraction.json
```

- Sans `-Sections`, le client exporte toutes les sections, y compris `OfficialMaps`.
- Pendant les étapes 0 à 8, aucun appel complet à `ExportPark` n’est obligatoire. L’état local se construit depuis la recherche du parc, les exports ciblés strictement nécessaires et les réponses réussies des mutations.
- Avant l’étape 9, appeler une fois `ExportPark` sans `-Sections` : c’est l’état complet récent sur lequel repose l’audit final. La liste complète inclut les sections `OfficialMaps` et `Pricing`.
- Avant ce jalon, un export avec `-Sections` est réservé à l’identification de l’existant ou à une incohérence précise : réponse de mutation perdue, ID indispensable, dépendance absente des résultats. Il ne doit pas devenir une routine de fin de lot.
- Une coupure pendant le téléchargement est reprise dans la même exécution ; le client n’écrit le fichier final qu’après contrôle de la longueur et du document retourné.
- Le client privilégie le `curl` système sous Windows et télécharge les exports volumineux par plages courtes, dont chaque longueur est contrôlée avant assemblage. Chaque plage dispose d’un nombre de tentatives limité ; les fichiers `.partial` et `.chunk` sont supprimés après toute sortie normale, réussie ou en erreur. Une coupure de proxy ne doit donc produire ni attente indéfinie ni faux export final.
- Les appels JSON utilisent un client HTTP dédié, avec connexions non persistantes et un délai maximal de cinq minutes. Seul un `429` qui prouve que le serveur a refusé le traitement avant exécution peut être repris automatiquement, en respectant `Retry-After` ; une coupure réseau ou une réponse perdue ne relance jamais automatiquement une requête mutante.
- Un export final absent, tronqué, d’un autre parc ou avec plusieurs parcs est rejeté. Ne jamais continuer avec l’ancien fichier présent au même chemin.
- Ne pas recréer un téléchargeur improvisé, revenir à l’ancienne route synchrone, utiliser l’administration ou lire la base de données pour contourner un échec.
- `Preview`, `SearchParks` et un export peuvent être relancés après une erreur réseau, puisqu’ils ne modifient pas le graphe. Ne jamais relancer aveuglément un `Apply` dont la réponse a été interrompue : rejouer d’abord la Preview exacte du lot ou produire un export ciblé, prouver si les changements restent attendus, et reprendre seulement à cette frontière.

## La boucle des étapes

Les noms, l’ordre et le contenu des étapes restent ceux de l’orchestrateur existant.

1. Lire l’orchestrateur, le fichier exact de l’étape et, si nécessaire, le fichier des enums.
2. À l’étape 0, rechercher d’abord les doublons par l’API technique. Ne demander que les sections indispensables pour identifier l’existant et cadrer le premier lot ; un export complet n’est pas un prérequis.
3. Pour les étapes 1 à 8, tenir un état local consolidé des entités, IDs, clés, compteurs et lacunes, à partir de la recherche initiale, des éventuels exports ciblés et des réponses réussies de Preview, Apply et d’import d’image. Ne produire un export ciblé que pour lever une ambiguïté, récupérer un identifiant créé ou vérifier une dépendance précise ; l’unique export complet obligatoire n’intervient qu’immédiatement avant l’étape 9.
4. Rechercher et sourcer seulement les données de l’étape courante. Produire un JSON limité à l’étape et conserver le compteur traité/total ainsi que la liste des lacunes.
5. Avant `Preview`, analyser les valeurs brutes du JSON pour les entités HTML. Les champs de texte brut, dont les blocs d’articles historiques, doivent en contenir zéro ; le HTML riche doit utiliser les caractères de présentation directement en Unicode et ne peut conserver que `&amp;`, `&lt;` et `&gt;` lorsqu’ils protègent réellement la syntaxe. Une occurrence telle que `&rsquo;`, `&#8217;`, `&eacute;`, `&nbsp;`, `&amp;rsquo;`, `&amp;#8217;` ou `&amp;amp;` bloque le lot.
6. Pour chaque `history.events[]` public, fournir au moins une source HTTP ou HTTPS valide dans le tableau `sources` de l’événement. Les sources d’un article ne sont pas réutilisées implicitement. La Preview doit refuser le lot si le fait ne peut pas rejoindre la frise historique ; après Apply, vérifier la canonisation et la publication ordinaires avant de valider l’étape 8.
7. Exécuter `Preview`. Examiner toutes les erreurs, tous les warnings, les entités résolues et chaque changement de champ.
8. Ne jamais exécuter `Apply` si `canApply` est faux, si une erreur existe ou si un warning bloquant subsiste. Par défaut, le client bloque même les warnings non bloquants ; `-AllowWarnings` exige une décision explicite après lecture.
9. Le client écrit un reçu contenant le hash SHA-256 du JSON, l’API visée et l’heure du Preview. `Apply` refuse un reçu âgé de plus de 30 minutes ou un JSON modifié depuis le Preview.
10. Après `Apply`, contrôler `isApplied`, les erreurs, les warnings, les compteurs et `changes`, puis intégrer les IDs, clés et valeurs acceptées à l’état local. Ne pas réexporter le parc à ce moment-là ; demander seulement un export ciblé si la réponse est ambiguë, si le lot suivant dépend d’un identifiant créé ou si une vérification précise l’exige.
11. Terminer tous les lots applicables avant de poursuivre. Une étape objectivement non applicable peut être consignée puis traversée sans pause ; une étape applicable ne peut jamais être sautée pour accélérer le parcours.
12. Ne jamais publier un parc, masquer une donnée publique ou supprimer un contenu au-delà du lot annoncé. Pour un parc existant déjà visible, préserver sa visibilité pendant l’enrichissement.
13. Après chaque étape, rapprocher les compteurs consolidés localement avec les objectifs de couverture établis à l’étape 0. Une réussite `Apply` ne prouve pas la complétude éditoriale.
14. Immédiatement avant l’étape 9, effectuer l’unique export complet obligatoire, puis reconstruire les compteurs et l’état de référence depuis ce fichier récent avant de lancer l’audit.

Exemple :

```powershell
.\tools\codex\park-data-editor.ps1 -Action Preview -JsonPath .\work\park-step-03.json
.\tools\codex\park-data-editor.ps1 -Action Apply `
  -JsonPath .\work\park-step-03.json `
  -ReceiptPath .\work\park-step-03.preview-receipt.json
```

## Parcours par étape

Trois étapes ont leurs propres règles de parcours API : les images (étape 5), les tarifs (étape 7) et l’historique (étape 8). Les autres suivent la boucle ci-dessus et leurs fichiers d’étape.

### Étape 5 : les images

Les cartes officielles font aussi partie de l’étape 5, mais elles utilisent le flux documentaire `ImportOfficialMap` décrit dans `park-data-integration-steps/05-images-and-reference-enrichment.md`. L’opérateur recherche l’édition courante, puis le maximum de millésimes officiels réellement disponibles, contrôle le fichier, sa provenance et son année, et conserve le binaire dans MinIO sans le transformer en image éditoriale. Chaque réponse d’upload fournit les métadonnées à reporter dans `park.officialMaps` ; la nouvelle édition reste `isVisible: false`. Un export ciblé peut demander `-Sections OfficialMaps` uniquement pour lever une ambiguïté précise ; l’export complet final l’inclut automatiquement.

Pour les nouvelles images de parc, de parkItem ou d’attraction autonome, utiliser `ImportPhoto` et les routes `park-data-editor/images/*`. Les images distantes intégrées au JSON restent le mécanisme de ChatGPT ; elles ne justifient pas un retour vers l’administration.

#### Inventaire de couverture avant import

Construire depuis l’export une ligne par propriétaire avec : identifiant, type, statut, image courante, nombre d’images, image recherchée et résultat. L’état local doit couvrir au minimum :

- logo officiel actuel ;
- image principale du parc ;
- au moins cinq photographies générales distinctes du parc, hors logo et hors gros plans de parkItems ;
- chaque parkItem important avec un objectif d’au moins trois photographies distinctes et fidèles ;
- chaque attraction actuelle ;
- chaque attraction annoncée ou en construction ;
- chaque attraction définitivement fermée ;
- chaque jalon et article historique existant ou créé à l’étape 8.

#### Recherche et validation d’une image

1. Privilégier une source officielle ou presse, puis une archive, un fonds de contributeur ou une source spécialisée fiable.
2. Vérifier la page source, les conditions d’utilisation disponibles, l’auteur, les crédits et l’URL finale du fichier.
3. Inspecter visuellement l’image elle-même avant l’import : sujet exact, époque compatible, cadrage utile, qualité suffisante, absence de watermark ou logo incrusté d’un site tiers.
4. Accepter une photo non officielle lorsqu’elle montre sans ambiguïté la bonne entité, reste créditable et satisfait tous les contrôles. Refuser une image générique, un mauvais item, une miniature inutilisable ou un rendu présenté comme une photographie.
5. Pour les cinq vues générales du parc et les trois images de chaque parkItem important, refuser les fichiers ou recadrages quasi identiques et vérifier que chaque image apporte une vue, une ambiance, une période ou un contexte complémentaire.
6. Si le parc est trop petit ou si aucune image acceptable supplémentaire n’est trouvée après recherche dans les familles de sources pertinentes, conserver une exception détaillée avec le nombre atteint, les sources vérifiées et la raison factuelle, au lieu de forcer un visuel trompeur.

#### Téléchargement, upload et rattachement

Pour chaque fichier validé :

1. Télécharger l’URL publique HTTP(S) avec `curl`, au maximum 5 redirections, 90 secondes et 10 Mo.
2. Vérifier les octets réellement téléchargés. Le client n’accepte que JPEG, PNG ou WebP et supprime toujours le fichier temporaire.
3. Envoyer le fichier à `POST park-data-editor/images`.
4. Rattacher l’image au `Park`, `ParkItem` ou `StandaloneAttraction` exact grâce à son ID exporté.
5. Enregistrer l’URL source, les crédits, textes alternatifs, légendes, publication et statut courant via un fichier `MetadataJsonPath` complet.
6. Contrôler la réponse de l’import et l’intégrer à l’état local : ID, propriétaire, catégorie, métadonnées, publication et statut courant. Ne pas réexporter le parc après l’import : c’est la boucle des étapes, point 10. Demander la section `Images` seulement si la réponse est ambiguë ou ne fournit pas l’identifiant indispensable au lot suivant. Le contrôle exhaustif aura lieu sur l’export complet récent qui précède l’étape 9.

Le téléchargement local ne contourne jamais le traitement applicatif. L’upload appelle le même `UploadImageCommandHandler`, le même `IImageProcessingPipeline` et le même stockage que l’upload existant : détection, métadonnées, conversion, compression, variantes et contraintes continuent donc à s’appliquer.

Pour une image récupérée, le watermark est **désactivé par défaut**. Il ne doit être activé avec `-WithWatermark $true` que sur indication explicite. La règle existante des logos reste prioritaire et empêche leur watermark.

Ne pas importer une image sans `MetadataJsonPath` : le comportement par défaut crée des listes vides pour les textes alternatifs, légendes et crédits et ne satisfait donc pas le contrat de complétude.

Le paramètre `IsPublished` du client vaut `true` par défaut et écrase la valeur éventuellement présente dans `MetadataJsonPath`. Pendant `Complète le parc <nom>`, l’opérateur doit donc passer explicitement `-IsPublished $false` à **chaque** appel `ImportPhoto`, depuis le premier upload jusqu’à la fin de l’audit. Cette règle s’applique aussi à un parc déjà public : le nouveau média reste privé, sans modifier la visibilité des médias existants.

Le fichier de métadonnées contient les 8 langues publiques pour `altTexts`, `captions` et `credits`. Les textes alternatifs et légendes sont naturels, spécifiques et destinés au visiteur. Ils ne mentionnent jamais l’URL, l’import, le format, la résolution, le propriétaire technique, la méthode de vérification, les droits, le score ou l’absence d’une autre photo. Les informations d’auteur, source et licence restent dans `credits`.

#### Choix du statut courant

- Logo : `Category LOGO`, `OwnerType PARK`, `WithWatermark $false`, `SetAsCurrent $true` ; vérifier ensuite l’identifiant de logo courant du parc et son rendu public.
- Image principale du parc : `Category PARK`, courante seulement si elle est la meilleure vue représentative et ne remplace pas le logo.
- Image principale d’une attraction : `Category PARK_ITEM`, courante si aucune meilleure image courante n’existe.
- Image historique, chantier, rendu ou illustration d’article : `SetAsCurrent $false`, sauf décision éditoriale explicitement justifiée.

Le paramètre `SetAsCurrent` vaut `true` par défaut dans le client. L’opérateur doit donc toujours le choisir consciemment et fournir `$false` pour une image secondaire.

Sur l’API publique de production, l’enveloppe multipart reste limitée à 1 Mio. Le client refuse donc avant l’upload toute image source dépassant 960 Kio et demande une variante officielle optimisée. Il ne faut ni compresser arbitrairement une œuvre, ni contourner la route officielle, ni réessayer le même fichier après un HTTP 413.

`ImportPhoto` accepte aussi `-FilePath` pour un fichier local déjà téléchargé et inspecté, notamment une photographie extraite sans retouche d’un document officiel archivé. `-SourceUrl` reste obligatoire et désigne la source publique exacte de provenance, conservée dans les métadonnées. Le client applique les mêmes limites de taille, formats et propriétaires, puis le même upload, rattachement et enregistrement des métadonnées. Il ne supprime jamais le fichier fourni par l’opérateur. Ce mode ne dispense ni des droits de réutilisation, ni de l’inspection visuelle, ni de la traçabilité de l’extraction ; il ne doit pas servir à contourner un refus d’accès à la source.

Exemple avec un fichier de métadonnées localisées :

```powershell
.\tools\codex\park-data-editor.ps1 -Action ImportPhoto `
  -SourceUrl 'https://source.example/photo.webp' `
  -Category PARK_ITEM `
  -OwnerType PARK_ITEM `
  -OwnerId 'park-item-id' `
  -IsPublished $false `
  -MetadataJsonPath .\work\photo-metadata.json
```

Pour corriger les métadonnées d’une image déjà rattachée sans réimporter le fichier ni créer de doublon, utiliser son ID exporté et un document complet :

```powershell
.\tools\codex\park-data-editor.ps1 -Action UpdatePhotoMetadata `
  -ImageId 'image-id' `
  -MetadataJsonPath .\work\photo-metadata.json
```

Le fichier doit reprendre explicitement l’identité exportée `imageId` ou `id`, puis `category`, `ownerType`, `ownerId`, `isCurrent`, `description`, `geoLocation`, `altTexts`, `captions`, `credits`, `tagIds`, `isPublished` et `sourceUrl`. Le client refuse l’appel si l’identité du document ne correspond pas à `-ImageId`, puis retire les champs d’identité avant le PUT. Il exige aussi exactement une valeur non vide dans chacune des huit langues pour les textes alternatifs, légendes et crédits. Construire ce document depuis l’export courant afin de préserver le rattachement, la publication, le statut courant, la source, la géolocalisation et les tags ; ne jamais envoyer un fragment qui effacerait silencieusement les autres métadonnées.

L’export emploie les noms métier tels que `ParkItem`, tandis que le contrat HTTP utilise les enums publics tels que `PARK_ITEM`. Le client convertit explicitement `category` et `ownerType`, y compris l’ancien alias `Attraction`, avant l’envoi. Ne pas modifier manuellement le document exporté pour contourner ce décalage.

Les catégories de compte, commentaire, vidéo, exploitant, constructeur et fondateur sont refusées. Si le rattachement ou les métadonnées échouent après l’upload, le client signale l’identifiant de l’orpheline. L’opérateur doit d’abord l’inspecter et obtenir une autorisation explicite ; il peut ensuite employer uniquement `PreviewDeletion` puis `ApplyDeletion`, avec l’ID et le parc exacts.

#### Audit après images

Après les imports, actualiser l’état local : logo courant attendu, image principale du parc, photographies générales distinctes du parc / 5, parkItems importants atteignant trois images / total avec leur nombre individuel, attractions avec image/total pour chaque statut, attractions fermées avec image/total, jalons avec image/total, articles avec image/total et liste exacte des exceptions. Vérifier les réponses pour éviter les doublons, les fichiers quasi identiques et les remplacements d’image courante inappropriés ; l’export complet récent préalable à l’étape 9 confirme ensuite ces résultats et porte le tableau annoncé.

Un warning de doublon d’image distante peut être non bloquant uniquement si l’état de référence prouve que la source est déjà liée au bon propriétaire et qu’aucune modification n’était attendue. Tous les autres warnings doivent être compris et corrigés avant de poursuivre.

### Étape 7 : les tarifs

Les tarifs se traitent exclusivement par un JSON Park Graph Upsert limité et la boucle officielle `Status` → `Preview` → `Apply`. Pas de service parallèle, pas de route d’administration improvisée, pas de modification directe de la base de données.

1. Confirmer dans l’état local que `park.status` vaut `Operating`. Dans tout autre cas, consigner l’étape comme non applicable, sans envoyer de section `pricing`.
2. Rechercher la page tarifaire et la billetterie officielles actuelles, puis construire le bloc canonique `pricing` conformément à `park-data-integration-steps/07-pricing.md`.
3. Exécuter Preview sur un lot qui ne contient que l’identité minimale et `pricing`. Contrôler le parc cible, les modes, montants, périodes, codes, compteurs et chaque champ annoncé comme créé ou modifié.
4. Appliquer avec le reçu exact, contrôler la réponse et reporter dans l’état local la devise, les trois compteurs d’offres, les périodes, URLs et `lastVerifiedAtUtc`.
5. Ne pas réexporter après Apply : c’est la boucle des étapes, point 10. Si la réponse est ambiguë, un export ciblé est disponible avec `-Sections Pricing`. L’export complet final de l’étape 9 inclut aussi cette section et doit permettre un aller-retour sans perte fonctionnelle.

Une grille vide ne constitue pas une suppression. La commande `Complète le parc` n’autorise pas à effacer une grille existante ni à remplacer une donnée actuelle par un prix non vérifié.

### Étape 8 : ouvrir le gate historique

L’étape 8 produit les événements et articles historiques du parc. Elle se termine par l’ouverture du **gate historique**, qui est une étape à part entière du parcours : tant que le gate est fermé, les pages publiques de snapshot annuel `history/{année}` et de comparaison historique répondent en 404, et aucune année clé n’entre dans le sitemap `history`. Et ce, même si la frise publique du parc existe et semble complète. Quand le gate s’ouvre, ces pages deviennent publiques, et les années clés indexables entrent dans le sitemap à la prochaine régénération de son snapshot. Le sélecteur d’année, l’encadré de comparaison et les dates cliquables de la page d’histoire sont déjà conditionnés à `hasDecisionSnapshots` : ils apparaissent tout seuls dès l’ouverture, sans aucun développement supplémentaire.

#### Les critères du moteur

Le gate vaut `IsOpen = HasPublicTimeline && HasIndexableKeyYear`. Il est recalculé à chaque évaluation depuis les faits canoniques du parc : il n’existe ni champ à basculer, ni réglage d’administration, ni pourcentage de déploiement.

`HasPublicTimeline` exige :

- au moins 2 faits publiés recevables pour la décision (`Published`, preuve publique admissible, sujet non supprimé) ;
- une couverture des sources de 100 % des faits publiés ;
- au moins 1 fait d’importance `Major`.

`HasIndexableKeyYear` exige au moins une année clé indexable : une année borne d’un fait `Major` dont le snapshot annuel atteint le statut `Substantial` et repose sur au moins 2 faits supports. `Substantial` exige, sur la population de couverture de l’année :

- au moins 75 % de sujets datés ;
- au moins 50 % de sujets à période fiable ;
- au moins 50 % de couverture du champ nom ;
- au moins 50 % de couverture du champ zone, sauf si ce champ est non applicable.

La population de couverture comprend le parc et les seules attractions (`ParkItem` de catégorie `Attraction`). Les services, restaurants, spectacles, boutiques, animaux et autres catégories restent présents dans le snapshot et la frise, mais sortent de ces compteurs. Le champ zone est non applicable lorsqu’aucun sujet zone visible ne figure au périmètre du parc : un parc sans zones officielles publiées n’a donc ni zones à créer, ni rattachements à inventer, ni faits `ZoneMove` à produire pour ouvrir son gate. À l’inverse, un parc dont les zones sont publiées mais dont aucun lieu n’est rattaché reste bloqué sur ce critère. Le champ nom est documenté par un fait de renommage recevable ou, à défaut, par le nom courant du sujet dans le catalogue. Une période est fiable lorsque l’état du sujet au snapshot est connu (`KnownOpen` ou `KnownClosed`), sans raison disqualifiante. Un fait à l’état `Probable` adossé à des sources actuellement admissibles compte comme fiable, au même titre qu’un fait `Verified` ; un fait `Probable` sans source admissible, en brouillon, disputé ou rétracté ne compte jamais comme fiable.

#### Méthode

1. Ouvrir par le diagnostic d’entrée. Relever `isOpen`, `indexableKeyYears`, `publishedFactCount`, `sourcedFactCount`, `majorFactCount` et les drapeaux `hasEnoughStructuredFacts`, `hasCompleteSourceCoverage`, `hasMajorMilestone` et `hasIndexableKeyYear` :

   ```powershell
   .\tools\codex\park-data-editor.ps1 -Action HistoryDiagnostics -ParkId '<park-id>'
   ```

   Le diagnostic n’expose pas les pourcentages de couverture par année : des compteurs sains et une frise publique peuvent coexister avec `isOpen: false`. Ne jamais conclure à l’ouverture depuis les seuls compteurs.
2. Publier d’abord les fiches sujets. Un fait dont le sujet est invisible est traité comme supprimé par le canoniseur : il reste en brouillon, quel que soit l’état de publication de l’événement. Pour chaque ancien lieu dont le fait est bloqué, vérifier que sa fiche est complète et sourcée (description réelle dans les huit langues, cycle de vie et source présents), puis publier la fiche elle-même : `isVisible: false → true` et revue `ToReview → Validated`, et rien d’autre. Preview relu champ par champ avant Apply, comme tout lot du parcours.
3. Alimenter les faits de cycle de vie sourcés, d’abord depuis le stock interne (fiches et sources déjà présentes au graphe), puis, seulement si le stock est épuisé, par une recherche externe sourcée. Chaque fait est créé à la précision exacte de sa source (jour, mois ou année). Inventer une date, une borne ou une source est interdit, et une affirmation du propriétaire sans source datée ne suffit pas à créer un fait. Titres et résumés propres dans les huit langues, au moins une source HTTP(S) valide par événement, conformément à la boucle des étapes.
4. Si le document complet dépasse la limite de taille des requêtes (environ 1 Mo, refus en HTTP 413), ne jamais forcer : exporter la seule section `History` et construire une requête `merge` ciblée, avec `createIfMissing: false` et `replaceCollections: false`, sur le patron déjà décrit dans l’audit final.
5. Après chaque Apply, relancer `HistoryDiagnostics` et poursuivre les lots tant qu’un stock sourçable subsiste. Si le stock réellement sourçable est épuisé et que le gate reste fermé, consigner la lacune exacte (critère et sujets concernés) et terminer l’étape sans forcer : pas de fait inventé, pas de zone artificielle, pas de datation exhaustive des services, qui sont hors couverture.

#### Vérification de sortie

L’étape n’est terminée que lorsque les trois preuves suivantes sont réunies :

1. `HistoryDiagnostics` renvoie `isOpen: true` et une liste `indexableKeyYears` non vide.
2. Sans authentification, la page publique de snapshot d’au moins une année clé (`/fr/park/{id}/{slug}/history/{année}`) répond avec le contenu du snapshot, et non « Histoire indisponible » ni un 404.
3. Après la prochaine régénération du snapshot des sitemaps, les URL `history/{année}` du parc figurent dans les fichiers `history-{langue}.xml` des huit langues. La régénération est une étape opérateur séparée : la grouper avec les autres régénérations en attente plutôt que régénérer deux fois, et vérifier le résultat en public.

#### Pièges connus

- **Faits bloqués en brouillon** : la cause première est un sujet invisible ou non validé, pas l’événement lui-même. Traiter la fiche sujet (méthode, point 2) avant de retoucher les faits.
- **État `Probable` normal** : tout fait canonisé depuis un événement narratif naît à l’état `Probable` et n’est jamais promu `Verified`. Ce n’est pas un blocage, tant que le fait est publié et adossé à des sources admissibles.
- **Zones non officielles** : ne jamais créer de zones, ni rattacher de lieux par déduction géographique, pour satisfaire la couverture zone. Si le parc n’a pas de zones officielles publiées, le critère est non applicable et le gate peut s’ouvrir sans elles.
- **Périodes fiables à zéro** : si chaque snapshot reste `Partial` malgré des sujets datés, vérifier la fiabilité des périodes (états connus et raisons disqualifiantes) avant d’ajouter des faits. Empiler des ouvertures ne corrige pas un défaut de fiabilité.

## Opérations transverses

Deux opérations reviennent dans plusieurs étapes : les vidéos, qui vivent dans le graphe parc, et la suppression contrôlée, qui n’intervient que sur autorisation explicite.

### Vidéos dans le graphe parc

Le graphe parc administre aussi les vidéos rattachées au parc ou à l’un de ses éléments (`ParkItem`). Il n’existe pas de vidéo d’attraction autonome : le domaine ne connaît que les propriétaires `Park` et `ParkItem`.

- L’export accepte la section `Videos`, incluse dans l’export complet par défaut des deux clients officiels. Le document exporté contient alors un tableau `videos` avec, pour chaque vidéo : `videoId`, `ownerType`, `ownerId`, `ownerKey` (`park` ou identifiant de l’élément), `type`, `originalUrl`, les champs dérivés de l’hébergeur en lecture seule (`hostingProvider`, `canonicalUrl`, `embedUrl`, `externalId`, `thumbnailImageId`, `externalMetadata`), `title`, `description`, `titles` et `descriptions` localisés, `creatorName`, `creatorUrl`, `thumbnailUrl`, `durationSeconds`, `publishedAtUtc`, `languageCodes`, `tagIds` et `isPublished`.
- L’upsert utilise le même tableau `videos`, dans un document de graphe ordinaire : Preview puis Apply, reçu de Preview de 30 minutes, aucune route dédiée. Une entrée avec `videoId` met à jour la vidéo existante du parc cible ; une entrée sans `videoId` crée une vidéo et exige une `originalUrl` http(s) absolue. Le rattachement se déclare par `ownerKey: "park"`, par `ownerKey`/`ownerId` d’un élément du parc, ou par `ownerType` + `ownerId`. Un propriétaire hors du parc cible fait échouer la Preview.
- Les champs dérivés de l’hébergeur sont ignorés à l’upsert : le fournisseur les recalcule à partir de ses métadonnées. La Preview ne résout aucune métadonnée et n’appelle aucun service externe ; elle calcule les changements champ par champ, textes localisés compris, avec la sémantique de fusion habituelle du graphe. L’Apply délègue aux handlers applicatifs existants `CreateVideo`/`UpdateVideo` : résolution des métadonnées, import de la miniature distante et notification SEO ont donc lieu à l’Apply, comme dans l’administration classique. Une URL que le fournisseur ne peut pas résoudre fait échouer l’Apply de cette vidéo et bloque le lot, sans écriture partielle de la vidéo concernée.
- La suppression contrôlée accepte le type `Video` dans `suppr` (objet unique `{entityType, id}`, ou clé `videoId`), avec les mêmes garanties que les autres types : export récent, appartenance au parc cible vérifiée, aucune cible répétée. La suppression du parc reste refusée tant qu’une vidéo du parc ou de ses éléments subsiste.

**La règle des langues.** Point de départ : `languageCodes` vide signifie « toutes les langues » côté public (SEO et sitemaps). Trois cas :

- **Sans parole** (onride, offride, ambiance, musique) : la vidéo vaut pour toutes les langues. Laisser `languageCodes` vide est normal ; fournir titres et descriptions dans les langues utiles.
- **Avec parole ou commentaire dans une langue** : déclarer cette langue, et elle seule. `languageCodes` explicite, titres et descriptions dans cette langue. Laissée vide, la vidéo serait exposée à tort dans les huit langues.
- **Cas intermédiaires** (parole comprise dans plusieurs langues, versions par langue) : restreindre `languageCodes` aux langues réellement couvertes, ou créer une vidéo par langue.

Aucune validation du graphe ni des handlers vidéo n’exige les huit langues : l’export restitue `languageCodes` et les listes localisées telles quelles, sans remplissage ni langue fantôme. Avant l’Apply, un contrôle de Preview reste obligatoire : cohérence entre le contenu (parole ou non), `languageCodes` et les langues des titres et descriptions fournis. Une vidéo avec parole déclarée toutes langues par défaut (liste vide) est une alerte à corriger avant Apply.

**Qualité éditoriale.** Les titres et descriptions de vidéos relèvent de la même charte que les autres textes publics du graphe (étape 4 : traduction assumée par l’opérateur, Unicode, relecture complète avant Preview), pour chaque langue que la vidéo déclare. Les descriptions sont factuelles — attraction ou lieu filmé, type de vue, parc, format établi —, jamais inventées et jamais dérivées mécaniquement du titre. Le rattachement, le type déclaré et le contenu décrit doivent être cohérents. Avant publication (`isPublished: true`), la complétude attendue est : descriptions localisées dans chacune des langues déclarées, durée, date de publication et miniature résolues. Une vidéo incomplète reste non publiée, et la lacune est consignée. Le diff de Preview se relit champ par champ, textes localisés compris, avant tout Apply, comme pour les autres entités.

### Suppression contrôlée

Une commande de complétude ou de publication n’autorise jamais implicitement une suppression. Ce parcours ne s’utilise que lorsque le propriétaire a explicitement demandé de retirer un lot identifié, par exemple des doublons confirmés. Le document ne peut contenir aucune autre mutation, et il respecte toutes les garanties suivantes :

- `targetParkId` et `identity.parkId`, lorsqu’il est présent, désignent exactement le parc annoncé ;
- `createIfMissing` et `replaceCollections` valent `false`, tandis que `document.mode` vaut `merge` ;
- `suppr` contient exactement un objet, avec uniquement `entityType` et `id` ; un nettoyage de plusieurs doublons est une file d’opérations unitaires, strictement séquentielles ;
- les seuls types acceptés sont `Image`, `Video`, `ParkItem`, `ParkZone` et `Park` ; aucun identifiant nu, alias implicite ou suppression par absence n’est accepté ;
- une cible `Park` doit reprendre exactement le `ParkId` annoncé, être masquée et classée `NotRelevant`, puis venir après la suppression unitaire de ses images, vidéos, parkItems et zones ; la Preview refuse aussi le parc tant que des cartes officielles, horaires, tarifs, événements historiques ou vidéos subsistent ;
- les IDs proviennent d’un export récent, et chaque dépendance à retirer est listée explicitement ; pour un doublon d’image, vérifier notamment qu’il n’est ni courant ni publié et que la copie conservée est bien identifiée ;
- toute suppression d’un contenu public, courant ou partagé exige une instruction spécifique qui annonce cette conséquence ;
- aucun warning, aucune erreur, aucune cible manquante et aucune mutation supplémentaire ne sont tolérés entre la Preview et l’Apply.

Exemple de document limité :

```json
{
  "targetParkId": "park-id",
  "createIfMissing": false,
  "replaceCollections": false,
  "document": {
    "mode": "merge",
    "identity": {
      "parkId": "park-id"
    },
    "suppr": [
      {
        "entityType": "Image",
        "id": "duplicate-image-id"
      }
    ]
  }
}
```

L’exécution utilise exclusivement le client officiel et un reçu dédié, non interchangeable avec celui d’un Apply ordinaire :

```powershell
.\tools\codex\park-data-editor.ps1 -Action PreviewDeletion `
  -ParkId 'park-id' `
  -JsonPath .\work\park-duplicates.deletion.json
.\tools\codex\park-data-editor.ps1 -Action ApplyDeletion `
  -ParkId 'park-id' `
  -JsonPath .\work\park-duplicates.deletion.json `
  -ReceiptPath .\work\park-duplicates.deletion-preview-receipt.json
```

`PreviewDeletion` exige exactement un changement `Deleted` correspondant à la cible annoncée et refuse tout warning ou changement inattendu. `ApplyDeletion` vérifie à nouveau le parc, le hash, l’âge du reçu et l’identité de la cible. Le serveur résout et valide la totalité de tout document `suppr` avant la première mutation, rejette les cibles répétées et interrompt le traitement au premier échec. Le client contrôlé impose en plus une seule cible par Apply : une panne ne peut donc pas produire la réussite partielle d’un lot multi-cible. Une image n’est considérée supprimée que lorsque toutes ses variantes binaires ont été retirées du stockage, avant ses métadonnées. Un échec binaire conserve donc les métadonnées et fait échouer l’opération. Les parkItems et zones sont supprimés par leurs repositories applicatifs ; leurs images ou dépendances éventuelles doivent faire l’objet de leurs propres opérations unitaires, préalablement contrôlées. Les vidéos sont supprimées par le handler applicatif dédié `DeleteVideo`, qui émet le snapshot SEO de retrait ; une vidéo ne peut être supprimée par ce workflow que si elle appartient au parc cible (rattachée au parc ou à l’un de ses éléments). Le parc parent est toujours la dernière cible de la file, et sa suppression retire aussi sa projection de recherche, sans la recréer ensuite.

Après Apply, produire l’export ciblé nécessaire pour prouver l’absence de chaque ID et la conservation des entités attendues. Après une réponse perdue ou ambiguë, vérifier l’état global et l’historique, puis réexécuter une Preview : ne jamais relancer directement `ApplyDeletion`.

## Audit final

Juste avant de commencer l’étape 9, effectuer l’unique export complet obligatoire du parcours. À partir de cet état récent, exécuter le contrôle de complétude et vérifier les compteurs attendus, les propriétaires d’images, le logo courant, les cartes officielles par année, les tarifs, les sources et crédits, les warnings résiduels, la visibilité conservée et l’historique d’Apply. Fournir le tableau quantitatif exigé par l’étape 9, sans conclure sur le seul score numérique.

Dernier contrôle, et pas le plus simple : la chasse aux textes génériques. Relire le corpus public en retirant mentalement les titres et les noms d’entités — descriptions du parc, des zones et des items, textes historiques, sous-titres d’articles, textes alternatifs et légendes d’images. Un paragraphe qui pourrait appartenir à n’importe quel parc est un paragraphe à reprendre. Même exigence sur le JSON brut, avant tout décodage HTML : zéro entité dans les champs de texte brut. Et langue par langue, traquer les familles de vocabulaire mécanique (rails, voies, véhicules, sièges, rotations, accélérations…) : un terme isolé peut décrire honnêtement une scène, une fiche complète de vitesse, durée et capacité n’a rien à faire dans une prose — elle appartient aux champs structurés. Cette passe sur le JSON brut couvre tous les champs de texte, y compris titres et résumés d’histoire, métadonnées d’images, cartes, horaires et tarifs. Le décodage utilisé pour mesurer le texte visible ne remplace jamais ce contrôle brut.

Si l’export complet préalable à l’étape 9 échoue ou arrive tronqué, ne jamais le présenter comme l’état courant, ni le remplacer silencieusement par un ancien export ou par l’état local consolidé. Réessayer par la route technique autorisée et obtenir impérativement un nouvel export complet valide. Hors audit final, une Preview exacte du lot peut prouver si une écriture ambiguë reste attendue ; utiliser un export ciblé seulement lorsqu’il apporte une information supplémentaire nécessaire. Ne pas basculer vers l’administration ou la base de données.

Après une instruction explicite de publication, contrôler d’abord l’état global des opérations, obtenir un nouvel export complet récent et rejouer, sur cet état réel, tous les contrôles bloquants de l’étape 9. Toute différence inexpliquée avec l’export audité ou les reçus de correction suspend la publication. Ce contrôle appartient au flux de publication séparément autorisé et ne change pas l’unique export complet obligatoire du parcours de complétion 0 à 9. Suivre ensuite l’ordre de l’étape 9 : publier de façon ciblée les images et contenus dépendants prêts, puis les articles, contrôler les parkItems, et enfin valider et rendre visible le nouveau parc en dernier. La publication des images réutilise leurs IDs exportés et la route de métadonnées autorisée, ou un JSON d’upsert limité conforme au contrat exporté ; elle ne réimporte jamais les fichiers.

Une fois le parc visible, exécuter obligatoirement :

```powershell
.\tools\codex\park-data-editor.ps1 -Action HistoryDiagnostics -ParkId '<park-id>'
```

Si l’étape 8 prévoit une frise de parc, le diagnostic doit exposer au moins deux faits publiés et sourcés, dont un majeur, sans bloqueur. Vérifier aussi, sans authentification, que `GET parks/{id}/detail-summary` renvoie `hasPublicHistory: true` et que `GET public/parks/{id}/history/timeline?page=1&pageSize=1` répond en HTTP 200, avec `pagination.totalItems >= 2`. Ouvrir les historiques des parkItems majeurs et chaque article attendu ; la réussite du seul endpoint du parc ne les valide pas.

Si le parcours visait l’ouverture du gate historique, rejouer en plus la vérification de sortie de l’étape 8 ci-dessus, sur ce même diagnostic : `isOpen: true`, `indexableKeyYears` non vide et page publique de snapshot d’une année clé répondant avec son contenu.

Si les événements sont présents dans l’export mais restent non publiés, contrôler de nouveau `Status`, effectuer un export limité à `-Sections History`, encapsuler ce document dans une requête `merge` ciblée avec `createIfMissing: false` et `replaceCollections: false`, puis passer par Preview et Apply. La Preview doit être sans erreur ni warning et ne contenir que les changements historiques attendus. Répéter ensuite le diagnostic et les lectures publiques. Aucun endpoint historique alternatif, ancien adaptateur ou accès direct à la base n’est autorisé ; un second échec bloque la conclusion.

Vérifier enfin les autres pages publiques anonymes, le logo, les articles, la complétude et l’idempotence d’un dernier Preview. Une annonce sociale indisponible est rapportée séparément et n’autorise aucun appel à une route admin interdite.

Le propriétaire peut rapprocher chaque appel avec `park-data-editor.request` dans le journal d’audit, et filtrer par compte, email, trace ID ou identifiant de jeton.

## Opérations à la demande

Ces opérations ne font pas partie du parcours de complétion : elles n’interviennent que sur une demande explicite du propriétaire.

### Publication Facebook

Une complétude ou une publication de données ne déclenche jamais cette opération par elle-même. Elle ne s’utilise que lorsque l’utilisateur demande explicitement une publication Facebook, qu’elle concerne une fiche parc, un parkItem, une vidéo ou une autre page publique reconnue.

Le résolveur accepte les pages publiques qui ont quelque chose à partager : pages éditoriales statiques ; parc et ses sous-pages ; parkItem et ses sous-pages ; vidéo publiée ; attraction isolée et son historique ; zone publique ; article historique publié ; exploitant, fondateur, constructeur ; guide technique visible ; classement personnel rendu public par son propriétaire. Tout le reste est refusé : redirections historiques, variantes de route inconnues, entités masquées, routes privées.

1. Résoudre obligatoirement le brouillon depuis l’URL publique. La réponse fournit l’URL normalisée, la cible reconnue, le texte bilingue automatique actuel et une page d’images publiques éligibles :

   ```powershell
   .\tools\codex\park-data-editor.ps1 -Action ResolveFacebookPublication `
     -Url 'https://amusement-parks.fun/fr/park/park-id/slug' `
     -ImagePage 1 -ImagePageSize 6
   ```

   Pour une page parc, la réponse fournit aussi `hasPublishedParkAnnouncement`, `parkAnnouncementId`, `parkAnnouncementStatus` et `parkAnnouncementExternalUrl`. Ces champs permettent au workflow du backlog de vérifier l’annonce idempotente et de relancer exactement son enregistrement échoué, sans lire l’administration ni la base de données.

2. Parcourir les pages suivantes si nécessaire. Une image est sélectionnable seulement si son identifiant apparaît dans la réponse de cette même cible. Pour une fiche parc ou ses sous-pages, seules ses images publiques de catégorie `PARK` sont proposées ; pour un parkItem, une attraction isolée ou une référence publique, seules les images publiques appartenant à cette cible et de sa catégorie exacte le sont. Une page sans propriétaire d’image conserve simplement son Open Graph automatique.
3. Publier après le contrôle d’activité global effectué par le client :

   ```powershell
   .\tools\codex\park-data-editor.ps1 -Action PublishFacebook `
     -Url 'https://amusement-parks.fun/fr/park/park-id/slug' `
     -ImageId 'id-retourne-par-le-brouillon'
   ```

   Omettre `-Message` conserve le texte automatique du brouillon. Fournir `-Message '...'` applique le texte explicite de l’utilisateur.

   Le format de publication se choisit avec `-Format` :

   - **Par défaut (`PhotoWithLinkComment`)** : le post Facebook porte une **photo jointe** et le **lien de la page part en premier commentaire**, publié par la Page juste après le post. Le texte du post ne doit **pas** contenir l’URL de la page : un message qui la contient est refusé (`social-publishing.message.contains-publication-url`). Le texte automatique du brouillon est adapté (aucun lien, mention du premier commentaire pour les parcs). Une image éligible est obligatoire : `-ImageId` choisit parmi les images du brouillon, sinon l’image courante de la cible est utilisée ; sans aucune image éligible, la publication échoue explicitement (`social-publishing.photo-image.missing`), sans repli silencieux vers l’ancien format.
   - **`Link` (ancien comportement, toujours sélectionnable)** : le post est un lien classique dont l’aperçu Open Graph porte l’image. Omettre `-ImageId` conserve exactement les règles et l’image Open Graph actuelles ; `-ImageId` force l’image d’aperçu parmi les images éligibles du brouillon.

   L’annonce automatique de première publication d’un parc suit le même défaut : format photo, sauf demande explicite du format `Link`.
4. Ne jamais deviner un identifiant, reprendre une image d’un autre parc ou appeler directement l’administration. Le serveur revalide au moment de la publication la visibilité, la catégorie et le propriétaire de l’image ; un choix devenu privé ou étranger est refusé.
5. Rapporter séparément le résultat Facebook et celui d’une éventuelle publication de données. Une annonce automatique de première publication d’un parc reste indépendante : ne pas la doubler par une publication manuelle sans instruction explicite.

Si une publication Facebook manuelle créée avec ce jeton finit en `Failed` après une réponse perdue ou un délai dépassé, reprendre **le même enregistrement** avec `RetryOwnFacebookPublication -PublicationId <id>`. Le serveur vérifie d’abord la page Facebook pour retrouver le message exact. Pour le format `Link`, le message doit se terminer par l’URL publique exacte : elle distingue les annonces qui auraient le même texte. Il marque l’enregistrement `Published` sans nouvel envoi si ce message existe ; il ne réessaie l’envoi que si l’absence est confirmée. Un résultat ambigu, une URL absente du message ou une vérification indisponible arrête la reprise. Cette action est limitée aux publications manuelles Facebook créées par le même compte. Ne pas appeler `PublishFacebook` une deuxième fois pour ce cas.

Pour le format photo, la reprise ne republie jamais la photo quand le post existe déjà : le serveur vérifie aussi la présence du commentaire porteur du lien sous le post. Si le commentaire existe, l’enregistrement est réconcilié sans aucun envoi ; s’il manque, la reprise publie **uniquement ce commentaire**. Si le post lui-même est absent et que son absence est confirmée, la reprise refait le post photo puis son commentaire.

Lorsqu’une annonce automatique de parc existe avec le statut `Failed`, le workflow du backlog peut relancer exclusivement ce même enregistrement, après un nouveau contrôle d’activité global :

```powershell
.\tools\codex\park-data-editor.ps1 -Action RetryFacebookPublication `
  -ParkId 'park-id' `
  -PublicationId 'publication-id-retourne-par-le-serveur'
```

`ParkId` et `PublicationId` doivent correspondre à l’annonce Facebook automatique du parc. La commande refuse une publication manuelle, étrangère ou non rattachée au parc, et le service n’accepte la reprise que depuis le statut `Failed`. Avant tout nouvel envoi, il recherche dans les publications de la Page le message exact autour de l’heure de la tentative : une correspondance unique réconcilie l’enregistrement sans doublon, aucune correspondance autorise seulement alors la relance du même enregistrement, et une recherche impossible ou ambiguë bloque tout envoi. Après l’appel, relancer `ResolveFacebookPublication` et exiger le statut `Published`. Ne jamais rappeler `PublishFacebook` ni fabriquer une publication manuelle pour contourner un échec : si la reprise ne publie ou ne réconcilie pas l’annonce, conserver la ligne du backlog et signaler le blocage.

Pour une page parc, `PublishFacebook` appelé sans `Message` et sans `ImageId` utilise le chemin d’annonce idempotent du parc. Une publication existante portant la clé du parc est renvoyée au lieu d’être recréée. Un message ou une image explicitement personnalisés restent une publication manuelle distincte.

## Annexe : cycle de vie du jeton

### Amorçage initial ou changement de compte

Cette procédure s’applique uniquement si le coffre local n’a pas encore été préparé, ou si le propriétaire demande explicitement de changer de compte :

1. Enregistrer l’adresse et le mot de passe dans le coffre local Windows, sans les écrire dans le dépôt, la conversation, la ligne de commande ni les logs. Pour `admin@amusement-parks.fun`, utiliser uniquement le mot de passe existant, transmis par le canal sécurisé du propriétaire ; générer un mot de passe aléatoire fort seulement pour un compte réellement nouveau :

   ```powershell
   $password | .\tools\codex\park-data-editor.ps1 `
     -Action SaveAccountCredential `
     -AccountEmail 'admin@amusement-parks.fun'
   ```

2. Si le compte n’existe réellement pas, lancer `RegisterAccount`, qui crée un compte local ordinaire par `POST /api/users`. Cette étape est interdite pour `admin@amusement-parks.fun`, déjà provisionné.
3. Pour un nouveau compte seulement, le propriétaire confirme l’adresse reçue et assigne lui-même `PARK_DATA_EDITOR` depuis l’administration.
4. Après cette autorisation explicite, lancer :

   ```powershell
   .\tools\codex\park-data-editor.ps1 -Action CreateToken
   ```

   Le client appelle `POST /api/auth/login`, puis `POST /api/park-data-editor/tokens` avec le JWT court obtenu. Un jeton technique ne peut jamais créer un autre jeton. Le secret, retourné une seule fois, est immédiatement chiffré localement et n’est pas affiché.

Aucune session de navigateur n’est nécessaire. `SaveToken` reste disponible pour importer exceptionnellement un jeton créé par un autre client, toujours par le pipeline et sans l’afficher.

### Remise chiffrée depuis un téléphone

Lorsque l’opérateur travaille sur Linux, sans le coffre Windows du propriétaire — Codex Cloud ou Muse —, le titulaire du compte `PARK_DATA_EDITOR` peut ouvrir **son propre profil** sur le site, coller une clé publique fournie par l’opérateur, puis créer un jeton de 30 jours. Le navigateur chiffre immédiatement le secret avec RSA-OAEP/SHA-256 et ne montre que le paquet `APF-PDE1.…`. L’API existante n’autorise cette création qu’avec le JWT du titulaire du rôle ; la fiche administrateur d’un autre utilisateur ne peut pas créer de jeton pour lui.

L’opérateur génère la paire de clés avec `node tools/codex/park-data-editor-cloud-handoff.mjs generate`. La clé privée reste dans `/dev/shm`, en mode `0600`, hors du dépôt. Le propriétaire colle uniquement la **clé publique** dans son profil, puis peut remettre le paquet **chiffré** dans la conversation. L’opérateur le déchiffre par l’entrée standard, avec `node tools/codex/park-data-editor-cloud-handoff.mjs redeem CHEMIN_CLE_PRIVEE`. La commande écrit le jeton dans un fichier temporaire directement sous `/dev/shm`, en mode `0600`, efface la clé privée et n’affiche que le chemin du fichier.

Sur cette machine Linux, appeler le client officiel Node avec `--ephemeral-token-path CHEMIN_JETON` pour chaque action, par exemple `node tools/codex/park-data-editor.mjs --action Status --ephemeral-token-path CHEMIN_JETON` : ce mode vérifie la localisation et les droits du fichier, et ne charge jamais le coffre Windows. Tester d’abord `Status`, puis les recherches requises. Le client Node n’implémente volontairement ni `SaveAccountCredential`, ni `RegisterAccount`, ni `CreateToken`, ni `SaveToken`, ni `ClearToken` : la remise chiffrée est sa seule source de jeton. Elle ne dispense d’aucune règle d’attente, d’audit ou de publication. À la fin de la session, `node tools/codex/park-data-editor-cloud-handoff.mjs clear CHEMIN_JETON` supprime la copie temporaire. Ne placer ni mot de passe ni jeton brut dans le dépôt, la conversation, les arguments de commande ou les logs. Une perte du fichier temporaire demande une nouvelle remise par le titulaire ; un `401` inattendu impose toujours l’arrêt et n’autorise aucune recréation automatique.

### Expiration et révocation

Un jeton expiré ne se réactive pas : après une expiration naturelle, l’opérateur peut en créer un nouveau avec `CreateToken` — explicitement, jamais en réaction automatique à un `401`. Une révocation, elle, coupe le workflow : nouveau jeton uniquement sur instruction explicite du propriétaire. Et pour empêcher toute recréation, le propriétaire retire le rôle `PARK_DATA_EDITOR` ou bloque le compte, avant ou en même temps que la révocation.

Pour couper l’accès depuis Codex :

```powershell
.\tools\codex\park-data-editor.ps1 -Action RevokeCurrent
```

`ClearToken` efface seulement la copie locale et ne remplace pas une révocation serveur. `ClearAccountCredential` efface les identifiants locaux sans supprimer le compte ; il rend tout renouvellement autonome impossible jusqu’à un nouvel amorçage.
