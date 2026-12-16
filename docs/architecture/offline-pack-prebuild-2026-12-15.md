# Préconstruction automatique du pack Essential FR

La tâche de maintenance de l’API existante peut préparer le parc désigné par `OfflinePacks:Generation:PrebuildParkId`. La valeur par défaut est vide. Un identifiant non vide exige une configuration de génération qualifiée, le worker lourd unique, une base d’approbation séparée et la maintenance des réservations active. Un seul identifiant de parc est admis. Le téléphone ne choisit ni révision ni droits.

À chaque passage de maintenance (cinq minutes après le précédent), le service cherche la prochaine révision explicitement approuvée pour ce parc. Une publication déjà à jour ne déclenche aucune projection. Pour une nouvelle révision, le lecteur MongoDB produit la projection bornée et vérifie son empreinte et les droits. L’admission reprend le verrou partagé, relit l’approbation, réserve la capacité et enregistre le job durable idempotent. Les retries du worker, les limites de stockage, la signature, la relecture et la publication restent celles du générateur existant. Une révision en échec terminal exige une nouvelle identité approuvée pour une nouvelle tentative de construction.

La préconstruction ne crée aucune approbation et ne donne aucun droit de servir le résultat. Cette livraison laisse la configuration par défaut inactive. La diffusion en production dépend du contrôle des mutations concurrentes, des autorisations, des retraits, du stockage et de la qualification opérationnelle. Aucun nouveau processus à déployer, aucun téléchargement déclenché par un GET, aucune suppression d’objet dans ce traitement.

## Empreinte avant la première approbation

Dans le contexte de configuration habituel du processus API, la commande locale suivante lit le seul parc demandé. Remplacer la variable par son identifiant public validé.

```sh
dotnet AmusementPark.WebAPI.dll --offline-pack-projection-fr "$PARK_ID"
```

Le processus sort avant l’initialisation des collections, le lancement du serveur HTTP et des tâches de fond. Il utilise le lecteur du générateur deux fois et compare les empreintes des quatre contenus publics. Le délai d’annulation demandé est de 20 secondes. Une réponse de code 0 fournit un document JSON limité à l'identité, aux compteurs et à l'empreinte. Une erreur de paramètres retourne 2 et une projection indisponible ou instable retourne 1. N’ajouter ni URL ni secret aux arguments.

Un point projeté est une paire finie dans les plages latitude/longitude, excluant (0,0) : conformément à la définition de l'audit IMP-002, (0,0) est une coordonnée absente, pas une position. Le lecteur catalogue l'omet comme tout point invalide ou absent (l'élément reste dans la liste, sans point), et le codec de projection refuse toute projection contenant un point (0,0), afin qu'un point faux ne puisse jamais entrer dans une empreinte approuvée. Un seul axe à zéro reste une coordonnée valide.

Le rapport ne signe rien, ne crée aucune révision et n’approuve aucun droit. L’opérateur indépendant doit examiner le périmètre et les droits avant de lier l’empreinte à une nouvelle révision dans le registre d’approbation. Le générateur vérifie à nouveau les données. Deux lectures concordantes ne garantissent pas l’exclusion de tous les rédacteurs.
