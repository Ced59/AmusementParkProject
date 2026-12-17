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

## Qualification E2E sous identités restreintes

Les scénarios signés de 100/900 éléments utilisent désormais deux bases Mongo de fixture distinctes, un compte runtime `readWrite` sur sa seule base, un compte approbation `read` sur sa seule base ; les données et approbations sont provisionnées par l'administrateur jetable avant génération. Les buckets de pack sont créés avant mesure. Trois comptes MinIO distincts sont limités à `v1/sha256/*` des deux buckets E2E : writer PUT/GET, lecteur GET, maintenance GET/DELETE (ListBucket/GetBucketLocation nécessaires au client). Le handler utilise le writer, la relecture du manifeste/chunks utilise le lecteur, le cleanup sous fence fictif utilise la maintenance. La clé P-256 et la confiance sont éphémères, aucune clé de production. Les tests ACL négatifs indépendants restent exécutés après les snapshots de génération. Le runtime Mongo garde readWrite sur sa base (inclut catalogue, comme runtime existant) ; l'E2E essentiel n'exerce pas un complete avec médias sous identité restreinte. Résultats à constater sur CI exacte. Le quota bucket n'est toujours pas un plafond disque physique, et les ressources des conteneurs ne constituent pas une mesure VPS ni une preuve de staging avec un vrai parc. Aucun déploiement.

## Limites matérielles de la fixture GitHub hébergée

La fixture exige désormais `RUNNER_ENVIRONMENT=github-hosted` en plus de `GITHUB_ACTIONS=true`. Après compilation des outils, les conteneurs Mongo/MinIO (chacun 1 vCPU, 768 Mio, swap additionnelle interdite) et `dotnet test` partagent les mêmes deux CPU autorisés via cpuset/taskset. Ce n'est pas un plafond mémoire total du processus .NET ni une reproduction de la contention Web du VPS. MinIO écrit dans un sous-répertoire d'un filesystem ext4 dédié, monté en loop sur une image sparse de 2 Gio ; capacité effective contrôlée (1–2 Gio), `df` avant/après, aucune extension ni fallback sur le disque Docker. Le plafond de volume est indépendant du quota bucket et du budget logique 128 Mio ; aucun remplissage volontaire du disque ni preuve de comportement ENOSPC. Arrêt des conteneurs puis démontage, suppression uniquement du répertoire temporaire après démontage réussi. Pas de service facturé ni exécution sur self-hosted/prod. Les résultats restent à constater sur le HEAD exact. La preuve staging d'un vrai parc autorisé, la mémoire totale, la marge physique déploiement et les quotas effectifs en production restent ouverts.

## Liaison de publication et approbation courante

Le pointeur Mongo enregistre atomiquement `projectionSha256` et `approvalStamp` avec le scope, le digest du payload signé et les références d'objets. La source qualifiée fournit les deux empreintes après comparaison de la projection et revalidation avant commit. Les nouveaux commits sans liaison valide sont refusés ; un rejeu identique doit conserver les mêmes empreintes et un ancien pointeur non lié n'est jamais promu à la même séquence. Les documents anciens restent lisibles pour inventaire et rétention (migration additive). La lecture séparée `IOfflinePackCurrentApprovalReader` recontrôle l'approbation indépendante et le pointeur current exact, sans reprojecter le catalogue. Elle refuse absence, retrait, expiration et changement de stamp/hash ; la lecture de génération continue de rejeter les séquences <= highWater. Cette lecture n'est pas une autorisation publique : visibilité, révocation crypto, vérification exhaustive manifeste/chunks, invalidation sur édition, lease et exclusion des lecteurs/writers restent à assurer dans IMP-016. Pas de transaction inter-bases ni garantie d'absence de course à ce stade. Les tests de transition et la fixture E2E vérifient la liaison et le retrait ; nouvelle CI requise. Aucun changement de schéma signé v1, activation ou donnée de production.


## Lecture du pointeur courant pour le pilote (IMP-021 / IMP-016)

Le port IOfflinePackCurrentPublicationReader effectue une seule lecture indexée par scope exact parc/langue/niveau et ne projette que current. Il refuse scope invalide, absence, mismatch du pointeur, données malformées ou liaison d'approbation absente ; jamais de fallback previous implicite. Ne donne ni URL ni droit de lecture. IMP-016 devra encore recontrôler visibilité, approbation indépendante exacte, confiance, intégrité des objets, fence/invalidation et compatibilité. Tests Mongo isolés à qualifier sur CI. Aucun serveur activé, aucun vrai parc qualifié.

## Preuve Windows réelle et Complete CI

Le 9 décembre 2026, le propriétaire a exécuté le harness local V2 sur le HEAD 928f8090da87bb92a3dfda6628c06f83336d8793. Deux exports PARK_DATA_EDITOR réels, Le Fleury et Europa-Park, Essential PASS : 38/207 éléments, 0/21 zones, 65/177 points, transfer 4520/23200 B, expanded 13600/59513 B, enveloppe 3696/3708 B, signature, relecture MinIO, approbation locale distincte, pointeur current, rejeu et retrait PASS. Rapport agrégé et limites : https://github.com/Ced59/AmusementParkProject/pull/1438#issuecomment-7553121110. Pas de qualification Infrastructure/WebAPI intégrale, ni de quota physique ou mesure VPS. Le harness V3 est fourni au propriétaire pour tester Complete à partir d'originaux publics bornés (sans création de variante), clés images reconstituées dans bucket source local et lecteur média dédié ; résultats non encore disponibles. Ne pas traiter la reconstruction comme preuve du stockage source de production, d'une autorisation réelle ou d'une fraîcheur de cache.

La fixture CI ajoute un scénario Complete E2E synthétique : bucket pack distinct, bucket média source séparé, compte e2emedia limité GET sur le source ; writer/reader/maintenance limités aux buckets pack. Le vrai lecteur média sélectionne la variante JPEG 640 existante plutôt que l'original PNG, un plan PDF de fixture et exclut le propriétaire caché. Le handler signe, recontrôle la projection incluant les médias, publie, puis le lecteur vérifie les octets et les crédits signés. Rejeu, retrait de l'approbation et nettoyage sous fence de fixture sont réexercés. Résultats à constater en CI exacte. Aucun changement de source runtime depuis la preuve Windows 928f8090 (uniquement tests/script CI/documentation). Les gates physique, charge représentative, staging, droits et IMP-016 restent ouverts. Fonctionnalité OFF.

## Probe physique isolée après les mesures

Après les E2E et ACL, la CI vérifie que le filesystem MinIO est bien le montage loop dédié, adossé au seul fichier image de 2 Gio de la fixture, et contrôle la marge du disque hôte. Elle réserve des blocs par fallocate hors du répertoire objet jusqu'à 128 Kio libres au maximum, puis envoie un objet aléatoire de 256 Kio dont la taille excède nécessairement l'espace libre mesuré. Le premier essai (48341060551) avait laissé 4 Mio libres pour un petit objet, donc le PUT 200 était légitime et ne prouvait pas la saturation. Le PUT signé corrigé sous identité writer doit recevoir 507/XMinioStorageFull, un GET sous identité lecteur doit conserver les octets antérieurs. Après libération du fichier de réservation, aucun nouvel objet partiel ne doit exister et la même écriture doit réussir. Trap dédié, aucune saturation sur poste utilisateur, VPS ou disque Docker racine. Test physique stockage distinct du test de pointeur/annulation ; résultat à constater en CI exacte, ne constitue ni une preuve de crash du worker ni une charge staging.

## Autorités pilote UTC/retraits (B3, 17 décembre 2026)

Option A (décision propriétaire du 17 décembre 2026) : servies par l'API VPS
existante sur le host public existant, routes
`/api/mobile/pilot-utc/v1` et `/api/mobile/pilot-withdrawals/v1` — abandon de
l'exigence d'hôte différent/sous-domaine pilote, donc aucun vhost edge, DNS,
certificat NPM ni modification `ALLOWED_HOSTS`/`FORWARDED_HEADERS_ALLOWED_HOSTS`.
Clés P-256 distinctes (UTC ≠ retraits ≠ pack), matériel monté OFF par défaut
dans `/run/apf-offline` (`authorities.json`, `utc-signing.der`,
`withdrawals-signing.der`), fail-closed et rate limit applicatif. Protocole
exact, provisionnement, matériel candidat #1445, révocation/rotation et arrêt
d'urgence : `docs/architecture/offline-pack-pilot-authorities-2026-12-17.md`.
Aucune activation sans sauvegarde chiffrée des deux clés et recette physique
du candidat APF Dev.
