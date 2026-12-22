# APF Dev — circuit de recette Android (IMP-004A/B/D)

Le release Android de recette utilise `fun.amusementparks.dev`, non debuggable, non signé par Gradle. Le debug éphémère utilise `fun.amusementparks.dev.debug`. L'identifiant de production `fun.amusementparks` est réservé ; aucune distribution store. Le spike historique `com.amusementparks.spike` peut cohabiter jusqu'à validation. Ne rien désinstaller pour le moment.

## 1. Mise en service unique par le propriétaire

La distribution est inactive par défaut. Ne pas configurer les secrets avant que la PR d'infrastructure soit fusionnée et les tests/revues vérifiés. Ne jamais coller un secret dans ChatGPT, une PR, un fichier versionné ou des logs.

### Clé dédiée (Windows, JDK 17)

Dans un dossier privé hors dépôt, non synchronisé en clair :

```powershell
keytool -genkeypair -keystore apf-dev.p12 -storetype PKCS12 -alias apf-dev -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Amusement Parks Fun Dev"
keytool -exportcert -keystore apf-dev.p12 -alias apf-dev -file apf-dev.cer
(Get-FileHash .\apf-dev.cer -Algorithm SHA256).Hash.ToLowerInvariant()
```

Entrer le mot de passe aux invites (PKCS12 : même mot de passe de clé et stockage). Ne jamais écraser une clé existante. Sauvegarder la clé privée dans une sauvegarde chiffrée hors dépôt ; conserver le mot de passe dans le gestionnaire de mots de passe. Le certificat DER est public ; son empreinte de 64 hexadécimaux est la valeur de confiance à comparer aux futures signatures.

### GitHub (réglages propriétaire)

1. Dans Settings → Environments, créer `apf-dev-signing`. Restreindre les branches de déploiement à la branche **master** uniquement (pas de tag ni branche PR), approbation par le propriétaire Ced59 ; ne pas autoriser le contournement administrateur si disponible. Avec un propriétaire unique, ne pas activer l'interdiction d'auto-approbation, sinon prévoir un second reviewer de confiance. Vérifier les protections réellement disponibles avant d'activer. Aucun secret au niveau repository.
2. Dans cet environnement, créer les trois secrets `APF_DEV_KEYSTORE_BASE64`, `APF_DEV_STORE_PASSWORD`, `APF_DEV_KEY_PASSWORD`. Les deux mots de passe sont identiques pour le PKCS12 ci-dessus. Pour le keystore, copier en privé vers le champ du secret, puis effacer le presse-papiers :

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes((Resolve-Path .\apf-dev.p12).Path)) | Set-Clipboard
# Coller uniquement dans le champ du secret d'environnement GitHub, puis :
Set-Clipboard -Value ''
```

3. Créer la variable d'environnement `APF_DEV_CERTIFICATE_SHA256` avec l'empreinte publique du certificat DER (sans séparateur).
4. Protéger les refs `refs/tags/mobile/dev/build/*` contre modification/suppression (règle de tags, si disponible), en laissant le workflow créer de nouvelles refs. Ne jamais supprimer une réservation, même si le build a échoué.
5. Seulement après avoir vérifié ces réglages, créer la variable **repository** `APF_DEV_DISTRIBUTION_ENABLED` = `true` dans Settings → Secrets and variables → Actions → Variables. Pour suspendre les livraisons, remettre à `false` et annuler les runs en cours ; ne pas désactiver les protections.

Le connecteur GitHub utilisé pour le développement ne peut ni provisionner les secrets ni approuver cet environnement. Si une protection n'est pas disponible, arrêter et arbitrer explicitement plutôt que contourner. Aucun nouveau coût, compte store ou clé publique de production requis.

## 2. Livraison depuis le téléphone

### Mode automatique Dev (IMP-004D, opt-in propriétaire)

Après fusion et CI/revue de cette infrastructure, terminer les anciennes signatures manuelles. Désactiver temporairement `APF_DEV_DISTRIBUTION_ENABLED`, annuler les anciennes distributions encore actives, puis dans Settings → Environments → `apf-dev-signing`, retirer les required reviewers et les éventuelles règles manuelles de déploiement (ne pas retirer la règle branch_policy), conserver strictement la politique de branche master seule et `can_admins_bypass: false`. Ne pas supprimer l'environnement, ses trois secrets, son certificat ni la règle des tags. Créer la variable repository `APF_DEV_AUTO_SIGNING_ENABLED` = `true`, puis réactiver `APF_DEV_DISTRIBUTION_ENABLED` = `true`. Vérifier les réglages via API. L'automatisation est exclusivement Dev, jamais Production. La future signature publique doit utiliser un environnement et une clé séparés avec approbation humaine.

La fin de la CI Production d'une PR interne ou la création/modification du résumé de revue authentifié Codex déclenche une évaluation depuis master. Les deux contrôles doivent être verts pour le head/base exact, avec PR ouverte non draft créée par le propriétaire. Un événement seul ne suffit pas. Les jobs de construction sont sans secrets ; le signer ne lance que du code master. Le registre de tags bloque les doublons automatiques par SHA, les réservations restent immuables. Si la revue arrive après CI, le second événement réévalue ; si un événement n'est pas livré, le fallback ci-dessous reste disponible. Les distributions sont sérialisées ; GitHub peut remplacer une exécution en attente, donc ne pas lancer plusieurs recettes concurrentes. Si un build échoue après réservation, une nouvelle demande explicite est requise. L'approbation de la recette physique reste obligatoire avant merge.

Pour arrêter : mettre `APF_DEV_DISTRIBUTION_ENABLED` à `false` et annuler les runs actifs/pendants. Pour revenir au mode manuel, restaurer le reviewer propriétaire, remettre `APF_DEV_AUTO_SIGNING_ENABLED` à `false` puis réactiver la distribution. Les variables de contrôle sont vérifiées par les jobs, mais changer une variable seule ne révoque pas un run déjà démarré. Sans approbation humaine, le code master, les administrateurs, les dépendances du signer et les politiques du dépôt constituent une frontière de confiance plus importante. Ne pas utiliser la clé Dev comme clé publique.

### Mode manuel et secours


Pour une PR mobile prête, après CI Production CI/CD verte et revue Codex du head exact, le propriétaire ou son agent connecté en son nom poste sur cette PR :

```
/apf-dev-apk ID_DU_RUN_CI
```

**Secours propriétaire si Codex est indisponible** (quota de revue atteint, panne du connecteur) : le propriétaire — ou son agent connecté en son nom — poste sur la PR, en commentaire nouvellement créé (jamais édité) :

```
/apf-dev-apk override ID_DU_RUN_CI SHA_COMPLET_DU_HEAD
```

Cette commande remplace uniquement l'exigence du résumé Codex authentifié, et seulement si toutes les autres conditions restent remplies : CI Production du run cité terminée et verte (la voie anticipée Android, CI encore en cours, est exclue), head de la PR exactement égal au SHA cité, PR ouverte non draft créée par le propriétaire, base master à jour, aucun chemin d'infrastructure de distribution dans la PR, politique de l'environnement et ledger inchangés. Le commentaire reste visible sur la PR et le journal du run consigne « Codex review replaced by explicit owner override » : l'usage du secours est donc traçable. Le mode automatique (IMP-004D) n'accepte jamais ce contournement ; il continue d'exiger le résumé Codex authentifié. Ce secours débloque uniquement la signature du candidat Dev de recette ; il ne vaut ni revue de la PR, ni acceptation physique, ni autorisation de merge.

Le workflow `APF Dev APK distribution` démarre depuis le master de confiance (événement issue_comment), uniquement pour l'ID du propriétaire, la PR interne et la commande exacte. Le propriétaire n'a pas à exécuter de commande locale. En mode manuel uniquement, il approuve le job de signature dans l'onglet Actions, depuis son téléphone. En cas de déclenchement non reçu, utiliser le bouton Run workflow sur master avec le même ID ; ce dispatch est aussi prévu pour le bootstrap initial depuis une CI mobile réussie du master courant. Un run d'une PR externe, d'un head/base obsolète, une CI partielle, un ancien résultat Codex ou un artefact non conforme ne sont pas signés.

Le job prepare vérifie aussi via l’API GitHub la politique de l’environnement (master seul ; reviewer propriétaire en mode manuel, absence de gate manuelle en mode automatique opt-in, règle de branche conservée) avant toute construction, puis contrôle l'ID du workflow source, le dépôt, les jobs requis (Android, politique/version, routage iOS indépendant et Required CI), la PR, le SHA et son ascendance sur master, et l'identité du bot/revue. Le workflow n'exécute le code du candidat que dans le job build sans secrets ni permission d'écriture. Les changements de workflow, de politique CI ou du signer passent d'abord par le bootstrap infrastructure revu sur master ; ils ne peuvent pas autoriser leur propre signature. Le job reserve est isolé et n'exécute que le code de master. Le job sign revalide la provenance et le ledger, télécharge l'APK individuel exact sans décompression et contrôle hash, identité, version, alignement, puis signe avec le certificat attendu. Les actions utilisées dans ce workflow sont épinglées à des commits.

Le résultat est un fichier `APF-Dev-<version>-<versionCode>.apk` non zippé (upload-artifact v7 archive:false) conservé 30 jours sous réserve de quota. L'onglet Summary expose le lien d'artefact, SHA-256 APK, certificat, source CI/attempt, PR, head et numéro de build. L'agent fournit ces éléments et une recette ciblée dans ChatGPT ; l'artefact est public pour les utilisateurs GitHub autorisés à télécharger les artefacts du dépôt public, pas un canal privé. Aucun secret ni donnée personnelle n'est intégré à l'APK. Ne pas utiliser un APK unsigned ou fixture CI.

## 3. Compteur, incidents et retour arrière

La version marketing vient du manifeste `MOBILE/release-version.json`. Les compteurs du manifeste sont des baselines de release, séparées du compteur Dev. La propriété Gradle `apfDevVersionCode` surcharge le code Android pour une distribution Dev, au moins égal à la baseline et <= 2 100 000 000. Le numéro candidat est 10000 + run_number du workflow. Le workflow sérialise les distributions et réserve avant signature un tag interne immuable `mobile/dev/build/<versionCode>` pointant sur le SHA source, après contrôle du plus haut numéro réservé. Aucun tag store ni release GitHub public n'est créé. Les trous sont normaux. Ne pas relancer un run de distribution ancien : poster une nouvelle commande ou dispatch (nouveau numéro), y compris après un échec. La relance du CI source est autorisée si elle finit verte ; l'attribution vérifie son attempt exact. Si master ou la PR bouge, actualiser la PR et relancer sa CI avant de livrer. Le rollback est un nouveau build compatible avec les données existantes, jamais une désinstallation de routine.

## 4. Contrôles et limites

```bash
cd MOBILE/distribution
python3 -m unittest -v
```

Le workflow PR dédié teste les gardes et signe un vrai APK release avec une clé jetable (non distribuée), sans secret de production ou Dev permanent. La fixture valide la primitive, pas la protection réelle du compte. Les actions de provenance et de réservation requièrent un test en conditions réelles. Le workflow est déclenché uniquement après activation explicite de la variable ; le mode manuel nécessite l'approbation du job sign, le mode automatique Dev exige un second opt-in et la politique d'environnement correspondante. Ne pas supposer que les secrets, les protections GitHub, les quotas, le téléchargement direct ou la recette physique sont déjà opérationnels avant vérification.

**Bootstrap :** fusionner uniquement l'infrastructure de distribution après CI/revues (sans prétendre que le canal est recetté). La signature stable n'est possible que depuis le workflow de confiance présent sur master. Puis provisionner, produire un premier APK depuis le push master vert, l'installer à côté du spike, produire un second APK de même version marketing et numéro supérieur ; vérifier mise à jour sans désinstallation. Les deux preuves restent nécessaires pour clôturer IMP-004A/B. La conservation de données métier sera vérifiée avec le pack offline IMP-006 ; le prototype IMP-005 n'a aucun compte ni journal persistant. Réaligner ensuite #1419 sur master et résoudre les éventuels conflits. La recette physique des fonctionnalités d'IMP-006 reste obligatoire avant merge.

**Recette réelle 2026-12-05 :** build 10010 (run 47541265467, artifact 15942027582) installé sur Samsung ; build 10012 (run 47542989876, artifact 15942229203) reconnu comme mise à jour et installé avec succès par Ced59. IMP-004A/B validés pour installation et mise à jour ; persistance métier à tester avec IMP-006. IMP-004D reste à valider après activation et première distribution automatique réelle.


## Addendum Android-first (7 décembre 2026)

Le pipeline peut préparer une **recette Dev interne anticipée**, exclusivement pour une PR applicative mobile du propriétaire, ouverte, sur master courant, et revue Codex authentifiée exacte. Le déclencheur du début de CI ou de revue vérifie depuis master la classification, la politique/version mobile et le job Android exacts (succès), sans attendre la fin d'iOS. L'attente éventuelle est bornée à 9 minutes, sans secret. La CI complète reste le contrôle de fusion ; un échec déjà connu arrête toute nouvelle signature. Le dispatch manuel et le bootstrap conservent la CI complète. Les changements de workflow, de politique, de distribution, les changements Web et les chemins inconnus n'ouvrent pas la voie anticipée. Réévaluation du head/base, de la dernière CI, de son attempt, de la revue, du ledger et des jobs avant réservation et signature ; protections de l'environnement inchangées. Aucun cache de compilation partagé dans le job de signature. Un APK anticipé ne vaut ni validation iOS ni recette physique. Si une correction iOS modifie le binaire ou le head, une nouvelle recette du candidat correspondant est nécessaire.

La sélection de projet est bornée : le spike historique est utilisé tant que `MOBILE/settings.gradle.kts` n'existe pas ; le socle durable utilise `MOBILE/` et le flavor Dev, tâche `:androidApp:assembleDevRelease`, APK non signé `MOBILE/androidApp/build/outputs/apk/dev/release/androidApp-dev-release-unsigned.apk`, même applicationId Dev et override monotone. Le circuit trusted master pourra ainsi construire IMP-008 sans changement de son propre workflow dans la PR applicative.

Précision de validation du skip iOS : pour une PR après CI complète, la classification du signer ignore les mêmes chemins documentaires généraux que le classificateur CI ; cela n'élargit pas l'allowlist de recette anticipée. Pour un bootstrap manuel sur un push du master courant, le signataire s'appuie sur le succès du job agrégé Required CI de ce workflow de confiance (qui a évalué le diff complet du push, pas seulement le dernier parent) et exige toujours les trois jobs Android/politique/classification réussis. Il accepte iOS success ou skipped uniquement dans ce contexte ; jamais failure, jamais un run incomplet, une PR tierce ou un master ancien.

## 7 décembre 2026 — qualification iOS indépendante (décision Ced)

Les dispositions historiques imposant le succès iOS pour la CI Android sont remplacées : le workflow `Mobile iOS qualification` compile, teste et lance le simulateur séparément, sur PR/push selon la classification existante, et peut être relancé manuellement. Un résultat absent, en attente, annulé ou en échec ne devient jamais un succès iOS. Android Dev peut avancer avec la CI Production complète verte (ou la recette anticipée existante), le nouveau job Linux `iOS qualification routing` réussi, la revue authentifiée exacte et les autres gardes inchangées. Le signataire rejette un ancien run combiné pour ce nouveau circuit. Le bootstrap doit être revu et fusionné avant toute distribution d'une PR applicative. Aucun changement de secret, certificat, environnement protégé, ledger ou publication store. L'iOS non validé reste une dette explicite à surveiller et corriger ; aucun artefact iOS ni release publique Apple sans validation réelle.
