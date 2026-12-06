# IMP-007 — Inventaire de dépendances et qualification des notices

Date : 6 décembre 2026. **Qualification partielle, Gate A non franchie.** Complément indépendant de la [PR #1423](https://github.com/Ced59/AmusementParkProject/pull/1423), sans modification de son HEAD ni du binaire testé. Aucun nouvel APK nécessaire pour ce dossier, aucun coût engagé, aucune publication store ou Web.

## 1. Provenance et inventaire vérifié

- Code du candidat physique : `65a4c46a24babf4b532bd350d2742d903da8c9a2`, APF Dev 0.0.3/10043.
- [CI source 47687678618](https://github.com/Ced59/AmusementParkProject/actions/runs/47687678618) et [archive de build 16003728632](https://github.com/Ced59/AmusementParkProject/actions/runs/47687678618/artifacts/16003728632) téléchargée et examinée.
- `android-dependencies.txt` (Gradle `:androidApp:dependencies --configuration releaseRuntimeClasspath`), SHA-256 `b3f64c708dafa52ca24035823995c916b7a7eea8f120c5b907425297f8d93cee`.
- Extraction locale : **170 coordonnées GAV distinctes**, 55 groupes, 226 lignes de contraintes exclues, projet local :shared exclu ; versions substituées par Gradle retenues, y compris les lignes sans version demandée ; aucune ligne de dépendance externe non interprétée. Les variantes et BOM restent dans l'inventaire de scan conservateur. Ce n'est pas le nombre de bibliothèques effectivement embarquées, ni un graphe iOS, ni un SBOM complet avec relations et licences.
- AAB : inspection des entrées natives (libmaplibre.so et libandroidx.graphics.path.so pour arm64-v8a, armeabi-v7a, x86, x86_64), de six entrées LICENSE AndroidX et de dependencies.pb. Ce dernier fichier n'a pas été décodé. Absence d'une notice dans cette liste ne prouve pas une violation, mais justifie un contrôle de distribution.

### Coordonnées résolues (groupe Maven / artefact@version)

- `androidx.activity` : `activity@1.10.1`, `activity-compose@1.10.1`, `activity-ktx@1.10.1`
- `androidx.annotation` : `annotation@1.9.1`, `annotation-experimental@1.4.1`, `annotation-jvm@1.9.1`
- `androidx.arch.core` : `core-common@2.2.0`, `core-runtime@2.2.0`
- `androidx.autofill` : `autofill@1.0.0`
- `androidx.collection` : `collection@1.5.0`, `collection-jvm@1.5.0`, `collection-ktx@1.5.0`
- `androidx.compose.animation` : `animation@1.10.5`, `animation-android@1.10.5`, `animation-core@1.10.5`, `animation-core-android@1.10.5`
- `androidx.compose.foundation` : `foundation@1.10.5`, `foundation-android@1.10.5`, `foundation-layout@1.10.5`, `foundation-layout-android@1.10.5`
- `androidx.compose.material` : `material-ripple@1.9.3`, `material-ripple-android@1.9.3`
- `androidx.compose.material3` : `material3@1.4.0`, `material3-android@1.4.0`
- `androidx.compose.runtime` : `runtime@1.10.5`, `runtime-android@1.10.5`, `runtime-annotation@1.10.5`, `runtime-annotation-android@1.10.5`, `runtime-retain@1.10.5`, `runtime-retain-android@1.10.5`, `runtime-saveable@1.10.5`, `runtime-saveable-android@1.10.5`
- `androidx.compose.ui` : `ui@1.10.5`, `ui-android@1.10.5`, `ui-geometry@1.10.5`, `ui-geometry-android@1.10.5`, `ui-graphics@1.10.5`, `ui-graphics-android@1.10.5`, `ui-text@1.10.5`, `ui-text-android@1.10.5`, `ui-unit@1.10.5`, `ui-unit-android@1.10.5`, `ui-util@1.10.5`, `ui-util-android@1.10.5`
- `androidx.concurrent` : `concurrent-futures@1.1.0`
- `androidx.core` : `core@1.16.0`, `core-ktx@1.16.0`, `core-viewtree@1.0.0`
- `androidx.customview` : `customview@1.0.0`, `customview-poolingcontainer@1.0.0`
- `androidx.documentfile` : `documentfile@1.0.0`
- `androidx.dynamicanimation` : `dynamicanimation@1.0.0`
- `androidx.emoji2` : `emoji2@1.4.0`
- `androidx.fragment` : `fragment@1.8.2`
- `androidx.graphics` : `graphics-path@1.0.1`
- `androidx.interpolator` : `interpolator@1.0.0`
- `androidx.legacy` : `legacy-support-core-utils@1.0.0`
- `androidx.lifecycle` : `lifecycle-common@2.10.0`, `lifecycle-common-java8@2.10.0`, `lifecycle-common-jvm@2.10.0`, `lifecycle-livedata@2.10.0`, `lifecycle-livedata-core@2.10.0`, `lifecycle-livedata-core-ktx@2.10.0`, `lifecycle-process@2.10.0`, `lifecycle-runtime@2.10.0`, `lifecycle-runtime-android@2.10.0`, `lifecycle-runtime-compose@2.10.0`, `lifecycle-runtime-compose-android@2.10.0`, `lifecycle-runtime-ktx@2.10.0`, `lifecycle-runtime-ktx-android@2.10.0`, `lifecycle-viewmodel@2.10.0`, `lifecycle-viewmodel-android@2.10.0`, `lifecycle-viewmodel-ktx@2.10.0`, `lifecycle-viewmodel-savedstate@2.10.0`, `lifecycle-viewmodel-savedstate-android@2.10.0`
- `androidx.loader` : `loader@1.0.0`
- `androidx.localbroadcastmanager` : `localbroadcastmanager@1.0.0`
- `androidx.print` : `print@1.0.0`
- `androidx.profileinstaller` : `profileinstaller@1.4.0`
- `androidx.savedstate` : `savedstate@1.4.0`, `savedstate-android@1.4.0`, `savedstate-compose@1.4.0`, `savedstate-compose-android@1.4.0`, `savedstate-ktx@1.4.0`
- `androidx.startup` : `startup-runtime@1.2.0`
- `androidx.tracing` : `tracing@1.2.0`
- `androidx.transition` : `transition@1.6.0`
- `androidx.versionedparcelable` : `versionedparcelable@1.1.1`
- `androidx.viewpager` : `viewpager@1.0.0`
- `androidx.window` : `window@1.5.0`, `window-core@1.5.0`, `window-core-android@1.5.0`
- `com.google.code.gson` : `gson@2.10.1`
- `com.google.guava` : `listenablefuture@1.0`
- `com.jakewharton.timber` : `timber@5.0.1`
- `com.squareup.okhttp3` : `okhttp@5.3.2`, `okhttp-android@5.3.2`
- `com.squareup.okio` : `okio@3.16.4`, `okio-jvm@3.16.4`
- `io.ktor` : `ktor-client-core@3.4.3`, `ktor-client-core-jvm@3.4.3`, `ktor-client-okhttp@3.4.3`, `ktor-client-okhttp-jvm@3.4.3`, `ktor-events@3.4.3`, `ktor-events-jvm@3.4.3`, `ktor-http@3.4.3`, `ktor-http-cio@3.4.3`, `ktor-http-cio-jvm@3.4.3`, `ktor-http-jvm@3.4.3`, `ktor-io@3.4.3`, `ktor-io-jvm@3.4.3`, `ktor-network@3.4.3`, `ktor-network-jvm@3.4.3`, `ktor-serialization@3.4.3`, `ktor-serialization-jvm@3.4.3`, `ktor-sse@3.4.3`, `ktor-sse-jvm@3.4.3`, `ktor-utils@3.4.3`, `ktor-utils-jvm@3.4.3`, `ktor-websocket-serialization@3.4.3`, `ktor-websocket-serialization-jvm@3.4.3`, `ktor-websockets@3.4.3`, `ktor-websockets-jvm@3.4.3`
- `org.jetbrains` : `annotations@23.0.0`
- `org.jetbrains.androidx.lifecycle` : `lifecycle-common@2.9.6`, `lifecycle-runtime@2.9.6`, `lifecycle-runtime-compose@2.9.6`, `lifecycle-viewmodel@2.9.6`, `lifecycle-viewmodel-savedstate@2.9.6`
- `org.jetbrains.androidx.savedstate` : `savedstate@1.3.6`, `savedstate-compose@1.3.6`
- `org.jetbrains.compose.animation` : `animation@1.10.3`, `animation-core@1.10.3`
- `org.jetbrains.compose.annotation-internal` : `annotation@1.10.3`
- `org.jetbrains.compose.collection-internal` : `collection@1.10.3`
- `org.jetbrains.compose.foundation` : `foundation@1.10.3`, `foundation-layout@1.10.3`
- `org.jetbrains.compose.material` : `material-ripple@1.9.1`
- `org.jetbrains.compose.material3` : `material3@1.9.0`
- `org.jetbrains.compose.runtime` : `runtime@1.10.3`, `runtime-saveable@1.10.3`
- `org.jetbrains.compose.ui` : `ui@1.10.3`, `ui-backhandler@1.9.1`, `ui-backhandler-android@1.9.1`, `ui-geometry@1.10.3`, `ui-graphics@1.10.3`, `ui-text@1.10.3`, `ui-unit@1.10.3`, `ui-util@1.10.3`
- `org.jetbrains.kotlin` : `kotlin-stdlib@2.3.21`
- `org.jetbrains.kotlinx` : `kotlinx-coroutines-android@1.10.2`, `kotlinx-coroutines-bom@1.10.2`, `kotlinx-coroutines-core@1.10.2`, `kotlinx-coroutines-core-jvm@1.10.2`, `kotlinx-coroutines-slf4j@1.10.2`, `kotlinx-io-bytestring@0.8.2`, `kotlinx-io-bytestring-jvm@0.8.2`, `kotlinx-io-core@0.8.2`, `kotlinx-io-core-jvm@0.8.2`, `kotlinx-serialization-bom@1.10.0`, `kotlinx-serialization-core@1.10.0`, `kotlinx-serialization-core-jvm@1.10.0`, `kotlinx-serialization-json@1.10.0`, `kotlinx-serialization-json-jvm@1.10.0`
- `org.jspecify` : `jspecify@1.0.0`
- `org.maplibre.gl` : `android-sdk-geojson@6.0.1`, `android-sdk-opengl@13.0.2`, `android-sdk-turf@6.0.1`, `maplibre-android-gestures@0.0.4`
- `org.slf4j` : `slf4j-api@2.0.17`

## 2. Notices natives de versions exactes

Les quatre sources suivantes ont été lues via GitHub sur les tags exacts, pas sur main :

| Source | SHA du blob | Portée |
|---|---|---|
| [Android 13.0.2 — notice plateforme](https://github.com/maplibre/maplibre-native/blob/android-v13.0.2/platform/android/LICENSE.md) | `6e9ea737ee29c6ef0f3db76bc16bc6ba59098e7d` | Licence SDK et notices de dépendances Android et natives |
| [iOS 6.31.0 — notice plateforme](https://github.com/maplibre/maplibre-native/blob/ios-v6.31.0/platform/ios/LICENSE.md) | `134201eea82e2644a8b9463282816f74d287e819` | Notice iOS et bibliothèques natives |
| [Android 13.0.2 — notices core](https://github.com/maplibre/maplibre-native/blob/android-v13.0.2/LICENSES.core.md) | `a12a13b50a4212d76fc9fd79111502673a4b8cf3` | 28 sections titrées de composants, y compris MapLibre |
| [iOS 6.31.0 — notices core](https://github.com/maplibre/maplibre-native/blob/ios-v6.31.0/LICENSES.core.md) | `a12a13b50a4212d76fc9fd79111502673a4b8cf3` | Même blob de notices core, pas preuve de binaires identiques |

MapLibre Native est sous BSD-2-Clause ; les notices de plateforme et du core recensent d'autres composants, notamment Boost, RapidJSON, FreeType, HarfBuzz, FSST, FastPFOR et des dépendances de géométrie. Les licences du SDK ne couvrent pas automatiquement toutes ces dépendances, ni les données cartographiques. Les versions Maven mentionnées par la notice MapLibre peuvent différer de celles résolues par APF (ex. AndroidX et OkHttp) : faire correspondre les GAV réels à leurs notices exactes, ne pas recycler une notice SDK comme preuve de toutes les licences APF.

Décision proposée : conserver les notices des versions effectivement distribuées et prévoir un écran de licences tiers accessible hors ligne, distinct des diagnostics Dev et présent aussi en production. Respecter les obligations de chaque composant et conserver les textes requis dans le package distribué. Vérifier les notices du XCFramework réellement livré, les dépendances Kotlin/Native et le contenu du package final, ainsi que les éventuelles obligations de redistribution particulières. Ne pas déclarer l'audit exhaustif terminé.

## 3. Contrôle vulnérabilités : préparé, non exécuté

L'accès direct à `api.osv.dev` depuis l'environnement de travail a échoué avant envoi (résolution DNS). Le job générique Dependency security reports est skipped sur les CI mobile-only. Aucune conclusion « zéro CVE ».

Méthode : produire un inventaire CycloneDX minimal à partir des coordonnées de ce fichier (pas de relations de graphe inventées), puis [OSV-Scanner v2, scan source -L](https://google.github.io/osv-scanner/supported-languages-and-lockfiles/) dans un environnement autorisé disposant du réseau. Épingler la version de l'outil et enregistrer date, version, SHA source, résultat JSON et erreurs. Les bases de vulnérabilités évoluent ; absence de finding ne prouve pas absence de vulnérabilité. Scanner aussi les composants natifs aux versions/commits exacts et le graphe iOS : Maven seul ne les couvre pas. Aucun token, identifiant utilisateur, contenu de parc ou accès VPS requis.

### Procédure reproductible pour le candidat

Le bloc ci-dessous est une proposition de conversion locale à partir de la liste archivée ci-dessus ; il ne prétend pas avoir exécuté OSV. L'inventaire source est déjà vérifié localement à 170 coordonnées.

```python
# Exécuter depuis la racine du dépôt, Python 3 standard.
import json
import re
from pathlib import Path
from urllib.parse import quote

source = Path("docs/roadmaps/mobile-implementation/11-imp-007-dependency-qualification.md")
section = source.read_text(encoding="utf-8").split("### Coordonnées résolues", 1)[1].split("## 2.", 1)[0]
components = {}
for row in section.splitlines():
    if not row.startswith("- "):
        continue
    values = re.findall(r"`([^`]+)`", row)
    group, *artifacts = values
    for item in artifacts:
        name, version = item.rsplit("@", 1)
        purl = f"pkg:maven/{quote(group, safe='')}/{quote(name, safe='')}@{quote(version, safe='')}"
        if purl in components:
            raise ValueError(f"Duplicate coordinate: {purl}")
        components[purl] = {"type": "library", "group": group,
                            "name": name, "version": version,
                            "purl": purl, "bom-ref": purl}
if len(components) != 170:
    raise ValueError(f"Unexpected coordinate count: {len(components)}")
bom = {"bomFormat": "CycloneDX", "specVersion": "1.5", "version": 1,
       "components": [components[k] for k in sorted(components)]}
Path("apf-imp007-android-inventory.cdx.json").write_text(
    json.dumps(bom, indent=2) + "\n", encoding="utf-8")
```

Puis, dans un environnement réseau autorisé, avec une version OSV-Scanner v2 vérifiée :

```bash
osv-scanner --version
osv-scanner scan source -L apf-imp007-android-inventory.cdx.json --format json > apf-imp007-android-osv.json
```

Ne pas assimiler une commande interrompue, un package non couvert ou un rapport incomplet à un résultat vert. Corréler tout finding à l'artefact effectivement utilisé, sa portée et sa remédiation. Pour la future CI, préférer des lockfiles et un SBOM exportés automatiquement depuis les configurations résolues ; cette liste figée ne convient qu'au candidat 0.0.3/10043.

## 4. Cartographie et autres conditions Gate A

- [OSMF — règles d'attribution](https://osmfoundation.org/wiki/Licence/Attribution_Guidelines) : attribution visible et accès à la licence, y compris pour les données distribuées hors connexion ; distinguer base dérivée et base collective. [FAQ licence](https://osmfoundation.org/wiki/Licence/Licence_and_Legal_FAQ) : ODbL et politique distincte des serveurs de tuiles. Source d'extrait et droits hors ligne à qualifier. Aucun téléchargement massif depuis le service public de tuiles, aucun plan officiel de parc redistribué sans autorisation.
- Le Fleury et Bellewaerde : sélection inchangée. Actualité, droits et provenance des POI APF à établir avant pack réel ; source cartographique autorisée et attribution hors ligne à vérifier.
- Reste à obtenir : scan de vulnérabilités exploitable, inventaire licences exact et notices de distribution, graphe iOS/natif, mesure taille optimisée par appareil et budgets de démarrage/autonomie/réseau, vérifications permissions et readiness, ADR finaux. Les résultats physiques existants sont encourageants mais ne remplacent pas ces preuves.

**État : Gate A reste fermée.** Ce dossier complète les éléments d'IMP-007 sans lancer IMP-008 durable, sans changer l'APK ni requérir une nouvelle recette physique. Les travaux suivants sont la levée de ces blockers et l'arbitrage explicite de la Gate A.
