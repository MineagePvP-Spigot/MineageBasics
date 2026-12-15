#!/bin/bash
set -eu
candidate="${1:?Supply a MineageBasics JAR}"
fixture=$(mktemp -d /tmp/mineage-basics-paper-factions.XXXXXX)
echo "$fixture"
jdk8="${JAVA_HOME:?Set JAVA_HOME to JDK 8}"
server="${PAPER:?Set PAPER to a PaperSpigot 445 1.8.8 jar}"
fixtures="${2:?Supply a directory containing the Factions plugin and dependencies}"
export ADAPTER="${3:-mineage}"
mkdir -p "$fixture/plugins/MineageBasics" "$fixture/probe"
cp "$candidate" "$fixture/plugins/MineageBasics.jar"
if [ "$ADAPTER" = mineage ]; then
  mkdir -p "$fixture/plugins/Citizens"
  for dep in ch lib me net org; do
    if [ -d "$fixtures/Citizens/$dep" ]; then cp -R "$fixtures/Citizens/$dep" "$fixture/plugins/Citizens/"; fi
  done
  for name in MassiveCore.jar MineageFactions.jar Citizens.jar CoreProtect-Legacy-2.15.2.jar EssentialsX-2.21.1.jar PlaceholderAPI-2.12.3.jar SilkSpawners.jar Vault.jar; do
    cp "$fixtures/$name" "$fixture/plugins/$name"
  done
else
  cp "$fixtures/Factions.jar" "$fixture/plugins/"
fi
unzip -p "$candidate" config.yml > "$fixture/plugins/MineageBasics/config.yml"
cat > "$fixture/BasicsFactionsProbe.java" <<'EOF'
package org.originmc.fbasics;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import org.originmc.fbasics.factions.api.FactionsVersion;

public final class BasicsFactionsProbe extends JavaPlugin {
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof ConsoleCommandSender)) return false;
        FBasics basics = (FBasics) Bukkit.getPluginManager().getPlugin("MineageBasics");
        Location point = new Location(Bukkit.getWorld("world"), 120, 64, 120);
        boolean wilderness = basics.getFactions().isWilderness(point);
        getLogger().info("FACTIONS AUDIT dependency=" + Bukkit.getPluginManager().isPluginEnabled("Factions")
                + " mode=" + basics.getSettings().getFactionsVersion() + " active=" + basics.hasFactionsIntegration()
                + " available=" + basics.isFactionsAvailableForWilderness() + " wilderness=" + wilderness);
        return true;
    }
}
EOF
cat > "$fixture/probe/plugin.yml" <<'EOF'
name: BasicsFactionsProbe
version: 1
main: org.originmc.fbasics.BasicsFactionsProbe
depend: [MineageBasics, Factions]
commands:
  basicsfactionsstate:
    description: Inspect the test Factions integration
EOF
"$jdk8/bin/javac" -source 8 -target 8 -classpath "$candidate:$server" -d "$fixture/probe" "$fixture/BasicsFactionsProbe.java"
"$jdk8/bin/jar" cf "$fixture/plugins/BasicsFactionsProbe.jar" -C "$fixture/probe" .
node - "$fixture" "$jdk8/bin/java" "$server" <<'JS'
const [cwd,java,jar]=process.argv.slice(2);
const assert=require('node:assert/strict');
const fs=require('node:fs');
const net=require('node:net');
const path=require('node:path');
const {spawn}=require('node:child_process');
const {setTimeout:delay}=require('node:timers/promises');
async function main(){
  const port=await new Promise(resolve=>{
    const s=net.createServer();
    s.listen(Number(process.env.BASICS_PORT || 26142),'127.0.0.1',()=>{const p=s.address().port;s.close(()=>resolve(p));});
  });
  fs.writeFileSync(path.join(cwd,'eula.txt'),'eula=true\n');
  fs.writeFileSync(path.join(cwd,'bukkit.yml'),'settings:\n  allow-end: false\n');
  fs.writeFileSync(path.join(cwd,'server.properties'),['server-ip=127.0.0.1','server-port='+port,'online-mode=false','enable-query=false','enable-rcon=false','allow-nether=false','level-type=FLAT','view-distance=3',''].join('\n'));
  const child=spawn(java,['-Xms250m','-Xmx980m','-XX:ActiveProcessorCount=2','-Dhttp.proxyHost=127.0.0.1','-Dhttp.proxyPort=1','-Dhttps.proxyHost=127.0.0.1','-Dhttps.proxyPort=1','-jar',jar,'nogui','--nojline'],{cwd});
  let logs='', exited=false;
  const done=new Promise(resolve=>child.once('exit',()=>{exited=true;resolve();}));
  for(const stream of [child.stdout,child.stderr]) stream.on('data',data=>logs+=data);
  async function waitFor(predicate, failure, time=12000){
    const deadline=Date.now()+time;
    while(!predicate()&&!exited&&Date.now()<deadline) await delay(100);
    assert.ok(predicate(),failure+'\n'+logs.split('\n').slice(-20).join('\n'));
  }
  async function issue(input, pattern){
    const offset=logs.length;
    child.stdin.write(input+'\n');
    await waitFor(()=>pattern.test(logs.slice(offset)),input+' expected '+pattern);
  }
  try{
    await waitFor(()=>logs.includes('Done ('),'PaperSpigot did not start',90000);
    const adapter=process.env.ADAPTER;
    assert.ok(logs.includes("Using Factions adapter "+adapter+" for Factions "),logs.split("\n").filter(l=>l.includes("Factions")||l.includes("MineageBasics")).slice(-14).join("\n"));
    await issue('basicsfactionsstate',/dependency=true mode=AUTO active=true available=true wilderness=true/);
    const config=path.join(cwd,'plugins','MineageBasics','config.yml');
    const starting=fs.readFileSync(config,'utf8');
    fs.writeFileSync(config,starting.replace(/^factions-version: .*$/m,'factions-version: '+adapter));
    await issue('mineagebasics reload',/Config Reloaded/);
    await issue('basicsfactionsstate',new RegExp('dependency=true mode='+adapter.toUpperCase()+' active=true available=true wilderness=true'));
    fs.writeFileSync(config,starting.replace(/^factions-version: .*$/m,'factions-version: none'));
    await issue('mineagebasics reload',/Config Reloaded/);
    await issue('basicsfactionsstate',/dependency=true mode=NONE active=false available=true wilderness=true/);
    console.log('PASS PaperSpigot 1.8.8 / Java 8 with adapter '+adapter+', automatic selection, manual selection, territory query, and disable on reload');
  } finally {
    if(!exited){
      child.stdin.write('stop\n');
      const timeout=setTimeout(()=>child.kill('SIGTERM'),20000);
      await done;
      clearTimeout(timeout);
    }
    fs.writeFileSync(path.join(cwd,'factions-audit.log'),logs);
  }
}
main().catch(error=>{console.error(error);process.exitCode=1;});
JS
