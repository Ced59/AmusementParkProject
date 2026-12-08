# APF — Runbook de qualification et d'exploitation offline (IMP-015/016)

## État et frontière

Fonctionnalité OFF par défaut. Ce document décrit une procédure à réaliser sur un environnement de staging isolé, non une autorisation de l'activer en production. La CI avec données et clés fictives qualifie l'implémentation, pas les performances du VPS, les permissions réelles, les droits d'un parc ni le service de téléchargement. Aucun provisionnement facturé supplémentaire. Aucune modification du catalogue en dehors du circuit PARK_DATA_EDITOR. Le pack n'est pas publié sur le Web/mobile par le générateur.

## Prévol, hors production

1. Relever SHA, versions Mongo/MinIO/.NET, limites CPU/mémoire/disque, type d'instance et latence réseau ; vérifier que l'environnement et les comptes sont bien séparés de la production. Si ce n'est pas possible, laisser le gate opérationnel ouvert.
2. Préparer un bucket pack privé distinct de celui des images, sans versioning, public ACL ni lifecycle de suppression. Fixer un quota physique compatible avec le budget logique 128 Mio et mesurer la marge du disque. Établir par un test négatif que le compte du générateur ne peut ni supprimer ni modifier les médias sources, ni écrire dans les buckets d'un autre service. Vérifier la séparation des comptes de lecture/écriture et de maintenance. Ne jamais utiliser un compte root dans un environnement partagé.
3. Vérifier que le compte runtime Mongo n'a pas d'écriture sur la base des approbations ; l'identité de lecture indépendante ne doit pas écrire le catalogue ni les publications. Vérifier le refus effectif par tests isolés, sans toucher aux données existantes. Les approbations constituent une décision indépendante, non un effet de l'API de téléchargement.
4. Vérifier l'horloge (NTP, dérive et UTC) et les permissions/montages lecture seule des deux fichiers distincts : clé privée PKCS#8 DER P-256 et registre public. Ne jamais mettre une clé, un token ou une chaîne de connexion dans un log, fichier de preuve ou PR. Qualifier chevauchement de clés, révocation, expiration et absence de rollback du registre. Pas de clé par défaut.
5. Les valeurs d'OfflinePacks:Generation restent absentes ou Enabled=false tant que ces preuves n'existent pas. OperationalPrerequisitesVerified et ClockTrusted sont des attestations d'opérateur, pas des preuves automatiques. Pas de route de création de job depuis une requête publique. La seule admission admise est le service interne borné et approuvé, jamais un insert manuel de job de génération.

## Scénarios de qualification

- CI reproductible : le script tools/ci/test-offline-pack-integration.sh utilise uniquement des conteneurs jetables sur GitHub Actions et les fixtures synthétiques. Les scénarios 100 et 900 attractions exercent la vraie projection Mongo, le handler, la signature, MinIO, le pointeur et la suppression d'un orphelin avec fence de fixture. Les limites de charge du conteneur ne représentent pas celles du VPS.
- Staging isolé : mesurer à vide (baseline) et pendant un pack essentiel d'un petit parc représentatif, un parc plus grand, puis un complete de médias locaux publics dans les plafonds. Utiliser uniquement des données autorisées, une approbation de révision exacte et une identité éphémère ou dédiée staging. Ne pas déclencher de génération en production. Exécuter séquentiellement, au plus une génération à la fois, nombre d'essais explicitement borné, avec budget et seuils d'arrêt préétablis. Ne pas augmenter les plafonds pour faire passer un test.
- Pour chaque exécution, relever état job, temps mur, CPU du processus API et conteneurs Mongo/MinIO, mémoire de base et maximale, espace occupé avant/après, tailles transfer/expanded/enveloppe, nombre d'objets uniques, contention et résultat. Relever le CPU et la latence des opérations Web légères sur la baseline et pendant le test sur staging, pas de test massif en production. Séparer temps de préparation CI de temps de génération ; ne pas confondre working set global du test runner et mémoire incrémentale du builder. Après déploiement d'IMP-016, vérifier HEAD/Range/ETag, absence de job généré par téléchargement et charge représentative d'une journée.
- Annuler une génération après upload partiel, interrompre un writer, retirer une autorisation ou une clé, supprimer un objet de fixture, vérifier que le pointeur actif n'avance jamais et que la révision précédente reste lisible selon la politique courante. Vérifier quotas et replay. Ne pas restaurer une révision révoquée comme active.

## Récupération du mutex après crash

Le document unique offlinePackGenerationLocks / generation-v1 ne s'expire jamais. En cas de blocage :
1. Ne pas voler le verrou, ne pas ajouter un TTL. Fermer l'admission et arrêter tous les anciens processus capables de générer ou nettoyer sur l'environnement concerné ; vérifier leur terminaison et l'absence de requêtes/écritures MinIO encore en vol. Ne pas redémarrer les writers pendant cette procédure.
2. Inspecter en lecture seule le propriétaire exact du mutex, son heure, l'état du job durable, les pointeurs current/previous et les réservations. Si l'état est incertain, conserver le verrou.
3. Avec autorisation opérateur explicite et preuve de quiescence, faire retirer uniquement le document correspondant à l'identifiant et au propriétaire observés par l'identité de maintenance autorisée, avec écriture majority. Jamais de suppression par filtre vide. Conserver une trace de l'owner, de la justification et du résultat, sans secrets. Si aucun document ne correspond, arrêter et réinspecter.
4. Ne pas réinitialiser les compteurs d'admission/stockage. Ne pas supprimer de chunks pour libérer de l'espace sans inventaire complet. Reprendre uniquement le même job par le mécanisme de replay durable prévu et vérifier le pointeur. Si le propriétaire ou l'état n'est plus certain, laisser la fonctionnalité OFF.

## Nettoyage et arrêt

Le nettoyage reste non enregistré en DI. Le futur service public doit prouver l'exclusion des nouveaux lecteurs, le drainage des lecteurs existants et l'expiration de toutes les URLs encore valides, ainsi que l'exclusion des writers externes. Le fence de fixture ne constitue pas cette preuve. Sous fence opérationnel puis mutex global, le planner conserve les deux révisions et tous les objets partagés, traite au plus 16 orphelins par lot et ne libère les réservations qu'après absence confirmée. Aucun nettoyage automatique, TTL, purge de préfixe ou reset d'admission n'est autorisé avant cette qualification.

En cas d'incident : bloquer les nouveaux téléchargements par la policy (IMP-016), désactiver la génération, drainer les opérations, conserver les objets et pointeurs pour diagnostic. Ne pas modifier le journal local ni réactiver un pack retiré. Le rollback API ne nécessite aucune suppression des collections. Une ancienne révision retenue n'est pas automatiquement autorisée à servir.

## Preuves à conserver

SHA/PR, CI, revue authentifiée, résultats exacts, configuration non secrète, mesures et périmètre, anomalies et décision de repli. Statuts séparés : fixture CI / staging / production / recette physique. MOB-OPS-02, BUD et conditions de passage ne sont soldés qu'avec les preuves demandées par la roadmap. Aucun APK pour IMP-015 seul.

## Qualification ACL Mongo isolée (tranche suivante)

Le runner utilise maintenant Mongo avec authentification, un administrateur jetable uniquement pour le provisionnement des fixtures et deux identités distinctes : runtime `readWrite` sur sa base, approbation `read` sur sa propre base. Le test vérifie les accès positifs et les refus explicites code 13 de lecture/écriture croisée, écriture d'approbation par le lecteur et suppression par runtime. Les données de fixture restent intactes. Les mots de passe aléatoires ne sont pas des secrets de production. La preuve reste à constater en CI ; les autres scénarios utilisent encore l'administrateur fixture et ne prouvent pas le parcours E2E sous identité restreinte. MinIO ACL/quota, staging représentatif, approbation réelle et preuves opérationnelles restent ouverts. Aucun déploiement VPS.

## Qualification ACL/quota MinIO isolée (tranche suivante)

Le client officiel `mc` est construit dans le même conteneur Go borné que MinIO, avec la version épinglée `v0.0.0-20250721052808-ee72571936f1` (release du 21 juillet 2025, commit `ee72571936f1`) et vérification via Go checksum DB/métadonnées. Le script de qualification utilise quatre comptes jetables (writer, reader, maintenance, média lecture seule), trois buckets privés, et des requêtes S3 signées ou anonymes strictement loopback. Il exige le code S3 `AccessDenied` pour onze opérations non autorisées, vérifie les octets conservés, puis configure et relit un quota de 1024 octets et exige le refus d’un PUT de 1024 octets. Le scanner MinIO peut avoir du retard ; ce test ne prouve ni le plafond physique disque, ni la concurrence au voisinage du quota. Les probes sont exécutées après les snapshots de génération pour ne pas mélanger les mesures. Les preuves exactes restent à obtenir en CI ; aucun compte ni bucket de production, aucun staging réel ou activation.
