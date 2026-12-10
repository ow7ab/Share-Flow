# Share Flow Safe Quality Audit Plan

## Scope
This branch is an isolated audit workspace. The `main` branch, published APKs, signing identity, website deployment, and user data must remain unchanged until reviewed changes are approved through a pull request.

## Non-negotiable safeguards
- Do not edit, replace, regenerate, or expose release signing keystores or signing secrets.
- Do not change applicationId, versionCode/versionName, release tags, update URLs, Firebase configuration, or production endpoints during the audit.
- Do not modify transfer protocols, file handling, permissions, storage behavior, or user-facing features as part of tool installation.
- Never print secrets, keystore contents, tokens, or private configuration values in workflow logs.
- Run new checks on pull requests and this audit branch only at first. Do not attach them to release or deployment triggers.
- Do not publish APKs, deploy the website, or create GitHub Releases from audit workflows.
- Preserve existing workflows for APK builds, release signing, Plesk deployment, website sync, and update notifications.

## Audit stages
1. Inventory: identify Gradle modules, Android Gradle Plugin and Kotlin versions, SDK levels, test tasks, manifests, and existing CI checks.
2. Baseline: run the existing non-release build and test tasks without changing source files.
3. Static analysis: run Android Lint and add Kotlin Detekt only after confirming plugin compatibility with the repository's Gradle/Kotlin versions.
4. Security: review dependency vulnerabilities, permissions, exported components, cleartext/network configuration, and secret-handling patterns. Use CodeQL only after validating the language/build coverage.
5. Performance: establish repeatable APK size, startup, memory, and scrolling baselines. Do not claim performance gains without measurements.
6. Functional regression: preserve send/receive flows, QR pairing, Wi-Fi/local discovery, file integrity, app transfer, update checks, and Android-version compatibility.
7. Review: document findings with severity, evidence, reproduction steps, and proposed minimal fixes. Apply fixes only on this branch and validate them before proposing a pull request.

## Acceptance criteria
- Existing debug build and tests pass, or pre-existing failures are documented.
- No changes to production signing, release metadata, Firebase data, or deployment behavior.
- Every proposed code change has a focused test or a documented manual verification step.
- No merge to `main` without explicit review and approval.

## Initial workflow policy
New audit workflows must use read-only permissions where possible, run on pull requests and manual dispatch, and must not use `contents: write`, release actions, deployment secrets, or production credentials.
