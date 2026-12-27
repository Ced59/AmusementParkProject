# IMP-034 — Rapport de Gate P (clôture du pilote terrain)

> Rédigé le 27 décembre 2026 dans le lot IMP-034 (bêta fermée anonyme et rapport de gate P).
> Périmètre : train pilote complet, de Gate B (IMP-021) à IMP-034, sur la version mobile réelle **0.2.4** (conservée sur tout le train).
> **État de la gate : FRANCHIE — GO du propriétaire le 27 décembre 2026.** Ce document rassemble les preuves et les décisions du propriétaire (§5). Le GO ne solde aucune exigence MOB et ne solde aucun des restes R-P1 à R-P12 (§4), qui restent ouverts et sont acceptés comme dettes des trains suivants.
> Registre de référence : [07-suivi.md](07-suivi.md) (mis à jour par le même lot). Procédure de bêta fermée préparée : [16-imp-034-beta-fermee-anonyme.md](16-imp-034-beta-fermee-anonyme.md).

## 1. Ce que le pilote devait prouver

Un pilote **strictement anonyme** (aucun compte, aucune synchronisation, aucun Passeport, aucun push), utilisable **hors connexion sur le terrain** : télécharger un pack de parc signé et vérifié, consulter le catalogue local, se repérer sur la carte offline et au GPS premier plan, puis tenir un **journal de visite local et corrigeable** qui survit à tout (kill, reboot, base endommagée) sans jamais perdre ni inventer une donnée.

Parcs pilotes : **Le Fleury** (premier, chaîne complète prouvée) et **Bellewaerde** (second parc contrasté choisi à IMP-002 — voir le reste R-P5 : son pack n'a pas été généré ni servi pendant le train 0.3).

## 2. État lot par lot (IMP-022 → IMP-034)

Tous les lots ci-dessous sont **mergés en squash sur master**, avec Required CI verte et revue Codex claire sur le head final exact, sauf mention contraire explicite. « Candidat » = build APF Dev signé distribué pour la recette (0.2.4 à chaque fois).

| Lot | PR | Master résultant | Candidat recetté | Recette physique (S24 Ultra du propriétaire) |
|---|---|---|---|---|
| IMP-022 — Catalogue pilote et fiches locales | [#1492](https://github.com/Ced59/AmusementParkProject/pull/1492) | (voir registre) | 13183 | Acceptée le 18/12/2026 (mode avion, recherche, filtres, fiche élément) |
| IMP-023 — Carte native offline et marqueurs | [#1494](https://github.com/Ced59/AmusementParkProject/pull/1494) | `aaeb8cd0` | 13386 | Première recette **refusée** (pinch zoom), corrigée puis acceptée le 18/12/2026 ; fond sans tuiles assumé (droits) |
| IMP-024 — GPS premier plan | [#1501](https://github.com/Ced59/AmusementParkProject/pull/1501) | (voir registre) | 13445 | Acceptée le 18/12/2026 (refus de permission propre, position, compas, plus proche à vol d'oiseau) |
| IMP-025 — Lecteur de plan officiel | [#1502](https://github.com/Ced59/AmusementParkProject/pull/1502) | (voir registre) | **aucun** | **Non faite sur ce lot** — mergé le 18/12/2026 sur décision propriétaire explicite, sans résumé Codex (quota/silence), sans distribution signée ; le mode Plan livré est le fallback « droits absents » (aucun plan officiel affichable, droits hors DEC-019) |
| IMP-026 — App Links et repli Web | [#1503](https://github.com/Ced59/AmusementParkProject/pull/1503) | `6d614277a` | 13637 | Acceptée le 19/12/2026 (lien valide → fiche ; lien faux → écran dédié sans divulgation) ; association de domaine activée **manuellement** (voir R-P1) |
| IMP-027 — Session locale et démarrage | [#1507](https://github.com/Ced59/AmusementParkProject/pull/1507) | `d794ed9a` | 13804 | Validée le 21/12/2026 |
| IMP-028 — Tableau de bord terrain | [#1527](https://github.com/Ced59/AmusementParkProject/pull/1527) | `19653790` | 14091 | Close 8/8 le 22/12/2026 au soir ; l'étape 7 avait d'abord été bloquée par une cause **serveur** (fenêtre d'admission des packs expirée), résolue par le serving permanent DEC-021 |
| IMP-029 — Enregistrement rapide des tours | [#1532](https://github.com/Ced59/AmusementParkProject/pull/1532) | `79b8a689` | 14210 | Complète, validée par captures le 22/12/2026 au soir |
| IMP-030 — Journal typé et corrigeable | [#1537](https://github.com/Ced59/AmusementParkProject/pull/1537) | `a06aab0c` | 14502 | Validée le 23/12/2026 ; le défaut relevé par le propriétaire (correction d'heure dans le futur acceptée) a été corrigé **avant merge**, mini-recette du correctif prouvée à 21 h 09 |
| IMP-031 — Fin, réouverture, récap, carnet | [#1583](https://github.com/Ced59/AmusementParkProject/pull/1583) | `840c67b9` | 15135 | Validée par captures le 27/12/2026 à 11 h 33 (récap exact, carnet, journal rouvert corrigeable) |
| IMP-032 — Intégrité et restauration | [#1585](https://github.com/Ced59/AmusementParkProject/pull/1585) | `73a6fd5c` | 15215 | Validée le 27/12/2026 à 12 h 48 : après redémarrage du téléphone, visite du Fleury toujours en cours, **12 tours intacts** |
| IMP-033 — Grande recette P | [#1587](https://github.com/Ced59/AmusementParkProject/pull/1587) | `a51acde3` | 15226 | **Grille physique non intégralement exécutée** — recette considérée OK par décision du propriétaire le 27/12/2026 à 13 h 23 (voir R-P4) |
| IMP-034 — Bêta fermée et rapport Gate P | (ce lot) | — | — | Préparation documentaire ; aucune ouverture à des tiers |

Socle antérieur : **Gate B franchie le 18/12/2026** (GO propriétaire, PR #1445, candidat 12969) — chaîne packs réelle prouvée de bout en bout (empreinte A2 Le Fleury, approbation A3 `le-fleury-fr-essential-r1` expirant le 17/12/2027, provisionnement VPS borné, qualification C 21 PASS / 0 FAIL / 11 NON-MESURE, service D2, pack installé et lu en mode avion). Serving ensuite rendu permanent par **DEC-021** (22/12/2026 : borne 366 jours alignée sur l'approbation, fence catalogue conservé).

## 3. Ce qui est validé (avec preuves)

- **Chaîne packs** : génération, signature, approbation droits DEC-019 (périmètre Essential métadonnées uniquement), distribution, installation atomique, lecture offline jusqu'à expiration — prouvée en réel sur Le Fleury (Gate B, IMP-021).
- **Visite terrain complète** : démarrage explicite (jamais automatique), journal typé (tour / spectacle / repas / boutique / service selon la catégorie du pack — un repas ou un service ne devient jamais un tour), pause/reprise, correction d'heure bornée (refus du futur, refus distingué des échecs de stockage), suppression après confirmation, fin explicite avec confirmation, récapitulatif (compteurs par type, lieux distincts, durée réelle uniquement), carnet en lecture seule, réouverture d'une visite terminée, rappel doux de visite oubliée **sans aucune fermeture automatique** (MOB-VIS-06 respectée).
- **Intégrité des données** : chaque mutation est committée en base **avant** d'être annoncée ; dédoublonnage durable par identifiant de geste ; survie kill/reboot prouvée physiquement (IMP-032) ; refus typés à l'ouverture d'une base plus récente ou endommagée, fichier laissé strictement intact, écran de protection expliqué en 8 langues — prouvés par tests d'injection de fautes en CI (IMP-032).
- **Anonymat et vie privée** : aucun compte, aucune donnée envoyée, GPS premier plan uniquement et jamais comme preuve du journal, position jamais stockée.
- **Accessibilité et langues (audits IMP-033)** : 326 clés × 8 langues, 0 manquante, 0 codée en dur sur les surfaces pilote ; tutoiement vérifié dans les 8 langues (1 incohérence ES corrigée) ; cibles tactiles ≥ 48 dp ; contrastes calculés sur 36 couples texte/fond × 2 thèmes, tous ≥ 4,5:1 ; description TalkBack ajoutée sur la surface carte ; parcours terrain complet chaîné par le test `PilotFieldJourneyTest`.
- **Distribution de recette** : circuit APF Dev automatique prouvé sur tout le train (candidats 12969 → 15226), plus le secours propriétaire (#1534) prouvé deux fois ; chaque candidat est signé, à versionCode monotone unique, et installable par-dessus le précédent sans perte de données.

## 4. Ce qui reste ouvert — en toute honnêteté

Aucun des points ci-dessous n'est soldé par ce rapport. Les présenter comme soldés serait faux.

- **R-P1 — MOB-APP-08 non soldée.** `assetlinks.json` n'est pas publié sur `amusement-parks.fun/.well-known/` : la vérification Android des App Links est inactive (en recette IMP-026, l'association a été activée manuellement dans les réglages Android). Publication = lot Web séparé, non lancé.
- **R-P2 — iOS non validé.** Aucun iPhone physique ; le job simulateur iOS est en échec persistant sur l'horloge (`PlatformVisitClock.ios.kt` : getters `NSTimeZone` absents du mapping Foundation/Kotlin-Native) — hors Required CI, non bloquant Android, correctif = lot séparé non lancé. Sur iOS, ni carte native ni GPS (repli liste équivalente). **iOS n'est pas déclaré validé.**
- **R-P3 — DEC-022 / R-19 (fuseau de correction).** La correction d'heure du journal est interprétée dans le fuseau **courant** de l'appareil, pas dans celui de la visite (scénario : visite à Tokyo, correction à Paris). Risque **accepté pour le pilote** par le propriétaire le 23/12/2026 ; les instants stockés restent exacts. Traitement = lot d'horloge dédié ultérieur (cadrage de la migration v4 à faire : un `timeZoneId` est déjà persisté sur la session).
- **R-P4 — Grille physique IMP-033 incomplète.** La grille livrée dans la PR #1587 (TalkBack complet, 8 langues à l'écran, tailles de texte 100–200 %, contextes terrain D/E) n'a **pas été intégralement exécutée sur l'appareil** : le propriétaire a décidé le 27/12/2026 de considérer la recette OK et de passer à la suite. Consigné comme décision dans la PR #1587 (commentaire `8120243032`) et dans le message du squash. Les audits automatisés (§3) sont, eux, complets et chiffrés.
- **R-P5 — Second parc non exercé.** Bellewaerde, second parc pilote choisi à IMP-002, n'a pas eu de pack généré/servi ni de visite terrain pendant le train 0.3 : toute la preuve terrain porte sur Le Fleury seul.
- **R-P6 — Fond de carte sans tuiles.** La carte offline affiche un fond de repères dérivé des coordonnées du pack, pas un fond tuilé : les tuiles sont hors droits DEC-019 (R-01 reste ouvert hors Essential). Vrai fond de carte offline = lot dédié non lancé. Même cause pour le plan officiel (IMP-025 : fallback droits absents, aucun plan réel affiché).
- **R-P7 — Bêta fermée non ouverte, et non ouvrable avant la 1.0.0.** Aucun testeur tiers n'a été enrôlé et la journée pilote formelle de la fiche IMP-034 (groupe de testeurs, mesures batterie/CPU/VPS agrégées, satisfaction, scénarios U01–U04/U09/U18/U20 en groupe) n'a pas eu lieu. Décision D-034-1 du propriétaire (27/12/2026, §5) : **aucune ouverture avant la version publique 1.0.0** ; le pilote reste le propriétaire seul. La procédure préparée ([16-imp-034-beta-fermee-anonyme.md](16-imp-034-beta-fermee-anonyme.md)) reste documentée pour plus tard, explicitement non activée. Le retour terrain existant est celui du propriétaire seul, au fil des recettes de chaque lot.
- **R-P8 — Version de clôture arbitrée : 0.2.4 conservée.** La fiche IMP-034 visait une « version 0.5 interne stable » ; le train réel est resté en **0.2.4** du premier au dernier candidat (baseline `MOBILE/release-version.json` : 0.2.4, code Android 16). Décision D-034-3 du propriétaire (27/12/2026, §5) : la clôture du pilote reste en 0.2.4 ; le prochain train (refonte graphique) sera le **train 0.3**, et le bump en 0.3 sera appliqué au premier lot de la refonte. Aucun bump n'est appliqué par ce lot.
- **R-P9 — Aucune exigence MOB soldée individuellement.** Constat constant de tout le train, y compris à Gate B : les capacités sont prouvées par les recettes de lot, mais aucune exigence MOB n'a été déclarée soldée critère par critère. Ce rapport ne change pas ce statut.
- **R-P10 — Diagnostics Dev en anglais.** Les panneaux `presentation/diagnostics/` (Dev uniquement, jamais livrés en production) contiennent de l'anglais technique codé en dur (« Elapsed: … ms »). Relevé à IMP-033, non corrigé.
- **R-P11 — Restes Gate B toujours ouverts.** Sauvegarde chiffrée `apf-offline-secrets.tar.gpg` : transfert hors VPS et vérification du déchiffrement à confirmer par le propriétaire avant suppression des clairs ; DEC-020 à consigner formellement ; script de provisionnement des autorités à corriger (PKCS#8) ; visibilité/accès Actions des 5 packages GHCR `ci-mirror/*` (#1474) à confirmer.
- **R-P12 — Registre rattrapé par ce lot.** Les lignes IMP-027 à IMP-033 de [07-suivi.md](07-suivi.md) étaient restées « à faire / en cours » alors que les lots étaient mergés (écart relevé à IMP-033) ; elles sont mises à jour par le présent lot.

## 5. Décisions du propriétaire (27 décembre 2026)

- **D-034-1 — Bêta fermée : aucune ouverture avant la version publique 1.0.0.** Le canal APF Dev actuel est un canal **propriétaire mono-appareil** : artefact hébergé sur GitHub Actions (lien accessible avec un accès au dépôt), enrôlement d'appareil par clé unique, un seul parc servi à la fois. Le propriétaire a tranché le 27/12/2026 : **il n'ouvrira pas la bêta avant la version publique 1.0.0 ; le pilote reste lui seul.** La procédure préparée ([16-imp-034-beta-fermee-anonyme.md](16-imp-034-beta-fermee-anonyme.md)) reste documentée pour plus tard, explicitement non activée ; rien n'a été publié ni ouvert, et aucun tiers ne sera enrôlé avant la 1.0.0.
- **D-034-2 — Gate P : GO.** Le propriétaire a donné le **GO Gate P le 27 décembre 2026** : la gate C/P est **franchie**. L'évidence Android/propriétaire est complète pour le périmètre pilote ; les restes R-P1 à R-P12 (§4) **restent ouverts** et sont acceptés comme dettes des trains suivants — le GO ne les présente pas comme soldés.
- **D-034-3 — Version de clôture : 0.2.4 conservée ; prochain train = 0.3.** La clôture du pilote reste en **0.2.4** (réel du train, aucun bump appliqué par ce lot). Le prochain train (refonte graphique) sera le **train 0.3** : le bump en 0.3 sera appliqué au premier lot de la refonte.

## 6. Suite prévue après décision

Selon le cap déjà décidé par le propriétaire : **refonte graphique de l'app juste après IMP-034 — ce sera le train 0.3** (bump en 0.3 appliqué à son premier lot), calée sur la nouvelle identité du site (clair + sombre, maquettes sur vrais écrans validées avant le code), puis train V1 Android (IMP-035 et suivants, dont la distribution publique des packs signés IMP-039 et, en lot Web séparé, la publication d'`assetlinks.json` qui solderait MOB-APP-08). Aucune ouverture de bêta avant la version publique 1.0.0 (D-034-1).

---

*Rapport rédigé le 27 décembre 2026. Gate C/P : **franchie — GO du propriétaire le 27 décembre 2026**, restes R-P1 à R-P12 ouverts et acceptés comme dettes des trains suivants.*
