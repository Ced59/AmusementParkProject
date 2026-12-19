/**
 * Miroir frontend de `SeoPageValuePolicy.cs` : les memes seuils decident des
 * balises robots et des alternates hreflang cote front, et de l'inclusion au
 * sitemap et des soumissions IndexNow cote API. Un test de parite verifie que
 * les constantes, les categories indexables, les champs techniques et la
 * table d'entites HTML ne divergent pas entre les deux implementations.
 */
export const MINIMUM_INDEXABLE_IMAGE_GALLERY_ENTRIES: number = 3;
export const MINIMUM_INDEXABLE_COLLECTION_ENTRIES: number = 2;

/**
 * Longueur minimale, dans la langue de la page et apres normalisation
 * (entites HTML decodees, balises retirees, espaces collapses, trim), de la
 * description d'un element de parc indexable. Longueur en unites UTF-16,
 * comme cote API.
 */
export const MINIMUM_INDEXABLE_PARK_ITEM_DESCRIPTION_LENGTH: number = 300;

/**
 * Nombre minimal de jours de prevision meteo disponibles pour qu'une page
 * meteo de parc soit indexable. L'API applique le meme predicat au nombre
 * de jours de prevision stockes : sans prevision reelle, la page est en
 * noindex et hors sitemap.
 */
export const MINIMUM_WEATHER_FORECAST_DAYS: number = 1;

/**
 * Nombre minimal d'elements publics rattaches a une zone pour que sa page
 * detail soit indexable.
 */
export const MINIMUM_PARK_ZONE_ITEM_COUNT: number = 5;

/**
 * Longueur minimale normalisee de la description d'une zone indexable,
 * dans la langue exacte de la page. Meme plancher de paragraphe reel que
 * les fiches elements (300 caracteres).
 */
export const MINIMUM_PARK_ZONE_DESCRIPTION_LENGTH: number = 300;

/**
 * Nombre minimal de liens publics (attractions pour un constructeur,
 * parcs pour un exploitant ou un fondateur) pour qu'une page de reference
 * soit indexable.
 */
export const MINIMUM_REFERENCE_LINK_COUNT: number = 3;

/**
 * Longueur minimale normalisee de la description ou biographie d'une
 * reference indexable, dans la langue exacte de la page.
 */
export const MINIMUM_REFERENCE_DESCRIPTION_LENGTH: number = 300;

/**
 * Nombre minimal de commentaires visibles pour qu'une page de discussion
 * soit indexable.
 */
export const MINIMUM_COMMENT_COUNT: number = 3;

/**
 * Longueur minimale normalisee cumulee des resumes des evenements d'une
 * chronologie, dans la langue exacte de la page. Arbitrage du 19 decembre
 * 2026 : aucun seuil sur le nombre d'evenements, la qualification porte
 * sur la substance ecrite ; plancher de 300 caracteres cumules, aligne
 * sur le plancher de paragraphe reel des descriptions. Les longueurs sont
 * calculees par l'API sur l'ensemble des evenements et exposees dans le
 * contrat de la chronologie ; le front ne fait que les consommer.
 */
export const MINIMUM_HISTORY_TIMELINE_SUMMARY_LENGTH: number = 300;

/**
 * Categories d'elements a experience nommee, seules indexables. Les
 * restaurants, boutiques, services, transports, hotels et autres elements
 * restent accessibles et mailles, mais en noindex et hors sitemap.
 */
export const INDEXABLE_PARK_ITEM_CATEGORIES: readonly string[] = [
  'Attraction',
  'Show',
  'Animal'
];

/**
 * Definition figee des caracteristiques techniques (mesure de distribution
 * SEO du 18 decembre 2026) : au moins un champ structure parmi fabricant,
 * modele, materiau, assise, lancement, retenue, duree, capacite, hauteur,
 * longueur, vitesse, chute, inversions, trains, vehicules et places. Les
 * champs d'interieur, d'exposition a l'eau et de conditions d'acces n'en
 * font volontairement pas partie.
 */
export const PARK_ITEM_TECHNICAL_CHARACTERISTIC_FIELDS: readonly string[] = [
  'manufacturerId',
  'model',
  'materialType',
  'seatingType',
  'launchType',
  'restraintType',
  'durationInSeconds',
  'capacityPerHour',
  'heightInMeters',
  'heightInFeet',
  'lengthInMeters',
  'lengthInFeet',
  'speedInKmH',
  'speedInMph',
  'dropInMeters',
  'dropInFeet',
  'inversionCount',
  'trainCount',
  'carsPerTrain',
  'ridersPerVehicle'
];

export interface ParkItemTechnicalCharacteristicsSource {
  manufacturerId?: string | null;
  model?: string | null;
  materialType?: string | null;
  seatingType?: string | null;
  launchType?: string | null;
  restraintType?: string | null;
  durationInSeconds?: number | null;
  capacityPerHour?: number | null;
  heightInMeters?: number | null;
  heightInFeet?: number | null;
  lengthInMeters?: number | null;
  lengthInFeet?: number | null;
  speedInKmH?: number | null;
  speedInMph?: number | null;
  dropInMeters?: number | null;
  dropInFeet?: number | null;
  inversionCount?: number | null;
  trainCount?: number | null;
  carsPerTrain?: number | null;
  ridersPerVehicle?: number | null;
}

export interface ParkItemSeoValueSignals {
  category: string;
  /** Éligibilité domaine fournie par l'API, jamais recalculée côté front. */
  isPublishable: boolean;
  hasPhoto: boolean;
  hasTechnicalCharacteristics: boolean;
  descriptionLengthByLanguage: Readonly<Record<string, number>>;
  status: string | null;
  adminReviewStatus: string | null;
}

export interface ParkItemLocalizedDescription {
  languageCode: string;
  value: string;
}

const HTML_ENTITY_CODE_POINTS: string = 'nbsp=160,iexcl=161,cent=162,pound=163,curren=164,yen=165,brvbar=166,sect=167,uml=168,copy=169,ordf=170,laquo=171,not=172,shy=173,reg=174,macr=175,deg=176,plusmn=177,sup2=178,sup3=179,acute=180,micro=181,para=182,middot=183,cedil=184,sup1=185,ordm=186,raquo=187,frac14=188,frac12=189,frac34=190,iquest=191,Agrave=192,Aacute=193,Acirc=194,Atilde=195,Auml=196,Aring=197,AElig=198,Ccedil=199,Egrave=200,Eacute=201,Ecirc=202,Euml=203,Igrave=204,Iacute=205,Icirc=206,Iuml=207,ETH=208,Ntilde=209,Ograve=210,Oacute=211,Ocirc=212,Otilde=213,Ouml=214,times=215,Oslash=216,Ugrave=217,Uacute=218,Ucirc=219,Uuml=220,Yacute=221,THORN=222,szlig=223,agrave=224,aacute=225,acirc=226,atilde=227,auml=228,aring=229,aelig=230,ccedil=231,egrave=232,eacute=233,ecirc=234,euml=235,igrave=236,iacute=237,icirc=238,iuml=239,eth=240,ntilde=241,ograve=242,oacute=243,ocirc=244,otilde=245,ouml=246,divide=247,oslash=248,ugrave=249,uacute=250,ucirc=251,uuml=252,yacute=253,thorn=254,yuml=255,quot=34,amp=38,apos=39,lt=60,gt=62,OElig=338,oelig=339,Scaron=352,scaron=353,Yuml=376,fnof=402,circ=710,tilde=732,ensp=8194,emsp=8195,thinsp=8201,zwnj=8204,zwj=8205,lrm=8206,rlm=8207,ndash=8211,mdash=8212,lsquo=8216,rsquo=8217,sbquo=8218,ldquo=8220,rdquo=8221,bdquo=8222,dagger=8224,Dagger=8225,bull=8226,hellip=8230,permil=8240,prime=8242,Prime=8243,lsaquo=8249,rsaquo=8250,oline=8254,frasl=8260,euro=8364,trade=8482,larr=8592,uarr=8593,rarr=8594,darr=8595,harr=8596,minus=8722,lowast=8727,radic=8730,infin=8734,and=8743,or=8744,cap=8745,cup=8746,int=8747,sim=8764,cong=8773,asymp=8776,ne=8800,equiv=8801,le=8804,ge=8805,sub=8834,sup=8835,nsub=8836,sube=8838,supe=8839,oplus=8853,otimes=8855,perp=8869,sdot=8901,Alpha=913,Beta=914,Gamma=915,Delta=916,Epsilon=917,Zeta=918,Eta=919,Theta=920,Iota=921,Kappa=922,Lambda=923,Mu=924,Nu=925,Xi=926,Omicron=927,Pi=928,Rho=929,Sigma=931,Tau=932,Upsilon=933,Phi=934,Chi=935,Psi=936,Omega=937,alpha=945,beta=946,gamma=947,delta=948,epsilon=949,zeta=950,eta=951,theta=952,iota=953,kappa=954,lambda=955,mu=956,nu=957,xi=958,omicron=959,pi=960,rho=961,sigmaf=962,sigma=963,tau=964,upsilon=965,phi=966,chi=967,psi=968,omega=969,thetasym=977,upsih=978,piv=982,spades=9824,clubs=9827,hearts=9829,diams=9830';

const HTML_ENTITY_CODE_POINT_BY_NAME: ReadonlyMap<string, number> = new Map<string, number>(
  HTML_ENTITY_CODE_POINTS.split(',').map((pair: string): [string, number] => {
    const separatorIndex: number = pair.indexOf('=');
    return [pair.slice(0, separatorIndex), Number(pair.slice(separatorIndex + 1))];
  })
);

const CLOSED_DEFINITIVELY_STATUS_TOKENS: ReadonlySet<string> = new Set<string>([
  'closeddefinitively',
  'permanentlyclosed',
  'definitivelyclosed',
  'fermedefinitivement'
]);

export function isImageGalleryIndexable(entryCount: number): boolean {
  return entryCount >= MINIMUM_INDEXABLE_IMAGE_GALLERY_ENTRIES;
}

export function isCollectionIndexable(entryCount: number): boolean {
  return entryCount >= MINIMUM_INDEXABLE_COLLECTION_ENTRIES;
}

/**
 * Les galeries d'images de parc dupliquent la fiche parente : jamais
 * indexables, quel que soit le nombre d'images publiees. Les pages restent
 * accessibles et maillees, en noindex, hors sitemap et hors IndexNow.
 */
export function isParkImageGalleryPageIndexable(): boolean {
  return false;
}

/**
 * Meme regle que la galerie de parc, pour les galeries d'images d'elements
 * de parc : jamais indexables, en noindex, hors sitemap et hors IndexNow.
 */
export function isParkItemImageGalleryPageIndexable(): boolean {
  return false;
}

/**
 * La page carte d'un parc est une page-outil sans intention de recherche
 * autonome : jamais indexable, en noindex, hors sitemap et hors IndexNow,
 * qu'elle affiche des reperes interactifs ou des plans officiels.
 */
export function isParkMapPageIndexable(): boolean {
  return false;
}

/**
 * La liste des elements d'un parc duplique la fiche parc et les zones :
 * jamais indexable, en noindex, hors sitemap et hors IndexNow, quel que
 * soit le nombre d'elements publics.
 */
export function isParkItemListPageIndexable(): boolean {
  return false;
}

/**
 * Une page meteo de parc n'est indexable que si une prevision est
 * reellement disponible, c'est-a-dire si l'endpoint de prevision retourne
 * au moins un jour. Meme predicat cote API.
 */
export function isWeatherForecastIndexable(forecastDayCount: number): boolean {
  return forecastDayCount >= MINIMUM_WEATHER_FORECAST_DAYS;
}

export function isHistoryTimelineIndexable(entryCount: number, summaryLength: number, url: string): boolean {
  return !url.includes('?')
    && isCollectionIndexable(entryCount)
    && summaryLength >= MINIMUM_HISTORY_TIMELINE_SUMMARY_LENGTH;
}

/**
 * Une page horaires n'est indexable que si le parc a des donnees
 * d'horaires publiees. Arbitrage du 19 decembre 2026 : aucune fenetre de
 * jours futurs, pour eviter le yo-yo saisonnier ; seule l'existence de
 * donnees compte, comme cote API.
 */
export function isParkOpeningHoursIndexable(hasScheduleData: boolean): boolean {
  return hasScheduleData;
}

/**
 * Une zone n'est indexable que si elle regroupe au moins cinq elements
 * publics et porte une description reelle dans la langue de la page.
 */
export function isParkZoneIndexable(publicItemCount: number, descriptionLength: number): boolean {
  return publicItemCount >= MINIMUM_PARK_ZONE_ITEM_COUNT
    && descriptionLength >= MINIMUM_PARK_ZONE_DESCRIPTION_LENGTH;
}

/**
 * La liste des zones d'un parc n'est indexable que si le parc compte au
 * moins deux zones elles-memes indexables dans la langue de la page.
 */
export function isParkZoneListIndexable(indexableZoneCount: number): boolean {
  return isCollectionIndexable(indexableZoneCount);
}

/**
 * Une reference (constructeur, exploitant, fondateur) n'est indexable que
 * si elle est reliee a au moins trois entites publiques et porte une
 * description reelle dans la langue de la page.
 */
export function isReferenceIndexable(linkCount: number, descriptionLength: number): boolean {
  return linkCount >= MINIMUM_REFERENCE_LINK_COUNT
    && descriptionLength >= MINIMUM_REFERENCE_DESCRIPTION_LENGTH;
}

/**
 * Une page de discussion n'est indexable qu'a partir de trois
 * commentaires visibles.
 */
export function isCommentThreadIndexable(commentCount: number): boolean {
  return commentCount >= MINIMUM_COMMENT_COUNT;
}

export function isParkItemCategoryIndexable(category: string): boolean {
  return INDEXABLE_PARK_ITEM_CATEGORIES.includes(category);
}

export function hasParkItemTechnicalCharacteristics(
  details: ParkItemTechnicalCharacteristicsSource | null | undefined
): boolean {
  if (!details) {
    return false;
  }

  return hasText(details.manufacturerId)
    || hasText(details.model)
    || hasText(details.materialType)
    || hasText(details.seatingType)
    || hasText(details.launchType)
    || hasText(details.restraintType)
    || details.durationInSeconds != null
    || details.capacityPerHour != null
    || details.heightInMeters != null
    || details.heightInFeet != null
    || details.lengthInMeters != null
    || details.lengthInFeet != null
    || details.speedInKmH != null
    || details.speedInMph != null
    || details.dropInMeters != null
    || details.dropInFeet != null
    || details.inversionCount != null
    || details.trainCount != null
    || details.carsPerTrain != null
    || details.ridersPerVehicle != null;
}

/**
 * Miroir de `ParkItemStatusNormalizer.IsClosedDefinitively` cote API : un
 * element retire (Removed) n'est pas ferme definitivement et reste eligible,
 * comme dans le sitemap.
 */
export function isParkItemClosedDefinitively(status: string | null | undefined): boolean {
  if (!status) {
    return false;
  }

  const token: string = status
    .trim()
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/[ _\-']/g, '')
    .toLowerCase();
  return CLOSED_DEFINITIVELY_STATUS_TOKENS.has(token);
}

/**
 * Predicat d'indexabilite d'une fiche element dans une langue donnee,
 * strictement aligne sur le sitemap.
 */
export function isParkItemIndexable(signals: ParkItemSeoValueSignals, language: string): boolean {
  const descriptionLength: number = signals.descriptionLengthByLanguage[language.trim().toLowerCase()] ?? 0;
  return isParkItemCategoryIndexable(signals.category)
    && signals.isPublishable
    && descriptionLength >= MINIMUM_INDEXABLE_PARK_ITEM_DESCRIPTION_LENGTH
    && (signals.hasPhoto || signals.hasTechnicalCharacteristics)
    && !isParkItemClosedDefinitively(signals.status)
    && signals.adminReviewStatus !== 'NotRelevant';
}

export function resolveIndexableParkItemLanguages(
  signals: ParkItemSeoValueSignals,
  languages: readonly string[]
): string[] {
  return languages.filter((language: string): boolean => isParkItemIndexable(signals, language));
}

/**
 * Langues dans lesquelles le detail d'une zone passe le seuil de valeur :
 * seuls les alternates hreflang de ces langues sont emis, comme pour les
 * fiches elements, pour que le cluster declare coincide avec les pages
 * reellement indexables dans chaque langue.
 */
export function resolveIndexableParkZoneLanguages(
  publicItemCount: number,
  descriptionLengthByLanguage: Readonly<Record<string, number>>,
  languages: readonly string[]
): string[] {
  return languages.filter((language: string): boolean =>
    isParkZoneIndexable(publicItemCount, descriptionLengthByLanguage[language.trim().toLowerCase()] ?? 0));
}

/**
 * Langues dans lesquelles la liste des zones d'un parc passe le seuil de
 * valeur, a partir du nombre de zones indexables calcule par langue.
 */
export function resolveIndexableParkZoneListLanguages(
  indexableZoneCountByLanguage: Readonly<Record<string, number>>,
  languages: readonly string[]
): string[] {
  return languages.filter((language: string): boolean =>
    isParkZoneListIndexable(indexableZoneCountByLanguage[language.trim().toLowerCase()] ?? 0));
}

/**
 * Langues dans lesquelles une page de reference passe le seuil de valeur.
 */
export function resolveIndexableReferenceLanguages(
  linkCount: number,
  descriptionLengthByLanguage: Readonly<Record<string, number>>,
  languages: readonly string[]
): string[] {
  return languages.filter((language: string): boolean =>
    isReferenceIndexable(linkCount, descriptionLengthByLanguage[language.trim().toLowerCase()] ?? 0));
}

/**
 * Langues dans lesquelles une chronologie passe le seuil de substance.
 */
export function resolveIndexableHistoryTimelineLanguages(
  entryCount: number,
  summaryLengthByLanguage: Readonly<Record<string, number>>,
  url: string,
  languages: readonly string[]
): string[] {
  return languages.filter((language: string): boolean =>
    isHistoryTimelineIndexable(entryCount, summaryLengthByLanguage[language.trim().toLowerCase()] ?? 0, url));
}

/**
 * Longueurs normalisees des descriptions par langue exacte, sans fallback.
 * Codes langue trim + minuscules ; en cas de doublon de langue, seule la
 * premiere occurrence compte.
 */
/**
 * Meme mesure que `measureParkItemDescriptionLengths`, sous un nom neutre
 * pour les autres entites localisees (zones, references).
 */
export function measureLocalizedDescriptionLengths(
  descriptions: readonly ParkItemLocalizedDescription[] | null | undefined
): Record<string, number> {
  return measureParkItemDescriptionLengths(descriptions);
}

export function measureParkItemDescriptionLengths(
  descriptions: readonly ParkItemLocalizedDescription[] | null | undefined
): Record<string, number> {
  const lengthsByLanguage: Record<string, number> = {};
  if (!descriptions) {
    return lengthsByLanguage;
  }

  for (const description of descriptions) {
    const languageCode: string = description.languageCode?.trim().toLowerCase() ?? '';
    if (languageCode.length === 0 || languageCode in lengthsByLanguage) {
      continue;
    }

    lengthsByLanguage[languageCode] = measureNormalizedDescriptionLength(description.value);
  }

  return lengthsByLanguage;
}

/**
 * Longueur UTF-16 apres decodage des entites HTML, suppression des balises,
 * collapse des espaces et trim. Normalisation strictement identique a celle
 * de l'API.
 */
export function measureNormalizedDescriptionLength(value: string | null | undefined): number {
  if (!value) {
    return 0;
  }

  const decoded: string = value.replace(
    /&(#x[0-9a-fA-F]+|#[0-9]+|[A-Za-z][A-Za-z0-9]+);/g,
    (match: string, body: string): string => decodeHtmlEntity(match, body)
  );
  const withoutTags: string = decoded.replace(/<[^>]*>/g, '');
  const collapsed: string = withoutTags.replace(
    /[\t\n\v\f\r \u0085\u00a0\u1680\u2000-\u200a\u2028\u2029\u202f\u205f\u3000\ufeff]+/g,
    ' '
  );
  return collapsed.replace(/^ +| +$/g, '').length;
}

function decodeHtmlEntity(match: string, body: string): string {
  let codePoint: number | undefined;
  if (body.startsWith('#x')) {
    codePoint = Number.parseInt(body.slice(2), 16);
  } else if (body.startsWith('#')) {
    codePoint = Number.parseInt(body.slice(1), 10);
  } else {
    codePoint = HTML_ENTITY_CODE_POINT_BY_NAME.get(body);
  }

  if (codePoint === undefined
    || !Number.isSafeInteger(codePoint)
    || codePoint < 1
    || codePoint > 0x10ffff
    || (codePoint >= 0xd800 && codePoint <= 0xdfff)) {
    return match;
  }

  return String.fromCodePoint(codePoint);
}

function hasText(value: string | null | undefined): boolean {
  return !!value && value.trim().length > 0;
}
