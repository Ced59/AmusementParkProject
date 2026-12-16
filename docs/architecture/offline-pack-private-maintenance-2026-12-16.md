# Maintenance du stockage des packs

Ce changement reste inactif par défaut. Aucun droit de suppression en production n'est accordé par ce document ou par le déploiement. La CI travaille uniquement sur les bases et les buckets éphémères de test. L'activation réelle exige une décision distincte, des droits vérifiés et une marge physique mesurée.

## Ordre et portée

Les sessions de lecture et la maintenance prennent le verrou durable pack-readers-v1, puis generation-v1 dans offlinePackGenerationLocks. Les lecteurs conservent les deux jusqu'à la fin de la réponse. Les générateurs et les mutations du catalogue restent exclus par generation-v1. En cas de contention, la maintenance attend le prochain passage. Aucun TTL ni vol de verrou. Les opérations externes sur les ACL, les autorisations, la configuration ou le versioning exigent l'arrêt et le drainage de tous les acteurs, y compris les anciennes versions de l'API, puis les mêmes verrous dans cet ordre. Aucune URL signée ni lecture directe. Les identités externes ne doivent pas pouvoir modifier les objets.

La configuration montée de génération doit activer explicitement CleanupEnabled et renseigner CleanupAccessKey et CleanupSecretKey pour une identité distincte. Elle doit pouvoir vérifier le versioning, lire les métadonnées et supprimer uniquement les objets de packs adressés par empreinte. Pas de droit en écriture, de modification de configuration ni d'accès aux images. Vérifier les permissions effectives hors application. Le client de lecture privé exige également cette maintenance. Aucun accès ne se déduit de la présence du fichier.

L'autorisation indépendante est un document exact de la collection offlinePackMaintenancePermits dans la base d’approbation en lecture seule. Les cinq chaînes _id (cleanup-v1), runtime (nom de la base opérationnelle), endpoint, bucket et identity (compte de maintenance) lient l'autorisation au déploiement. Les trois booléens exclusiveAccess, noSignedUrls et cleanupApproved doivent être vrais. L'opérateur les établit après audit des identités et des accès, sous exclusion exclusive. Le code ne crée pas cette autorisation. Le contrôle MinIO doit en outre confirmer un bucket sans versioning, ni actif ni suspendu.

## Récupération

Au plus un lot de 16 réservations orphelines par passage de cinq minutes, avec annulation demandée après 30 secondes. Un inventaire incomplet, une permission absente ou un verrou occupé empêchent de lancer la préconstruction de ce passage. Les objets des publications actuelles et des anciennes références encore attachées sont protégés, y compris les empreintes communes à plusieurs parcs. Aucune éviction de publication. Les réservations restent comptées jusqu'à confirmation de l'absence de l'objet. La reprise ordinaire relit l'inventaire au passage suivant.

Après une suppression distante ou une libération Mongo au résultat incertain, generation-v1 reste acquis. Suspendre les processus, vérifier que les opérations sont terminées, réconcilier état MinIO, inventaire et réservations avant toute récupération du verrou par l'opérateur. Une panne peut aussi laisser pack-readers-v1 acquis. Aucune reprise automatique en cas d'incertitude sur une mutation en vol. La limite logique globale ne mesure pas l'espace libre du VPS.
