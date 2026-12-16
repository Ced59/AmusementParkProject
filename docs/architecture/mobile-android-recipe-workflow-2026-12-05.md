# Workflow de développement et de recette mobile APF

Décision produit validée par le propriétaire le 5 décembre 2026. Cible Android et iOS ; recette physique Android sur Samsung, sans Mac côté propriétaire. Ce document fixe le circuit cible ; il ne constate ni provisionnement de clé, ni APK signé, ni réalisation des sous-lots techniques.

## 1. Canaux et installation

| Canal | Identifiant Android | Distribution |
| --- | --- | --- |
| APF Dev | `fun.amusementparks.dev` | APK de recette signé avec une clé dédiée, installation directe |
| Amusement Parks Fun | `fun.amusementparks` | Future distribution publique, signature et autorisation indépendantes |

Le canal Dev est la seule cible de distribution actuelle. Les deux canaux doivent cohabiter avec des données distinctes. Conserver identifiant, certificat de signature et numéro de build croissant pour mettre à jour Dev sans effacer compte, paramètres, packs ou journal. La conservation dépend aussi des migrations correctement testées. La transition depuis le spike `com.amusementparks.spike` est une nouvelle installation distincte ; prévenir avant tout effacement, ne jamais demander une désinstallation de routine. L'ancien spike peut être conservé jusqu'à validation du canal Dev.

## 2. Cycle obligatoire

1. Demande propriétaire ; partir de master et limiter le lot. Classer le besoin de recette avant de coder.
2. Implémenter, ajouter les tests, documenter, ouvrir la PR ; CI Android et iOS selon matrice, contrôle sécurité et revue Codex. Corriger les findings pertinents.
3. Pour chaque évolution nécessitant une recette, générer un APK Dev signé issu du commit exact approuvé par la CI ; vérifier identité, certificat, versionCode, SHA-256, provenance et correspondance PR/head. Aucun secret de distribution dans le workflow PR non fiable.
4. Fournir dans la conversation un lien cliquable vers l'APK individuel réellement disponible, PR, run, version, build, commit, état CI, nouveautés, instruction installation/mise à jour et courte recette ciblée. Énoncer les limites iOS et les opérations non testées. Ne jamais inventer un lien, annoncer un APK prêt sur CI en cours ou annoncer une action asynchrone non configurée.
5. Le propriétaire installe sur Android sans PC, IDE, câble ni Termux, teste et répond OK ou décrit les anomalies. En cas d'échec, corriger sur la même PR, relancer contrôles et proposer un nouvel APK numéroté. Pour toute modification du binaire après recette, recommencer la recette pertinente sur le nouveau candidat ; consigner le SHA effectivement accepté.
6. Merge seulement après CI et revue satisfaisantes et validation physique explicite du candidat lorsque requise. Une CI verte ne vaut pas accord de recette. Une dérogation doit être explicite, justifiée, enregistrée et ne clôt aucun gate non démontré. Les PR techniques sans impact de recette peuvent suivre le merge automatique habituel. Vérifier les checks post-merge et le déploiement Web uniquement si applicable ; passer ensuite au lot suivant.

## 3. Classification

| Type | APK | Recette physique avant merge |
| --- | --- | --- |
| Fonctionnalité, UX/UI, correction visible, GPS/carte, offline/migration, authentification | Oui | Oui |
| Optimisation mobile | Oui si observable | Selon risque et impact ; expliciter |
| Refactoring interne | Selon impact | Non systématique |
| Tests, documentation, Web seul | Non | Non |
| API compatible | Selon impact mobile | Selon risque de contrat et d'usage |

Une évolution API incompatible ne peut pas être traitée comme une simple exception de recette ; conserver les règles de compatibilité et le rollback serveur. Les tests de migration et de données persistantes sont bloquants quand concernés. La validation Android ne signifie jamais validation physique iOS.

## 4. Distribution et numérotation

- APK individuel installable en priorité (actions/upload-artifact v7, archive: false, à prouver en CI), conservation cible 30 jours sous réserve de quota gratuit ; vérifier accès authentifié et durée. Artefacts d'un dépôt public non assimilables à un canal privé. Aucun secret ni donnée personnelle dans l'APK. Pre-release uniquement pour jalons sur accord distinct ; pas de stockage VPS, Firebase ou store imposé.
- Garder `MOBILE/release-version.json` et version marketing indépendante du Web. Une correction avant merge conserve la version fonctionnelle si approprié. Chaque binaire de recette distinct a un versionCode Dev strictement supérieur aux builds déjà distribués ; compteur CI persistant, sérialisé, monotone, distinct de la production. Gérer relances, branches concurrentes et échecs d'attribution ; ne pas réutiliser un numéro pour des octets différents. Le compteur effectif et le manifeste versionné doivent être réconciliés sans contredire les règles existantes.
- Lien réel de téléchargement avec date d'expiration, nom de fichier descriptif, hash et certificat vérifiables ; en cas de lien expiré, redonner l'artefact exact si conservé ou reconstruire un candidat avec nouveau numéro et nouvelle validation si nécessaire.
- En cas de régression, privilégier un nouveau build corrigeant/rétablissant le code avec numéro supérieur ; vérifier compatibilité des migrations déjà appliquées. Sauvegarder/exporter les données avant toute opération destructive explicitement autorisée.

## 5. Signature et sécurité

Keystore exclusivement Dev, sauvegardé hors Git ; jamais de clé de production, de secret dans les sources, les logs, les artefacts ou la conversation. Provisionnement initial par le propriétaire via canal sécurisé, sans communiquer les mots de passe dans le chat. Workflow de signature de confiance sur master, environnement protégé, autorisation explicite de mise en service (IMP-004D : automatique uniquement pour Dev), permissions minimales et jobs isolés. Le job qui reçoit la clé ne checkout, ne compile et n'exécute jamais le code de la PR ; il vérifie le run, dépôt, workflow, SHA, résultat des gates, empreinte et provenance de l'APK non signé avant de signer et vérifier avec apksigner. Ne pas utiliser pull_request_target pour exécuter des sources non fiables. Échec de provenance, compteur, certificat ou quota = arrêt explicite. Aucun achat ou service récurrent sans accord.

## 6. Diagnostics et évolution ultérieure

Écran Dev : version, build, IMP, PR, SHA, environnement, API, DB/migrations, packs, permissions GPS, métriques et erreurs récentes. Export texte/JSON via partage Android, borné et expurgé de secrets, tokens, identifiants personnels et coordonnées ; vérifier les redactions et l'absence de diagnostic Dev dans la production. Pas de transmission automatique. Plus tard seulement : vérifier un manifeste de mise à jour fiable, lien vers APK signé, confirmation système utilisateur ; pas d'auto-installation silencieuse. Aucun SDK pub/paiement nécessaire à ce circuit.

## 7. Sous-lots transversaux validés

| Lot | Périmètre et preuve attendue | Dépendances | Statut |
| --- | --- | --- | --- |
| IMP-004C | Formaliser règles AGENTS, roadmap et format de livraison ; PR documentaire sans bump Web | IMP-004 | Fusionné le 05/12/2026 (PR #1420) |
| IMP-004A | Canal Dev, signature stable et protégée, preuve d'installation puis mise à jour sur Android et isolation production | IMP-004C, provisionnement propriétaire | Fusionné le 05/12/2026 (PR #1421) ; installation/mise à jour recettées le 05/12/2026 |
| IMP-004B | Distribution APK direct 30 jours, compteur monotone, provenance et recette de deux builds successifs ; lien utilisable sur téléphone | IMP-004A | Fusionné le 05/12/2026 (PR #1421) ; deux builds successifs recettés le 05/12/2026 |
| IMP-013A | Diagnostics Dev et export borné/redacté, absence en production | IMP-013, IMP-004A/B | Fusionné avec IMP-013 le 08/12/2026 (PR #1436) |
| Futur | Vérification intégrée des mises à jour Dev, sous réserve d'utilité et de sécurité | IMP-004B | Différé |

Sous-lots additionnels sans renuméroter les 131 IMP historiques, sans affectation MOB nouvelle ni changement des gates A/P/V1/Apple. Exécuter séquentiellement : suspendre IMP-006 (#1419) pendant la mise en place du circuit, puis réaligner sa branche sur master et livrer son APK Dev pour recette. Ne pas prétendre avoir la clé ou la CI prête avant preuve. Le protocole est utilisable avec les liens d'artefacts existants à titre transitoire, mais signaler explicitement l'absence de signature stable et ne pas imposer de réinstallation destructive.

## 10. IMP-004D — Automatisation Dev autorisée le 5 décembre 2026

Le propriétaire autorise le déclenchement et la signature automatiques du canal Dev uniquement, après CI et revue du head exact. La signature publique garde sa clé, son environnement et son approbation humaine distincts. Voir `MOBILE/distribution/README.md` pour l'opt-in, les gardes et l'arrêt. L'acceptation physique du candidat reste obligatoire avant merge fonctionnel. Recette IMP-004A/B : installations 10010 puis 10012 confirmées par le propriétaire ; Android a reconnu la mise à jour. La conservation de données métier sera vérifiée avec IMP-006. IMP-004D (fusionné le 05/12/2026, PR #1422) reste en validation jusqu'à preuve réelle et explicitement consignée du déclenchement automatique et de la signature sans approbation.

## Décision du 7 décembre 2026 — iOS hors chemin critique Android

Android et iOS restent développés ensemble. La CI iOS continue systématiquement pour les changements concernés, dans un workflow indépendant, avec compilation KMP/Swift, tests et lancement simulateur inchangés. Elle n'est plus un prérequis technique de l'APK Dev ni de la fusion d'un lot Android : une file macOS, une annulation ou un résultat manquant ne doit pas immobiliser la roadmap. Le résultat réel et tout défaut connu sont consignés et traités ; aucune validation iOS n'est inventée, aucune publication iOS sans qualification réussie. Tous les contrôles bloquants Android, contrat, Web si applicable, sécurité, revue exacte et recette physique restent requis. Cette décision remplace uniquement les exigences historiques faisant d'iOS une dépendance bloquante Android.
