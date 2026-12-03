# Amusement Parks Fun Mobile — Périmètre fonctionnel cible

> Version de cadrage 1.0 — 3 décembre 2026 — **proposition à arbitrer par le propriétaire produit**.
> 
> Plateformes : Android en premier, iOS préparé dès le socle et publié après sa propre gate. Le choix KMP + Compose Multiplatform est déjà accepté.
> 
> Ce document définit le produit, ses exigences, son catalogue de capacités et les critères de réussite. Ce n'est ni un calendrier, ni une autorisation d'implémenter, ni une promesse de couverture de données. Le découpage détaillé en PR, versions et contrats viendra après l'arbitrage du périmètre et la conception UX. Les identifiants MOB sont stables et serviront à tracer les lots et tests.

## 1. Références et limites

- [ADR KMP/CMP](../architecture/mobile-framework-decision-2026-12-03.md).
- [Inventaire de réutilisation Web/API du 3 décembre](../architecture/mobile-existing-capabilities-audit-2026-12-03.md), basé sur master f8aff8ab.
- [Roadmap écosystème](../roadmaps/mobile-ecosystem-roadmap.md), qui conserve ses gates techniques ECO.
- [Guide métier Product Growth](../architecture/product-growth-final-guide-2026-09-30.md) et [roadmaps spécialisées](../roadmaps/product-growth/README.md).
- [Plans officiels](../roadmaps/official-park-maps-5.1-roadmap.md).

Les fonctionnalités marquées réutilisables proviennent de ces références : catalogue, standalone, cartes, horaires, tarifs, météo, Passeport, RANK, SHARE, FIT, WATCH, TRIP, HIST, LIVE, QUAL, mode Terrain. Le code présent n'est pas une preuve d'activation, de qualité, de droits ou de disponibilité sur tous les parcs. Les comportements mobiles, horizons et concepts signatures sont des propositions nouvelles ; aucune étude de concurrence exhaustive ni preuve d'originalité mondiale n'est revendiquée.

## 2. Vision et positionnement

**Un compagnon universel, avant, pendant, après et entre les visites, indépendamment du parc.** Le Web est une destination éditoriale publique, partageable et indexable ; le mobile devient l'outil personnel quotidien, capable d'accompagner une journée avec réseau médiocre. Le compte, les votes, les visites, les collections, les voyages, les profils et les partages ne sont pas des silos par plateforme.

| Moment | Question utilisateur | Réponse mobile |
|---|---|---|
| Avant | Où aller, quand, avec qui, à quel coût et qu'emporter ? | Explorer, Park Fit, voyages, checklist, téléchargement |
| Pendant | Où suis-je, que faire maintenant, où sont les services, qu'ai-je fait ? | Mode Visite, carte offline, boussole des envies, journal instantané |
| Après | Qu'ai-je vécu, qu'est-ce que je veux garder ou partager ? | Passeport, récapitulatif, statistiques, souvenirs et export |
| Entre | Quoi de neuf, quel est mon prochain objectif ? | Radar, collections, histoire, suivis et idées de voyage |

Le produit n'exige pas de compte pour consulter le catalogue ou utiliser la visite locale. Il n'exige pas de localisation pour trouver un parc. Les fonctions centrales ne sont pas conditionnées à la publicité, au partage social ou au consentement analytics.

### 2.1 Publics, besoins et limites

| Public | Objectif principal | Besoin spécifique |
|---|---|---|
| Visiteur occasionnel | Trouver les informations fiables sans apprentissage | Lancer une visite en quelques gestes, recherche et carte lisibles |
| Passionné de parcs/coasters | Conserver une mémoire fiable et complète | Plusieurs tours, premières, anciennes attractions, stats et classements |
| Famille | Passer une bonne journée sans arbitrages pénibles | Taille, restrictions documentées, temps de repos, budget, services |
| Personne ayant des besoins d'accessibilité | Décider et se déplacer avec autonomie | Sources officielles, itinéraires documentés, incertitude visible, lecteur d'écran |
| Groupe d'amis | Organiser et retrouver un programme partagé | Préférences individuelles, consentement, rôles, pas de suivi imposé |
| Voyageur international | Trouver et préparer des expériences en déplacement | 8 langues, fuseaux, monnaies, packs et liens externes |
| Visiteur nostalgique | Retrouver les parcs disparus ou dans leur état passé | Date partielle, lignées et histoire sourcée |
| Contributeur / éditeur autorisé | Corriger des informations sur le terrain | Saisie structurée, preuves, modération et circuit existant |
| Parc partenaire (ultérieur) | Publier des informations officielles | Contrats de données et responsabilités explicites |

Ne jamais faire de Park Fit ou d'un filtre de taille une autorisation de monter dans une attraction. Les consignes et le personnel du parc priment. Aucun suivi de mineur, aucune localisation de tiers sans consentement individuel. L'application n'est ni un système de secours, ni une billetterie officielle, ni un substitut aux outils de sécurité des parcs.

### 2.2 Principes produit

1. Local-first : une action essentielle persiste avant de dépendre d'un réseau, les données partagées sont validées par le serveur ensuite.
2. Pas de nouveau backend parallèle ni de copie des règles de calcul de RANK, PASS, FIT ou TRIP. Réutiliser les contrats lorsque adaptés, les étendre rétrocompatiblement sinon.
3. Données de contexte datées, sourcées, distinguant connu, inconnu, non applicable, périmé, non couvert, suspendu et refusé. Ne jamais confondre « pas de données » et « fermé ».
4. Confidentialité par défaut, permissions progressives, tout partage est explicite et révocable. Le mode privé fonctionne même sans analytics.
5. Conception native à une main, lisibilité dehors, mode sombre/clair, grandes cibles et action rapide. Pas d'écran complexe en situation de déplacement.
6. Coût prévisible : pas d'abonnement tiers obligatoire sans arbitrage. Ne pas redistribuer de carte, média ou live sans droit ; pas de scraping opportuniste depuis le téléphone, pas de calcul lourd par utilisateur sur le VPS.
7. Le catalogue peut être mondial en ligne ; le statut mobile dépend du lieu et de la capacité (offline, carte, horaires, live, routage), pas de la seule visibilité Web.
8. Aucun objectif, classement, score ou notification n'incite à se mettre en danger, à courir, à enfreindre un règlement ou à maximiser les tours au détriment de la sécurité.

## 3. Horizons et légende du catalogue

Il s'agit d'une **priorisation proposée**, pas d'une roadmap datée. Les horizons sont des portes d'entrée ; les fonctionnalités ne passent pas en développement sans Definition of Ready, droits, critères et arbitrage.

| Horizon | Sens |
|---|---|
| P | Pilote technique/terrain anonyme, distribution interne puis fermée sur un parc de référence |
| V1 | Première version publique Android proposée : noyau utile, compte optionnel, synchronisation vérifiée, couverture qualifiée |
| V2 | Enrichissement après preuve d'usage et faisabilité (préparation avancée, contexte live et signatures) |
| V3 | Écosystème et communauté, dépendances opérationnelles plus fortes |
| LAB | Expérimentation, partenariat ou technologie avancée ; aucune promesse de livraison |

Les horizons sont cumulatifs. Le pilote reste sans compte, sans push, sans live, sans routage interne ni GPS de fond, conformément à ECO-C ; une V1 publique est **distincte** du pilote et requiert les gates B/C/D et stores. Une capacité avancée nécessaire à une V1 conditionnelle devra être explicitement arbitrée, pas silencieusement promue. L'absence de live n'empêche pas une V1 honnête.

Légende : **R** = capacité serveur existante à réutiliser ; **A** = adaptation/extension native ou contrat ; **N** = nouvelle capacité ; **W** = contenu privilégié sur le Web avec lien/repli. **L** = résultat utilisable hors réseau après installation/synchronisation préalable, **D** = mode dégradé local avec limites datées ou écriture en file, **O** = nécessite une connexion, **—** = pas applicable. Ces lettres décrivent l'usage, pas l'état d'implémentation. Une lecture privée hors ligne exige le bon propriétaire de la session.

## 4. Catalogue exhaustif des capacités

Chaque ligne associe un comportement observable, une condition de validation et un horizon. Les noms d'écran et d'objets sont indicatifs.

## Synthèse du catalogue

193 exigences/capacités identifiées (identifiants uniques), réparties dans 17 domaines. Le décompte est documentaire : il inclut les exigences transverses et les vues d'une même capacité dans différents parcours ; il ne représente ni le nombre de fonctionnalités indépendantes, ni le nombre de PR, ni des estimations de charge.

| Horizon | Capacités |
|---|---:|
| P | 38 |
| V1 | 55 |
| V2 | 58 |
| V3 | 23 |
| LAB | 19 |

| Domaine | Code | Nombre |
|---|---|---:|
| Accueil, installation et vie de l'application | APP | 12 |
| Explorer et découvrir | EXP | 15 |
| Packs hors connexion et stockage | OFF | 11 |
| Cartes, localisation et orientation | MAP | 13 |
| Préparer la visite et le voyage | PRE | 13 |
| Park Companion — mode visite | VIS | 15 |
| Mon Passeport — mémoire, collection et statistiques | PASS | 15 |
| Temps d'attente, état live et intelligence contextuelle | LIVE | 12 |
| Familles, accessibilité et groupes | FAM | 10 |
| Collections, radar et fidélisation entre visites | WATCH | 10 |
| Souvenirs, partage et communauté | SHARE | 9 |
| Identité, compte et données personnelles | ID | 11 |
| Synchronisation et cohérence Web/mobile | SYNC | 10 |
| Notifications et fonctions natives | NOT | 8 |
| Contribution, administration et partenaires | DATA | 8 |
| Qualité, données, confidentialité et publication | OPS | 13 |
| Laboratoire — concepts à éprouver, non promis | LAB | 8 |

### 4.1 Accueil, installation et vie de l'application

ECO-A00/A05/A06/B02/B05/C01/C05/F06 ; QUAL, routes publiques. Accès visiteur sans compte, données minimales.

| ID | Horizon | Socle | Offline | Fonction | Comportement attendu | Critère d'acceptation spécifique |
|---|---|---|---|---|---|---|
| MOB-APP-01 | P | N | L | Premier démarrage | Langue système proposée parmi les huit, choix modifiable ; présentation courte de l'utilité et accès immédiat sans compte ni permission. | Refuser tout onboarding optionnel n'empêche ni recherche ni lecture d'un pack. |
| MOB-APP-02 | P | N | L | Accueil contextuel | Montrer reprendre la visite, parc sélectionné, packs disponibles et recherche. Une session active est prioritaire sur les suggestions. | Après arrêt forcé, retour à la visite active et état cohérent. |
| MOB-APP-03 | P | A | L | Navigation native | Explorer, Visite, Passeport, espace personnel ; navigation système, retour Android, liens, état restauré et écrans secondaires. | Pas de boucle, perte de saisie ou barre recouvrant les actions ; lecteur d'écran et agrandissement. |
| MOB-APP-04 | P | A | D | Recherche/selection manuelle | Accès direct à un parc par nom, choix manuel possible quand GPS absent, distinction de type de lieu. | L'utilisateur peut ouvrir son parc déjà téléchargé en mode avion. |
| MOB-APP-05 | P | N | L | États réseau | Bannière discrète offline, récupération, dernière mise à jour et actions disponibles ; pas de spinner infini. | Aucune information locale disponible n'est bloquée par une API indisponible. |
| MOB-APP-06 | P | A | D | Compatibilité application | Versions prises en charge, maintenance, feature flags, repli sûr, message explicite en cas de version incompatible. | Un serveur indisponible ne rend pas illisibles les données locales compatibles. |
| MOB-APP-07 | V1 | N | L | Réglages et préférences | Langue, thème, taille du texte système, unités, qualité images, préférences réseau, consentements et diagnostics opt-in. | Paramètres persistants ; changement de langue n'efface pas un journal. |
| MOB-APP-08 | P | A | D | Liens profonds | Pilote : Android App Link vérifié vers le parc et repli Web. V1 : routes localisées par ID/slug, ouverture d'invitation ou partage selon capacité. | Lien invalide, expiré, non visible ou interdit donne un état dédié sans divulgation. |
| MOB-APP-09 | V1 | N | D | Assistance et mises à jour | Centre d'aide, tutoriels contextuels, contact, version et changelog mobile, rapport de bug expurgé, accès store. | Aucune coordonnée précise, token ou contenu privé n'est inclus automatiquement dans un rapport. |
| MOB-APP-10 | P | N | L | Accessibilité native | TalkBack, contraste, tailles dynamiques, réduction animations, focus, états textuels et listes alternatives à la carte. | Scénarios P/V1 complets sans dépendre de la couleur, du geste complexe ni de la carte seule. |
| MOB-APP-11 | V2 | N | D | Personnalisation d'accueil | Choix de rubriques, raccourcis et mode passionné/famille sans profilage imposé. | L'utilisateur peut réinitialiser et comprendre les suggestions. |
| MOB-APP-12 | LAB | N | D | Écosystème OS | Raccourcis app, partage natif, widgets et intégration de recherche OS pour contenus explicitement autorisés. | Aucune donnée de visite privée indexée ou affichée sur écran verrouillé sans choix. |

### 4.2 Explorer et découvrir

Parks, StandaloneAttractions, Search, NearbyDestinations, Ratings, références et historique ; ECO-C01/F06/F07. Le catalogue reste global, les fonctions terrain sont qualifiées.

| ID | Horizon | Socle | Offline | Fonction | Comportement attendu | Critère d'acceptation spécifique |
|---|---|---|---|---|---|---|
| MOB-EXP-01 | P | R | D | Catalogue de découverte | Liste paginée de parcs publics et attractions isolées, recherche nom, état et pays ; le pilote peut borner les résultats à un parc. | Types et identifiants préservés ; aucune attraction isolée artificiellement rattachée à un parc. |
| MOB-EXP-02 | V1 | A | D | Recherche globale et filtres | Recherche par parc, zone, attraction, type, pays/région, opérateur, constructeur, statut, catégorie si contractuellement disponibles. | Recherche vide et résultats partiels explicites ; aucun chargement massif du catalogue. |
| MOB-EXP-03 | V1 | A | D | Carte du monde / Radar | Explorer par région, rayon autour d'un point ou GPS facultatif, marqueurs regroupés, résultat liste ; mémoriser le dernier point choisi. | Sans permission, saisie de ville/point ; distance approximative distinguée d'un trajet. |
| MOB-EXP-04 | P | R | D | Fiche parc | Pilote : nom, lieu, inventaire et disponibilité du pack. V1 : photo/logo autorisés, statut, horaires du jour, tarifs, coordonnées, site officiel et readiness détaillée. | Valeurs inconnues non inventées ; version hors ligne datée, bouton de visite si pack exploitable. |
| MOB-EXP-05 | V1 | R | D | Fiche attraction isolée | Lieu indépendant, informations visiteur, catégorie, accès, coordonnées et historique disponible. | Ne pas appeler les routes d'un parc parent fictif ; support du journal à valider séparément. |
| MOB-EXP-06 | P | R | L | Fiche élément terrain | Pilote : nom, catégorie, zone et données essentielles sourcées des éléments disponibles ; V1 : image autorisée, informations structurées et restrictions étendues. | Fiche lisible offline après pack ; masquer ou dater ce qui n'est pas connu. |
| MOB-EXP-07 | V1 | R | D | Horaires et saisons | Calendrier officiel disponible, jours spéciaux, fuseau du parc, prochaines ouvertures connues ; pas d'extrapolation. | Un jour non renseigné est inconnu, pas fermé ; horaires du jour datés. |
| MOB-EXP-08 | V1 | R | D | Tarifs et liens de réservation | Tarifs structurés, catégories et validité, devise originale, lien officiel de billetterie externe. | Aucune promesse de prix ou disponibilité ; afficher date et conditions ; pas de paiement intégré. |
| MOB-EXP-09 | V1 | R | D | Fiches techniques des attractions | Type, constructeur, caractéristiques connues, date, restriction et historique ; unités adaptées à la langue. | Les faits structurés absents ne sont pas déduits d'une description. |
| MOB-EXP-10 | V1 | R | D | Classements publics et personnels | Consulter les rangs, preuve et méthodologie RANK ; filtrer les périmètres existants. | Pas de rang inventé pour preuve insuffisante ; aucune fusion votes et tours. |
| MOB-EXP-11 | V2 | R | D | Photos et vidéos | Galeries natives paginées, aperçu autorisé, partage/lien source ; vidéo externe si adaptée. | Téléchargements médias uniquement autorisés ; pas de préchargement de vidéos en données mobiles. |
| MOB-EXP-12 | V2 | R | O | Actualités contextualisées | Articles des parcs suivis, ouverture ou fermeture durable, nouvelles zones, événements vérifiés ; lien Web profond. | Ne pas présenter une rumeur comme annonce ; date, source et statut. |
| MOB-EXP-13 | V2 | R | D | Histoire et lignées | Frises, état historique à une date, changement de nom, comparaison et attractions disparues. | Préserver dates partielles, preuves et incertitudes ; contenu lourd en ligne ou via Web. |
| MOB-EXP-14 | V2 | A | D | Découverte personnalisée | Suggestions par envies explicites, parcs non visités, nouveautés, proximité, goûts ; réglage et désactivation. | Expliquer les facteurs et ne pas assimiler absence de visite enregistrée à absence réelle de visite. |
| MOB-EXP-15 | V3 | A | D | Destinations et voyage multi-parcs | Relier attractions isolées et parcs d'une même région, distance approximative et liens de trajet externes. | Pas d'itinéraire routier calculé sans données adaptées ; l'ordre de visite reste modifiable. |

### 4.3 Packs hors connexion et stockage

ECO-A04/B03/B04/C02 ; nouvelle infrastructure pack, réutilisation catalogue et documents autorisés ; priorité centrale.

| ID | Horizon | Socle | Offline | Fonction | Comportement attendu | Critère d'acceptation spécifique |
|---|---|---|---|---|---|---|
| MOB-OFF-01 | P | N | D | Catalogue de packs | Présenter les parcs supportés, révision, date, langues, contenu, droits, taille, couverture carte et disponibilité des fonctions. | Ne pas proposer un pack non qualifié ; distinguer parc en ligne seulement. |
| MOB-OFF-02 | P | N | D | Choisir un pack | Niveau essentiel/standard/complet si droits, langue principale et éventuellement secondaire, taille et espace nécessaire ; Wi-Fi par défaut proposé. | Choix explicite ; pas de téléchargement de toutes les langues/médias. |
| MOB-OFF-03 | P | N | D | Téléchargement durable | Progression, pause, annulation, reprise et erreurs (espace, réseau, checksum, droits). Téléchargement dans espace temporaire. | Interrompre/reprendre, corrompre un chunk et remplir le disque sans perdre le pack actif. |
| MOB-OFF-04 | P | N | L | Installation atomique | Manifeste versionné, compatibilité, vérifications, migration transactionnelle, bascule puis ancienne révision de repli bornée. | Après fermeture pendant installation, l'ancienne version reste utilisable ou le pack est clairement absent. |
| MOB-OFF-05 | P | N | L | Lecture locale essentielle | Fiche, catégories, recherche locale, carte géographique autorisée, plan officiel si inclus, services, journal. | Mode avion après téléchargement : aucun appel nécessaire pour les scénarios P. |
| MOB-OFF-06 | P | N | D | Fraîcheur et invalidation | Dates et TTL par type ; revalidation ETag ; affichage prudent des données durables et suppression/masquage des live expirés ; traitement des retraits à reconnexion. | Un pack ancien ne se présente jamais comme actualisé ; hors ligne, retrait distant non instantané clairement assumé. |
| MOB-OFF-07 | P | N | L | Gestion du stockage | Lister poids par parc et langue, supprimer pack, confirmer média privé séparément, quotas/cache et nettoyage borné. | Suppression pack ne supprime pas le journal, ses références minimales ou une outbox. |
| MOB-OFF-08 | V1 | N | D | Mises à jour de packs | Vérification légère, téléchargement manuel/optionnel Wi-Fi, modifications partielles si format validé, reprise et rollback. | Mise à jour incompatible ou interrompue sans dégradation de la visite active. |
| MOB-OFF-09 | V1 | N | D | État de disponibilité | Écran par parc : carte, données, langues, horaires, plan, live, et GPS indépendants ; choix mode léger si données limitées. | Chaque fonction sait pourquoi elle est absente ; pas de faux badge '100 % disponible'. |
| MOB-OFF-10 | V2 | N | D | Préchargement intelligent | Proposer les packs des voyages proches et favoris sur Wi-Fi et selon stockage, confirmation et désactivation. | Aucune tâche forcée ni pack inutile hors budget. |
| MOB-OFF-11 | V2 | N | L | Export/import local contrôlé | Si droits et confidentialité compatibles, réimporter un journal utilisateur et restaurer ses réglages selon format versionné. | Ne pas importer de secrets, pack tiers non signé/validé ou données privées d'un autre compte. |

### 4.4 Cartes, localisation et orientation

ECO-A01/A04/C03/E06/E08/G05 ; Parks/map-items, ParkZones/explorer, plans officiels. MapLibre candidat, SDK/droits à confirmer.

| ID | Horizon | Socle | Offline | Fonction | Comportement attendu | Critère d'acceptation spécifique |
|---|---|---|---|---|---|---|
| MOB-MAP-01 | P | A | L | Carte native de parc | Pan, zoom, reset, rotation si utile, marqueurs regroupés, catégories, zones et légende ; images/couches licenciées. | Fluide sur appareil de référence ; carte accessible offline et liste alternative. |
| MOB-MAP-02 | P | A | L | Points d'intérêt | Attractions, services, restaurants, boutiques, spectacles, WC, entrées et points pratiques si référencés ; filtre et fiche au toucher. | Coordonnée inconnue = visible dans liste seulement ; aucune position inventée. |
| MOB-MAP-03 | P | A | L | Position au premier plan | Permission au moment du besoin, indication précision, centrage volontaire, compas si fiable ; arrêt lorsque carte non visible. | Refus, précision faible, absence de fix et révocation ne bloquent pas carte ni journal. |
| MOB-MAP-04 | P | N | L | Direction et distance | Distance à vol d'oiseau et direction clairement étiquetées ; pas de prétendu itinéraire. | Obstacle/lac entre utilisateur et cible ne donne jamais une instruction de traversée. |
| MOB-MAP-05 | P | A | L | Plan officiel du parc | Lecteur natif PDF/image selon format, zoom et millésime ; téléchargement si autorisé, source et année. | Le plan ne reçoit pas de point GPS sans géoréférencement validé. |
| MOB-MAP-06 | V1 | A | L | Recherche sur carte | Trouver un élément, zone, catégorie, WC ou restauration, voir autour de soi ou d'un point choisi, recentrer. | Résultats stables offline ; aucun tri par distance prétendument piétonne. |
| MOB-MAP-07 | V1 | N | L | Repères personnels | Mémoriser parking, casier ou rendez-vous en local, étiquette et suppression. | Coordonnées personnelles privées, pas d'envoi serveur automatique. |
| MOB-MAP-08 | V2 | N | D | Géoréférencement de plans | Si autorisé, points de contrôle validés et indication précision, bascule carte/plan. | Plan déformé ou non validé désactive superposition GPS. |
| MOB-MAP-09 | V2 | N | L | Itinéraire piéton interne | Calcul seulement sur graphe validé, entrées/chemins, obstacles, sens et fermeture connue ; distance/durée estimées. | Pas de traversée interdite ; chemins inconnus => direction approximative, aucun routage. |
| MOB-MAP-10 | V2 | N | D | Itinéraire adapté | Filtres escaliers/pentes/accès lorsque sourcés, alternatives et inconnues signalées. | Pas de garantie d'accessibilité ni d'itinéraire praticable en absence de données. |
| MOB-MAP-11 | V2 | N | D | Détection du parc | Suggérer un parc proche, confirmation manuelle, GPS au premier plan ; aucune visite créée automatiquement. | Parcs contigus ou GPS imprécis => choix explicite. |
| MOB-MAP-12 | V3 | N | D | Geofencing opt-in | Proposer de commencer une visite pour les parcs choisis, périmètres bornés, arrêt après usage. | Refus et événement retardé sans impact ; jamais une preuve de présence. |
| MOB-MAP-13 | LAB | N | D | Indoor et position avancée | BLE/beacons, zones intérieures ou géoréférencement renforcé sous partenariat. | Précision mesurée, accès et maintenance autorisés ; pas de collecte permanente. |

### 4.5 Préparer la visite et le voyage

ECO-D03/F03/F06 ; FIT, TRIP, WATCH, horaires et tarifs. Pas de nouveau moteur FIT/TRIP.

| ID | Horizon | Socle | Offline | Fonction | Comportement attendu | Critère d'acceptation spécifique |
|---|---|---|---|---|---|---|
| MOB-PRE-01 | V1 | R | D | Collections de préparation | Vue de préparation des favoris et à visiter (MOB-WATCH-01/02), accès rapide au parc et au téléchargement ; pas de stockage concurrent. | Changement local visible et statut sync explicite ; états non confondus. |
| MOB-PRE-02 | V1 | A | L | Checklist personnelle | Liste modifiable de choses à emporter, éléments à ne pas oublier, état local et modèle réutilisable. | Ne pas demander compte ou permissions pour cocher ; pas de promesse médicale. |
| MOB-PRE-03 | V1 | A | D | Liste des envies du parc | Marquer attractions et expériences souhaitées, priorité, contraintes personnelles et exclusions ; premier niveau local. | Un élément supprimé/fermé ne disparaît pas silencieusement ; proposer correction. |
| MOB-PRE-04 | V1 | R | D | Voyages existants en lecture | Consulter les voyages TRIP, jours, parc, programme et préférences accessibles au rôle ; cache privé choisi. | Un voyage révoqué n'est plus accessible après revalidation ; affichage offline daté, isolé par compte. |
| MOB-PRE-05 | V2 | R | O | Park Fit individuel | Formulaire natif, résultats expliqués, critères modifiables, facteurs et données manquantes. | Réutiliser le moteur serveur ; aucun verdict de sécurité ni recommandation opaque. |
| MOB-PRE-06 | V2 | R | O | Park Fit groupe et comparaison | Profils de groupe, comparaison 2–4 parcs, contraintes et compromis explicités ; réutiliser profils privés. | Pas de divulgation des profils sans autorisation ni interprétation médicale. |
| MOB-PRE-07 | V2 | A | D | Calendrier et dates possibles | Horaires officiels connus, vacances/événements uniquement avec sources autorisées, météo et live historique si disponibles. | Distinguer historique, prévision et inconnue ; pas de prévision hors horizon. |
| MOB-PRE-08 | V2 | N | L | Budget prévisionnel | Billets, repas, transport, parking, achats personnels, devise d'origine, estimation et montant réel facultatif. | Séparer chiffres saisis, tarifs datés et conversion indicative ; pas de paiement. |
| MOB-PRE-09 | V2 | R | D | Éditer un voyage | Créer, renommer, dates, candidats, jours et programme via TRIP ; mode brouillon offline et revalidation rôle/version. | Conflits simultanés visibles, jamais d'écrasement silencieux. |
| MOB-PRE-10 | V2 | R | O | Coordination avant départ | Invitations, rôles, préférences par élément, synthèse et cohérence du programme. | Réutiliser invitations opaques et permissions ; token expiré sans fuite. |
| MOB-PRE-11 | V2 | A | D | Transition planifié → visite | Ouvrir la journée du voyage dans Mode Visite ; confirmer la transition TRIP → PASS et éviter création double. | Une confirmation répétée ne crée pas deux visites ; éléments prévus jamais comptés réalisés automatiquement. |
| MOB-PRE-12 | V2 | N | L | Rappels personnels | Départ, pack, billet, horaire de rendez-vous local ; parcours utilisateur utilisant MOB-NOT-02, opt-in, fuseau, snooze, annulation. | Refus des notifications sans impact ; heure locale et changement de fuseau testés. |
| MOB-PRE-13 | V3 | A | D | Circuit multi-parcs | Suggestions de séjour à partir de dates, préférences et distances autorisées ; export dans TRIP, modification manuelle. | Aucune réservation automatique ni promesse de faisabilité des trajets. |

### 4.6 Park Companion — mode visite

ECO-C04/D05/E03/F03 ; journal local et agrégat PASS. Cœur différenciant, anonyme dans P.

| ID | Horizon | Socle | Offline | Fonction | Comportement attendu | Critère d'acceptation spécifique |
|---|---|---|---|---|---|---|
| MOB-VIS-01 | P | N | L | Démarrer une visite | Choisir parc, date locale et commencer sans compte ; prévenir si session existante ; retour volontaire à une session. | Double clic ou reprise après crash ne crée pas deux sessions. |
| MOB-VIS-02 | P | N | L | Tableau de bord terrain | Affiche parc, carte, recherche, journal, compteur, état réseau et pack ; actions courantes à une main. | Les quatre actions principales restent utilisables au soleil et sans réseau. |
| MOB-VIS-03 | P | N | L | Enregistrer un tour | Action '+1 tour' depuis fiche/carte/liste, horodatage local, ID stable ; annulation immédiate. | Deux tours successifs distincts ; double événement du même geste dédupliqué. |
| MOB-VIS-04 | P | N | L | Marquer une expérience | Distinguer attraction réalisée, spectacle vu, service/repas éventuellement noté, envie et simple consultation ; types de journal à arbitrer avec PASS. | Aucune consommation d'un service ne devient un tour d'attraction. |
| MOB-VIS-05 | P | N | L | Journal de la journée | Timeline triée, correction de date/heure et ordre, suppression d'un événement erroné, compteur mis à jour. | Après correction et redémarrage, la timeline et le compteur concordent. |
| MOB-VIS-06 | P | N | L | Fin, pause et reprise | Mettre en pause, terminer, reprendre/réouvrir explicitement, enregistrer une visite passée. | Aucune fin automatique due à sortie GPS, batterie faible ou changement de date. |
| MOB-VIS-07 | P | N | L | Récapitulatif local | Nombre de tours et éléments uniques, durée si saisie, liste des expériences, compléter des notes ; données manquantes explicites. | Ne pas confondre durée de présence, durée d'activité et temps d'attente. |
| MOB-VIS-08 | P | N | L | Restauration et protection | Survie aux fermetures forcées et redémarrage, mode avion, espace faible et changement de pack. | Pas de perte d'action confirmée ; données d'échec récupérables. |
| MOB-VIS-09 | V1 | A | D | Visite liée au compte | Rattacher au Passeport après authentification et confirmation du journal à importer ; support offline. | Même import retenté sans doublon ; conflit/visite existante proposé à l'utilisateur. |
| MOB-VIS-10 | V1 | A | L | Vue du programme du jour | Liste d'envies/éléments déjà réalisés, prochaines étapes manuelles, progression sans pression. | Programme n'impose ni ordre ni objectif ; possibilité d'ignorer ou corriger. |
| MOB-VIS-11 | V2 | N | L | Chronomètre de file personnel | Démarrer/arrêter manuellement l'attente, corriger ou abandonner ; historique privé par tour si modèle validé. | Mesure personnelle distincte des temps d'attente publics et de la durée du tour. |
| MOB-VIS-12 | V2 | N | L | Journal enrichi | Notes privées, ressenti et événements libres (pause, repas, incident, changement de programme), édition et export selon modèle. | Pas de diagnostic ni de publication automatique ; temps incertains identifiés. |
| MOB-VIS-13 | V2 | N | D | Mode spectacles | Horaires de représentation, prochaine séance, rappel local facultatif, lieu et repli si horaire inconnu. | Pas de disponibilité de siège ou horaire inventé ; changement communiqué uniquement si source. |
| MOB-VIS-14 | V2 | N | L | Mode économie de batterie | Réduire fréquence localisation et animations, cartes légères et activité de fond minimale ; conserver journal. | Batterie faible ne désactive pas saisie ni consultation essentielle. |
| MOB-VIS-15 | V3 | N | D | Session partagée | Joindre une visite de groupe avec programme et actions partagées explicitement, journaux individuels privés par défaut. | Quitter ou révoquer n'efface pas les historiques personnels. |

### 4.7 Mon Passeport — mémoire, collection et statistiques

PASS/RANK/HIST/SHARE existants, ECO-C04/D05/D06/F05. Le Passeport serveur est unique.

| ID | Horizon | Socle | Offline | Fonction | Comportement attendu | Critère d'acceptation spécifique |
|---|---|---|---|---|---|---|
| MOB-PASS-01 | P | A | L | Carnet anonyme local | Liste des visites locales, filtres date/parc, détail et reprise ; sauvegarde sur l'appareil. | Historique consultable sans compte, avertissement désinstallation/perte d'appareil. |
| MOB-PASS-02 | V1 | R | D | Passeport du compte | Afficher visites synchronisées, états, pagination, filtres, édition et suppression selon les droits. | Le Web et le mobile montrent la même vérité après synchronisation. |
| MOB-PASS-03 | V1 | R | D | Enregistrement rétrospectif | Créer une visite passée, date exacte ou partielle si le contrat le prévoit, ajouter des tours ; utiliser validation des cibles historiques. | Ne pas inventer un jour exact ni utiliser une attraction qui n'existait pas sans traitement explicite. |
| MOB-PASS-04 | V1 | R | D | Occurrences multiples | Occurrences séparées, réordonnancement, import batch borné, annulation et correction. | Un tour = un événement, pas un vote ; compteur exact après retry. |
| MOB-PASS-05 | V1 | R | D | Évaluation temporelle | Note d'une visite et d'un tour précis, commentaire privé ; demi-points et règles PASS existantes. | Une note temporelle ne modifie aucun agrégat de classement global. |
| MOB-PASS-06 | V1 | R | D | Préférence globale | Noter parc/attraction globalement avec une voix par utilisateur/cible ; distinguer de l'avis sur un tour. | Confirmation explicite, correction et suppression ; pas de vote automatique. |
| MOB-PASS-07 | V1 | R | D | Statistiques essentielles | Parcs visités, visites, éléments distincts, tours, années et progression sur historique connu. | Chiffres locaux provisoires identifiés ; cohérence serveur après sync. |
| MOB-PASS-08 | V2 | R | D | Statistiques avancées | Graphiques par parc, année, attraction, catégorie, constructeur, historique et première/dernière fois quand données exactes. | Éviter double compte des lignées et unités ; expliquer dénominateurs et périodes. |
| MOB-PASS-09 | V2 | A | D | Collection de passionné | Compteur de crédits selon définition transparente et filtres par type, pays, constructeur ; goals choisis. | Crédit = convention personnelle/documentée ; coaster fermé et relocation traités selon règles de lignée. |
| MOB-PASS-10 | V2 | R | D | Contexte historique | Retrouver état connu à la date de visite, anciens noms/éléments, incertitudes et demandes de correction. | Pas de reconstitution factice ; ouvrir histoire détaillée sur Web. |
| MOB-PASS-11 | V2 | R | O | Export du carnet | Réutiliser export PASS, proposer format local portable si autorisé, partage système et explication des champs. | Demande propriétaire authentifiée, export daté et non public par défaut. |
| MOB-PASS-12 | V2 | N | L | Souvenirs privés | Joindre photos choisies, légendes, date et notes ; stockage local privé, suppression et gestion espace. | Sélection photo système, EXIF/localisation traités, aucun accès global aux photos sans besoin. |
| MOB-PASS-13 | V3 | A | D | Sauvegarde des souvenirs | Sync média opt-in, quotas, compression et droits ; retrait/suppression et export. | Pas d'upload implicite, données d'autres personnes et mineurs protégées. |
| MOB-PASS-14 | V3 | N | D | Import historique externe | Importer CSV/format documenté fourni par utilisateur, mapping des cibles et doublons en preview. | Pas d'aspiration de compte tiers ; ambiguïtés nécessitent validation avant écriture. |
| MOB-PASS-15 | V3 | N | D | Objectifs et badges personnels | Objectifs de découverte, familles d'attractions et nouvelles régions, sans quotas de tours quotidiens ou compétition de vitesse. | Désactivable, pas de perte de badge punitive, pas de pression dangereuse. |

### 4.8 Temps d'attente, état live et intelligence contextuelle

LIVE existant et activation à vérifier, ECO-E01/E02/E03/E07. Pas de collecte externe non autorisée.

| ID | Horizon | Socle | Offline | Fonction | Comportement attendu | Critère d'acceptation spécifique |
|---|---|---|---|---|---|---|
| MOB-LIVE-01 | V2 | R | D | État live du parc | Statut par parc et éléments, source, heure d'observation, niveau de confiance et durée de validité. | Fermeture permanente, temporaire, inconnu et absence de donnée distingués. |
| MOB-LIVE-02 | V2 | R | D | Temps d'attente actuels | Liste et carte, tri si données comparables, dernière mise à jour ; état manquant explicite. | Une attente expirée ne se présente pas comme live ni zéro minute. |
| MOB-LIVE-03 | V2 | R | D | Alertes temporaires | Messages officiels/autorisés, priorité et dates ; repli vers contact/parc. | Pas de traitement d'alerte de sécurité comme garantie d'assistance temps réel. |
| MOB-LIVE-04 | V2 | R | O | Historique et tendances | Courbes horaires/journalières sur données autorisées, qualité et couverture visibles. | Données partielles et lacunes explicites ; pas de faux lissage. |
| MOB-LIVE-05 | V2 | R | O | Prévision conditionnelle | Afficher estimation uniquement lorsque modèle validé et couverture suffisante, intervalle et date. | Pas de prédiction si gate modèle/activation fermée ; distingue mesure et prévision. |
| MOB-LIVE-06 | V2 | A | D | Météo contextuelle | Météo actuelle et prévision source/date, abris/éléments indoor si catalogue fiable. | Météo périmée étiquetée ; aucune déduction automatique qu'une attraction ferme. |
| MOB-LIVE-07 | V2 | N | L | Boussole des envies locale | Trier candidats par préférence explicite, état fait/non fait, distance approximative et restrictions connues ; raisons et exclusions modifiables. | Fonctionne offline sans live, propose une option calme et explique les inconnues. |
| MOB-LIVE-08 | V2 | A | D | Que faire maintenant ? | Combiner boussole locale, ouverture, attente fraîche, temps restant, envies et programme ; proposer 3 options et raisons. | Aucun trajet ou attente inventé ; recalcul sur demande et refus de permission pris en compte. |
| MOB-LIVE-09 | V2 | N | D | Alertes de disponibilité | Surveiller une attraction choisie, retour en fonctionnement ou seuil d'attente uniquement si source fraîche. | Opt-in et fréquence bornée ; pas de spam ni promesse d'événement immédiat. |
| MOB-LIVE-10 | V3 | N | D | Contribution attente personnelle | Partager volontairement observation horodatée, provenance communautaire et contrôle anti-abus. | Pas d'envoi de position brute ni fusion aveugle avec source officielle ; modération avant diffusion. |
| MOB-LIVE-11 | V3 | N | O | Affluence contextualisée | Si données autorisées et modèle validé, tendances de fréquentation et limites par zone/jour. | Pas d'estimation pour une zone sans couverture ni publication de données individuelles. |
| MOB-LIVE-12 | LAB | N | D | Optimisation multi-objectifs | Exploration d'algorithme de journée sous contraintes de chemin, ouverture, préférences et incertitudes ; comparateur de scénarios. | Pas de promesse de journée optimale, benchmark contre heuristique simple et explicabilité obligatoire. |

### 4.9 Familles, accessibilité et groupes

FIT, TRIP et F03/F02 ; données fiables et minimisation. Pas de garantie médicale ni surveillance.

| ID | Horizon | Socle | Offline | Fonction | Comportement attendu | Critère d'acceptation spécifique |
|---|---|---|---|---|---|---|
| MOB-FAM-01 | V1 | A | L | Filtres pratiques | WC, restauration, zones calmes, premiers secours, accès, types d'expériences si données documentées. | Information inconnue différenciée ; liste alternative à la carte. |
| MOB-FAM-02 | V1 | R | L | Restrictions des attractions | Taille min/max, accompagnement, accessibilité et conditions connues avec source/date ; libellé officiel si disponible. | Aucun feu vert de sécurité ; consignes du parc priment. |
| MOB-FAM-03 | V2 | A | D | Profils de groupe privés | Contraintes et préférences explicites minimales, éviter diagnostics ou identités inutiles ; réutiliser Park Fit. | Modification/suppression, données privées séparées ; profil enfant local non identifiant privilégié. |
| MOB-FAM-04 | V2 | N | L | Mode journée tranquille | Prioriser repos, indoor, services et proximité selon envies et données, proposer alternatives non contraignantes. | Ne déduit pas de handicap, de santé ou de capacité physique. |
| MOB-FAM-05 | V2 | N | L | Points de rendez-vous | Choisir un point sur la carte, heure et note, partage volontaire par lien/code, sans suivi. | Possibilité de fonctionner par affichage du rendez-vous en mode avion. |
| MOB-FAM-06 | V2 | R | D | Programme partagé | Afficher programme TRIP et préférences synthétiques, rôle lecture/édition, mise à jour/repli local. | Seuls membres autorisés accèdent ; statut offline et changements concurrents explicites. |
| MOB-FAM-07 | V3 | N | D | Présence de groupe volontaire | Indiquer 'ici', 'en pause', 'au rendez-vous' par action manuelle et durée limitée. | Pas de localisation permanente ni lecture automatique du journal personnel. |
| MOB-FAM-08 | V3 | N | O | Localisation temporaire entre adultes consentants | Partage explicite de position pour une session courte, destinataires nommés, expiration, pause et retrait. | Un membre ne peut pas activer le partage d'un autre ; pas de suivi de mineur ni historique de trajets. |
| MOB-FAM-09 | V3 | N | D | Suggestions de compromis | Proposer options convenant à plusieurs, expliquer conflits d'envies et laisser choix au groupe. | Pas de classement des personnes, ni exposition d'une contrainte privée. |
| MOB-FAM-10 | LAB | N | D | Partenariat accessibilité | Données de cheminements/équipements vérifiées et contact parc, possibilité de remontée encadrée. | Validation éditoriale et technique ; pas de responsabilité de secours transférée à l'app. |

### 4.10 Collections, radar et fidélisation entre visites

WATCH, RANK, EXP, HIST, ECO-D03/E05/F06/F07. Intentions et signaux distincts.

| ID | Horizon | Socle | Offline | Fonction | Comportement attendu | Critère d'acceptation spécifique |
|---|---|---|---|---|---|---|
| MOB-WATCH-01 | V1 | R | D | Favoris | Enregistrer/supprimer parc ou cible compatible, listes privées et accès rapide. | Action idempotente et convergente avec le Web. |
| MOB-WATCH-02 | V1 | R | D | À visiter | Liste de souhaits distincte des favoris, état local puis sync. | Une visite n'efface pas une envie sans choix ou règle explicitement acceptée. |
| MOB-WATCH-03 | V1 | R | D | Classements personnels | Consulter classement et notes synchronisés, filtres existants, modification explicite. | Méthodologie identique au Web ; absence de note distincte de note basse. |
| MOB-WATCH-04 | V2 | R | D | Surveillances | S'abonner aux changements factuels d'un parc/élément, pause, reprise, suppression. | Réutiliser WatchSubscriptions ; pas de nouvelle table de préférences concurrente. |
| MOB-WATCH-05 | V2 | R | D | Centre de notifications | Notifications factuelles/live existantes, lu/non lu, masquer, détails source et date. | Actions convergentes et deep links valides ; aucune donnée d'un autre compte. |
| MOB-WATCH-06 | V2 | A | D | Radar des nouveautés | Nouvelles ouvertures, annonces officielles, changements durables et fermetures définitives selon collections/région. | Séparer annonce, date prévue et ouverture confirmée ; pas de rumeurs. |
| MOB-WATCH-07 | V2 | A | D | Carte de progression | Parcs enregistrés visités/à visiter, pays et régions explorés selon journal ; filtres et objectif choisi. | Une visite inconnue reste non renseignée ; aucun classement public par défaut. |
| MOB-WATCH-08 | V2 | N | L | Collections thématiques | Listes privées personnalisées (coasters, parcs de Noël, parcs historiques...), ordre et tags. | Aucun changement des favoris existants ; export et suppression. |
| MOB-WATCH-09 | V3 | N | D | Calendrier personnel | Dates de voyages, ouvertures suivies et rappels choisis, export calendrier système facultatif. | Pas de création d'événement externe sans action explicite. |
| MOB-WATCH-10 | V3 | N | D | Découvertes récurrentes | Digest choisi par cadence et thèmes, explication, pause et désabonnement. | Pas de notification marketing imposée ni fréquence agressive. |

### 4.11 Souvenirs, partage et communauté

SHARE, PASS, RANK, Comments, modération ; ECO-F01/F04/F05. Toute publication reste une action explicite.

| ID | Horizon | Socle | Offline | Fonction | Comportement attendu | Critère d'acceptation spécifique |
|---|---|---|---|---|---|---|
| MOB-SHARE-01 | V1 | A | D | Partage système de fiche | Partager URL publique localisée via OS, carte/attraction/park ; repli Web. | Ne partage pas position ni identifiant de session. |
| MOB-SHARE-02 | V2 | R | O | Récapitulatif partageable | Prévisualiser visite/année/profil via snapshots SHARE, choisir ce qui apparaît, publier et copier lien. | Révocation, rotation et cache contrôlés ; pas de donnée privée implicite. |
| MOB-SHARE-03 | V2 | R | O | Classements et comparaison consentie | Partager classement, inviter à comparaison de profils, accepter/révoquer ; utiliser règles existantes. | Consentement bilatéral et pas d'exposition avant acceptation. |
| MOB-SHARE-04 | V2 | N | L | Carte souvenir locale | Composer une image récapitulative à partir de données choisies, date, parc et stats ; source des images autorisée. | Prévisualisation, sélection des champs, aucune publication automatique. |
| MOB-SHARE-05 | V3 | A | O | Commentaires et avis publics | Étudier lecture et contribution ; actuellement POST commentaire réservé modérateur/admin dans code audité. | Contribution publique seulement après contrat, règles, blocage/signalement et modération validés. |
| MOB-SHARE-06 | V3 | N | O | Signalements communautaires | Signaler contenu abusif, faux, photo ou donnée erronée, suivi minimal et blocage utilisateur si applicable. | Signalement n'efface pas directement le catalogue ; traitement et recours documentés. |
| MOB-SHARE-07 | V3 | N | D | Cercles de passionnés | Groupes privés facultatifs, partage de listes et souvenirs consentis, invitations et départ. | Pas de réseau social public par défaut ; coûts et modération validés. |
| MOB-SHARE-08 | V3 | N | D | Défis découverte | Défis non compétitifs, sans vitesse, GPS probant ni obligation de consommer ; objectifs accessibles. | Pas de classement global par nombre de tours ou récompenses dangereuses. |
| MOB-SHARE-09 | LAB | N | O | Événements et rencontres | Coordination de rencontres partenaires/communautaires si règles de sécurité et modération établies. | Pas de rencontre de mineurs avec inconnus ni partage public de localisation précise. |

### 4.12 Identité, compte et données personnelles

ECO-A03/A05/D01/D02/D06, Users/Auth/QUAL. Le pilote est anonyme ; la V1 est proposée avec compte optionnel.

| ID | Horizon | Socle | Offline | Fonction | Comportement attendu | Critère d'acceptation spécifique |
|---|---|---|---|---|---|---|
| MOB-ID-01 | P | N | L | Identité locale anonyme | ID local non public, pas de compte serveur automatique ; expliciter absence de sync et risque désinstallation. | Refus compte/analytics n'empêche aucune capacité P. |
| MOB-ID-02 | V1 | A | O | Inscription et connexion | Compte existant, création, confirmation, récupération, flux natif sécurisé avec navigateur système et PKCE selon ADR. | Pas de secret client embarqué ni WebView d'identité ; erreur et annulation gérées. |
| MOB-ID-03 | V1 | A | O | Identités externes | Google et autres fournisseurs seulement après validation du flux, liaison explicite des comptes, option Apple si exigée avant iOS. | Pas de fusion sur simple correspondance d'email non vérifiée. |
| MOB-ID-04 | V1 | A | D | Sessions et tokens | Stockage sécurisé OS, rotation, renouvellement, expiration, révocation, appareil et déconnexion. | Après expiration offline, journal local privé selon politique ; aucune écriture serveur non autorisée. |
| MOB-ID-05 | V1 | A | D | Rattacher journal anonyme | Preview des visites, doublons et choix d'import ; conserver trace d'ID et statut. | Refuser import sans perte locale ; reprise après timeout ambigu. |
| MOB-ID-06 | V1 | A | L | Isolation des comptes | Cache, journal et outbox privés liés au propriétaire ; changement de compte, verrouillage et purge/choix explicite des brouillons. | Aucune donnée A visible/expédiée sous B ; pas de fusion silencieuse. |
| MOB-ID-07 | V1 | A | O | Gestion du profil | Nom public/avatar et langues/préférences via contrats ; accès et sécurité actuels conservés. | Permissions et validation serveur ; image choisie et suppression. |
| MOB-ID-08 | V1 | A | D | Consentements et confidentialité | Permissions OS progressives, catégories séparées, retrait, politique accessible ; stockage/retention expliqués. | Retrait effectif, pas de dark pattern ni accès bloqué à une fonction non dépendante. |
| MOB-ID-09 | V1 | A | O | Suppression de compte | Procédure et conséquences visibles, confirmation forte, suppression côté serveur et purge locale réconciliée. | Une suppression échouée n'est pas présentée comme effective ; traitement outbox et sauvegardes prévu. |
| MOB-ID-10 | V1 | A | O | Export et droits utilisateur | Parcours export global existant, demande et récupération, suppression indépendante des packs publics. | Export propriétaire, pas de lien public ni secrets. |
| MOB-ID-11 | V2 | A | O | Appareils et révocation distante | Liste de sessions, déconnecter un appareil, visibilité dernière activité non précise. | Appareil révoqué cesse de synchroniser au retour réseau ; limite du offline expliquée. |

### 4.13 Synchronisation et cohérence Web/mobile

ECO-B01/B02/D04/D05/D06 ; Idempotency-Key et ExpectedVersion existent sur certaines mutations PASS, ne suffisent pas à eux seuls.

| ID | Horizon | Socle | Offline | Fonction | Comportement attendu | Critère d'acceptation spécifique |
|---|---|---|---|---|---|---|
| MOB-SYNC-01 | V1 | N | D | Outbox persistante | Chaque mutation supportée écrite localement avec propriétaire, ID stable, opération/version, état et dépendances avant envoi. | Crash après écriture ou réponse perdue ne duplique pas ni ne perd le fait. |
| MOB-SYNC-02 | V1 | A | D | Synchronisation bidirectionnelle | Envoyer lots bornés, obtenir état serveur, ID mapping et curseurs/versions compatibles avec API existante ; déclenchement manuel et opportuniste. | Deux appareils convergent sur scénarios validés ; pas de poll intensif. |
| MOB-SYNC-03 | V1 | N | D | État visible des changements | En attente, synchronisé, rejeté, conflit, hors ligne ; nombre d'opérations et actions relancer/voir erreur. | Pas de 'tout synchronisé' si outbox non vide ou pull incomplet. |
| MOB-SYNC-04 | V1 | A | D | Idempotence et ordre | Réutiliser clés/versions de PASS et contrats compatibles, créer parent avant occurrence, retries avec backoff/jitter. | Timeout ambigu, relecture et retry ne créent pas un deuxième tour. |
| MOB-SYNC-05 | V1 | N | D | Conflits et suppressions | Stratégies par agrégat ; favoriser fusion de faits distincts, confirmer changements destructifs, tombstones, pas de last-write-wins universel. | Modification/suppression concurrente affichée et résolue sans résurrection inattendue. |
| MOB-SYNC-06 | V1 | N | D | Contrat de reprise | Réessai borné, erreurs 401/403/429/5xx, opération définitivement invalide et file de rejet avec action utilisateur. | Respect Retry-After ; pas de boucle ni de perte de texte utilisateur. |
| MOB-SYNC-07 | V1 | A | L | Migrations et intégrité | SQLite versionné, tests d'upgrade, stockage atomique, sauvegarde de secours bornée ; états locaux compatibles. | Upgrade avec session active et outbox en attente sans corruption. |
| MOB-SYNC-08 | V1 | N | D | Sync et changement de compte | Suspendre puis purger ou garder un brouillon non synchronisé selon choix explicite et politique ; consentement au rattachement. | Aucune mutation n'est envoyée avec un autre propriétaire, même après relance. |
| MOB-SYNC-09 | V2 | A | D | Sync voyages, listes et profils avancés | Étendre à TRIP/FIT/collections thématiques après matrice de conflit et rôle ; lectures offline datées. | Droits révoqués et conflits de groupe traités côté serveur. |
| MOB-SYNC-10 | V2 | N | D | Transfert d'appareil | Reprise sur nouveau téléphone avec compte, restauration à partir du serveur et export local si autorisé. | Ne pas promettre récupération d'un journal anonyme perdu sans export. |

### 4.14 Notifications et fonctions natives

ECO-E05/E06/G01/G02/G03 ; WATCH, LiveAlerts et préférences existantes.

| ID | Horizon | Socle | Offline | Fonction | Comportement attendu | Critère d'acceptation spécifique |
|---|---|---|---|---|---|---|
| MOB-NOT-01 | V2 | A | D | Push de suivis | Canal Android puis APNs iOS, opt-in granulaire pour nouveautés/alertes/programme, tokens révocables par appareil. | Refus sans impact ; aucun détail privé ou localisation en payload. |
| MOB-NOT-02 | V2 | N | L | Notifications locales | Rappels choisis, rendez-vous, programme et action reprendre ; planification OS et heure du parc. | Annulation, changement de fuseau et arrêt session suppriment les rappels obsolètes. |
| MOB-NOT-03 | V2 | N | D | Paramètres de fréquence | Heures calmes, pause, catégories, résumé, désactivation ; distinction notifications de service/marketing. | Respect de la préférence et absence de spam ; ne pas demander permission au lancement. |
| MOB-NOT-04 | V2 | A | D | Ouvrir la bonne destination | Deep link, vérification permission/visibilité, repli sûr si contenu retiré ou hors réseau. | Pas de route admin ni page privée révélée sur écran verrouillé. |
| MOB-NOT-05 | V3 | N | D | Widget personnel | Prochaine visite, raccourci journal ou compteur choisi ; données minimales et date. | Masquer contenu privé si souhaité, pas de réveil réseau constant. |
| MOB-NOT-06 | LAB | N | D | Live Activity / notification persistante | Session active à durée limitée, action journal compatible OS, fin manuelle, opt-in. | Arrêt fiable, pas de service de fond artificiel ni consommation GPS permanente. |
| MOB-NOT-07 | LAB | N | D | Wear OS / watchOS | Ajouter tour ou voir prochaine envie depuis montre, fonctionnement et reprise testés. | Chaque action est idempotente, pas de dépendance à la montre pour le cœur du produit. |
| MOB-NOT-08 | LAB | N | D | QR/NFC volontaire | Ouvrir fiche ou enregistrer une interaction choisie à partir d'un tag autorisé et validé. | Pas de preuve automatique de visite ni exécution d'URL arbitraire. |

### 4.15 Contribution, administration et partenaires

ECO-A01/E04/F01/G07/G08 ; Mode Terrain et PARK_DATA_EDITOR existants. Séparer strictement visiteurs et administrateurs.

| ID | Horizon | Socle | Offline | Fonction | Comportement attendu | Critère d'acceptation spécifique |
|---|---|---|---|---|---|---|
| MOB-DATA-01 | V1 | A | D | Signaler une erreur de catalogue | Formulaire borné avec cible, catégorie, description, source facultative ; envoi en ligne ou draft local si prévu. | Le signalement ne modifie pas directement la fiche ; propriétaire et abus contrôlés. |
| MOB-DATA-02 | V2 | N | O | Signalement structuré de terrain | Position ou horaire proposé explicitement, photo choisie, précision et source, suivi de correction minimal. | Aucune collecte GPS automatique ; pas d'acceptation sans validation. |
| MOB-DATA-03 | V3 | A | D | Mode Terrain éditorial natif | Si besoin démontré, rôles dédiés, checklist, traitement et audit des champs ; réutiliser services admin existants. | Pas de privilège admin dans build publique ni contournement du flux PARK_DATA_EDITOR. |
| MOB-DATA-04 | V3 | N | O | Modération et réputation | File de vérification, règles anti-abus, limites, sources, droits photo et historique de décision. | Aucune donnée communautaire n'est publiée automatiquement avant contrôle requis. |
| MOB-DATA-05 | V3 | N | D | Readiness mobile administrable | Définir couverture par capacité et parc, révisions/validation, blocage et retrait ; relier audit existant. | Un parc visible mais non qualifié offline reste consultable en ligne sans promesse de pack. |
| MOB-DATA-06 | LAB | N | O | Portail partenaires | Provenance officielle, contrats et droits de diffusion, comptes dédiés et quotas. | Aucune source partenaire ne contourne validation ni obligations légales. |
| MOB-DATA-07 | LAB | N | D | Activités partenaires / QR | Intégration de contenus ou signalétique seulement avec accord et coûts de maintenance. | Pas de dépendance commerciale pour utiliser le noyau. |
| MOB-DATA-08 | LAB | N | O | Média propriétaire | Vidéo/photo/archives produites ou sous licence, publication et accessibilité. | Coût de bande passante, droits, retrait et stockage approuvés. |

### 4.16 Qualité, données, confidentialité et publication

ECO-A05/A06/A07/B01/B06, QUAL, gates de stores. Exigences de produit, non un découpage de CI.

| ID | Horizon | Socle | Offline | Fonction | Comportement attendu | Critère d'acceptation spécifique |
|---|---|---|---|---|---|---|
| MOB-OPS-01 | P | N | L | Performance appareil | Démarrage, fluidité, latence locale, mémoire, taille et batterie mesurés en release sur milieu de gamme. | Objectifs initiaux ADR (1,5 s, 60 FPS, 200 ms, 50 Mo) à confirmer ; pas de benchmark fictif. |
| MOB-OPS-02 | P | A | D | Charge API et stockage | Pagination, cache, ETag, packs préconstruits et lectures locales ; métrique CPU/RAM/bande passante. | Scénario journée et téléchargement bornés, pas de fan-out massif ni reconstruction par utilisateur. |
| MOB-OPS-03 | P | N | L | Tests offline et erreurs | Mode avion, réseau lent, interruption, espace faible, kill/restart, GPS refusé, migration et pack invalide. | Scénarios P reproductibles sur appareils réels. |
| MOB-OPS-04 | P | A | D | Observabilité privée | Crash/ANR, erreurs, latences et états sync agrégés, version/OS ; analytics minimaux séparés. | Aucun secret, position exacte ou contenu de journal en logs/analytics. |
| MOB-OPS-05 | P | N | D | Distribution Android et préparation iOS | Build release signée interne, compilation commune iOS sur macOS ; versions indépendantes du site. | Pas de publication automatique depuis master Web ; signature et secrets isolés. |
| MOB-OPS-06 | V1 | A | D | Internationalisation | Huit langues Web (fr/en/de/nl/it/es/pl/pt), formats locaux, fuseaux/monnaies, pluriels, fallback signalé. | Aucun texte brut de clé ni fausse traduction de données ; offline langue choisie. |
| MOB-OPS-07 | V1 | N | L | Sécurité applicative | TLS, validation et autorisation serveur, stockage privé, secrets absents du binaire, dépendances suivies. | Test cross-user, liens malveillants, token révoqué, backups/restauration et données privées. |
| MOB-OPS-08 | V1 | A | D | Conformité et stores | Inventaire des données, permissions, politique confidentialité, conditions, suppression compte, déclarations de collecte et contenus. | Règles et exigences SDK cibles revérifiées à soumission ; aucune approbation présumée. |
| MOB-OPS-09 | V1 | N | D | Support et incidents | Kill switches compatibles offline, support, statut maintenance, procédure retrait d'un pack et version obsolète. | Simulation d'arrêt live/sync, app ancienne et API indisponible sans perte du journal. |
| MOB-OPS-10 | V1 | N | D | Readiness multi-parcs | Matrice capacité/langue/qualité/droits/poids par lieu, critères d'entrée et retrait. | Test sur parc pilote puis deuxième parc différent et cas standalone si supporté ; couverture qualifiée uniquement. |
| MOB-OPS-11 | V1 | N | O | Bêta et publication Android | Recrutement de testeurs, distribution fermée, fiches store, conformité et rollout progressif. | Gate P/C/D, scénarios, revues, règles Play vérifiées et aucune perte de données bloquante. |
| MOB-OPS-12 | V2 | N | O | Publication iOS | Test iPhone réel, compilation et signature Xcode, TestFlight, Universal Links, cycle identité et permissions spécifiques. | Parité du cœur P/V1, adaptation des fonctionnalités OS et gate Apple indépendante. |
| MOB-OPS-13 | V3 | N | D | Modèle économique éventuel | Coûts, affiliation transparente ou premium optionnel, règles des stores et séparation des recommandations. | Aucun service obligatoire payant avant accord ; pas d'influence commerciale opaque. |

### 4.17 Laboratoire — concepts à éprouver, non promis

ECO-G01 à G08, idées nouvelles sous mini business case. Pas de budget ni de calendrier engagé.

| ID | Horizon | Socle | Offline | Fonction | Comportement attendu | Critère d'acceptation spécifique |
|---|---|---|---|---|---|---|
| MOB-LAB-01 | LAB | N | L | Park Rewind | Rejouer les visites passées à partir des états historiques sourcés, ancienne carte autorisée, attractions disparues et souvenirs. | Distinguer souvenir déclaré, fait historique et lacune ; aucun itinéraire historique inventé. |
| MOB-LAB-02 | LAB | N | L | Carte souvenir évolutive | Carte personnelle des zones explorées selon journal (pas traçage GPS), comparaisons entre visites. | Zones approximatives et données privées ; aucune mesure de présence implicite. |
| MOB-LAB-03 | LAB | N | D | Park DNA | Profil de goûts explicable construit avec notes et préférences choisies ; rapprochement avec éléments non connus. | Pas de profilage sensible ni vérité fondée sur faible échantillon. |
| MOB-LAB-04 | LAB | N | D | Passeport universel enrichi | Collection temporelle à travers parcs disparus, relocalisations, lignées, variations de version et comparaisons volontaires. | Méthode de crédit versionnée et incertitudes ; validation contre PASS/HIST. |
| MOB-LAB-05 | LAB | N | L | Découverte immersive AR | Repères historiques ou POI autorisés à l'arrêt, sécurité et accessibilité ; alternative 2D. | Ne fonctionne pas en mouvement si risque ; valeur supérieure à carte démontrée. |
| MOB-LAB-06 | LAB | N | D | Assistant de scénarios déterministe | Comparer journée courte/calme/intense ou familiale avec contraintes et hypothèses, sans LLM requis. | Résultat calculé avec données vérifiables, tests et explication ; aucune promesse de trajet/attente. |
| MOB-LAB-07 | LAB | N | O | Échange de données inter-applications | Interopérabilité avec données personnelles exportées, formats ouverts et partenaires consentants. | Pas de scraping de comptes ou accès non autorisé ; preview et mapping. |
| MOB-LAB-08 | LAB | N | D | Intégrations billeterie/passes | Consulter ou ouvrir ticket via fournisseur autorisé, éventuellement wallet si partenariat. | Pas de copie de QR sensibles, pas de vente ni stockage de paiement sans nouvelle décision. |

## 5. Fonctions signatures — expériences à concevoir en priorité

Les fonctions ci-dessous agrègent des capacités du catalogue : ce ne sont pas des lots supplémentaires ni des promesses d'originalité. Il faut les prototyper et tester leur utilité avant de développer des variantes coûteuses.

### SIG-01 — Park Companion / journée vivante

**Pourquoi installer l'app ?** Sur place, une interface dédiée vaut mieux qu'un site de consultation. Le visiteur choisit un parc, télécharge son pack, lance une session. Carte et journal sont au premier plan. Il marque un tour ou un spectacle réalisé sans attendre Internet, corrige si besoin, puis termine et retrouve sa journée.

- Entrées : sélection explicite du parc, pack qualifié, GPS facultatif, envies et session.
- Sorties : repères, fiche courte, timeline, compteurs, récapitulatif ; puis transition vers PASS.
- P : MOB-MAP, MOB-OFF, MOB-VIS. V1 : rattachement au compte, synchro, carnet.
- KPI : temps jusqu'à première action utile, proportion de sessions avec plusieurs actions et aucune perte, usage répété au cours d'une visite.
- Échec : si la carte n'est pas licenciée ou le pack incomplet, mode fiche/liste et journal ; ne pas prétendre avoir livré le compagnon cartographique complet.

### SIG-02 — Passeport de vie, pas seulement compteur de crédits

Une personne conserve une mémoire chronologique : parcs, visites, multiples tours, notes temporelles, préférences globales distinctes, historique et souvenirs. Même les visites anciennes à date approximative ont une place. Une première, une dernière, une revisite sont des faits du journal, pas une déduction GPS.

- P : carnet local. V1 : PASS partagé avec le Web et import anonyme. V2 : statistiques, contexte HIST, recap exportable. V3/LAB : médias et lignées avancées.
- Valeur : éviter la saisie rétrospective fastidieuse ; donner un motif de revenir entre les visites.
- KPI : journal complété, visite retrouvée sur Web, nouvelle visite enregistrée lors d'un deuxième jour, correction/import sans doublon.
- Risque : course aux tours et erreurs de lignées ; statistiques privées par défaut et méthodologie transparente.

### SIG-03 — Boussole des envies / « Que faire maintenant ? »

Au lieu d'imposer un itinéraire, proposer des options : « à proximité et pas encore fait », « priorité de ta liste », « pause et service proche ». Exemple de mode local : filtre de compatibilité connue, score pondéré par choix utilisateur et distance à vol d'oiseau, ordre stable en cas d'égalité, raisons visibles. Un profil de groupe est optionnel. Le live, le routage et la météo améliorent les facteurs seulement quand ils sont frais et autorisés.

- V2 : MOB-LIVE-07/08, PRE, MAP ; pas de coût LLM nécessaire. Préférer une heuristique déterministe testable. Les poids sont des hypothèses à valider, pas un nouvel algorithme FIT serveur.
- Cas froid : préférences non renseignées => choix manuel ou suggestions génériques expliquées.
- Cas offline : aucune attente live fictive, pas de trajet non calculable ; afficher distance approximative et inconnues.
- Critère : proposer plusieurs alternatives réellement distinctes, pouvoir exclure un critère, ne pas suggérer une incompatibilité connue, expliquer pourquoi un élément n'a pu être évalué.

### SIG-04 — Radar personnel

Relier la carte du monde, les collections et les nouveautés vérifiées. « Que puis-je découvrir autour de ce point ? », « Qu'a annoncé mon parc préféré ? », « Quels parcs de ma liste puis-je ajouter à un voyage ? ».

- V1 : recherche/collections et carte de découverte ; V2 : actualités et suivis, filtre de proximité, préférences explicites. Pas de localisation permanente.
- Données : catalogue, WATCH, articles datés et horaires. Aucun événement temporaire inventé.
- Critère : l'utilisateur comprend la provenance et peut régler ou couper toute suggestion ou alerte.

### SIG-05 — Park Rewind / la mémoire du parc

Retrouver un parc tel qu'il était lors de sa propre visite, naviguer entre millésimes de plans officiels autorisés, identifier les attractions disparues, changements de noms et relocalisations, comparer alors et maintenant. La capacité HIST existe ; la mise en scène personnelle mobile est une proposition.

- V2 : contexte historique des visites, frises et liens vers le Web. LAB : expérience immersive/cartographique et carte souvenir.
- Critère : dates partielles, trous documentaires, distinction entre preuve et souvenir, pas de reconstitution générée ou inventée présentée comme réelle.
- Ne pas modifier automatiquement les IDs et scores du Passeport à la suite d'une lignée ambiguë.

### SIG-06 — Voyage qui devient une visite

La préparation Web et l'exécution mobile se répondent : voyager seul ou en groupe, choisir les parcs, enregistrer les envies, télécharger, consulter le programme sur place, puis confirmer dans PASS ce qui a réellement été fait.

- V1 : lecture des voyages autorisés et programme local. V2 : édition/collaboration, transition TRIP-PASS, préférences et boussole.
- Critère : planifié ≠ réalisé ; confirmation explicite ; pas de duplication ni écrasement du programme des autres.

### SIG-07 — Mon atlas des expériences

Un atlas privé à partir des visites et listes choisies : pays/régions, parcs, familles d'attractions, constructeurs, premières et objectifs. Pas de suivi GPS de chaque trajet. Les cartes souvenir et objectifs sont dérivés de faits déclarés.

- V2 : statistiques, carte de progression, collections. V3/LAB : objectifs non compétitifs et visualisations historiques.
- Critère : états inconnus et conventions de crédit affichés ; corrections répercutées ; partage de sous-ensemble explicite.

## 6. Parcours de bout en bout et critères d'acceptation

| Scénario | Situation et parcours | Réussite / repli |
|---|---|---|
| U01 visite sans compte | Installation → langue → recherche/choix parc → pack → mode avion → visite → +1 → correction → terminer | Aucun écran de connexion imposé ; le journal et le pack survivent au redémarrage |
| U02 refus GPS | Carte → demande au moment du centrage → refus → sélection manuelle → recherche WC | Carte/liste restent utilisables et jamais de fausse position |
| U03 deux tours successifs | Ajouter deux occurrences, interrompre l'app, reprendre, supprimer l'une | Exactement deux événements puis un, sans vote public |
| U04 mise à jour interrompue | Pack actif → téléchargement → perte de réseau/espace ou checksum faux → reprise | Ancien pack lisible et journal inchangé ; échec et état explicites |
| U05 reprise au compte | Journal anonyme → connexion → preview import → conflit potentiel → confirmation → Web | Même visite/tours présents une fois, même après perte de réponse |
| U06 changement de compte | A a journal et mutations locales → déconnexion → B se connecte | Aucun contenu A visible sous B, aucune écriture attribuée à B, purge/brouillon conforme à choix |
| U07 trajet préparé sur Web | Créer voyage dans Web → mobile connecté → mettre en cache programme → parc sans réseau → session → transition | Programme accessible selon droits, aucun élément prévu compté fait sans action ; conflit visible |
| U08 live absent/périmé | Ouvrir carte/live → source indisponible, TTL dépassé | État inconnu ou dernière donnée historique datée, jamais de zéro minute ou fermeture supposée |
| U09 accessibilité incertaine | Filtrer taille/accès → donnée manquante ou contradiction | Afficher incertitude et consigne de vérifier auprès du parc, pas de garantie |
| U10 parc incomplet | Fiche publique → absence pack/carte/live | Fiche en ligne, état de readiness et alternatives ; pas de téléchargement imaginaire |
| U11 historique partiel | Saisir souvenir d'une année ancienne → cible relocalisée ou nom changé | Date partielle préservée, confirmation et preuve, aucun rapprochement silencieux |
| U12 partage privé | Générer aperçu recap → exclure champs → publier → révoquer | Seul snapshot choisi public ; la révocation retire l'accès selon mécanisme existant |
| U13 suppression compte | Demande en ligne avec outbox et packs publics | Conséquences affichées, confirmation, suppression serveur vérifiée, purge privée, packs publics selon choix |
| U14 groupe et rôle | Inviter → accepter → modifier → retirer un membre | Rôle et versions respectés, pas de suivi, cache privé invalidé à reconnexion |
| U15 attraction isolée | Explorer standalone → fiche et accès → éventuellement journal | Pas de parent artificiel ni de promesse PASS tant que contrat cible non validé |
| U16 version ancienne | App ancienne/serveur maintenance/flag suspendu | Lecture locale compatible et journal conservé, mise à jour demandée sans boucle |
| U17 internationalisation | Langue différente du parc, changement de fuseau, 12/24h, prix | Horaires au fuseau du parc, monnaies d'origine, dates non ambiguës |
| U18 accessibilité système | TalkBack, taille de police élevée, contraste, usage une main | Fonctions essentielles réalisables via alternative liste et texte ; aucune action masquée |
| U19 droits retirés | Média/plan retiré côté serveur pendant mode avion | À reconnexion, invalidation/retrait selon règles ; journal personnel non détruit ; ne pas promettre retrait instantané offline |
| U20 batterie faible | Session active, GPS première plan, écran éteint → reprise | GPS suspendu quand inutile, aucun suivi permanent, action rapide toujours possible |

## 7. Modèle fonctionnel et règles de cohérence

### 7.1 Objets et autorités (pas de schéma de persistance imposé)

| Objet | Autorité / visibilité | Règles |
|---|---|---|
| Parc, attraction isolée, élément, zone, référence | Backend catalogue, public uniquement si visible | ID + type stables, état historique distinct ; pas de parent inventé |
| Readiness mobile / manifeste pack | Backend qualifié et signé/vérifié selon ADR, public | Révision, langues, ressources, droits, dates, niveaux de couverture |
| Donnée live | Source autorisée / backend | Source, observation, TTL, confiance, état inconnu/expiré |
| Session locale | Appareil, propriétaire anonyme ou membre | ID stable, parc, fuseau/date locale, états brouillon/active/terminée, reprise explicite |
| Visite et occurrence PASS | Backend après validation ; copie locale privée | Plusieurs occurrences par cible, version, idempotence, date exacte/partielle ; modèle de standalone à valider |
| Notes temporelles / vote global | PASS/RANK serveur, privé vs agrégé | Les deux premières n'influencent jamais le score global ; note globale choisie explicitement |
| Favori / à visiter / suivi | WATCH, privé | Trois intentions distinctes ; merge par type à définir |
| Voyage, jour, préférence, invitation | TRIP/FIT, selon rôle | Planned ≠ done ; transition explicite, versions et autorisation |
| Mutation en attente | Appareil, privée et liée au propriétaire | ID local, clé idempotente, version, dépendances, retry et résolution |
| Souvenir / repère / budget | Local privé par défaut | Sync/export distincts, consentement ; pas de données de tiers imposées |
| Partage | SHARE backend, snapshot choisi | Preview, publication explicite, révocation, accès selon politique |
| Appareil/session/permission | OS et backend identité | Révocation, rétention, pas de secret dans logs, pas de privilège admin dans app |

### 7.2 Matrice de modes

| Fonction | Sans compte / connecté | Sans compte / offline avec pack | Membre / offline après cache autorisé | Membre / connecté |
|---|---|---|---|---|
| Catalogue et recherche | Oui | Partiel, pack | Partiel, cache/pack | Oui |
| Carte et position premier plan | Oui si data/permission | Oui si pack qualifié | Oui | Oui |
| Plan officiel | Oui si droits | Oui si inclus | Oui si inclus | Oui si droits |
| Session et journal | Local | Local | Local + outbox | Local + sync |
| Passeport historique | Local | Local | Cache privé daté | Serveur |
| Favoris/envies | Local ou non sync selon périmètre | Local | File de mutations supportées | Serveur |
| Programme voyage | Non sauf brouillon local | Local si brouillon | Cache selon rôle, daté | TRIP selon droits |
| Park Fit complet | Anonyme si contrat/flag | Non, seulement filtre local de données connues | Non sans résultat cache autorisé | Oui si flag |
| Live | Si source/flag | Non, dernière valeur datée si droit | Idem | Si source/flag |
| Partage public | Lien fiche | Copier URL si connue ; pas de création snapshot | Brouillon privé seulement | Publication explicite |
| Compte / export serveur / suppression | En ligne | Non | Demande à reconnecter, jamais état « effectué » | Oui si autorisé |

Sans pack ni réseau : présenter données réellement disponibles, permettre la reprise du journal avec contexte minimal déjà connu, ne pas créer de faux catalogue ni bloquer une action de secours de l'interface.

### 7.3 États à rendre visibles

- Pack : absent, disponible, téléchargement, pause, vérification, installation, prêt, mise à jour disponible, périmé, retiré, incompatible, échec et révision de repli.
- Session : brouillon, en cours, pause, terminée, réouverte, archivée si aligné PASS, supprimée.
- Sync : local uniquement, en attente, en cours, confirmé, conflit, rejet définitif, suspendu par identité/version.
- Source : connue, inconnue, non applicable, historique, fraîche, expirée, suspendue, retirée.
- Permission : non demandée, accordée précise/approximative, refusée, révoquée, non disponible ; demande contextuelle uniquement.
- Publication : privé, aperçu, publié, révoqué, lien expiré, modération/rejet si applicable.
- Readiness : en ligne uniquement, offline qualifié, carte qualifiée, live partiel/actif, routage qualifié, suspendu ; états indépendants.

Chaque état doit posséder un texte compréhensible, une action possible et un repli. Aucun "succès" avant confirmation locale ou serveur appropriée.

## 8. Informations, licences et readiness

| Niveau de capacité | Condition d'ouverture | Repli |
|---|---|---|
| Catalogue public | Visible, ID stable, localisation et contenu publiable | Non visible : pas de fiche publique |
| Pack essentiel | Données minimales exactes, langue choisie, taille/manifestes et droits redistribution | Fiche online ou cache limité, pas de badge offline |
| Carte | Coordonnées et entrées suffisamment précises, fonds et couches autorisés offline, attribution et budget | Liste, plan officiel si licencié, direction approximative |
| Horaires/tarifs | Date, fuseau, source et période de validité | Inconnu ou daté, lien officiel |
| Restriction/accessibilité | Source officielle/fiable et sens exact du champ | Inconnu, inviter à vérifier auprès du parc |
| Plan officiel | Millésime, source, droits lecture/download distincts | Lien officiel, pas de fichier redistribué |
| Live | Mapping vérifié, droits, fraîcheur, contrôle et kill switch | Inconnu/valeur historique datée |
| Routage | Graphe, entrées, obstacles, contraintes et validation terrain | Distance à vol d'oiseau clairement étiquetée |
| Journal PASS | Cible/type acceptés, date et ownership validés | Brouillon local, résolution utilisateur |
| Partage/contributions | Consentement, droits, modération, suppression et support | Privé ou désactivé |

Cibles de qualification proposées : un parc pilote aux données riches, un parc contrasté (taille/qualité/réseau) et un standalone représentatif si le périmètre le permet. Aucun nom de parc n'est fixé avant audit. Le pilote doit publier un tableau de couverture réelle (catégories, coordonnées, entrées, zones, millésimes, huit langues, droits, taille), pas un simple score agrégé.

## 9. Périmètre de la première version et non-objectifs

### 9.1 Pilote P (ECO-A/B/C)

Application Android interne/fermée avec choix parc, lecture locale, pack essentiel, carte et liste, plan si droit, GPS au premier plan facultatif, session, tours, journal et recap anonyme. Compatibilité iOS commune testée par compilation, pas de distribution Apple. Le pilote n'est pas soumis comme produit complet tant que la valeur et la fiabilité ne sont pas démontrées.

### 9.2 Proposition V1 publique Android

- Catalogue public natif (parcs et standalone en consultation), recherche et radar, fiches utiles, horaires/tarifs, classements de base et liens Web.
- Parc(s) qualifié(s) : pack offline, carte, position facultative, recherche d'éléments et mode visite, journal, récapitulatif.
- Passeport local et compte optionnel, import anonyme explicite, carnet synchronisé, notes et statistiques essentielles, favoris/à visiter et programme TRIP en lecture si droit.
- Support, confidentialité, huit langues, accessibilité, gestion stockage, deep links, export et suppression compte ; tests réels et distribution fermée puis progressive.

La V1 publique proposée est ambitieuse mais bornée. Si l'identité/synchronisation ou les droits cartes bloquent, ne pas déclarer la V1 prête : choisir explicitement de retarder la publication ou d'arbitrer une V1 locale avec promesse clairement limitée. Ne pas bloquer l'usage offline par une inscription obligatoire. Les capacités online déjà disponibles peuvent être introduites par lots, sans promettre toutes les fiches éditoriales et tous les écrans du Web.

### 9.3 Après V1

V2 : usage fréquent, Park Fit et voyages interactifs, boussole des envies, live autorisé, push choisi, statistiques et partage, carte/routage documentés, préparation et souvenirs locaux, iOS après gate. V3 : communauté modérée, contributions, groupes consentants, stockage média et personnalisation. LAB : AR, indoor, montres, widgets avancés, QR/NFC, partenariats, interop et modèles économiques après preuve de valeur.

### 9.4 Hors périmètre de base et interdictions

- Clone Angular/WebView, administration complète dans l'app, nouveau serveur métier, duplication des règles de notation/visite.
- Réservation/paiement intégré, réutilisation de tickets sensibles, promesse de temps d'attente ou de sécurité sans source, routage improvisé, téléchargement de tuiles non autorisé.
- Surveillance permanente des utilisateurs, localisation publique, tracking de mineurs, collecte d'identité ou santé inutile, publicité imposée, réseau social non modéré, compétition de vitesse/nombre de tours.
- IA générative payante obligatoire, abonnements tiers imposés, services nécessitant une exploitation non financée ; une règle déterministe suffit pour la première boussole.
- Couverture universelle des packs, live, itinéraires ou droits de plans dès la V1. La couverture se gagne lieu par lieu, indépendamment du catalogue mondial.
- Publication simultanée Android/iOS, pas d'extension Apple sans compilation, validation iPhone et règles stores.

## 10. Mesure du succès et gates

Les seuils sont des propositions à arrêter au spike avec la population et les appareils de référence. Un téléchargement ou une création de compte ne suffit pas à démontrer l'utilité.

| Indicateur | Définition / objectif initial proposé | Garde-fou |
|---|---|---|
| Pack fiable | Succès de tous les scénarios critiques d'installation/reprise/corruption ; mesurer taux de succès réel | Aucun pack corrompu actif |
| Disponibilité offline | 100 % des scénarios P essentiels après pack, en mode avion | Sans faux appel réseau bloquant |
| Temps première action utile | Délai démarrage → ouvrir carte ou enregistrer tour, P50/P95 | Mesure release et appareil milieu de gamme |
| Démarrage / fluidité / local | Cibles ADR 1,5 s, 60 FPS en usage normal, ouverture locale 200 ms | Confirmer définition TTID/TTFD, percentiles et matériel |
| Données et stockage | Taille AAB téléchargée cible 50 Mo hors packs, taille pack par langue/niveau | Afficher taille réelle, budget CPU/VPS et bande passante |
| Autonomie | Mesure journée type carte/journal, comparée au repos de référence | Aucun GPS permanent, arrêt vérifié, limite chiffrée à arbitrer |
| Intégrité du journal | Zéro perte ou doublon sur scénarios critiques, y compris réponse perdue et changement compte | Test idempotence, versions, crash et isolation |
| Usage réel | Visites avec plusieurs actions, retour pendant même journée et deuxième visite | Pas de suivi GPS/identité publicitaire, opt-in analytics |
| Compréhension | Test utilisateur : reconnaître offline, frais/périmé, vote vs tour, programme vs réalisé | Accessibilité, langues et erreurs comprises |
| Exploitation | Crash/ANR, latence et CPU, incidents et capacité support | Rollout arrêté si régression bloquante |
| Valeur signature | Utilité rapportée et action réelle vs site web ; mesurer raisons d'usage/abandon | Réévaluer si usage reste simple catalogue |

Gate P : un parc, droits, appareil réel, scénarios U01–U04/U09/U18/U20 et budget acceptés. Gate V1 : preuve terrain, intégrité sync/cross-user, second parc contrasté et conformité, scénarios U05–U16 applicables, recette en huit langues, support/rollback/kill switch ; aucune publication si blocker. Gate V2+ : utilité mesurée, droits, permissions et charge compatibles pour chaque lot ; gate iOS indépendante.

## 11. Navigation indicative et objets d'interface à spécifier ensuite

Ne pas figer la barre d'onglets avant la conception UX. Proposition initiale à tester : Accueil contextuel, Explorer, Visite (session active accessible partout), Passeport, espace personnel. Les actions 'carte', '+1', 'terminer' et statut réseau doivent être accessibles depuis le contexte adéquat, pas dupliquées partout.

- Accueil : reprise et prochaine visite, recherche, packs, suggestions.
- Explorer : recherche, filtres, carte mondiale, détails et liens.
- Parc : fiche courte, données pratiques, téléchargement, liste des éléments et choix commencer.
- Visite : carte/liste, journal, compteur, envies, état local ; quick actions.
- Passeport : liste, détail, stats, avis, partage et export.
- Moi : profil, collections, voyages, notifications, stockage, confidentialité, aide.
- États transverses : permission refusée, chargement, erreur, vide, offline, donnée périmée, conflit, compte expiré, version incompatible.
- Conception ultérieure : wireframes petits écrans et tablettes, orientation, thème V6 adapté, lecteur d'écran, labels longs, retours OS, tests une main et extérieur. Un mockup ne valide pas une capacité.

## 12. Correspondance avec les phases ECO et programme Product Growth

| Phase ECO existante | Périmètre MOB associé | Remarque |
|---|---|---|
| A00–A07 | APP, OFF, MAP, ID, OPS et charte | Cadrage, données/droits, ADR et spike ; pas encore exécuté |
| B01–B06 | OFF, SYNC, APP, OPS, MAP | Packs/contrats et fondations ; ne pas reconstruire les agrégats serveur |
| C01–C06 | EXP, OFF, MAP, VIS, PASS local, APP, OPS | Pilote terrain anonyme, sans live, push ou sync |
| D01–D06 | ID, SYNC, PASS, PRE, WATCH, SHARE, OPS | Compte optionnel, favoris, visites et cycle de vie |
| E01–E08 | LIVE, DATA, NOT, MAP, FAM | Provenance, statuts, boussole, Mode Terrain, push, GPS, météo, graphe |
| F01–F08 | DATA, FAM, SHARE, PASS, WATCH, EXP, OPS | Contributions, groupes, accessibilité, gamification saine, souvenirs, personnalisation, actualités et éventuel modèle économique |
| G01–G08 | NOT, MAP, DATA, LAB | Widgets, activité système, wearables, AR, indoor, QR/NFC, partenaires et média |

Réutilisation : FOUNDATION (IDs, versions, idempotence), RANK (votes, preuve, méthodologie), PASS (visites et tours), SHARE (snapshots et consentement), FIT (compatibilité explicable), WATCH (collections et notifications), TRIP (voyages et transitions), HIST (temporalité et lignées), LIVE (sources et TTL), QUAL (flags, confidentialité, observabilité). Les horizons MOB ne remplacent pas les gates ECO : tout changement de phase ou d'ordre doit être tracé dans la future roadmap détaillée.

## 13. Arbitrages encore ouverts (avant conception détaillée)

| Décision | Proposition actuelle | Ce qui manque |
|---|---|---|
| V1 publique vs pilote | P anonyme, V1 avec compte optionnel et sync | Validation propriétaire ; droit de réduire V1 explicitement si blocage |
| Place des standalone | Catalogue V1, journal seulement si contrat cible compatible | Audit PASS des types de cibles |
| Parc(s) pilote(s) | Un parc qualifié, puis parc contrasté | Données, droits, coût, accès terrain |
| Carte et licence | MapLibre candidat, pack borné, plan séparé | ADR fournisseur, droits et coût ; tests |
| Identité | Flux natif et compte Web existant, import explicite | ADR, sessions, refresh, Apple/Google, réauth et suppression |
| Format pack/sync | Local-first, version et idempotence, pas de nouveau domaine serveur | Contrats OpenAPI, conflits par agrégat, durée de clés et cache privé |
| Données et fonctions live | V2, uniquement fraîches et autorisées | Flags, couverture, contrats et coûts réels |
| Fiches et contenus éditoriaux | Natif pour l'essentiel, Web pour le détail lourd | Design UX et règles de navigation |
| Données personnelles | Local privé, consentement, pas de suivi permanent | Politique exacte d'export/purge/retention et scénarios changement compte |
| Budget et distribution | Aucun service tiers payant obligatoire ; frais stores à arbitrer | Coûts réels, testeurs, matériel, support et règles à soumission |
| Positionnement signatures | Companion, Passeport, radar, boussole et Rewind | Interviews, tests terrain, comparaison de valeur avec alternatives |
| Planning et versions | Horizons P/V1/V2/V3/LAB uniquement | Décomposition détaillée après validation du périmètre et UX |

## 14. Definition of Ready et suite

Une capacité MOB est prête à être mise en roadmap exécutable quand elle possède : un utilisateur et un problème ; scénario et état d'erreur ; données, droits et provenance ; autorité et contrat exact ; comportements offline/permissions/identité ; sécurité et accessibilité ; critères mesurables, coût et stratégie de test ; dépendances et gate de déploiement. Une capacité dont les données sont absentes reste désactivée, pas remplacée par une simulation publique.

Après validation produit : concevoir les parcours, architecture d'information et wireframes ; fermer les ADR et faire l'audit détaillé des contrats/données ; écrire une roadmap par versions, lots et PR indépendantes avec dépendances, migrations, tests, budgets, rollback et gates ; valider le spike avant socle durable. Pas d'implémentation fonctionnelle ni de publication autorisée par la seule fusion de ce document.
