'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { createHash } = require('node:crypto');
const { publishBranchRelease } = require('./publish-branch-release.cjs');

const SHA = 'a'.repeat(40);
const VERSION = '0.4.82';
const JAR = Buffer.from('PK\x03\x04branch-build');
const tagFor = (branch = 'raiver', sha = SHA) => `${branch}/v${VERSION}-${sha}`;

function fixture({ tags = [], releases = [], failure = null, race = false, invalidReleaseId = false } = {}) {
  const state = { tags: new Set(tags), releases: new Set(releases), calls: [], creates: [], uploads: [], updates: [] };
  function record(name, args) {
    state.calls.push(name);
    if (failure === name) throw Object.assign(new Error(`${name} failed`), { status: 503 });
    return args;
  }
  const missing = () => Object.assign(new Error('Not found'), { status: 404 });
  const github = { rest: {
    git: {
      async getRef(args) {
        record('getRef', args);
        if (!state.tags.has(args.ref.replace('tags/', ''))) throw missing();
        return { data: {} };
      },
      async createRef(args) {
        record('createRef', args);
        const tag = args.ref.replace('refs/tags/', '');
        if (race) state.tags.add(tag);
        if (state.tags.has(tag) || failure === 'invalidCreateRef') {
          throw Object.assign(new Error('Ref validation failed'), { status: 422 });
        }
        state.tags.add(tag);
        state.creates.push(args);
        return { data: {} };
      },
    },
    repos: {
      async getReleaseByTag(args) {
        record('getReleaseByTag', args);
        if (!state.releases.has(args.tag)) throw missing();
        return { data: { id: 7 } };
      },
      async createRelease(args) {
        record('createRelease', args);
        state.releases.add(args.tag_name);
        state.creates.push(args);
        return { data: { id: invalidReleaseId ? NaN : 7 } };
      },
      async uploadReleaseAsset(args) {
        state.uploads.push(record('uploadReleaseAsset', args));
        return { data: {} };
      },
      async updateRelease(args) {
        state.updates.push(record('updateRelease', args));
        return { data: {} };
      },
    },
  } };
  async function run(overrides = {}) {
    const outputs = {};
    const messages = [];
    const result = await publishBranchRelease({
      github,
      core: { setOutput: (key, value) => { outputs[key] = value; }, info: value => messages.push(value) },
      context: { repo: { owner: 'fixture', repo: 'fixture' }, sha: SHA, ref: 'refs/heads/raiver', eventName: 'push', runAttempt: 1, ...overrides.context },
      versionText: Object.hasOwn(overrides, 'versionText') ? overrides.versionText : `${VERSION}\n`,
      data: Object.hasOwn(overrides, 'data') ? overrides.data : JAR,
    });
    return { outputs, messages, result };
  }
  return { state, run };
}

test('publishes original bytes as a draft prerelease, then publishes without changing latest', async () => {
  const { state, run } = fixture();
  const { outputs, result } = await run();
  const sha256 = createHash('sha256').update(JAR).digest('hex');
  assert.deepEqual(result, { published: true, branch: 'raiver', version: VERSION, tag: tagFor(), asset_name: `abjection-${VERSION}-raiver-${SHA.slice(0, 12)}.jar`, sha256 });
  assert.equal(outputs.published, 'true');
  assert.equal(outputs.tag, tagFor());
  assert.equal(outputs.sha256, sha256);
  assert.deepEqual(state.calls, ['getRef', 'getReleaseByTag', 'createRef', 'createRelease', 'uploadReleaseAsset', 'updateRelease']);
  const draft = state.creates[1];
  assert.equal(draft.tag_name, tagFor());
  assert.equal(draft.target_commitish, SHA);
  assert.equal(draft.name, `[raiver] Abjection ${VERSION} (${SHA.slice(0, 12)})`);
  assert.equal(draft.draft, true);
  for (const release of [draft, state.updates[0]]) {
    assert.equal(release.prerelease, true);
    assert.equal(release.make_latest, 'false');
    assert.ok(release.body.startsWith('Source branch: `raiver`\n\n'));
    assert.ok(release.body.includes(`Commit: ${SHA}`));
    assert.ok(release.body.includes(`SHA-256: ${sha256}`));
  }
  assert.equal(state.updates[0].draft, false);
  assert.strictEqual(state.uploads[0].data, JAR);
  assert.equal(state.uploads[0].name, result.asset_name);
  assert.equal(state.uploads[0].headers['content-length'], JAR.length);
});

test('neku and raiver reserve separate namespaces even with identical version and SHA', async () => {
  const { state, run } = fixture({ tags: [`v${VERSION}`], releases: [`v${VERSION}`] });
  await run();
  const { outputs } = await run({ context: { ref: 'refs/heads/neku' } });
  assert.equal(outputs.tag, tagFor('neku'));
  assert.ok(state.tags.has(tagFor('raiver')));
  assert.ok(state.tags.has(tagFor('neku')));
  assert.equal(state.uploads.length, 2);
  assert.notEqual(state.uploads[0].name, state.uploads[1].name);
  const nekuRelease = state.creates.find(item => item.tag_name === tagFor('neku'));
  assert.equal(nekuRelease.name, `[neku] Abjection ${VERSION} (${SHA.slice(0, 12)})`);
  assert.ok(nekuRelease.body.startsWith('Source branch: `neku`\n\n'));
});

test('optional neku build name changes only the display title', async () => {
  const { state, run } = fixture();
  const label = 'backpacktest + blood&rag test';
  const { outputs } = await run({ context: { ref: 'refs/heads/neku', commitMessage: 'Merge\n\nBuild-Name: ' + label } });
  assert.equal(state.creates[1].name, '[neku] Abjection ' + VERSION + ' — ' + label + ' (' + SHA.slice(0, 12) + ')');
  assert.equal(outputs.tag, tagFor('neku'));
  assert.ok(state.creates[1].body.includes('Minecraft 26.4.1 / Fabric'));
  assert.ok(!outputs.asset_name.includes(label));
});

test('new commit in the same branch gets an immutable separate tag', async () => {
  const { state, run } = fixture();
  await run();
  await run({ context: { sha: 'b'.repeat(40) } });
  assert.equal(state.tags.size, 2);
  assert.ok(state.tags.has(tagFor('raiver', 'b'.repeat(40))));
  const names = state.creates.filter(item => item.tag_name).map(item => item.name);
  assert.equal(new Set(names).size, 2);
});

test('main, unknown branches, tag refs and PR refs are rejected before API calls', async () => {
  for (const ref of ['refs/heads/main', 'refs/heads/other', 'refs/tags/raiver', 'refs/pull/1/merge', 'refs/heads/raiver\n', 'raiver', undefined]) {
    const { state, run } = fixture();
    await assert.rejects(run({ context: { ref } }), /restricted to neku and raiver/);
    assert.deepEqual(state.calls, []);
  }
});

test('only push events may publish, including when a rerun is requested', async () => {
  for (const eventName of ['pull_request', 'pull_request_target', 'workflow_dispatch', undefined]) {
    const { state, run } = fixture();
    await assert.rejects(run({ context: { eventName, runAttempt: 2 } }), /push event/);
    assert.deepEqual(state.calls, []);
  }
});

test('main is rejected even for a rerun', async () => {
  await assert.rejects(fixture().run({ context: { ref: 'refs/heads/main', runAttempt: 2 } }), /restricted/);
});

test('reruns do not call GitHub or upload again', async () => {
  for (const runAttempt of [2, '3']) {
    const { state, run } = fixture();
    const { outputs, result } = await run({ context: { runAttempt } });
    assert.equal(outputs.published, 'false');
    assert.equal(result.published, false);
    assert.deepEqual(state.calls, []);
  }
});

test('invalid or missing run attempts fail closed', async () => {
  for (const runAttempt of [undefined, null, '', 0, -1, 1.5, 'NaN', '01', '1\n', Infinity, Number.MAX_SAFE_INTEGER + 1]) {
    const { state, run } = fixture();
    await assert.rejects(run({ context: { runAttempt } }), /GITHUB_RUN_ATTEMPT/);
    assert.deepEqual(state.calls, []);
  }
});

test('invalid SHA, invalid semantic versions and empty or non-Buffer JARs are rejected', async () => {
  const cases = [
    ...['short', 'g'.repeat(40), 'a'.repeat(39), `${SHA}\n`, undefined].map(sha => ({ context: { sha } })),
    ...['v1.2.3', '1.2', '01.2.3', '1.2.3+meta', '1.2.3-01', '', undefined].map(versionText => ({ versionText })),
    ...[Buffer.alloc(0), '', new Uint8Array([1]), undefined].map(data => ({ data })),
  ];
  for (const overrides of cases) {
    const { state, run } = fixture();
    await assert.rejects(run(overrides), /SHA|VERSION|JAR Buffer/);
    assert.deepEqual(state.calls, []);
  }
});

test('prerelease versions and uppercase SHA are accepted and SHA is canonicalized', async () => {
  const { run } = fixture();
  const { outputs } = await run({ versionText: '1.2.3-alpha.1\n', context: { sha: 'B'.repeat(40) } });
  assert.equal(outputs.tag, `raiver/v1.2.3-alpha.1-${'b'.repeat(40)}`);
});

test('existing tag is never overwritten or completed, including orphan reservations', async () => {
  const { state, run } = fixture({ tags: [tagFor()] });
  assert.equal((await run()).outputs.published, 'false');
  assert.deepEqual(state.calls, ['getRef']);
  assert.equal(state.uploads.length, 0);
});

test('an existing release blocks publication even if its tag is missing', async () => {
  const { state, run } = fixture({ releases: [tagFor()] });
  assert.equal((await run()).outputs.published, 'false');
  assert.deepEqual(state.calls, ['getRef', 'getReleaseByTag']);
  assert.equal(state.creates.length, 0);
});

test('a second independent push for the same SHA does not upload or publish again', async () => {
  const { state, run } = fixture();
  await run();
  assert.equal((await run()).outputs.published, 'false');
  assert.equal(state.uploads.length, 1);
  assert.equal(state.updates.length, 1);
});

test('atomic 422 reservation race skips without uploading', async () => {
  const { state, run } = fixture({ race: true });
  assert.equal((await run()).outputs.published, 'false');
  assert.ok(state.tags.has(tagFor()));
  assert.equal(state.uploads.length, 0);
  assert.ok(!state.calls.includes('createRelease'));
});

test('parallel publishers allow only one upload', async () => {
  const { state, run } = fixture();
  const results = await Promise.all([run(), run(), run(), run()]);
  assert.equal(results.filter(({ result }) => result.published).length, 1);
  assert.equal(state.uploads.length, 1);
});

test('non-collision 422 errors are not silently treated as an existing tag', async () => {
  const { state, run } = fixture({ failure: 'invalidCreateRef' });
  await assert.rejects(run(), /Ref validation failed/);
  assert.equal(state.tags.size, 0);
  assert.equal(state.uploads.length, 0);
});

test('API lookup and reservation errors fail closed', async () => {
  for (const failure of ['getRef', 'getReleaseByTag', 'createRef']) {
    const { state, run } = fixture({ failure });
    await assert.rejects(run(), new RegExp(`${failure} failed`));
    assert.equal(state.tags.size, 0);
    assert.equal(state.uploads.length, 0);
    assert.equal(state.updates.length, 0);
  }
});

test('release, upload and publication failures keep the tag reserved and are not retried', async () => {
  for (const failure of ['createRelease', 'uploadReleaseAsset', 'updateRelease']) {
    const { state, run } = fixture({ failure });
    await assert.rejects(run(), new RegExp(`${failure} failed`));
    assert.ok(state.tags.has(tagFor()));
    const callsBefore = state.calls.length;
    assert.equal((await run()).outputs.published, 'false');
    assert.deepEqual(state.calls.slice(callsBefore), ['getRef']);
  }
});

test('invalid release IDs fail before uploading and keep their reservation', async () => {
  const { state, run } = fixture({ invalidReleaseId: true });
  await assert.rejects(run(), /Invalid reserved release ID/);
  assert.ok(state.tags.has(tagFor()));
  assert.equal(state.uploads.length, 0);
});
