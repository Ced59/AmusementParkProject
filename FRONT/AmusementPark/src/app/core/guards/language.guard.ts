import { inject } from '@angular/core';
import { CanActivateFn, Router, UrlTree } from '@angular/router';
import { catchError, map, Observable, of } from 'rxjs';

import { TranslationService } from '@app/services/translation.service';

export const languageGuard: CanActivateFn = (route): Observable<boolean | UrlTree> | boolean | UrlTree => {
  const translationService = inject(TranslationService);
  const router = inject(Router);
  const lang: string = route.paramMap.get('lang') || 'en';

  if (!translationService.isValidLang(lang)) {
    // An unsupported language segment (unknown code or case variant such as
    // /FR/) names no real page: answer the not-found page, never the English
    // home page served under the wrong URL.
    return router.createUrlTree(['/en/not-found']);
  }

  return translationService.useLang(lang).pipe(
    map((): boolean => true),
    catchError((): Observable<UrlTree> => of(router.createUrlTree(['/en/home'])))
  );
};
