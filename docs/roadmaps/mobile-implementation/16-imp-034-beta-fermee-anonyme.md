# IMP-034 — Bêta fermée anonyme : procédure préparée (non ouverte)

> Préparée le 27 décembre 2026 dans le lot IMP-034. **Cette procédure n'a pas été ouverte et ne le sera pas avant la version publique 1.0.0** : décision propriétaire D-034-1 du 27/12/2026 ([rapport de Gate P](15-imp-034-rapport-gate-p.md)) — aucune ouverture avant la 1.0.0, le pilote reste le propriétaire seul. Aucun testeur tiers enrôlé, aucun artefact partagé hors du canal propriétaire, aucune publication. La procédure reste documentée pour plus tard, explicitement non activée.
> Elle s'appuie uniquement sur l'existant prouvé : canal **APF Dev** (`fun.amusementparks.dev`, certificat Dev stable, versionCode monotone), serving pilote permanent **DEC-021**, politique de droits **DEC-019** (Essential métadonnées).

## 1. Périmètre de la bêta

- **Anonyme, strictement** : aucun compte, aucune inscription, aucune donnée personnelle collectée par l'app ; aucun push, aucune synchronisation, aucun Passeport. L'app ne transmet rien : les retours de testeurs sont **volontaires et hors app** (§5).
- **Parc servi** : Le Fleury (pack Essential FR approuvé, expiration 17/12/2027). Un seul parc par appareil à la fois (règle du serving pilote). Bellewaerde n'est pas servi à ce stade (reste R-P5 du rapport Gate P).
- **Version distribuée** : le dernier candidat APF Dev signé du train (0.2.4), installable par-dessus sans perte des données locales ; jamais de désinstallation requise.
- **Hors périmètre** : iOS (non validé, voir R-P2), publication store, App Links vérifiés par le domaine (R-P1 : l'ouverture d'un lien parc peut exiger l'activation manuelle de l'association dans les réglages Android).

## 2. Ce qui est déjà prêt (prouvé)

| Brique | État | Preuve |
|---|---|---|
| Signature et distribution APF Dev | Prouvées sur tout le train (candidats 12969 → 15226) | [MOBILE/distribution/README.md](../../../MOBILE/distribution/README.md), registre [07-suivi.md](07-suivi.md) |
| Serving des packs (DEC-021) | Permanent, borne 366 jours, échéance 17/12/2027 ; le fence catalogue referme l'admission à toute écriture catalogue, réouverture par le script opérateur idempotent | Journal [08-journal-gates-risques.md](08-journal-gates-risques.md) §7 |
| Enrôlement d'un appareil | Clé d'appareil unique par installation, pack signé vérifié à l'installation | Runbook [mobile-offline-packs-operations-runbook.md](../../architecture/mobile-offline-packs-operations-runbook.md) |
| Parcours de recette terrain | Grille pas à pas existante (sections D et E : mode avion, GPS refusé/coupé, reboot, visite oubliée, sans pack) | [14-imp-033-grille-recette-physique.md](14-imp-033-grille-recette-physique.md) |
| Arrêt de distribution | Documenté : `APF_DEV_DISTRIBUTION_ENABLED = false` + annulation des runs en cours | [MOBILE/distribution/README.md](../../../MOBILE/distribution/README.md) §2 |

## 3. Ouverture (à exécuter seulement à partir de la version publique 1.0.0, décision D-034-1)

1. Le propriétaire nomme le groupe de testeurs (petit groupe, appareils Android réels) et le canal de partage de l'artefact.
2. L'opérateur relève le candidat retenu : version/build, SHA-256, lien et expiration de l'artefact (rétention GitHub Actions : 30 jours — prévoir une re-distribution si la bêta dépasse ce délai).
3. Pour chaque testeur : enrôlement de son appareil (clé d'appareil) puis ouverture du serving du pack Le Fleury selon le runbook packs ; vérification que le pack s'installe et se lit en mode avion.
4. Remise à chaque testeur : l'APK, la fiche d'installation (§4) et la grille de journée (§5). Aucune donnée personnelle n'est demandée en échange.

## 4. Fiche testeur — installation et journée pilote

1. Installer l'APK APF Dev reçu (autoriser l'installation depuis la source utilisée pour le partage), **sans désinstaller** une éventuelle version précédente.
2. Ouvrir l'app, télécharger le pack **Le Fleury**, attendre la confirmation d'installation.
3. Passer en **mode avion** : vérifier que le catalogue, la carte et la liste restent entièrement utilisables.
4. Démarrer une visite, enregistrer au moins : un tour, un spectacle ou un repas, une pause puis une reprise ; corriger l'heure d'une entrée ; terminer la visite et lire le récapitulatif ; rouvrir la visite depuis le carnet.
5. Pendant la journée : tuer l'app puis la relancer, et redémarrer le téléphone avec une visite en cours — la visite et le journal doivent être intacts.
6. Tester le GPS accordé puis refusé : le refus ne doit bloquer ni la carte, ni la liste, ni le journal.
7. En fin de journée : remplir la fiche de retour (§5) et la renvoyer par le canal convenu. Rien n'est envoyé automatiquement.

## 5. Retours attendus (volontaires, hors app)

**Fiche incident** (une par problème) : appareil et version Android ; version/build de l'app ; écran et action en cours ; ce qui était attendu / ce qui s'est passé ; capture d'écran si possible ; données perdues : oui/non.

**Questionnaire de journée** (échelle 1–5 + commentaire libre) : l'app a-t-elle été utile par rapport au Web mobile ? Le journal a-t-il tenu la journée sans perte ? La carte offline a-t-elle suffi sans fond tuilé ? Batterie : consommation perçue acceptable ? Qu'est-ce qui manquerait pour l'utiliser à chaque visite ?

**Consolidation par l'opérateur** : incidents classés (bloquant / gênant / cosmétique), tickets retenus vers les trains suivants, mesures agrégées disponibles (batterie/CPU côté appareil, charge VPS côté serving) — aucune donnée individuelle de visite n'existe côté serveur, par construction.

## 6. Arrêt et rollback

- **Arrêt de la bêta** : `APF_DEV_DISTRIBUTION_ENABLED = false`, annulation des runs en cours ; le serving des packs se referme par le fence catalogue ou à l'expiration de l'approbation (17/12/2027 au plus tard).
- **Rollback d'un candidat défectueux** : distribuer un build **à numéro supérieur** au contenu du dernier candidat sain (jamais de réutilisation d'un versionCode, jamais de retour arrière de numéro) ; les données locales des testeurs sont préservées par les migrations testées du train (v1 → v2 → v3).
- **Conservation** : les journaux de visite restent sur les appareils des testeurs (aucune copie serveur) ; les fiches de retour reçues sont conservées avec le dossier de gate.

## 7. Avant ouverture — décisions (tranchées le 27 décembre 2026)

1. **D-034-1** (rapport Gate P) : **aucune ouverture avant la version publique 1.0.0** ; le pilote reste le propriétaire seul. Groupe, canal de partage et mécanique d'enrôlement à l'échelle d'un groupe ne seront arbitrés qu'à l'approche de la 1.0.0.
2. **D-034-2** : **GO Gate P donné le 27/12/2026** — la bêta élargie n'est pas une condition du GO.
3. **D-034-3** : clôture du pilote en **0.2.4** conservée ; le prochain train (refonte graphique) sera le train 0.3, bump en 0.3 à son premier lot. La version distribuée à une éventuelle bêta post-1.0.0 sera arbitrée à ce moment-là.

---

*Procédure préparée le 27 décembre 2026 — statut : **prête, non ouverte, et non ouvrable avant la version publique 1.0.0 (D-034-1)**.*
