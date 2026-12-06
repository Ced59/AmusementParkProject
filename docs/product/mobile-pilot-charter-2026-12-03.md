# Amusement Parks Fun Mobile — Charte de démarrage du pilote

> IMP-001 · train 0.0 · ECO-A00 / ECO-A07 · 3 décembre 2026.
>
> État : **charte remise au propriétaire ; accord explicite de poursuivre vers IMP-002 reçu le 3 décembre 2026 ; confirmation nominale des responsabilités techniques à consigner**. Le propriétaire a autorisé la poursuite et demandé l'audit de Bellewaerde et du Fleury. Cet accord autorise l'audit en lecture seule ; les seuils restent provisoires et les responsabilités techniques proposées restent à confirmer. Aucune gate technique franchie, aucun binaire construit, aucune publication ni dépense autorisée par cette charte.
>
> Base vérifiée : [master 466726e](https://github.com/Ced59/AmusementParkProject/tree/466726e37577a24ab5f23c3ea0f81a92eed65080). [ADR KMP/CMP](../architecture/mobile-framework-decision-2026-12-03.md), [périmètre MOB](mobile-functional-scope-2026-12-03.md), [UX/UI V6](../roadmaps/mobile-ux-ui-design-2026-12-03.md), [audit Web/API](../architecture/mobile-existing-capabilities-audit-2026-12-03.md), [roadmap ECO](../roadmaps/mobile-ecosystem-roadmap.md), [roadmap IMP](../roadmaps/mobile-implementation-roadmap.md), [lot IMP-001](../roadmaps/mobile-implementation/01-pilote.md#imp-001), [registre des gates, décisions et risques](../roadmaps/mobile-implementation/08-journal-gates-risques.md).
>
> Le présent document rend le pilotage mesurable. Il ne modifie aucun contrat métier, aucun seuil approuvé par ADR, aucune exigence MOB, aucune règle de publication du catalogue ni aucun workflow.

## 1. Mission et hypothèse produit

Amusement Parks Fun Mobile est un **compagnon de visite natif**, pas un clone Angular. Avant de viser une publication, démontrer qu'une personne peut sélectionner un parc, préparer un pack, s'orienter et conserver les expériences de sa journée même avec un réseau très dégradé. L'application doit rester utile sans compte, sans permission GPS et sans publicité. Elle complète le Web, qui reste la surface publique éditoriale et indexable.

Hypothèse à vérifier : dans un parc, le visiteur atteint plus rapidement une information ou une action terrain utile avec le compagnon natif qu'avec le site, particulièrement hors ligne. Il comprend ses données locales et peut reprendre sa journée sans perte. Si l'utilité n'est que la consultation du catalogue, revoir le produit avant d'investir dans l'identité et la synchronisation.

| Public pilote | Tâches à tester | Résultat observable |
|---|---|---|
| Visiteur occasionnel | Préparer un pack, trouver une attraction ou un service, reprendre la visite | Comprend la navigation sans tutoriel imposé |
| Passionné | Enregistrer deux tours distincts, corriger, consulter le carnet | Occurrences et compteurs exacts |
| Famille / visiteur en groupe | Trouver les services connus, sans suivi de personnes | Information pratique accessible ; aucune fonction groupe avancée P |
| Visiteur ayant un besoin d'accessibilité | Utiliser liste, TalkBack, grandes polices et information de restriction connue | Pas de dépendance à la carte, au GPS ou à la couleur ; pas de garantie de sécurité |
| Voyageur | Choisir langue et consulter la fiche hors réseau | Langue/locale et date explicites, pas de traduction inventée |

Aucun recrutement ciblant des mineurs et aucune collecte de données de santé. Les profils et tests sont volontaires. Les sessions de test ne constituent ni un avis de sécurité sur les attractions ni une preuve de présence.

## 2. Périmètre ferme du pilote P

La version 0.0 est un **spike**, pas un produit. La cible du pilote 0.5 est le périmètre P des 38 exigences MOB ; les 55 exigences V1 supplémentaires restent hors du pilote. Les écrans P partiellement étendus ensuite conservent uniquement leur niveau P, conformément à la matrice MOB/UX/IMP.

| Dans le pilote | Hors pilote |
|---|---|
| Choix manuel d'un parc pilote qualifié, fiche et recherche locale | Catalogue mondial complet et radar avancé |
| Pack autorisé, langue/niveau disponibles, taille, téléchargement reprenable, installation atomique et retrait | Synchronisation de comptes, voyages, favoris serveur, groupes et import automatique |
| Carte géographique offline licenciée, marqueurs et liste ; GPS facultatif au premier plan | GPS de fond, geofencing, partage de localisation, graphe piéton et itinéraire |
| Direction et distance à vol d'oiseau explicitement nommées ; plan officiel séparé si droit | Superposition GPS sur un plan non géoréférencé, navigation improvisée |
| Session locale, occurrence de tour, événement non-tour typé, journal, correction, pause/fin/réouverture | Votes automatiques, compte utilisateur, outbox réseau, classement social et partage public |
| Carnet anonyme, restauration, état réseau et pack, liens vers parc, accessibilité et composants V6 | Live/temps d'attente, push, boussole avancée, publicité/paiement, réseau social, AR |
| Distribution Android interne/fermée et compilation du socle iOS | Publication publique Play/App Store, parité iPhone réelle réputée acquise |

Les cibles non-tour restent locales si aucun contrat PASS ne les supporte ; le parc doit être choisi explicitement. Les plans et fonds ne sont inclus que dans les usages couverts par leurs droits. Si aucune ressource cartographique offline légalement exploitable ne peut être retenue, la liste reste un repli utile mais la gate cartographique P n'est pas considérée remplie.

### 2.1 Traçabilité de départ

| Référentiel | Nombre | État au démarrage |
|---|---:|---|
| MOB, tous horizons | 193 | Référentiel versionné et accepté comme base de travail |
| MOB, horizon P | 38 | Non livrées pour l'app native |
| MOB, horizon V1 supplémentaire | 55 | Non démarrées |
| UX | 95 | Conception approuvée ; recette native non réalisée |
| ECO | 50 | Phases et gates à réaliser ; ECO-A00/A07 cadrés par IMP-001 seulement |
| IMP | 131 | Lots versionnés ; aucun code mobile réalisé par IMP-001 |

| Exigence P | Capacité source | Surface principale |
|---|---|---|
| MOB-APP-01 | Premier démarrage | UX-APP-01 |
| MOB-APP-02 | Accueil contextuel | UX-APP-02 |
| MOB-APP-03 | Navigation native | UX-NAV-01 |
| MOB-APP-04 | Recherche/selection manuelle | UX-EXP-01 |
| MOB-APP-05 | États réseau | UX-SYS-01 |
| MOB-APP-06 | Compatibilité application | UX-SYS-02 |
| MOB-APP-08 | Liens profonds | UX-SYS-03 |
| MOB-APP-10 | Accessibilité native | UX-SYS-04 |
| MOB-EXP-01 | Catalogue de découverte | UX-EXP-01 |
| MOB-EXP-04 | Fiche parc | UX-EXP-04 |
| MOB-EXP-06 | Fiche élément terrain | UX-EXP-06 |
| MOB-OFF-01 | Catalogue de packs | UX-OFF-01 |
| MOB-OFF-02 | Choisir un pack | UX-OFF-02 |
| MOB-OFF-03 | Téléchargement durable | UX-OFF-03 |
| MOB-OFF-04 | Installation atomique | UX-OFF-03 |
| MOB-OFF-05 | Lecture locale essentielle | UX-EXP-04 |
| MOB-OFF-06 | Fraîcheur et invalidation | UX-SYS-01 |
| MOB-OFF-07 | Gestion du stockage | UX-OFF-04 |
| MOB-MAP-01 | Carte native de parc | UX-VIS-02 |
| MOB-MAP-02 | Points d'intérêt | UX-VIS-02 |
| MOB-MAP-03 | Position au premier plan | UX-VIS-03 |
| MOB-MAP-04 | Direction et distance | UX-VIS-04 |
| MOB-MAP-05 | Plan officiel du parc | UX-VIS-05 |
| MOB-VIS-01 | Démarrer une visite | UX-VIS-01 |
| MOB-VIS-02 | Tableau de bord terrain | UX-VIS-09 |
| MOB-VIS-03 | Enregistrer un tour | UX-VIS-04 |
| MOB-VIS-04 | Marquer une expérience | UX-VIS-04 |
| MOB-VIS-05 | Journal de la journée | UX-VIS-11 |
| MOB-VIS-06 | Fin, pause et reprise | UX-VIS-12 |
| MOB-VIS-07 | Récapitulatif local | UX-VIS-13 |
| MOB-VIS-08 | Restauration et protection | UX-SYS-05 |
| MOB-PASS-01 | Carnet anonyme local | UX-PASS-01 |
| MOB-ID-01 | Identité locale anonyme | UX-APP-01 |
| MOB-OPS-01 | Performance appareil | UX-OPS-01 |
| MOB-OPS-02 | Charge API et stockage | UX-OPS-01 |
| MOB-OPS-03 | Tests offline et erreurs | UX-OPS-01 |
| MOB-OPS-04 | Observabilité privée | UX-OPS-01 |
| MOB-OPS-05 | Distribution Android et préparation iOS | UX-OPS-01 |

La [matrice complète](../roadmaps/mobile-implementation/06-tracabilite.md) reste l'autorité d'affectation des lots. Cette vue P ne crée pas une seconde roadmap et ne change aucun horizon.

## 3. Gouvernance et responsabilités proposées

Le projet est maintenu avec des ressources limitées. Les fonctions suivantes peuvent être assumées par la même personne ; elles ne supposent ni recrutement ni nouveau prestataire.

| Rôle | Titulaire proposé / à confirmer | Responsabilité | Pouvoir d'arbitrage |
|---|---|---|---|
| Propriétaire produit | Mainteneur/propriétaire du projet | Valeur, priorités, parc pilote, coûts, scope, gates et publication | GO/NO-GO final, achats, accès, diffusion |
| Responsable technique | Même mainteneur, sous réserve de son accord | ADR, architecture, sécurité, budget VPS, CI, revue des preuves | Stop technique et proposition de correction ; aucun contournement de gate |
| Exécutant des lots | Développeur / agent de développement autorisé par le propriétaire | Implémenter lot unique, tests, PR, preuves et registre | Pas d'autorisation autonome de dépense/publication ou de données prod |
| Référent données et droits | Mainteneur, avec interlocuteur du parc/détenteur si nécessaire | Qualification, licences, source, attribution, corrections via circuit autorisé | Peut suspendre une capacité non qualifiée |
| Responsable exploitation / confidentialité | Mainteneur, éventuelle expertise ponctuelle autorisée | Secrets, incidents, retention, support, consentements et conformité | Stop en cas de fuite, coût ou usage interdit |
| Testeurs terrain | Propriétaire + volontaires recrutés explicitement | Scénarios, observation, retours anonymisés, appareil réel | Signaler défauts et arrêter test dangereux ; pas de décision de publication |

**Règle de décision.** Le propriétaire confirme ces responsabilités (ou désigne d'autres responsables) avant clôture IMP-001. La même personne peut signer en tant que propriétaire produit et responsable technique, mais doit distinguer les deux validations. Les agents proposent et exécutent les opérations autorisées ; ils ne sont ni propriétaires juridiques, ni détenteurs de droits, ni responsables du traitement à la place du mainteneur.

Une seule PR de lot active à la fois, depuis master courant, tests/CI/revue puis merge. Le registre conserve décision et preuve. Un lot bloqué ne fait pas avancer silencieusement le chemin critique. Une exception de budget ou de périmètre doit être motivée, versionnée, approuvée et ne peut pas écarter un droit, la sécurité, l'intégrité, la confidentialité ou une exigence de store.

## 4. Moyens et environnements de référence

| Identifiant | Cible proposée | État réel | Usage |
|---|---|---|---|
| DEV-WIN | PC Windows existant ; JDK/Gradle/Android SDK/Android Studio versions à vérifier IMP-005 | Environnement Windows connu ; versions et accès appareil non inventoriés | Développement et installation Android |
| AND-REF | Téléphone Android physique milieu de gamme du propriétaire ou testeur volontaire, modèle exact/RAM/OS à renseigner | Non identifié | Mesures release, GPS, offline, accessibilité |
| AND-LOW | Android physique plus modeste / ancien OS compatible, si disponible sans achat non autorisé | Non identifié ; indisponibilité à signaler | Stress mémoire, faible stockage et compatibilité |
| AND-EMU | Émulateurs Android, plusieurs tailles/API compatibles | Non provisionnés | Tests déterministes, insets, réseau, UI et locales |
| IOS-CI | Runner macOS/Xcode, build et compilation common/iOS | Coût/quota/SDK à vérifier IMP-004/005 | Faisabilité multiplateforme dès 0.0 |
| IOS-REF | iPhone physique, modèle/OS à renseigner avant gate Apple | Non identifié ; aucun achat décidé | Parité native, VoiceOver, signature et TestFlight |
| API-TEST | Fixtures synthétiques + environnement de test autorisé, sans données personnelles | À définir ; pas de nouveau VPS supposé | Contrats, packs, erreurs et mesure de charge |
| PROD-OBS | VPS existant, métriques agrégées et requêtes de lecture autorisées et bornées | Accès et budgets détaillés à confirmer | Baseline et contrôle de non-régression, pas de stress test |

Android minimum/target SDK et iOS minimum ne sont pas figés. Leur choix relève du spike, des appareils et des règles en vigueur lors de la publication. Le code commun n'est pas réputé compatible iOS sur la seule foi d'un build Android. Un émulateur ne remplace ni Android physique pour gate A/C, ni iPhone physique pour gate Apple.

### 4.1 Données, permissions et environnements de test

| Donnée / accès | P (spike et pilote) | Après P | Garde-fou |
|---|---|---|---|
| Catalogue public visible, type/ID, langue | Lecture contrôlée, cache/pack licencié | Réutilisation des contrats | Ne jamais exposer hidden/admin |
| Localisation précise | Premier plan seulement, à la demande ; traitement local | Évolution uniquement après ADR/gate | Pas de coordonnées brutes vers API/analytics ; arrêter quand écran non visible |
| Identité locale | Identifiant local stable, non public | Compte facultatif et isolation en D/V1 | Aucun compte automatique ; avertir risque de désinstallation |
| Journal de visite | Local privé, persistance avant succès | Import/sync explicite après gate C | Ne pas assimiler occurrence, vote et expérience non-tour |
| Pack / médias / plan | Sources/droits/attribution par ressource | Extensions après qualification | Aucun bulk download non autorisé ; pas de licence déduite d'un affichage Web |
| Diagnostics | Compteurs agrégés, version/OS, erreurs expurgées | Consentement séparé selon finalité | Ni token, ni journal privé, ni position exacte, ni identifiant publicitaire |
| Identité externe, push, photos, groupes | Non demandés P | Seulement dans lots concernés | Permission progressive, refus sans blocage non lié |
| Clés de signature / compte développeur | Environnement protégé ; provisionnement owner | Distribution store par gate | Aucun secret dans repo, logs, capture ou PR non fiable |
| Données catalogue privées / administration | Interdites au client public ; audit via circuit autorisé si nécessaire | Rôle et outil distincts | AGENTS / PARK_DATA_EDITOR ; pas de publication implicite |

Le dossier vie privée et sécurité complet reste IMP-003 puis recette IMP-064. Ne pas solliciter de données personnelles pour compléter une fixture. Pour la qualification IMP-002, privilégier les contrats et sources publiques ; une correction utilise le circuit PARK_DATA_EDITOR existant et ses protections, jamais un endpoint d'administration improvisé.

## 5. Budgets de départ : propositions, non résultats

Les cibles ci-dessous prolongent les quatre valeurs initiales de l'ADR ; elles sont **des hypothèses à valider** en IMP-007, pas des SLA, des résultats ou des seuils définitivement approuvés. Toutes les valeurs nouvelles sont des propositions de travail. Réviser selon les appareils réellement disponibles et les coûts mesurés ; conserver ancienne valeur, mesure, motif, responsable et date.

| ID | Métrique | Cible initiale proposée | Méthode / garde-fou |
|---|---|---|---|
| BUD-01 | Démarrage froid jusqu'à première UI utile locale (TTFD) | p50 ≤ 1,5 s ; p95 ≤ 2,5 s (proposition d'interprétation de la cible ADR) | Macrobenchmark ou outil équivalent validé, release, avec pack ; distinguer TTID et TTFD |
| BUD-02 | Ouverture d'une fiche / du journal depuis SQLite | p50 ≤ 200 ms ; p95 ≤ 400 ms | Mesurer depuis action jusqu'au contenu local utile ; aucun appel réseau bloquant |
| BUD-03 | Fluidité carte/scroll | 60 FPS sur écran 60 Hz en usage normal ; p95 frame time ≤ 20 ms, cible à ajuster à la fréquence réelle | Mesurer jank et distribution frame time, pas seulement moyenne FPS |
| BUD-04 | Taille de téléchargement initial Android | ≤ 50 Mo hors packs ; valeur ADR | Estimation par appareil via bundletool/artefact distribution réel, non taille brute de l'AAB ; taille installée distincte |
| BUD-05 | Mémoire | Référence PSS/RSS au repos et sur carte ; seuil chiffré à arrêter gate A ; aucune croissance continue sur boucle de 20 ouvertures/fermetures carte | Profilage release, distinguer cache attendu, collecteur et fuite ; Android bas de gamme si possible |
| BUD-06 | Pack essentiel | Proposition de plafond de travail : 50 Mo par parc et langue principale, à vérifier selon droits et qualité des données ; taille et espace de pic affichés | Mesurer contenu durable, tuiles/médias autorisés, fichiers temporaires et révision précédente ; ne pas tronquer silencieusement |
| BUD-07 | Réseau de visite offline | 0 octet réseau requis pour les scénarios essentiels P après installation du pack | Mode avion et preuve fonctionnelle ; distinguer trafic système et app ; online, mesurer Mo et requêtes/session, plafond gate A |
| BUD-08 | Batterie | Aucun GPS actif hors écran pertinent / app en fond P ; cible initiale ≤ 10 points de batterie supplémentaires sur scénario 4 h vs repos contrôlé, à revalider | Même appareil, luminosité et réseau, relevé charge/énergie et répétitions ; ne pas extrapoler à tous les téléphones |
| BUD-09 | CPU/RAM/disque VPS | Pas de génération par téléchargement ; plafonds absolus à arrêter après baseline. Enveloppe exploratoire : +10 % CPU moyen relatif et +10 % mémoire de travail par rapport à baseline comparable, sans saturation ni régression durable | Mesure contrôlée/staging et métrique production agrégée, jamais stress test prod ; stop si saturation, latence, risque exploitation |
| BUD-10 | API et stockage objet | p50/p95 latence, nombre d'appels/visite, temps de génération, taille/locale et bande passante à chiffrer après inventaire IMP-002 | Échantillons bornés, pas de requête par ligne ni bootstrap massif ; cache/ETag, préconstruction, quotas |
| BUD-11 | Fiabilité pack et journal | 100 % des scénarios critiques sélectionnés réussis ; zéro pack corrompu actif, perte ou doublon critique | Assertions sur IDs et compteurs, injection de pannes, reprise et preuve ancienne révision |
| BUD-12 | Confidentialité/sécurité | Zéro fuite connue dans scénarios critiques ; zéro secret/coordonnée exacte/journal privé en logs/diagnostics | Inspection données, permissions et payload ; cross-user V1 ; aucun compromis de gate pour ces invariants |
| BUD-13 | Accès terrain | +1 à cible identifiée, reprise et journal en un geste depuis contexte prévu ; accès WC via liste sans GPS en ≤ 3 interactions après Visite, hypothèse UX | Observation réelle, texte agrandi et refus GPS ; pas de réduction de sécurité pour atteindre le seuil |
| BUD-14 | Valeur réelle | Cible exploratoire : au moins 80 % des tâches essentielles réussies sans aide dans échantillon volontaire ; confirmer taille/critères à gate A ; comparer Web et natif | Petits échantillons non représentatifs ; publier n, erreurs et raisons d'abandon, pas de généralisation |

Pour BUD-08/BUD-09, ne pas utiliser l'enveloppe provisoire comme autorisation de charge ou de dépense. Un écart prévisible déclenche un arbitrage avant test. Les invariants BUD-07/11/12 et les droits ne se négocient pas par moyenne.

### 5.1 Plafonds économiques proposés

| Poste | Autorisation par défaut | Contrôle |
|---|---|---|
| SDK/licences/LLM/cartographie | **0 € de nouvel abonnement récurrent obligatoire**, aucun achat sans accord | Vérifier licence et conditions d'usage, pas seulement caractère open source |
| CI/macOS/artefacts | Utiliser quota/ressources disponibles si confirmés, **0 € de dépassement facturé autorisé** | Relever minutes/stockage/quotas au lot IMP-004 et coût réel avant changement |
| VPS/MinIO/bande passante | Pas de nouvelle instance ni d'augmentation payante sans accord ; plafond technique en IMP-007 | Mesurer consommation incrémentale, capacité libre, retention et purge bornée |
| Matériel de test | 0 € d'achat autorisé par cette charte ; utiliser appareil disponible/volontaire | Identifier Android et iPhone réel, coût optionnel soumis au propriétaire |
| Comptes développeur / signature store | Frais réels à vérifier au lot concerné ; pas d'achat/création/inscription implicite | Distinguer build locale, distribution interne, production, abonnement Apple éventuel et frais Play |
| Support/modération | Aucune prestation payante engagée ; évaluer temps réel de maintenance | Gate F et business case avant ouverture UGC |

Ces plafonds sont des règles de dépense proposées, pas une affirmation de gratuité des stores, des runners ou des cartes. Les frais externes éventuellement nécessaires seront présentés séparément au propriétaire avec montant et raison vérifiés au moment de la décision.

## 6. Protocole reproductible de mesure et de recette

### 6.1 Fiche d'environnement obligatoire

Avant chaque campagne noter : identifiant IMP/gate, commit exact et SHA-256 de l'artefact, variante release/signature (pas de clé), app/OS/SDK, modèle/RAM/écran et fréquence, charge initiale, température approximative, luminosité, mode économie, locale, pack/révision/poids et droits, réseau, configuration serveur/flags, outil/version, date UTC. Données privées expurgées. Si un paramètre est inconnu, le noter ; ne pas comparer des mesures incompatibles.

### 6.2 Mesures appareil

- Démarrage : distinguer premier lancement avec onboarding et démarrage à froid reproductible après préparation. Proposer 20 répétitions froides et 10 reprises pour le spike (augmenter si bruit important), sur build release ; noter médiane/p95, n, valeurs brutes et méthode de percentile. Ne pas effacer journal/pack entre mesures d'un scénario sauf test installation neuve dédié.
- Accès local : mesurer au moins 20 ouvertures fiche/journal, données et état cache explicités. Mesurer temps jusqu'au rendu utile, pas seulement début requête SQLite. Vérifier mode avion.
- Fluidité/mémoire : session répétable zoom/pan/filtre/liste/journal, 20 cycles carte ; frame time/jank, PSS/RSS/GC et pics. Sur écran 90/120 Hz, interpréter selon cadence réelle. Mesure Android réelle, et iOS séparée avant sa gate.
- Batterie : comparer deux sessions app/repos sur même appareil, charge initiale comparable, luminosité et réseau contrôlés. Scénario proposé de 4 h : 20 min préparation, 8 séquences de carte de 5 min, 8 séquences journal de 2 min, reste écran éteint ; ne pas laisser GPS actif hors carte. Répéter si faisable, relever énergie/charge et logs OS, température et écarts ; isoler coût d'écran/réseau. Mesure terrain réelle complémentaire, pas de conclusion universelle.
- Taille : estimer taille téléchargée par appareil à partir du bundle/APK approprié, puis taille installée, DB et pack par niveau/langue, pic d'espace lors d'une mise à jour et nettoyage. Distinguer poids du fichier build du poids distribué.

### 6.3 Scénarios de robustesse P

| Cas | Injection / action | Assertion bloquante |
|---|---|---|
| U01 | Télécharger pack qualifié → avion → démarrer → ajouter → corriger → terminer → kill/reprise | Aucune connexion/permission imposée ; journal et pack persistants |
| U02 | Refuser/révoquer GPS, précision faible, absence fix | Carte/liste restent utilisables ; pas de position fictive ni GPS actif hors contexte |
| U03 | Deux gestes intentionnels, duplicata d'événement, erreur d'écriture et undo exact | Deux tours voulus ; duplicata même action non compté ; aucun succès avant commit |
| U04 | Interruption réseau/disque plein/checksum/kill à chaque étape d'installation | Ancien pack lisible ou aucun pack annoncé prêt ; journal intact |
| U09 P | Restriction connue/inconnue, service en liste, plan absent | Source et inconnues visibles ; pas de verdict sécurité ni route fictive |
| U18 P | TalkBack, grandes polices, langues présentes, insets, faible hauteur | Tâches essentielles accessibles ; pas de couleur/gestes complexes seuls |
| U19 | Retrait de ressource et reconnexion | Invalidation selon droit ; pas de promesse de retrait distant en avion ; journal préservé |
| U20 | Faible batterie, app en fond/écran éteint, réouverture | GPS suspendu quand inutile, session non terminée automatiquement |

Tester également absence de pack et réseau, changement de fuseau, session existante, plan non géoréférencé, événement spectacle/service distinct du tour. Les scénarios U05–U16 avancés, synchronisation et compte restent non applicables à P ; une variante P n'est pas une validation V1/V2.

### 6.4 Charge serveur et génération des packs

Établir baseline sur fenêtre comparable (date, trafic, CPU/RAM/disque, latences et erreurs). Privilégier environnement isolé et fixture autorisée pour génération, transfert et cas extrêmes. Mesurer nombre d'appels et octets par parcours, durée et pic du job, taille de stockage et nettoyage ; contrôler ETag/cache et concurrence bornée. Aucun stress test, scraping massif, export ou écriture catalogue prod non autorisé. Si accès métriques absent, documenter le blocker plutôt que déduire un chiffre. Si latence, saturation ou erreur augmente de façon inquiétante, interrompre immédiatement et conserver les traces agrégées. L'enveloppe BUD-09 n'est pas un quota à consommer.

### 6.5 Recette d'utilité terrain

Recruter le propriétaire et, si disponibles, quelques volontaires adultes (proposition 3 à 5 au pilote, pas un échantillon statistique représentatif ni un substitut à une obligation de test store). Obtenir accord pour observation/diagnostics, proposer essai sans analytics, ne collecter ni géolocalisation précise ni journal privé. Exécuter un parcours comparable Web/mobile sur réseau normal puis dégradé et hors ligne lorsque pertinent : trouver le parc, localiser un service, retrouver une attraction, enregistrer deux tours, reprendre après interruption, comprendre état du pack et du journal. Mesurer taux de réussite/temps/erreurs et besoin d'aide ; noter limites du Web hors connexion au lieu d'attribuer une durée fictive à une tâche impossible. Évaluer réutilisation volontaire au cours de la journée, verbatims anonymisés avec accord, et raison d'abandon. Aucune pression à faire une attraction ou marcher en regardant l'écran. Pour une tâche essentielle critique, un échec d'intégrité/confidentialité bloque même si la moyenne est bonne.

## 7. Gates et décision de passage

Le [journal des gates](../roadmaps/mobile-implementation/08-journal-gates-risques.md) porte les états, risques, critères, décisions et preuves. L'IMP-001 se clôt sur **acceptation explicite du propriétaire** de cette charte et de la méthode (y compris responsables et budgets provisoires), plus PR et contrôles documentaires réussis. Une fusion ne constitue pas un GO Gate A. Les seuils chiffrés nouveaux restent provisoires jusqu'à IMP-007. Aucun lot natif durable ne commence avant Gate A.

En cas d'inconnue non bloquante : consigner décision différée, lot responsable et limite de portée. En cas de blocage : état Bloqué ou NO-GO, preuves, action de correction et recontrôle ; pas d'avancement silencieux. Le lot suivant est IMP-002, audit des contrats et readiness du parc pilote, une fois IMP-001 accepté et mergé. Aucun parc n'est choisi ici et aucune donnée de production n'a été modifiée.

## 8. Contrôle documentaire initial

- Sources vérifiées au commit indiqué : 193 MOB uniques dont 38 P, 95 UX, 50 ECO et 131 IMP ; les 38 MOB P ont une surface UX reconnue dans le référentiel.
- Non-objectifs P explicités : aucun compte serveur, push/live, GPS de fond ou graphe/routage piéton.
- Protocole, plafonds proposés, moyens non inventoriés et risques tracés, sans mesure, clé, achat ou opération production.
- Résultat attendu de ce lot : document accepté, journal des gates initialisé, registre IMP mis à jour avec référence de PR et preuves. Aucun changement de code métier. Version Web 6.0.47 et historique en huit langues conformément à AGENTS.md ; la séparation des cycles reste IMP-004.


## Addendum de portée IMP-007 — 6 décembre 2026

[DEC-016](../roadmaps/mobile-implementation/12-imp-007-final-evidence-runbook.md) distingue la faisabilité de construction interne 0.1 (GO conditionnel après merge #1425 et CI post-merge verte) et les preuves requises avant capacités réelles. Les budgets ci-dessus restent des cibles de travail tant que non mesurés ; le dossier final affecte les preuves différées aux lots responsables. Aucun dépassement de coût, aucun droit présumé, aucun GO terrain ou store et aucune dérogation aux invariants. Les responsabilités nominales non confirmées restent ouvertes.
