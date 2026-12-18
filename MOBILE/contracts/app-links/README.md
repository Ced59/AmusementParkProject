# Association de domaine des liens profonds (IMP-026)

Préparation des Android App Links et des Universal Links pour les pages
parc publiques `https://amusement-parks.fun/{lang}/park/{id}/{slug}`
(huit langues : en, fr, de, es, it, nl, pl, pt). **Aucun de ces fichiers
n'est publié sur le domaine à ce stade** : ce dossier est la préparation
versionnée, pas la mise en service.

## Android

- L'application déclare l'intent-filter App Links vérifié
  (`android:autoVerify="true"`, hôte exact `amusement-parks.fun`, seuls
  préfixes `/{lang}/park/`) dans `androidApp/src/main/AndroidManifest.xml`
  et valide chaque URL reçue dans `ParkDeepLink` avant ouverture.
- `assetlinks.json` (ce dossier) porte l'empreinte SHA-256 du certificat
  de signature **APF Dev** et le package `fun.amusementparks.dev`. C'est
  l'empreinte publique déjà relevée dans les preuves de distribution Dev.
- **Reste à faire (lot Web séparé, avec bump de version Web et
  déploiement)** : servir ce fichier, sans redirection, à
  `https://amusement-parks.fun/.well-known/assetlinks.json`. Tant qu'il
  n'y est pas, Android ne vérifie pas l'association : le lien ouvre le
  sélecteur/navigateur, et l'application reste le seul juge des URL
  qu'elle reçoit. Le package de production `fun.amusementparks` et sa
  future clé de signature séparée devront y être ajoutés à ce moment-là,
  jamais la clé Dev comme clé publique.

## iOS

- `iosApp/APF.entitlements` déclare `applinks:amusement-parks.fun`
  (préparation uniquement ; le fichier n'est pas encore référencé par la
  configuration de signature Xcode du dépôt).
- `apple-app-site-association.json` (ce dossier) est un **gabarit** :
  l'identifiant d'équipe Apple (`TEAMID`) est un espace réservé, aucune
  publication Apple n'est faite. Sa publication sous
  `/.well-known/apple-app-site-association`, le remplacement de l'espace
  réservé et le branchement de l'entitlement sont des étapes séparées
  approuvées par le propriétaire.

## Repli et retrait

Sans association publiée, les URL Web restent servies normalement par le
site : le repli Web est le comportement par défaut. Retirer
l'association (ou ne jamais la publier) ne casse aucune URL Web ;
retirer l'intent-filter de l'application rend simplement les liens au
navigateur.
