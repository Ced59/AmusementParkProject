# Autorités pilote UTC et retraits (IMP-021, B3)

Décision propriétaire du 17 décembre 2026, option A (simplification du
lot B3 le même jour) : les deux autorités pilote sont servies par l'API VPS
existante, sur le host public existant `amusement-parks.fun`, sous
`/api/mobile/pilot-utc/v1` et `/api/mobile/pilot-withdrawals/v1`. L'exigence
initiale d'un hôte différent / sous-domaine pilote (`pilot.…`, vhost edge,
DNS et proxy host NPM dédiés) est abandonnée : aucun vhost, aucun DNS,
aucun certificat ni aucune modification `ALLOWED_HOSTS` /
`FORWARDED_HEADERS_ALLOWED_HOSTS` ne sont requis, le host principal y
figurant déjà. C'est un compromis d'exploitation assumé : l'indépendance
d'infrastructure et d'hôte vis-à-vis de l'API pack n'est pas prouvée, et le
client mobile n'exige plus un host différent de celui du pack. En revanche
les clés P-256 restent strictement distinctes (UTC ≠ retraits ≠ pack,
keyIds et SPKI différents, vérifiés au provisionnement et par la
validation) : c'est cette séparation cryptographique, plus le fail-closed
OFF par défaut et le rate limit, qui porte la garantie pilote.

## Protocole (exact, côté client #1445)

- `GET https://amusement-parks.fun/api/mobile/pilot-utc/v1?nonce=<43 base64url, 32 octets>`
- `GET https://amusement-parks.fun/api/mobile/pilot-withdrawals/v1?nonce=...`
- Réponse 200, `Content-Type: application/json` exact, `Cache-Control: no-store`,
  enveloppe stricte `{"payloadBase64Url":"...","signatureBase64Url":"..."}`
  (signature ES256 P1363, 64 octets). Aucun autre paramètre accepté.
- Payload UTC, lignes LF + LF final : `APF-PILOT-UTC-V1`, nonce,
  earliest, latest (forme Instant canonique `Z`, écart ≤ 1000 ms ; le serveur
  signe earliest = latest à la milliseconde).
- Payload retraits : `APF-PILOT-WITHDRAWALS-V1`, nonce, parkId, `fr`,
  `essential`, sequence > 0, issued, expires (≤ 15 min, secondes entières),
  puis revisionIds révoqués triés strictement, ≤ 128.
- Rate limit applicatif : 30 requêtes/minute/IP (policy `pilot-authorities`).

## Serveur, fail-closed OFF par défaut

- Matériel monté ro dans `/run/apf-offline` (volume `offline_pack_config`,
  déjà monté sur la seule API) : `utc-signing.der`, `withdrawals-signing.der`
  (PKCS#8 DER P-256 distinctes) et `authorities.json` strict
  (`Enabled`, `ParkId`, `AppVersion`, `UtcKeyId`, `WithdrawalsKeyId`,
  `UtcSpkiBase64Url`, `WithdrawalsSpkiBase64Url`, `WithdrawalSequence`,
  `RevokedRevisionIds`). Propriétés inconnues/dupliquées refusées au démarrage.
- `authorities.json` absent ou `Enabled=false` : les deux routes répondent
  404 `no-store`. Fichier présent mais invalide, ou clé absente : l'API ne
  démarre pas (fail-closed, comme le matériel de génération).
- À chaque signature, la clé privée relue doit correspondre au SPKI épinglé
  dans `authorities.json` ; clés UTC/retraits/pack distinctes exigées au
  provisionnement et par la validation (keyIds et SPKI différents).
- Aucun changement d'edge, d'env ou de workflow : les deux routes suivent le
  chemin existant du host principal (NPM → edge → front, qui retire `/api`
  comme pour `mobile/offline-packs`), et `amusement-parks.fun` est déjà dans
  `ALLOWED_HOSTS` et `FORWARDED_HEADERS_ALLOWED_HOSTS`. Le vhost pilote, la
  dérivation `pilot.<PUBLIC_DOMAIN>` dans `write-production-env.sh` /
  `validate-production-env.sh` et le test env associé de la première version
  du lot ont été retirés par la simplification option A.

## Provisionnement opérateur (VPS, décision Cedric)

Script hors dépôt : `apf-pilot-authorities-provision.sh` (copie opérateur).
Il génère les deux clés sur le VPS sans jamais les afficher, installe le
matériel OFF (400, 999:999), redémarre l'API, prouve 404, puis affiche le
matériel public : SPKI, documents d'autorité exacts
(`apf-dev-pilot-utc-authority-v1`, `apf-dev-pilot-withdrawals-v1`, endpoint
`https://amusement-parks.fun/api` (même endpoint que le pack, clés distinctes), keyId, `spkiBase64Url` 122
caractères, `appVersion`, + scope parkId/fr/essential pour les retraits),
leurs pins SHA-256, et si `trust.json` est dans le volume, le document de
configuration `apf-dev-pilot-v1` (endpoint pack
`https://amusement-parks.fun/api`, `registrySha256` = SHA-256 des octets
exacts de `trust.json`) et son pin. `--enable` bascule `Enabled=true`,
redémarre et prouve 200 + en-têtes dans le conteneur.

Ordre opérateur : 1) déployer ce lot (OFF) ; 2) script de provisionnement
(OFF) + sauvegarde chiffrée hors VPS incluant les deux nouvelles clés ;
3) matériel candidat #1445 (ci-dessous), revue, build APF Dev ;
4) `--enable`, probes publiques sur
`https://amusement-parks.fun/api/mobile/pilot-utc/v1` et
`…/pilot-withdrawals/v1`, recette physique. Aucune étape DNS/NPM.

## Matériel candidat #1445

`DevPilotProvisioning.Material(configuration, configurationPin, registry,
utcAuthority, utcAuthorityPin, withdrawalAuthority, withdrawalAuthorityPin)` :

- `configuration` / `configurationPin` : octets exacts du document
  `apf-dev-pilot-v1` émis par le script et son SHA-256 hexadécimal.
- `registry` : octets exacts de `trust.json` récupérés du volume (public ;
  son SHA-256 doit égaler `registrySha256` de la configuration). Ne jamais
  le régénérer ni le reformater.
- `utcAuthority` / pin, `withdrawalAuthority` / pin : documents émis par le
  script et leurs SHA-256.
- Encodage dans le code candidat : tableaux d'octets ou base64 décodés à la
  compilation, sans reformater le JSON (le pin porte sur les octets exacts).
  Aucune clé privée, jamais.

## Retraits, rotation, arrêt

- Révoquer une révision : ajouter son revisionId (trié, ≤ 128) à
  `RevokedRevisionIds`, incrémenter `WithdrawalSequence`, réinstaller
  `authorities.json` (400, 999:999), redémarrer l'API, vérifier 200 et la
  séquence. La séquence ne doit jamais reculer pour un même matériel candidat.
- Rotation de clé : nouveau keyId, nouvelle paire, nouveau document
  d'autorité + pin, nouveau matériel candidat et nouveau build ; l'ancienne
  clé est retirée du volume après bascule. Compromission : `Enabled=false`
  immédiat (404), puis rotation complète.
- Arrêt d'urgence : `Enabled=false` + redémarrage de l'API (404 sur les deux
  routes). Le client échoue alors fermé (pas de fallback horloge/retraits).

## Limites connues

- Même VPS et même host que l'API pack (décision option A ci-dessus) ;
  l'heure signée vaut celle du VPS (NTP exigé au provisionnement, à
  surveiller). Une compromission du host ou de l'API expose les deux
  autorités : seules la distinction des clés et la révocation/rotation
  limitent le rayon d'action.
- Aucune ligne de workflow à déposer : la simplification retire le test
  deploy env pilote, donc aucun fichier `.github/workflows/` n'est touché
  par ce lot.
