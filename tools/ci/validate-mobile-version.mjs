import { execFileSync } from 'node:child_process';
import { readFileSync } from 'node:fs';
import { pathToFileURL } from 'node:url';

const path = 'MOBILE/release-version.json';

export function validateVersion(current, previous = null) {
  function marketing(value) {
    if (typeof value !== 'string' || !/^(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)$/.test(value)) throw new Error('Invalid mobile marketing version');
    const parts = value.split('.').map(Number);
    if (!parts.every(Number.isSafeInteger)) throw new Error('Invalid mobile version component');
    return parts;
  }
  function check(v) {
    if (!v || typeof v !== 'object') throw new Error('Missing mobile version manifest');
    const parts = marketing(v.version);
    if (!Number.isSafeInteger(v.androidVersionCode) || v.androidVersionCode < 1 || v.androidVersionCode > 2100000000) throw new Error('Invalid Android versionCode');
    if (!Number.isSafeInteger(v.iosBuildNumber) || v.iosBuildNumber < 1) throw new Error('Invalid iOS build number');
    return parts;
  }
  const now = check(current);
  if (!previous) return;
  const before = check(previous);
  const changedAt = now.findIndex((part,i) => part !== before[i]);
  if (changedAt !== -1 && now[changedAt] < before[changedAt]) throw new Error('Mobile marketing version regressed');
  if (current.androidVersionCode < previous.androidVersionCode || current.iosBuildNumber < previous.iosBuildNumber) throw new Error('Mobile build number regressed');
  if (changedAt !== -1 && current.androidVersionCode === previous.androidVersionCode && current.iosBuildNumber === previous.iosBuildNumber) throw new Error('Marketing release requires a new platform build number');
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  const { CHANGE_BASE: base, GITHUB_EVENT_NAME: event } = process.env;
  let previous = null;
  if (event !== 'workflow_dispatch') {
    if (!/^[0-9a-f]{40}$/.test(base)) throw new Error('Invalid base SHA');
    if (!/^0{40}$/.test(base)) {
      const listing = execFileSync('git',['ls-tree',base,'--',path],{encoding:'utf8',maxBuffer:65536});
      if (listing.trim()) previous = JSON.parse(execFileSync('git',['show',base+':'+path],{encoding:'utf8',maxBuffer:65536}));
    }
  }
  const current = JSON.parse(readFileSync(path,'utf8'));
  validateVersion(current,previous);
  console.log('Mobile version manifest valid (no signing or distribution).');
}
