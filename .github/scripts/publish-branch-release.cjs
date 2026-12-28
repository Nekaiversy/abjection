'use strict';

const { createHash } = require('node:crypto');

const VERSION_PATTERN = /^(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)(?:-((?:0|[1-9]\d*|\d*[A-Za-z-][0-9A-Za-z-]*)(?:\.(?:0|[1-9]\d*|\d*[A-Za-z-][0-9A-Za-z-]*))*))?$/;

async function publishBranchRelease({ github, core, context, versionText, data }) {
  core.setOutput('published', 'false');
  if (context.eventName !== 'push') throw new Error('Branch releases require a push event.');
  const branch = context.ref === 'refs/heads/neku' ? 'neku' : context.ref === 'refs/heads/raiver' ? 'raiver' : null;
  if (!branch) throw new Error('Branch releases are restricted to neku and raiver.');
  const attempt = String(context.runAttempt ?? '');
  if (!Number.isSafeInteger(Number(attempt)) || Number(attempt) < 1 || String(Number(attempt)) !== attempt) {
    throw new Error('Missing or invalid GITHUB_RUN_ATTEMPT.');
  }
  if (attempt !== '1') {
    core.info('Re-run: skipping branch publication.');
    return { published: false };
  }
  if (typeof context.sha !== 'string' || context.sha.length !== 40 || !/^[a-fA-F0-9]{40}$/.test(context.sha)) {
    throw new Error('A full 40-character commit SHA is required.');
  }
  const version = typeof versionText === 'string' ? versionText.trim() : '';
  if (!VERSION_PATTERN.test(version)) {
    throw new Error('VERSION must be MAJOR.MINOR.PATCH[-prerelease], without v or +metadata.');
  }
  if (!Buffer.isBuffer(data) || data.length === 0) throw new Error('A non-empty JAR Buffer is required.');

  const sha = context.sha.toLowerCase();
  const tag = `${branch}/v${version}-${sha}`;
  const asset_name = `abjection-${version}-${branch}-${sha.slice(0, 12)}.jar`;
  const sha256 = createHash('sha256').update(data).digest('hex');
  const result = { published: false, branch, version, tag, asset_name, sha256 };
  for (const [key, value] of Object.entries(result)) core.setOutput(key, String(value));
  const repo = context.repo;
  async function tagExists() {
    try {
      await github.rest.git.getRef({ ...repo, ref: `tags/${tag}` });
      return true;
    } catch (error) {
      if (error.status === 404) return false;
      throw error;
    }
  }
  if (await tagExists()) {
    core.info(`Tag ${tag} is already reserved: skipping publication.`);
    return result;
  }
  try {
    await github.rest.repos.getReleaseByTag({ ...repo, tag });
    core.info(`Release ${tag} already exists: skipping publication.`);
    return result;
  } catch (error) {
    if (error.status !== 404) throw error;
  }
  // Ref creation is atomic; reservations are never removed, even after failure.
  try {
    await github.rest.git.createRef({ ...repo, ref: `refs/tags/${tag}`, sha });
  } catch (error) {
    if (error.status === 422 && await tagExists()) {
      core.info(`Another run reserved ${tag}: skipping publication.`);
      return result;
    }
    throw error;
  }
  const label = branch === 'neku' && context.commitMessage?.match(/^Build-Name: ([A-Za-z0-9][A-Za-z0-9 &+._-]{0,79})$/m)?.[1];
  const body = `Source branch: \`${branch}\`\n\nMinecraft 26.4.1 / Fabric. Development prerelease.\n\nCommit: ${sha}\nSHA-256: ${sha256}`;
  const { data: release } = await github.rest.repos.createRelease({
    ...repo, tag_name: tag, target_commitish: sha,
    name: `[${branch}] Abjection ${version}${label ? ' — ' + label : ''} (${sha.slice(0, 12)})`, body,
    draft: true, prerelease: true, make_latest: 'false',
  });
  if (!Number.isSafeInteger(release.id) || release.id <= 0) throw new Error('Invalid reserved release ID.');
  await github.rest.repos.uploadReleaseAsset({
    ...repo, release_id: release.id, name: asset_name, data,
    headers: { 'content-type': 'application/java-archive', 'content-length': data.length },
  });
  await github.rest.repos.updateRelease({
    ...repo, release_id: release.id, body,
    draft: false, prerelease: true, make_latest: 'false',
  });
  result.published = true;
  core.setOutput('published', 'true');
  core.info(`Published ${tag}/${asset_name} (SHA-256 ${sha256}).`);
  return result;
}

module.exports = { publishBranchRelease };
