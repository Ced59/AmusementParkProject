# ADR — Socle technologique mobile Amusement Parks Fun

- Date : 3 décembre 2026.
- Statut : **accepté (choix du framework)** ; faisabilité et dépendances à vérifier.
- Décision produit : Android d’abord, iPhone ensuite, sans recommencer l’application.
- Portée : choix d’architecture mobile ; ne vaut pas autorisation de développer ni de publier.

## Contexte

Le Web Angular SSR reste le catalogue éditorial indexable et le back-office. Le backend .NET conserve la source de vérité, les permissions et les règles métier. Le Mobile est un compagnon de visite natif, rapide, utilisable hors réseau, avec carte, GPS et journal. Les futures capacités système (push, geofencing, appareil photo, widgets, wearables, NFC) ne sont pas des engagements de MVP.

Le projet est maintenu avec des ressources limitées et l’environnement de développement initial est Windows. Le coût d’exploitation et le nombre de codebases doivent rester maîtrisés.

## Options examinées

| Option | Avantage | Limite pour ce produit |
|---|---|---|
| Kotlin + Jetpack Compose / Swift + SwiftUI | Contrôle maximal des deux OS | Deux interfaces et davantage de logique à maintenir |
| Kotlin Multiplatform + Compose Multiplatform | Android natif, partage sélectif du code et UI, accès direct aux SDK Android | Apprentissage Kotlin/Gradle ; maturité des intégrations iOS et cartographiques à éprouver |
| .NET MAUI | C# connu, contrôles natifs, outillage .NET | Bindings et intégrations spécifiques à vérifier pour la carte offline et fonctions OS ; pas de partage d’assemblies serveur |
| Flutter | UI cohérente, moteur graphique propre, écosystème | Dart et adaptateurs natifs nécessaires ; moins aligné avec l’approche Android-first |
| React Native | TypeScript connu, UI native | Runtime JS et dépendances natives supplémentaires à maîtriser |
| Ionic/Capacitor ou Blazor Hybrid | Réutilisation des compétences et du Web | WebView comme socle, contraire à la direction produit retenue |

La comparaison est qualitative. Aucun benchmark réel ne justifie à ce stade un classement absolu de performances.

## Décision

Adopter Kotlin Multiplatform pour la logique et Compose Multiplatform pour la présentation réutilisable. Jetpack Compose est le socle Android ; des adaptateurs natifs Android/iOS ou des écrans iOS spécifiques sont permis lorsque le partage n’apporte pas de valeur. L’interface principale n’est pas une WebView.

Le mobile reste dans le monorepo, sous `MOBILE/`, séparé de `API/` et `FRONT/`. Les frontières Domain, Application, Infrastructure et Presentation sont logiques d’abord. commonMain est indépendant des SDK spécifiques et des assemblies serveur ; Android/iOS fournissent les capacités concrètes. HTTP/OpenAPI reste la frontière avec le backend. Les invariants serveur ne sont jamais dupliqués pour créer une vérité concurrente.

Le choix porte sur KMP et CMP uniquement. MapLibre Native (ou adaptateur Compose après preuve), Room/SQLite, Ktor Client, coroutines/Flow, kotlinx.serialization, Material 3 personnalisé, DI légère et GitHub Actions sont des pistes à confirmer. Les versions, SDK minimums, fournisseur de fonds cartographiques, format des packs, identité et sécurité feront l’objet d’arbitrages et de tests. Pas d’abonnement tiers obligatoire sans accord ; open source ne signifie pas hébergement cartographique gratuit.

## Conséquences et validation

- Android-first n’est pas Android-only : compilation commune iOS dès le spike, runner macOS/Xcode, iPhone réel et signature avant diffusion Apple.
- La roadmap doit remplacer les références MAUI actives, pas supprimer l’historique des choix.
- Performance : mesurer une build release sur appareil Android représentatif (démarrage, temps d’accès local, fluidité, mémoire, taille, batterie, trafic, CPU VPS). Les objectifs initiaux de 1,5 s de démarrage, 60 FPS, 200 ms d’ouverture locale et 50 Mo de téléchargement initial sont proposés, à mesurer et ajuster, pas des garanties.
- Prototype isolé ECO-A02 : appel public, carte native et superpositions, GPS premier plan, pack SQLite atomique, mode avion, reprise, refus de permission, accessibilité, AAB signé et compilation iOS.
- Les plans officiels et fonds de carte doivent être licenciés pour l’usage envisagé. Ne jamais télécharger massivement les tuiles publiques OSM.
- CI distincte par plateforme et versions de stores indépendantes de la version Web.
- La décision peut être revue si la faisabilité native, le hors-ligne, le coût ou la compatibilité iOS constituent un blocage démontré. .NET MAUI reste un repli, pas une implémentation parallèle.

## Coût de sortie

Faible avant le spike : documentation et prototype isolé. Plus important après création des écrans, persistance, synchronisation et adaptateurs natifs. Minimiser ce risque par les contrats HTTP, le format de pack versionné, des tests de contrat et des frontières de plateforme. Une migration de framework nécessiterait de réimplémenter le client ; aucune migration du backend ou du Web n’est attendue.

Réexamen à la gate ECO-A02 (et avant publication iOS si les contraintes changent). Aucun prototype, benchmark, build, test sur appareil ni publication n’est réputé effectué par cet ADR.

## Suite

[Audit fonctionnel Web/API](mobile-existing-capabilities-audit-2026-12-03.md), puis périmètre produit exhaustif, parcours UX, roadmap découpée et validation avant implémentation. Voir la [roadmap écosystème](../roadmaps/mobile-ecosystem-roadmap.md).
