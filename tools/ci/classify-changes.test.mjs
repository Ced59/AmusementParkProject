import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { classify, changedPaths, isPinnedMobileCiTransition } from './classify-changes.mjs';
const cases = [
  [
    "docs-only",
    [
      "docs/README.md"
    ],
    "pull_request",
    {
      "web": "false",
      "web_ci": "true",
      "mobile": "false",
      "scope": "docs"
    }
  ],
  [
    "mobile-only",
    [
      "MOBILE/app.kt",
      "docs/roadmaps/mobile-implementation/07-suivi.md"
    ],
    "pull_request",
    {
      "web": "false",
      "web_ci": "false",
      "mobile": "true",
      "scope": "mobile"
    }
  ],
  [
    "api-only",
    [
      "API/Foo.cs"
    ],
    "pull_request",
    {
      "web": "true",
      "web_ci": "true",
      "mobile": "false",
      "scope": "web"
    }
  ],
  [
    "front-only",
    [
      "FRONT/AmusementPark/app.ts"
    ],
    "push",
    {
      "web": "true",
      "web_ci": "true",
      "mobile": "false",
      "scope": "web"
    }
  ],
  [
    "mixed",
    [
      "MOBILE/app.kt",
      "API/Foo.cs"
    ],
    "push",
    {
      "web": "true",
      "web_ci": "true",
      "mobile": "true",
      "scope": "mixed"
    }
  ],
  [
    "workflow",
    [
      ".github/workflows/production.yml"
    ],
    "pull_request",
    {
      "web": "true",
      "web_ci": "true",
      "mobile": "false",
      "scope": "web"
    }
  ],
  [
    "deployment",
    [
      "deploy/scripts/deploy.sh"
    ],
    "push",
    {
      "web": "true",
      "web_ci": "true",
      "mobile": "false",
      "scope": "web"
    }
  ],
  [
    "rename across boundary",
    [
      "API/old.cs",
      "MOBILE/new.cs"
    ],
    "pull_request",
    {
      "web": "true",
      "web_ci": "true",
      "mobile": "true",
      "scope": "mixed"
    }
  ],
  [
    "delete web",
    [
      "FRONT/old.ts"
    ],
    "push",
    {
      "web": "true",
      "web_ci": "true",
      "mobile": "false",
      "scope": "web"
    }
  ],
  [
    "unknown path",
    [
      "AmusementPark.sln"
    ],
    "push",
    {
      "web": "true",
      "web_ci": "true",
      "mobile": "false",
      "scope": "web"
    }
  ],
  [
    "manual rollback and maintenance",
    [],
    "workflow_dispatch",
    {
      "web": "true",
      "web_ci": "true",
      "mobile": "false",
      "scope": "manual"
    }
  ],
  [
    "empty diff",
    [],
    "push",
    {
      "web": "false",
      "web_ci": "true",
      "mobile": "false",
      "scope": "docs"
    }
  ],
  [
    "mobile and shared policy docs",
    [
      "MOBILE/app.kt",
      "docs/security/policy.md"
    ],
    "pull_request",
    {
      "web": "false",
      "web_ci": "true",
      "mobile": "true",
      "scope": "mobile"
    }
  ],
  [
    "docs executable",
    [
      "docs/scripts/tool.py"
    ],
    "push",
    {
      "web": "true",
      "web_ci": "true",
      "mobile": "false",
      "scope": "web"
    }
  ],
  [
    "web version bump",
    [
      "FRONT/AmusementPark/release-version.json"
    ],
    "push",
    {
      "web": "true",
      "web_ci": "true",
      "mobile": "false",
      "scope": "web"
    }
  ]
];
for (const [name, paths, event, expected] of cases) {
  test(name, () => assert.deepEqual(classify(paths, event), {...expected, mobile_ios: expected.mobile}));
}
test('invalid inputs fail closed', () => {
  assert.throws(() => classify(['../MOBILE/x'], 'push'));
  assert.throws(() => classify([], 'schedule'));
  assert.throws(() => changedPaths('HEAD', 'bad'));
});
test('initial push cannot skip Web', () => {
  assert.equal(classify(changedPaths('0'.repeat(40), 'a'.repeat(40)), 'push').web, 'true');
});

test('mobile-only plus accidental Web bump is rejected', () => {
  assert.throws(() => classify(['MOBILE/app.kt','FRONT/AmusementPark/release-version.json'], 'pull_request'), /must not bump/);
});
test('real mixed release may bump Web', () => {
  assert.equal(classify(['MOBILE/app.kt','API/Foo.cs','FRONT/AmusementPark/release-version.json'],'push').scope, 'mixed');
});
test('deployment freshness: later mobile/docs changes do not obsolete Web image', () => {
  assert.equal(classify(['MOBILE/app.kt','docs/README.md'],'push').web, 'false');
  assert.equal(classify(['API/Foo.cs','MOBILE/app.kt'],'push').web, 'true');
});

test('backlog JSON and agent policy remain documentation-only', () => {
  assert.equal(classify(['AGENTS.md','docs/roadmaps/world-integration/france.json'],'push').web, 'false');
});
test('real Git diff preserves deletion and cross-boundary rename', async () => {
  const {mkdtempSync, mkdirSync, writeFileSync, renameSync, unlinkSync, rmSync} = await import('node:fs');
  const {tmpdir} = await import('node:os');
  const {join} = await import('node:path');
  const {execFileSync} = await import('node:child_process');
  const dir = mkdtempSync(join(tmpdir(),'imp004-'));
  const git = (...args) => execFileSync('git',['-C',dir,'-c','gc.auto=0',...args],{encoding:'utf8',stdio:['ignore','pipe','pipe']}).trim();
  try {
    git('init','-q');
    git('config','user.name','CI fixture');
    git('config','user.email','ci@example.invalid');
    mkdirSync(join(dir,'API')); mkdirSync(join(dir,'FRONT')); mkdirSync(join(dir,'MOBILE'));
    writeFileSync(join(dir,'API','old.cs'),'fixture');
    writeFileSync(join(dir,'FRONT','old.ts'),'fixture');
    git('add','.'); git('commit','-qm','base');
    const base=git('rev-parse','HEAD');
    renameSync(join(dir,'API','old.cs'),join(dir,'MOBILE','new.cs'));
    unlinkSync(join(dir,'FRONT','old.ts'));
    git('add','-A'); git('commit','-qm','changes');
    const paths=changedPaths(base,git('rev-parse','HEAD'),dir).sort();
    assert.deepEqual(paths,['API/old.cs','FRONT/old.ts','MOBILE/new.cs']);
    assert.equal(classify(paths,'push').scope,'mixed');
  } finally { rmSync(dir,{recursive:true,force:true}); }
});

 test('dedicated Dev workflow is mobile-only; shared workflow remains Web', () => {
  assert.deepEqual(classify(['.github/workflows/mobile-dev-distribution.yml'],'push'), {web:'false',web_ci:'false',mobile:'true',mobile_ios:'true',scope:'mobile'});
  assert.equal(classify(['.github/workflows/production.yml'],'push').web,'true');
  assert.equal(classify(['.github/workflows/unrecognized.yml'],'push').web,'true');
});
test('scope policy transition runs Web CI but does not deploy', () => {
  const paths=['tools/ci/classify-changes.mjs','tools/ci/classify-changes.test.mjs','.github/workflows/mobile-dev-distribution.yml','MOBILE/release-version.json'];
  assert.deepEqual(classify(paths,'push'), {web:'false',web_ci:'true',mobile:'true',mobile_ios:'true',scope:'mobile'});
  assert.throws(()=>classify([...paths,'FRONT/AmusementPark/release-version.json'],'push'),/must not bump/);
  assert.equal(classify([...paths,'deploy/scripts/deploy.sh'],'push').web,'true');
});

test('qualification workflow is exact mobile-only, not a Web deployment or signing change', () => {
  assert.deepEqual(classify(['.github/workflows/mobile-qualification.yml'],'push'), {web:'false',web_ci:'false',mobile:'true',mobile_ios:'true',scope:'mobile'});
  assert.equal(classify(['.github/workflows/mobile-qualification-unknown.yml'],'push').web,'true');
  assert.equal(classify(['.github/workflows/mobile-qualification.yml','tools/ci/classify-changes.mjs','AGENTS.md'],'push').web,'false');
  assert.equal(classify(['.github/workflows/mobile-qualification.yml','API/Foo.cs'],'push').scope,'mixed');
});

test('Android-only skips iOS; shared, native iOS, version and unknown paths require it', () => {
  for (const path of ['MOBILE/androidApp/src/main/A.kt','MOBILE/experiments/imp-005/androidApp/build.gradle.kts','MOBILE/shared/src/androidMain/kotlin/A.kt','MOBILE/shared/src/androidUnitTest/A.kt']) {
    assert.equal(classify([path,'docs/roadmaps/mobile-implementation/07-suivi.md'],'pull_request').mobile_ios,'false');
    assert.equal(classify([path,'API/Contract.cs'],'pull_request').mobile_ios,'true');
  }
  for (const path of ['MOBILE/shared/src/commonMain/A.kt','MOBILE/shared/src/iosMain/A.kt','MOBILE/iosApp/A.swift','MOBILE/release-version.json','MOBILE/unknown','MOBILE/shared/build.gradle.kts']) {
    assert.equal(classify([path],'pull_request').mobile_ios,'true');
  }
  assert.equal(classify(['MOBILE/androidApp/src/A.kt','MOBILE/shared/src/commonMain/Removed.kt'],'pull_request').mobile_ios,'true');
});
test('only exact transition avoids Web deployment; Web changes retain normal checks', () => {
  const paths=['.github/workflows/production.yml','tools/ci/classify-changes.mjs','MOBILE/distribution/dev_candidate.py'];
  assert.equal(isPinnedMobileCiTransition('8c148c71eb63dc5638714f89526b4e6585072182','7216c9d0d65ae22437bd1370defa3cc80ce3aa4e'),true);
  assert.equal(isPinnedMobileCiTransition('8c148c71eb63dc5638714f89526b4e6585072182','0'.repeat(40)),false);
  assert.equal(isPinnedMobileCiTransition('7216c9d0d65ae22437bd1370defa3cc80ce3aa4e','8c148c71eb63dc5638714f89526b4e6585072182'),false);
  assert.equal(classify(paths,'push',true).web,'false');
  assert.equal(classify(paths,'push',true).web_ci,'true');
  assert.equal(classify(paths,'push',true).mobile_ios,'true');
  assert.equal(classify(paths,'push').web,'true');
  assert.equal(classify([...paths,'API/Foo.cs'],'push',true).web,'true');
});

test('IMP-009 exact contract gate bootstrap preserves Web checks without deployment', () => {
  const paths=['.github/workflows/production.yml','tools/ci/classify-changes.mjs','MOBILE/tools/export_catalog_contract.py'];
  assert.equal(isPinnedMobileCiTransition('7216c9d0d65ae22437bd1370defa3cc80ce3aa4e','87b91f467b63bde28dda1595e9d673f031a8060a'),true);
  assert.equal(isPinnedMobileCiTransition('7216c9d0d65ae22437bd1370defa3cc80ce3aa4e','0'.repeat(40)),false);
  assert.equal(isPinnedMobileCiTransition('87b91f467b63bde28dda1595e9d673f031a8060a','7216c9d0d65ae22437bd1370defa3cc80ce3aa4e'),false);
  assert.deepEqual(classify(paths,'push',true),{web:'false',web_ci:'true',mobile:'true',mobile_ios:'true',scope:'mobile'});
  assert.equal(classify([...paths,'API/Contract.cs'],'push',true).web,'true');
  assert.equal(classify(paths,'push').web,'true');
});

test('independent iOS workflow stays mobile-only and bootstrap is exact', () => {
  const paths=['.github/workflows/production.yml','.github/workflows/mobile-ios-qualification.yml','tools/ci/classify-changes.mjs','MOBILE/distribution/dev_candidate.py'];
  assert.equal(isPinnedMobileCiTransition('87b91f467b63bde28dda1595e9d673f031a8060a','e3dd03d25fe294fffafff2a2653b7610158e1586'),true);
  assert.equal(isPinnedMobileCiTransition('87b91f467b63bde28dda1595e9d673f031a8060a','0'.repeat(40)),false);
  assert.equal(isPinnedMobileCiTransition('e3dd03d25fe294fffafff2a2653b7610158e1586','87b91f467b63bde28dda1595e9d673f031a8060a'),false);
  assert.deepEqual(classify(paths,'push',true),{web:'false',web_ci:'true',mobile:'true',mobile_ios:'true',scope:'mobile'});
  assert.equal(classify([...paths,'API/Contract.cs'],'push',true).web,'true');
  assert.equal(classify(['.github/workflows/mobile-ios-qualification.yml'],'pull_request').scope,'mobile');
  assert.equal(classify(['.github/workflows/mobile-ios-qualification-other.yml'],'push').web,'true');
});

 test('shared offline pack contracts require both Web and mobile qualification', () => {
  const paths = ['MOBILE/tools/PackContracts/PackManifestValidator.cs', 'MOBILE/contracts/packs/manifest-v1.schema.json', 'MOBILE/contracts/packs/items-records-v1.schema.json'];
  for (const path of paths) {
    for (const event of ['pull_request', 'push']) {
      assert.deepEqual(classify([path], event), {web:'true',web_ci:'true',mobile:'true',mobile_ios:'true',scope:'mixed'});
      assert.equal(classify([path,'FRONT/AmusementPark/release-version.json'],event).scope,'mixed');
    }
  }
  assert.equal(classify(['MOBILE/tools/export_catalog_contract.py'],'push').web,'false');
  assert.equal(classify(['MOBILE/shared/src/commonMain/Pack.kt'],'push').web,'false');
});

test('production deploy gate ignores only non-applicable ancestral skips, never a failed or cancelled required check', () => {
  const workflow = readFileSync(new URL('../../.github/workflows/production.yml', import.meta.url), 'utf8');
  const job = workflow.split('\n  deploy-production:\n')[1];
  assert.ok(job, 'production job must exist');
  const match = job.match(/\n    if: >-\n      \$\{\{\n([\s\S]*?)\n      \}\}\n    environment: production\n/);
  assert.ok(match, 'production environment and explicit job condition must remain');
  const condition = match[1].trim().replace(/\s+/g, ' ');
  assert.equal(condition, [
    "!cancelled() && !failure() &&",
    "needs.classify.result == 'success' &&",
    "needs.required-ci.result == 'success' &&",
    "needs.docker-images.result == 'success' &&",
    "needs.dependency-security.result == 'success' &&",
    "needs.deployment-configuration-tests.result == 'success' &&",
    "needs.classify.outputs.web == 'true' &&",
    "github.event_name != 'pull_request' &&",
    "(github.ref_name == 'main' || github.ref_name == 'master') &&",
    "( (github.event_name == 'push' && vars.PRODUCTION_DEPLOY_ENABLED == 'true') ||",
    "(github.event_name == 'workflow_dispatch' && inputs.deploy == true) )"
  ].join(' '));
  const dependencies = job.match(/\n    needs:\n((?:      - [^\n]+\n)+)/);
  assert.ok(dependencies);
  assert.deepEqual(dependencies[1].trim().split('\n').map(line => line.trim().slice(2)).sort(),
    ['classify', 'required-ci', 'docker-images', 'dependency-security', 'deployment-configuration-tests'].sort());
  assert.ok(workflow.includes("PRODUCTION_DEPLOY_CONFIGURED: ${{ vars.PRODUCTION_DEPLOY_ENABLED == 'true' }}"));
  assert.equal(classify(['API/Foo.cs'], 'push').web, 'true');
  assert.equal(classify(['API/Foo.cs'], 'push').mobile, 'false');
  assert.equal(classify(['MOBILE/app.kt'], 'push').web, 'false');
});
