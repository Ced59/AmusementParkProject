# Orientation mobile — plateformes et monétisation

Date : 2026-12-05. Décisions produit exprimées par le propriétaire :
- La cible reste Android **et** iOS. Android est la plateforme de recette physique disponible ; le propriétaire ne dispose pas de Mac. Maintenir les sources communes Kotlin/Compose, des interfaces de plateforme et une CI iOS sur runner macOS public standard. Une compilation ou un lancement en simulateur n'est pas une recette sur iPhone. Pas d'achat de Mac, de compte store ou de service payant implicite.
- Lancement gratuit et **sans publicité**. Évolution envisagée après acquisition d'une audience : offre gratuite avec publicité et possibilité payante de la désactiver.
- Achat définitif ou abonnement : décision reportée en fonction du succès, de l'usage et des coûts réels ; aucun prix, calendrier ni modèle récurrent validé.

## Conséquences architecturales proposées (socle durable, pas dans les spikes)

- Séparer l'identité des droits/capacités, et séparer les droits des moyens de paiement. Prévoir un port de lecture des droits, un modèle d'état explicite (non configuré, inconnu, gratuit, droit acquis, expiré si applicable) et une politique publicitaire centralisée, désactivée par défaut. Ne pas coder les écrans métier en fonction d'un SDK publicitaire ou d'une boutique.
- Les fonctionnalités du lancement restent utilisables gratuitement ; aucune restriction métier premium ajoutée sans nouvelle décision produit. Ne pas ajouter de publicités dans les flux critiques de visite, carte, GPS et journal : recommandation UX à arbitrer avant activation.
- Introduire les interfaces et la composition des capacités au moment de la conception du socle durable (IMP-008/012), sans infrastructure monétaire prématurée. Aucun SDK publicitaire ou de facturation, aucun identifiant publicitaire, consentement publicitaire, tracking, paiement, service récurrent ni appel réseau supplémentaire pendant la phase de lancement gratuit sans publicité.
- Si monétisation validée : adaptateurs distincts Google Play Billing / StoreKit, validation serveur des transactions et droits rattachables au compte APF selon règles des boutiques à vérifier à cette date, restauration, révocation, remboursements et expiration, traitement idempotent, séparation secrets et clients. Les politiques offline et de partage des droits entre plateformes feront l'objet d'un ADR et de tests spécifiques. Ne pas imposer un abonnement ni promettre une transférabilité automatique entre boutiques.
- Activation progressive par capacité/plateforme, avec interrupteur distant et repli sans publicité si configuration ou consentement absent. Définir placements, confidentialité, règles de consentement et de protection des mineurs avant tout SDK. Ne pas conditionner la lecture d'un pack hors connexion à un appel publicitaire.
- Aucune mise en production ni distribution commerciale sans décision propriétaire séparée, analyse coûts/revenus, conformité et vérification des politiques stores contemporaines.

## Statut

Orientation de conception. Pas de nouveau lot de monétisation exécutable ni de changement du gate A. Les choix SDK, achat définitif/abonnement, tarifs, couverture des droits et fournisseurs restent ouverts.
