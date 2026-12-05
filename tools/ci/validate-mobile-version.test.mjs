import test from 'node:test';
import assert from 'node:assert/strict';
import { validateVersion } from './validate-mobile-version.mjs';
const base={version:'0.0.0',androidVersionCode:1,iosBuildNumber:1};
test('initial version',()=>assert.doesNotThrow(()=>validateVersion(base)));
test('independent Android build',()=>assert.doesNotThrow(()=>validateVersion({...base,androidVersionCode:2},base)));
test('independent iOS build',()=>assert.doesNotThrow(()=>validateVersion({...base,iosBuildNumber:2},base)));
test('marketing release with build',()=>assert.doesNotThrow(()=>validateVersion({...base,version:'0.0.1',androidVersionCode:2},base)));
test('reject marketing rollback',()=>assert.throws(()=>validateVersion(base,{...base,version:'0.0.1'})));
test('reject Android rollback',()=>assert.throws(()=>validateVersion(base,{...base,androidVersionCode:2})));
test('reject iOS rollback',()=>assert.throws(()=>validateVersion(base,{...base,iosBuildNumber:2})));
test('reject marketing bump without build',()=>assert.throws(()=>validateVersion({...base,version:'0.0.1'},base)));
test('reject invalid format or zero build',()=>{
  assert.throws(()=>validateVersion({...base,version:'00.1.0'}));
  assert.throws(()=>validateVersion({...base,iosBuildNumber:0}));
  assert.throws(()=>validateVersion({...base,androidVersionCode:2100000001}));
});
