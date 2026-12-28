export function isPublicNewsListRoute(path: string): boolean {
  return /^\/[a-z]{2}\/actualites\/?$/i.test(path);
}

export function isPublicNewsArticleRoute(path: string): boolean {
  return /^\/[a-z]{2}\/actualites\/[^/]+\/?$/i.test(path);
}
