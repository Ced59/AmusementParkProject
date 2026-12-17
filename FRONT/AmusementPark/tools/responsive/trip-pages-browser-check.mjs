import { spawn, spawnSync } from 'node:child_process';
import { once } from 'node:events';
import { existsSync } from 'node:fs';
import { mkdir, mkdtemp, readFile, rm, writeFile } from 'node:fs/promises';
import { createServer } from 'node:net';
import { tmpdir } from 'node:os';
import { join, resolve } from 'node:path';
import { pathToFileURL } from 'node:url';

import { compile } from 'sass';

const viewportWidths = [320, 360, 390, 414, 480, 680, 768, 960, 1024, 1180, 1366, 1440, 1920, 2560, 3840];
const viewportCases = [
  ...viewportWidths.map((width) => ({ height: 1200, label: `${width}px`, width })),
  { height: 568, label: 'mobile-low-height', width: 390 },
  { height: 600, label: 'tablet-landscape-low-height', width: 1024 }
];
const themes = ['light', 'dark'];
const projectRoot = process.cwd();
const evidenceDirectory = process.env.V6_RESPONSIVE_EVIDENCE_DIR
  ? resolve(projectRoot, process.env.V6_RESPONSIVE_EVIDENCE_DIR)
  : null;
const componentStyles = [
  'src/styles/_design-tokens.scss',
  'src/styles/_tokens.scss',
  'src/styles/_theme-dark.scss',
  'src/styles/_theme-light.scss',
  'src/styles/_buttons.scss',
  'src/styles/_layout.scss',
  'src/styles/_cards.scss',
  'src/styles/_navigation.scss',
  'src/styles/_brand-wordmark.scss',
  'src/styles/_chips.scss',
  'src/styles/_surfaces.scss',
  'src/styles/_forms.scss',
  'src/styles/_maps.scss',
  'src/app/features/profile/pages/profile-page/profile-page.component.scss',
  'src/app/features/public/parks/ui/park-list-map.component.scss',
  'src/app/ui/media/photo-carousel/ui-photo-carousel.component.scss',
  'src/app/features/public/home/pages/home.component.scss',
  'src/app/ui/layouts/public-app-layout/public-app-layout.component.scss',
  'src/app/features/public/parks/ui/park-location-section.component.scss',
  'src/app/features/public/parks/ui/park-nearby-section.component.scss',
  'src/app/features/public/parks/ui/park-detail-view.component.scss',
  'src/app/features/public/parks/ui/park-detail-glance.component.scss',
  'src/app/features/public/standalone-attractions/pages/standalone-attraction-detail-page.component.scss',
  'src/app/features/public/park-items/ui/attraction-access-conditions.component.scss',
  'src/app/features/public/ratings/ui/rating-stars.component.scss',
  'src/app/ui/layouts/cookie-consent-banner/cookie-consent-banner.component.scss',
  'src/app/features/profile/trips/pages/trip-list-page/trip-list-page.component.scss',
  'src/app/features/profile/trips/pages/trip-overview-page/trip-overview-page.component.scss',
  'src/app/features/profile/trips/components/trip-candidate-card/trip-candidate-card.component.scss',
  'src/app/features/profile/trips/components/trip-invitation-panel/trip-invitation-panel.component.scss',
  'src/app/features/profile/trips/components/trip-notification-panel/trip-notification-panel.component.scss',
  'src/app/features/profile/trips/pages/trip-preferences-page/trip-preferences-page.component.scss',
  'src/app/features/profile/trips/pages/trip-preference-summary-page/trip-preference-summary-page.component.scss',
  'src/app/features/profile/trips/pages/trip-program-coherence-page/trip-program-coherence-page.component.scss',
  'src/app/features/profile/trips/pages/trip-activity-page/trip-activity-page.component.scss',
  'src/app/features/profile/trips/pages/trip-export-page/trip-export-page.component.scss',
  'src/app/features/profile/trips/pages/trip-passport-transition-page/trip-passport-transition-page.component.scss',
  'src/app/features/public/trips/pages/trip-invitation-preview-page/trip-invitation-preview-page.component.scss',
  'src/app/features/admin/trip-pilot/pages/admin-trip-pilot/admin-trip-pilot.component.scss'
]
  .map((relativePath) => compile(resolve(projectRoot, relativePath)).css)
  .join('\n')
  .replaceAll(':host', '.responsive-fixture-host')
  .replaceAll('::ng-deep', '');

const imageLayoutSource = await readFile(resolve(projectRoot, 'src/app/features/public/parks/models/park-detail-image-layout.ts'), 'utf8');
const heroImageSizes = imageLayoutSource.match(/PARK_DETAIL_HERO_IMAGE_SIZES: string = '([^']+)'/)[1];
const mainPhotoSizes = imageLayoutSource.match(/PARK_DETAIL_MAIN_PHOTO_SIZES: string = '([^']+)'/)[1];

const chromeCandidates = [
  process.env.CHROME_PATH,
  process.env.GOOGLE_CHROME_BIN,
  process.env.PROGRAMFILES && join(process.env.PROGRAMFILES, 'Google/Chrome/Application/chrome.exe'),
  process.env['PROGRAMFILES(X86)'] && join(process.env['PROGRAMFILES(X86)'], 'Google/Chrome/Application/chrome.exe'),
  process.env.LOCALAPPDATA && join(process.env.LOCALAPPDATA, 'Google/Chrome/Application/chrome.exe'),
  'google-chrome-stable',
  'google-chrome',
  'chromium',
  'chromium-browser'
].filter(Boolean);

const chromeExecutable = chromeCandidates.find((candidate) => {
  if (candidate.includes('/') || candidate.includes('\\')) {
    return existsSync(candidate);
  }

  return spawnSync(candidate, ['--version'], { encoding: 'utf8' }).status === 0;
});

if (!chromeExecutable) {
  throw new Error('A Chromium or Google Chrome executable is required for the trip responsive check.');
}

const fixtureMarkup = `
  <div class="responsive-fixture-host">
    <header class="app-public-nav" data-check-bound>
      <div class="app-public-nav__inner">
        <a class="app-public-nav__logo" href="#home"><span class="app-brand-wordmark app-public-nav__logo-text"><span class="app-brand-wordmark__base">AMUSEMENT-PARKS</span><span class="app-brand-wordmark__fun"><span class="app-brand-wordmark__dot">.</span><span class="app-brand-wordmark__fun-text">fun</span></span></span></a>
        <div class="app-public-nav__right">
          <button class="app-public-nav__profile"><span class="app-public-nav__profile-copy"><span class="app-public-nav__profile-kicker">Bonjour</span><span class="app-public-nav__profile-name">Alexandre</span></span><img class="app-public-nav__profile-avatar" width="44" height="44" alt="Avatar" src="data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='2000' height='1500'%3E%3Crect width='2000' height='1500' fill='teal'/%3E%3C/svg%3E"></button>
          <button class="app-public-nav__language">FR</button><button class="app-theme-toggle">☾</button>
        </div>
        <ul class="app-public-nav__links"><li><a href="#home">Accueil</a></li><li><a href="#parks">Parcs</a></li></ul>
      </div>
    </header>
    <section class="parks-map app-map-shell" data-check-bound>
      <div class="app-map-shell__header" data-check-bound>
        <div class="app-map-shell__heading" data-check-readable data-check-bound>
          <span class="app-kicker app-kicker--sky">Carte interactive</span>
          <h2 class="app-map-shell__title">Carte des parcs</h2>
          <p class="app-map-shell__subtitle">Explore les parcs sur la carte. Filtre par région, puis clique sur un marqueur ou une fiche pour retrouver le bon parc.</p>
        </div>
        <div class="app-map-shell__actions" data-check-bound><div class="parks-map__actions"><div class="parks-map__filters">${['Tous', 'Europe', 'Amérique du Nord', 'Amérique du Sud', 'Afrique', 'Asie', 'Océanie', 'Proche-Orient'].map(name => `<button class="parks-map__filter">${name}</button>`).join('')}</div><button>Me localiser sur la carte</button></div></div>
      </div>
    </section>
    <main class="app-account-layout__main app-account-layout__main--wide" data-check-bound>
      <div class="app-account-layout__shell app-account-layout__shell--wide">
        <aside class="app-account-layout__aside">Introduction du compte</aside>
        <section class="app-account-layout__content">
          <div class="profile-page">
            <article class="profile-hero app-surface app-surface--hero app-surface--padding-spacious" data-check-bound><div class="profile-hero__avatar"><img class="profile-avatar" alt="Avatar" src="data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='120' height='120'%3E%3C/svg%3E"><button>Modifier</button></div><div class="profile-hero__content"><span class="app-kicker">Compte</span><h1 class="profile-hero__title">Alexandre</h1><p class="profile-hero__subtitle">Mets à jour ton identité publique, ton avatar et ta langue préférée.</p></div></article>
            <div class="profile-workspace">
              <aside class="profile-navigation app-surface app-surface--panel app-surface--padding-spacious" data-check-bound><nav class="profile-tabs"><button class="profile-tabs__button"><i>☆</i><span class="profile-tabs__copy"><strong>Profil</strong><small>Garde tes informations à jour.</small></span></button><button class="profile-tabs__button"><i>☆</i><span class="profile-tabs__copy"><strong>Mon classement</strong><small>Classe les lieux que tu connais.</small></span></button></nav><button class="profile-navigation__logout">Déconnexion</button></aside>
              <div class="profile-workspace__content">
                <article class="profile-panel app-surface app-surface--panel app-surface--padding-spacious" data-check-bound>
                  ${['Ton radar de changements', 'Tes voyages dans les parcs', 'Tes collections de lieux', 'Ton passeport de visites'].map(title => `<section class="profile-passport-entry" data-check-bound><span class="profile-passport-entry__icon">☆</span><div class="profile-passport-entry__copy" data-check-readable data-check-bound><span class="app-kicker">Radar personnel</span><h2>${title}</h2><p>Consulte les nouveautés des lieux que tu suis et retrouve les informations de ton compte.</p></div><div class="profile-passport-entry__actions"><button class="app-button">Ouvrir mes notifications</button></div></section>`).join('')}
                </article>
              </div>
            </div>
          </div>
        </section>
      </div>
    </main>
    <section class="standalone-attraction-page" data-check-bound data-access-fixture="standalone">
      <div class="standalone-body">
        <main class="standalone-main">
          <section class="detail-panel access-panel" data-check-bound>
            <h2>Conditions d’accès aux attractions isolées</h2>
            <div class="access-condition-grid">
              <article class="access-condition-card" data-access-kind="height" data-access-tone="height" data-check-bound>
                <span class="access-condition-card__icon">↕</span>
                <div class="access-condition-card__content">
                  <h3>Tailles minimales et maximales autorisées</h3>
                  <div class="height-requirement-summary">
                    ${['Taille minimale sans accompagnateur', 'Taille minimale avec accompagnateur', 'Taille maximale autorisée'].map(label => `<article class="height-requirement-summary__item" data-check-bound><span class="height-requirement-summary__label">${label}</span><strong>4 ft 3 in</strong><small>Les conditions d’accompagnement doivent rester lisibles même avec un texte agrandi.</small></article>`).join('')}
                  </div>
                </div>
              </article>
              ${['Restriction médicale avec une description longue', 'Poids total maximal des occupants'].map(label => `<article class="access-condition-card" data-access-tone="restriction" data-check-bound><span class="access-condition-card__icon">!</span><div class="access-condition-card__content"><h3>${label}</h3><p>ConditionPersonnaliséeAvecUnLibelléTrèsLongSansEspacesPourVérifierLeRetourÀLaLigne</p><div class="detail-data-row" data-check-bound><span class="detail-data-row__icon">+</span><span class="detail-data-row__label">Âge minimum de l’accompagnateur</span><strong class="detail-data-row__value">16 ans</strong></div></div></article>`).join('')}
            </div>
          </section>
        </main>
        <aside class="standalone-sidebar"><section class="standalone-panel" data-check-bound><span>Vitesse</span><strong>60 mph</strong></section></aside>
      </div>
    </section>
    <section class="park-nearby public-page" data-check-bound data-nearby-fixture="mixed">
      <h2>Parcs et attractions à découvrir à proximité</h2>
      <div class="park-nearby__filters" data-check-bound><button type="button" role="switch" aria-checked="false" class="park-nearby__switch" data-check-bound><span class="park-nearby__switch-track" aria-hidden="true"><span class="park-nearby__switch-thumb"></span></span><span class="park-nearby__switch-label">Inclure les attractions isolées · Einzelattraktionen in der Nähe einbeziehen</span></button></div>
      <div class="park-nearby__grid">
        ${['Parc de la vallée aux montagnes', 'Luge alpine panoramique des montagnes', 'Parc des grandes aventures en famille', 'Grande roue au bord du fleuve'].map((name, index) => `<article class="ui-park-card ui-park-card--compact" data-check-bound><div class="ui-park-card__visual"><img class="ui-park-card__photo" alt="${name}" src="data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='1600' height='900'%3E%3C/svg%3E"></div><div class="ui-park-card__body"><div class="ui-park-card__headline"><h3 class="ui-park-card__title">${name}</h3></div><p class="ui-park-card__description">Découvre ce lieu à proximité et les informations utiles pour ta visite.</p><div class="ui-park-card__details"><div class="ui-park-card__detail ui-park-card__detail--distance"><span class="ui-park-card__label">Distance</span><strong>${index + 1},6 mi</strong></div></div></div><div class="ui-park-card__footer"><a class="ui-park-card__cta" href="#nearby-${index}">Voir les informations de cette destination</a></div></article>`).join('')}
      </div>
    </section>
    <section class="photo-carousel-panel" data-check-bound>
      <div class="photo-carousel-explorer">
        <aside class="photo-carousel-tags"><button class="photo-carousel-axis photo-carousel-axis--tag"><span>Photographies du château et des jardins</span><strong>24</strong></button></aside>
        <main class="photo-carousel-main">
          <div class="photo-carousel">
            <button class="photo-carousel__nav photo-carousel__nav--prev" aria-label="Photo précédente">←</button>
            <article class="photo-carousel__stage" data-check-bound>
              <div class="photo-carousel__placeholder" role="img" aria-label="Le château au coucher du soleil"></div>
              <div class="photo-carousel__caption" data-check-bound>
                <p>Le château du parc, éclairé par les derniers rayons du soleil, se reflète dans le lac au milieu des jardins. Une description développée accompagne cette photographie pour vérifier la place conservée pour le texte et les crédits.</p>
                <p class="photo-carousel__credit" data-check-bound><strong>Crédits :</strong> Camille — Association des photographes et des passionnés de parcs — ${'BildnachweisOhneLeerzeichen'.repeat(8)}</p>
              </div>
            </article>
            <button class="photo-carousel__nav photo-carousel__nav--next" aria-label="Photo suivante">→</button>
          </div>
        </main>
      </div>
    </section>
    <main class="home-page" data-check-bound>
      <div class="home-floating-stack">
        <a class="home-hero-card home-hero-card--1 home-hero-card--primary" data-check-bound>
          <span class="home-hero-card__media" aria-hidden="true">Photo du parc</span>
          <span class="home-hero-card__icon" aria-hidden="true">↗</span>
          <span class="home-hero-card__content" data-check-bound><strong>Un parc au nom particulièrement long</strong><span>Une localisation également très longue</span></span>
          <span class="home-hero-card__tag">À découvrir</span>
          <span class="home-hero-card__bar" aria-hidden="true"></span>
        </a>
      </div>
    </main>
    <main class="app-admin-layout__main" data-responsive-root="admin-trip-pilot" data-check-bound>
      <div class="trip-pilot surface" data-check-bound>
        <header class="trip-pilot__header"><div><span>Pilotage des voyages privés</span><h2>Pilote collaboratif</h2><p>Des indicateurs agrégés avec des libellés volontairement longs pour éprouver l'affichage mobile.</p></div><button>Actualiser les indicateurs</button></header>
        <section class="trip-pilot__kpis"><article><span>Voyages actifs</span><strong>1 234</strong></article><article><span>Voyages à plusieurs participants</span><strong>456</strong></article><article><span>Invitations expirées encore conservées</span><strong>78</strong></article></section>
        <aside class="trip-pilot__health"><i>✓</i><div><h3>Journal à jour</h3><p>Aucune écriture d'audit n'attend sa matérialisation.</p></div></aside>
        <section class="trip-pilot__activity"><div><h3>Activité métier</h3><p>Répartition des preuves conservées dans le journal privé.</p></div><article><div><span>Décisions collectives mises à jour</span><strong>987</strong></div><span class="trip-pilot__bar"><i style="--bar-width: 92%"></i></span></article></section>
      </div>
    </main>

    <main class="trip-list-page" data-responsive-root="trip-list">
      <header class="trip-list-page__hero surface" data-check-bound>
        <a href="#">Retour vers le profil du membre</a>
        <h1>Prépare ton prochain voyage dans les parcs</h1>
        <p>Un titre volontairement long vérifie que les textes localisés restent contenus dans le viewport.</p>
        <div class="trip-list-page__hero-actions"><button>Créer un nouveau voyage privé</button></div>
      </header>
      <section class="trip-composer surface" data-check-bound>
        <div><h2>Commence ton programme</h2><p>Choisis les premières informations sans rien publier.</p></div>
        <label><span>Titre du voyage</span><input value="Un très long voyage entre plusieurs destinations"></label>
        <div class="trip-composer__dates">
          <label><span>Date de début</span><input type="date" value="2026-10-03"></label>
          <label><span>Date de fin</span><input type="date" value="2026-10-09"></label>
        </div>
        <p class="trip-composer__hint">Fuseau de la destination : Europe/Paris</p>
        <button>Commencer la préparation du voyage</button>
      </section>
      <section class="trip-list-page__grid" data-check-bound>
        <article class="trip-card surface"><h2>Un voyage au titre particulièrement long</h2><p class="trip-card__dates">3 octobre 2026 → 9 octobre 2026</p><button>Continuer la préparation</button></article>
        <article class="trip-card surface"><h2>Voyage sans dates</h2><p class="trip-card__dates">Dates à décider ensemble</p><button>Continuer la préparation</button></article>
      </section>
    </main>

    <main class="trip-overview-page" data-responsive-root="trip-overview">
      <header class="trip-overview-page__hero surface" data-check-bound>
        <a href="#">Tous mes voyages</a>
        <h1>Une aventure européenne avec un titre très long</h1>
        <p>Programme privé · aucune donnée n'est publiée.</p>
      </header>
      <section class="trip-notification-panel surface" data-check-bound>
        <div class="trip-notification-panel__heading">
          <div><span>Suivi privé</span><h2>Reste au courant sans surveiller le voyage</h2><p>Choisis de voir les changements importants réalisés par les autres participants.</p></div>
          <span>Suivi activé</span>
        </div>
        <div class="trip-notification-panel__summary"><span class="trip-notification-panel__count">99+</span><div><strong>Nouveaux changements importants</strong><p>Ouvre l'historique pour retrouver le détail et les auteurs.</p></div></div>
        <div class="trip-notification-panel__actions"><button>Désactiver le suivi</button><button>Tout marquer comme vu</button><a>Voir l'historique du voyage</a><button>Actualiser maintenant</button></div>
      </section>
      <section class="trip-section surface" data-check-bound>
        <div class="trip-section__heading"><span class="trip-section__step">1</span><div><h2>Cadre du voyage</h2><p>Les dates et le fuseau organisent les journées.</p></div></div>
        <div class="trip-dates__fields">
          <label><span>Début</span><input type="date" value="2026-10-03"></label>
          <label><span>Fin</span><input type="date" value="2026-10-09"></label>
          <label><span>Fuseau</span><input value="Europe/Paris"></label>
          <div class="trip-dates__actions"><button>Enregistrer les dates</button><button>Retirer les dates</button></div>
        </div>
      </section>
      <section class="trip-section surface" data-check-bound>
        <div class="trip-section__heading"><span class="trip-section__step">2</span><div><h2>Idées enregistrées</h2><p>Le carrousel reste défilable sans agrandir la page.</p></div></div>
        <div class="wishlist-strip">
          <button class="wishlist-card"><span class="wishlist-card__visual">Image</span><strong>Parc au nom très long</strong><span>Ajouter au voyage</span></button>
          <button class="wishlist-card"><span class="wishlist-card__visual">Image</span><strong>Deuxième destination</strong><span>Ajouter au voyage</span></button>
          <button class="wishlist-card"><span class="wishlist-card__visual">Image</span><strong>Troisième destination</strong><span>Ajouter au voyage</span></button>
        </div>
      </section>
      <section class="trip-section surface" data-check-bound>
        <div class="trip-section__heading"><span class="trip-section__step">3</span><div><h2>Parcs candidats</h2><p>Le glisser-déposer conserve ses commandes accessibles.</p></div></div>
        <div class="candidate-board">
          <app-trip-candidate-card class="responsive-fixture-host" data-check-bound>
            <article class="candidate-card surface">
              <div class="candidate-card__visual"><span class="candidate-card__placeholder">Image</span></div>
              <div class="candidate-card__body">
                <div class="candidate-card__heading"><button class="candidate-card__drag">↕</button><div><h3>Destination au libellé extrêmement long</h3><p>Ajoutée depuis la liste d'envies</p></div><app-ui-chip>Choisi</app-ui-chip></div>
                <div class="candidate-card__states"><button>Idée</button><button>Présélection</button><button>Choisi</button><button>Écarté</button></div>
                <div class="candidate-card__move"><button>Premier</button><button>Monter</button><button>Descendre</button><button>Dernier</button></div>
              </div>
            </article>
          </app-trip-candidate-card>
        </div>
      </section>
      <section class="trip-section surface" data-check-bound>
        <div class="trip-section__heading"><span class="trip-section__step">4</span><div><h2>Journées</h2><p>Chaque contrôle doit rester entièrement utilisable.</p></div></div>
        <div class="day-board">
          <article class="day-card"><div class="day-card__date"><strong>3 octobre 2026</strong></div><label><span>Parc</span><select><option>Parc au nom très long</option></select></label><label><span>Arrivée</span><input type="time" value="09:00"></label><label class="day-card__note"><span>Note du groupe</span><textarea>Rendez-vous devant l'entrée principale.</textarea></label><div class="day-card__actions"><button>Enregistrer la journée</button><button>Vider la journée</button></div></article>
          <article class="day-card"><div class="day-card__date"><strong>4 octobre 2026</strong></div><label><span>Parc</span><select><option>Deuxième destination</option></select></label><label><span>Arrivée</span><input type="time" value="10:00"></label><label class="day-card__note"><span>Note du groupe</span><textarea>Une autre note représentative.</textarea></label><div class="day-card__actions"><button>Enregistrer la journée</button><button>Vider la journée</button></div></article>
        </div>
      </section>
      <section class="invitation-panel surface" data-check-bound>
        <div class="invitation-panel__heading"><span class="invitation-panel__step">5</span><div><h2>Invite tes compagnons de voyage</h2><p>Le formulaire et son aperçu restent contenus.</p></div></div>
        <div class="invitation-panel__workspace">
          <form class="invitation-panel__form">
            <fieldset><legend>Que pourra faire cette personne ?</legend><div class="invitation-panel__roles"><button class="invitation-role"><i>✎</i><strong>Co-organisateur</strong><span>Modifie le programme avec toi.</span></button><button class="invitation-role invitation-role--active"><i>★</i><strong>Participant</strong><span>Participe aux choix.</span></button><button class="invitation-role"><i>◉</i><strong>Lecteur</strong><span>Consulte sans modifier.</span></button></div></fieldset>
            <div class="invitation-panel__fields"><label><span>Durée de validité</span><select><option>7 jours</option></select></label><label><span>Adresse du destinataire facultative</span><input value="compagnon@example.com"></label></div>
            <aside class="invitation-preview"><h3>Aperçu avant envoi</h3><dl><div><dt>Rôle proposé</dt><dd>Participant</dd></div><div><dt>Période approximative</dt><dd>2027-07 → 2027-08</dd></div></dl><p>Les détails privés restent invisibles.</p></aside>
            <button>Créer le lien sécurisé</button>
          </form>
          <div class="invitation-created"><h3>Partage-le maintenant</h3><a class="invitation-created__link">https://amusement-parks.fun/fr/trip-invitations/un-tres-long-token-opaque</a><div class="invitation-created__actions"><button>Copier le lien</button><button>Masquer</button></div></div>
        </div>
      </section>
    </main>

    <main class="trip-preferences-page" data-responsive-root="trip-preferences">
      <header class="trip-preferences-hero surface" data-check-bound>
        <a href="#">Retour au voyage</a>
        <h1>Une aventure européenne avec un titre très long</h1>
        <p>Dis ce que tu veux vraiment faire, sans agrandir la page sur mobile.</p>
        <div class="preference-summary"><span>12 indispensables</span><span>18 souhaitées</span><span>7 à décider</span></div>
      </header>
      <section class="preference-filters surface" data-check-bound>
        <label class="preference-search"><span>Rechercher une attraction</span><span class="preference-input-shell"><i>⌕</i><input value="Une attraction au nom particulièrement long"></span></label>
        <label><span>Parc</span><select><option>Destination au nom particulièrement long</option></select></label>
        <label><span>Préférence</span><select><option>Toutes les préférences</option></select></label>
      </section>
      <div class="preference-groups" data-check-bound>
        <section class="preference-group">
          <div class="preference-group__heading"><i>⌖</i><h2>Destination au nom particulièrement long</h2><span>2</span></div>
          <div class="preference-grid">
            <article class="preference-card surface" data-check-bound>
              <div class="preference-card__identity"><span class="preference-card__image">Image</span><div><h3>Attraction au nom extrêmement long</h3><span class="preference-card__current">Indispensable</span></div></div>
              <div class="preference-picker"><button class="preference-choice">Indispensable</button><button class="preference-choice">Souhaitée</button><button class="preference-choice">Facultative</button><button class="preference-choice">Pas pour moi</button><button class="preference-choice">À décider</button></div>
              <label class="preference-reason"><span>Pourquoi ce choix ?</span><select><option>Sensations trop intenses</option></select></label>
            </article>
            <article class="preference-card surface" data-check-bound>
              <div class="preference-card__identity"><span class="preference-card__image">Image</span><div><h3>Deuxième attraction représentative</h3><span class="preference-card__current">Souhaitée</span></div></div>
              <div class="preference-picker"><button class="preference-choice">Indispensable</button><button class="preference-choice">Souhaitée</button><button class="preference-choice">Facultative</button><button class="preference-choice">Pas pour moi</button><button class="preference-choice">À décider</button></div>
            </article>
          </div>
        </section>
      </div>
      <aside class="preference-savebar" data-check-bound><div><strong>2 changements</strong><span>Enregistre-les avant de partir.</span></div><div class="preference-savebar__actions"><button>Annuler</button><button>Enregistrer les choix</button></div></aside>
    </main>

    <main class="trip-summary-page" data-responsive-root="trip-preference-summary">
      <header class="trip-summary-hero surface" data-check-bound>
        <a href="#">Retour au voyage</a>
        <h1>Une aventure européenne avec un titre très long</h1>
        <p>La boussole du groupe garde chaque opposition visible sans exposer les choix individuels.</p>
        <div class="trip-summary-hero__facts"><span>8 participants</span><span>12 points à discuter</span><span>4 accords</span></div>
        <p class="trip-summary-hero__promise">Une opposition reste visible même lorsqu'une majorité souhaite faire l'attraction.</p>
      </header>
      <section class="trip-summary-tools surface" data-check-bound>
        <label class="trip-summary-search"><span>Rechercher</span><span class="trip-summary-search__field"><i>⌕</i><input value="Une attraction au nom particulièrement long"></span></label>
        <div class="trip-summary-filters"><button class="trip-summary-filter">Tout</button><button class="trip-summary-filter">À discuter <strong>12</strong></button><button class="trip-summary-filter">Avis partagés <strong>7</strong></button><button class="trip-summary-filter">À compléter <strong>9</strong></button></div>
      </section>
      <section class="trip-summary-board" data-check-bound>
        <article class="trip-summary-card trip-summary-card--conflict surface" data-check-bound>
          <div class="trip-summary-card__identity"><span class="trip-summary-card__image">Image</span><div><span class="trip-summary-card__park">Destination au nom particulièrement long</span><h2>Attraction au nom extrêmement long</h2></div><span class="trip-summary-card__compatibility">Point de friction</span></div>
          <div class="trip-summary-counts"><span class="trip-summary-count"><strong>3</strong><small>Incontournable</small></span><span class="trip-summary-count"><strong>2</strong><small>Envie</small></span><span class="trip-summary-count"><strong>1</strong><small>Pourquoi pas</small></span><span class="trip-summary-count"><strong>1</strong><small>Pas pour moi</small></span><span class="trip-summary-count"><strong>1</strong><small>Sans réponse</small></span></div>
          <div class="trip-summary-signals"><p class="trip-summary-signal trip-summary-signal--conflict">Une envie et une opposition coexistent : la majorité ne tranche pas.</p></div>
          <details class="trip-summary-official" open><summary>État officiel et preuve</summary><div><p><strong>État</strong><span>En activité</span></p><a>Consulter une source au libellé long</a></div></details>
          <section class="trip-summary-decision"><span class="trip-summary-decision__icon">✓</span><div><small>Décision du groupe</small><strong>Groupe séparé</strong><p>Une partie du groupe fera cette attraction pendant une pause adaptée aux autres participants.</p><span>Décidé par PseudonymeTrèsLong</span></div></section>
          <details class="trip-summary-editor" open><summary>Faire évoluer la décision</summary><div class="trip-summary-editor__body"><div class="trip-summary-decision-picker"><button>À rediscuter</button><button>Retenue</button><button>Groupe séparé</button><button>Optionnelle</button><button>Écartée</button></div><label><span>Pourquoi ce choix ?</span><textarea>Un compromis explicite et suffisamment détaillé.</textarea><small>La raison reste visible.</small></label><button>Enregistrer la décision</button></div></details>
        </article>
      </section>
    </main>

    <main class="trip-coherence-page" data-responsive-root="trip-program-coherence">
      <header class="trip-coherence-hero surface" data-check-bound>
        <a href="#">Retour au voyage</a>
        <h1>Une aventure européenne avec un titre très long</h1>
        <p>Compare le programme aux faits officiels disponibles et repère ce que le groupe doit revoir.</p>
        <div class="trip-coherence-hero__counts"><span>2 alertes critiques</span><span>3 points à vérifier</span><span>1 mise à jour</span></div>
        <p class="trip-coherence-hero__promise">Aucune alerte ne change le programme automatiquement : le groupe garde toujours la décision.</p>
      </header>
      <section class="trip-coherence-section surface" data-check-bound>
        <div class="trip-coherence-section__heading"><h2>Les points qui demandent ton attention</h2><p>Chaque alerte relie un choix du groupe à un fait actuel.</p></div>
        <div class="trip-coherence-issues">
          <article class="trip-coherence-issue" data-severity="Critical" data-check-bound><div class="trip-coherence-issue__icon">!</div><div><span class="trip-coherence-issue__severity">À corriger</span><h3>Une attraction au nom volontairement très long est maintenant indiquée fermée.</h3><p>État officiel : fermeture temporaire</p><a href="#">Consulter la source officielle</a></div></article>
          <article class="trip-coherence-issue" data-severity="Attention" data-check-bound><div class="trip-coherence-issue__icon">i</div><div><span class="trip-coherence-issue__severity">À vérifier</span><h3>Les horaires de cette destination au nom particulièrement long n'ont pas été vérifiés récemment.</h3><p>Vérifié le 18 septembre 2026</p><a href="#">Consulter la source officielle</a></div></article>
        </div>
      </section>
      <section class="trip-coherence-section surface" data-check-bound>
        <div class="trip-coherence-section__heading"><h2>Ouverture jour par jour</h2><p>L'état officiel reste séparé du planning.</p></div>
        <div class="trip-coherence-days">
          <article class="trip-coherence-day" data-check-bound><div class="trip-coherence-day__date"><strong>3</strong><span>oct.</span></div><div class="trip-coherence-day__body"><h3>Destination au nom particulièrement long</h3><div class="trip-coherence-day__facts"><span>Ouverture confirmée</span><span>En activité</span><span>18 septembre 2026</span></div><a href="#">Consulter la source officielle</a></div></article>
          <article class="trip-coherence-day" data-check-bound><div class="trip-coherence-day__date"><strong>4</strong><span>oct.</span></div><div class="trip-coherence-day__body"><h3>Deuxième destination représentative</h3><div class="trip-coherence-day__facts"><span>Horaires inconnus</span><span>En activité</span></div><small>Aucune source d'horaires n'est disponible.</small></div></article>
        </div>
      </section>
      <section class="trip-coherence-section surface" data-check-bound>
        <div class="trip-coherence-section__heading"><h2>Distances entre les étapes</h2><p>Les liaisons connues sont affichées entre deux parcs consécutifs.</p></div>
        <div class="trip-coherence-travel"><article class="trip-coherence-route" data-check-bound><div class="trip-coherence-route__parks"><strong>Destination au nom particulièrement long</strong><span>→</span><strong>Deuxième destination représentative</strong></div><p>Environ 245,6 km · 211 min</p><small>Estimation géographique indicative, pas un itinéraire routier en temps réel.</small></article></div>
      </section>
    </main>

    <main class="trip-activity-page" data-responsive-root="trip-activity">
      <header class="trip-activity-hero surface" data-check-bound>
        <a href="#">Retour au voyage</a>
        <h1>Une aventure européenne avec un titre très long</h1>
        <p>Retrouve les décisions et changements importants sans exposer les préférences privées.</p>
        <div class="trip-activity-hero__actions"><button>Actualiser l’historique</button></div>
      </header>
      <section class="trip-activity-feed surface" data-check-bound>
        <div class="trip-activity-feed__heading"><h2>Ce qui a changé</h2><p>Les changements les plus récents apparaissent en premier.</p></div>
        <ol class="trip-activity-list">
          <li class="trip-activity-entry" data-check-bound><span class="trip-activity-entry__icon">✎</span><div class="trip-activity-entry__body"><strong>Modification du titre · UnPseudonymeVolontairementTrèsLongPourLeMobile</strong><time>18 septembre 2026 à 14:30</time></div></li>
          <li class="trip-activity-entry" data-check-bound><span class="trip-activity-entry__icon">♥</span><div class="trip-activity-entry__body"><strong>Mise à jour de 250 préférences · Toi</strong><time>18 septembre 2026 à 14:22</time></div></li>
        </ol>
        <button>Charger les changements précédents</button>
      </section>
    </main>

    <main class="trip-export-page" data-responsive-root="trip-export">
      <header class="trip-export-hero surface" data-check-bound>
        <a href="#">Retour au voyage</a>
        <h1>Une aventure européenne avec un titre volontairement très long</h1>
        <p>Un programme privé, transportable et lisible sur tous les écrans.</p>
        <div class="trip-export-hero__legend"><span>Réservé aux participants</span><span>Préparé aujourd’hui</span></div>
        <div class="trip-export-hero__actions"><button>Imprimer ou enregistrer en PDF</button><button>Télécharger le JSON</button></div>
      </header>
      <section class="trip-export-section surface" data-check-bound>
        <div class="trip-export-section__heading"><span class="trip-export-section__step">2</span><div><h2>Les parcs envisagés</h2><p>Les choix retenus et encore en discussion.</p></div></div>
        <div class="trip-export-grid">
          <article class="trip-export-card" data-check-bound><div class="trip-export-card__title"><i>⌖</i><h3>Destination au nom exceptionnellement long pour vérifier le retour à la ligne</h3></div><span>Sélectionné</span><p>Samedi 20 août 2027 · Dimanche 21 août 2027</p><p>Une note collective très détaillée qui doit rester entièrement dans la carte.</p></article>
          <article class="trip-export-card" data-check-bound><div class="trip-export-card__title"><i>⌖</i><h3>Deuxième destination</h3></div><span>À départager</span></article>
        </div>
      </section>
      <section class="trip-export-section surface" data-check-bound>
        <div class="trip-export-section__heading"><span class="trip-export-section__step">3</span><div><h2>Le programme</h2><p>Les rendez-vous partagés, sans données privées.</p></div></div>
        <div class="trip-export-days"><article class="trip-export-day" data-check-bound><div class="trip-export-day__heading"><div><time>Samedi 20 août 2027</time><h3>Destination au nom très long</h3></div><span>Arrivée souhaitée à 09:30</span></div><p class="trip-export-day__note">Rendez-vous devant l’entrée principale avec toute la famille.</p><ol class="trip-export-blocks"><li><span>12:30</span><div><strong>Déjeuner au restaurant dont le nom est particulièrement long</strong><p>Réservation du groupe.</p></div></li></ol></article></div>
      </section>
      <section class="trip-export-section surface" data-check-bound>
        <div class="trip-export-section__heading"><span class="trip-export-section__step">4</span><div><h2>Les décisions collectives</h2></div></div>
        <ul class="trip-export-decisions"><li data-check-bound><div><strong>Attraction au nom extrêmement long et non sécable</strong><span>Destination représentative</span></div><span>Groupe séparé</span><p>Une raison collective suffisamment longue pour éprouver la mise en page mobile.</p></li></ul>
      </section>
    </main>

    <main class="trip-passport-page" data-responsive-root="trip-passport-transition">
      <header class="trip-passport-hero surface" data-check-bound>
        <a href="#">Retour au voyage</a>
        <h1>Une aventure européenne avec un titre volontairement très long</h1>
        <p>Transforme chaque journée passée en brouillon privé sans rien sélectionner automatiquement.</p>
        <div class="trip-passport-hero__facts"><span>Visible uniquement par toi</span><span>Aucun tour automatique</span></div>
      </header>
      <section class="trip-passport-intro surface" data-check-bound>
        <span class="trip-passport-intro__step">1</span><div><h2>Repars de ton programme, pas de suppositions</h2><p>Les choix des autres participants ne sont jamais copiés.</p></div>
      </section>
      <div class="trip-passport-days" data-check-bound>
        <article class="trip-passport-day surface" data-check-bound>
          <header class="trip-passport-day__header"><div><time>Vendredi 20 août 2027</time><h2>Destination au nom exceptionnellement long</h2></div><span>Disponible</span></header>
          <p>Sélectionne uniquement les attractions réellement faites.</p>
          <div class="trip-passport-attractions">
            <button class="trip-passport-attraction" data-check-bound><span class="trip-passport-attraction__visual">Image</span><span class="trip-passport-attraction__copy"><strong>Attraction au nom particulièrement long</strong><small>Tu voulais absolument la faire</small><small class="trip-passport-attraction__warning">Dates de référence incertaines</small></span><i class="trip-passport-attraction__choice">○</i></button>
            <button class="trip-passport-attraction trip-passport-attraction--selected" data-check-bound><span class="trip-passport-attraction__visual">Image</span><span class="trip-passport-attraction__copy"><strong>Deuxième attraction représentative</strong><small>C’était une option</small></span><i class="trip-passport-attraction__choice">●</i></button>
          </div>
          <div class="trip-passport-day__confirm"><div><strong>Ton souvenir</strong><span>1 attraction sélectionnée</span></div><button>Créer le brouillon privé</button></div>
        </article>
      </div>
    </main>

    <main class="invitation-page" data-responsive-root="trip-invitation-preview">
      <a href="#">Retour à l'accueil</a>
      <article class="invitation-card-public surface" data-check-bound>
        <div class="invitation-card-public__intro"><h1>Une aventure européenne avec un titre très long</h1><p>Camille t'invite à préparer ce voyage.</p></div>
        <div class="invitation-card-public__facts"><div><i>◉</i><span>Rôle proposé</span><strong>Participant</strong></div><div><i>▣</i><span>Période approximative</span><strong>2027-07 → 2027-08</strong></div><div><i>♙</i><span>Taille du groupe</span><strong>2 à 5 membres</strong></div></div>
        <div class="invitation-card-public__privacy"><strong>Programme privé</strong><p>Aucun parc, jour, vote ou contrainte n'est révélé.</p></div>
        <div class="invitation-card-public__cta"><button>Me connecter pour continuer</button><p>Tu peux consulter cet aperçu sans compte.</p></div>
      </article>
    </main>
  </div>
  <section class="surface" data-check-bound>
    <h2>Donne une note à cette expérience</h2>
    <div class="rating-stars">
      <div class="rating-stars__score"><strong>Moyenne des notes</strong><span>4,25 / 5</span></div>
      <div class="rating-stars__control" role="radiogroup" aria-label="Choisis ta note">
        ${[1, 2, 3, 4, 5].map(star => `<span class="rating-stars__star" style="--fill: 50%"><span class="rating-stars__visual" aria-hidden="true"><i class="rating-stars__star-empty">☆</i><i class="rating-stars__star-filled">★</i></span><button type="button" role="radio" aria-label="Noter ${star - 0.5}" aria-checked="false" class="rating-stars__hit rating-stars__hit--left"></button><button type="button" role="radio" aria-label="Noter ${star}" aria-checked="false" class="rating-stars__hit rating-stars__hit--right"></button></span>`).join('')}
      </div>
    </div>
  </section>
  <section class="surface" data-check-bound>
    <article class="ui-park-card" data-check-bound>
      <div class="ui-park-card__visual"><img class="ui-park-card__logo" alt="Logo en attente de chargement" data-check-bound></div>
    </article>
    <article class="ui-featured-park-card" data-check-bound>
      <div class="ui-featured-park-card__logo-frame"><img class="ui-featured-park-card__logo" alt="Logo en attente de chargement" data-check-bound></div>
    </article>
  </section>
  <section class="surface" data-check-bound>
    <div class="park-location-card__map-placeholder" data-check-bound aria-hidden="true"></div>
  </section>
  <div class="app-public-layout" data-check-bound>
    <main class="app-layout-main app-public-layout__main">
      <section class="park-detail">
        <section class="park-banner park-banner--has-photo">
          <div class="park-banner__hero" data-check-bound>
            <div class="park-banner__photo" data-hero-slot></div>
            <div class="park-banner__content">
              <div class="park-logo-frame" data-check-bound></div>
              <div class="park-banner__info" data-check-bound><h1 class="park-banner__name">Ein besonders langer Freizeitparkname</h1>
              <div class="park-banner__meta"><span class="app-chip app-chip--soft">Middelburg · Niederlande</span><span class="app-chip app-chip--gold">Freizeitpark</span><span class="app-chip app-chip--lime">In Betrieb</span></div></div>
            </div>
          </div>
          <div class="park-banner__below">
            <section class="park-glance"><h2 class="park-glance__title">Auf einen Blick</h2>
              <a class="park-glance__tile" href="#" data-check-bound><span class="park-glance__icon"></span><span class="park-glance__copy"><strong>Preise und Tickets</strong><small>Veröffentlichte Preise ansehen</small></span></a>
              <a class="park-glance__tile" href="#" data-check-bound><span class="park-glance__icon"></span><span class="park-glance__copy"><strong>Daten und Öffnungszeiten</strong><small>Heute : 10:00–13:00, 14:00–18:30</small></span></a>
              <a class="park-glance__tile" href="#" data-check-bound><span class="park-glance__icon"></span><span class="park-glance__copy"><strong>Wetter heute</strong><small>Überwiegend bewölkt mit leichtem Regen · 8°C / 9°C</small></span></a>
            </section>
            <div class="park-banner__actions" data-check-bound><button data-check-bound>Alle Attraktionen und Orte entdecken</button><a data-check-bound>Zurück zur Übersicht</a></div>
          </div>
        </section>
        <div class="park-detail__body">
          <main class="park-main">
            <section class="park-main-photo" data-check-bound>
              <a class="park-main-photo__link" data-photo-state="unloaded" data-check-bound><img class="park-main-photo__img" alt="Photo en attente"></a>
              <a class="park-main-photo__link" data-photo-state="loaded" data-check-bound><img class="park-main-photo__img" width="1280" height="960" alt="Photo avec dimensions intrinsèques"></a>
            </section>
          </main>
          <aside class="park-sidebar"></aside>
        </div>
      </section>
    </main>
  </div>
  <section class="app-cookie-consent" data-check-bound>
    <div class="app-cookie-consent__inner" data-check-bound>
      <div class="app-cookie-consent__icon" aria-hidden="true">i</div>
      <div class="app-cookie-consent__content">
        <h2 class="app-cookie-consent__title">Cookies und Datenschutz</h2>
        <p class="app-cookie-consent__text">AmusementPark verwendet notwendige Cookies, damit die Website funktioniert. Zusätzliche Dienste bleiben deine Entscheidung.</p>
      </div>
      <div class="app-cookie-consent__actions">
        <button class="app-cookie-consent__button app-cookie-consent__button--ghost">Nur notwendige Cookies</button>
        <button class="app-cookie-consent__button app-cookie-consent__button--ghost">Einstellungen anpassen</button>
        <button class="app-cookie-consent__button app-cookie-consent__button--primary">Alle akzeptieren</button>
      </div>
    </div>
  </section>
  <nav class="test-mobile-navigation" aria-hidden="true">Navigation mobile</nav>`;

const baseStyles = `
  :root { --font-heading: sans-serif; --text-muted: #bbc5bc; --text-primary: #f5f5ec; --app-border: #67716a; --app-surface: #252c26; --app-surface-2: #1c241e; --c-rose: #ff477e; --c-orange: #ff7551; --c-sky: #49c9df; --c-gold: #d6a945; --c-lime: #d1ec70; --c-purple: #a978ff; --radius-md: 0.25rem; --radius-lg: 0.375rem; --shadow-lg: none; --bottom-nav-height: 4.75rem; --content-max-width: 1160px; --content-wide-max-width: 1480px; --topbar-height: 4rem; }
  * { box-sizing: border-box; }
  html, body { width: 100%; max-width: 100%; margin: 0; overflow-x: clip; }
  body { background: #151a17; color: var(--text-primary); font: 16px/1.4 sans-serif; }
  body[data-theme="light"] { --text-muted: #57605a; --text-primary: #19201d; --app-border: #aeb7ae; --app-surface: #eeefe8; --app-surface-2: #fff; --c-orange: #e54b28; --c-sky: #0c8ca3; --c-lime: #d5ed60; background: #f7f6f0; }
  button, input, select, textarea, a { max-width: 100%; font: inherit; }
  button, a { overflow-wrap: anywhere; }
  .surface { padding: 1rem; border: 1px solid var(--app-border); border-radius: var(--radius-lg); background: var(--app-surface); }
  .test-mobile-navigation { display: none; }
  @media (max-width: 36rem) { .test-mobile-navigation { position: fixed; z-index: 10; right: 0.75rem; bottom: 0; left: 0.75rem; display: grid; height: 4.75rem; place-items: center; border: 1px solid var(--app-border); border-radius: 1rem 1rem 0 0; background: #120d09; } }
`;

const evaluationScript = `
  (() => {
    document.body.dataset.theme = new URLSearchParams(window.location.search).get('theme') ?? 'dark';
    document.body.classList.add(document.body.dataset.theme + '-mode');
    const viewportRight = document.documentElement.clientWidth;
    const checked = Array.from(document.querySelectorAll('[data-responsive-root], [data-check-bound], input, select, textarea, button, a'))
      .filter((element) => !element.closest('.wishlist-strip'));
    const violations = [];
    const bodyStyle = getComputedStyle(document.body);
    for (const alias of ['--app-field', '--app-map', '--app-line', '--app-line-weak', '--app-on-accent']) {
      if (!bodyStyle.getPropertyValue(alias).trim()) {
        violations.push({ reason: 'unresolved-theme-alias', alias });
      }
    }
    if (document.documentElement.scrollWidth > viewportRight + 1) {
      violations.push({ selector: 'document', reason: 'horizontal-overflow', right: document.documentElement.scrollWidth, viewportRight });
    }
    const photoCredit = document.querySelector('.photo-carousel__credit');
    if (photoCredit.scrollWidth > photoCredit.clientWidth + 1) {
      violations.push({ reason: 'photo-credit-overflow' });
    }
    if (matchMedia('(max-width: 960px)').matches) {
      const photoCaption = document.querySelector('.photo-carousel__caption').getBoundingClientRect();
      const photo = document.querySelector('.photo-carousel__placeholder').getBoundingClientRect();
      for (const control of document.querySelectorAll('.photo-carousel__nav')) {
        const bounds = control.getBoundingClientRect();
        if (bounds.top < photo.top || bounds.bottom > photo.bottom || bounds.bottom > photoCaption.top) {
          violations.push({ reason: 'photo-navigation-overlaps-caption' });
        }
      }
    }
    for (const element of checked) {
      const bounds = element.getBoundingClientRect();
      if (bounds.left < -1 || bounds.right > viewportRight + 1) {
        violations.push({ selector: element.tagName.toLowerCase() + (element.className ? '.' + String(element.className).trim().replaceAll(' ', '.') : ''), reason: 'out-of-bounds', left: bounds.left, right: bounds.right, viewportRight });
      }
    }
    for (const element of document.querySelectorAll('[data-check-readable]')) {
      const bounds = element.getBoundingClientRect();
      if (bounds.width < 150 || bounds.height > 450) {
        violations.push({ selector: element.className, reason: 'compressed-readable-copy', width: bounds.width, height: bounds.height });
      }
    }
    const avatar = document.querySelector('.app-public-nav__profile-avatar').getBoundingClientRect();
    const expectedAvatarSize = viewportRight <= 680 ? 42 : 44;
    if (avatar.width !== expectedAvatarSize || avatar.height !== expectedAvatarSize) {
      violations.push({ reason: 'unbounded-header-avatar', width: avatar.width, height: avatar.height });
    }
    if (getComputedStyle(document.querySelector('.app-account-layout__shell--wide .app-account-layout__aside')).display !== 'none') {
      violations.push({ reason: 'profile-introduction-steals-content-width' });
    }
    for (const photo of document.querySelectorAll('.ui-park-card__photo')) {
      const bounds = photo.getBoundingClientRect();
      const visual = photo.closest('.ui-park-card__visual').getBoundingClientRect();
      if (Math.abs(bounds.width - visual.width) > 1 || bounds.height !== visual.height || bounds.height < 128) {
        violations.push({ reason: 'unreserved-card-photo', photoWidth: bounds.width, visualWidth: visual.width, photoHeight: bounds.height });
      }
    }
    const heroText = document.querySelector('.home-hero-card--1 .home-hero-card__content').getBoundingClientRect();
    if (heroText.width < 112) {
      violations.push({ selector: '.home-hero-card--1 .home-hero-card__content', reason: 'compressed-hero-title', width: heroText.width });
    }
    for (const target of document.querySelectorAll('.rating-stars__hit')) {
      const bounds = target.getBoundingClientRect();
      if (bounds.width < 24 || bounds.height < 24) {
        violations.push({ selector: target.className, reason: 'undersized-rating-target', width: bounds.width, height: bounds.height });
      }
    }
    for (const logo of document.querySelectorAll('.ui-park-card__logo, .ui-featured-park-card__logo')) {
      const bounds = logo.getBoundingClientRect();
      if (bounds.height < 40 || bounds.width < 40) {
        violations.push({ selector: logo.className, reason: 'unreserved-logo-space', width: bounds.width, height: bounds.height });
      }
    }
    for (const placeholder of document.querySelectorAll('.park-location-card__map-placeholder')) {
      if (placeholder.getBoundingClientRect().height !== 240) {
        violations.push({ selector: placeholder.className, reason: 'unreserved-map-space' });
      }
    }
    const unloadedPhoto = document.querySelector('[data-photo-state="unloaded"]').getBoundingClientRect();
    const loadedPhoto = document.querySelector('[data-photo-state="loaded"]').getBoundingClientRect();
    if (unloadedPhoto.height !== loadedPhoto.height || unloadedPhoto.height < 208 || unloadedPhoto.height > 352) {
      violations.push({ reason: 'unstable-park-photo-height', unloaded: unloadedPhoto.height, loaded: loadedPhoto.height });
    }
    const advertisedWidth = (sizes) => {
      for (const clause of sizes.split(',')) {
        const value = clause.trim();
        const conditional = value.match(/^\\((max-width: [^)]+)\\)\\s+(.+)$/);
        if (conditional && !matchMedia('(' + conditional[1] + ')').matches) continue;
        const probe = document.createElement('span');
        probe.style.cssText = 'display:block;position:fixed;visibility:hidden;width:' + (conditional ? conditional[2] : value);
        document.body.append(probe);
        const width = probe.getBoundingClientRect().width;
        probe.remove();
        return width;
      }
      return 0;
    };
    const actualHeroWidth = document.querySelector('[data-hero-slot]').getBoundingClientRect().width;
    const declaredHeroWidth = advertisedWidth(${JSON.stringify(heroImageSizes)});
    const declaredPhotoWidth = advertisedWidth(${JSON.stringify(mainPhotoSizes)});
    if (Math.abs(actualHeroWidth - declaredHeroWidth) > 2 || Math.abs(unloadedPhoto.width - declaredPhotoWidth) > 2) {
      violations.push({ reason: 'inaccurate-park-image-size', actualHeroWidth, declaredHeroWidth, actualPhotoWidth: unloadedPhoto.width, declaredPhotoWidth });
    }
    if (viewportRight <= 576) {
      for (const root of document.querySelectorAll('[data-responsive-root]')) {
        const bottomPadding = Number.parseFloat(getComputedStyle(root).paddingBottom);
        if (bottomPadding < 80) {
          violations.push({ selector: root.getAttribute('data-responsive-root'), reason: 'fixed-navigation-overlap', bottomPadding });
        }
      }
    }
    document.querySelector('#responsive-result').textContent = JSON.stringify({ viewportRight, violations });
  })();`;

const reservePort = () => new Promise((resolvePort, rejectPort) => {
  const server = createServer();
  server.once('error', rejectPort);
  server.listen(0, '127.0.0.1', () => {
    const address = server.address();
    const port = typeof address === 'object' && address ? address.port : null;
    server.close((error) => error ? rejectPort(error) : resolvePort(port));
  });
});

const waitForPageTarget = async (port) => {
  const deadline = Date.now() + 30000;
  while (Date.now() < deadline) {
    try {
      const response = await fetch(`http://127.0.0.1:${port}/json/list`);
      const targets = await response.json();
      const page = targets.find((target) => target.type === 'page');
      if (page?.webSocketDebuggerUrl) {
        return page.webSocketDebuggerUrl;
      }
    } catch {
      // Chrome has not opened its DevTools endpoint yet.
    }
    await new Promise((resolveWait) => setTimeout(resolveWait, 100));
  }
  throw new Error('Chrome did not expose a page target within thirty seconds.');
};

const connectDevTools = async (webSocketUrl) => {
  const socket = new WebSocket(webSocketUrl);
  await new Promise((resolveOpen, rejectOpen) => {
    socket.addEventListener('open', resolveOpen, { once: true });
    socket.addEventListener('error', rejectOpen, { once: true });
  });

  let sequence = 0;
  const pending = new Map();
  socket.addEventListener('message', (event) => {
    const message = JSON.parse(event.data);
    if (message.id) {
      const request = pending.get(message.id);
      pending.delete(message.id);
      if (message.error) {
        request?.reject(new Error(message.error.message));
      } else {
        request?.resolve(message.result);
      }
      return;
    }
  });

  return {
    close: () => socket.close(),
    send: (method, params = {}) => new Promise((resolveRequest, rejectRequest) => {
      const id = ++sequence;
      const timer = setTimeout(() => {
        pending.delete(id);
        rejectRequest(new Error(`Chromium request timed out: ${method}`));
      }, 15000);
      pending.set(id, {
        reject: (error) => { clearTimeout(timer); rejectRequest(error); },
        resolve: (value) => { clearTimeout(timer); resolveRequest(value); }
      });
      socket.send(JSON.stringify({ id, method, params }));
    })
  };
};

const workingDirectory = await mkdtemp(join(tmpdir(), 'trip-responsive-'));
let chromeProcess;
let devTools;
const evidenceResults = [];

try {
  const htmlPath = join(workingDirectory, 'trip-responsive.html');
  const html = `<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><style>${baseStyles}\n${componentStyles}</style></head><body>${fixtureMarkup}<pre id="responsive-result"></pre><script>${evaluationScript}</script></body></html>`;
  await writeFile(htmlPath, html, 'utf8');
  const port = await reservePort();
  chromeProcess = spawn(chromeExecutable, [
    '--headless=new',
    '--disable-gpu',
    '--disable-dev-shm-usage',
    '--hide-scrollbars',
    '--no-sandbox',
    '--remote-allow-origins=*',
    `--remote-debugging-port=${port}`,
    `--user-data-dir=${join(workingDirectory, 'chrome-profile')}`,
    'about:blank'
  ], { stdio: 'ignore' });
  const pageWebSocketUrl = await waitForPageTarget(port);
  devTools = await connectDevTools(pageWebSocketUrl);
  await devTools.send('Page.enable');
  await devTools.send('Runtime.enable');

  if (evidenceDirectory) {
    await mkdir(evidenceDirectory, { recursive: true });
  }

  for (const viewport of viewportCases) {
    for (const theme of themes) {
      await devTools.send('Emulation.setDeviceMetricsOverride', {
        width: viewport.width,
        height: viewport.height,
        deviceScaleFactor: 1,
        mobile: false,
        screenWidth: viewport.width,
        screenHeight: viewport.height
      });
      const query = `?width=${viewport.width}&height=${viewport.height}&theme=${theme}`;
      await devTools.send('Page.navigate', {
        url: `${pathToFileURL(htmlPath).href}${query}`
      });
      let evaluation;
      for (let attempt = 0; attempt < 100; attempt++) {
        evaluation = await devTools.send('Runtime.evaluate', {
          expression: `location.search === ${JSON.stringify(query)} && document.querySelector('#responsive-result')?.textContent`,
          returnByValue: true
        });
        if (evaluation.result?.value) break;
        await new Promise((resolveWait) => setTimeout(resolveWait, 100));
      }
      if (!evaluation.result?.value) {
        throw new Error(`Chrome did not return responsive measurements at ${viewport.width}x${viewport.height}px in ${theme} theme.`);
      }
      const result = JSON.parse(evaluation.result.value);
      if (result.viewportRight !== viewport.width || result.violations.length > 0) {
        throw new Error(`Trip responsive check failed at ${viewport.width}x${viewport.height}px in ${theme} theme: ${JSON.stringify(result)}`);
      }

      const evidence = {
        height: viewport.height,
        label: viewport.label,
        theme,
        violations: result.violations,
        viewportRight: result.viewportRight,
        width: viewport.width
      };
      if (evidenceDirectory) {
        const screenshotName = `v6-responsive-${viewport.width}x${viewport.height}-${theme}.webp`;
        const screenshot = await devTools.send('Page.captureScreenshot', {
          captureBeyondViewport: false,
          format: 'webp',
          fromSurface: true,
          quality: 72
        });
        await writeFile(join(evidenceDirectory, screenshotName), Buffer.from(screenshot.data, 'base64'));
        evidence.screenshot = screenshotName;
      }
      evidenceResults.push(evidence);
      console.log(`PASS ${viewport.width}x${viewport.height} ${theme}`);
    }
  }

  if (evidenceDirectory) {
    await writeFile(join(evidenceDirectory, 'responsive-report.json'), `${JSON.stringify({
      generatedAt: new Date().toISOString(),
      note: 'Static Chromium fixture: layout evidence only; final real-data Angular captures remain part of the owner review gate.',
      results: evidenceResults,
      themes,
      viewportWidths,
      zoom200ReflowProxyWidths: [320, 360, 390, 414, 480]
    }, null, 2)}\n`, 'utf8');
  }

  console.log(`V6 responsive fixture fits ${viewportCases.length} real Chromium viewports in light and dark themes: ${viewportWidths.join(', ')}px.`);
} finally {
  try { await devTools?.send('Browser.close'); } catch { /* Chromium can close the socket before its reply. */ }
  devTools?.close();
  if (chromeProcess && chromeProcess.exitCode === null) {
    chromeProcess.kill();
    await Promise.race([
      once(chromeProcess, 'exit'),
      new Promise((resolveWait) => setTimeout(resolveWait, 2000))
    ]);
  }
  await rm(workingDirectory, { force: true, recursive: true, maxRetries: 10, retryDelay: 100 });
}
