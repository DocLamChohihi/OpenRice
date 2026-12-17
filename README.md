# Rise 6.9.95 but... OpenSource

<p align="center">
  <img src="./img/norise.png" alt="2" width="25%">
</p>
<p align="center">
  <img src="./img/deobf.jpg" alt="1" width="20%" />
  <img src="./img/deobf2.jpg" alt="2" width="20%" />
  <img src="./img/deobf3.jpg" alt="3" width="20%" />
  <img src="./img/heavy.jpg" alt="4" width="20%" />
</p>

Join Discord：https://discord.gg/TH6jM8CY3h

the full readable Rise 6.9.5 source, carrying the complete readable Rise 6.9.95
feature port. the 6.9.5 package tree, clean names and APIs are kept as the
baseline, and the 6.9.95 modules, modes, events, camera logic and client
changes are ported into it. this is a clean reconstruction on the 6.9.5
architecture, not a dump of the obfuscated 6.9.95 target: its native/anti-crack
runtime is intentionally excluded. the audit, coverage and provenance are in
[PORTING-6.9.95.md](PORTING-6.9.95.md); the decompiled reference and bytecode
evidence are kept in a separate offline archive and are not part of this
repository.

## 6.9.95 in 6.9.5

- **new player module:** `AutoBlockIn`
- **new flight modes:** `Rewound Fly`, `Prediction Test`, `Watchdog Boat`
- **new phase / anti-void / scaffold modes:** `NCP`, `Rewound Jump`, `Rewound Tower`
- **ported module changes:** Disabler, Flight defaults, Breaker, ThrowableAura, Manager/InventoryManager, BPSCounter, WatchdogWater118, Scaffold
- **support code:** teleport trackers, rewound flight/jump state, watchdog boat flight, NCP phase
- **failed-method triage:** all 24 primary decompilation failures are resolved at port level — 20 need no feature change, Scaffold `m(PreUpdateEvent)` is ported, and 3 target-only anti-crack/security methods are intentionally excluded. no module or mode is blocked by a failed method. details: the offline failed-method triage report.

the old package layout and build workflow stay the same.

## requirements

- JDK 21 or newer
- highiq

## modify

full offline, deobf, rename, fix, patch auth, add toggle and more.... all still here, now with the 6.9.95 feature port on top.

## build

```
./gradlew clientJar
```

output: `build/dist/rise-client.jar`

## runnnnnnnnnn

```
./gradlew run
```

or directly (run `./gradlew gameDir` once first):

```
java -Drise.gameDir=run -Djava.library.path=run/natives \
     -cp build/dist/rise-client.jar:libs/libraries.jar Start
```

## IntelliJ IDEA

1. open the project folder, wait for the gradle sync.
2. set the project SDK to JDK 21+.
3. select the **Rise Client** run configuration (committed in `.run/`) and hit run.

## system properties

all default to off.

| property | effect |
|---|---|
| `-Drise.auth.username=<name>` | username for the auth entry point |
| `-Drise.auth.autologin=true` | skip the login screen |
| `-Drise.gameDir=<path>` | game directory |
| `-Drise.protection.anticrack=true` | anti-crack environment scan |
| `-Drise.net.remotescripts=true` | remote script/config download |
| `-Drise.net.altservice=true` | alt-account service |
| `-Drise.net.versioncheck=true` | update gate on the login screen |

## join us

> this source code was generated via decompilation and may contain minor behavioral discrepancies or bugs. Although we have worked hard to fix them, 100% accuracy cannot be guaranteed.
>
> this repo keeps the full 6.9.5 source as the readable baseline and ports the 6.9.95 feature set into it. all 146 registered modules have a disposition (135 unchanged, 11 changed and ported), the six new modes and `AutoBlockIn` are implemented, and the 24 primary decompilation failures have per-method decisions. the target's native/anti-crack runtime and three target-only security methods are intentionally excluded. details are in the offline failed-method triage report and [PORTING-6.9.95.md](PORTING-6.9.95.md).
>
> Contributions and bug reports are welcome—please feel free to open an **Issue** or submit a **PR**!

## thx

- **original obfuscated client:** RiseClient 6.9.5
- **6.9.95 reference client:** RiseClient 6.9.95
- **6.9.95 feature port:** merged into the 6.9.5 tree
- **some deobfuscation, symbol recovery:** completed by Claude™ and Codex™ under human supervision (billionaires should be covering my token costs)
- **devirtualization, flowdeobf, deobf tool:** anonymous™
- **Java Deobfuscator**
- **Recaf**
- **[VMProtect](https://vmpsoft.com/)** (demutation and devirtualization??!?!?!)
- **custom java obfuscator** (copied from zkm???)
- **RiseJDK-22.0.2** (ruthlessly modified)
- **Rise-vm😂** (funny)
- **[ViaVersionMCP/ViaMCP](https://github.com/ViaVersionMCP/ViaMCP)** — Licensed under GNU General Public License v3.0 / relevant open-source license
- **[NoHackClient](https://github.com/NoHackClient/)** - Credits for Rise 6.9.5 source <3 <3 <3

## legal & disclaimers

- **Minecraft Trademarks:** *Minecraft* is a trademark of Mojang Studios / Microsoft Corporation.
- **Affiliation:** This project is an independent community development and is **NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.**
- **Assets & Code:** No proprietary Minecraft assets or un-obfuscated original Mojang source code are distributed directly within this repository. (All game assets belong to their respective owners).
