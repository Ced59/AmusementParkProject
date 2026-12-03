# Amusement Parks Fun Mobile — Conception UX/UI de référence

> 3 décembre 2026 — conception de référence acceptée par le propriétaire le 3 décembre 2026 et intégrée par la PR #1412 (commit `6a5700d`). Les choix de détail restent à éprouver sur appareils réels. Android d'abord, iOS-ready. Le présent document n'est ni une application, ni une validation des SDK, ni une recette sur téléphone physique.
>
> Source fonctionnelle : [périmètre MOB](../product/mobile-functional-scope-2026-12-03.md) (193 exigences, base master `ed67700`), [ADR KMP/CMP](../architecture/mobile-framework-decision-2026-12-03.md), [audit Web/API](../architecture/mobile-existing-capabilities-audit-2026-12-03.md), [roadmap ECO](mobile-ecosystem-roadmap.md).
>
> Source visuelle : [V6 — design tokens](../design-v6/V6-DESIGN-TOKENS.md), [référence visuelle V6](../design-v6/reference/REFERENCE-V6-RECONSTITUEE.html), [wordmark](../design/amusement-parks-fun-wordmark.md).
>
> [Prototype HTML autonome de parcours](../design/mobile/mobile-ux-prototype.html) : démonstrateur sur données fictives, à télécharger et ouvrir localement dans un navigateur. Aucun appel réseau, aucune donnée réelle, aucune authentification effective.

## 1. Intention produit et décisions UX

Le mobile doit être une extension de l'expérience des parcs, pas une reproduction du catalogue Web. Sa promesse prioritaire est de rendre une action terrain utile en quelques gestes, avec ou sans réseau. Il est également utilisable avant, après et entre les visites. Une session locale et un compte serveur sont deux notions distinctes.

| Décision proposée | Pourquoi | Garde-fou |
|---|---|---|
| Cinq destinations stables : Accueil, Explorer, Visite, Passeport, Moi | Apprendre une seule navigation ; distinguer exploration et journée réelle | Visite reste accessible sans session ni compte ; pas de tab remplacé selon contexte |
| Visite devient un espace de travail | Carte, journal et programme sont les actions du terrain | Pas d'écran d'accueil éditorial imposé ; le retour système ne termine pas une visite |
| Une action principale par contexte | Réduire les gestes et erreurs | Un tour ne peut être enregistré que pour une cible identifiée et éligible ; aucune note publique implicite |
| Hors-ligne visible mais non intrusif | Informer sans bloquer | Séparer réseau, âge du pack, disponibilité d'une donnée et état de synchronisation |
| Anonyme en premier | Découvrir immédiatement, préserver l'intérêt hors réseau | Connexion optionnelle dans V1 ; aucun import silencieux |
| Identité V6 conservée | Cohérence de marque et reconnaissance | Adapter ergonomie et typographie natives, sans nouveau thème web ni WebView |
| Carte + alternative liste | Terrain, permissions, handicap, données incomplètes | Aucune instruction de traversée ni géolocalisation inventée |
| Parcours guidés et limites visibles | Données et droits variables selon parc | Pas de tab live ou itinéraire vide présenté comme fonction disponible ; expliquer le repli |

Le document fixe une proposition d'architecture de l'information, pas une maquette graphique finale. Les libellés, tailles et paliers sont des hypothèses mesurables. Aucune hypothèse de couverture, performance, concurrence, licence ou publication n'est transformée en fait.

## 2. Architecture de l'information

### 2.1 Navigation principale

| Destination | Sans session | Session en cours | Sous-destinations principales |
|---|---|---|---|
| Accueil | Découvrir, préparer, reprendre un brouillon | Reprendre la visite avant tout autre contenu | Suggestions, packs, raccourcis voyage et collections |
| Explorer | Catalogue, recherche, Radar | Reste accessible sans perdre la session | Résultats, carte monde, fiche parc/standalone/élément, infos, histoire, classement |
| Visite | Choisir le parc, démarrer/reprendre, accéder aux packs | Espace terrain : Carte, Journal, À faire (V1) | Fiche rapide, plan officiel, filtres, repères, fin/recap |
| Passeport | Historique local/compte, statistiques | Accès au carnet sans fermer la session | Détail, visites passées, notes, atlas, souvenirs/partages |
| Moi | Mode anonyme ou profil, outils personnels | Idem, plus état sync et stockage | Voyages, collections, packs, réglages, notifications, aide, compte |

L'Accueil ne duplique pas le catalogue. Le bouton central Visite est une vraie destination, non une action déclenchant automatiquement une visite. En mode pilote, seuls les écrans P opérationnels sont exposés ; les destinations peuvent rester présentes si elles ont un contenu local réel (Moi = packs/aide, Passeport = carnet local). Les fonctions ultérieures ne sont pas des boutons inertes ni des écrans « bientôt » répétés.

- Une pile de navigation par destination, restauration du contexte et du scroll dans la limite de la session/identité. Les détails affichent un titre et retour explicite. Le retour depuis une racine suit la convention de plateforme ; il ne détruit ni session ni draft.
- Depuis une fiche parc : commencer/reprendre mène à Visite ; la carte de terrain hors session permet de consulter sans créer de visite. L'app ne change pas de parc actif par simple navigation ailleurs.
- Une barre de reprise **dans le flux ou réservée dans les insets**, compacte, sur les autres destinations si visite active ; pas de superposition sur clavier/CTA/safe area, pas de deuxième barre flottante permanente.
- Visite : Carte/Journal puis À faire V1. La carte et la liste sont deux représentations des mêmes données. Le bouton de saisie contextuelle ouvre une sélection si aucune cible n'est choisie ; sur une cible valide il écrit localement exactement une occurrence par action intentionnelle.
- Les modales et sheets ont un retour explicite, une fermeture système, un état de saisie, un focus restauré. Les actions destructives demandent une confirmation quand irréversibles ; l'ajout d'un tour privilégie une annulation courte et une correction durable dans le journal.
- Les liens profonds reconstituent la pile minimale, valident cible/visibilité/ownership/expiration, n'exposent jamais une route admin et proposent le Web de repli. Aucun token d'invitation journalisé.

### 2.2 Carte de navigation logique

```mermaid
flowchart TD
  Launch[Première ouverture] --> Home[Accueil]
  Home <--> Explore[Explorer]
  Home <--> Visit[Visite]
  Home <--> Passport[Passeport]
  Home <--> Me[Moi]
  Explore --> Park[Fiche parc ou standalone]
  Park --> Pack[Choisir un pack]
  Pack --> Ready[Pack prêt]
  Park --> Choose[Choisir / commencer visite]
  Ready --> Choose
  Visit --> Choose
  Choose --> Active[Session en cours]
  Active --> Map[Carte / liste]
  Active --> Journal[Journal]
  Active --> Todo[À faire V1]
  Map --> Item[Fiche rapide]
  Item --> Journal
  Active --> End[Terminer explicitement]
  End --> Recap[Récapitulatif]
  Recap --> Passport
  Passport --> Import[Rattacher au compte si choisi]
  Me --> Import
  Me --> Trips[Voyages]
  Trips --> Todo
  Me --> Storage[Packs / stockage]
  Me --> Sync[Synchronisation]
  Sync --> Conflict[Résoudre conflit]
```

Légende : le retour entre destinations passe par le shell, pas par des routes dupliquées. Les flèches ne signifient pas que tous les liens existent au pilote.

### 2.3 Adaptation appareils

- Compact : largeur utilisable dès 320 dp, marges 16 dp (12 dp en très compact), grille 4 dp, une colonne, CTA dans le flux ou zone réservée.
- Téléphone large / paysage : mêmes destinations ; map et liste en deux panneaux si largeur utile et hauteur suffisante. À faible hauteur, sheet plein écran ou liste ; aucun écran forcé en portrait.
- Tablette (proposition à vérifier avec classes de taille natives) : navigation rail stable, détail à côté de la liste à partir d'une largeur permettant deux colonnes lisibles ; l'orientation ne perd pas le parc, la sélection ou le journal.
- Grandes polices et labels DE/NL/PL/PT : autoriser deux lignes, réorganisation et navigation adaptée (rail/menu accessible) si cinq labels ne tiennent pas sans rognage. Garder mêmes destinations et ordre sémantique. Pas d'ellipses pour les actions critiques.
- Prendre en compte status bar, navigation gestuelle/3 boutons, découpe, clavier et IME. Toute barre fixe réserve sa hauteur réelle. Utiliser unités dp/sp (et équivalents iOS), pas les breakpoints CSS comme contraintes Kotlin.
- iOS : même architecture métier et mêmes destinations, conventions système (back gesture, safe area, permissions, sélecteur, partage, liens) ; ajuster composants si nécessaire, sans forcer une réplique Android. Tests iPhone physiques avant diffusion.

## 3. Design system mobile V6

### 3.1 Couleurs héritées — tokens sémantiques, pas palette inventée

| Token mobile | Clair | Sombre | Usage |
|---|---|---|---|
| paper | #f7f6f0 | #151a17 | Fond |
| ink | #19201d | #f5f5ec | Texte principal |
| inkMuted | #57605a | #bbc5bc | Texte secondaire |
| surface | #eeefe8 | #252c26 | Panneau / carte |
| field | #ffffff | #1c241e | Champ |
| borderStrong | #aeb7ae | #67716a | Filet décoratif/principal ; contrôler séparateurs essentiels |
| borderSubtle | #d8ddd5 | #38433b | Filet secondaire non porteur de sens seul |
| accentOrange | #e54b28 | #ff7551 | Action primaire / signal de marque |
| accentLime | #d5ed60 | #d1ec70 | Succès / repère |
| accentSky | #0c8ca3 | #49c9df | Carte / information |
| accentRose | #bd315d | #ff8fae | Danger / variation |
| accentGold | #9a6500 | #f5c451 | Attention |
| accentPurple | #7250a8 | #c4a7ff | Variation éditoriale |
| mapSurface | #e0e8de | #243c34 | Fond cartographique |
| logoSurface | #f7f6f0 | #f7f6f0 | Fond neutre d'un logo d'entité |

Les aplats décoratifs ne sont pas automatiquement des encres. V6 documente notamment `#9a2c15` (orange actif), `#075f6e` (cyan sémantique), `#495a00` (lime sémantique), `#794500` (or sémantique), `#9c1643` (rose sémantique) en clair. Préférer ces encres ou ink sur fond clair ; en sombre utiliser les encres claires validées, sans supposer que toutes les combinaisons sont AA. Sur aplats orange/teal/lime clair, V6 indique `#101512` ; chaque combinaison réelle sera testée (un contraste insuffisant exige une variante d'aplat/encre, pas une dérogation). Ne pas utiliser du blanc sur orange par réflexe. Les filets essentiels nécessitent 3:1 ; un filet V6 décoratif faible n'est pas seul le contour d'un contrôle.

### 3.2 Géométrie, type et hiérarchie

- Surface plane, quasi carrée : rayon de panneau 2 dp proposé, filet 1 dp, ombre légère seulement si superposition ; capsules pour chips/statuts utiles, cercle pour avatar/GPS. Pas de glassmorphism, dégradé décoratif ni halo. Les coins des composants système peuvent rester natifs.
- Espacements proposés : 4/8/12/16/24/32 dp, sections 24, marge 16, densité terrain plus compacte mais cibles tactiles au moins 48 x 48 dp Android, 44 pt minimum iOS à revalider. Barre inférieure 64–80 dp de contenu selon texte + inset ; pas de hauteur fixe qui coupe les traductions.
- Type native sans police externe chargée : système Android et iOS, titres droits et lisibles comme V6 (display Arial/Helvetica côté Web, texte système). Échelle proposée 12 sp (métadonnées non essentielles), 14 (secondaire), 16 (courant/action), 20 (section), 24–28 (titre), 32 (nombre). Interligne confortable ; les tailles suivent l'échelle OS, pas de plafond arbitraire pour les textes essentiels.
- Kicker court uppercase éventuel, titre éditorial, nombre et source/date en hiérarchie ; pas de texte essentiel sur photo ou carte complexe. Les visuels autorisés et sourcés ne sont pas préchargés sans besoin. Placeholders neutres sans image fictive de parc.
- Marque : respecter le wordmark AMUSEMENT-PARKS.fun protégé par V6 ; utiliser un actif officiel validé ou texte neutre durant le prototype. Ne pas redessiner le logo ni livrer une icône store non validée. Le pictogramme natif/app icon reste un chantier d'identité distinct.
- Thème système par défaut proposé, choix clair/sombre explicite, pas de changement automatique en pleine action. Tests extérieur, luminosité faible, mode économie, contraste. Les cartes et marqueurs restent lisibles sur chaque fond.

### 3.3 Bibliothèque de composants à concevoir en Compose

| Composant logique | Variantes / comportement | Accessibilité / erreurs |
|---|---|---|
| AppScaffold, DestinationBar, SessionResumeStrip | Racine/détail, 5 destinations, safe area et reprise | Sélection annoncée, focus, aucune barre masquant le contenu |
| ContextHeader, SectionHeading, StatNumber | Titre, source, chiffres, texte long | Hiérarchie sémantique, unités et dénominateurs |
| PrimaryAction, SecondaryAction, IconAction | Normal/pressed/focus/loading/disabled ; zone tactile | Libellé annoncé, raison du disabled, progression non bloquante |
| FilterChip, SegmentedControl, FilterSheet | Sélection simple/multiple, reset, nombre de filtres | État sélectionné annoncé et pas couleur seule |
| CatalogCard, EntityRow, MediaFrame | Parc, standalone, élément, type et readiness | Texte hors photo, attribution, placeholder |
| NetworkStatus, FreshnessLabel, ReadinessIndicator, SyncState | Réseau vs pack vs source vs mutation distincts | Texte + icône, dernière date/heure, action de repli |
| PackCard, PackProgress, StorageMeter | Niveau, langue, taille, progression et reprise | Progression réelle, espace et erreur lisibles |
| MapSurface, Marker, MapLegend, MapListToggle | Carte géo/plan séparés, cluster, position/précision, catégorie | Alternative liste, marqueur nommé, pas de focus prisonnier |
| ItemQuickSheet, RideAddAction, UndoMessage | Cible claire, une occurrence, annulation liée à ID | Annonce après commit local, erreur sans faux succès |
| JournalRow, Timeline, Counter, RecapSummary | Tour/expérience/notes ; état local/sync | Type et heure prononcés, correction accessible |
| EmptyState, LoadingState, ErrorPanel | Squelette court, vide, offline, retry | Pas de spinner infini, action possible, reduced motion |
| PermissionExplanation, ConfirmDialog, ConflictCompare | Demande contextuelle, choix, annulation | Focus modal et retour, destructive séparée, aucune permission groupée |
| RatingEditor, EvidenceLabel, PrivacyPreview | Note temporelle vs globale, preuves, preview partage | Valeurs lisibles, consentement et portée explicites |
| FormField, DateField, SearchField | Erreur inline, labels persistants, IME et dates partielles | Pas de label seulement placeholder, focus erreur et conservation saisie |

Les composants purement visuels ne parlent ni HTTP ni SQL, pas de calcul métier serveur dans la présentation. Le modèle d'état UI vient d'un ViewModel/flux selon ADR. Compose Material3 est une base de comportement possible, habillée V6 sans reproduire exactement les surfaces rondes Material par défaut. Aucune bibliothèque secondaire n'est verrouillée ici.

## 4. Catalogue des surfaces UX et traçabilité

Les identifiants `UX-...` désignent une surface logique, une vue, un composant transversal ou une gate ; ce ne sont pas nécessairement des routes ni des PR. Une surface multi-horizon s'enrichit sans exposer de contrôle inactif. Les écrans P/V1 sont décrits suffisamment pour le wireframe ; V2/V3/LAB restent à prototyper et valider avant leur développement. Une surface peut couvrir plusieurs exigences, et la matrice en §10 désigne une surface principale par exigence sans supprimer ses usages secondaires.

| ID | Horizon | Parent / contexte | Surface | Contenu | Actions | États et replis |
|---|---|---|---|---|---|---|
| UX-APP-01 | P | Entrée | Première ouverture | Choisir une langue ou conserver celle du système ; présentation courte ; accès anonyme et information sur le stockage local. | Continuer sans compte ; langue ; confidentialité. | Pas de réseau, langue non supportée, reprise d'onboarding, texte agrandi. |
| UX-APP-02 | P | Accueil | Accueil contextuel | Marque, recherche, prochaine visite/dernier parc, packs accessibles, entrée directe vers session active. V1 : raccourcis collection/voyage. | Reprendre la visite si active ; sinon explorer / préparer. | Nouveau visiteur, session active, pack prêt, cache vide, hors connexion. |
| UX-APP-03 | V2 | Accueil | Accueil personnalisé | Suggestions et modules configurables, parcs non enregistrés, nouveauté suivie et raison de sélection. | Configurer / réinitialiser ; masquer une suggestion. | Aucune préférence, aucun suivi, recommandation non disponible, données datées. |
| UX-NAV-01 | P | Global | Shell et navigation | Cinq destinations stables, retour système, barre de session contextuelle hors Visite, insets, titre local et actions contextuelles. | Ouvrir destination ; revenir ; reprendre visite. | Clavier, faible hauteur, paysage, grandes polices, session active, lien profond. |
| UX-EXP-01 | P | Explorer | Catalogue et choix manuel | Champ recherche, liste paginée, type de cible et statut, choix manuel, dernier parc. P borné au pilote. | Rechercher, ouvrir parc, choisir sans GPS. | Recherche vide, pas de résultat, réseau lent, cache disponible. |
| UX-EXP-02 | V1 | Explorer | Recherche et filtres | Recherche globale par type, résultats, panneaux de filtres disponibles ; nombre de filtres appliqués. | Appliquer / réinitialiser, sélectionner résultat. | Facettes inconnues, filtre incompatible, absence de résultat, liste partielle offline. |
| UX-EXP-03 | V1 | Explorer | Radar / carte monde | Carte avec groupes de marqueurs, liste accessible, région/rayon/point manuel, bouton position facultative. | Choisir un point, chercher ici, ouvrir fiche. | Refus GPS, faible précision, zone sans données, carte indisponible. |
| UX-EXP-04 | P | Explorer | Fiche parc | Nom, lieu, statut connu, inventaire et readiness du pack ; V1 : logo/photo autorisés, horaires/tarifs, liens, catégories et collections. | Télécharger le pack ; commencer ou reprendre la visite ; ouvrir éléments. | Parc online seulement, fermé définitivement, pack expiré, disponibilité partielle. |
| UX-EXP-05 | V1 | Explorer | Fiche attraction isolée | Type distinct, informations visiteur, localisation et histoire disponible, lien officiel. | Ouvrir carte externe, consulter infos, journal seulement si contrat cible validé. | Aucun parent fictif, inconnu, non visitable, PASS non supporté. |
| UX-EXP-06 | P | Explorer / Visite | Fiche élément terrain | Nom, catégorie, zone, informations sourcées, restrictions connues ; V1 : image autorisée, caractéristiques et avis distincts. | En visite : ajouter un tour si cible valide ou marquer une expérience selon type ; hors visite : envie, carte. | Cible historique/non éligible, coordonnées manquantes, restriction inconnue, détail offline. |
| UX-EXP-07 | V1 | Fiche parc | Informations pratiques | Calendrier horaire au fuseau local, tarif/devise/validité, liens officiels et accès. | Changer date ; ouvrir site officiel externe. | Horaire inconnu ≠ fermé ; tarif non disponible ; données datées. |
| UX-EXP-08 | V1 | Explorer / Passeport | Classements | Périmètre et période si contrat, rang ou preuve insuffisante, score serveur, notes personnelles distinctes. | Filtrer ; consulter méthodologie ; ouvrir fiche. | Données partielles, pas de rang, membre non connecté. |
| UX-EXP-09 | V2 | Fiche | Galerie média | Images autorisées, attribution et tailles ; lecteur/lien vidéo selon droits. | Agrandir, ouvrir source, partager URL. | Média retiré, indisponible offline, consommation réseau. |
| UX-EXP-10 | V2 | Accueil / Explorer | Actualités et nouveautés | Articles/annonces factuels, date/source/statut, parcs suivis, catégories et régions. | Ouvrir article ou Web, suivre parc. | Annonce prévue vs réalisée, pas de source/live inventé. |
| UX-EXP-11 | V2+LAB | Fiche / Passeport | Histoire et Park Rewind | Frise, état à une date, lignée, comparaison, plans autorisés ; LAB : mode historique immersif distinct. | Choisir période, comparer, relier souvenir, ouvrir Web. | Date partielle, lignée ambiguë, plan absent ou non géoréférencé. |
| UX-OFF-01 | P | Moi / Fiche | Packs disponibles | Liste par lieu, readiness indépendante, langue, niveau, taille et date ; distinguer packs installés. | Ouvrir options / gérer packs. | Catalogue réseau indisponible, pack non qualifié. |
| UX-OFF-02 | P | Pack | Configurer téléchargement | Niveaux autorisés, langue(s), poids, place nécessaire, Wi-Fi et médias, droits/attribution. | Télécharger ; annuler avant transfert. | Place insuffisante, cellulaire, manque de licence/compatibilité. |
| UX-OFF-03 | P | Pack | Téléchargement et mise à jour | Progression réelle, état réseau, pause/reprise, vérification, installation ; V1 : mise à jour. | Pause, reprise, annulation, réessayer. | Erreur checksum, stockage, droits, interruption et rollback ; ancien pack intact. |
| UX-OFF-04 | P | Moi | Stockage et packs installés | Taille par pack, langue, âge et dernière utilisation ; cache et données personnelles séparés. | Ouvrir, mettre à jour (V1), retirer pack avec confirmation. | Pack utilisé par session active : avertir, garder données minimales et journal. |
| UX-OFF-05 | V2 | Moi / Voyage | Préchargement intelligent | Suggestions de packs liées à voyages, politique Wi-Fi/stockage configurable. | Accepter / ignorer, désactiver. | Aucune tâche forcée ; quota atteint. |
| UX-VIS-01 | P | Visite | Choisir et démarrer | Parc/date locale, pack et carte, mode local, avertissement si session existante ; V2 : proposition de parc proche. | Commencer / reprendre ; choisir manuellement. | Pas de GPS/réseau, session existante, pack absent, type de cible non supporté. |
| UX-VIS-02 | P | Visite | Carte terrain | Carte plein écran utile, recherche/filtre (recherche avancée V1), marqueurs, carte/liste, résumé du parc, point sélectionné. | Ouvrir détail, centrer sur demande, changer couche carte/plan. | Offline, marqueurs non géolocalisés, carte non qualifiée, précision faible. |
| UX-VIS-03 | P | Carte | Localisation et précision | Explication contextuelle avant permission OS, état précision, centrage volontaire, compas si fiable. | Me localiser, choisir manuellement, ouvrir réglages OS si demandé. | Refus, refus permanent, précision approximative, pas de fix, GPS suspendu. |
| UX-VIS-04 | P | Carte / Journal | Fiche rapide et enregistrement | Panneau non couvrant toute carte par défaut, nom/catégorie/zone, distance à vol d'oiseau, fait(s), action appropriée à la cible. | Ajouter 1 tour ; choisir autre expérience ; annuler dernier ajout. | Plusieurs tours voulus vs double geste, cible non éligible, coordonnées inconnues, écriture locale échouée. |
| UX-VIS-05 | P+V2 | Carte | Plan officiel | Lecteur natif image/PDF, année et source, zoom, carte séparée ; V2 : overlay validé si autorisé. | Choisir millésime ; revenir carte ; ouvrir source. | Pas de droit download, plan absent, année non connue, pas de GPS sur plan non calé. |
| UX-VIS-06 | V1 | Carte | Liste terrain et filtres pratiques | Liste par nom, zone, catégorie, fait/non fait et services documentés ; distance clairement qualifiée. | Chercher WC/restaurant/attraction, ouvrir fiche, appliquer filtres. | Géoloc absente, résultat non localisable, restrictions inconnues. |
| UX-VIS-07 | V1 | Carte | Repères personnels | Nom et point choisi (parking, casier, rendez-vous), accès local privé. | Ajouter/modifier/supprimer, ouvrir sur carte. | Localisation refusée ; point choisi manuellement ; aucune diffusion automatique. |
| UX-VIS-08 | V2 | Carte | Itinéraire et variantes | Trajet uniquement graphe qualifié, entrées/chemins, alternatives selon données et restrictions sourcées. | Choisir départ/destination ; démarrer/arrêter ; revenir carte. | Pas de graphe ou chemin fermé : aucune instruction fictive ; direction approximative seulement. |
| UX-VIS-09 | P | Visite | Tableau de bord / session | Entête parc et durée déclarée si disponible, état réseau/pack, accès Carte / Journal ; À faire en V1, raccourci de saisie. | Carte, journal, reprendre, ajouter avec cible, terminer. | Session active/pausée, mode avion, stockage faible, GPS refusé. |
| UX-VIS-10 | V1 | Visite | À faire / programme du jour | Envies, réalisé/non réalisé, programme lu depuis TRIP si cache autorisé ; priorité et choix manuel. | Ouvrir cible, modifier envie, marquer fait via action dédiée. | Prévu ≠ réalisé ; programme périmé, droit retiré, élément fermé. |
| UX-VIS-11 | P | Visite | Journal en cours | Timeline locale, heure et type, compteurs, occurrences multiples ; V2 : notes et pauses. | Ajouter via cible ; corriger ou retirer un événement ; annuler dernier geste. | Session reprise, erreur d'écriture, jour/fuseau changé, aucun événement. |
| UX-VIS-12 | P | Visite | Pause / fin / reprise | Confirmation distincte, date et heure, récapitulatif provisoire, possibilité de reprise explicite. | Continuer, mettre en pause, terminer, réouvrir. | Retour système ne termine pas ; session concurrente, changement de jour. |
| UX-VIS-13 | P | Visite / Passeport | Récapitulatif de visite | Parc/date, tours, éléments uniques, timeline, durée si connue, notes ; V1 : sync/compte. | Consulter carnet, corriger, réouvrir ; import explicite si souhaité. | Local seul, partiellement renseigné, synchronisation en attente. |
| UX-VIS-14 | V2 | Visite | Chronomètre de file | Chrono personnel manuel, heure début/fin, correction, abandon, distinction du live. | Démarrer/arrêter/corriger ; joindre au tour si modèle validé. | App tuée, changement heure, abandon, aucune observation publiée. |
| UX-VIS-15 | V2 | Visite | Spectacles et séances | Horaires documentés, lieu, prochaine séance si connue, rappel facultatif. | Ouvrir carte, ajouter envie/rappel, marquer vu. | Horaire périmé ou inconnu, spectacle annulé si source. |
| UX-TRIP-01 | V1+V2 | Moi / Accueil | Voyages et détail du jour | Liste TRIP, jours, candidats, programme, rôles, date cache ; V2 : transition explicite vers PASS. | Consulter, préparer pack ; V2 : confirmer transition. | Anonyme, cache daté, invitation expirée, droit révoqué. |
| UX-TRIP-02 | V1 | Voyage / Fiche | Checklist et envies | Checklist locale réutilisable, envies par parc, priorités et contraintes explicites. | Cocher, modifier, déplacer, retirer. | Cible non disponible, état local, pas d'accès au programme d'autrui. |
| UX-TRIP-03 | V2 | Voyage | Dates et budget | Calendrier officiel, périodes documentées, budget par poste et devise, estimations distinctes. | Modifier dates, saisir/éditer budget, lien billetterie. | Horaire hors horizon, prix daté, taux conversion non disponible. |
| UX-TRIP-04 | V2 | Voyage | Éditeur voyage | Nom, dates, candidats, jours, ordre, brouillon et version serveur. | Créer/modifier/annuler ; enregistrer avec revalidation. | Conflit de version, rôle lecture, suppression concurrente, hors réseau. |
| UX-TRIP-05 | V2 | Voyage | Participants et préférences | Invitations, rôles, préférences par élément, synthèse et cohérence, programme partagé. | Inviter/accepter/quitter ; modifier si autorisé. | Lien opaque expiré, conflit, révocation, préférence privée. |
| UX-TRIP-06 | V3 | Voyage | Circuits et calendrier | Multi-parcs, attractions isolées, suggestions et distances documentées, export calendrier. | Composer circuit, modifier ordre, exporter volontairement. | Faisabilité inconnue, pas de réservation, aucun trajet fictif. |
| UX-FIT-01 | V2 | Explorer / Voyage | Park Fit individuel | Critères utilisateur, formulaire natif, résultats et facteurs du moteur serveur. | Lancer, modifier, lire explication. | Pas de réseau, flag off, données manquantes, pas de verdict sécurité. |
| UX-FIT-02 | V2 | Park Fit | Groupe et comparaison | Profils privés minimaux, comparaison 2–4 parcs, facteurs et compromis. | Créer/modifier profil, comparer, supprimer. | Données sensibles inutiles exclues ; rôle/consentement, limites explicites. |
| UX-PASS-01 | P+V1 | Passeport | Carnet de visites | Liste locale anonyme P ; membre V1 : cache privé et serveur, filtres date/parc, statut sync. | Ouvrir visite ; ajouter ancienne visite ; reprendre active. | Carnet vide, offline, changement compte, contenu non chargé. |
| UX-PASS-02 | V1 | Passeport | Ajouter une visite passée | Choix parc/cible et date exacte ou partielle si contrat, sélection d'éléments historiques. | Créer brouillon/visite, valider ou corriger. | Date approximative, lignée ambiguë, conflit, cible non connue. |
| UX-PASS-03 | V1 | Passeport | Détail et édition des occurrences | Occurrence par occurrence, tri, ordre, ajout multiple, validation cible/versions. | Ajouter, modifier, réordonner, supprimer avec confirmation. | Idempotence, conflit, import partiel, suppression concurrente. |
| UX-PASS-04 | V1 | Passeport / Fiche | Évaluations et préférences globales | Deux surfaces clairement séparées : note temporelle privée de visite/tour ; opinion globale agrégée, demi-points. | Noter/modifier/retirer, confirmer changement global. | Hors ligne en file, pas de note automatique, preuve RANK insuffisante. |
| UX-PASS-05 | V1+V2 | Passeport | Statistiques | V1 compteurs et périodes ; V2 graphiques, filtres, sources, incertitude et tableaux accessibles. | Changer période, ouvrir détail, voir méthode. | Aucun historique, données provisoires, unités/dénominateurs. |
| UX-PASS-06 | V2+V3+LAB | Passeport | Atlas, collections et objectifs | Carte des lieux visités, crédits selon définition, régions/types, défis choisis ; LAB : Park DNA, carte souvenir et lignées avancées. | Filtrer, choisir objectif, corriger journal. | Inconnu ≠ jamais visité ; pas de GPS de preuve ni compétition de vitesse. |
| UX-PASS-07 | V2 | Passeport | Exporter le carnet | Périmètre, format et date, demande serveur, disponibilité fichier. | Demander, télécharger/partager explicitement. | Authentification, export en cours/échoué, expiration, données privées. |
| UX-PASS-08 | V2+V3 | Passeport | Souvenirs privés | Photos choisies et légendes, espace, EXIF ; V3 sauvegarde média volontaire avec quotas. | Ajouter via sélecteur OS, modifier, supprimer, activer sauvegarde. | Pas de permission globale, offline local, upload rejeté, droit de tiers. |
| UX-PASS-09 | V3 | Passeport | Import historique externe | Choix fichier, format versionné, preview de mapping, ambiguïtés et doublons. | Confirmer uniquement les lignes résolues, corriger, annuler. | Fichier invalide, droits, doublon, résultat partiel et rollback selon contrat. |
| UX-COL-01 | V1 | Moi / Accueil | Favoris et à visiter | Deux collections distinctes, liste/filtre, accès fiche et préparation. | Ajouter/retirer, ouvrir parc, télécharger. | Local/anonyme, file d'attente, conflit ; états distincts. |
| UX-COL-02 | V2 | Moi | Surveillances | Souscriptions factuelles/live, statut, source, fréquence et pause. | Créer/mettre en pause/reprendre/supprimer. | Source inactive, refus push, expiration. |
| UX-COL-03 | V2 | Moi | Collections thématiques | Listes privées personnalisées, tags et ordre ; aucun stockage concurrent des favoris. | Créer/éditer liste, ajouter/retirer cible, exporter si disponible. | Local, cible retirée, sync pas encore disponible. |
| UX-LIVE-01 | V2 | Visite | État live et attentes | Table/liste et marqueurs datés, source, confiance, statuts et alertes temporaires. | Filtrer, rafraîchir borné, ouvrir détail/alerte. | Inconnu/expiré/non couvert/suspendu ; zéro minute seulement si mesuré. |
| UX-LIVE-02 | V2+V3 | Fiche / Visite | Historique et prévision | Courbes avec lacunes, mesures vs estimation, horizon et confiance ; V3 affluence qualifiée. | Choisir période, consulter source. | Prévision inactive, droits, lacunes, pas de faux lissage. |
| UX-LIVE-03 | V2 | Fiche / Visite | Météo contextuelle | Prévisions sourcées, heure, validité, abris/indoor uniquement si connus. | Changer période, ouvrir liste pratique. | Donnée périmée, source absente, aucune fermeture déduite. |
| UX-LIVE-04 | V2+V3 | Visite | Boussole des envies | Intention explicite, critères, 2–3 alternatives réellement distinctes et raisons ; V3 compromis de groupe. | Choisir/ignorer, modifier critères, recalculer sur demande. | Offline sans attente live, inconnues, exclusion connue, pas de garantie sécurité. |
| UX-GRP-01 | V3 | Moi / Visite | Groupe et session partagée | Cercles privés, invitation, programme et actions partagées choisies ; journal individuel privé. | Créer/rejoindre/quitter, choisir ce qui est partagé. | Rôle retiré, compte requis, aucun partage automatique. |
| UX-GRP-02 | V2 | Visite | Rendez-vous | Lieu/heure/note choisis, partage de lien ou code, affichage local. | Créer, modifier, partager volontairement. | Pas de suivi, plan absent, heure au fuseau du parc. |
| UX-GRP-03 | V3 | Visite | Présence et partage temporaire | Présence manuelle ; position adultes consentants, destinataires et durée explicites, arrêt visible. | Partager/arrêter, retirer consentement, choisir destinataires. | Refus, expiration, aucune trace historique, mineurs exclus. |
| UX-SHR-01 | V2 | Passeport | Aperçu de partage et carte souvenir | Sélection des champs, aperçu exact, visibilité, attribution ; carte image locale possible. | Partager OS ou publier snapshot explicitement, révoquer/rotation. | Hors ligne brouillon seul pour snapshot ; lien révoqué, droit photo. |
| UX-SHR-02 | V2 | Passeport | Classements et comparaison consentie | Créer lien, invitation bilatérale, sélection champs et comparaison après consentement. | Inviter, accepter/refuser, révoquer. | Lien expiré, permission, aucun résultat avant accord. |
| UX-SHR-03 | V3 | Fiche / Moi | Commentaires et communauté | Lecture, contribution seulement si contrat/modération validés, outils signaler/bloquer. | Publier explicitement si autorisé ; signaler. | Modération, publication refusée, hors réseau, pas de contournement rôle. |
| UX-ID-01 | V1 | Moi | Connexion et inscription | Connexion système native/PKCE selon ADR, compte existant/création/récupération et identité externe validée. | Continuer navigateur système, annuler, revenir local. | Hors ligne, annulation, lien expiré, compte non confirmé, erreur fournisseur. |
| UX-ID-02 | V1+V2 | Moi | Session, changement de compte, appareils | État connexion, verrouillage/cache privé, déconnexion et traitement brouillons/outbox ; V2 appareils/révocation. | Se reconnecter, changer compte, choisir purge/brouillon, révoquer. | Session expirée offline, mutation A jamais envoyée sous B ; pas de fusion silencieuse. |
| UX-ID-03 | V1 | Passeport / Moi | Rattacher un carnet local | Preview visites, doublons/ambiguïtés, sélection, compte destination, conséquences et statut. | Importer sélection, différer ou refuser sans perte. | Timeout ambigu, conflit, reprise, aucun import automatique. |
| UX-SYNC-01 | V1 | Moi / Passeport | Synchronisation | Dernière confirmation, nombre en attente/en cours/rejeté/conflit, états par objet, action manuelle. | Synchroniser, ouvrir une erreur, consulter statut. | Pas de faux tout synchronisé, backoff, 401/403/429/5xx, changement compte. |
| UX-SYNC-02 | V1 | Synchronisation | Résoudre un conflit | Version locale/serveur compréhensibles, différences, action disponible selon règle métier. | Conserver/fusionner si permis, corriger, différer, confirmer suppression. | Conflit non résoluble automatiquement, tombstone, rejet permanent. |
| UX-NOT-01 | V2 | Moi / Accueil | Centre de notifications | Notifications factuelles/live, lu/non lu, date/source, destination et filtre. | Ouvrir, marquer lu, masquer, gérer suivi. | Contenu retiré, offline, droit révoqué, source expirée. |
| UX-NOT-02 | V2+V3 | Moi | Préférences notifications | Catégories, cadence, heures calmes, résumés, tokens/révocation, permission contextuelle. | Activer/désactiver, pause, désabonnement. | Refus OS, source désactivée, pas de marketing imposé. |
| UX-NAT-01 | V2 | Visite / Voyage | Rappels locaux | Départ, pack, billet, rendez-vous et action locale, date/heure/fuseau. | Créer/annuler, snooze, gérer permission. | Changement fuseau, session terminée, refus OS. |
| UX-NAT-02 | V3 | Visite / Moi | Détection et geofencing | Choix de parcs, périmètres limités, explication fond et arrêt. | Activer ponctuellement, désactiver, confirmer parc proposé. | Retard OS, refus, aucun démarrage automatique ni preuve de présence. |
| UX-NAT-03 | V3+LAB | Moi / OS | Widgets et raccourcis | Compteur ou prochaine visite choisi, raccourci, masque confidentialité écran verrouillé. | Configurer, retirer, ouvrir destination. | Donnée ancienne datée, pas de contenu privé par défaut. |
| UX-ME-01 | V1 | Moi | Espace personnel et profil | Anonyme/compte, avatar et nom public si disponible, collections, voyages, packs, réglages. | Ouvrir rubriques ; connexion facultative ; modifier profil. | Compte absent ou expiré, accès local maintenu. |
| UX-ME-02 | V1+V2 | Moi | Réglages et langue | Langue, thème système/clair/sombre, unités, qualité images, Wi-Fi, accessibilité ; V2 économie batterie. | Choisir et appliquer, restaurer paramètres. | Changement langue sans perte ; pas de réglage contradictoire OS. |
| UX-ME-03 | V1 | Moi | Aide, version et incidents | Aide contextualisée, version mobile, liens Web/store, contact, rapport expurgé volontaire. | Ouvrir aide, envoyer rapport explicite, mettre à jour. | Offline aide locale minimale, API indisponible, pas de secret dans logs. |
| UX-ME-04 | V1 | Moi | Confidentialité et permissions | Inventaire, catégories consentement, GPS/photos/push uniquement si utile, retrait, politique. | Retirer consentement, ouvrir réglages OS, consulter politique. | Refus sans blocage non lié ; preuve et état réel de l'autorisation. |
| UX-ME-05 | V1 | Moi | Droits, export global, suppression | Identité et confirmation, données concernées, outbox, pack public séparé, état de requête. | Demander export, supprimer compte explicitement, annuler. | Hors ligne, requête échouée, export non prêt, aucune suppression déclarée avant preuve. |
| UX-ME-09 | V2 | Moi | Sauvegarde et transfert | Export/import local contrôlé et restauration compte nouveau téléphone, choix des données. | Exporter fichier personnel autorisé, prévisualiser import, restaurer. | Fichier tiers invalide, données d'autre compte, journal anonyme non sauvegardé perdu. |
| UX-DATA-01 | V1 | Fiche | Signaler une erreur | Cible et type, texte borné, source facultative, brouillon si prévu. | Envoyer volontairement, corriger, annuler. | Hors réseau, rejet/abus ; catalogue inchangé sans validation. |
| UX-DATA-02 | V2+V3 | Fiche / Visite | Signalement terrain et observation | Horaire, position proposée/photo choisie, source/précision ; V3 observation d'attente volontaire. | Soumettre, consulter statut minimal, retirer si prévu. | Aucune position brute automatique ; provenance communautaire distincte. |
| UX-DATA-03 | V3 | Moi / Communauté | Signalements et modération | Catégorie, blocage si applicable, suivi minimal, décision, recours ; administration séparée. | Signaler/bloquer ; traiter seulement dans rôle autorisé. | Pas de suppression publique automatique ; protection contre abus. |
| UX-DATA-04 | V3 | Administration séparée | Mode terrain éditorial / readiness | Checklist et traitement des champs, capacité/langue/droits, révision, audit et retrait ; si besoin démontré. | Corriger via services existants ; qualifier/suspendre selon autorisation. | Aucun privilège admin embarqué dans app publique, pas de contournement PARK_DATA_EDITOR. |
| UX-SYS-01 | P | Global | Réseau et fraîcheur | Bannière compacte et états par donnée ; dernière observation/sync/pack séparées. | Reprendre local, rafraîchir sur demande, ouvrir détail source. | Avion, réseau lent, serveur indisponible, TTL expiré, droit retiré. |
| UX-SYS-02 | P | Global | Compatibilité / maintenance | Message version incompatible et actions possibles, lecture locale compatible et statut de service. | Mettre à jour, réessayer, continuer hors ligne si sûr. | Aucun blocage du carnet local compatible ; pas de boucle. |
| UX-SYS-03 | P+V1+V2 | Global | Liens et partage OS | Vérifier route, ID/type, visibilité, rôle ; App Link P vers parc puis partage V1 et notification V2. | Ouvrir destination ou Web, copier URL si connue, revenir. | URL invalide, token expiré, hors ligne, route privée/administration interdite. |
| UX-SYS-04 | P+V1 | Global | Accessibilité et sécurité transverses | Focus, lecture alternative, agrandissement, états sémantiques ; V1 isolation/auth et sécurité liens. Pas un écran de réglage unique. | Toutes actions essentielles accessibles ; repli sûr. | Pas de couleur seule, contenu masqué, fuite entre comptes, permission abusive. |
| UX-SYS-05 | P+V1 | Global | Restauration et intégrité | Reprise session/pack après kill, espace faible, migrations et outbox, diagnostic lisible. | Reprendre, réessayer, exporter/récupérer si prévu. | Aucune perte d'action confirmée ; pas de succès avant persistance. |
| UX-OPS-01 | P+V1+V2 | Hors navigation | Gates et recette produit | Budgets, test appareil/CI, accessibilité, qualification données, conformité et préparation iOS ; pas d'écran utilisateur fictif. | Valider par preuves et gates, arrêter rollout en cas de régression. | Mesures non acquises, contrat/licence non validé, règle store à revérifier. |
| UX-LAB-02 | LAB | OS / Visite | Montres, live activity et QR/NFC | Raccourcis choisis, session limitée, tags autorisés, démo isolée. | Ajouter tour idempotent, arrêter, ouvrir cible. | Pas de service de fond artificiel ni preuve automatique. |
| UX-LAB-03 | LAB | Carte | Indoor / AR | Position indoor, repères historiques ou POI autorisés, alternative 2D et expérimentation à l'arrêt. | Activer expérimentation, désactiver, revenir carte. | Pas de partenaire/licence/précision : fonction indisponible. |
| UX-LAB-04 | V3+LAB | Moi / Externe | Partenariats et services avancés | Accessibilité vérifiée, événements/partenaires, import/export interop, média propriétaire, wallet/billetterie éventuels et modèle économique. | Ouvrir uniquement après arbitrage, opt-in et droits. | Aucun paiement, tracking, accès tiers ou premium imposé sans décision. |
| UX-LAB-05 | LAB | Visite | Comparaison de scénarios | Options calme/courte/intense, contraintes, hypothèses et incertitudes ; comparaison déterministe. | Modifier critères, comparer, ignorer. | Pas de promesse optimum, routage/attente fictifs ou LLM requis. |

Surfaces composées (sans exigence MOB principale dédiée) : aucune. Elles ne constituent pas une extension fonctionnelle : elles matérialisent les parcours existants (navigation, aperçu ou agrégation).

## 5. Wireframes de référence P/V1

Le [prototype interactif](../design/mobile/mobile-ux-prototype.html) illustre les surfaces principales en utilisant les couleurs V6. Il contient 20 vues représentatives et des commandes de simulation de réseau, GPS, thème et stockage navigateur. Pour le tester, télécharger le fichier HTML depuis GitHub et l’ouvrir localement ; aucune dépendance externe ni serveur n’est nécessaire. Seule la microcopie française est illustrée. Le scénario de connexion est un compte fictif unique, sans identifiant ni token ; les tests de sécurité et multi-comptes réels restent obligatoires. Le texte ci-dessous décrit aussi les structures qui ne sont pas interactives dans ce démonstrateur. Les données, compteurs, tailles et heures du prototype sont des fixtures, jamais des informations de parc.

### 5.1 Accueil avant et pendant une visite

```text
┌──────────────────────────────┐
│ AMUSEMENT-PARKS.fun    [Moi]  │
│ PRÉPARE TA PROCHAINE VISITE   │
│ [ Rechercher un parc       ] │
│ [ Explorer ]                 │
│ ┌ Mon prochain parc ──────┐ │
│ │ Nom · lieu · disponibilité│ │
│ │ Pack : prêt / à télécharger│
│ │ [ Préparer / commencer ]│ │
│ └──────────────────────────┘ │
│ Packs installés | Mes envies │
│                              │
│ Accueil Explorer Visite     │
│           Passeport Moi      │
└──────────────────────────────┘
```

En pratique les cinq destinations forment une barre stable à une rangée si lisible, le diagramme réduit les libellés pour l'espace. Pendant la session, remplacer la grande mise en avant par « Visite en cours — reprendre », état local et parc. Aucun article ne repousse l'action de reprise.

### 5.2 Parc, readiness et pack

```text
← Parc                                  ⋯
[Photo autorisée ou placeholder]
Nom du parc — pays / statut
Horaires du jour / inconnu · source/date (V1)
CARTE ET VISITE
  Pack offline     Prêt / À télécharger
  Carte            Disponible / non qualifiée
  Plan officiel    Disponible / lien seulement
  Live             Non couvert (V2 seulement)
[ Télécharger le pack ]   [ Ouvrir la carte ]
[ Commencer la visite ]
Attractions · Zones · Services · Infos
```

En P, nom/inventaire/pack seulement. Si aucun pack ou licence, expliquer le mode en ligne et proposer une liste disponible ; le pilote cartographique n'est pas réputé livré. Pack : choisir langue/niveau, afficher poids et espace disponible, expliciter Wi-Fi, puis transfert avec progression et pause/reprise. Le bouton « Commencer » ne déclenche pas de téléchargement imposé. L'écran précise si une session est déjà active dans un autre parc.

### 5.3 Visite active — carte et fiche rapide

```text
← Parc de démonstration        [ ⋯ Fin ]
Hors connexion · Pack prêt / daté
[ Carte ] [ Journal 8 ] [ À faire ] (V1)
┌───────────────────────────────┐
│ Recherche / filtres           │
│                               │
│         carte géographique    │
│     ●         ≈ position      │
│    ●    ●              [+][-] │
│                  [ Me situer ]│
│ [ Liste ] [ Plan officiel ]   │
└───────────────────────────────┘
┌ Fiche rapide / cible ────────┐
│ Nom · catégorie · zone       │
│ À vol d'oiseau · précision   │
│ 2 tours enregistrés          │
│ [ + Enregistrer 1 tour ]     │
│ [ Détail ]        [ Envie ]  │
└──────────────────────────────┘
Accueil Explorer Visite Passeport Moi
```

En P : pas d'onglet À faire. Une sheet repliée conserve la carte, une fiche longue devient un écran ; fermer la sheet ne termine pas la visite. La carte a un état liste équivalent, zoom et légende. Le plan PDF/image est séparé du fond géographique. La localisation ne tourne que lorsque la fonction visible en a besoin. Aucun GPS lors de la lecture du journal ni écran éteint en P.

### 5.4 Journal et récapitulatif

```text
← Visite en cours              [ Terminer ]
[ Carte ] [ Journal ] [ À faire ]
  8 tours     6 attractions distinctes
  [ + Ajouter une expérience ]
  14:31  Attraction X · Tour 2       [⋯]
  14:20  Attraction X · Tour 1       [⋯]
  13:15  Spectacle Y · Vu            [⋯]
  Enregistré sur cet appareil
  [ Annuler le dernier ajout ] (si disponible)
```

Après « Terminer », une confirmation précise la conséquence et propose continuer/terminer ; ne pas effacer de données. Le recap montre faits enregistrés, date/fuseau, compteurs, notes si présentes, statut local/serveur et reprise explicite. Pas de notation, partage ou import automatique.

### 5.5 Passeport, compte, synchronisation

```text
MON PASSEPORT
[ 12 parcs ] [ 22 visites ] [ 146 tours ]
[ Visites ] [ Statistiques ] (V1)
Visite locale — Parc A · date
  Enregistrée sur cet appareil   [ Ouvrir ]
Visite synchronisée — Parc B · date
  Confirmée par le serveur       [ Ouvrir ]
[ Ajouter une visite passée ] (V1)
[ Synchroniser mon carnet ] (V1, facultatif)
```

Un utilisateur anonyme voit ses propres visites locales et comprend le risque de désinstallation. Le rattachement au compte passe par navigateur système, aperçu local, choix, résultat par visite, puis statut confirmé. Une connexion ne déclenche pas l'import. Un utilisateur connecté hors réseau voit le cache autorisé, pas des données d'un autre compte. Dans Moi, afficher « N modifications en attente », dernières confirmations, bouton relancer et détail de conflit seulement si nécessaire.

### 5.6 Radar, programmes, boussole (V1/V2)

Radar : champ lieu, rayon et filtre type ; carte/liste ; disponibilité qualifiée. Programme : jours et envies, statuts prévu/réalisé distincts. Boussole : intention courte (« découvrir », « tranquille », « groupe »), alternatives, raisons, sources/date, modifier critères ou ignorer. Sans réseau, la boussole V2 locale ne calcule pas d'attente fictive ; si donnée inconnue, expliciter. Ces trois concepts ont des dépendances métier distinctes et ne doivent pas être un même moteur opaque.

## 6. Parcours utilisateurs et transitions

| Parcours du périmètre | Séquence UX de référence | Résultat et variante obligatoire |
|---|---|---|
| U01 visite sans compte | APP-01 → EXP-01 → EXP-04 → OFF-02/03 → VIS-01/09 → VIS-02/04 → VIS-11/12/13 → PASS-01 | Pack et journal local en avion, après kill |
| U02 refus GPS | VIS-02 → VIS-03 (refus OS) → VIS-06 ou liste P | Carte/liste restent utiles, choix manuel et pas de fausse position |
| U03 deux tours | VIS-04 → VIS-11 → SYS-05 → correction | Deux actions intentionnelles = deux occurrences ; retry/double événement ≠ deux ; retirer une seule |
| U04 mise à jour interrompue | OFF-04 → OFF-03 (interruption, échec checksum) → ancien pack → reprise | Journal intact, ancienne révision prête, progression réelle |
| U05 reprise au compte | PASS-01 → ID-01 → ID-03 → SYNC-01/02 → PASS-01 | Confirmation explicite, import une fois, visible sur Web après confirmation |
| U06 changement compte | ME-01 → ID-02 → SYNC-01 → nouvel ID | Choix purge/brouillon, cache A jamais visible sous B, aucune écriture A attribuée à B |
| U07 trajet préparé Web | TRIP-01 → OFF-02 → VIS-10 → VIS-11 → TRIP-01 | Programme daté, prévu ≠ fait ; transition TRIP-PASS V2 explicite |
| U08 live expiré | LIVE-01 → SYS-01 → LIVE-04 | Inconnu/ancien daté, pas de zéro minute ; alternative locale |
| U09 accessibilité incertaine | VIS-06 → EXP-06 → VIS-08 si qualifié | Source et inconnues visibles ; personnel du parc prime |
| U10 parc incomplet | EXP-04 → OFF-01 → liste / Web | Pas de faux pack, pas de route improvisée |
| U11 historique partiel | PASS-02 → EXP-11 → PASS-03 | Date partielle et preuve ; ambiguïté explicite, pas de fusion |
| U12 partage privé | VIS-13/PASS-01 → SHR-01 → preview → publier → révoquer | Champs choisis, lien révoqué ; pas d'auto-publication |
| U13 suppression compte | ME-05 → confirmation → résultat → ID-02 | Attente/erreur explicites, purge vérifiée, packs publics séparés |
| U14 groupe et rôle | TRIP-05 → invitation → rôle → retrait → TRIP-01 | Autorisation et version ; cache daté et retiré à reconnexion |
| U15 attraction isolée | EXP-05 → VIS-01 seulement si cible supportée | Pas de faux parent ; journal local brouillon ou fonction indisponible explicitement |
| U16 version ancienne | SYS-02 → mettre à jour ou continuer local si compatible | Pas de boucle, lecture locale et journal préservés |
| U17 internationalisation | APP-01/ME-02 → EXP-07 → VIS-11 | Fuseau parc, date et devise d'origine ; libellés longs lisibles |
| U18 accessibilité système | SYS-04 → VIS-02/liste → VIS-04 → VIS-11 | TalkBack, grandes polices, contraste, sans geste complexe |
| U19 droits retirés | SYS-01 → OFF-04/03 → retrait ressource à reconnexion | Pas de prétention à retrait distant instantané offline ; journal conservé |
| U20 batterie faible | VIS-09 → VIS-02 → arrière-plan → reprise SYS-05 | GPS suspendu quand inutile, aucun suivi permanent, action rapide toujours possible |

### 6.1 Machine d'état fonctionnelle de la visite

```mermaid
stateDiagram-v2
  [*] --> Aucune
  Aucune --> Choix: Choisir le parc
  Choix --> Aucune: Annuler
  Choix --> Active: Confirmer et persister
  Active --> Active: Ajouter ou corriger événement
  Active --> Pause: Mettre en pause
  Pause --> Active: Reprendre
  Active --> Terminee: Confirmer la fin
  Pause --> Terminee: Confirmer la fin
  Terminee --> Active: Réouvrir explicitement
  Terminee --> Carnet: Consulter le récapitulatif
  Carnet --> Active: Réouvrir si autorisé
```

La connexion réseau, la disponibilité GPS, l'état du pack et l'état sync sont des axes indépendants. Une fermeture forcée ou l'extinction écran ne constitue aucune transition de visite. La persistance locale précède l'annonce du succès. Une mutation serveur en file ne redevient pas automatiquement un brouillon sans explication.

### 6.2 Flux de saisie rapide et protection des données

Cible choisie → vérifier type et session → écrire occurrence locale avec ID stable → si commit réussi, compteur +1 et message « Tour enregistré » avec annulation → file de sync si compte supporté → confirmation serveur. Si échec local, compteur inchangé et message réessayer. L'annulation vise l'ID exact (et une mutation compensatrice si déjà envoyée). Deux tours voulus après deux gestes explicites doivent rester distincts. Le bouton ne déclenche jamais une note globale. Si aucune cible n'est connue, ouvrir recherche locale/récents au lieu d'inventer une attraction.

Une note temporelle privée et une note globale agrégée ont deux libellés et deux interactions. Pour le global, expliquer avant validation que la note influence le classement selon RANK. Les parts de votes, preuves et statistiques viennent des contrats existants.

## 7. États, microcopie et feedback

| Situation | Texte proposé (FR, à localiser) | Action/repli |
|---|---|---|
| Hors ligne + pack prêt | « Hors connexion · Carte et journal disponibles » | Continuer ; aucun retry bloquant |
| Hors ligne sans pack | « Ce parc n’est pas téléchargé. Tes visites enregistrées restent accessibles. » | Ouvrir carnet / pack dès retour réseau |
| Pack ancien | « Pack du 12 octobre · certaines infos peuvent avoir changé » | Mettre à jour si possible ; dates par donnée |
| Téléchargement en pause | « Téléchargement en pause · le pack actuel reste disponible » (seulement si actif) | Reprendre / annuler |
| Pack incompatible/retiré | « Ce pack ne peut plus être utilisé dans cette version » | Installer version compatible / mode local sûr |
| Position refusée | « Tu peux utiliser la carte sans ta position » | Choisir un point ; réglages sur demande |
| GPS approximatif | « Position approximative » + rayon si disponible | Recentrer / liste |
| Aucun itinéraire qualifié | « Itinéraire indisponible. Distance à vol d’oiseau. » | Carte/liste, pas de ligne piétonne fictive |
| Horaire inconnu | « Horaires non renseignés pour cette date » | Site officiel si lien vérifié |
| Restriction inconnue | « Information non vérifiée. Demande au personnel du parc. » | Fiche et source |
| Live expiré | « Dernière observation à 14 h 02 · plus à jour » | Cacher de la liste live ou étiqueter historique selon droits |
| Ajout local réussi | « Tour enregistré sur cet appareil » | Annuler / journal |
| Compte en attente de sync | « 3 modifications à synchroniser » | Voir / relancer selon réseau |
| Sync confirmée | « Synchronisé à 14 h 32 » | Voir état ; jamais si pull/outbox incomplets |
| Conflit | « Une modification a aussi été faite ailleurs » | Comparer, résoudre ou garder brouillon |
| Session expirée | « Reconnecte-toi pour synchroniser. Ton carnet local est conservé selon tes choix. » | Navigateur système, continuer local autorisé |
| Import anonyme | « Choisis les visites à rattacher à ton compte » | Aperçu et confirmation, différer |
| Suppression non terminée | « La demande n’a pas encore abouti » | Revoir état/réessayer sans faux succès |
| Contenu absent / flag désactivé | « Cette fonction n’est pas disponible pour ce parc » | Alternative réelle, pas de promesse |
| Erreur stockage | « Le tour n’a pas pu être enregistré. Libère de l’espace ou réessaie. » | Réessayer, ouvrir stockage |
| Erreur générique | « Impossible de charger ces informations » | Réessayer et utiliser cache réel |

Le tutoiement public est conforme au Web. Les valeurs sont dynamiques, localisées et non figées. Les actions primaires ont un verbe et une conséquence ; éviter « OK » comme action métier. Les notifications d'erreur critiques restent consultables après disparition d'un snackbar. Un toast local ne prouve pas une sync serveur.

## 8. Accessibilité, ergonomie et performance perçue

- TalkBack / VoiceOver : ordre de lecture cohérent, titre de screen, noms de marqueurs/catégories, état des chips, annonces raisonnables (pas une annonce par mise à jour GPS). Carte alternative liste avec tri explicite et mêmes actions ; graphiques avec résumé/tableau. Éléments décoratifs exclus.
- Contrastes cibles 4,5:1 pour texte courant, 3:1 texte large et éléments de contrôle essentiels ; vérifier **chaque composition réelle**, états actifs, désactivés et focus. Pas de couleur seule ; icônes + libellés. Les chiffres/statuts du pilote ne dépendent pas du contraste de la carte.
- Tester 320/360/390/414 dp, largeur large/paysage/tablette, 100/130/150/200 % texte et densités réelles, clavier, insets, écran partagé si applicable ; huit langues fr/en/de/nl/it/es/pl/pt et pseudos longues chaînes. Pas de défilement horizontal accidentel, aucun bouton tronqué, pas de blocage en faible hauteur. 48 dp de cible Android proposé, 44 pt iOS ; vérifier OS/SDK et standards au spike.
- Terrain : une main, soleil, gants éventuels, secousses normales ; le cœur de la visite n'exige ni lecture longue ni geste multipoint. Une carte ne recouvre pas le bouton retour, un sheet ne piège pas le focus. Ne pas encourager l'usage en mouvement sur attraction.
- Performance perçue : afficher d'abord état local utile, réservations de taille d'image, pagination et préchargement borné. Aucun feed décoratif lourd au démarrage ; animation courte, réduction de mouvement, aucun téléchargement caché. Progression réelle des packs ; pas de spinner réseau sur lecture SQLite locale.
- Permissions : demander GPS au centrage, photos via picker au souvenir, push lorsque utilisateur active une alerte, fond seulement V3 après justification. Refus n'empêche aucune capacité non dépendante. Le mode visite n'est pas un mode de surveillance.
- Vie privée : surface compte distincte, états locaux et privés, aperçu avant partage, aucun nom/lieu privé sur écran verrouillé par défaut, changement de compte sans exposition cache/outbox. Les réglages consentement sont accessibles sans parcours coercitif.

## 9. Planche de recette UX et critères de passage

La validation est une recette à faire, pas une déclaration de succès. Le prototype HTML permet de discuter des parcours et états, pas de valider Compose, les permissions OS, les performances, le stockage, la CI ou la sécurité réelle.

**Contrôle de cadrage du 3 décembre :** syntaxe JavaScript du prototype analysée et 15 assertions de logique exécutées dans un environnement JS avec DOM et stockage simulés : interruption/reprise du pack, installation, conservation d'une ancienne révision après corruption, deux tours distincts et spectacle, annulation exacte, service non compté, rechargement, fin et carnet, connexion sans import, rattachement sélectionné, confirmation simulée, masquage après déconnexion, réouverture et conservation du journal lors du retrait du pack. Aucun rendu navigateur ou test de geste/lecteur d'écran/appareil physique n'a été exécuté par ce contrôle. Il ne valide ni une base SQLite, ni une synchronisation, ni la sécurité du produit.

| Lot de recette | P | V1 | V2+ | Preuve attendue |
|---|---|---|---|---|
| Démarrage anonyme et reprise session | Obligatoire | Obligatoire | Régression | Vidéo/captures appareil + tests restauration |
| Pack et mode avion, pause/reprise, espace faible | Obligatoire | Obligatoire | Régression | Scénarios U01/U04, checksums/rollback en tests |
| Carte, liste, GPS refusé et précision | Obligatoire | Obligatoire | Régression/routage qualifié | Captures et test terrain, aucun point inventé |
| Journal, +1, undo, correction, fin | Obligatoire | Obligatoire | Régression | U03, assertions d'occurrences locales |
| Compte, sync, conflit, import, isolation | Non | Obligatoire | Extension | U05/U06/U13/U16, cross-user et erreurs API |
| Programme et collections | Non | Lecture/essentiel | Édition/rôles | U07/U14, distinction prévu/fait |
| Live, boussole, push | Non | Non requis | Gates séparées | TTL/source/refus, droits et critères SIG |
| Histoire et souvenirs | Non | Non requis | Gates séparées | U11/U12, droits, consentement |
| Accessibilité, taille texte et thèmes | Obligatoire (surfaces P) | Obligatoire 8 langues | Régression | Captures + TalkBack, contraste, test une main |
| App Links, vie privée, support et store | Lien parc P | Obligatoire | Gate iOS dédiée | Vérification liens, permissions, suppression, règles stores |
| Performance et autonomie | Obligatoire | Obligatoire | Régression | Appareil réel, objectifs ADR, métrique VPS |

Cibles de recherche UX proposées : enregistrer un tour à cible connue en un geste depuis la fiche rapide ; ouvrir le journal en un geste depuis Visite ; reprendre une session en un geste depuis Accueil ; atteindre une liste WC sans géoloc en au plus trois interactions après ouverture Visite (hypothèse à vérifier) ; zéro action essentielle perdue en mode avion. Mesurer temps, taux d'erreurs, compréhension du statut sync, abandon et charge cognitive, pas seulement captures esthétiques.

Les 20 scénarios U du périmètre sont repris en §6. Les critères fonctionnels détaillés restent dans le catalogue MOB. Une gate UX ne dispense pas de la gate données/licences, architecture, sécurité, performance ou conformité store.

## 10. Matrice exhaustive MOB → UX

Une ligne par exigence du périmètre au commit ed67700. La colonne horizon est reprise **sans modification** du document source. Les lignes OPS et SYS peuvent désigner une exigence transversale sans écran dédié. Les surfaces multi-horizon ne déplacent pas l'horizon d'une capacité.

| Exigence source | Horizon | Offline source | Capacité | Surface principale |
|---|---|---|---|---|
| MOB-APP-01 | P | L | Premier démarrage | UX-APP-01 — Première ouverture |
| MOB-APP-02 | P | L | Accueil contextuel | UX-APP-02 — Accueil contextuel |
| MOB-APP-03 | P | L | Navigation native | UX-NAV-01 — Shell et navigation |
| MOB-APP-04 | P | D | Recherche/selection manuelle | UX-EXP-01 — Catalogue et choix manuel |
| MOB-APP-05 | P | L | États réseau | UX-SYS-01 — Réseau et fraîcheur |
| MOB-APP-06 | P | D | Compatibilité application | UX-SYS-02 — Compatibilité / maintenance |
| MOB-APP-07 | V1 | L | Réglages et préférences | UX-ME-02 — Réglages et langue |
| MOB-APP-08 | P | D | Liens profonds | UX-SYS-03 — Liens et partage OS |
| MOB-APP-09 | V1 | D | Assistance et mises à jour | UX-ME-03 — Aide, version et incidents |
| MOB-APP-10 | P | L | Accessibilité native | UX-SYS-04 — Accessibilité et sécurité transverses |
| MOB-APP-11 | V2 | D | Personnalisation d'accueil | UX-APP-03 — Accueil personnalisé |
| MOB-APP-12 | LAB | D | Écosystème OS | UX-NAT-03 — Widgets et raccourcis |
| MOB-EXP-01 | P | D | Catalogue de découverte | UX-EXP-01 — Catalogue et choix manuel |
| MOB-EXP-02 | V1 | D | Recherche globale et filtres | UX-EXP-02 — Recherche et filtres |
| MOB-EXP-03 | V1 | D | Carte du monde / Radar | UX-EXP-03 — Radar / carte monde |
| MOB-EXP-04 | P | D | Fiche parc | UX-EXP-04 — Fiche parc |
| MOB-EXP-05 | V1 | D | Fiche attraction isolée | UX-EXP-05 — Fiche attraction isolée |
| MOB-EXP-06 | P | L | Fiche élément terrain | UX-EXP-06 — Fiche élément terrain |
| MOB-EXP-07 | V1 | D | Horaires et saisons | UX-EXP-07 — Informations pratiques |
| MOB-EXP-08 | V1 | D | Tarifs et liens de réservation | UX-EXP-07 — Informations pratiques |
| MOB-EXP-09 | V1 | D | Fiches techniques des attractions | UX-EXP-06 — Fiche élément terrain |
| MOB-EXP-10 | V1 | D | Classements publics et personnels | UX-EXP-08 — Classements |
| MOB-EXP-11 | V2 | D | Photos et vidéos | UX-EXP-09 — Galerie média |
| MOB-EXP-12 | V2 | O | Actualités contextualisées | UX-EXP-10 — Actualités et nouveautés |
| MOB-EXP-13 | V2 | D | Histoire et lignées | UX-EXP-11 — Histoire et Park Rewind |
| MOB-EXP-14 | V2 | D | Découverte personnalisée | UX-APP-03 — Accueil personnalisé |
| MOB-EXP-15 | V3 | D | Destinations et voyage multi-parcs | UX-TRIP-06 — Circuits et calendrier |
| MOB-OFF-01 | P | D | Catalogue de packs | UX-OFF-01 — Packs disponibles |
| MOB-OFF-02 | P | D | Choisir un pack | UX-OFF-02 — Configurer téléchargement |
| MOB-OFF-03 | P | D | Téléchargement durable | UX-OFF-03 — Téléchargement et mise à jour |
| MOB-OFF-04 | P | L | Installation atomique | UX-OFF-03 — Téléchargement et mise à jour |
| MOB-OFF-05 | P | L | Lecture locale essentielle | UX-EXP-04 — Fiche parc |
| MOB-OFF-06 | P | D | Fraîcheur et invalidation | UX-SYS-01 — Réseau et fraîcheur |
| MOB-OFF-07 | P | L | Gestion du stockage | UX-OFF-04 — Stockage et packs installés |
| MOB-OFF-08 | V1 | D | Mises à jour de packs | UX-OFF-03 — Téléchargement et mise à jour |
| MOB-OFF-09 | V1 | D | État de disponibilité | UX-EXP-04 — Fiche parc |
| MOB-OFF-10 | V2 | D | Préchargement intelligent | UX-OFF-05 — Préchargement intelligent |
| MOB-OFF-11 | V2 | L | Export/import local contrôlé | UX-ME-09 — Sauvegarde et transfert |
| MOB-MAP-01 | P | L | Carte native de parc | UX-VIS-02 — Carte terrain |
| MOB-MAP-02 | P | L | Points d'intérêt | UX-VIS-02 — Carte terrain |
| MOB-MAP-03 | P | L | Position au premier plan | UX-VIS-03 — Localisation et précision |
| MOB-MAP-04 | P | L | Direction et distance | UX-VIS-04 — Fiche rapide et enregistrement |
| MOB-MAP-05 | P | L | Plan officiel du parc | UX-VIS-05 — Plan officiel |
| MOB-MAP-06 | V1 | L | Recherche sur carte | UX-VIS-06 — Liste terrain et filtres pratiques |
| MOB-MAP-07 | V1 | L | Repères personnels | UX-VIS-07 — Repères personnels |
| MOB-MAP-08 | V2 | D | Géoréférencement de plans | UX-VIS-05 — Plan officiel |
| MOB-MAP-09 | V2 | L | Itinéraire piéton interne | UX-VIS-08 — Itinéraire et variantes |
| MOB-MAP-10 | V2 | D | Itinéraire adapté | UX-VIS-08 — Itinéraire et variantes |
| MOB-MAP-11 | V2 | D | Détection du parc | UX-VIS-01 — Choisir et démarrer |
| MOB-MAP-12 | V3 | D | Geofencing opt-in | UX-NAT-02 — Détection et geofencing |
| MOB-MAP-13 | LAB | D | Indoor et position avancée | UX-LAB-03 — Indoor / AR |
| MOB-PRE-01 | V1 | D | Collections de préparation | UX-COL-01 — Favoris et à visiter |
| MOB-PRE-02 | V1 | L | Checklist personnelle | UX-TRIP-02 — Checklist et envies |
| MOB-PRE-03 | V1 | D | Liste des envies du parc | UX-TRIP-02 — Checklist et envies |
| MOB-PRE-04 | V1 | D | Voyages existants en lecture | UX-TRIP-01 — Voyages et détail du jour |
| MOB-PRE-05 | V2 | O | Park Fit individuel | UX-FIT-01 — Park Fit individuel |
| MOB-PRE-06 | V2 | O | Park Fit groupe et comparaison | UX-FIT-02 — Groupe et comparaison |
| MOB-PRE-07 | V2 | D | Calendrier et dates possibles | UX-TRIP-03 — Dates et budget |
| MOB-PRE-08 | V2 | L | Budget prévisionnel | UX-TRIP-03 — Dates et budget |
| MOB-PRE-09 | V2 | D | Éditer un voyage | UX-TRIP-04 — Éditeur voyage |
| MOB-PRE-10 | V2 | O | Coordination avant départ | UX-TRIP-05 — Participants et préférences |
| MOB-PRE-11 | V2 | D | Transition planifié → visite | UX-TRIP-01 — Voyages et détail du jour |
| MOB-PRE-12 | V2 | L | Rappels personnels | UX-NAT-01 — Rappels locaux |
| MOB-PRE-13 | V3 | D | Circuit multi-parcs | UX-TRIP-06 — Circuits et calendrier |
| MOB-VIS-01 | P | L | Démarrer une visite | UX-VIS-01 — Choisir et démarrer |
| MOB-VIS-02 | P | L | Tableau de bord terrain | UX-VIS-09 — Tableau de bord / session |
| MOB-VIS-03 | P | L | Enregistrer un tour | UX-VIS-04 — Fiche rapide et enregistrement |
| MOB-VIS-04 | P | L | Marquer une expérience | UX-VIS-04 — Fiche rapide et enregistrement |
| MOB-VIS-05 | P | L | Journal de la journée | UX-VIS-11 — Journal en cours |
| MOB-VIS-06 | P | L | Fin, pause et reprise | UX-VIS-12 — Pause / fin / reprise |
| MOB-VIS-07 | P | L | Récapitulatif local | UX-VIS-13 — Récapitulatif de visite |
| MOB-VIS-08 | P | L | Restauration et protection | UX-SYS-05 — Restauration et intégrité |
| MOB-VIS-09 | V1 | D | Visite liée au compte | UX-ID-03 — Rattacher un carnet local |
| MOB-VIS-10 | V1 | L | Vue du programme du jour | UX-VIS-10 — À faire / programme du jour |
| MOB-VIS-11 | V2 | L | Chronomètre de file personnel | UX-VIS-14 — Chronomètre de file |
| MOB-VIS-12 | V2 | L | Journal enrichi | UX-VIS-11 — Journal en cours |
| MOB-VIS-13 | V2 | D | Mode spectacles | UX-VIS-15 — Spectacles et séances |
| MOB-VIS-14 | V2 | L | Mode économie de batterie | UX-ME-02 — Réglages et langue |
| MOB-VIS-15 | V3 | D | Session partagée | UX-GRP-01 — Groupe et session partagée |
| MOB-PASS-01 | P | L | Carnet anonyme local | UX-PASS-01 — Carnet de visites |
| MOB-PASS-02 | V1 | D | Passeport du compte | UX-PASS-01 — Carnet de visites |
| MOB-PASS-03 | V1 | D | Enregistrement rétrospectif | UX-PASS-02 — Ajouter une visite passée |
| MOB-PASS-04 | V1 | D | Occurrences multiples | UX-PASS-03 — Détail et édition des occurrences |
| MOB-PASS-05 | V1 | D | Évaluation temporelle | UX-PASS-04 — Évaluations et préférences globales |
| MOB-PASS-06 | V1 | D | Préférence globale | UX-PASS-04 — Évaluations et préférences globales |
| MOB-PASS-07 | V1 | D | Statistiques essentielles | UX-PASS-05 — Statistiques |
| MOB-PASS-08 | V2 | D | Statistiques avancées | UX-PASS-05 — Statistiques |
| MOB-PASS-09 | V2 | D | Collection de passionné | UX-PASS-06 — Atlas, collections et objectifs |
| MOB-PASS-10 | V2 | D | Contexte historique | UX-EXP-11 — Histoire et Park Rewind |
| MOB-PASS-11 | V2 | O | Export du carnet | UX-PASS-07 — Exporter le carnet |
| MOB-PASS-12 | V2 | L | Souvenirs privés | UX-PASS-08 — Souvenirs privés |
| MOB-PASS-13 | V3 | D | Sauvegarde des souvenirs | UX-PASS-08 — Souvenirs privés |
| MOB-PASS-14 | V3 | D | Import historique externe | UX-PASS-09 — Import historique externe |
| MOB-PASS-15 | V3 | D | Objectifs et badges personnels | UX-PASS-06 — Atlas, collections et objectifs |
| MOB-LIVE-01 | V2 | D | État live du parc | UX-LIVE-01 — État live et attentes |
| MOB-LIVE-02 | V2 | D | Temps d'attente actuels | UX-LIVE-01 — État live et attentes |
| MOB-LIVE-03 | V2 | D | Alertes temporaires | UX-LIVE-01 — État live et attentes |
| MOB-LIVE-04 | V2 | O | Historique et tendances | UX-LIVE-02 — Historique et prévision |
| MOB-LIVE-05 | V2 | O | Prévision conditionnelle | UX-LIVE-02 — Historique et prévision |
| MOB-LIVE-06 | V2 | D | Météo contextuelle | UX-LIVE-03 — Météo contextuelle |
| MOB-LIVE-07 | V2 | L | Boussole des envies locale | UX-LIVE-04 — Boussole des envies |
| MOB-LIVE-08 | V2 | D | Que faire maintenant ? | UX-LIVE-04 — Boussole des envies |
| MOB-LIVE-09 | V2 | D | Alertes de disponibilité | UX-NOT-01 — Centre de notifications |
| MOB-LIVE-10 | V3 | D | Contribution attente personnelle | UX-DATA-02 — Signalement terrain et observation |
| MOB-LIVE-11 | V3 | O | Affluence contextualisée | UX-LIVE-02 — Historique et prévision |
| MOB-LIVE-12 | LAB | D | Optimisation multi-objectifs | UX-LAB-05 — Comparaison de scénarios |
| MOB-FAM-01 | V1 | L | Filtres pratiques | UX-VIS-06 — Liste terrain et filtres pratiques |
| MOB-FAM-02 | V1 | L | Restrictions des attractions | UX-EXP-06 — Fiche élément terrain |
| MOB-FAM-03 | V2 | D | Profils de groupe privés | UX-FIT-02 — Groupe et comparaison |
| MOB-FAM-04 | V2 | L | Mode journée tranquille | UX-LIVE-04 — Boussole des envies |
| MOB-FAM-05 | V2 | L | Points de rendez-vous | UX-GRP-02 — Rendez-vous |
| MOB-FAM-06 | V2 | D | Programme partagé | UX-TRIP-05 — Participants et préférences |
| MOB-FAM-07 | V3 | D | Présence de groupe volontaire | UX-GRP-03 — Présence et partage temporaire |
| MOB-FAM-08 | V3 | O | Localisation temporaire entre adultes consentants | UX-GRP-03 — Présence et partage temporaire |
| MOB-FAM-09 | V3 | D | Suggestions de compromis | UX-LIVE-04 — Boussole des envies |
| MOB-FAM-10 | LAB | D | Partenariat accessibilité | UX-LAB-04 — Partenariats et services avancés |
| MOB-WATCH-01 | V1 | D | Favoris | UX-COL-01 — Favoris et à visiter |
| MOB-WATCH-02 | V1 | D | À visiter | UX-COL-01 — Favoris et à visiter |
| MOB-WATCH-03 | V1 | D | Classements personnels | UX-EXP-08 — Classements |
| MOB-WATCH-04 | V2 | D | Surveillances | UX-COL-02 — Surveillances |
| MOB-WATCH-05 | V2 | D | Centre de notifications | UX-NOT-01 — Centre de notifications |
| MOB-WATCH-06 | V2 | D | Radar des nouveautés | UX-EXP-10 — Actualités et nouveautés |
| MOB-WATCH-07 | V2 | D | Carte de progression | UX-PASS-06 — Atlas, collections et objectifs |
| MOB-WATCH-08 | V2 | L | Collections thématiques | UX-COL-03 — Collections thématiques |
| MOB-WATCH-09 | V3 | D | Calendrier personnel | UX-TRIP-06 — Circuits et calendrier |
| MOB-WATCH-10 | V3 | D | Découvertes récurrentes | UX-NOT-02 — Préférences notifications |
| MOB-SHARE-01 | V1 | D | Partage système de fiche | UX-SYS-03 — Liens et partage OS |
| MOB-SHARE-02 | V2 | O | Récapitulatif partageable | UX-SHR-01 — Aperçu de partage et carte souvenir |
| MOB-SHARE-03 | V2 | O | Classements et comparaison consentie | UX-SHR-02 — Classements et comparaison consentie |
| MOB-SHARE-04 | V2 | L | Carte souvenir locale | UX-SHR-01 — Aperçu de partage et carte souvenir |
| MOB-SHARE-05 | V3 | O | Commentaires et avis publics | UX-SHR-03 — Commentaires et communauté |
| MOB-SHARE-06 | V3 | O | Signalements communautaires | UX-DATA-03 — Signalements et modération |
| MOB-SHARE-07 | V3 | D | Cercles de passionnés | UX-GRP-01 — Groupe et session partagée |
| MOB-SHARE-08 | V3 | D | Défis découverte | UX-PASS-06 — Atlas, collections et objectifs |
| MOB-SHARE-09 | LAB | O | Événements et rencontres | UX-LAB-04 — Partenariats et services avancés |
| MOB-ID-01 | P | L | Identité locale anonyme | UX-APP-01 — Première ouverture |
| MOB-ID-02 | V1 | O | Inscription et connexion | UX-ID-01 — Connexion et inscription |
| MOB-ID-03 | V1 | O | Identités externes | UX-ID-01 — Connexion et inscription |
| MOB-ID-04 | V1 | D | Sessions et tokens | UX-ID-02 — Session, changement de compte, appareils |
| MOB-ID-05 | V1 | D | Rattacher journal anonyme | UX-ID-03 — Rattacher un carnet local |
| MOB-ID-06 | V1 | L | Isolation des comptes | UX-ID-02 — Session, changement de compte, appareils |
| MOB-ID-07 | V1 | O | Gestion du profil | UX-ME-01 — Espace personnel et profil |
| MOB-ID-08 | V1 | D | Consentements et confidentialité | UX-ME-04 — Confidentialité et permissions |
| MOB-ID-09 | V1 | O | Suppression de compte | UX-ME-05 — Droits, export global, suppression |
| MOB-ID-10 | V1 | O | Export et droits utilisateur | UX-ME-05 — Droits, export global, suppression |
| MOB-ID-11 | V2 | O | Appareils et révocation distante | UX-ID-02 — Session, changement de compte, appareils |
| MOB-SYNC-01 | V1 | D | Outbox persistante | UX-SYNC-01 — Synchronisation |
| MOB-SYNC-02 | V1 | D | Synchronisation bidirectionnelle | UX-SYNC-01 — Synchronisation |
| MOB-SYNC-03 | V1 | D | État visible des changements | UX-SYNC-01 — Synchronisation |
| MOB-SYNC-04 | V1 | D | Idempotence et ordre | UX-SYNC-01 — Synchronisation |
| MOB-SYNC-05 | V1 | D | Conflits et suppressions | UX-SYNC-02 — Résoudre un conflit |
| MOB-SYNC-06 | V1 | D | Contrat de reprise | UX-SYNC-02 — Résoudre un conflit |
| MOB-SYNC-07 | V1 | L | Migrations et intégrité | UX-SYS-05 — Restauration et intégrité |
| MOB-SYNC-08 | V1 | D | Sync et changement de compte | UX-ID-02 — Session, changement de compte, appareils |
| MOB-SYNC-09 | V2 | D | Sync voyages, listes et profils avancés | UX-SYNC-01 — Synchronisation |
| MOB-SYNC-10 | V2 | D | Transfert d'appareil | UX-ME-09 — Sauvegarde et transfert |
| MOB-NOT-01 | V2 | D | Push de suivis | UX-NOT-02 — Préférences notifications |
| MOB-NOT-02 | V2 | L | Notifications locales | UX-NAT-01 — Rappels locaux |
| MOB-NOT-03 | V2 | D | Paramètres de fréquence | UX-NOT-02 — Préférences notifications |
| MOB-NOT-04 | V2 | D | Ouvrir la bonne destination | UX-SYS-03 — Liens et partage OS |
| MOB-NOT-05 | V3 | D | Widget personnel | UX-NAT-03 — Widgets et raccourcis |
| MOB-NOT-06 | LAB | D | Live Activity / notification persistante | UX-LAB-02 — Montres, live activity et QR/NFC |
| MOB-NOT-07 | LAB | D | Wear OS / watchOS | UX-LAB-02 — Montres, live activity et QR/NFC |
| MOB-NOT-08 | LAB | D | QR/NFC volontaire | UX-LAB-02 — Montres, live activity et QR/NFC |
| MOB-DATA-01 | V1 | D | Signaler une erreur de catalogue | UX-DATA-01 — Signaler une erreur |
| MOB-DATA-02 | V2 | O | Signalement structuré de terrain | UX-DATA-02 — Signalement terrain et observation |
| MOB-DATA-03 | V3 | D | Mode Terrain éditorial natif | UX-DATA-04 — Mode terrain éditorial / readiness |
| MOB-DATA-04 | V3 | O | Modération et réputation | UX-DATA-03 — Signalements et modération |
| MOB-DATA-05 | V3 | D | Readiness mobile administrable | UX-DATA-04 — Mode terrain éditorial / readiness |
| MOB-DATA-06 | LAB | O | Portail partenaires | UX-LAB-04 — Partenariats et services avancés |
| MOB-DATA-07 | LAB | D | Activités partenaires / QR | UX-LAB-04 — Partenariats et services avancés |
| MOB-DATA-08 | LAB | O | Média propriétaire | UX-LAB-04 — Partenariats et services avancés |
| MOB-OPS-01 | P | L | Performance appareil | UX-OPS-01 — Gates et recette produit |
| MOB-OPS-02 | P | D | Charge API et stockage | UX-OPS-01 — Gates et recette produit |
| MOB-OPS-03 | P | L | Tests offline et erreurs | UX-OPS-01 — Gates et recette produit |
| MOB-OPS-04 | P | D | Observabilité privée | UX-OPS-01 — Gates et recette produit |
| MOB-OPS-05 | P | D | Distribution Android et préparation iOS | UX-OPS-01 — Gates et recette produit |
| MOB-OPS-06 | V1 | D | Internationalisation | UX-ME-02 — Réglages et langue |
| MOB-OPS-07 | V1 | L | Sécurité applicative | UX-SYS-04 — Accessibilité et sécurité transverses |
| MOB-OPS-08 | V1 | D | Conformité et stores | UX-ME-04 — Confidentialité et permissions |
| MOB-OPS-09 | V1 | D | Support et incidents | UX-ME-03 — Aide, version et incidents |
| MOB-OPS-10 | V1 | D | Readiness multi-parcs | UX-OFF-01 — Packs disponibles |
| MOB-OPS-11 | V1 | O | Bêta et publication Android | UX-OPS-01 — Gates et recette produit |
| MOB-OPS-12 | V2 | O | Publication iOS | UX-OPS-01 — Gates et recette produit |
| MOB-OPS-13 | V3 | D | Modèle économique éventuel | UX-LAB-04 — Partenariats et services avancés |
| MOB-LAB-01 | LAB | L | Park Rewind | UX-EXP-11 — Histoire et Park Rewind |
| MOB-LAB-02 | LAB | L | Carte souvenir évolutive | UX-PASS-06 — Atlas, collections et objectifs |
| MOB-LAB-03 | LAB | D | Park DNA | UX-PASS-06 — Atlas, collections et objectifs |
| MOB-LAB-04 | LAB | D | Passeport universel enrichi | UX-PASS-06 — Atlas, collections et objectifs |
| MOB-LAB-05 | LAB | L | Découverte immersive AR | UX-LAB-03 — Indoor / AR |
| MOB-LAB-06 | LAB | D | Assistant de scénarios déterministe | UX-LAB-05 — Comparaison de scénarios |
| MOB-LAB-07 | LAB | O | Échange de données inter-applications | UX-LAB-04 — Partenariats et services avancés |
| MOB-LAB-08 | LAB | D | Intégrations billeterie/passes | UX-LAB-04 — Partenariats et services avancés |

**Contrôle de couverture :** 193 exigences sources sur 193, 95 surfaces logiques uniques, 95 surfaces principales distinctes ; aucun identifiant MOB sans affectation. Les surfaces secondaires ne sont pas de nouvelles exigences.

## 11. Arbitrages et suite

- Valider les cinq destinations, la place centrale de Visite, les vues Carte/Journal/À faire et la barre de reprise. Tester la lisibilité des labels en huit langues avant gel.
- Valider que la V1 publique comporte réellement le compte facultatif et la sync, sans confondre avec P anonyme. Les écrans de contexte V2/V3/LAB restent dans la carte de produit, non livrés à la V1.
- Choisir le(s) parc(s) pilote(s) après audit réel de données et licences. Le prototype utilise un parc fictif, aucune localisation ni attribution réelle.
- Déterminer le contrat exact des événements non-tour et standalone, les droits des médias/plans, les règles de conflit et la politique cache privé : pas de création d'une capacité serveur implicite.
- Décliner les tokens V6 dans le thème Compose natif, valider l'icône et le wordmark, les surfaces iOS, la typographie, les contrastes réels et les états de contrôle. Les wireframes ne sont pas des rendus de l'app native.
- Prochaine étape après arbitrage UX : roadmap exécutable par versions et PR, matrice MOB/UX/ECO → livrables/tests, dépendances, ADR restants, spike et gates, sans commencer l'implémentation par la seule fusion de ce document.
