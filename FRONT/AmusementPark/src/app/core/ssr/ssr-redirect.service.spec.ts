import { SsrRedirectService } from './ssr-redirect.service';
import { SsrResponseLike } from './ssr-response.token';

describe('SsrRedirectService', () => {
  it('sets a 301 status and a Location header on the SSR response', () => {
    const headers: Record<string, string> = {};
    let statusCode: number | null = null;
    const response: SsrResponseLike = {
      status: (code: number): SsrResponseLike => {
        statusCode = code;
        return response;
      },
      setHeader: (name: string, value: string): void => {
        headers[name] = value;
      }
    };

    new SsrRedirectService(response).setPermanentRedirect('https://amusement-parks.fun/fr/park/abc/europa-park');

    expect(statusCode).toBe(301);
    expect(headers['Location']).toBe('https://amusement-parks.fun/fr/park/abc/europa-park');
  });

  it('does nothing without an SSR response (browser rendering)', () => {
    expect(() => new SsrRedirectService(null).setPermanentRedirect('https://amusement-parks.fun/fr/home')).not.toThrow();
  });

  it('tolerates a response without header support', () => {
    let statusCode: number | null = null;
    const response: SsrResponseLike = {
      status: (code: number): SsrResponseLike => {
        statusCode = code;
        return response;
      }
    };

    new SsrRedirectService(response).setPermanentRedirect('https://amusement-parks.fun/fr/home');

    expect(statusCode).toBe(301);
  });
});
