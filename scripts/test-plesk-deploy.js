"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");

const ROOT_DIR = path.resolve(__dirname, "..");

test("Plesk deployment requires explicit host configuration and never deletes unrelated remote files", () => {
  const workflowPath = path.join(ROOT_DIR, ".github/workflows/deploy-plesk.yml");
  const syncWorkflowPath = path.join(ROOT_DIR, ".github/workflows/sync-website.yml");
  const stageScriptPath = path.join(ROOT_DIR, "scripts/stage-public-docs.sh");
  const ftpsScriptPath = path.join(ROOT_DIR, "scripts/deploy-plesk-ftps.sh");
  const syncScriptPath = path.join(ROOT_DIR, "scripts/sync-public-docs.sh");

  const wf = fs.readFileSync(workflowPath, "utf8");
  const syncWf = fs.readFileSync(syncWorkflowPath, "utf8");
  const stageScript = fs.readFileSync(stageScriptPath, "utf8");
  const syncScript = fs.readFileSync(syncScriptPath, "utf8");
  const ftpsScript = fs.readFileSync(ftpsScriptPath, "utf8");

  assert.match(wf, /permissions:\\s*\\n\\s*contents:\\s*read/);
  assert.match(wf, /PLESK_FTP_PASSWORD:\\s*\\$\\{\\{\\s*secrets\\.PLESK_FTP_PASSWORD\\s*\\}\\}/);
  assert.match(wf, /PLESK_FTP_HOST:\\s*\\$\\{\\{\\s*vars\\.PLESK_FTP_HOST\\s*\\|\\|\\s*''\\s*\\}\\}/);
  assert.doesNotMatch(wf, /196\\.1\\.255\\.37/);
  assert.match(wf, /bash \.\\/scripts\\/deploy-plesk-ftps\\.sh --skip-if-unconfigured/);
  assert.doesNotMatch(syncWf, /196\\.1\\.255\\.37/);
  assert.match(syncWf, /bash \.\\/scripts\\/deploy-plesk-ftps\\.sh --skip-if-unconfigured/);

  assert.match(stageScript, /ALLOWED_REGEX=/);
  assert.match(stageScript, /ow7ab\\/Share-Flow/);
  assert.match(syncScript, /stage-public-docs\\.sh/);
  assert.match(ftpsScript, /stage-public-docs\\.sh/);
  assert.match(ftpsScript, /export LFTP_PASSWORD=/);
  assert.match(ftpsScript, /--env-password/);
  assert.match(ftpsScript, /\\.well-known/);
  assert.match(ftpsScript, /--skip-if-unconfigured/);
  assert.match(ftpsScript, /PLESK_FTP_HOST:-/);
  assert.match(ftpsScript, /Dry-run Plesk FTPS staging validation passed/);
  assert.doesNotMatch(ftpsScript, /mirror --reverse --delete/, "Deployment must never delete unrelated remote hosting files");
  assert.doesNotMatch(ftpsScript, /plesk\\.sudani\\.sd/);
  assert.doesNotMatch(ftpsScript, /196\\.1\\.255\\.37/);
});
