import { InjectionToken } from '@angular/core';

export interface SsrResponseLike {
  status(code: number): SsrResponseLike;
  setHeader?(name: string, value: string): void;
}

export const SSR_RESPONSE = new InjectionToken<SsrResponseLike | null>('SSR_RESPONSE');
