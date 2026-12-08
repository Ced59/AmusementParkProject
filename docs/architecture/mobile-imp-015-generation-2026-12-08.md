# IMP-015 — Préconstruction des packs offline

## Première tranche

Réutilisation du contrat IMP-014 sans copie divergente : les sources C# sont compilées dans Application par liens MSBuild et les schémas JSON sont des ressources embarquées. Le Dockerfile copie les seules sources du contrat nécessaires. Pas de dépendance NuGet supplémentaire.

Le générateur applicatif reçoit une projection interne qualifiée, refuse un parc invisible/non exploité, une locale absente ou des droits non confirmés, et n'exporte que les champs du schéma public minimal. Compression gzip Fastest, SHA-256, ETag et tailles réelles, manifeste déterministe vérifié avec le contrat commun ; 4 Kio max avant compression dans cette tranche. Aucune signature de production, aucun worker actif, aucun téléchargement. La fixture est synthétique et ne constitue pas un parc prêt.

## Suite nécessaire avant clôture

- Implémenter la lecture Mongo cohérente et bornée (park/items/zones/AttractionLocations, filtrage public métier, droits et locale attestés, révision cohérente ; pas de fan-out).
- Réutiliser la file durable Mongo existante : workload Heavy, concurrence 1, idempotency key park/revision/locale/tier, quotas d'admission, timeout et retries limités, désactivé par défaut ; aucun job depuis un GET.
- Stockage MinIO privé séparé des images, chunks immuables et vérifiés, signature ECDSA via port protégé, publication conditionnelle du manifeste/pointeur seulement après tous les objets ; ancienne révision conservée. Nettoyage borné et protégé contre les lecteurs et générations en cours.
- Mesures staging CPU/RAM/disque/temps, tests concurrence, interruption, annulation, quota, visibilité, droits et rollback. Aucun téléchargement massif OSM, aucune nouvelle dépense, aucune activation production implicite.
- IMP-016 reste le lot d'exposition readiness/catalogue. MOB-OPS-02 non soldé. Aucun comportement mobile nouveau, donc pas de recette APK pour ce lot backend.
