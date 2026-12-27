# Décision — compatibilité du pack pilote portée à 0.3.0-0.9.99 (r2)

Décision du propriétaire (Cedric), 27/12/2026 à 18:40, appliquée par la
republication du pack Le Fleury en révision **r2**.

## Contexte

La recette du lot 4 du train 0.3 (correctif provisioning, PR #1596) a
mis au jour un double verrou de version côté serveur :

- le grant d'accès compare la version demandée à `generation.json`,
  resté à `AppVersion` 0.2.4 → catalogue en 0.3.0 = 404 (prouvé par
  double test, 0.2.4 = 401 + défi) ;
- le manifeste signé r1 figeait la compatibilité **0.2.0-0.2.99**
  (`PackManifestValidator`, règle `app_version`) : même le grant
  franchi, la lecture du manifeste refusait 0.3.0.

Le seul ré-épinglage du `generation.json` ne suffisait donc pas : une
republication du pack était requise.

## Décision

Plage de compatibilité du manifeste r2 : **0.3.0-0.9.99**, Android et
iOS. Expiration DEC-019 **inchangée au 2027-12-17** : la republication
n'étend pas les droits (validité 1 an de l'approbation du parc).

## Justification

Le format de pack ne change pas entre les trains 0.3 → 0.9 ; la borne
de compatibilité protège d'une app trop vieille pour le format, pas
d'un changement de train. Republier à chaque bump recréerait le piège
du 27/12/2026 (build pilote privé de toute surface packs sans message).
La 1.0 publique relèvera du régime de distribution publique (IMP-039),
hors pilote.

## Conséquence assumée

Toute app pilote 0.3.x-0.9.x lit le même pack r2. Un changement de
format de pack impose de toute façon une nouvelle révision, avec plage
réarbitrée à ce moment-là.
