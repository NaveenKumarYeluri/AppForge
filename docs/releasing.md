# Releasing Patch Bundles

## Versioning

- Manager APK and patch bundle are versioned separately.
- Current Manager version: `1.9.20` (unchanged unless Manager code changes).
- Current release tag: `v1.9.20`.
- Latest published patch bundle: `1.9.20-patches5`.
- Next patch bundle should be `1.9.20-patches6` (or next sequential patch number).
- Patch-only updates ship as signed DEX bundles attached to the existing release.

## Steps

1. Ensure working tree is clean and tests pass:

   ```powershell
   cd appforge-patches
   gradle test jar --console=plain
   cd ..
   ```

2. Rebuild helper DEX if Java helpers changed:

   ```powershell
   powershell -ExecutionPolicy Bypass -File scripts/build-helper-dex.ps1
   ```

3. Commit logical changes and push `main`.

4. Trigger the signed bundle workflow:

   ```powershell
   gh workflow run patch-bundle.yml -f bundleVersion=1.9.20-patchesN -f releaseTag=v1.9.20
   gh run watch <run-id> --exit-status
   ```

5. Verify the release asset actually contains the new version:

   ```powershell
   $d = "$env:TEMP\bundle-check"
   gh release download v1.9.20 -p appforge-patch-bundle.jar -D $d --clobber
   # inspect patch-bundle.json inside the jar and confirm bundleVersion
   ```

   Also confirm expected patch names in `patch-bundle.json` (e.g. no removed
   Download Button patch).

6. Clean up temporary verification files.

## CI / signing

- `.github/workflows/patch-bundle.yml` builds engine JARs, decodes
  `APPFORGE_KEYSTORE_BASE64`, builds/signs the bundle, and uploads
  `appforge-patch-bundle.jar` + `.sig` with `--clobber`.
- Signing secrets live only in GitHub Actions secrets. Local `signing/` and
  `temp-store/` are gitignored and must never be committed.
- Manager APK is released via `release.yml`; do not rebuild Manager for a
  patch-only DEX update.

## User update flow

Users open AppForge Manager → Check for patch updates → re-patch YouTube and
reinstall the clone so the new helper DEX is included. Updating the bundle alone
does not modify an already-installed clone APK.
