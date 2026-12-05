# IMP-004A — canal APF Dev, préparation de signature

Candidat technique : application Android release `fun.amusementparks.dev`, non signée par Gradle, non debuggable ; le debug éphémère utilise `fun.amusementparks.dev.debug`. L'identifiant de production `fun.amusementparks` est réservé, pas distribué. Les données sont isolées ; le spike historique peut cohabiter.

La version marketing reste 0.0.1, compteur Android candidat 3 (pas encore distribué), compteur iOS inchangé. Le compteur sera réconcilié avec master et les distributions lors de IMP-004B ; ne pas distribuer ce candidat avant mise en place de l'attribution monotone. IMP-006 est suspendu.

## Préparer une seule fois la clé dédiée (propriétaire)

Sur le PC Windows doté d'un JDK 17, dans un répertoire privé **hors dépôt et hors dossier synchronisé non chiffré**, créer le keystore PKCS12 avec les commandes suivantes. Ne pas écraser un keystore existant ; conserver une sauvegarde chiffrée et un gestionnaire de mots de passe. Ne jamais copier le secret dans le chat.

```powershell
keytool -genkeypair -keystore apf-dev.p12 -storetype PKCS12 -alias apf-dev -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Amusement Parks Fun Dev"
keytool -list -v -keystore apf-dev.p12 -alias apf-dev
```

Entrer les mots de passe aux invites. PKCS12 peut utiliser le même mot de passe de clé et de stockage. Relever uniquement l'empreinte publique SHA-256 du certificat (64 caractères hexadécimaux sans séparateurs). Ce n'est pas le hash du fichier de keystore. Aucune clé de production ou store ici.

Lorsque le workflow de confiance aura été intégré et audité, configurer dans GitHub Settings → Environments un environnement `apf-dev-signing` restreint à master et avec autorisation propriétaire (configuration exacte à confirmer). Secrets d'environnement prévus : `APF_DEV_KEYSTORE_BASE64`, `APF_DEV_STORE_PASSWORD`, `APF_DEV_KEY_PASSWORD`. Variable publique : `APF_DEV_CERTIFICATE_SHA256`. Ne pas configurer des secrets de repository accessibles à des workflows PR. Ne pas désactiver les protections pour contourner un refus d'accès. Le workflow devra reconstruire le keystore dans un fichier temporaire privé et le supprimer en fin de job.

## Outil de signature

`sign_dev_apk.py` est un candidat de primitive isolée, **pas** un pipeline de distribution. Il vérifie le SHA-256 transmis par un job de confiance, l'identité, le numéro de build, l'absence de signature valide préexistante, l'alignement et le certificat final. Il appelle les outils Android SDK Build Tools 36.0.0 sous Linux ; il ne charge ni Gradle ni code de la PR. Les mots de passe sont lus via variables d'environnement, jamais passés en clair en arguments. Le pipeline devra établir indépendamment la provenance (run, workflow, PR, head et tree), les contrôles CI/revue, le numéro monotone et l'autorisation avant de lui transmettre les inputs ; le script seul ne démontre pas ces propriétés. L'empreinte du certificat doit venir de la configuration de confiance, jamais du candidat.

Tests légers des gardes :
```bash
cd MOBILE/distribution
python3 -m unittest -v
```
Le test réel avec un SDK et une clé de recette dédiée reste à effectuer ; aucun secret, APK signé, protection GitHub ou preuve de mise à jour n'est déclaré acquis.

## Étapes restantes

1. Intégrer le workflow protégé sur master, avec séparation build non fiable / signature de confiance et téléchargement contrôlé de l'APK exact. Le workflow partagé classe actuellement tout changement sous .github/workflows comme Web ; arbitrer explicitement la transition de classification et ne pas modifier la production par inadvertance.
2. Provisionner la clé et vérifier la protection de l'environnement ; l'accès à la configuration de secrets et au dispatch n'est pas fourni par le connecteur actuel.
3. Attribuer et contrôler les versionCode Dev de manière persistante (IMP-004B), produire un APK individuel, puis tester deux installations successives sur Android sans perte. Aucun lien de livraison avant preuve réelle.
4. Réaligner IMP-006 sur master ; ne pas réutiliser un numéro de build distribué.
