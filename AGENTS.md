# AGENTS.md — AmusementParkProject

## Project overview

AmusementPark is a long-term amusement park portfolio project with a .NET backend and an Angular frontend.

The project must preserve its current architecture, SOLID principles, separation of concerns, and reusable components. Do not rewrite large areas unless explicitly requested.

## Repository layout

- `API/AmusementPark.Core`: domain/core layer.
- `API/AmusementPark.Application`: application/use-case layer.
- `API/AmusementPark.Infrastructure`: persistence, external services, concrete implementations.
- `API/AmusementPark.WebAPI`: HTTP API layer.
- `API/*Tests`: backend test projects.
- `FRONT/AmusementPark`: Angular frontend.
- `MOBILE/`: independent mobile application and version manifest (native project introduced by IMP-005).
- `.github/workflows`: CI/CD workflows.
- `deploy`: deployment files.
- `docs`: project documentation, roadmaps, architecture, SEO, security and operations notes.

## General rules

- For implementation tasks, always start from a new branch based on `origin/master`, then implement, verify, commit, push, open a pull request targeting `master`, monitor its checks and reviews, merge it, and monitor the resulting deployment when the repository workflow deploys `master`. Do not stop at PR creation unless the user explicitly asks to stop earlier, a genuine blocker requires user input, or the mobile physical acceptance gate below requires the owner's test.
- Name branches with an intent prefix such as `feat/`, `fix/`, `chore/`, `docs/`, `test/`, or `perf/` depending on the change. Do not use a generic `codex/` prefix.
- Keep pull requests small, focused, and easy to review.
- Open pull requests as ready for review by default. Use a draft only when the user explicitly requests one or when the work is knowingly incomplete and cannot yet be reviewed safely.
- Increment the Web release version for implementation PRs affecting API, FRONT, deployment, deployment/production workflows or shared build/runtime inputs unless the user explicitly asks otherwise. CI/qualification-only workflows with no effect on the delivered product or on deployment do not bump the Web release. The increment level (MAJOR/MINOR/PATCH) follows the versioning policy in [docs/architecture/release-versioning-policy-2026-12-22.md](docs/architecture/release-versioning-policy-2026-12-22.md), which is authoritative for level choice: MAJOR = rupture, MINOR = new feature or major surface/SEO-indexability change, PATCH = fix or polish. Every PR description must carry a `Version:` line stating the claimed number and level with a one-line justification (or `no bump` with its reason); the number is claimed in the PR title or description at creation and frozen before the first push, computed from the current `origin/master` version plus the numbers already claimed by open PRs. Strictly mobile-only and documentation-only PRs (including backlog-only updates and integration evidence) must not bump the Web release or trigger VPS deployment. Mixed Web/mobile changes follow both release policies. Unknown paths are classified conservatively as Web. The exact dedicated `.github/workflows/mobile-dev-distribution.yml`, `.github/workflows/mobile-qualification.yml` and `.github/workflows/mobile-ios-qualification.yml` are mobile-only; the qualification workflow uses public standard runners, read-only permissions, no signing credentials or deployment, and only bounded owner-authorized public API reads; the two exact scope classifier policy/test files require Web CI but do not by themselves deploy or require a Web version bump. Production/shared workflows remain Web, except the exact owner-approved before/after blob transitions pinned in tools/ci/classify-changes.mjs and documented in the mobile CI addendum and IMP-009 contract gate bootstrap (mobile CI-only, Web checks preserved, no Web deployment). Always base increments on the current `origin/master` version for the affected product, not local `master` or the current working branch.
- Mobile versioning lives in `MOBILE/release-version.json`, independently of the Web release history: marketing version `major.minor.patch`, monotone Android `androidVersionCode` and iOS `iosBuildNumber`. The marketing increment level follows the same versioning policy ([docs/architecture/release-versioning-policy-2026-12-22.md](docs/architecture/release-versioning-policy-2026-12-22.md)): MINOR per functional train or product milestone, PATCH per fix within the current train, and `1.0.0` reserved for the first public publication. The manifest counters are release baselines; the private Android Dev distribution uses a distinct persistent monotone allocation ledger and an explicit Gradle override at least as large as the baseline. Increase the corresponding platform release build number before each store/distributable release; common releases must increment both when both platforms are distributed. Use separate tags `mobile/android/v<version>-<versionCode>` and `mobile/ios/v<version>-<buildNumber>` only when that platform release is authorized. Do not tag or publish stores automatically from a PR. An unreleased spike may retain the baseline until the first distributable build is prepared.
- Keep the production workflow triggered for every PR and push to master/main, with change classification and the `Required CI` aggregate always emitted. Mobile-only changes skip Web build/deploy jobs; shared documentation checks may still run. API/Web/deployment/workflow changes and manual production dispatch preserve existing Web checks and deployment semantics. Native Android and iOS builds use independent workflows; strictly Android-only paths may skip iOS, common/iOS/unknown mobile or mixed changes still trigger its qualification. Per owner decision 2026-12-07, pending, cancelled or failed iOS qualification is reported separately and is not an Android CI/Dev receipt/merge dependency. Never count it as validated; investigate real iOS failures promptly and keep unresolved qualification visible. No iOS release without successful iOS qualification. Internal Dev receipt may start before iOS completion only via the trusted master early Android gate with exact owner PR, classified application-only paths, green Android jobs and authenticated review; all applicable blocking CI remains mandatory before merge; independent iOS qualification must be reported honestly. Signing and distribution are protected, never exposed to untrusted PRs. Owner-opted-in Dev automatic distribution is allowed under IMP-004D; future public distribution remains explicit and manually approved. Do not provision billable macOS runners or services without explicit budget approval.
- When incrementing a release version, update `FRONT/AmusementPark/release-version.json`: set the new version and add or update the matching history entry with the release date and short non-technical localized labels for every supported language.
- For admin-only changes, keep release-version labels generic and avoid describing sensitive or precise back-office capabilities. Prefer wording such as "admin ergonomics improvements".
- Do not mix unrelated backend, frontend, SEO, security, UI, deployment, and refactoring changes in one PR.
- Respect the current architecture and naming conventions.
- Every hand-written C# or TypeScript class, including a C# reference record, must be declared in its own dedicated source file, and that file must not declare any other class. Name the file after the class and apply this rule to production code, tests, fixtures, helpers, private classes and nested classes; do not use partial classes to spread one class across several hand-written files. Generated code and vendored third-party code are the only exceptions.
- Do not introduce shortcuts that bypass validation, authorization, domain rules, or application services.
- Do not remove files unless the deletion is clearly justified and listed in the PR summary.
- When extracting shared frontend components or services, use the shared implementation directly instead of keeping no-op wrappers around the old local abstraction.
- Do not silently change public contracts, route URLs, DTO shapes, database behavior, localization behavior, or SEO behavior.
- Prefer incremental, testable changes over broad rewrites.
- Add or update tests for every behavior change.
- Every new feature must include relevant unit tests.
- All application emails must use a rich branded HTML template consistent with the site visual identity, escape dynamic content safely, and keep a readable plain-text alternative for SMTP delivery.
- Always pay close attention to performance impact. The production VPS target is modest, so avoid unnecessary CPU work, memory pressure, network payload, bundle weight, synchronous blocking work, and repeated runtime computations.
- Do not test by starting a local frontend or backend server on the user's PC unless the user explicitly asks for it.
- Do not spend time running heavy local test/build suites when the CI pipeline will run them after the PR is opened. Prefer lightweight local checks when useful, then monitor the CI runs and fix any failures from those runs.
- If `.codex-remote-attachments/` exists in the local repository, remove it before committing or pushing.
- When unsure, inspect the existing pattern and follow it.

## Mobile presentation architecture

- Before any mobile implementation or review, read [MOBILE/ARCHITECTURE.md](MOBILE/ARCHITECTURE.md), especially its mandatory presentation conventions, current-to-target migration rules and screen index. Keep KMP/CMP, Clean Architecture and the Android/iOS acceptance workflow intact.
- All new shared screens belong in `MOBILE/shared/src/commonMain/kotlin/apf/mobile/presentation/features/<feature>/`, with a dedicated `<Feature>Screen.kt` for each top-level screen. Keep feature-specific components beside their feature; reusable cross-feature UI and theme belong in `presentation/designsystem/`. App composition and dependency wiring belong in `presentation/app/`, navigation and restoration in `presentation/navigation/`, and technical Dev-only panels in `presentation/diagnostics/`.
- Use unidirectional data flow: immutable UI state down, user actions up, and explicit lifecycle/cancellation for asynchronous work. Extract a dedicated state holder/ViewModel and UI state for nontrivial screens; simple stateless screens do not need empty scaffolding. Composables must not directly call HTTP, SQL, file/crypto SDKs or own business rules; use injected application use cases and ports. Keep platform-specific implementations in their source sets and keep generated contracts separate from domain/UI models.
- Do not add new screen responsibilities to the legacy flat `ApfApp.kt` or `ApfNavigation.kt`. Existing screens may remain there until a focused migration; extract incrementally, preserve behavior, routes, restoration, test tags, localization, accessibility, environment restrictions and tests. Do not mix a wholesale migration with an unrelated IMP or create duplicate PRs. Plan focused refactoring with the owner and coordinate with in-flight mobile work.
- Mirror migrated/new presentation packages in the relevant test source sets, add tests for state transitions and user-visible behavior, reuse design tokens and components, and update the screen index in `MOBILE/ARCHITECTURE.md` when screens move or are added. Document justified exceptions in the PR. Do not claim a target folder, feature or platform qualification is implemented before it actually exists.

## Mobile Android acceptance and APK delivery

- Follow the owner-approved [mobile acceptance workflow](docs/architecture/mobile-android-recipe-workflow-2026-12-05.md). Android and iOS remain first-class targets; physical Android acceptance is available, iOS CI/simulator evidence is not physical iPhone acceptance.
- Classify each PR's physical acceptance requirement before coding. New mobile behavior, visible fixes, UI, location/map, authentication, offline storage and migrations require a real Android acceptance build before merge. For other changes, explain whether an APK and physical acceptance are useful. Pure documentation/test-only/Web-only PRs do not require an APK.
- After CI and review pass, for each relevant PR deliver a verified, clickable download link to the exact candidate APK, version/build, PR/head SHA, run, expiration, installation/update instructions and a short targeted acceptance checklist. Prefer an individual APK (not a ZIP). Do not claim an APK exists before verifying it.
- Wait for explicit owner acceptance of the tested candidate before merging when physical acceptance is required; record its identity and outcome. If code or binary changes, regenerate and retest the affected candidate. Document any explicit owner exception and keep unproven gates open. Non-acceptance PRs may merge under the normal CI/review rules.
- Use the stable APF Dev channel (`fun.amusementparks.dev`) separate from future public `fun.amusementparks`; update in place with a stable dedicated certificate and unique increasing Dev versionCode, preserve local data and test migrations. Never require routine uninstall, never reuse a distributed versionCode for different bytes; rollback via a compatible forward-numbered build.
- Signing is a separate trusted master workflow with protected authorization; owner-approved IMP-004D automatic Dev mode requires a dedicated opt-in, owner-authored current internal PR, successful exact CI and authenticated current Codex review, no distribution infrastructure changes, and isolated signing. Public/store signing must remain separately keyed and manually approved; never give signing secrets to PR code or execute it in the signing job. Verify artifact provenance, exact SHA, CI results, hash, identity and certificate. No store publication, production key, new cost or server by implication. Until the circuit is implemented, disclose the existing transient debug APK limitation and do not claim stable upgrades.
- The owner-approved additional lots IMP-004C, IMP-004A, IMP-004B and IMP-004D precede resumed IMP-006 physical acceptance; IMP-013A adds Dev-only redacted diagnostics later. Suspend the open functional PR during these sequential infrastructure/documentation changes, then align it with master before new builds.

## Git memory safety — absolute rule

- Preventing Git memory or output overflow is an absolute requirement. It takes precedence over speed and convenience for every local Git operation, including reads, fetches, checkouts, worktrees, commits, pushes and maintenance.
- Never run Git commands concurrently. Before any operation whose cost can grow with repository size or history, confirm that no other Git process is active, narrow the refs and paths involved, disable the pager, cap captured output, and use a memory-bounded form of the command.
- For repository-sized fetch, checkout, worktree, commit or push operations, disable automatic maintenance with `-c gc.auto=0`, use one packing thread with `-c pack.threads=1`, bound pack memory with `-c pack.windowMemory=32m`, and bound the delta cache with `-c core.deltaBaseCacheLimit=16m`. Add `-c checkout.workers=1` for checkout or worktree operations. Use stricter limits when the host is already under memory pressure.
- Never materialize an unbounded log, diff, object list, file list or status result in memory or tool output. Use targeted refs and paths plus limits such as `--max-count`, `--stat`, `--name-only`, pagination disabled and an explicit tool-output cap. Inspect large results in small sequential slices.
- Monitor available system memory and the Git process working set throughout every potentially heavy operation. Terminate the operation before paging, UI instability or exhaustion develops; a Git working set of 1 GiB or available physical memory below 2 GiB is a mandatory stop signal unless a stricter host limit applies.
- Do not run `git gc`, `git repack`, `git prune`, a full `git fsck`, an unfiltered full-history clone or another repository-wide maintenance command unless it is strictly required for the task and can be executed with the same serial, bounded and monitored safeguards.
- After an out-of-memory error, crash, abnormal growth or ambiguous interruption, never retry the same command unchanged. First inspect repository and process state with bounded read-only commands, then use a narrower or partial operation. If a safe bound cannot be guaranteed, stop and report the blocker instead of risking another crash.

## Park data completion requests

- Before selecting any park worldwide or standalone integration, read `docs/roadmaps/world-integration/README.md`, `WORKFLOW.md` and the relevant country JSON. France and Portugal are included: ongoing national campaigns must reconcile their recent work with this inventory before their next batch and coordinate ownership by entry ID.
- Permanently retain every backlog entry, including completed, excluded and duplicate entries. After each successful data integration, append its real UTC Apply/import date, evidence and outcome; record final audit evidence for completion. Preserve the stable entry ID and all earlier events, and update `lastDataIntegrationAt` to the latest actual integration date. Never substitute an inventory, review, publication or commit date. Existing unknown dates remain null. This rule supersedes older instructions to remove completed backlog rows; publication authorizations and gates are unchanged.

- Treat a request such as `Complète le parc <nom>`, `Intègre le parc <nom>` or an equivalent formulation as a data-integration operation, not as a request to change application code or to work directly in the administration UI.
- Before acting, read `docs/codex-guidelines/README.md`, `docs/codex-guidelines/park-data-integration-orchestrator.md`, every applicable file from steps 0 through 9, and `docs/codex-guidelines/codex-park-data-editor-api-workflow.md` when Codex or Muse performs the work.
- Codex and Muse are the only authorized operators of the dedicated `PARK_DATA_EDITOR` API workflow, each within the same bounded token scope and the same safeguards. Neither may fall back to direct administration, a browser admin session, direct database access, or improvised endpoints. Missing or revoked credentials are a blocker to report, not permission to bypass this workflow. Muse works on Linux through the official Node client `tools/codex/park-data-editor.mjs` and receives its token only through the encrypted cloud handoff into `/dev/shm`; it never uses the Windows credential store, never asks for or handles the account password, and never creates, stores or renews a token itself. ChatGPT remains isolated from this workflow exactly as before: it must not use either technical client or call `park-data-editor/*` endpoints.
- Every Codex or Muse instance must use `GET park-data-editor/operations/status` before starting an export, Preview, Apply, image import or other resource-intensive `PARK_DATA_EDITOR` request. An operation reported by another token is just as blocking as one started by the current token; caller ownership never grants priority.
- Neither Codex nor Muse may ever issue concurrent `PARK_DATA_EDITOR` requests from the same instance. When `isBusy` is true or `canStartResourceIntensiveOperation` is false, it must wait at least `recommendedPollIntervalSeconds` before checking again and must not start speculative work against the API.
- A `429` response with `park-data-editor.operation-busy` is a mandatory pause, not a transient error to bypass. Codex must honor `Retry-After`, retry serially only, and never create a second export or parallel retry to compete for capacity.
- Operation-status and export-job polling must never be more frequent than once every five seconds. After an ambiguous timeout or lost mutation response, Codex must inspect the global status and the relevant job or integration history before deciding whether a retry is safe.
- Use the already provisioned `admin@amusement-parks.fun` account only through its locally encrypted Windows credential (Codex on Windows) or the authenticated, owner-operated encrypted cloud handoff documented in the API workflow (Codex Cloud and Muse on Linux; the only path available to Muse). In both cases, use only the scoped `PARK_DATA_EDITOR` token for data work. Never register that address again, expose its password or raw token, or use any broader account privilege through another channel.
- A Facebook publication is never implied by `Complete the park <name>` or by a park publication request. Codex or Muse may publish on Facebook only after an explicit social-publication instruction, using `ResolveFacebookPublication` and then `PublishFacebook` from the official client (PowerShell on Windows, Node on Linux); it must not use the administration UI, a browser session or an improvised endpoint.
- The bounded exception is a park that is already visible and selected from `docs/roadmaps/published-parks-completeness-backlog-2026-08-13.md`: follow `docs/codex-guidelines/published-park-backlog-workflow.md`. After a fresh final audit without blockers, publish the audited data only when the individually recalculated projected publication score is strictly above 95 or when the user has explicitly accepted the exact lower score and factual sourcing gaps for that named park. Verify that the real post-publication score is still strictly above 95 or exactly matches the accepted exception without a new blocker, resolve the Facebook draft, publish the default park announcement only when no published announcement exists, and mark the operational backlog row complete without deleting it only after both publication outcomes are successful; record every completed lower-score exception in the versioned exception table.
- Populate the published-park backlog only from sequential `PARK_DATA_EDITOR` searches and individual Completeness calls. Include every park record with `isVisible: true` and an individually recalculated score of 95 or less, regardless of lifecycle, audience or review status; exclude hidden parks, parkItems and standalone attractions. Deduplicate by park ID, sort by ascending score then name, and update all counters. Record failed searches or score calculations under an anomaly section instead of silently omitting them. Never silently drop a hidden, missing or failed park during refresh; the validated workflow may mark a row complete but must retain it and its integration history. A lower-score exception is allowed only after the user explicitly names and accepts that exact park following a complete blocker-free audit; record its ID, accepted score and factual sourcing gaps in the versioned exception table so later refreshes do not silently re-add it.
- Commit each validated retained backlog completion on a cumulative documentation branch, but do not open a PR, bump the release version or deploy for every park. Normally group ten retained completions, or the batch explicitly requested by the user, into one documentation PR. Apply the backlog-only release exemption above; do not increment the version for that documentation update.
- For a Codex or Muse Facebook publication, omit `Message` to keep the automatically resolved bilingual text or pass the user's explicit custom text. Omit `ImageId` to preserve the current Open Graph rules; when an image is requested, use only an ID returned by the paginated draft for that exact public park or parkItem target. Never guess or reuse an image ID from another target.
- When an automatic backlog park announcement is `Failed`, recover only the same server-returned publication with `RetryFacebookPublication` and the exact park ID. The server must reconcile the exact message and attempt window before any retry: a unique existing Facebook post is attached without republishing, a failed or ambiguous lookup blocks the retry, and only a successful lookup proving no match permits resending the same record. Never call `PublishFacebook` again or create a manual duplicate. Resolve the draft again afterward, retain the backlog row unless the announcement is `Published`, and report any repeated failure.
- The short completion request authorizes autonomous execution of every applicable step, including research, bounded Preview/Apply lots, private image imports, pricing integration for an operating park, the single full export immediately before step 9 and the final audit. It does not authorize publication of the park, its new content or its media, deletion, hiding previously public content, or cleanup of an unknown legacy entity.
- In the autonomous Codex API workflow, no full park export is mandatory during steps 0 through 8, including at intake. Maintain a consolidated local working state from park search results, any narrowly scoped exports that are genuinely needed, and the successful Preview, Apply and image-import responses. The only scheduled mandatory full export is the fresh export immediately before the step 9 audit; use a section-limited export earlier only to resolve a specific identity, ambiguity, missing ID, dependency or lost mutation response.
- Keep a new or currently hidden park in its review state until the user explicitly authorizes publication. Preserve the visibility of an already public park while enriching it unless a separate correction has been explicitly requested.
- Apply the same high editorial standard used for a major reference park to every newly completed park. The rigor is constant even when the amount of available content varies: current and historical inventory, permanently closed attractions, recent durable announcements, useful articles, official logo, representative park imagery, contextual images, official annual maps, eight-language public copy, verified sources and documented gaps must all be audited.
- A park is not complete merely because the API accepts its JSON or a numeric score crosses a threshold. Report quantitative coverage for attractions, descriptions, images, official-map years, history, articles and logo, and leave only gaps that remain after a genuine source search.
- During step 5, search for the current official park map and then as many genuine annual editions as remain available from official or archived official sources. Store accepted files through `ImportOfficialMap` in the dedicated MinIO document path, keep each new edition hidden pending explicit publication, and never substitute a community map or invent a year.
- Public text, including image descriptions, alternative text and captions, must be natural and editorial. Never expose technical, mechanical, audit-oriented or tool-oriented wording to visitors.
- Zero mechanical wording is permitted anywhere in the public corpus, in any of the eight languages. This includes parks, zones, every parkItem category, history, articles, media descriptions, alternative text, captions, titles, subtitles and summaries. A single sentence transferable to another entity by swapping its name, zone, category or offer is a step-9 blocker even when it is unique, passes automated checks or sits inside an otherwise distinct HTML document.
- A public description must not explain the engineering sequence of an attraction or read like a disguised specification sheet. Keep speed, duration, capacity, seat or vehicle counts, track layout, restraint details and operating principles in structured fields. A physical term such as train, boat or rail is acceptable only when it is the natural name of something the visitor sees; repeated clusters such as track/vehicle/seat/rotation/acceleration require a manual rewrite around setting, story, atmosphere, sensation and legacy.
- The operator (Codex or Muse) owns every public translation from source to final copy. It must write or substantially edit and validate each language itself, preserving facts, structure, nuance and natural idiom. A machine translation, external translator output or API-generated draft may be consulted only as a comparison aid; it must never be copied as the final localization or applied without Codex's complete language-by-language editorial review.
- Descriptions must explain the identity, setting and experience of the entity itself. Never tell visitors how to organize their day, reserve an item for a profile, take a break from queues or fit content into an itinerary, and never reuse category-wide filler paragraphs across distinct entities.
- For a major reference park, a long description is a real editorial format rather than a decorated summary. The park description normally uses at least three specific section headings and five developed paragraphs; each publishable parkItem normally uses at least two specific section headings and three developed paragraphs. The step-4 length bands are audit signals, not permission to pad: any justified shorter exception must follow a genuine source search and be recorded as a gap.
- Editorial depth follows step 4 as amended: a short description whose every sentence carries a named, entity-specific fact is complete, not a gap; the visitor-word type of an attraction is always named; two items of the same park must not share the same outline; abstract filler words are allowed only when anchored by a concrete fact in the same sentence; and the transferability test is applied and recorded paragraph by paragraph before Preview, never attested globally.
- Timeline summaries must state both the fact and its lasting significance, while durable articles must contain a developed, sourced narrative with several localized sections. A title, a short summary and two thin paragraphs do not constitute a completed article for a major park.
- Articles and timeline entries must prioritize genuine photographs of the specific event whenever suitable, reusable photographs exist; an article about a fire should show that actual fire. For bodily-injury accidents, never use gore or a photograph of the affected person at the moment of the accident, identifiable or not; choose a suitable response, aftermath or location view. Follow step 8 for image selection and document any contextual fallback internally; step 9 must enforce this rule before publication.
- Step 9 must audit the complete public-text corpus after stripping headings and entity names so that repeated paragraph bodies, translated boilerplate and generic article subtitles cannot be hidden by otherwise unique HTML. A score of 100 never replaces this corpus review.
- Require a current official park logo by default and never treat a representative photograph as a substitute. Only a genuinely very small park may retain a logo exception, after a documented unsuccessful search across official channels, operator archives and relevant specialist sources and explicit acceptance of the exact final gap.
- Geolocate every fixed, publicly identifiable parkItem by default, not only attractions. Report the exact coverage and named gaps; never invent a point for a parade route, roaming show, temporary installation, demolished place or entity whose precise position cannot be proved.
- For an operating park, opening hours must cover the complete future horizon actually published by the verified official calendar at integration time. An arbitrary first week or currently displayed month is not a completed schedule when the source exposes more dates. Step 9 must report the inclusive date range, number of covered days, uncovered dates and overlaps; a major park with an avoidably truncated calendar is blocked from publication.
- Audit global founders, operators and manufacturers used by the park, but do not rewrite a shared reference casually: any change that would affect other parks requires an explicitly cross-park, fact-checked scope.
- A data-only completion run does not require a repository branch, release bump or pull request. Use the repository delivery workflow only when the user also requests documentation or code changes, as in any other implementation task.

## Backend rules

- Respect clean architecture boundaries.
- Keep pure business logic and pure domain-calculated data in `API/AmusementPark.Core` entities, value objects, or domain services. Application, WebAPI, Infrastructure and frontend layers may collect facts, orchestrate use cases, persist data, map DTOs, or display results, but must not own business rules that belong to the domain.
- Keep domain logic out of controllers.
- Keep infrastructure details out of Core and Application.
- Use application services, handlers, ports, and abstractions for orchestration.
- Do not inject infrastructure concerns directly into WebAPI controllers when an application abstraction exists.
- Do not weaken authentication, authorization, validation, rate limiting, security headers, error handling, or audit behavior.
- Preserve nullable reference type correctness.
- Avoid large service classes; split responsibilities when necessary.
- Prefer explicit contracts and small focused methods.
- Use explicit C# types. Do not use `var`.
- Always use braces `{ }`, even for one-line blocks.
- Add or update xUnit tests for behavior changes and edge cases.
- Keep test project structure aligned with the implementation project structure.

## Frontend rules

- Respect the existing Angular architecture.
- Do not inject concrete API services directly into facades when a port abstraction exists.
- Keep components focused on UI.
- Put orchestration in facades/services.
- Keep mapping logic out of templates.
- Reuse existing shared components where relevant.
- Treat responsive behavior as a mandatory acceptance criterion for every UI change across public, account, authentication and administration screens, not as a follow-up polish step.
- At every supported mobile viewport, the document must never overflow horizontally; text, media, tables, controls and navigation must remain inside the viewport and reflow without being clipped or compressed into unreadably narrow columns.
- Fixed or sticky UI, including mobile navigation, must not hide actionable content. Long localized labels and dynamic values must wrap or reflow safely without forcing the page width.
- Add or update focused responsive regression tests for layout changes and validate representative mobile, tablet and desktop breakpoints before merging.
- Preserve route localization, SEO metadata, canonical URLs, hreflang, robots/noindex, Open Graph, and SSR behavior.
- When creating a deep public page, update the visible public breadcrumb/navigation trail and the BreadcrumbList JSON-LD with contextual, localized labels and clickable parent links. Do not leave generic labels when entity names are available.
- Public-facing copy must use a consistent informal tone in every supported language. In French, use tutoiement instead of vouvoiement for public, auth, account, SEO and sharing texts.
- Localized copy, SEO metadata, JSON-LD labels, release notes, and admin-visible labels must use proper accents, diacritics, punctuation, and language-specific characters. Do not leave ASCII transliterations such as `Oeff`, `fuer`, `piu`, `mas`, `publica`, `parkow`, or French text without accents unless the word is intentionally technical, a route segment, an identifier, or a product name.
- Add or update tests for facades, mappers, guards, interceptors, ports, and edge cases.
- Do not introduce heavy dependencies without explicit justification.
- Do not move admin-only code into the public initial bundle.

## SEO and SSR rules

- Public pages must emit correct localized metadata.
- A French route must not emit English Open Graph locale metadata.
- Canonical URLs must be stable and match the current localized public route.
- Admin, account, auth, technical, and error routes must not become indexable accidentally.
- Do not declare hreflang alternates for pages that are not really served.
- JSON-LD must be based on reliable data only. Do not invent structured data fields.
- SSR must return useful initial HTML for important public pages.
- A missing public entity should not produce a false indexable 200 response.

## Security rules

- Mutating endpoints must not become public unless explicitly intended.
- Keep CORS restricted to approved origins.
- Keep production hosts, forwarded headers, proxy behavior, and security headers strict.
- Do not commit secrets, tokens, passwords, SMTP credentials, JWT secrets, provider keys, or production environment values.
- Do not weaken rate limiting on authentication, registration, password reset, refresh, or admin actions.
- Production errors must not expose internal exception details.
- Use trace/correlation identifiers when relevant.
- Admin-sensitive actions should be auditable when the existing architecture supports it.

## Backend commands

Run from the repository root unless noted otherwise.

```bash
dotnet restore AmusementPark.sln
dotnet build AmusementPark.sln --configuration Release --no-restore
dotnet test AmusementPark.sln --configuration Release --no-build
```

If the solution name or paths differ, inspect the repository and use the existing solution and test project structure.

## Frontend commands

Run from `FRONT/AmusementPark`.

```bash
npm ci
npm run test:ci
npm run architecture:facade-ports
npm run build -- --configuration production
```

If a script does not exist, inspect `package.json`, use the closest existing script, and mention the difference in the PR summary.

## Pull request expectations

Every PR must include:

- Clear title.
- PR descriptions must be written in French.
- Short summary of the change.
- Why the change was needed.
- Tests run.
- Risk areas.
- Files intentionally deleted, if any.
- Any known limitation or follow-up task.

Before merging every PR:

- Wait for all required CI checks to complete and fix relevant failures.
- Inspect top-level comments, reviews, and unresolved review threads.
- Address every relevant and actionable comment, rerun the appropriate checks, and update the PR before merging.
- Do not implement irrelevant, outdated, duplicate, or behavior-regressing feedback blindly; document why it is not applied when a response is useful.
- Merge only when the PR is ready, required checks are green, no relevant actionable review feedback remains, and any required mobile physical acceptance has been explicitly recorded.

Do not open a PR that contains broad formatting churn, unrelated renames, unrelated dependency updates, or unrelated refactors.

## Definition of done

A task is done only when:

- The requested behavior is implemented.
- The diff is small and focused.
- Architecture boundaries are preserved.
- Relevant tests are added or updated.
- Relevant backend and/or frontend commands pass, or failures are clearly explained.
- The PR summary is complete.
- Deleted files are explicitly listed.
- The ready-for-review PR has been checked for relevant comments, merged into `master`, and its deployment has completed successfully when deployment is part of the repository workflow.

## Review guidelines

When reviewing a PR, focus on:

- Architecture boundary violations.
- Missing tests or weak test coverage.
- Broken SSR or SEO behavior.
- Public/admin route exposure mistakes.
- Authentication, authorization, validation, and rate limiting regressions.
- i18n and locale mistakes.
- Silent breaking changes in API contracts.
- Unexpected file deletions.
- Overly large or unfocused diffs.
- Performance regressions on public pages.
- Responsive layout regressions on public, account, authentication or administration screens, especially horizontal viewport overflow, clipped content, unreadably compressed columns and content hidden by fixed navigation.

## Codex task style

Prefer prompts structured as:

```text
Goal:
Describe the exact desired outcome.

Context:
List relevant files, bug reports, logs, screenshots, roadmap items, or previous decisions.

Constraints:
- Keep the PR small and focused.
- Respect the current architecture.
- Add or update tests.
- Do not refactor unrelated code.
- List deleted files in the PR summary.

Done when:
- The behavior is fixed.
- Relevant tests pass.
- The PR summary explains changes, tests, risks, and deleted files.
```

## Forbidden task shapes

Avoid prompts such as:

- "Refactor the whole project."
- "Clean everything."
- "Implement the entire roadmap."
- "Fix all warnings everywhere."
- "Rewrite the frontend architecture."
- "Modernize the backend." 

Instead, split work into small PRs, such as:

- Fix one SEO metadata bug.
- Add tests for one facade.
- Secure one endpoint group.
- Split one oversized class.
- Improve one admin responsive screen.
- Add one missing CI check.

## Futur discovery roadmap — scoped implementation contract

- For work on PARKLINKS (C01), Effet papillon (C02), DoppelPark (C03), Train sans rails (C07), or their shared discovery/sharing infrastructure, read `futur/README.md`, `futur/00-regles-codex.md`, the common technical, dissemination, acceptance and delivery documents, and the selected concept specification before changing application code.
- Before each concept implementation, give the owner an exhaustive functional and technical description following `futur/00-regles-codex.md` and record it in that concept's delivery dossier. Inspect the current repository and distinguish observed facts, proposed decisions and unverified assumptions.
- Implement only one concept at a time. The recommended order is C02, C01, C03, C07. Do not start the next concept until the previous one is merged, successfully deployed, activated for its intended audience and evidenced as VERIFIED by production acceptance checks. A merge, a running deployment or a disabled feature flag is not sufficient. Stop after the requested concept; do not automatically implement the rest of the roadmap.
- Anticipate later concepts only through minimal contracts or components actually used and tested by the current concept. Do not implement later features behind flags or create speculative runtime infrastructure.
- These features and their dissemination must never depend on LLM APIs, local generative models, embeddings or runtime AI translation/generation. Codex development/review is not a product dependency. Do not introduce paid services, subscriptions or infrastructure increases without a new explicit instruction; use the documented no-cost fallbacks instead.
- Content preparation/export is not authorization to publish. Keep new network/account/concept publication policies disabled until explicitly authorized; reuse the existing social publishing services and preserve the separate park-data publication rules above. Never publish to real social accounts from CI tests.
- Treat a change limited to this future backlog and its execution rules as a backlog-only documentation update under the existing release-version exemption. The roadmap itself does not authorize application implementation, data changes or social publication.
