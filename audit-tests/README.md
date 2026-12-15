# MineageBasics packaged tests

Use Java 8 and run the build steps in the root README. Set JAVA_HOME to the JDK 8 installation and PAPER to an absolute path to a PaperSpigot 445 (1.8.8) server JAR. The tests require that you accept the Minecraft server EULA before running any of the isolated server fixtures. Run the commands from the source root.

```sh
JAR="$PWD/FBasics/target/MineageBasics.jar"
bash audit-tests/run.sh "$JAR" 211
```

The numeric seed varies the 500 pathfinding grids. The test also covers active timer rounding, language validation, weighted groups, malformed JSON preservation, reusing tiles and reloading cooldowns. The locale check needs the two 2.7 JARs in libs from the build.

The following tests start disposable Java 8 servers restricted to 127.0.0.1 and require Node.js and unzip. The integration test also requires minecraft-protocol 1.68.0 available to Node. The connected protocol player is used for real Bukkit events invoked by a test plugin.

```sh
node audit-tests/integration.cjs "$JAR" 26140
BASICS_PORT=26141 bash audit-tests/lifecycle.sh "$JAR"
BASICS_PORT=26142 bash audit-tests/factions.sh "$JAR" /path/to/mineage-fixtures mineage
BASICS_PORT=26142 bash audit-tests/factions.sh "$JAR" /path/to/uuid-fixtures v1_6
```

For the optional last two tests provide the Factions plugin and required dependencies separately. See the filenames at the top of factions.sh. MineageFactions needs the matching Citizens dependency cache. Use a disposable fixture directory. No third-party runtime JARs are included.
