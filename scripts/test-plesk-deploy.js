"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");

const ROOT_DIR = path.resolve(__dirname, "..");

test("Plesk deployment requires explicit host configuration and never deletes unrelated remote files", () => {
  const wf = fs.readFileSync(path.join(ROOT_DIR, ".github/workflows/deploy-plesk.yml"), "utf8");
  const syncWf = fs.readFileSync(path.join(ROOT_DIR, ".github/workflows/sync-website.yml"), "utf8");
  const stageScript = fs.readFileSync(path.join(ROOT_DIR, "scripts/stage-public-docs.sh"), "utf8");
  const syncScript = fs.readFileSync(path.join(ROOT_DIR, "scripts/sync-public-docs.sh"), "utf8");
  const ftpsScript = fs.readFileSync(path.join(ROOT_DIR, "scripts/deploy-plesk-ftps.sh"), "utf8");

  assert.ok(wf.includes("PLESK_FTP_PASSWORD: ${{ secrets.PLESK_FTP_PASSWORD }}"));
  assert.ok(wf.includes("PLESK_FTP_HOST: ${{ vars.PLESK_FTP_HOST || '' }}"));
  assert.ok(!wf.includes("196.1.255.37"));
  assert.ok(wf.includes("deploy-plesk-ftps.sh --skip-if-unconfigured"));
  assert.ok(!syncWf.includes("196.1.255.37"));
  assert.ok(syncWf.includes("deploy-plesk-ftps.sh --skip-if-unconfigured"));

  assert.ok(stageScript.includes("ALLOWED_REGEX="));
  assert.ok(stageScript.includes("ow7ab/Share-Flow"));
  assert.ok(syncScript.includes("stage-public-docs.sh"));
  assert.ok(ftpsScript.includes("stage-public-docs.sh"));
  assert.ok(ftpsScript.includes("export LFTP_PASSWORD="));
  assert.ok(ftpsScript.includes("--env-password"));
  assert.ok(ftpsScript.includes(".well-known"));
  assert.ok(ftpsScript.includes("--skip-if-unconfigured"));
  assert.ok(ftpsScript.includes("PLESK_FTP_HOST:-"));
  assert.ok(ftpsScript.includes("Dry-run Plesk FTPS staging validation passed"));
  assert.ok(!ftpsScript.includes("mirror --reverse --delete"));
  assert.ok(!ftpsScript.includes('getaddrinfo("plesk.sudani.sd"'));
  assert.ok(!ftpsScript.includes("196.1.255.37"));
});
