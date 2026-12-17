# Déploiement production AmusementPark

Cette configuration est prévue pour un VPS qui possède déjà Nginx Proxy Manager.

## Exposition réseau prévue

- Nginx Proxy Manager expose publiquement `https://amusement-parks.fun`.
- Le Nginx edge est publié uniquement sur `127.0.0.1:${PUBLIC_HTTP_PORT:-18080}` ; le container SSR reste sur le réseau Docker privé.
- L'API filtre les en-têtes `Host` via `AllowedHosts`, injecté par la variable `ALLOWED_HOSTS`.
- L'API n'a aucun port public : elle est appelée par le front via `/api`.
- MongoDB n'a aucun port public.
- MinIO est lié à `127.0.0.1` seulement, pour accès par SSH tunnel ou par une règle NPM protégée si nécessaire.

## Configuration Nginx Proxy Manager

Créer un Proxy Host :

- Domain Name : `amusement-parks.fun` et éventuellement `www.amusement-parks.fun`.
- Scheme : `http`.
- Forward Hostname / IP : `127.0.0.1`.
- Forward Port : `18080` ou la valeur de `PUBLIC_HTTP_PORT`.
- Activer Websockets.
- Activer SSL + Force SSL + HTTP/2.
- Vérifier que toute requête `http://` est redirigée en `https://` avant ouverture publique.

Dans l'onglet **Advanced** du Proxy Host, ajouter :

```nginx
# Compression des ressources publiques textuelles au proxy externe.
gzip on;
gzip_vary on;
gzip_min_length 1024;
gzip_comp_level 4;
gzip_proxied any;
gzip_types text/css application/javascript text/javascript image/svg+xml application/xml text/xml;

location ^~ /assets/i18n/ {
  gzip_types application/json;
  add_header Strict-Transport-Security $hsts_header always;
  proxy_set_header Upgrade $http_upgrade;
  proxy_set_header Connection $http_connection;
  proxy_http_version 1.1;
  include conf.d/include/proxy.conf;
}

client_max_body_size 1m;

location = /api/park-data-editor/official-map-files {
  client_max_body_size 26m;
  proxy_request_buffering off;
  add_header Strict-Transport-Security $hsts_header always;
  proxy_set_header Upgrade $http_upgrade;
  proxy_set_header Connection $http_connection;
  proxy_http_version 1.1;
  include conf.d/include/proxy.conf;
}
```

La limite haute reste ainsi réservée à l'import des plans officiels : elle permet de transmettre un fichier de 25 Mio avec son enveloppe multipart, tandis que les autres routes restent limitées à 1 Mio sur ce Proxy Host. Le corps est transmis en flux pour que l'API puisse appliquer l'authentification et la limitation d'opérations sans que chaque proxy mette d'abord tout le fichier en tampon. L'API conserve sa validation stricte à 25 Mio pour le contenu du fichier.

NPM compresse le HTML par défaut, mais les types JavaScript, CSS et XML doivent être déclarés explicitement. Ces directives sont limitées au Proxy Host applicatif ; `Vary: Accept-Encoding` préserve les clients qui demandent une réponse non compressée. Vérifier les requêtes GET publiques avec `Accept-Encoding: gzip`, puis comparer le contenu décompressé à la réponse `Accept-Encoding: identity`. La configuration du NPM externe doit rester enregistrée dans son onglet Advanced, en plus du fichier Nginx généré.

La compression JSON est réservée aux traductions publiques sous `/assets/i18n/`. Leur cache conserve la revalidation décidée par l’origine. Les réponses JSON de l’API gardent leur politique existante.

Ne crée pas de Proxy Host public pour l'API. L'API passe par `https://amusement-parks.fun/api`.

## Verrouillage AllowedHosts

La production ne doit pas utiliser `AllowedHosts=*`. Le déploiement injecte :

```bash
ALLOWED_HOSTS=amusement-parks.fun;www.amusement-parks.fun;localhost;127.0.0.1;api;amusementpark-api
```

- `amusement-parks.fun` et `www.amusement-parks.fun` couvrent les domaines publics.
- `localhost` et `127.0.0.1` couvrent les healthchecks internes.
- `api` conserve la compatibilité avec la configuration initiale. Le déploiement transactionnel fixe le front canonique sur `amusementpark-api`, et chaque front candidat sur le nom unique de son API.
- `amusementpark-api` couvre l’origine exacte de la paire canonique ; le coordinateur l’ajoute aussi lorsqu’une liste personnalisée l’omet, et ajoute uniquement le nom propre de chaque candidat à son API.

Le script `write-production-env.sh` réinjecte automatiquement le host de `FRONT_SSR_API_INTERNAL_URL` ainsi que `localhost`/`127.0.0.1` dans `ALLOWED_HOSTS` si une variable GitHub personnalisée les oublie. Cela évite les boucles de `400 Invalid Hostname` pendant le SSR tout en gardant l'API privée derrière le réseau Docker.

Toute autre valeur de `Host` doit être rejetée en production.


## Durcissement Forwarded Headers

L'API accepte les en-têtes `X-Forwarded-*` uniquement depuis les proxys et réseaux explicitement configurés.

Variables recommandées pour le déploiement Docker actuel :

```bash
NPM_DOCKER_NETWORK_NAME=nginx-proxy-network
BACKEND_PRIVATE_SUBNET=172.30.31.0/24
FORWARDED_HEADERS_KNOWN_NETWORKS=172.30.31.0/24;172.19.0.0/16
FORWARDED_HEADERS_ALLOWED_HOSTS=amusement-parks.fun;www.amusement-parks.fun;localhost;127.0.0.1
FORWARDED_HEADERS_FORWARD_LIMIT=2
```

La valeur doit contenir le réseau privé du front et celui de Nginx Proxy Manager, séparés par `;`, afin que l'API puisse remonter toute la chaîne jusqu'à l'adresse cliente.


## CSP Report-Only M18.4

Le front sert une `Content-Security-Policy-Report-Only` sur les pages et assets publics. Depuis M20, ce header est émis par le serveur Angular SSR Node plutôt que par le Nginx statique historique. Elle ne bloque rien pour le moment : elle sert à détecter les chargements qui seraient refusés au futur passage en mode enforce.

Les rapports navigateur sont envoyés vers :

```bash
/api/security/csp-report
```

Puis proxifiés vers l'API interne :

```bash
/security/csp-report
```

Variables API disponibles :

```bash
CSP_ENABLED=true
CSP_REPORT_ONLY=false
CSP_REPORT_URI=/security/csp-report
```

Pour tester localement le vrai header front, utiliser le container SSR plutôt que `ng serve`, puis vérifier :

```bash
curl -I -H "Host: amusement-parks.fun" -H "X-Forwarded-Proto: https" http://127.0.0.1:${PUBLIC_HTTP_PORT:-18080}/
```

La réponse doit contenir `Content-Security-Policy`.

La CSP est appliquée en mode bloquant par défaut. Le retour temporaire en observation
reste possible avec `CSP_REPORT_ONLY=true` si une régression est détectée. Les sources
inline des styles restent provisoirement autorisées pour Angular et les intégrations
tierces. Les pages HTML Angular utilisent un nonce de script aléatoire de 192 bits
par réponse avec `strict-dynamic`, sans autoriser globalement les scripts inline.
Le HTML conservé dans le cache SSR interne contient uniquement un marqueur : son
remplacement est effectué lors de l'envoi, avant le calcul de `Content-Length`.
Ces réponses portent `Cache-Control: private, no-store, max-age=0` pour empêcher
qu'un cache HTTP partagé réutilise le nonce. Les documents antérieurs sans marqueur
conservent leur politique existante jusqu'à leur renouvellement. Les en-têtes des
documents techniques XML et texte restent adaptés à leur type.

Le front émet également `Cross-Origin-Opener-Policy: same-origin-allow-popups`,
compatible avec les fenêtres d'authentification Google.

## Rate limiting auth M18.6

Le quota global IP reste actif, mais les endpoints d'authentification publics ont désormais des limites dédiées :

```bash
AUTH_RATE_LIMIT_LOGIN_LIMIT=5
AUTH_RATE_LIMIT_LOGIN_WINDOW_SECONDS=60
AUTH_RATE_LIMIT_EXTERNAL_LOGIN_LIMIT=10
AUTH_RATE_LIMIT_EXTERNAL_LOGIN_WINDOW_SECONDS=60
AUTH_RATE_LIMIT_REFRESH_TOKEN_LIMIT=30
AUTH_RATE_LIMIT_REFRESH_TOKEN_WINDOW_SECONDS=60
AUTH_RATE_LIMIT_REGISTRATION_LIMIT=5
AUTH_RATE_LIMIT_REGISTRATION_WINDOW_SECONDS=900
AUTH_RATE_LIMIT_EMAIL_CHALLENGE_LIMIT=3
AUTH_RATE_LIMIT_EMAIL_CHALLENGE_WINDOW_SECONDS=900
AUTH_RATE_LIMIT_PASSWORD_RESET_LIMIT=5
AUTH_RATE_LIMIT_PASSWORD_RESET_WINDOW_SECONDS=900
```

Ces limites ciblent login, OAuth externe, refresh-token, inscription, confirmation/renvoi email, forgot-password et reset-password. Elles s'appliquent par IP après traitement sécurisé des `ForwardedHeaders`.

## Secrets GitHub Actions nécessaires

### Accès VPS

- `VPS_HOST`
- `VPS_SSH_USER`
- `VPS_SSH_PRIVATE_KEY`
- `VPS_SSH_PORT` optionnel, défaut `22`
- `VPS_DEPLOY_PATH` optionnel, défaut `/opt/amusementpark`

### Secrets applicatifs prod

- `PROD_MONGO_ROOT_USERNAME`
- `PROD_MONGO_ROOT_PASSWORD`
- `PROD_MONGO_APP_USERNAME`
- `PROD_MONGO_APP_PASSWORD`
- `PROD_MONGO_DATABASE_NAME` optionnel, défaut `AmusementPark`
- `PROD_MINIO_ROOT_USER`
- `PROD_MINIO_ROOT_PASSWORD`
- `PROD_MINIO_BUCKET` optionnel, défaut `amusement-park-images`
- `PROD_JWT_KEY`
- `PROD_JWT_ISSUER`
- `PROD_JWT_AUDIENCE`
- `PROD_TRIP_FINGERPRINT_CURRENT_KEY` : 32 octets aléatoires minimum encodés en Base64, distincts du JWT
- `PROD_TRIP_FINGERPRINT_PREVIOUS_KEYS` optionnel : anciennes clés sous la forme `version=base64;version=base64`
- `PROD_TRIP_FINGERPRINT_CURRENT_VERSION` optionnel, défaut `v1`
- `PROD_GOOGLE_CLIENT_ID`
- `PROD_GOOGLE_CLIENT_SECRET`
- `PROD_GOOGLE_REDIRECT_URI`
- `PROD_FACEBOOK_APP_ID`
- `PROD_FACEBOOK_APP_SECRET`

### Email prod

- `PROD_EMAIL_MODE` : `Smtp` en production ; `Console` uniquement pour un test volontaire sans vrais utilisateurs
- `PROD_EMAIL_HOST`
- `PROD_EMAIL_PORT`
- `PROD_EMAIL_USE_SSL`
- `PROD_EMAIL_USE_STARTTLS`
- `PROD_EMAIL_USERNAME`
- `PROD_EMAIL_PASSWORD`
- `PROD_EMAIL_FROM_ADDRESS`
- `PROD_EMAIL_FROM_NAME`
- `PROD_EMAIL_NOTIFICATION_ADMIN_ADDRESS`
- `PROD_EMAIL_CONTACT_ADDRESS`
- `PROD_EMAIL_CONTACT_NOTIFICATIONS_ENABLED`
- `PROD_EMAIL_WEATHER_NOTIFICATIONS_ENABLED`

En production, le déploiement utilise `Smtp` par défaut si `PROD_EMAIL_MODE` n'est pas renseignée. Le mode `Console` journalise le contenu des emails applicatifs et ne doit pas être utilisé avec de vrais utilisateurs.

### Variable GitHub obligatoire : clé d'hôte SSH épinglée

- `VPS_SSH_HOST_KEY` : ligne(s) publique(s) `known_hosts` du VPS, une par type de clé accepté. Le déploiement ne fait plus de `ssh-keyscan` (point de rupture intermittent et confiance aveugle en ce qui répond) : il écrit cette variable dans `known_hosts`, la valide (hôte conforme à `VPS_HOST` et au port, type de clé supporté, base64, fichier analysable par `ssh-keygen -lf`) et échoue fermé si elle est absente ou incohérente. Les connexions `ssh`/`scp` utilisent `StrictHostKeyChecking=yes` avec ce seul fichier.
- Valeur à relever sur le VPS, en root, pour le port 22 (adapter l'hôte si `VPS_HOST` n'est pas l'IP) :

  ```bash
  awk '{print "185.158.107.198", $1, $2}' /etc/ssh/ssh_host_ed25519_key.pub
  ssh-keygen -lf /etc/ssh/ssh_host_ed25519_key.pub
  ```

  Pour un port différent de 22, le premier champ doit être `[hôte]:port`. La valeur est publique : variable de dépôt, pas un secret.
- Où la poser : GitHub → dépôt → Settings → Secrets and variables → Actions → onglet **Variables** → New repository variable → nom `VPS_SSH_HOST_KEY`, valeur = la ligne complète. À poser **avant** le merge du workflow qui l'exige, sinon le premier déploiement échoue fermé au step `Configure SSH`.
- Rotation de la clé d'hôte (réinstallation VPS, compromission suspectée) : générer la nouvelle clé sur le VPS, relever la nouvelle ligne publique comme ci-dessus, remplacer la variable, puis relancer le déploiement. Pendant la fenêtre entre rotation serveur et mise à jour de la variable, les déploiements échouent fermé — c'est voulu. Ne jamais revenir à `ssh-keyscan` ni à `StrictHostKeyChecking=no` pour « débloquer ».

### Variables GitHub optionnelles

- `PUBLIC_BASE_URL`, défaut `https://amusement-parks.fun`
- `PUBLIC_DOMAIN`, défaut `amusement-parks.fun`
- `ALLOWED_HOSTS`, défaut pipeline : `amusement-parks.fun;www.amusement-parks.fun;localhost;127.0.0.1;api;amusementpark-api`. Le host de `FRONT_SSR_API_INTERNAL_URL`, `localhost` et `127.0.0.1` sont ajoutés automatiquement au fichier généré si nécessaire.
- `FRONT_SSR_API_INTERNAL_URL`, défaut généré `http://api:8080` ; le coordinateur remplace cette valeur dans chaque conteneur par le nom exact de son API, sans modifier les URL publiques.
- `SSR_INTERNAL_BASE_URL`, défaut `http://amusementpark-edge:4000` : les callbacks et statistiques internes suivent le front sélectionné. Une autre cible bloque le déploiement transactionnel.
- `SSR_TECHNICAL_STATS_RETENTION_DAYS`, défaut `100`, ajustable ensuite depuis le panel admin des stats techniques.
- `SSR_TECHNICAL_STATS_FLUSH_INTERVAL_SECONDS`, défaut `60`.
- `DEPLOY_ZERO_DOWNTIME_ENABLED`, défaut `true`. Le chemin transactionnel n’accepte pas `false` et ne retombe pas sur un démarrage global en cas d’échec. Voir le [protocole, la reprise et les limites](../docs/deploy/transactional-app-deployment.md).
- `SSR_WARMUP_CONTINUOUS_ENABLED`, défaut `false`, relance périodiquement un warmup borné par verrou.
- `OFFLINE_PACK_SOURCE_FENCE_ENABLED`, défaut `false` : branche `MongoDB__OfflinePackSourceFenceEnabled` dans le service API. Ne passer à `true` que lorsque l'état de contrôle du fence catalogue est initialisé et que le service des packs offline est activé selon le runbook ; l'activer sans état initialisé rend les mutations catalogue protégées indisponibles. Le `.env` de production étant régénéré à chaque déploiement, l'activation durable passe par la variable d'environnement du workflow de déploiement, pas par une édition manuelle du `.env` sur le VPS.
- `SSR_WARMUP_CONTINUOUS_INTERVAL_SECONDS`, défaut `21600` entre deux cycles terminés.
- `SSR_WARMUP_CONTINUOUS_RETRY_SECONDS`, défaut `300` après un échec ou un verrou de cycle occupé.
- `SSR_WARMUP_ARTIFACT_RETENTION_DAYS`, défaut `7`, supprime les journaux et rapports horodatés plus anciens.
- `SSR_WARMUP_BOT_VALIDATION_MAX_URLS`, défaut `250`, échantillonne régulièrement toute la sélection réchauffée pour la validation robot.
- `SSR_WARMUP_MAX_LOAD_PER_CPU`, défaut `0.75`, suspend les nouvelles requêtes du warmup quand la charge par CPU dépasse ce seuil sans réduire la sélection SEO.
- `SSR_WARMUP_PRESSURE_PAUSE_SECONDS`, défaut `5`, définit la pause entre deux contrôles de charge. Le warmup reprend automatiquement dès que le VPS retrouve de la marge.
- `PUBLIC_HTTP_PORT`, défaut `18080`
- `MINIO_API_PORT`, défaut `19000`
- `MINIO_CONSOLE_PORT`, défaut `19001`
- `MINIO_IMAGE`, pour changer l'image MinIO sans modifier le compose
- `CSP_ENABLED`, défaut `true`
- `CSP_REPORT_ONLY`, défaut `false` (mode bloquant)
- `CSP_REPORT_URI`, défaut `/security/csp-report`
- `AUTH_RATE_LIMIT_LOGIN_LIMIT`, défaut `5`
- `AUTH_RATE_LIMIT_LOGIN_WINDOW_SECONDS`, défaut `60`
- `AUTH_RATE_LIMIT_EXTERNAL_LOGIN_LIMIT`, défaut `10`
- `AUTH_RATE_LIMIT_EXTERNAL_LOGIN_WINDOW_SECONDS`, défaut `60`
- `AUTH_RATE_LIMIT_REFRESH_TOKEN_LIMIT`, défaut `30`
- `AUTH_RATE_LIMIT_REFRESH_TOKEN_WINDOW_SECONDS`, défaut `60`
- `AUTH_RATE_LIMIT_REGISTRATION_LIMIT`, défaut `5`
- `AUTH_RATE_LIMIT_REGISTRATION_WINDOW_SECONDS`, défaut `900`
- `AUTH_RATE_LIMIT_EMAIL_CHALLENGE_LIMIT`, défaut `3`
- `AUTH_RATE_LIMIT_EMAIL_CHALLENGE_WINDOW_SECONDS`, défaut `900`
- `AUTH_RATE_LIMIT_PASSWORD_RESET_LIMIT`, défaut `5`
- `AUTH_RATE_LIMIT_PASSWORD_RESET_WINDOW_SECONDS`, défaut `900`

## Déclenchement

Le workflow `.github/workflows/production.yml` lance :

1. build backend ;
2. tests backend si un projet `*Tests.csproj` existe ;
3. tests frontend en Chrome Headless ;
4. build frontend production ;
5. build et push des images immuables sur GHCR ;
6. déploiement VPS uniquement sur `push` vers `master`.

Les pull requests vers `master` lancent la CI, mais ne déploient pas.

## Accès MinIO privé

Depuis ta machine :

```bash
ssh -L 19001:127.0.0.1:19001 <user>@<vps>
```

Puis ouvrir `http://127.0.0.1:19001`.

## Sauvegarde MongoDB

Sur le VPS, dans le dossier de déploiement :

```bash
./scripts/backup-mongo.sh
```

Une sauvegarde valide de moins de 24 heures est réutilisée lors des déploiements
ordinaires. Le timer systemd `amusementpark-mongodb-backup.timer`, installé à chaque
déploiement réussi, vérifie toutes les heures si une nouvelle copie est nécessaire.
Cela donne une sauvegarde environ toutes les 24 à 25 heures, même sans déploiement.
La maintenance explicite de MongoDB force toujours une sauvegarde fraîche ; une
copie manuelle immédiate utilise `./scripts/backup-mongo.sh --force`.

Les variables GitHub suivantes sont reportées dans le `.env` de production :

| Variable | Défaut | Effet |
| --- | --- | --- |
| `BACKUP_SCHEDULE_ENABLED` | `true` | Active le timer indépendant des déploiements. |
| `BACKUP_INTERVAL_HOURS` | `24` | Délai minimum entre deux copies ordinaires. |
| `BACKUP_RETENTION_COUNT` | `14` | Nombre maximum de copies. |
| `BACKUP_MAX_TOTAL_MIB` | `8192` | Plafond total de 8 Gio. |
| `BACKUP_MIN_RETAINED` | `3` | Copies les plus récentes protégées de la purge. |

La purge supprime les plus anciennes copies jusqu'au respect des deux plafonds,
après création réussie ou réutilisation d'une archive valide. Si les trois copies
protégées dépassent à elles seules le budget, elles sont conservées avec un warning
dans le journal. Les autres dossiers de sauvegarde et les fichiers étrangers ne
sont jamais concernés. Une archive partielle est supprimée en cas d'échec et ne
déclenche aucune purge. L'intégrité gzip est vérifiée avant publication atomique ;
la dernière validation est mémorisée avec la signature du fichier pour éviter de
relire la même archive à chaque déploiement.

Le job planifié partage le verrou de déploiement : il attend la fin d'une installation
et ne concurrence pas une autre sauvegarde. Pour examiner la configuration :

```bash
systemctl list-timers amusementpark-mongodb-backup.timer
journalctl -u amusementpark-mongodb-backup.service -n 30
```


## Note MinIO

L'application crée le bucket applicatif au premier usage si celui-ci n'existe pas encore. Le service MinIO reste donc privé et ne nécessite pas de bootstrap public.

## M18.9 — Scans dépendances CI

Le workflow `.github/workflows/production.yml` contient maintenant un job `dependency-security` lancé avec les builds.

Il archive un artefact `dependency-security-reports` contenant :

- `dotnet-vulnerable.txt` pour les vulnérabilités .NET directes et transitives ;
- `npm-audit.json` et `npm-audit.txt` pour les vulnérabilités npm `moderate` et supérieures ;
- `npm-audit-signatures.txt` pour la vérification des signatures npm en best-effort.

Ce premier palier émet des warnings sans bloquer automatiquement le déploiement au premier rapport. Une fois les rapports stabilisés, le seuil pourra devenir bloquant pour `high`/`critical`.

## M18.10 — CORS et secrets production

La configuration CORS prod est volontairement restrictive :

```bash
PUBLIC_BASE_URL=https://amusement-parks.fun
PUBLIC_WWW_BASE_URL=https://www.amusement-parks.fun
```

Ces deux origins sont injectées dans l'API via `Cors__AllowedOriginsCsv`. Ce format volontairement plat évite les effets de fusion des tableaux de configuration .NET entre `appsettings.json` et variables d'environnement.

Règles backend :

- aucune origine wildcard si `Cors__AllowCredentials=true` ;
- aucune origine `localhost` hors environnement `Development` ;
- aucune origine avec path, query string ou fragment ;
- pas de fallback automatique vers `http://localhost:4200` en production.

Le script suivant valide le `.env` avant redémarrage :

```bash
./scripts/validate-production-env.sh .env
```

Il est exécuté deux fois :

1. dans GitHub Actions, juste après génération du `.env` ;
2. sur le VPS via `deploy.sh`, avant `docker compose pull/up`.

Il refuse notamment les placeholders, les secrets manquants, `AllowedHosts=*`, les URLs publiques non HTTPS, les clés JWT trop courtes, et les paramètres Google OAuth absents.


## Note `.env` robuste

Les scripts de déploiement ne font plus de `source .env` direct. Ils passent par `deploy/scripts/env-loader.sh`, afin que des valeurs contenant des `;`, des espaces ou certains caractères de secrets ne soient pas interprétées comme du code Bash.

## M19 — SEO technique public

L'API reste l'unique générateur des documents SEO. Le serveur Angular SSR les publie sous forme de snapshot validé dans un volume persistant, puis le Nginx edge les sert directement :

- `GET /robots.txt` -> snapshot statique, avec repli SSR/API avant la première publication
- `GET /sitemap.xml` -> snapshot statique, avec repli SSR/API avant la première publication
- `GET /*.xml` -> sections du snapshot statique, avec repli SSR/API si le fichier est absent

Le remplacement du snapshot est atomique et conserve la version précédente pendant la bascule. Nginx fournit `ETag`, `Last-Modified`, les réponses conditionnelles `304` et un cache navigateur de dix minutes sans solliciter Node, l'API ou MongoDB.
L'edge démarre indépendamment du SSR et de l'API : après un redémarrage du VPS, le dernier snapshot valide reste donc disponible même si la pile applicative met plus longtemps à revenir.

La variable `PUBLIC_BASE_URL` alimente aussi `Seo__PublicBaseUrl`, utilisée pour produire les URLs absolues du sitemap et la directive `Sitemap:` de `robots.txt`. En production, cette valeur doit rester une origin racine en `https://` : elle sert aussi de référence SEO pour éviter des canonical/hreflang/sitemap en `http://`.

Variables optionnelles :

```env
SEO_DEFAULT_LANGUAGE=en
SEO_MAX_DYNAMIC_URLS_PER_TYPE=50
```

## M20 — Front Angular SSR derrière Nginx Proxy Manager

Le container front n'est plus un Nginx statique : il lance maintenant le serveur Angular SSR Node sur le port interne `4000`.

Nginx Proxy Manager conserve la même cible côté VPS :

```txt
Forward Hostname / IP : 127.0.0.1
Forward Port          : 18080 ou PUBLIC_HTTP_PORT
```

Le mapping Docker publie désormais :

```txt
127.0.0.1:${PUBLIC_HTTP_PORT:-18080} -> Nginx edge:4000 -> front SSR:4000
```

Le Nginx edge sert les documents SEO statiques et relaie le reste au serveur SSR. Le serveur SSR relaie ensuite :

```txt
/api/*       -> API interne Docker
/robots.txt  -> API interne Docker (repli uniquement)
/sitemap.xml -> API interne Docker (repli uniquement)
/sitemaps/*  -> API interne Docker (repli uniquement)
```

Variable disponible si le nom du service API change :

```bash
FRONT_SSR_API_INTERNAL_URL=http://api:8080
```

Le host de cette URL interne (`api` par défaut) doit aussi être présent dans `ALLOWED_HOSTS`, sinon l'API ASP.NET Core renvoie des `400 Invalid Hostname` pendant le rendu SSR. Le script de génération prod l'ajoute automatiquement au fichier `deploy/.env`, mais la validation continue de bloquer un fichier `.env` manuel incohérent.

Les routes publiques sont rendues côté serveur. Les routes admin/profil/auth sensibles restent en rendu client et en `noindex`.

Pour valider le rendu initial :

```bash
curl -i http://127.0.0.1:${PUBLIC_HTTP_PORT:-18080}/en/parks
curl -i http://127.0.0.1:${PUBLIC_HTTP_PORT:-18080}/sitemap.xml
curl -i http://127.0.0.1:${PUBLIC_HTTP_PORT:-18080}/api/health
```

Un stack local proche production est disponible dans `deploy/local` et documenté dans `docs/deploy/local-production-like-stack.md`.


## Préparation première mise en production — M20 v11+

L’environnement local proche prod a montré plusieurs points à reporter en production :

- le front doit être traité comme un runtime **Angular SSR Node** ;
- `SSR_ALLOWED_HOSTS` doit contenir les domaines publics, sinon Angular SSR peut refuser le rendu ;
- les sources CSP locales (`localhost`, `amusement.localhost`, Matomo local) ne doivent pas fuiter en production ;
- les ports hôte doivent éviter les conflits avec NPM et autres services déjà présents sur le VPS.

Les valeurs recommandées sont donc :

```bash
PUBLIC_HTTP_PORT=18080
SSR_ALLOWED_HOSTS=amusement-parks.fun;www.amusement-parks.fun;localhost;127.0.0.1
SSR_CSP_ALLOW_LOCAL_DEV_SOURCES=false
SSR_ROBOT_NO_JS_HTML_ENABLED=true
MINIO_API_PORT=19000
MINIO_CONSOLE_PORT=19001
```

Le workflow `.github/workflows/production.yml` génère le `.env` de prod depuis les GitHub Secrets/Variables, valide ce fichier, pousse les images GHCR, copie le bundle sur le VPS puis lance `scripts/deploy.sh`.

Pour les reprises SEO/Bing, le warmup SSR peut utiliser `SSR_WARMUP_PROFILE=seo-important` ou un fichier exact via `SSR_WARMUP_URL_FILE=/chemin/urls-to-warm.txt`. Après le warmup, `deploy/scripts/warmup-ssr-cache.sh` peut valider les mêmes URLs avec un user-agent Bingbot et produire `SSR_WARMUP_REPORT_FILE` en CSV.

Le déploiement automatique sur `main`/`master` est protégé par la variable GitHub :

```text
PRODUCTION_DEPLOY_ENABLED=true
```

Sans cette variable, la CI build/test/push les images, mais ne touche pas au VPS. Le workflow peut aussi être lancé manuellement avec `workflow_dispatch` et `deploy=true`.

Quand un déploiement s'arrête explicitement sur une nouvelle image MongoDB, la
maintenance se relance manuellement avec `deploy=true` et
`shared_infrastructure_maintenance=mongodb`. Cette option est désactivée par
défaut. Elle exige qu'une sauvegarde se termine avec succès dans ce même run,
conserve le volume nommé de données,
consomme l'ordre manuel avant la recréation pour empêcher tout rejeu par une reprise,
attend le healthcheck MongoDB puis exécute le déploiement applicatif normal. Elle
ne s'applique qu'au premier essai du run : « Re-run failed jobs » la neutralise et
une nouvelle maintenance exige un nouveau lancement manuel. Elle ne doit pas
servir à une première installation ni à contourner un échec de sauvegarde ou une
identité de volume inattendue. Le hash de configuration Compose doit être inchangé :
ce parcours met à jour l'image flottante `mongo:8.0`, jamais les identifiants,
montages, réseaux, commandes ou autres paramètres MongoDB. Le mode transactionnel
est validé avant toute sauvegarde ou mutation ; une configuration incompatible ne
consomme donc pas l'ordre manuel.

Voir aussi :

- `docs/deploy/production-cicd-first-release.md`
- `docs/deploy/github-production-secrets-and-vars.md`

Pour diagnostiquer le VPS avant ouverture publique, utiliser :

```bash
cd /opt/amusementpark
./scripts/vps-preflight.sh
```
