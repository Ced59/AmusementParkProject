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

## Deuxième tranche : orchestration et stockage

`OfflinePackGenerationJobHandler` implémente le contrat de worker durable existant, Heavy, concurrence 1, timeout 2 minutes, 3 tentatives et délai 30 s à 5 min. La politique est OFF par défaut et le handler n'est pas enregistré en DI. Le payload interne est borné et contient une identité de révision/locale/tier ; le port source doit fournir un snapshot autorisé. Le manifeste signé est relu par le lecteur IMP-014 avec une confiance indépendante, puis les deux objets sont écrits et relus avant tout commit. Une source retirée avant commit, une signature incorrecte, une interruption ou une erreur d'écriture empêchent la publication. Le port publication impose un commit atomique monotone/idempotent ; son implémentation persistante reste à faire.

`MinioOfflinePackObjectStore` est un adaptateur isolé, sans provisionnement ni accès public. Il exige un bucket distinct des images, stocke par SHA-256, réutilise un objet déjà présent après vérification, relit par blocs de 32 Kio et ne fait pas confiance à l'ETag MinIO. Limite provisoire 256 Kio par objet pour le catalogue minimal et l'enveloppe ; à remplacer par staging streaming borné pour les chunks étendus. Pas de suppression ni de configuration de clés. La protection de l'écriture concurrente repose sur le contenu adressé par hash et un bucket réservé à ce writer ; la politique IAM/immutabilité et les tests MinIO restent à qualifier. Les tests de handler utilisent une clé éphémère et des ports simulés, pas une preuve de Mongo/MinIO réel. Restent admission, source réelle, projection étendue, publication persistante et quotas/nettoyage.

## Troisième tranche : pointeur atomique Mongo

Le dépôt `OfflinePackPublicationRepository` conserve un document par parc/locale/tier, index unique natif _id, écriture majority. Le premier commit est un insert ; les suivants utilisent un CAS sur le pointeur courant exact. Le perdant d'une concurrence n'écrase pas une révision plus récente. Le pointeur précédent reste conservé, aucun fichier n'est supprimé. Une tentative identique (même révision, payload et catalogue) conserve l'enveloppe initiale malgré le caractère non déterministe de la signature ECDSA. La transition pure testée refuse rollback, changement de scope, collision de révision et clés objet non adressées par hash. Les identifiants de jobs sont des SHA-256 de l'identité complète pour rester sous la borne 200 caractères du durable worker. Le handler rejette les membres JSON dupliqués/inattendus. Le dépôt n'est pas enregistré et aucun test d'intégration Mongo réel n'a encore été exécuté. La vérification de visibilité courante avant exposition et l'admission/quotas doivent rester des barrières indépendantes : le CAS ne constitue pas une transaction avec le catalogue. Le nettoyage ne peut pas être activé avant inventaire des références/lecteurs et politique de rétention.
