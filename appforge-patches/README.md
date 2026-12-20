# AppForge Patches

Patch bundle for AppForge. For current project rules, build/test commands, agent
guidance and release steps, read the repository-root [`AGENTS.md`](../AGENTS.md)
and [`README.md`](../README.md) first. Session state is tracked in
[`docs/handoff.md`](../docs/handoff.md) and open bugs in
[`docs/known-issues.md`](../docs/known-issues.md).

## Structure

- `src/main/kotlin/.../youtube/` — YouTube patch catalog and patch classes.
- `tools/appforge-settings/` — Java runtime helper (settings, theme engine,
  flat AppForge Settings activity).
- `tools/spoof-streams/` — Java playback stream fetch/rewrite helper.
- `tools/clone-diag/` — Java diagnostics helper.
- Generated `*Dex.kt` files embed compiled helper DEX; rebuild them with
  `powershell -ExecutionPolicy Bypass -File scripts/build-helper-dex.ps1` after
  editing any helper Java file.

## Current YouTube patches

AppForge Settings, Hide Ads, Background Playback, Fix video playback, Spoof app
version (opt-in), Disable haptic feedback, Disable forced auto captions, Disable
QUIC protocol, Open links externally, Change share sheet, Disable resuming
Shorts on startup, Disable layout updates, Clone crash log (opt-in), AppForge
Themes. The incomplete Download Button patch was removed.

## Signed runtime bundles

`gradle buildPatchBundle` builds the DEX bundle (`classes.dex` +
`patch-bundle.json`); CI signs it with the release key and uploads
`appforge-patch-bundle.jar` + `.sig` to the current release. The Manager verifies
the signature and loads the bundle; built-in patches are the fallback.

## Building

```bash
cd appforge-patches
gradle test jar --console=plain
```

Requires JDK 17, Gradle 9.9.3, Android SDK 36 for bundle packaging, and the
sibling `appforge-patcher` project (resolved through the composite build).
