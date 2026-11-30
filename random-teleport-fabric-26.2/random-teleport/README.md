# Random Teleport (Fabric, Minecraft 26.2)

Command: `/rtp overworld`, `/rtp nether`, `/rtp end`

Requires Fabric Loader, Fabric API, and Java 25.

## Build
Install JDK 25 and Gradle (9.x), then in this folder run:

    gradle build

The mod jar will be at `build/libs/random-teleport-1.0.0.jar`
(ignore the `-sources` jar). Drop it in your `mods` folder.

No Gradle? Push this folder to a GitHub repo — the included workflow
builds the jar for you (Actions tab -> latest run -> Artifacts).

## Tweak
Search radii and the safe-spot rules are constants at the top of
`RandomTeleportMod.java`.
