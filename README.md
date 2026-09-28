# Contraband (`contraband`)

A Minecraft 1.20.1 / Forge add-on for [Supplementaries](https://modrinth.com/mod/supplementaries):
newer Supplementaries content, smuggled back into 1.20.1. It starts with the pirates.

Supplementaries and its library [Moonlight](https://modrinth.com/mod/moonlight) are required at
runtime.

## Toolchain

| | |
|---|---|
| Minecraft | 1.20.1 |
| Forge | 47.4.10 |
| Java | 17 (toolchain) |
| ForgeGradle | 6.0.54 (pinned) |
| Gradle | 8.8 (committed wrapper) |
| Mappings | `official` 1.20.1 |
| Mixin | MixinGradle 0.7.38, Mixin AP 0.8.5, MixinExtras 0.3.6 (compile only) |
| Access transformer | `src/main/resources/META-INF/accesstransformer.cfg` |

Matches the rest of `repos/` in this workspace. The Gradle daemon is disabled workspace-wide via
`gradle.properties`.

## Dependencies

| Mod | Version | Source |
|---|---|---|
| Supplementaries | `1.20-3.1.43-forge` | Modrinth Maven |
| Moonlight | `1.20-2.16.35-forge` | Modrinth Maven |

Both are `implementation fg.deobf(...)` dependencies: on the compile classpath and loaded in every dev
run. Versions are Modrinth version numbers set in `gradle.properties` (`supplementaries_version`,
`moonlight_version`). The `mods.toml` floors are those versions (`[1.20-3.1.43,)`, `[1.20-2.16.35,)`,
open-ended: later releases are accepted but untested), and Minecraft is pinned to `[1.20.1]`.

Dev runs also load JEI `15.20.0.112` (BlameJared Maven) and Jade `11.13.2+forge` (Modrinth Maven), the
pack's versions, as `runtimeOnly` dependencies (`jei_version`, `jade_version`). They are not shipped or
required.

Optional: [Quark](https://modrinth.com/mod/quark) and ntrials. Contraband uses some of their content
when they are installed and loads without them.

## Build & run (from repo root, Windows)

```
.\gradlew.bat compileJava --offline
.\gradlew.bat build --offline      # drop --offline when a dependency isn't cached yet
.\gradlew.bat runClient            # dev client
.\gradlew.bat runServer            # dedicated server
.\gradlew.bat runData              # data generators -> src/generated/resources
```

`.\gradlew.bat runClient --dry-run` is a fast configuration-time readiness check.

`build`/`assemble` finalize with `publishToDevEnv`, which copies the built jar into
`../../_dev-env/mods` when that folder exists (no-op otherwise). Add `-x publishToDevEnv` to build
without publishing.

### Java note

If `JAVA_HOME` points at a JDK newer than 17, Gradle 8.8 + ForgeGradle 6 still accept it as the
launcher JVM; the mod itself compiles against the Java 17 toolchain regardless. If ForgeGradle ever
misbehaves on a newer launcher JVM, uncomment the `org.gradle.java.home` line in `gradle.properties`
to pin it to 17.

## Testing alongside other mods (`run/mods_raw` staging)

Drop companion mod jars into `run/mods_raw/` (not `run/mods/`) for in-dev testing. The
`stageRunMods` task scans that folder and builds a local flat Maven repo from it under the
coordinate `local.runmods:<name>:<version>`, **parsed from the filename**, so ForgeGradle can
deobfuscate each jar onto dev mappings. Renaming a staged jar breaks resolution — keep the
filename that produced the coordinate exactly (`<modid>-<version>.jar`).

To stage a companion jar as a compile-time dependency, drop it into `run/mods_raw/` and add a
matching line to the `dependencies` block in `build.gradle`:

```groovy
compileOnly fg.deobf('local.runmods:<modid>:<version>')
```

## Licence note

Supplementaries is under the Supplementaries Team License: personal and private use is open, but
public redistribution of the mod or parts of it is not, and its assets (textures, models, sounds)
need the authors' explicit permission. This repo is `All Rights Reserved`.

The author of Contraband has permission to distribute this add-on and to carry over resources from
the 1.21.1 version of Supplementaries into it. Carried-over resources stay credited to their
original authors, below.

## Credits

Code and resources carried over into Contraband come from **Supplementaries** (1.21.1), Copyright (c) 2025
Supplementaries Team, under the
[Supplementaries Team License](https://github.com/MehVahdJukaar/Supplementaries-Team-License/blob/main/LICENSE.md)
1.5. Source: [GitHub](https://github.com/MehVahdJukaar/Supplementaries) ·
[Modrinth](https://modrinth.com/mod/supplementaries). Credits follow the mod's own `credits.json`:

- **Author:** MehVahdJukaar
- **Artist:** Plantkillable
- **Additional artists:** YaBoiCinn, MythrilBagels, VladimirLemon, Artkek, Nary, Evo
- **Music and sounds:** hlzfss, Cydian, DemiMark, Rapsmary, Piero, zapsplat.com
- **Flute song transcriptions:** steve, AJ DiSpirito (from the songs' own credits)

Contraband also requires [Moonlight Lib](https://modrinth.com/mod/moonlight) by MehVahdJukaar.
