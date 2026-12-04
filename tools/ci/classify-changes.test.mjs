import test from 'node:test';
import assert from 'node:assert/strict';
import { classify, changedPaths } from './classify-changes.mjs';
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
  test(name, () => assert.deepEqual(classify(paths, event), expected));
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
