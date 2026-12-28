import { inject, InjectionToken } from '@angular/core';

import { NewsApiService } from '@data-access/news/news-api.service';

export interface AdminNewsDataPort extends Pick<
  NewsApiService,
  'getAdminPage' | 'getAdminById' | 'create' | 'update' | 'publish' | 'retract' | 'delete'
> {
}

export const ADMIN_NEWS_DATA_PORT = new InjectionToken<AdminNewsDataPort>('ADMIN_NEWS_DATA_PORT', {
  providedIn: 'root',
  factory: (): AdminNewsDataPort => inject(NewsApiService)
});
