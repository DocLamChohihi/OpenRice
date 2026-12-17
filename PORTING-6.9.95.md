# Rise 6.9.95 porting report

Checkpoint: **2026-12-17**

> **Evidence archive:** the raw 6.9.95 source packages, custom-Vineflower
> output, semantic mapping tables and audit reports are kept in a local
> archive and are **not** part of this repository. This report is the
> in-repo summary; report/mapping file names below refer to that offline
> archive.

## Current state

- Working project: this repository (the readable port lives at the repo root)
- Base: upstream Rise 6.9.5 source (kept outside this repository, untouched)
- The working project started as a byte-for-byte copy of the 6.9.5 source
  (1,307 `.java` files); the 6.9.95 deltas already merged are listed under
  "Ported so far".
- Version is now **6.9.95** in `build.gradle`, the client title, the version
  tracker JSON, the click-GUI/interface version labels, the login-screen
  version string and the release-workflow default.
- Final clean build verified on 2026-12-17 after the readable port, version
  bump, repository cleanup, Java 21 networking fix and crash-audit hardening:

  ```bash
  env -u JAVA_HOME ./gradlew clean compileJava clientJar --console=plain
  ```

  Output: `build/dist/rise-client.jar` (85,813,355 bytes, SHA-256
  `266ea1a9f30b32b5e08bac021bc45de8436e189c90cfbd7663b3835eabc67400`),
  a 6.9.95 versioned build containing the ported modules/modes.
- Crash audit (2026-12-17): a static scan of the UI, account/auth and file-loading
  paths found several concrete crash classes. Missing Microsoft OAuth credentials are now
  reported on the Add Microsoft screen instead of throwing during screen init;
  failed token/refresh exchanges return an empty `LoginData`; malformed
  accounts/config JSON is logged and rejected without escaping the loader;
  numeric setting fields ignore unfinished input such as `.` or `..`; and
  background account additions and post-login screen switches are scheduled onto
  the Minecraft thread, as are background updates to the ScriptScreen config
  lists. The dev launcher now passes username `Rise` with its
  offline UUID instead of a null UUID, which removes the profile used by the
  online-mode join NPE. These are static fixes plus small harness checks, not a
  claim that every UI path was exercised in a live window.
- Networking fix: bundled Netty 4.0.23 epoll cannot access direct-buffer
  addresses on Java 9+, so a source-level shadow of
  `io.netty.channel.epoll.Epoll` reports epoll unavailable and lets Minecraft's
  networking fall back to NIO. The fixed class is first on the classpath and in
  the final client jar; no JVM `--add-opens` flags are required.
- Public-repository cleanup: the OAuth client credentials and personal
  paths/usernames were removed from the source, Microsoft login reads its
  credentials from `RISE_MICROSOFT_CLIENT_ID` / `RISE_MICROSOFT_CLIENT_SECRET`
  (or the `rise.microsoft.clientId` / `rise.microsoft.clientSecret` system
  properties), the raw decompiler evidence was moved to an offline archive, and
  the Gradle project was flattened to the repository root.
- OAuth security note: the legacy browser flow still puts the supplied
  `client_secret` in the copied authorize URL as well as in the token exchange.
  Treat that URL as sensitive, and rotate any credentials that may have been
  exposed in older builds.
- Failed-method triage completed on 2026-12-17: 20 of the 24 primary
  decompilation failures need no feature change (12 behaviourally unchanged
  gameplay bodies and 8 base-equivalent infrastructure/auth/UI/replay/minecraft
  methods), Scaffold `m(PreUpdateEvent)` was the one changed method and is
  ported, and three target-only anti-crack/security methods are intentionally
  excluded. The historical decompiler outcome remains
  **0 complete / 12 partial / 12 failed**. No module or mode is blocked by a
  failed method. See the offline failed-method triage report.
- 6.9.95 reference archive (offline, not part of this repository):
  - 4,137 classes decompiled with deobf-tools custom Vineflower 1.12.0+deobf
    (not CFR).
  - Exact input/output jars, hashes, logs, mappings, and port status tables are
    in that archive.
  - Mode mapping proposal and report: `mode-mapping-proposal.tsv` and
    `mode-mapping-report.md` (243 exact, 34 likely, 6 unmapped rows).
  - Fallback decompilation of the 24 failed primary methods:
    `fallback-report.md`. Result was **0 recovered, 12 partial, 12 failed
    across 24 methods in 13 distinct classes**. The port triage of those 24
    methods is in the offline failed-method triage report. Fallback
    output is reference-only, not source.
- The original generated package remains in the offline archive. The shipped
  6.9.95 `artifacts/client.jar` was located and hash-verified
  (`b1e860c4…5502b60`, 116,132,180 bytes).

## Reference provenance in brief

The shipped client jar is VM-packed (118 top-level classes plus a 13.6 MB
`rise.vm`). It was not executed. The 4,137-class input used for custom
Vineflower is the source package's extracted/remapped `client-reference.jar`
(SHA-256 `949e5fa3…60416c`); its SHA-256 and the extracted `client-core.jar`
hash are recorded in `provenance.json`. The package's extraction stage was not
independently reproduced here. Decompilation was static only.

## Mapping picture

| group | count | exact 6.9.5 path | same-basename candidate | no candidate |
|---|---:|---:|---:|---:|
| modules | 154 | 113 | 27 | 14 |
| modes | 283 | 0 | 0 | 283 |
| other named classes (Client, events, values, UI, utilities) | 50 | 3 | 40 | 7 |

Also unmapped: **511 `hackclient/*` client classes**, and most member names.
The 283 modes mainly use different class names from 6.9.5; 204 have readable
display names and 79 are obfuscated (`HjMode`, `JpMode`, …). The full row-level
table (`port-class-status.tsv`) is in the offline archive.
Mode mapping has a strong signal in module value labels: e.g. the 6.9.95
"Funcraft Check" field constructs `HoMode`, while 6.9.5's "Funcraft Check" field
constructs `FuncraftCheckAntiBot`.

## Ported so far (incremental)

### Foundation, module and mode changes

- **AutoBlockIn** (new player module): ported to the old semantic API set and
  registered in `ModuleManager` after AutoTool, matching 6.9.95 registration
  order.
- **Manager / InventoryManager**: added `Gui Detection` (default `true`) in the
  6.9.95 value position and gated the nine 6.9.95 `afR` checks. `Delay` and the
  other pre-existing values retain their labels/defaults.
- **Disabler**: removed `MMC Reach`; moved `Watchdog Prediction` after
  `Cancel Transactions` and before `Abilities`; rewrote
  `WatchdogPredictionDisabler` to the 6.9.95 `KqMode` semantics (transaction
  holding on `PacketSendEvent`, 2000 ms Blink call on every sixth tick,
  `WorldChangeEvent` clearing, and flush-on-disable using
  `Resend on Disable`, default `true`).
- **Flight**: `keyBind = 33`; `View Bobbing` default changed from `false` to
  `true`; mode list now includes `Rewound Fly`, `Prediction Test` and
  `Watchdog Boat` in the 6.9.95 order. `Flight` lifecycle otherwise matches.
- **Phase**: added `NCP` between `Normal` and `Watchdog Semi Block`; module
  otherwise matches.
- **AntiVoid**: added `Rewound Jump` between `Position` and `Vulcan`; module
  otherwise matches.
- **Scaffold**: added `RewoundTower` between `NCP` and `Matrix`, plus the
  `isRewoundTowerActive`/`NCPSpeed` guard changes. The 6.9.95 string-table
  entry for this slot decodes to `"Rewound Tower"`, so the readable class and
  label are no longer provisional. The previously failed `m(PreUpdateEvent)` is also
  ported with four deltas: the Watchdog moving-away guard (string-table index
  153 resolves to `"Watchdog"`), the `updateStartY`/`findStartY` replacement,
  post-place cleanup, and the placement-before-random-rotation branch.
- **Breaker**: full semantic port of the 6.9.95 changes:
  - removed `Surroundings` and `Surrounding Layers`; `Show Best Stand
    Position` is hidden while Through Walls is enabled (visible when Through
    Walls is off);
  - Through Walls off uses the best-candidate path, on performs the bed scan;
    removed the old Full-mode branch and layer cap;
  - ported empty-surrounding scan using the original bed position, updated
    eye/AABB reach checks, new out-of-range target range and
    keep-break-progress handling with C07 digging-target tracking, cached
    AABB-based rotation point, Instant mode reach guard, and revalidation/
    stand-position conditions;
  - corrected the old decompiler-alias bug where the empty-surrounding
    fallback compared a variable with itself.
- **WatchdogWater118LongJump**: ported the 6.9.95 switch-fallthrough fix (case
  1 is now a no-op; cases 7 and 8 each set Y = 0.03 and break; only case 11
  adds 0.01).
- **BPSCounter**: ported the 6.9.95 listener/state change: `PostStrafeEvent`
  became `PostMotionEvent` at priority `-1`; the speed calc now has a
  same-player guard, initializes/resets to `"0.0"`, and resets on
  `WorldChangeEvent` and `onEnable`. The 6.9.95 listener also reads the `aje`
  frozen-camera frame; that service is now ported as `FrozenCamera`, so both
  the normal and frozen-camera paths are present (see below).

### Six new modes (all implemented and registered)

| mode | implementation | notes |
|---|---|---|
| Flight `Rewound Fly` | `movement/flight/RewoundFlyFlight.java` | ported |
| Flight `Prediction Test` | `movement/flight/PredictionTestFlight.java` | ported, including the 6.9.95 camera prediction |
| Flight `Watchdog Boat` | `movement/flight/WatchdogBoatFlight.java` | ported |
| Phase `NCP` | `movement/phase/NCPPhase.java` | ported |
| AntiVoid `Rewound Jump` | `player/antivoid/RewoundJumpAntiVoid.java` | ported; uses existing last-ground-Y fields |
| Scaffold `Rewound Tower` | `player/scaffold/tower/RewoundTower.java` | label recovered as `"Rewound Tower"` from the 6.9.95 string table |

All six compile, are wired into their owners, and are present in the built jar
(`PredictionTestFlight`, `RewoundFlyFlight`, `WatchdogBoatFlight`, `NCPPhase`,
`RewoundJumpAntiVoid`, `RewoundTower`, plus nested state classes).

The Prediction Test mode ports the state machine, teleport tracker, early
confirm/ack path, timers, rotation lock and tracker-driven state math. It also
now ports the 6.9.95 camera prediction: the `aje` service
(`util/camera/FrozenCamera.java`), `dz` mouse-look cancellation
(`newevent/impl/input/MouseLookEvent.java`), the `hB`-equivalent frozen-view
update, and the renderer position override through `FrozenEntityRenderer` and
`FrozenMouseHelper`. `Hide Flight` is implemented at source level and
`BPSCounter` uses the same service for its frozen-camera frame. This path is
compile-verified and statically compared, with a local pure-state harness for
`FrozenCamera`; it has not been observed in a live graphical client or against a
server. See the offline camera/frozen-view port report.

## Audit and parity outcome

The body audit is recorded in the offline `mode-body-audit.md`. Summary:

- **Non-module API audit:** the 50 named non-module classes and the directly
  coupled managers/helpers were compared. The only feature-relevant schema
  delta is the `PreMotionEvent` forced-position boolean, now ported; the only
  new source-visible event is the cancellable mouse-look event `dz`, also
  ported. `Client`/`ConfigManager`/`CommandUsageTracker`/GUI/value/language/
  instance/vector schemas otherwise match, and the Via default target version
  (47) and the five overridden GameSettings values are unchanged. Security/
  native additions are anti-tamper work, not ported module features. Details
  are in the offline non-module audit.
- **Failed-method triage:** all 24 primary decompilation failures have a port
  decision. 20 need no feature change (the 12 unchanged gameplay bodies — the
  eight KillAura methods and four mode methods — plus 8 base-equivalent
  Minecraft/UI/auth/replay methods), Scaffold `m(PreUpdateEvent)` is the one
  changed method and was ported, and three target-only anti-crack/security
  methods (`zq.<clinit>`, `zq.p(String,String)`, `protection.b.<init>`) are
  intentionally excluded. Base equivalents remain. Details are in the offline
  failed-method triage report.
- **19** label-confirmed, structurally rewritten mode pairs were body-audited in
  the initial cohort: **15 unchanged**, **4 blocked** at that point by failed
  primary decompilation. The four blocked pairs (`JpMode`, `BloxdMode`,
  `Grim2Mode`, `GrimReduceMode`) were later resolved as behaviourally
  unchanged by the failed-method triage. Two additional targeted pairs (`KqMode` and
  `WatchdogWater118Mode`) were proven semantically changed and ported. This is
  the initial cohort, not the final coverage total.
- Ported semantic changes: `KqMode` -> `WatchdogPredictionDisabler`, the
  `WatchdogWater118LongJump` switch fix, and the failed-method change
  `Scaffold.m(PreUpdateEvent)`.
- Priority-module/config sweep found two additional deltas beyond the six new
  modes: Flight `View Bobbing` default and the Disabler value order. Both are
  ported. Of the 146 registered module classes, 145 have a 6.9.5 counterpart
  (136 via TSV candidates and 9 positional renames); `AutoBlockIn` is new.
  Values were compared for 142 of the 145 (`KillAura`, `Client Spoofer` and
  `Scaffold` have encrypted/non-literal labels); annotation metadata was
  compared for all 145 and found only Flight `keyBind = 33`, already ported.
  This config/value pass is not proof of complete feature parity; final body
  coverage is reported below.
- Continuation body sweep checked the remaining high-impact combat/ghost and
  movement/player owners plus a numeric-literal audit of mapped modules. The
  behavioral deltas found were `BPSCounter` (event/guards/reset, now ported)
  and, in a later targeted re-check, `ThrowableAura` (raycast-hit return
  condition, ported; see below). No behavioral delta was identified in the
  inspected bodies of `Speed`, `LongJump`, `Velocity`, `Client Spoofer`,
  `Module2DESP`, `Animations`, `Chat`, `GhostHand`, `TeleportAura`,
  `TickBase`, `Sprint`, `AutoStuck`, or the other modules whose numeric
  differences resolve to switch maps, local extraction, helper inlining, or
  char/float literal rendering. `KillAura`'s failed `PreUpdateEvent` still
  contains the old Scaffold/Breaker/InventoryManager/OldInventoryManager/
  ChestStealer gates (confirmed in the CFR partial and bytecode), so no gate
  was dropped. The eight KillAura failed methods were subsequently triaged:
  all are behaviourally unchanged, and the base bodies are retained. The one
  changed failed method was `Scaffold.m(PreUpdateEvent)`, now ported.
- The later ThrowableAura re-check corrected an earlier "no delta" result:
  6.9.95's `b(KillAura)` returns `true` when the KillAura range raycast hits
  the current aura target, while the 6.9.5 `isAuraTargetInRange` returned
  `true ^ true` (i.e. `false`). The working copy now returns `true`, so
  `shouldClearAuraTarget` temporarily clears and restores the KillAura target
  as in 6.9.95. The target filters, throw-delay handling, auto-switch and
  prediction math matched. Also rechecked with no further delta: `Nuker`,
  `FastBreak`, AntiVoid `Rewound Jump`, `ResourcePackSpoof`, `Translator`,
  `Module2DESP`, `Animations`, and `JumpCircles`.
- `Test` is not a diagnostic gap after all: the 6.9.95 class and the 6.9.5 base
  both have the same five methods (including the Bezier/path debug helpers,
  packet/world introspection and `run()` rotation-delta logging) and the same
  77 fields. The target keeps the placeholder listeners and debug values; only
  obfuscated names and the `run()` control-flow layout differ. The base body is
  therefore kept unchanged.
- Final coverage pass: the remaining 15 module bodies below the 0.95
  structural-similarity threshold were read and diffed, with no live delta.
  All 146 distinct registered modules now have an explicit outcome: 68 manual
  body reads (67 mapped modules plus new `AutoBlockIn`) and 78
  structural-only module files. All 60 low-similarity or new mode bodies were
  read manually (54 mapped pairs: 52 unchanged, 2 ported, 0 blocked; 6 new
  modes: all ported). The remaining 221 mapped modes have similarity at least
  0.96 and are structural-only (140 at 1.000, 81 in the 0.96-0.999 band), not
  line-by-line verified.
- The two encrypted-constant caveats are closed. The Scaffold slot label is
  decoded from the 6.9.95 string table as `"Rewound Tower"`, and `WgMode`'s
  opaque `field_fe306c6182dd` expression statically evaluates to `1`, matching
  the base `PlayerUtil.ay(1)` guard. Details are in the body-audit report.

## Exclusions and verification limits

The 24 failed primary methods no longer block the port; the historical
decompiler result remains 0 complete / 12 partial / 12 failed across 24 methods
in 13 classes. No known 6.9.95 Java gameplay/feature delta is left unported;
the items below are intentional exclusions, raw-reference limits and
verification limits:

1. **Raw-reference naming (not used as the readable port).** The raw 6.9.95
   reference still has 511 unnamed internal client classes, 79 obfuscated mode
   names, mostly obfuscated members, encrypted strings and flattened control
   flow, and is not a compile-ready project. The deliverable avoids that by
   keeping the clean 6.9.5 structure, names and APIs; the raw reference is
   evidence only.
2. **Target anti-crack/security layer and native/VM runtime.** The foundation
   audit counted 362 source-visible native method declarations across 29 classes, 30
   `registerNativesForClass` calls (IDs 0-29), and 30 mandatory
   `Hidden0.special_clinit_*` calls with no `Hidden0`; the package did not
   restore native implementations and the shipped client jar's VM path was not
   unpacked. This native/anti-tamper layer is intentionally unported. The three
   excluded failed methods (`zq.<clinit>`, `zq.p(String,String)`,
   `protection.b.<init>`) belong to it. `GrimMode` remains an opaque behavior
   risk. Base 6.9.5 auth/protection code is inherited unchanged, with its
   existing default-off toggles; no target anti-crack code was added and no
   base protection code was removed.
3. **API and layout drift (raw reference only).** The reference moved modules
   between categories and has 437 mapped module+mode classes against the base's
   493 `module/impl` files. The readable port keeps the 6.9.5 layout and uses
   compatibility shims for every target API the ported classes need, so the
   source tree compiles as a unit.
4. **Coverage and verification limits.** Every registered module class has an
   explicit outcome: 135 no identified delta, 11 changed and ported, 0 blocked,
   0 diagnostic-only gaps (`Test` was reclassified after method/field parity
   was verified). The 78 structural-only module files and 221 structural-only
   mode bodies (140 at 1.000, 81 in the 0.96-0.999 band) are similarity-audited
   rather than line-by-line reviewed, three target-only anti-crack/security
   methods are intentionally excluded, and the raw reference itself does not
   compile. The port's `Wf`/`Wg` labels and constants are now resolved.
5. **Camera path validation.** The frozen camera, mouse-look cancellation and
   renderer override now compile and the pure `FrozenCamera` state transitions
   pass a local harness, but the render hook, Hide Flight and NCP forced-position
   bridge have not been exercised in a live window/server. The old renderer
   also remains registered as a resource-reload listener alongside its
   replacement, and the hook runs before the optional OptiFine shader pre-hook
   where 6.9.95 runs after it. These are verification/integration limits, not
   known feature omissions.

## Approach used

The deliverable is a **readable, compilable 6.9.95 client built on the 6.9.5
open-source architecture**, not the raw 6.9.95 decompiler dump. The 6.9.5
package tree, class names, readable member names and open-source patches are
kept; every 6.9.95 module, mode, event, camera, manager and client change found
in the reference is ported into that tree. The original VM/native anti-crack
runtime is deliberately not reconstructed or activated, and the shipped target
jar was never executed.

1. **Translation layer (done).** The 50 named non-module classes and the 283
   modes were mapped against the 6.9.5 tree by labels, class shape and body
   similarity. The target API names needed by active ported classes are
   resolved through the 6.9.5 APIs and a small set of compatibility shims
   (`compat/`, `util/camera/`, event bridges), so the tree compiles as a unit.
2. **Foundation (done).** `Client`, `Module`, `ModuleManager`, `Mode`, the value
   classes and the event system were compared. The feature-relevant changes are
   the `PreMotionEvent` forced-position flag and the new cancellable mouse-look
   event, both ported; the remaining security/native additions are excluded.
3. **Modules and modes (done).** All 146 registered modules have an explicit
   outcome (135 no identified delta, 11 changed and ported); the six new modes
   and `AutoBlockIn` are implemented and registered in 6.9.95 order. The new
   Scaffold slot is `RewoundTower` with the recovered label `"Rewound Tower"`.
4. **Gaps resolved where possible.** The 24 primary decompilation failures have
   port decisions in the offline failed-method triage report. Twenty need
   no feature change, `Scaffold.m(PreUpdateEvent)` is ported, `Test` is
   confirmed to have the same action set as the base, and three target-only
   anti-crack/security methods are intentionally excluded rather than copied
   into the source.
5. **Verification (done to the limits of static work).** `compileJava` and
   `clientJar` both pass on JDK 21. The jar was inspected for all new ported
   classes and the version bump. The tree has not been smoke-run in a live
   window/server here, and the statically unresolved native layer remains a
   documented exclusion rather than a claim of runtime equivalence.

## Offline evidence reports (not part of this repository)

- **Mode mapping (done):** `mode-mapping-proposal.tsv` and
  `mode-mapping-report.md`, covering all 283 6.9.95 mode classes.
- **Fallback decompilation (done):** `fallback-report.md`; 0 recovered,
  12 partial, 12 failed across 24 methods; reference-only, not used as source.
- **Failed-method triage (done):** `failed-method-triage.md`; all 24 methods
  have a port decision, no module or mode remains blocked, and the historical
  decompiler result is unchanged.
- **Body and priority-module audit:** `mode-body-audit.md`; includes the
  146-row registered-module coverage matrix and the 60-row low-similarity/new
  mode coverage table.
- **Foundation audit:** `foundation-audit.md`; 511 unmapped classes triaged,
  with the native/security risk notes and audit caveats.
- **Non-module API audit:** `non-module-audit.md`.
- **Camera/frozen-view port:** `camera-frozen-view-port.md`.
