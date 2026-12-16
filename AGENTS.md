# Auto-Text Repository Guidelines

Follow these Git workflow and Android repository hygiene rules across all changes in this project.

## Branching Strategy (GitHub Flow)
- **`main` stays shippable:** Every commit on `main` must compile, pass unit tests, pass lint, and succeed release minification.
- **Short-lived branches:** Branch off `main` for each focused change and delete after merging:
  - `feat/<topic>` for features
  - `fix/<topic>` for bug fixes
  - `refactor/<topic>` for structural refactors
  - `chore/<topic>` for build/dependency/tooling updates
- **No permanent `develop` branch:** Do not introduce GitFlow `develop` branches. Only create `release/vX.Y` from a release tag when an urgent hotfix is needed while `main` contains unreleased work.

## Commits & Merging
- Use **Conventional Commits** (`type(scope): summary`), choosing scopes matching the architecture when helpful: `domain`, `data`, `ui`, `alarm`, `accessibility`, `build`, `test`.
- Keep commits **atomic**: one logical change together with its tests per commit.
- Merge into `main` cleanly via **squash-merge** (for messy WIP branches) or **rebase-merge** (when branch commits are already clean and atomic).

## Release Tagging
- Create annotated tags on `main` matching `versionName` in `app/build.gradle.kts`:
  - Example: `git tag -a v0.1.0 -m "Internal alpha: WhatsApp alarm send, snooze, reject"`

## Android & Room Git Hygiene
- **Commit Room schemas:** Always commit exported schemas under `app/schemas/com.fortitude.sendlater.data.local.AppDatabase/*.json` in the same commit as any `@Database` version bump and `Migration`. Never edit historical schema JSON files.
- **Keep signing & secrets out of Git:** Never commit `local.properties`, `*.jks`, `*.keystore`, `keystore.properties`, or private `google-services.json` files.
- **Pre-merge verification gate:** Verify `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease` passes before merging into `main` or tagging a release.
