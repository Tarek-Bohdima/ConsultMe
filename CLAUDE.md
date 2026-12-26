# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project context

ConsultMe is a **Jetpack Compose template** for new Android apps — multi-module, Kotlin-only, with code-quality plumbing (Spotless + ktlint, Android Lint) wired in. Apps generated from this template start by replacing the placeholder content in `:feature-example` (see README.md "How to Rename and Refactor"). Default package is `com.thecompany.consultme` and is expected to be renamed downstream.

**Roadmap and ongoing improvements** live in `docs/IMPROVEMENT_PLAN.md`. Check it before starting non-trivial work. Phases 0-10 are done (archived at the bottom of that doc); the top lists recent work (the Kotlin 2.4/2.5 migration, #185, has landed) and unscheduled quality bets.

## Common commands

CI runs these in order; locally you typically want the same gates before opening a PR:

```bash
./gradlew spotlessCheck     # formatting (fails on missing license header / ktlint violations)
./gradlew spotlessApply     # autofix
./gradlew lintRelease       # Android lint, release variant
./gradlew test              # all unit tests
./gradlew koverHtmlReport   # aggregated coverage at build/reports/kover/html/
./gradlew moduleGraph       # regenerate docs/MODULE_GRAPH.md (CI fails if stale)
./gradlew connectedAndroidTest  # instrumented tests (needs device/emulator)
```

Running one test:
```bash
./gradlew :feature-example:testDebugUnitTest --tests "com.thecompany.consultme.feature.example.ui.ExampleUnitTest"
./gradlew :feature-example:testDebugUnitTest --tests "*ExampleUnitTest.someMethod"
```

`spotlessApply` is the autofix; the license header gets injected with the current year and the value of `template.company` from `gradle.properties` (defaults to `MyCompany`). Adopters override `template.company` once per fork; the bootstrap script (`scripts/rename-template.py`) handles this automatically.

Lint baselines (`<module>/lint-baseline.xml`) exist per module; regenerate with `./gradlew :<module>:updateLintBaseline` rather than hand-editing. They currently sit empty. The dependency-version checks (`GradleDependency`, `NewerVersionAvailable`, `AndroidGradlePluginVersion`) are disabled in `configureLint` because Dependabot owns version bumps, so those warnings no longer churn the baselines.

## Module graph

- `:app` — Application module. Wires Hilt (`ConsultMeApplication`), Compose root, navigation. Depends on `:core-designsystem`, `:core-ui`, `:feature-example`. Consumes the baseline profile produced by `:baselineprofile` (via `androidx.baselineprofile` + `androidx.profileinstaller`).
- `:baselineprofile` — `com.android.test` producer that generates `app/src/main/baseline-prof.txt`. Houses `BaselineProfileGenerator` (one-shot collect via `BaselineProfileRule`) and `StartupBenchmarks` (cold-start macrobenchmark, two compilation modes). Built with `consultme.android.baselineprofile`. Regenerate the profile via `./gradlew :app:generateReleaseBaselineProfile`.
- `:feature-*` — Screen-level features (currently only `:feature-example`, a placeholder for adopters to replace; rename it once you know what you're building). Get `:core-designsystem` + `:core-ui` + `:core-testing` automatically via the `consultme.android.feature` convention.
- `:core-designsystem` — Compose theme + design tokens (colors, typography). Owns `ConsultMeTheme`. Adopters extend with icon registries, custom components, etc.
- `:core-ui` — Shared Compose composables not part of the design system (loading/empty/error states). Currently a scaffold.
- `:core-model` — Pure-Kotlin data classes (no Android, no Hilt). Built with `consultme.jvm.library`.
- `:core-common` — Pure-Kotlin shared utilities; ships the NIA-style `Dispatcher` qualifier + `AppDispatchers` enum. Built with `consultme.jvm.library`.
- `:core-domain` — Pure-Kotlin use-cases. Depends on `:core-model`. Built with `consultme.jvm.library`.
- `:core-data` → `:core-database` — Repository and persistence layers.
- `:core-testing` — **Test fixtures shared across every module.** Uses `api(...)` (not `implementation`) to re-export JUnit, Truth, Turbine, MockK, Hilt testing, coroutines-test, Espresso. It also provides `HiltTestRunner`, which every module references as its `testInstrumentationRunner`. Consume it via `testImplementation(project(":core-testing"))` and `androidTestImplementation(project(":core-testing"))` — do **not** add JUnit/Espresso/etc. directly in module build scripts.

## Conventions enforced by tooling

- **License header**: Spotless (configured in root `build.gradle.kts`) requires `// Copyright $YEAR MyCompany` on every `.kt` and `.gradle.kts` file. Placement is delimiter-driven: above the `package` line for Kotlin, above the first `/*` for Gradle Kotlin scripts. New files without the header fail `spotlessCheck`. The "MyCompany" / `$YEAR` literals get rewritten by `spotlessApply`.
- **Convention plugins**: Module build scripts compose plugins from `build-logic/` instead of redeclaring AGP/Kotlin/JVM/lint config. Available: `consultme.android.application`, `consultme.android.library`, `consultme.android.compose`, `consultme.android.hilt`, `consultme.android.feature` (library + compose + hilt + standard feature deps + `:core-testing`), `consultme.android.room` (KSP + Room runtime/ktx/compiler + schema export), `consultme.android.test` (`com.android.test`, for benchmark modules), `consultme.android.baselineprofile` (test + `androidx.baselineprofile` + macro/uiautomator deps), `consultme.android.lint` (custom-Lint-check modules), `consultme.jvm.library` (pure Kotlin, no AGP), `consultme.kover` (coverage; auto-applied by every Android/JVM convention), `consultme.modulegraph` (root-only; registers the `:moduleGraph` task that emits `docs/MODULE_GRAPH.md` via a Strategy-pattern renderer). Shared helpers live in `build-logic/convention/src/main/kotlin/com/thecompany/consultme/buildlogic/AndroidExtensions.kt` — extend those rather than duplicating config in module scripts.
- **Toolchain**: `jvmToolchain(17)`, JVM target 17, `freeCompilerArgs = ["-Xcontext-parameters"]` — set by the convention plugins. The Gradle *daemon* itself runs on JDK 21 (`gradle/gradle-daemon-jvm.properties`, Daemon JVM criteria); that is the JVM Gradle runs on, separate from the JDK 17 compile toolchain. CI installs both (setup-java 17 + 21); locally the daemon auto-provisions 21 via the file's foojay URLs if the launcher JDK differs.
- **DI**: Hilt + KSP, applied via `consultme.android.hilt`. The convention adds `hilt-android` impl + `hilt-compiler` on `ksp`, `kspAndroidTest`, and `kspTest` (KSP 2.3.10+ no longer propagates the global `ksp(...)` to test variants); don't redeclare them per module.
- **Compose**: BOM-managed via `consultme.android.compose` (Compose BOM + ui/graphics/tooling-preview/material3). The convention enables `buildFeatures.compose`. `buildConfig`, `aidl`, `renderScript`, `shaders` are turned off everywhere by the library/application conventions.
- **SDKs**: `compileSdk = 37` + `compileSdkMinor = 1` (compiles against android-37.1; Compose 1.13.0 / BOM 2026.11.01 requires 37.1+ via AAR metadata), `targetSdk = 37`, `minSdk = 26` (set by the conventions).

## Dependency management

All versions live in `gradle/libs.versions.toml`. Dependabot is enabled with grouped updates (`androidx`, `kotlin-and-coroutines`, `gradle-and-plugins`, `jetpack-compose`, `testing-libs`).

Active ignore rules in `.github/dependabot.yml` (history of lifted pins is in that file). Leave them alone unless doing the corresponding migration:

- `org.jetbrains.kotlin* >= 2.5.0`: held on CodeQL. The 2.4 migration (#185) shipped, but CodeQL's java-kotlin extractor supports Kotlin `< 2.4.30`, so 2.5.x fails CI. Dependabot still bumps within the 2.4 line. Lift once CodeQL supports 2.5 (Hilt 2.61 would then also need a `kotlin-metadata-jvm` force until its metadata cap reaches 2.5).

The **Kotlin 2.4 migration** (issue #185) landed: Kotlin is on the 2.4 line (`2.4.21`). What made it possible, and the ceilings that keep it on 2.4 rather than 2.5 for now:
- **KSP** is KSP2 (`2.3.x`), which compiles a *range* of Kotlin versions above a minimum — it is not pinned exactly to the compiler line (the old KSP1 rule). So a Kotlin bump does not require a matching KSP major.
- **Hilt** (2.61) caps its `kotlin-metadata-jvm` at metadata version 2.4.0, so it accepts the Kotlin 2.4 line natively (no override) but rejects 2.5. A Kotlin 2.5 bump needs a `resolutionStrategy.force` on `kotlin-metadata-jvm` until a Hilt release raises that ceiling.
- **CodeQL** supports Kotlin `< 2.4.30`, so the CI `java-kotlin` extractor handles 2.4.21 but fails on 2.5.x. This is the current hard ceiling on going past 2.4; revisit 2.5 once CodeQL's extractor catches up.

The KSP `2.3.10`/`2.3.11` pin was lifted in #265. Those versions default `ksp.allow.all.target.configuration` to false, so the global `ksp(...)` stops reaching test variants; the fix was declaring `kspAndroidTest`/`kspTest` in `consultme.android.hilt`, not a version pin. See google/ksp#3050.

The Phase 9 AGP-major and Hilt 2.59+ ignores were lifted once that migration landed. Future major-version migrations get their own dedicated-PR pin case by case.

## Recommended Claude Code skills

Google's official Android Claude Code skills live at <https://github.com/android/skills>. Skills relevant to this template:

**Phase migrations:**
- `build/agp/agp-9-upgrade` — playbook for the Phase 9 AGP 8 → 9 migration (shipped in `v4.0.0-rc.1`; the local copy at `.claude/skills/agp-9-upgrade/` stays useful for AGP 10 prep).
- `performance/r8-analyzer` — helps analyze keep rules when ramping Phase 4 (release minification).
- `system/edge-to-edge` — reference for extending the edge-to-edge setup the template already ships (`enableEdgeToEdge()` + inset-consuming `Scaffold` in `MainActivity`).

**Adopter-facing (use when porting a real feature on top of the template):**
- `testing/testing-setup` — companion to `:core-testing`; helps wire JUnit / Espresso / Hilt-test scaffolding into a new feature module.
- `jetpack-compose/theming/styles` — extend `:core-designsystem` (icon registries, typography tokens, component variants).
- `jetpack-compose/migration/migrate-xml-views-to-jetpack-compose` — for adopters porting a legacy Views codebase onto the Compose template.
- `navigation/navigation-3` — the template ships a Navigation 3 graph in `:app` (`NavDisplay` + `@Serializable` `NavKey` routes owned by features; list→detail with an assisted-inject ViewModel). Use the skill when extending it with more destinations or adaptive `NavigationSuiteScaffold` / `SceneStrategy`.
- `jetpack-compose/adaptive` — supporting large screens / foldables (`WindowSizeClass`, list-detail / supporting-pane scaffolds). See README "How to support adaptive layouts."
- `jetpack-compose/jetpack-compose-performance` — diagnoses recomposition / dropped-frame bottlenecks in existing Compose code (state stability, lazy-layout keys/contentType, modifier chains, effects, custom drawing). Profile release builds with R8 on and a baseline profile first; pairs with `:baselineprofile` and the perfetto skills below.
- `profilers/perfetto-sql`, `profilers/perfetto-trace-analysis` — companions to `:baselineprofile` when investigating startup regressions.

Skills are not vendored — install locally when starting the matching work. See `docs/IMPROVEMENT_PLAN.md` for phase-skill mappings.

## CI / branch protection

`main` is protected:
- Direct pushes rejected — every change goes through a PR.
- `build_and_test` (the workflow in `.github/workflows/android_ci.yml`) is a required check.
- `instrumented_tests` (Gradle Managed Device job) is **not yet required** — let it bake for a few PRs, then promote it via Repo → Settings → Branches → main.
- GitHub auto-merge is **disabled** at the repo level. Merging requires `gh pr merge --admin --squash --delete-branch` (admin override) or clicking merge in the UI.
- Dependabot opens grouped PRs weekly (Gradle deps + workflow action SHAs); they get squash-merged like any other PR.
- **Fork PR approval**: Repo → Settings → Actions → General → "Require approval for first-time contributors" should stay enabled. Without it, anyone forking can spam workflow runs through unlimited public-repo Action minutes. (No $ cost on a public repo, but GitHub may rate-limit the org under abuse.)
- Third-party actions in workflows are **pinned to commit SHAs** (with the version tag in a trailing comment). Dependabot's `github-actions` ecosystem auto-bumps them weekly. When reviewing those PRs, glance at the upstream changelog before merging — that's the value SHA-pinning gives you.

## Versioning and tags

Tags follow SemVer with a template-adopter lens: a "breaking change" is one that affects a downstream fork, not just an internal refactor.

| Bump | When |
|------|------|
| **MAJOR** (`vX.0.0`) | Breaking changes for adopters — `minSdk` bump, AGP/Kotlin/Hilt major migration, convention-plugin API renames, removing or renaming a module |
| **MINOR** (`v1.X.0`) | A phase landing, new convention plugin, new feature module template, additive opt-in tooling |
| **PATCH** (`v1.0.X`) | Bug fixes, doc-only changes, dep bumps from Dependabot |

**Conventions:**
- **Tag at phase boundaries** from `docs/IMPROVEMENT_PLAN.md`, not arbitrarily. So Phase 0+1+1polish+2+3 collapse into a single tag; Phase 4 into the next; etc.
- **Every tag is a GitHub Release** with auto-generated notes, not just a bare git tag. Use `gh release create vX.Y.Z --generate-notes`.
- **Pre-release suffixes** (e.g. `v4.0.0-rc.1`) for the Phase 9 deferred migrations (AGP 9 / Hilt 2.59 / Kotlin 2.3.20+) so adopters can preview before promotion.
- Old `v1.0.0`–`v1.4.0` tags from August 2025 are pre-roadmap and immutable; they don't map to any current phase. The next tag after Phase 4 wraps will be **`v2.0.0`** (the `minSdk` 25→26 in #105 is breaking for any fork from `v1.4.0`).
