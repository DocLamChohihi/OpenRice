# Rise 6.9.95 but... OpenSource

<p align="center">
  <img src="./img/norise.png" alt="no rise, only source" width="25%">
</p>
<p align="center">
  <img src="./img/deobf.jpg" alt="one does not simply decompile" width="20%" />
  <img src="./img/deobf2.jpg" alt="the decompiler had other plans" width="20%" />
  <img src="./img/deobf3.jpg" alt="trust the plan" width="20%" />
  <img src="./img/heavy.jpg" alt="heavy breathing" width="20%" />
</p>

<p align="center">
  <em>You asked for the 6.9.95 source. The decompiler asked for a priest. We compromised.</em>
</p>

Join Discord: https://discord.gg/TH6jM8CY3h

## what is this?

The full readable Rise 6.9.5 source tree, with the 6.9.95 feature set merged into it.
The 6.9.5 package layout, class names and APIs stay as the baseline; the 6.9.95
modules, modes, events, camera logic and client changes are ported on top of that
architecture.

This is a **clean reconstruction on the 6.9.5 architecture**, not a raw decompiler
dump of the 6.9.95 target. The target's VM/native/anti-crack runtime is intentionally
excluded, as are three target-only security methods. The supplied 6.9.95 jars were
only ever inspected statically — nobody ran the unreadable thing and hoped for the
best. The raw decompilation trees and audit reports live in a separate offline
archive and are **not** part of this repository.

Full audit, coverage and provenance: [PORTING-6.9.95.md](PORTING-6.9.95.md).

## what's new in 6.9.95

- **new player module:** `AutoBlockIn`
- **new flight modes:** `Rewound Fly`, `Prediction Test`, `Watchdog Boat`
- **new phase / anti-void / scaffold modes:** `NCP`, `Rewound Jump`, `Rewound Tower`
- **ported module changes:** Disabler, Flight defaults, Breaker, ThrowableAura,
  Manager/InventoryManager, BPSCounter, WatchdogWater118, Scaffold
- **support code:** teleport trackers, rewound flight/jump state, watchdog boat
  flight, NCP phase
- **failed-method triage:** all 24 primary decompilation failures are accounted
  for at port level — 20 needed no feature change, Scaffold `m(PreUpdateEvent)`
  was ported, and 3 target-only anti-crack/security methods are intentionally
  excluded. No module or mode is blocked by a failed method.

The old package layout and build workflow stay the same. The old Netty bug, however,
had to go.

## requirements

- JDK 21 or newer (the bundled Netty is from 2014 and has opinions)
- "highiq" — optional, but strongly recommended
- a few GB of free disk space for game assets and build output
- network access on the first build (Gradle downloads Lombok and the verified 1.8.9 client jar)

## build

```bash
./gradlew clientJar
```

Output: `build/dist/rise-client.jar`.

The build verifies and extracts the official 1.8.9 client jar. If you already have
that jar, save a download with `-PminecraftJar=<path-to-1.8.9-client.jar>`. If you
have an existing 1.8.9 `.minecraft`, you can point the game-directory tasks at it
with `-PminecraftDir=<path>`.

Want a ready-to-drop launcher folder?

```bash
./gradlew launcherVersion
```

That produces `build/launcher/Rise/Rise.jar` and `Rise.json`. Put the `Rise` folder
in your launcher's `versions/` directory and select it.

## run

```bash
./gradlew run
```

The task provisions `run/` with 1.8.9 assets and natives, then launches the client.
The development session defaults to username `Rise` with a valid offline UUID, so
offline-mode servers work immediately. Online-mode servers still need a real account:
log one in through **Alts** (or pass `--username`/`--uuid` yourself); the default dev
session only ever has an access token of `0`.
If you prefer to summon Java by hand:

```bash
./gradlew gameDir          # once: populates run/ with assets + natives
java -Drise.gameDir=run -Djava.library.path=run/natives \
     -cp build/dist/rise-client.jar:libs/libraries.jar Start
```

## servers say "Unable to access address of buffer"?

You are not crazy, and your Java is not too new. The bundled Netty 4.0.23 has an
epoll transport that tries to read direct-buffer addresses, which Java 9+ does not
allow, so every read dies with:

```text
Failed to connect to the server
Internal Exception: java.lang.RuntimeException: Unable to access address of buffer
```

This port fixes it at the source level: `src/main/java/io/netty/channel/epoll/Epoll.java`
shadows Netty's `Epoll` class and reports epoll as unavailable, so Minecraft's own
networking picks the perfectly good NIO transport instead. No `--add-opens`, no
reflection prayers, no Java 8 séance.

Just rebuild (`./gradlew clientJar`) and use the fresh jar. The fix applies to the
Gradle `run` task, the IDEA run configuration and the built client jar. If you build
your own classpath, keep `rise-client.jar` before `libs/libraries.jar`. If you still
see this error, you are launching an old jar or the wrong Netty — check the stack.

## Microsoft account login

The repository does not contain the original client's Microsoft OAuth app secret.
If you want the in-client Microsoft login flow, bring your own Azure app:

- environment variables:

  ```bash
  RISE_MICROSOFT_CLIENT_ID=your-client-id \
  RISE_MICROSOFT_CLIENT_SECRET=your-client-secret \
  ./gradlew run
  ```

  The Gradle `run` task forks a JVM, so these environment variables are inherited
  automatically. Gradle `-D` flags are not forwarded to that forked JVM.
- or system properties (use these for a direct launch or from an IDE):
  `-Drise.microsoft.clientId=...` and `-Drise.microsoft.clientSecret=...`

Without credentials **Add Microsoft** no longer throws; the screen explains what is
missing and offers a **SessionID** shortcut. Saved access tokens, offline/cracked
accounts, and Session ID / refresh-token login (including the public-client fallback)
continue to work without app credentials. An interactive browser sign-in still needs
the Azure credentials above.

> **Security note:** the legacy OAuth implementation still puts your
> `client_secret` in the copied authorize URL as well as in the token exchange.
> Treat that URL like a password and do not paste it into issues or logs. If you
> were using the old hard-coded Rise app credentials, rotate that secret now.

## IntelliJ IDEA

1. Open the repository root and let Gradle sync.
2. Set the project SDK to JDK 21 or newer.
3. Pick the **Rise Client** run configuration (committed in `.run/`) and press the
   green triangle.

The run configuration provisions game assets and `run/` before launching. Its module
name matches `settings.gradle` (`rise-open-source-ideaready.main`).

## system properties

Boolean toggles default to off.

| property | effect |
|---|---|
| `-Drise.auth.username=<name>` | username for the auth entry point |
| `-Drise.auth.autologin=true` | skip the login screen |
| `-Drise.gameDir=<path>` | game directory |
| `-Drise.username=<name>` | initial development username (default `Rise`) |
| `-Drise.uuid=<uuid>` | initial development profile UUID (defaults to the offline UUID for the username) |
| `-Drise.microsoft.clientId=<id>` | Microsoft OAuth client ID (or use the env var) |
| `-Drise.microsoft.clientSecret=<secret>` | Microsoft OAuth client secret (or use the env var) |
| `-Drise.protection.anticrack=true` | anti-crack environment scan |
| `-Drise.net.remotescripts=true` | remote script/config download |
| `-Drise.net.altservice=true` | alt-account service |
| `-Drise.net.versioncheck=true` | update gate on the login screen |

## repository layout

- `src/main/java/` — readable client source, plus the `io.netty.channel.epoll.Epoll`
  NIO fallback
- `libs/minecraft-deobf.jar` — compiled 1.8.9 Minecraft classes needed to compile
  (and package) the client
- `libs/libraries.jar` — bundled third-party dependencies, including vintage Netty
  (it is ~70 MB; GitHub will politely mention its 50 MB soft limit)
- `gradle/` — build helper scripts and source guards
- `.run/`, `.github/` — IDEA run configuration and release workflow
- `PORTING-6.9.95.md` — the porting and audit report

## join us

> This source code was produced by decompilation and reconstruction and may contain
> behavioral quirks or bugs. We fixed the ones we could find and kept notes on the
> rest. 100% accuracy is not guaranteed — the original was not exactly bug-free
> either.
>
> This repo keeps the full 6.9.5 source as the readable baseline and ports the 6.9.95
> feature set into it. All 146 registered modules have a disposition (135 unchanged,
> 11 changed and ported), the six new modes and `AutoBlockIn` are implemented, and
> the 24 primary decompilation failures have per-method decisions. The target's
> native/anti-crack runtime and three target-only security methods are intentionally
> excluded. Details are in [PORTING-6.9.95.md](PORTING-6.9.95.md).
>
> Found a bug? Open an issue. Found a fix? Open a PR. Found a way to monetize it?
> Please don't.

## thx

- **original obfuscated client:** RiseClient 6.9.5
- **6.9.95 reference client:** RiseClient 6.9.95
- **6.9.95 feature port:** merged into the 6.9.5 tree
- **some deobfuscation, symbol recovery:** completed by Claude™ and Codex™ under
  human supervision (billionaires should be covering my token costs)
- **devirtualization, flowdeobf, deobf tool:** anonymous™
- **Java Deobfuscator**
- **Recaf**
- **[VMProtect](https://vmpsoft.com/)** (demutation and devirtualization??!?!?!)
- **custom java obfuscator** (copied from zkm???)
- **RiseJDK-22.0.2** (ruthlessly modified)
- **Rise-vm😂** (funny)
- **[ViaVersionMCP/ViaMCP](https://github.com/ViaVersionMCP/ViaMCP)** — Licensed under
  GNU General Public License v3.0 / relevant open-source license
- **[NoHackClient](https://github.com/NoHackClient/)** — Credits for Rise 6.9.5
  source <3 <3 <3

## legal & disclaimers

- **Minecraft trademarks:** *Minecraft* is a trademark of Mojang Studios / Microsoft
  Corporation.
- **Affiliation:** this is an independent community project. It is **NOT AN OFFICIAL
  MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.**
- **What's in the repo:** this repository includes compiled Minecraft 1.8.9 classes
  (`libs/minecraft-deobf.jar`), third-party libraries (`libs/libraries.jar`), and
  reconstructed client source. It does not include the raw 6.9.95 decompilation trees
  or the offline audit archive. Minecraft assets are downloaded at build/run time and
  belong to their respective owners.
- **Rise:** Rise Client is a third-party closed-source client. This repository is an
  unaffiliated readability reconstruction for research and education. If you are a
  rights holder and want something removed, open an issue.
- **Use:** using a modified client on multiplayer servers can violate server rules
  and possibly the Minecraft EULA. Use common sense; we are not responsible for your
  ban.
