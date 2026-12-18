import { Injectable } from '@angular/core';

import { CanonicalUrlService } from './canonical-url.service';
import { SEO_DEFAULT_LANGUAGE, SEO_LANGUAGES, SeoLanguageDefinition } from './seo-languages';
import { SeoAlternateLink } from './models/seo-route-data.model';

@Injectable({
  providedIn: 'root'
})
export class HreflangService {
  constructor(private readonly canonicalUrlService: CanonicalUrlService) {
  }

  /**
   * Sans `languages`, toutes les langues SEO sont declarees. Avec une liste,
   * seuls les alternates des langues fournies (indexables) sont emis, et
   * x-default pointe vers l'anglais s'il en fait partie, sinon vers la
   * premiere langue fournie dans l'ordre SEO. Une liste vide n'emet rien.
   */
  buildAlternates(currentUrl: string, languages?: readonly string[]): SeoAlternateLink[] {
    const includedLanguages: SeoLanguageDefinition[] = languages === undefined
      ? [...SEO_LANGUAGES]
      : SEO_LANGUAGES.filter((language: SeoLanguageDefinition): boolean =>
        languages.some((candidate: string): boolean => candidate.trim().toLowerCase() === language.language));

    if (includedLanguages.length === 0) {
      return [];
    }

    const alternates: SeoAlternateLink[] = includedLanguages.map((language: SeoLanguageDefinition): SeoAlternateLink => ({
      hreflang: language.hreflang,
      href: this.canonicalUrlService.buildAbsoluteUrl(this.canonicalUrlService.replaceLanguage(currentUrl, language.language))
    }));

    const defaultLanguage: string = includedLanguages.some(
      (language: SeoLanguageDefinition): boolean => language.language === SEO_DEFAULT_LANGUAGE)
      ? SEO_DEFAULT_LANGUAGE
      : includedLanguages[0].language;

    alternates.push({
      hreflang: 'x-default',
      href: this.canonicalUrlService.buildAbsoluteUrl(
        languages === undefined && this.isHomeClusterUrl(currentUrl)
          ? '/'
          : this.canonicalUrlService.replaceLanguage(currentUrl, defaultLanguage)
      )
    });

    return alternates;
  }

  private isHomeClusterUrl(url: string): boolean {
    const segments: string[] = url
      .split(/[?#]/, 1)[0]
      .split('/')
      .filter((segment: string): boolean => segment.length > 0);

    if (segments.length === 0) {
      return true;
    }

    return segments.length === 2
      && segments[1] === 'home'
      && SEO_LANGUAGES.some((language: SeoLanguageDefinition): boolean => language.language === segments[0]);
  }
}
