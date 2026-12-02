# Photographies des standalone — contrôle public du 2 décembre 2026

Le contrôle des **490 identifiants standalone publiés distincts** du backlog mondial donne :

| Photos propres publiées | Fiches |
| --- | ---: |
| Aucune | **4** |
| Une | **41** |
| Deux ou plus | **445** |
| Total | **490** |

Les 490 requêtes à `/api/images/STANDALONE_ATTRACTION/{siteId}/STANDALONE_ATTRACTION?page=1&size=1` ont répondu en HTTP 200. Quatre références documentaires à une fiche déjà publiée ont été dédoublonnées par `siteId`. Le champ `pagination.totalItems` compte les images publiées attachées à la fiche ; il ne certifie pas à lui seul leur pertinence visuelle ni leurs droits. [Résultats complets par identifiant](evidence/standalone-photo-coverage-20261202/audit.json).

## Quatre fiches publiques sans photo propre

| Pays | Fiche | Prochaine action |
| --- | --- | --- |
| Émirats arabes unis | [The Dubai Balloon at Atlantis](countries/AE.md) | Trouver une vue du ballon précis avec licence de republication vérifiable ; l'exploitant publie des photos, sans autorisation de réutilisation établie. |
| Autriche | [Speed-Gleit-Bahn](countries/AT.md) | Trouver une photo exacte de la piste de Stoaninger Alm avec licence vérifiable. |
| Canada | [Eagle’s Flight ZipTour](countries/CA.md) | Trouver une photo exacte de la tyrolienne de Mount Washington avec licence vérifiable. |
| Corée du Sud | [Arii Hills Zipwire](countries/KR.md) | Clarifier les conditions de réutilisation de la vue exacte de la galerie KTO, ou trouver une autre vue exacte libre. |

Le précédent contrôle du 29 novembre portait sur 466 identifiants : le présent contrôle ajoute les fiches publiées depuis et maintient ces quatre lacunes. Une consultation publique des images ne constitue pas un nouvel `Apply` ou `ImportPhoto` : les dates `lastDataIntegrationAt` restent inchangées. Les annonces Facebook déjà publiées ne sont pas répétées lors d'un apport photographique.
