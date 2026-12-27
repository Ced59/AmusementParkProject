# IMP-033 — Grille de recette physique (accessibilité, langues, terrain)

Recette à exécuter par le propriétaire sur l'appareil physique (S24 Ultra), sur le
candidat APF Dev exact indiqué dans la PR IMP-033. Chaque étape donne l'écran, le
geste et le résultat attendu. Cocher chaque ligne ; tout écart est noté avec une
capture et l'étape concernée, puis rapporté dans la PR avant merge.

Ce que cette grille ne demande PAS de re-vérifier à la main, car déjà prouvé par
les tests automatisés du lot et des lots précédents : le parcours fonctionnel
complet (test `PilotFieldJourneyTest` : pack → visite tours/spectacle/repas →
pause → correction → survie à un redémarrage simulé → fin → récapitulatif →
carnet → réouverture), l'intégrité et la restauration de session (IMP-032),
la complétude des chaînes (325 clés × 8 langues, audit du lot) et les contrastes
de la palette (test `ApfThemeTest`, tous les couples texte ≥ 4,5:1, clair et
sombre). La grille couvre ce que seuls les yeux, les oreilles et le téléphone
du propriétaire peuvent valider.

## 0. Préparation

1. Installer le candidat indiqué dans la PR par-dessus le build précédent,
   sans désinstaller : les visites et le journal existants doivent survivre.
2. Vérifier que le pack Le Fleury est installé (écran « Moi » →
   « Mes téléchargements »). Sinon, le télécharger une fois en Wi-Fi.
3. Noter le temps de la **première action utile** au premier lancement :
   ouvrir l'app, puis démarrer ou reprendre une visite. Attendu : aucune
   étape bloquante, aucun compte demandé, l'action est atteignable
   immédiatement après l'ouverture du catalogue local du parc.

## A. TalkBack (lecteur d'écran) — parcours complet sans regarder l'écran

Activer TalkBack (Réglages → Accessibilité → TalkBack). Réaliser tout le
parcours par balayages et double-tap, en écoutant les annonces.

| # | Étape | Résultat attendu |
|---|---|---|
| A1 | Naviguer dans la barre du bas (Accueil / Explorer / Moi) | Chaque onglet est annoncé avec son nom et son état sélectionné |
| A2 | Ouvrir « Moi », atteindre le panneau de visite | Les titres sont annoncés comme titres ; les états (en cours, en pause) sont lus, pas seulement affichés |
| A3 | Démarrer une visite (ou reprendre celle en cours) | Le bouton est annoncé par son libellé complet ; après activation, le nouvel état est annoncé |
| A4 | Ouvrir le catalogue local du Fleury, atteindre une attraction | Chaque lieu est un élément activable annoncé par son nom ; le bouton d'enregistrement annonce le type (« Enregistrer le tour », repas, spectacle…) |
| A5 | Enregistrer un tour, un repas et un spectacle | Chaque enregistrement est confirmé à l'oreille (le compteur ou l'état change de façon annoncée) ; aucun enregistrement ne se perd |
| A6 | Ouvrir la carte des marqueurs | La carte est annoncée par sa description (« Carte hors ligne des lieux du parc. Les marqueurs sont aussi dans la liste ci-dessous… ») ; la liste équivalente est atteignable et entièrement utilisable au lecteur d'écran |
| A7 | Dans le journal, corriger l'heure d'une entrée puis en supprimer une | Les champs heure/minute sont annoncés par leur libellé ; la confirmation de suppression est lisible et annulable |
| A8 | Mettre en pause, reprendre, puis terminer la visite | La confirmation de fin est annoncée ; le récapitulatif (compteurs par type, durée) est lu en entier et correspond au journal |
| A9 | Ouvrir le carnet, consulter le journal de la visite terminée | Le journal est lu en lecture seule : aucune action de correction n'est proposée ; le bouton « Rouvrir cette visite » est présent et annoncé |

**Bloquant :** toute tâche essentielle impossible au seul lecteur d'écran,
tout bouton sans libellé, tout état seulement visuel. Désactiver TalkBack
après la section.

## B. Les huit langues à l'écran

Pour chaque langue du téléphone — **français, anglais, allemand, espagnol,
italien, néerlandais, polonais, portugais** (Réglages → Langue du système,
l'app suit la langue du téléphone) — ouvrir et lire :

1. Accueil et tableau de bord de visite.
2. Catalogue local du parc (liste + fiche d'un lieu).
3. Panneau de visite, journal, écran de correction d'heure.
4. Confirmation de fin, récapitulatif et carnet.
5. Écran « Moi » (confidentialité, téléchargements).

À vérifier dans chaque langue : **aucun texte en anglais résiduel** hors noms
propres et attribution « Données Amusement Parks Fan » ; **tutoiement
partout** (tu/du/jij/ty…, jamais vous/Sie/usted) ; accents et caractères
propres à la langue présents (ż, ł, ą en polonais ; ñ en espagnol ; ä/ö/ü en
allemand…) ; **aucun libellé tronqué ni débordant** de son bouton ou de sa
carte, y compris les mots longs allemands et polonais.

**Bloquant :** une chaîne manquante affichée en anglais, un vouvoiement,
un texte coupé qui cache une action.

## C. Tailles de texte et orientation

Réglages → Taille de police. Refaire l'écran « visite + journal » à chaque
palier, en portrait puis en paysage :

| Palier | Résultat attendu |
|---|---|
| 100 % | Rendu de référence, identique aux lots précédents |
| 130 % | Tout reste lisible et atteignable par défilement, rien ne se chevauche |
| 150 % | Les boutons grandissent avec le texte ; les actions restent entièrement visibles après défilement |
| 200 % | Aucun texte coupé au milieu d'une action, aucun débordement horizontal ; le journal et le carnet défilent jusqu'au bout |

**Bloquant :** une action devenue inatteignable ou un texte essentiel coupé
à un palier quelconque. Revenir ensuite au palier habituel.

## D. Parcours terrain complet (conditions réelles)

En extérieur si possible, sinon en conditions équivalentes :

1. **Mode avion activé** : ouvrir l'app, le pack, démarrer une visite,
   enregistrer un tour, un repas et un spectacle. Attendu : tout fonctionne,
   aucun message d'erreur réseau, aucune attente.
2. **GPS** : sur la carte, toucher « Me localiser ». (a) Permission accordée :
   la position et la distance en ligne droite du marqueur le plus proche
   s'affichent, libellées comme distance à vol d'oiseau, jamais comme un
   itinéraire. (b) Permission refusée : le refus est affiché calmement, la
   carte et la liste restent entièrement utilisables. (c) Localisation
   coupée dans les réglages : même comportement, aucun blocage.
3. **Pause longue** : mettre la visite en pause, verrouiller le téléphone
   10 minutes, reprendre la visite. Attendu : état et journal intacts.
4. **Redémarrage du téléphone** avec la visite en cours : à la réouverture,
   visite et journal restaurés à l'identique (déjà recetté en IMP-032,
   à reconfirmer sur ce candidat).
5. **Fin de visite** : terminer, vérifier le récapitulatif contre le journal
   (compteurs par type, lieux distincts, durée réelle), puis rouvrir la
   visite depuis le carnet et enregistrer un service ; terminer à nouveau.
6. **Soleil et une main** (qualitatif) : en pleine lumière, vérifier que les
   états (en cours / en pause, compteurs) restent lisibles ; à une main,
   vérifier que démarrer, enregistrer et mettre en pause sont atteignables
   sans changer de prise. Noter tout point faible, sans bloquer le lot sauf
   illisibilité franche.

## E. Contextes et cas limites

| # | Contexte | Résultat attendu |
|---|---|---|
| E1 | Aucun pack installé (nouvelle installation sur un second appareil ou après retrait du pack) | L'app s'ouvre, propose le téléchargement ; une visite existante reste gérable depuis « Moi » même sans pack |
| E2 | Lien profond : ouvrir `https://amusement-parks.fun/fr/park/4e0155db-9dbf-4755-a32f-0cc8950d61c4/le-fleury` | La fiche du Fleury s'ouvre dans l'app ; un lien vers un parc inconnu affiche l'écran dédié sans divulgation, avec repli Web |
| E3 | Plan officiel (surface IMP-025) | Le repli « droits absents » s'affiche explicitement ; les boutons Carte et Liste fonctionnent ; aucun plan inventé |
| E4 | Visite oubliée : laisser une visite ouverte, avancer la date du téléphone au lendemain, rouvrir l'app | Le rappel de visite oubliée s'affiche sur l'Accueil et le panneau de visite ; la visite n'est PAS fermée automatiquement ; remettre la date ensuite |
| E5 | Changement de jour pendant une visite | La visite reste ouverte et utilisable ; aucune fin automatique à minuit |

## Critères de passage

- Aucun bloquant des sections A à E.
- Aucune tâche essentielle perdue à un palier de taille de texte, dans une
  langue ou dans un contexte (avion, GPS refusé, sans pack).
- Les points faibles non bloquants (soleil, une main, libellés longs) sont
  listés dans la PR et arbitrés par le propriétaire : correction dans le lot
  ou ticket séparé.

## Limites assumées du pilote (à ne pas re-signaler comme des défauts)

- iOS : qualification simulateur uniquement, aucune recette iPhone physique ;
  la carte iOS affiche le repli liste (MapLibre iOS non qualifié).
- Le fond de carte est un fond de repères sans tuiles (droits Essential
  DEC-019) ; le plan officiel n'est pas affiché (droits absents).
- L'état « données de visite protégées » (IMP-032) n'est pas reproductible
  en recette simple : il est prouvé par les tests d'injection de fautes.
