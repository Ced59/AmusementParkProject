# Étape 6 — Horaires et événements nommés

Objectif : intégrer les horaires vérifiés et les exceptions datées sans inventer de calendrier ni transformer des périodes génériques en événements éditoriaux.

## Lire avant de commencer

- `park-data-integration-orchestrator.md`
- `park-graph-upsert-enums.md`
- `04-rich-descriptions-localization.md` pour les libellés publics

## État de référence requis

Dans les deux modes, utiliser le registre consolidé, sans nouvel export complet. Si des images doivent illustrer un événement historique, leurs IDs doivent provenir d’une réponse exploitable ou d’un export ciblé de la section `Images`, à moins qu’elles ne soient créées dans le même JSON.

## Applicabilité selon le statut

Lire `park.status` dans l’export avant toute recherche de calendrier. Seul `Operating` autorise la création ou la mise à jour de `openingHours`.

Pour `Planned`, `UnderConstruction`, `TemporarilyClosed`, `ClosedDefinitively` et `Cancelled` :

- ne pas livrer de section `openingHours` ;
- ne pas recycler d’anciens horaires pour suggérer une ouverture actuelle ;
- conserver les dates d’annonce, chantier, fermeture ou annulation dans les champs du parc ou à l’étape 8 ;
- conclure explicitement « étape 6 non applicable au statut courant », puis évaluer l’étape 7.

## Sources à privilégier

- Calendrier officiel du parc.
- Page officielle d’horaires.
- Communiqué officiel pour un événement nommé.
- Source locale fiable si le parc n’a pas de calendrier détaillé.

Pour les horaires actuels ou futurs, vérifier les sources au moment de la génération.

## Ce qui va dans `openingHours`

Utiliser `openingHours` pour :

- règles régulières sur une période ;
- jours d’ouverture ;
- jours de fermeture ;
- horaires d’ouverture et fermeture ;
- admissions tardives si disponibles ;
- exceptions datées ;
- libellés et raisons localisés.

Ne pas mettre ces informations dans les descriptions du parc.

Ne pas inventer un calendrier complet à partir d’une information partielle. Distinguer période d’ouverture, jours d’ouverture, horaires, dernières admissions et fermetures exceptionnelles. Documenter les incertitudes dans `metadata.notes`.

## Libellés visibles dans le calendrier

Les champs `openingHours.regularRules[].labels`, `openingHours.regularRules[].reasons`, `openingHours.dateOverrides[].labels` et `openingHours.dateOverrides[].reasons` alimentent les informations visibles sur les jours du calendrier public.

Ils doivent servir à faire ressortir une information spéciale utile au visiteur :

- événement nommé ;
- nocturne nommée ;
- horaires Halloween, Noël ou festival identifié ;
- fermeture exceptionnelle datée ;
- ouverture exceptionnelle datée ;
- condition temporaire vraiment spécifique à la période affichée.

Ne jamais remplir ces champs avec des commentaires généraux répétés sur tous les jours ou sur une longue période normale. Ces commentaires noient les vrais événements dans le calendrier.

Interdits dans `labels` et `reasons` :

- “horaires officiels actuels” ;
- “horaires officiels des attractions” ;
- “parc ouvert selon le calendrier officiel” ;
- “période renseignée” ;
- “haute saison” ou “saison estivale” sans nom d’événement ;
- commentaire de source, d’audit ou de prudence ;
- information qui serait identique sur presque tous les jours d’ouverture.

Si une règle ne fait que décrire les horaires normaux, laisser `labels` et `reasons` vides. Mettre les remarques de source ou de prudence dans `openingHours.notes` ou `metadata.notes`, pas dans les informations affichées par jour.

Si un libellé apparaît sur de nombreux jours, il doit correspondre à un événement nommé ou à une exception clairement identifiable. Sinon, le retirer.

## Événements nommés

Un événement nommé peut être intégré s’il est clairement identifié par le parc ou une source fiable :

- Halloween ;
- Noël ;
- nocturne nommée ;
- festival nommé ;
- saison ou célébration officielle avec nom propre ;
- fermeture exceptionnelle datée et documentée.

Ne pas créer d’événement pour :

- “ouverture estivale” générique ;
- simple haute saison ;
- week-end prolongé non nommé ;
- variation horaire sans identité publique ;
- promotion tarifaire, qui relève de la grille et des conditions de l’étape 7 lorsqu’elle est encore valable.

Les événements nommés liés au calendrier vont d’abord dans `openingHours.labels` ou `openingHours.reasons`. Ils deviennent des événements `history` seulement s’ils ont une valeur durable pour l’histoire du parc.

## Horizon obligatoire du calendrier

Pour un parc `Operating`, parcourir tout l’horizon futur que la source officielle rend effectivement consultable au moment de la vérification. Ne pas s’arrêter à la première semaine, aux sept ou huit premiers jours, au mois actuellement affiché ou au premier écran d’un calendrier paginé lorsque les mois suivants sont disponibles. Le lot couvre chaque date officielle depuis le premier jour vérifié jusqu’au dernier jour publié par la source, fermetures comprises.

Cette règle n’autorise aucune extrapolation : si la source officielle ne publie réellement qu’une courte période, conserver seulement cette période et documenter la limite exacte, l’URL et la date de vérification. Pour un parc majeur, une fenêtre courte exige une seconde recherche sur les autres calendriers officiels de la destination et reste un bloqueur si davantage de dates étaient accessibles mais n’ont pas été intégrées.

Après génération, développer les règles en dates civiles dans le fuseau du parc et annoncer : première date, dernière date, nombre de jours inclus, dates sans règle et dates couvertes plusieurs fois. Zéro date manquante et zéro chevauchement sont requis à l’intérieur de l’horizon revendiqué, sauf exception datée explicitement représentée par le modèle.

## Horaires habituels sans période datée

Si la source publie uniquement des jours de semaine et des heures, utiliser `openingHours.weeklyRules`. Chaque règle contient `id`, `daysOfWeek`, `isClosed`, `timeRanges`, `sortOrder` et éventuellement `labels` et `reasons` localisés. Elle ne contient jamais `startDate` ni `endDate` ; les périodes réellement datées restent dans `regularRules` et les exceptions dans `dateOverrides`.

Conserver le fuseau, la source et la vérification réelle. Un jour absent reste inconnu ; ne jamais le convertir en fermeture. Les plages d’un même jour sont réunies dans une seule règle hebdomadaire, sans chevauchement. Le calendrier public affiche séparément ces horaires habituels et les dates confirmées : aucune couverture future, date limite ou certitude « ouvert maintenant » n’est déduite du seul rythme hebdomadaire.

Le lot `openingHours` représente le planning complet : conserver aussi les règles datées, hebdomadaires et exceptions existantes lorsqu’elles restent valides. Vérifier le round-trip dans l’export final. À l’audit, rapporter les jours de semaine renseignés et absents séparément de la couverture civile ; ne pas présenter des horaires habituels comme un calendrier annuel complet, ni les substituer à des dates officielles effectivement disponibles.

## Rythme hebdomadaire borné par la source

Exception encadrée à la section précédente : si la source officielle publie le rythme hebdomadaire avec des dates de début et de fin de validité explicites (par exemple « du 5 septembre 2026 au 28 juin 2027, ouvert les mercredis, samedis et dimanches de 10 h à 19 h »), ce rythme peut être converti en règles datées `regularRules`. Cette conversion est une transcription de ce que la source affirme sur la période, pas une extrapolation.

Conditions cumulatives :

- expansion strictement à l’intérieur des bornes publiées : aucun jour daté avant la date de début ni après la date de fin, même si le rythme semble se poursuivre au-delà ;
- exceptions énoncées par la source pour la période respectées : représenter les fermetures ou ouvertures particulières mentionnées en `dateOverrides` ou dans les règles, ne jamais les ignorer ;
- jours de semaine et plages horaires repris tels que publiés, sans jour ajouté : un jour absent du rythme reste inconnu, jamais fermé ;
- formulation exacte de la source conservée dans la note interne : citer le passage qui borne la période, avec l’URL et la date de vérification, dans `metadata.notes` ou `openingHours.notes` — jamais dans `labels` ou `reasons`.

Si la source ne borne pas explicitement la période (rythme présenté comme habituel, sans dates), aucune conversion : le rythme reste dans `weeklyRules` selon la section précédente. En cas de doute sur les bornes, traiter la source comme non bornée.

## Forme des horaires

- `timeZoneId` obligatoire et cohérent avec le pays.
- Dates au format `YYYY-MM-DD`.
- Heures au format `HH:mm`.
- `daysOfWeek` en valeurs anglaises compatibles enum, par exemple `Monday`.
- Les valeurs possibles de `daysOfWeek` sont listées dans `park-graph-upsert-enums.md`.
- `labels` et `reasons` localisés avec les 8 langues quand le libellé est public.
- `lastVerifiedAtUtc` renseigné si la date de vérification est connue.
- Ne pas utiliser les anciens champs singuliers `label` ou `reason` : utiliser toujours `labels` et `reasons` avec `languageCode` et `value`.

## JSON attendu

Section principale : `openingHours`.

```json
{
  "documentType": "AmusementParkParkGraphUpsert",
  "schemaVersion": "2026-09-05",
  "mode": "merge",
  "metadata": {
    "source": "codex-opening-hours",
    "targetParkId": "id-du-parc",
    "targetParkName": "Nom du parc",
    "step": "06-opening-hours",
    "notes": "Horaires vérifiés sur le calendrier officiel le 2026-06-30."
  },
  "identity": {
    "parkId": "id-du-parc",
    "name": "Nom du parc"
  },
  "openingHours": {
    "parkId": "id-du-parc",
    "timeZoneId": "Europe/Paris",
    "sourceUrl": "https://example.com/horaires",
    "notes": "Ne contient pas les tarifs.",
    "lastVerifiedAtUtc": "2026-06-30T00:00:00Z",
    "regularRules": [
      {
        "startDate": "2026-10-01",
        "endDate": "2026-10-31",
        "daysOfWeek": ["Saturday", "Sunday"],
        "isClosed": false,
        "labels": [
          { "languageCode": "fr", "value": "Week-ends d’Halloween" }
        ],
        "reasons": [
          { "languageCode": "fr", "value": "Horaires liés à l’événement Halloween du parc." }
        ],
        "sortOrder": 10,
        "timeRanges": [
          { "opensAt": "10:00", "closesAt": "22:00", "closesNextDay": false }
        ]
      }
    ],
    "dateOverrides": []
  }
}
```

## Contrôles avant livraison

- Aucun tarif n’est ajouté.
- Aucune saison générique n’est transformée en événement historique.
- Les exceptions datées ont une source.
- Les libellés publics sont localisés.
- `labels` et `reasons` ne contiennent que des événements nommés, exceptions datées ou informations temporaires vraiment utiles sur le jour affiché.
- Aucun commentaire général n’est répété sur les jours normaux du calendrier.
- Les `daysOfWeek` utilisent uniquement les valeurs canoniques de `park-graph-upsert-enums.md`.
- Le calendrier n’est pas extrapolé au-delà des sources.
- Toute conversion d’un rythme hebdomadaire en règles datées reste dans les bornes explicites de la source, ses exceptions énoncées sont respectées et sa formulation exacte est citée dans la note interne avec l’URL et la date de vérification.
- Le calendrier couvre tout l’horizon futur réellement accessible dans la source officielle, sans arrêt arbitraire après une semaine ou un mois affiché.
- La plage inclusive, le nombre de jours, les dates non couvertes et les chevauchements ont été calculés ; aucune lacune ou collision silencieuse ne subsiste dans l’horizon annoncé.
- Les fermetures exceptionnelles ne sont pas confondues avec une fermeture définitive du parc.

## Après Apply

Avant de traiter les tarifs, contrôler la réponse Apply, intégrer ses résultats au registre consolidé et continuer sans export complet ; demander uniquement un export ciblé si un identifiant ou une réponse ambiguë l’exige. L’export complet frais reste réservé au passage vers l’étape 9.

À la fin de la réponse, ajouter `Pertinence de la prochaine étape` pour l’étape 7 — Tarifs actuels. Elle est `utile` uniquement pour un parc `Operating` dont des tarifs actuels fiables peuvent être vérifiés. Pour tout autre statut, la déclarer non applicable, puis évaluer l’étape 8 — Histoire du parc et des parkItems. En mode ChatGPT, attendre la décision utilisateur ; en mode Codex autonome, consigner la non-applicabilité et continuer selon l’orchestrateur.
