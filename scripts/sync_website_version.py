#!/usr/bin/env python3
"""
Share Flow Official Website Version Synchronizer.

Synchronizes docs/version.json and docs/latest-release.json with the latest
published stable GitHub Release on ow7ab/Share-Flow while preserving:
1. Strict exclusion of drafts, prereleases, and releases missing a valid .apk asset.
2. Full compatibility with Android CloudUpdateManager (version.json schema <= 64 KB).
3. Previous stable release tracking (previousVersion + previousReleases history).
4. Idempotent no-op detection to prevent duplicate syncs and unnecessary rebuilds.
"""

from __future__ import annotations

import argparse
import json
import os
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from datetime import datetime
from pathlib import Path
from typing import Any

DEFAULT_REPO = "ow7ab/Share-Flow"
DEFAULT_PORTAL_URL = "https://ow7ab.github.io/Share-Flow/"
ASSET_APK_NAME = "Share-Flow.apk"
SHA256_RE = re.compile(r"^[0-9a-f]{64}$")
SHA256_INLINE_RE = re.compile(r"(?:sha-?256[^0-9a-fA-F]*)?([0-9a-fA-F]{64})\b", re.IGNORECASE)
BUILD_NUM_RE = re.compile(r"\b(?:Build|versionCode)\s*[:=#-]?\s*(\d{1,9})\b", re.IGNORECASE)


def normalize_tag_key(tag: str) -> str:
    return re.sub(r"^[vV]\s*", "", str(tag or "").strip()).lower()


def is_safe_public_https_apk_url(url: str) -> bool:
    if not isinstance(url, str):
        return False
    cleaned = url.strip()
    if not cleaned or len(cleaned) > 512:
        return False
    try:
        parsed = urllib.parse.urlparse(cleaned)
    except Exception:
        return False
    if parsed.scheme != "https" or not parsed.hostname or "." not in parsed.hostname:
        return False
    if parsed.username or parsed.password:
        return False
    host = parsed.hostname.lower()
    if host in {"localhost"} or host.endswith((".local", ".internal", ".localhost")):
        return False
    lower_path = parsed.path.lower()
    if not lower_path.endswith(".apk"):
        return False
    if any(bad in lower_path for bad in (".zip", ".tar.gz", "/archive/", "/zipball/", "/tarball/")):
        return False
    return True


def is_safe_github_asset_url(url: str) -> bool:
    if not isinstance(url, str):
        return False
    try:
        parsed = urllib.parse.urlparse(url.strip())
    except Exception:
        return False
    if parsed.scheme != "https" or not parsed.hostname:
        return False
    host = parsed.hostname.lower()
    return host == "github.com" or host.endswith(".github.com") or host.endswith(".githubusercontent.com")


def format_display_version(tag_name: str, version_name: str = "", version_code: int | None = None) -> str:
    clean_tag = str(tag_name or "").strip()
    clean_ver = re.sub(r"^[vV]\s*", "", str(version_name or "").strip())
    if clean_tag:
        if re.match(r"^[vV]\d+\.\d+\.\d+", clean_tag):
            return f"v{clean_tag[1:]}"
        if re.match(r"^\d+\.\d+\.\d+$", clean_tag):
            return f"v{clean_tag}"
        if re.match(r"^[vV]?[1-9]\d*$", clean_tag):
            return f"Version {clean_tag.lstrip('vV')}"
        return clean_tag
    if clean_ver and re.match(r"^[1-9]\d*$", clean_ver):
        return f"Version {clean_ver}"
    if clean_ver:
        return f"v{clean_ver}"
    return f"Build {version_code}" if version_code else ""


def extract_version_name(tag_name: str, fallback: str = "") -> str:
    clean_tag = str(tag_name or "").strip()
    if clean_tag:
        stripped = re.sub(r"^[vV]\s*", "", clean_tag)
        if re.match(r"^(?:[1-9]\d*|\d+\.\d+\.\d+)$", stripped):
            return stripped
        return clean_tag
    return re.sub(r"^[vV]\s*", "", str(fallback or "").strip())


def extract_version_code(release: dict[str, Any], manifest: dict[str, Any] | None = None) -> int | None:
    if isinstance(manifest, dict):
        try:
            code = int(manifest.get("versionCode") or 0)
            if code > 0:
                return code
        except (TypeError, ValueError):
            pass

    combined = f"{release.get('name') or ''}\n{release.get('body') or ''}"
    match = BUILD_NUM_RE.search(combined)
    if match:
        val = int(match.group(1))
        if val > 0:
            return val

    tag_clean = re.sub(r"^[vV]\s*", "", str(release.get("tag_name") or "").strip())
    if re.match(r"^[1-9]\d{0,8}$", tag_clean):
        return int(tag_clean)

    semver_match = re.match(r"^(\d+)\.(\d+)\.(\d+)$", tag_clean)
    if semver_match:
        major, minor, patch = (int(semver_match.group(i)) for i in (1, 2, 3))
        if major == 0 and minor == 0 and patch > 0:
            return patch
        derived = major * 10000 + minor * 100 + patch
        if derived > 0:
            return derived
    return None


def select_apk_asset(assets: Any, preferred_name: str = ASSET_APK_NAME) -> dict[str, Any] | None:
    if not isinstance(assets, list):
        return None
    for asset in assets:
        if (
            isinstance(asset, dict)
            and asset.get("name") == preferred_name
            and is_safe_public_https_apk_url(str(asset.get("browser_download_url") or ""))
        ):
            return asset
    for asset in assets:
        if (
            isinstance(asset, dict)
            and isinstance(asset.get("name"), str)
            and asset["name"].lower().endswith(".apk")
            and is_safe_public_https_apk_url(str(asset.get("browser_download_url") or ""))
        ):
            return asset
    return None


def extract_sha256_from_release(release: dict[str, Any], apk_asset: dict[str, Any]) -> str:
    digest_raw = str(apk_asset.get("digest") or "").strip()
    m = re.match(r"^(?:sha256:)?([0-9a-fA-F]{64})$", digest_raw)
    if m:
        return m.group(1).lower()

    body = str(release.get("body") or "")
    body_match = SHA256_INLINE_RE.search(body)
    if body_match:
        return body_match.group(1).lower()
    return ""


def parse_clean_notes(raw_body: Any) -> list[str]:
    if isinstance(raw_body, list):
        lines = [str(item).strip() for item in raw_body if str(item).strip()]
        return lines[:12]
    if not isinstance(raw_body, str):
        return []

    lines: list[str] = []
    in_changelog = False
    for raw_line in raw_body.replace("\r\n", "\n").splitlines():
        stripped = raw_line.strip()
        if not stripped or re.match(r"^-{3,}$", stripped):
            continue
        lower = stripped.lower()
        if stripped.startswith("#"):
            if "changelog" in lower or "سجل التغييرات" in stripped or "what's new" in lower:
                in_changelog = True
            else:
                in_changelog = False
            continue
        if in_changelog or stripped.startswith(("-", "*", "•")):
            if stripped.startswith(">"):
                continue
            cleaned = re.sub(r"^\s*[-*•]\s+", "", stripped)
            cleaned = re.sub(r"\*\*(.*?)\*\*", r"\1", cleaned)
            cleaned = re.sub(r"`([^`]+)`", r"\1", cleaned)
            cleaned = re.sub(r"\[([^\]]+)\]\((https?://[^)]+)\)", r"\1", cleaned).strip()
            if cleaned and not cleaned.lower().startswith("english notes:") and not any(
                skip in cleaned.lower()
                for skip in (
                    "direct android apk",
                    "latest direct apk:",
                    "this release apk:",
                    "file size:",
                    "published (utc):",
                    "apk sha-256:",
                    "signing certificate sha-256:",
                    "official version (versioncode):",
                )
            ):
                lines.append(cleaned)
    if not lines:
        for raw_line in raw_body.replace("\r\n", "\n").splitlines():
            cleaned = re.sub(r"^\s*#{1,6}\s*", "", raw_line.strip())
            cleaned = re.sub(r"^\s*[-*•]\s+", "", cleaned)
            cleaned = re.sub(r"\*\*(.*?)\*\*", r"\1", cleaned)
            cleaned = re.sub(r"`([^`]+)`", r"\1", cleaned).strip()
            if cleaned and not cleaned.startswith(">"):
                lines.append(cleaned)
    return lines[:10]


def _parse_iso_timestamp(ts: str) -> float:
    if not ts:
        return 0.0
    try:
        normalized = ts.strip().replace("Z", "+00:00")
        return datetime.fromisoformat(normalized).timestamp()
    except Exception:
        return 0.0


def filter_and_sort_stable_releases(releases: Any) -> list[dict[str, Any]]:
    if not isinstance(releases, list):
        return []

    stable_entries: list[tuple[float, tuple[int, ...], int, dict[str, Any]]] = []
    for idx, release in enumerate(releases):
        if not isinstance(release, dict):
            continue
        if release.get("draft") is True or release.get("prerelease") is True:
            continue
        tag_name = str(release.get("tag_name") or "").strip()
        if not tag_name:
            continue
        apk_asset = select_apk_asset(release.get("assets"))
        if not apk_asset:
            continue

        published_at = str(release.get("published_at") or release.get("created_at") or "").strip()
        ts = _parse_iso_timestamp(published_at)
        tag_nums = tuple(int(n) for n in re.findall(r"\d+", tag_name)) or (0,)
        stable_entries.append((ts, tag_nums, -idx, release))

    stable_entries.sort(key=lambda item: (item[0], item[1], item[2]), reverse=True)
    return [entry[3] for entry in stable_entries]


def _http_get_bytes(url: str, headers: dict[str, str] | None = None, timeout: int = 15) -> bytes:
    req = urllib.request.Request(url, headers=headers or {})
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        return resp.read()


def fetch_github_releases(repo: str, token: str = "") -> list[dict[str, Any]]:
    api_url = f"https://api.github.com/repos/{repo}/releases?per_page=30"
    headers = {
        "Accept": "application/vnd.github+json",
        "User-Agent": "ShareFlow-Website-Sync/1.0",
        "X-GitHub-Api-Version": "2022-11-28",
    }
    if token.strip():
        headers["Authorization"] = f"Bearer {token.strip()}"

    last_exc: Exception | None = None
    for attempt in range(3):
        try:
            raw = _http_get_bytes(api_url, headers=headers, timeout=15)
            parsed = json.loads(raw.decode("utf-8"))
            if not isinstance(parsed, list):
                raise ValueError("GitHub Releases API response is not a JSON list.")
            return parsed
        except urllib.error.HTTPError as exc:
            last_exc = exc
            if exc.code in (403, 404, 429):
                raise RuntimeError(f"GitHub Releases API returned HTTP {exc.code}: {exc.reason}") from exc
            time.sleep(min(2 * (attempt + 1), 4))
        except Exception as exc:
            last_exc = exc
            time.sleep(min(2 * (attempt + 1), 4))

    raise RuntimeError(f"Failed to query GitHub Releases API for '{repo}': {last_exc}")


def _hydrate_asset_manifest(release: dict[str, Any]) -> dict[str, Any] | None:
    assets = release.get("assets") or []
    version_asset = next(
        (
            a
            for a in assets
            if isinstance(a, dict)
            and str(a.get("name") or "").lower() == "version.json"
            and is_safe_github_asset_url(str(a.get("browser_download_url") or ""))
        ),
        None,
    )
    if not version_asset:
        return None
    try:
        raw = _http_get_bytes(
            str(version_asset["browser_download_url"]),
            headers={"User-Agent": "ShareFlow-Website-Sync/1.0"},
            timeout=12,
        )
        data = json.loads(raw.decode("utf-8"))
        return data if isinstance(data, dict) else None
    except Exception:
        return None


def _build_previous_summary(release: dict[str, Any]) -> dict[str, Any]:
    apk_asset = select_apk_asset(release.get("assets"))
    assert apk_asset is not None
    tag_name = str(release.get("tag_name") or "").strip()
    version_name = extract_version_name(tag_name)
    version_code = extract_version_code(release)
    published_at = str(release.get("published_at") or release.get("created_at") or "").strip()
    sha = extract_sha256_from_release(release, apk_asset)
    notes = parse_clean_notes(release.get("body"))
    summary: dict[str, Any] = {
        "releaseTag": tag_name,
        "versionName": version_name or tag_name,
        "downloadUrl": str(apk_asset["browser_download_url"]).strip(),
        "fileSizeBytes": int(apk_asset.get("size") or 0),
        "publishedAt": published_at,
    }
    if version_code:
        summary["versionCode"] = version_code
    if sha:
        summary["sha256"] = sha
    if notes:
        summary["releaseNotes"] = notes[:6]
    return summary


def build_synced_manifest(
    repo: str,
    stable_releases: list[dict[str, Any]],
    portal_url: str = DEFAULT_PORTAL_URL,
    override_manifest: dict[str, Any] | None = None,
    fetch_asset_manifests: bool = True,
) -> dict[str, Any]:
    if not stable_releases:
        raise ValueError("No published stable GitHub Release with an APK asset was found.")

    latest_rel = stable_releases[0]
    latest_tag = str(latest_rel["tag_name"]).strip()
    latest_apk = select_apk_asset(latest_rel.get("assets"))
    if not latest_apk:
        raise ValueError(f"Latest stable release '{latest_tag}' is missing a valid .apk asset.")

    matched_override: dict[str, Any] | None = None
    if isinstance(override_manifest, dict):
        override_tag = str(override_manifest.get("releaseTag") or "").strip()
        override_ver = str(override_manifest.get("versionName") or "").strip()
        if (
            (override_tag and normalize_tag_key(override_tag) == normalize_tag_key(latest_tag))
            or (override_ver and normalize_tag_key(override_ver) == normalize_tag_key(latest_tag))
        ):
            matched_override = override_manifest

    if matched_override is None and fetch_asset_manifests:
        matched_override = _hydrate_asset_manifest(latest_rel)

    latest_ver_name = (
        str(matched_override.get("versionName")).strip()
        if matched_override and str(matched_override.get("versionName") or "").strip()
        else extract_version_name(latest_tag)
    )
    version_code = extract_version_code(latest_rel, matched_override)
    if not version_code or version_code <= 0:
        raise ValueError(f"Could not determine positive integer versionCode for release '{latest_tag}'.")

    sha256 = (
        str(matched_override.get("sha256") or "").strip().lower()
        if matched_override
        else ""
    )
    if not SHA256_RE.match(sha256):
        sha256 = extract_sha256_from_release(latest_rel, latest_apk)

    file_size_bytes = int(
        (matched_override.get("fileSizeBytes") if matched_override else 0)
        or latest_apk.get("size")
        or 0
    )
    if file_size_bytes <= 0:
        raise ValueError(f"Invalid APK fileSizeBytes for release '{latest_tag}'.")

    direct_download_url = str(latest_apk["browser_download_url"]).strip()
    canonical_latest_url = f"https://github.com/{repo}/releases/latest/download/{ASSET_APK_NAME}"
    published_at = str(
        latest_rel.get("published_at")
        or (matched_override.get("publishedAt") if matched_override else "")
        or latest_rel.get("created_at")
        or ""
    ).strip()

    notes_list: list[str] = []
    notes_ar = ""
    notes_en = ""
    if matched_override:
        raw_notes = matched_override.get("releaseNotes")
        notes_list = parse_clean_notes(raw_notes)
        notes_ar = str(matched_override.get("releaseNotesAr") or "").strip()
        notes_en = str(matched_override.get("releaseNotesEn") or "").strip()

    if not notes_list:
        notes_list = parse_clean_notes(latest_rel.get("body"))
    if not notes_ar:
        notes_ar = "\n".join(notes_list) if notes_list else f"إصدار رسمي موقّع من Share Flow ({latest_tag})."
    if not notes_en:
        notes_en = "\n".join(notes_list) if notes_list else f"Verified signed Share Flow release ({latest_tag})."
    if not notes_list:
        notes_list = [notes_ar]

    previous_summaries = [_build_previous_summary(rel) for rel in stable_releases[1:11]]
    prev_first = previous_summaries[0] if previous_summaries else None

    manifest: dict[str, Any] = {
        "versionCode": int(version_code),
        "versionName": latest_ver_name,
        "downloadUrl": direct_download_url,
        "apkUrl": canonical_latest_url,
        "apkDownloadUrl": direct_download_url,
        "latestApkDownloadUrl": canonical_latest_url,
        "fileSizeBytes": int(file_size_bytes),
        "minSupportedAndroidSdk": int((matched_override or {}).get("minSupportedAndroidSdk") or 24),
        "isMandatory": bool(
            (matched_override or {}).get("isMandatory", (matched_override or {}).get("mandatory", False))
        ),
        "mandatory": bool(
            (matched_override or {}).get("isMandatory", (matched_override or {}).get("mandatory", False))
        ),
        "releaseNotes": notes_list,
        "releaseNotesAr": notes_ar,
        "releaseNotesEn": notes_en,
        "portalUrl": portal_url.strip(),
        "publishedAt": published_at,
        "releaseTag": latest_tag,
    }
    if SHA256_RE.match(sha256):
        manifest["sha256"] = sha256

    cert_sha = str((matched_override or {}).get("signingCertSha256") or "").strip().lower()
    if SHA256_RE.match(cert_sha):
        manifest["signingCertSha256"] = cert_sha

    if prev_first:
        manifest["previousVersion"] = format_display_version(
            str(prev_first.get("releaseTag") or ""),
            str(prev_first.get("versionName") or ""),
            prev_first.get("versionCode"),
        )
        manifest["previousReleaseTag"] = prev_first["releaseTag"]
        if prev_first.get("versionCode"):
            manifest["previousVersionCode"] = prev_first["versionCode"]
        if prev_first.get("publishedAt"):
            manifest["previousPublishedAt"] = prev_first["publishedAt"]
        manifest["previousDownloadUrl"] = prev_first["downloadUrl"]
        manifest["previousRelease"] = prev_first
        manifest["previousReleases"] = previous_summaries

    return manifest


def _semantic_manifest_key(manifest: dict[str, Any]) -> dict[str, Any]:
    return {
        "versionCode": manifest.get("versionCode"),
        "versionName": manifest.get("versionName"),
        "releaseTag": manifest.get("releaseTag"),
        "downloadUrl": manifest.get("downloadUrl"),
        "apkUrl": manifest.get("apkUrl"),
        "apkDownloadUrl": manifest.get("apkDownloadUrl"),
        "latestApkDownloadUrl": manifest.get("latestApkDownloadUrl"),
        "sha256": manifest.get("sha256"),
        "signingCertSha256": manifest.get("signingCertSha256"),
        "fileSizeBytes": manifest.get("fileSizeBytes"),
        "isMandatory": manifest.get("isMandatory"),
        "releaseNotes": manifest.get("releaseNotes"),
        "releaseNotesAr": manifest.get("releaseNotesAr"),
        "releaseNotesEn": manifest.get("releaseNotesEn"),
        "publishedAt": manifest.get("publishedAt"),
        "previousVersion": manifest.get("previousVersion"),
        "previousReleaseTag": manifest.get("previousReleaseTag"),
        "previousReleases": manifest.get("previousReleases"),
    }


def is_manifest_unchanged(docs_dir: Path, candidate: dict[str, Any]) -> bool:
    version_path = docs_dir / "version.json"
    latest_path = docs_dir / "latest-release.json"
    if not version_path.is_file() or not latest_path.is_file():
        return False
    try:
        existing_version = json.loads(version_path.read_text(encoding="utf-8"))
        existing_latest = json.loads(latest_path.read_text(encoding="utf-8"))
    except Exception:
        return False
    if not isinstance(existing_version, dict) or not isinstance(existing_latest, dict):
        return False
    candidate_key = _semantic_manifest_key(candidate)
    return (
        _semantic_manifest_key(existing_version) == candidate_key
        and _semantic_manifest_key(existing_latest) == candidate_key
    )


def synchronize_website(
    repo: str,
    docs_dir: Path,
    portal_url: str = DEFAULT_PORTAL_URL,
    releases_json_path: Path | None = None,
    manifest_file_path: Path | None = None,
    expected_tag: str = "",
    output_manifest_path: Path | None = None,
    check_only: bool = False,
    retry_wait_seconds: float = 3.0,
    token: str = "",
) -> dict[str, Any]:
    override_manifest: dict[str, Any] | None = None
    if manifest_file_path and manifest_file_path.is_file():
        loaded = json.loads(manifest_file_path.read_text(encoding="utf-8"))
        if isinstance(loaded, dict):
            override_manifest = loaded

    stable_releases: list[dict[str, Any]] = []
    if releases_json_path:
        raw_releases = json.loads(releases_json_path.read_text(encoding="utf-8"))
        stable_releases = filter_and_sort_stable_releases(raw_releases)
        if expected_tag and not any(
            normalize_tag_key(str(r.get("tag_name") or "")) == normalize_tag_key(expected_tag)
            for r in stable_releases
        ):
            raise ValueError(
                f"Expected release '{expected_tag}' is not published as a stable release with an APK asset."
            )
    else:
        max_attempts = 3 if expected_tag else 1
        for attempt in range(max_attempts):
            raw_releases = fetch_github_releases(repo, token=token)
            stable_releases = filter_and_sort_stable_releases(raw_releases)
            if not expected_tag or any(
                normalize_tag_key(str(r.get("tag_name") or "")) == normalize_tag_key(expected_tag)
                for r in stable_releases
            ):
                break
            if attempt < max_attempts - 1 and retry_wait_seconds > 0:
                time.sleep(retry_wait_seconds)
        if expected_tag and not any(
            normalize_tag_key(str(r.get("tag_name") or "")) == normalize_tag_key(expected_tag)
            for r in stable_releases
        ):
            raise ValueError(
                f"Expected release '{expected_tag}' is not published as a stable release with an APK asset in '{repo}'."
            )

    if not stable_releases:
        raise ValueError(f"No published stable APK releases found in '{repo}'.")

    manifest = build_synced_manifest(
        repo=repo,
        stable_releases=stable_releases,
        portal_url=portal_url,
        override_manifest=override_manifest,
        fetch_asset_manifests=releases_json_path is None,
    )

    encoded = json.dumps(manifest, ensure_ascii=False, indent=2) + "\n"
    if len(encoded.encode("utf-8")) > 64 * 1024:
        raise ValueError("Generated version.json exceeds Android 64 KB manifest limit.")

    unchanged = is_manifest_unchanged(docs_dir, manifest)
    changed = not unchanged

    if output_manifest_path:
        output_manifest_path.parent.mkdir(parents=True, exist_ok=True)
        output_manifest_path.write_text(encoded, encoding="utf-8")

    if changed and not check_only:
        docs_dir.mkdir(parents=True, exist_ok=True)
        (docs_dir / "version.json").write_text(encoded, encoding="utf-8")
        (docs_dir / "latest-release.json").write_text(encoded, encoding="utf-8")

    return {
        "changed": changed,
        "latest_tag": manifest["releaseTag"],
        "latest_version": format_display_version(
            manifest["releaseTag"], manifest["versionName"], manifest["versionCode"]
        ),
        "previous_version": str(manifest.get("previousVersion") or ""),
        "manifest": manifest,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description="Synchronize Share Flow website manifests with latest stable release")
    parser.add_argument("--repo", default=DEFAULT_REPO)
    parser.add_argument("--docs-dir", default="./docs")
    parser.add_argument("--portal-url", default=DEFAULT_PORTAL_URL)
    parser.add_argument("--releases-json", default="")
    parser.add_argument("--manifest-file", default="")
    parser.add_argument("--expected-tag", default="")
    parser.add_argument("--output-manifest", default="")
    parser.add_argument("--github-output", default="")
    parser.add_argument("--check-only", action="store_true")
    parser.add_argument("--retry-wait-seconds", type=float, default=3.0)
    args = parser.parse_args()

    token = os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN") or ""

    try:
        result = synchronize_website(
            repo=args.repo.strip(),
            docs_dir=Path(args.docs_dir),
            portal_url=args.portal_url.strip(),
            releases_json_path=Path(args.releases_json) if args.releases_json else None,
            manifest_file_path=Path(args.manifest_file) if args.manifest_file else None,
            expected_tag=args.expected_tag.strip(),
            output_manifest_path=Path(args.output_manifest) if args.output_manifest else None,
            check_only=args.check_only,
            retry_wait_seconds=args.retry_wait_seconds,
            token=token,
        )
    except Exception as exc:
        print(f"::error::{exc}", file=sys.stderr)
        return 1

    if args.github_output:
        with open(args.github_output, "a", encoding="utf-8") as fh:
            fh.write(f"changed={'true' if result['changed'] else 'false'}\n")
            fh.write(f"latest_tag={result['latest_tag']}\n")
            fh.write(f"latest_version={result['latest_version']}\n")
            fh.write(f"previous_version={result['previous_version']}\n")
            if args.output_manifest:
                fh.write(f"synced_manifest_path={args.output_manifest}\n")

    status_label = "updated" if result["changed"] else "already up to date (skipped redundant write)"
    prev_desc = result["previous_version"] or "none"
    print(
        f"Website version sync {status_label}: latest={result['latest_version']} "
        f"(tag={result['latest_tag']}), previous={prev_desc}."
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
