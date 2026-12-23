import { Inject, Injectable, Optional } from '@angular/core';

import { SSR_RESPONSE, SsrResponseLike } from './ssr-response.token';

@Injectable({ providedIn: 'root' })
export class SsrRedirectService {
  constructor(@Optional() @Inject(SSR_RESPONSE) private readonly response: SsrResponseLike | null) {
  }

  setPermanentRedirect(location: string): void {
    if (!this.response) {
      return;
    }

    this.response.status(301);
    this.response.setHeader?.('Location', location);
  }
}
