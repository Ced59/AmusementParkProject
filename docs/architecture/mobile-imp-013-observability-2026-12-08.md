# IMP-013 / IMP-013A — diagnostics locaux privés

PR #1436, version marketing 0.1.5. **Recette physique, CI et revue du HEAD exact obligatoires ; aucune mesure ni budget déclaré atteint.**

## Périmètre du candidat

- Dev uniquement : Moi > Diagnostics locaux. Production/staging ne créent ni instrumentation de catalogue ni sonde Android ; aucune activation de diagnostic en production. Une activation future en production exigerait une autorisation temporaire, révocable, auditée et un consentement distinct.
- Activation volontaire, session mémoire, 128 dernières opérations, résultats agrégés nearest-rank p50/p95. Désactivation/effacement invalident les mesures en cours. Aucun SDK payant, stockage de télémétrie, transfert automatique, identifiant, requête, ID de parc, URL, log brut, coordonnée ou journal.
- Rapport texte ou JSON sélectionnable. Version, build, plateforme, version majeure OS et SDK Android (valeurs bornées) ; absence de pack et de schéma signalée explicitement. Les SHA et provenance du candidat sont vérifiés par la chaîne de distribution, non inventés dans le rapport.
- Profil Android lancé séparément après activation : instantané PSS processus, jusqu'à 16 sorties historiques de l'application via API 30+ (crash, crash natif, ANR, pas un taux), 10 secondes de FrameMetrics de fenêtre, 512 durées maximum, p50/p95/max, callbacks perdus et cap explicites. Une perte de focus observée invalide les frames. Listener retiré lors de la fin/annulation. Aucun contenu de vue ou trace de crash. Métriques indisponibles = null/n/a. iOS ne prétend pas disposer de cette sonde.
- Durées catalogue incluent politique/cache ; ni HTTP brut, ni TTID/TTFD. Les frames de fenêtre ne mesurent pas les FPS GPU. Le PSS est un instantané, pas une preuve d'absence de fuite. Le profilage lui-même a un coût à mesurer.

## Recette sur appareil Android

1. Installer le candidat APF Dev signé par-dessus le précédent, sans désinstallation. Vérifier version/build contre les preuves de distribution.
2. Moi : diagnostics visibles, désactivés par défaut. Activer, rechercher un parc, ouvrir une fiche, passer en mode avion, réessayer puis revenir en ligne.
3. Vérifier agrégats, catégories fermées, version/build et OS ; basculer JSON, copier les deux formats sur action volontaire, vérifier l'absence de requêtes/identifiants/coordonnées.
4. Lancer le profilage, naviguer/défiler pendant dix secondes, revenir dans Moi. Vérifier mémoire et frames ou indisponibilité explicite. Refaire en quittant l'application et en effaçant/désactivant durant la mesure : aucun résultat tardif de l'ancienne génération.
5. Fermer puis relancer : opt-in et mesures non persistés. Vérifier absence du panneau en production/staging dans les preuves de build/test, ne pas distribuer de production.

## Profilage de démarrage reproductible (optionnel sur PC)

Le script `MOBILE/tools/measure-apf-dev-startup.ps1` réutilise la méthode du spike avec le vrai composant actuel, validation version/build, SHA déclaré et garde-fou mode avion/Wi-Fi désactivé. Installer le candidat signé, revenir à l'accueil, activer le mode avion et couper le Wi-Fi avant exécution. Le script ne modifie aucun réglage et ne supprime aucune donnée ; il force uniquement l'arrêt de l'application Dev entre les lancements.

```powershell
.\MOBILE\tools\measure-apf-dev-startup.ps1 -Serial '<local>' -ExpectedVersion '0.1.5' -ExpectedBuild <code> -DeclaredSourceSha '<SHA>' -ConfirmOfflineHome
```

Le JSON donne n/p50/p95 du proxy `am start -W TotalTime`, PSS après boucle et SDK ; pas de serial, modèle, dumps ou logs bruts. Le SHA est déclaré par l'opérateur, à confronter à l'artefact signé ; aucun résultat n'est inventé. Ce n'est pas Macrobenchmark ni TTFD. Les mesures de la vraie UI utile locale avec pack sont à qualifier lorsque le pack existe. Comparer les scénarios répétés à conditions identiques ; ne pas assimiler une mesure à une preuve d'absence de fuite.

## Preuves restantes avant clôture

Démarrage froid TTID/TTFD, Macrobenchmark/profilage reproductible release, overhead comparé opt-in/off, mesures VPS CPU/RAM/taux d'échec sur scénario borné autorisé (pas de stress test), vérification de non-accessibilité production et provenance exacte du build, revue Codex et CI. Aucun MOB-OPS-01/04 ni BUD déclaré acquis. Le prérequis API IMP-012 n'a pas de preuve de déploiement VPS (job skipped) : ne pas activer de politique distante. Pas de nouveau coût ni déploiement Web. Repli immédiat en désactivant la mesure, aucune migration.
