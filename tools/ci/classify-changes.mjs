// IMP-004: conservative monorepo change classification. No rename detection: both paths are evaluated.
import { execFileSync } from 'node:child_process';
import { appendFileSync } from 'node:fs';
import { pathToFileURL } from 'node:url';

export function classify(paths, event) {
  if (!["pull_request","push","workflow_dispatch"].includes(event)) throw new Error("Unsupported event");
  if (event === "workflow_dispatch") return {web:"true",web_ci:"true",mobile:"false",scope:"manual"};
  if (!Array.isArray(paths) || paths.some(p => typeof p !== "string" || !p || p.startsWith("/") || p.split("/").some(part=>part===".." || part==="."))) throw new Error("Invalid changed paths");
  const isMobile = p => p.startsWith("MOBILE/") || p === ".github/workflows/mobile-dev-distribution.yml" || p === ".github/workflows/mobile-qualification.yml";
  // These two policy files are tested on every run. Only their own changes
  // require shared Web CI, never a deployment by themselves.
  const isScopePolicy = p => p === "tools/ci/classify-changes.mjs" || p === "tools/ci/classify-changes.test.mjs";
  const isMobileDoc = p => p.startsWith("docs/roadmaps/mobile-implementation/") && p.endsWith(".md") || /^docs\/(?:architecture|product)\/mobile-[^/]+\.md$/.test(p) || p === "docs/roadmaps/mobile-implementation-roadmap.md";
  const isDoc = p => p.startsWith("docs/") && p.endsWith(".md") || p === "README.md" || p === "AGENTS.md" || p.startsWith("docs/roadmaps/world-integration/") && p.endsWith(".json");
  const mobile = paths.some(isMobile);
  const web = paths.some(p => !isMobile(p) && !isDoc(p) && !isScopePolicy(p));
  // A mobile release must not accidentally pull a Web version bump into production.
  const webVersion = 'FRONT/AmusementPark/release-version.json';
  if (mobile && paths.includes(webVersion) && !paths.some(p => p !== webVersion && !isMobile(p) && !isDoc(p) && !isScopePolicy(p))) {
    throw new Error('Mobile-only change must not bump the Web version');
  }
  const webCI = web || !mobile || paths.some(p=>isScopePolicy(p) || isDoc(p) && !isMobileDoc(p));
  return {web:String(web),web_ci:String(webCI),mobile:String(mobile),scope:web?(mobile?"mixed":"web"):mobile?"mobile":"docs"};
}

export function changedPaths(base, head, cwd = process.cwd()) {
  if (!/^[0-9a-f]{40}$/.test(base) || !/^[0-9a-f]{40}$/.test(head)) throw new Error('Invalid diff SHA');
  // First push must never skip production checks.
  if (/^0{40}$/.test(base)) return ['.github/initial-push'];
  const raw = execFileSync('git', ['-c', 'gc.auto=0', 'diff', '--name-only', '--no-renames', '-z', base, head, '--'], {cwd, encoding:'utf8', maxBuffer: 8 * 1024 * 1024});
  return raw.split('\0').filter(Boolean);
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  const {GITHUB_EVENT_NAME: event, CHANGE_BASE: base, CHANGE_HEAD: head, GITHUB_OUTPUT: output} = process.env;
  const result = classify(event === 'workflow_dispatch' ? [] : changedPaths(base, head), event);
  if (!output) throw new Error('Missing GITHUB_OUTPUT');
  appendFileSync(output, Object.entries(result).map(([key,value]) => key + '=' + value + '\n').join(''));
  console.log('Change scope:', result.scope);
}
