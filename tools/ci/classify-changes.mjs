// IMP-004: conservative monorepo change classification. No rename detection: both paths are evaluated.
import { execFileSync } from 'node:child_process';
import { appendFileSync } from 'node:fs';
import { pathToFileURL } from 'node:url';

// Exact owner-requested CI-only transitions, not a general exemption for production.yml.
export function isPinnedMobileCiTransition(before, after) {
  return (before === '8c148c71eb63dc5638714f89526b4e6585072182' && after === '7216c9d0d65ae22437bd1370defa3cc80ce3aa4e') ||
    (before === '7216c9d0d65ae22437bd1370defa3cc80ce3aa4e' && after === '87b91f467b63bde28dda1595e9d673f031a8060a') ||
    (before === '87b91f467b63bde28dda1595e9d673f031a8060a' && after === 'e3dd03d25fe294fffafff2a2653b7610158e1586');
}
function androidOnly(path) {
  return /^(MOBILE\/|MOBILE\/experiments\/imp-005\/)(androidApp\/|shared\/src\/(androidMain|androidUnitTest|androidInstrumentedTest)\/)/.test(path);
}
export function classify(paths, event, pinnedTransition = false) {
  if (!["pull_request","push","workflow_dispatch"].includes(event)) throw new Error("Unsupported event");
  if (event === "workflow_dispatch") return {web:"true",web_ci:"true",web_front:"true",web_back:"true",contract:"true",mobile:"false",mobile_ios:"false",scope:"manual"};
  if (!Array.isArray(paths) || paths.some(p => typeof p !== "string" || !p || p.startsWith("/") || p.split("/").some(part=>part===".." || part==="."))) throw new Error("Invalid changed paths");
  const isMobile = p => p.startsWith("MOBILE/") || p === ".github/workflows/mobile-dev-distribution.yml" || p === ".github/workflows/mobile-qualification.yml" || p === ".github/workflows/mobile-ios-qualification.yml" || pinnedTransition && p === ".github/workflows/production.yml";
  // These two policy files are tested on every run. Only their own changes
  // require shared Web CI, never a deployment by themselves.
  const isScopePolicy = p => p === "tools/ci/classify-changes.mjs" || p === "tools/ci/classify-changes.test.mjs";
  const isMobileDoc = p => p.startsWith("docs/roadmaps/mobile-implementation/") && p.endsWith(".md") || /^docs\/(?:architecture|product)\/mobile-[^/]+\.md$/.test(p) || p === "docs/roadmaps/mobile-implementation-roadmap.md";
  const isDoc = p => p.startsWith("docs/") && p.endsWith(".md") || p === "README.md" || p === "AGENTS.md" || p.startsWith("docs/roadmaps/world-integration/") && p.endsWith(".json");
  const mobile = paths.some(isMobile);
  // IMP-015: Application compiles the shared C# contract and embeds pack schemas.
  // Keep the mobile checks as well: shared contract changes are mixed releases.
  const isSharedPackContract = p => p.startsWith("MOBILE/tools/PackContracts/") || p.startsWith("MOBILE/contracts/packs/");
  const isWebRuntime = p => isSharedPackContract(p) || !isMobile(p) && !isDoc(p) && !isScopePolicy(p);
  const web = paths.some(isWebRuntime);
  // A mobile release must not accidentally pull a Web version bump into production.
  const webVersion = 'FRONT/AmusementPark/release-version.json';
  if (mobile && paths.includes(webVersion) && !paths.some(p => p !== webVersion && isWebRuntime(p))) {
    throw new Error('Mobile-only change must not bump the Web version');
  }
  const webCI = web || !mobile || paths.some(p=>isScopePolicy(p) || isDoc(p) && !isMobileDoc(p));
  const mobileIOS = mobile && (web || paths.some(p => isMobile(p) && !androidOnly(p)));
  // Q1: split the Web scope per side so the backend and frontend suites only
  // run for the side a change touches. Shared deployment, workflow and CI
  // inputs and any unknown non-mobile, non-doc path select both sides: a
  // conservative change never skips a suite it could affect. The Web version
  // file is the exception: the backend never reads it (it feeds the frontend
  // build and the release tag), so it selects the front side only and a
  // front lot that bumps the version does not run the backend suite.
  // The dedicated mobile workflows stay mobile-only.
  const isDedicatedMobileWorkflow = p => p === ".github/workflows/mobile-dev-distribution.yml" || p === ".github/workflows/mobile-qualification.yml" || p === ".github/workflows/mobile-ios-qualification.yml";
  const isBothSides = p => p.startsWith("deploy/") || p.startsWith("tools/ci/") || (p.startsWith(".github/workflows/") && !isDedicatedMobileWorkflow(p));
  const isFrontPath = p => p.startsWith("FRONT/");
  const isBackPath = p => p.startsWith("API/") || isSharedPackContract(p);
  let webFront = false;
  let webBack = false;
  for (const p of paths) {
    if (isBothSides(p)) { webFront = true; webBack = true; }
    else if (isFrontPath(p)) { webFront = true; }
    else if (isBackPath(p)) { webBack = true; }
    else if (!isMobile(p) && !isDoc(p)) { webFront = true; webBack = true; }
  }
  // Q2: the catalogue contract verification only depends on the API, the
  // shared pack contracts, the contract tooling and this classifier itself.
  const isContractPath = p => p.startsWith("API/") || isSharedPackContract(p) || isScopePolicy(p) || p === "MOBILE/tools/export_catalog_contract.py";
  const contract = paths.some(isContractPath);
  return {web:String(web),web_ci:String(webCI),web_front:String(webFront),web_back:String(webBack),contract:String(contract),mobile:String(mobile),mobile_ios:String(mobileIOS),scope:web?(mobile?"mixed":"web"):mobile?"mobile":"docs"};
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
  const paths = event === 'workflow_dispatch' ? [] : changedPaths(base, head);
  const productionPath = '.github/workflows/production.yml';
  let pinnedTransition = false;
  if (paths.includes(productionPath) && !/^0{40}$/.test(base)) {
    const blob = commit => execFileSync('git', ['ls-tree', commit, '--', productionPath], {encoding:'utf8'}).trim().split(/\s+/)[2];
    pinnedTransition = isPinnedMobileCiTransition(blob(base), blob(head));
  }
  const result = classify(paths, event, pinnedTransition);
  if (!output) throw new Error('Missing GITHUB_OUTPUT');
  appendFileSync(output, Object.entries(result).map(([key,value]) => key + '=' + value + '\n').join(''));
  console.log('Change scope:', result.scope);
}
