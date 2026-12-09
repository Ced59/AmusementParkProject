# IMP-021 — convergence vers un vrai pack pilote et le parcours utilisateur

## État constaté 09/12/2026

IMP-020 accepté par Ced, checklist 17/17 sur APF Dev 0.2.3/11182 signé, PR #1444 commentaire 7549558332, merge 8eb862c1544487f6862934e228072412a04c62e6. CI PR 48266439408 success, Codex exact sans finding 7545218051, distribution 48278557161. La CI post-merge 48292113303 est à vérifier. Les recettes 017–020 qualifient les tranches Dev isolées, pas un vrai pack, réseau externe, installation en production, ni journal réel. Les blocs de recette technique dans Moi ne sont pas une maquette finale. Ne pas les exposer dans les canaux publics.

Le propriétaire demande de poursuivre et veut des packs de vrais parcs et un design final. Priorité opérationnelle proposée : convergence IMP-015/016 + IMP-021, puis IMP-022 ; arrêter les livraisons redondantes de diagnostics qui n'apportent pas une preuve nouvelle. Le premier pack réel est le critère de passage de Gate B, pas un lot lointain. Ne jamais le déclarer réussi sur une fixture. La dérogation précédente permet de développer sans attendre la disponibilité du PC, pas d'inventer une recette réelle, ni d'activer publiquement le serveur. Aucun nouveau coût, aucune opération VPS ou mutation catalogue hors PARK_DATA_EDITOR.

## Chaîne à réaliser

1. #1438 : génération bornée depuis les données publiques autorisées, approbation indépendante d'un scope et fingerprint exacts, génération hors requêtes de lecture. Nouveau HEAD 928f8090 : port de lecture current bornée par scope exact, refus legacy/malformed, aucun fallback implicite, tests Mongo. CI et revue à constater.
2. #1441 : assembler les ports du générateur avec readiness réelle (visibilité, droits, révision, compatibilité, confiance, objets exacts, invalidation, fence/lease/drain, absence de liens valides lors du nettoyage). Flux HEAD/GET/Range/ETag et 304 requalifiés, aucune génération sur GET, budget borné. Aucun endpoint public activé avant qualification.
3. Environnement isolé : une seule projection réelle autorisée, essential FR d'abord, via export officiel ou lecture publique bornée déjà autorisée si elle suffit à obtenir tous les champs et la provenance nécessaires. Ni dump privé ni token dans le dépôt. La source publique ne remplace jamais l'approbation indépendante de l'empreinte exacte. Pas de test massif VPS, pas de nouveau service facturé. Si données ou environnement manquent, conserver le gate réel ouvert et fournir la procédure minimale. Ne pas automatiser l'approbation de son propre résultat.
4. App : brancher un seul chemin de téléchargement vers l'installateur, lire les vrais identifiants/signatures/catalogue à partir du pack généré par le backend, et permettre son ouverture en mode avion. Réutiliser les mécanismes 017–020 plutôt que recoder les fixtures. Trust pilote séparée et bornée, pas de clé privée en app, pas de validation contournée. Ne jamais présenter comme réel un pack construit à partir des noms de test.
5. Mesurer et enregistrer par langue/niveau autorisé : taille, CPU/RAM/disque/temps, transfert et reprise, signature, installation neuve, lecture offline, absence manifeste, corruption/rollback, app précédente compatible, retrait à reconnexion et journal séparé. Preuve Android physique et iOS indépendante. Pas de clôture Gate B/MOB/BUD avant preuves exactes.

## Parcours produit à concevoir dès le pilote (proposition, pas design approuvé)

Références : docs/roadmaps/mobile-ux-ui-design-2026-12-03.md, UX-OFF-01/02/03/04, UX-SYS-01/02/04 et IMP-022. Reprendre le système de design et les concepts visuels déjà approuvés comme base, à retrouver dans le dépôt ; soumettre les véritables écrans à Ced avant de figer direction graphique, composants et variantes sombre/claire. Ne pas transformer les panneaux de recette en UI finale.

- Fiche d'un vrai parc : action « Télécharger pour une visite hors ligne », disponibilité exacte (ou explication online-only), pas de bouton si pack indisponible.
- Configuration : langue(s) proposées et niveau effectivement qualifiés, tailles lisibles, place requise, choix réseau, droits/crédits, confirmation explicite. Aucun téléchargement forcé.
- Téléchargement : progression réelle, pause/reprise et erreur/action compréhensibles, ancien pack utilisable pendant mise à jour si autorisé, confirmation uniquement après installation transactionnelle.
- Moi / Mes téléchargements : cartes de parcs installés, langue, niveau, taille, fraîcheur/date, ouvrir, retirer avec confirmation et conservation du journal ; données indisponibles explicites, aucun compteur technique dans le parcours public.
- IMP-022 : catalogue et fiches locales exploitables, pas de requête par ligne, choix du parc offline. IMP-023–025 : carte/GPS/plans avec droits. IMP-063 (0.9) : second parc contrasté, matrice readiness et coût ; ne pas promettre tous les parcs ni toutes les variantes dès 0.2.

## Preuves et décisions non soldées

Ce document est un plan de convergence, pas une implémentation complète ni un GO Gate B. Pas d'APK supplémentaire pour ce seul document. La prochaine livraison utile doit apporter une preuve intégrée nouvelle et viser le vrai parc, avec CI/revue exactes et recette physique ; si aucun environnement réel n'est accessible, le signaler explicitement plutôt que multiplier les simulations. Aucun déploiement VPS sans autorisation compatible avec les gates. Correctif iOS #1440 à qualifier sur master réconcilié indépendamment avant fusion. Les critères existants de la roadmap restent inchangés.
