#!/bin/bash
set -eu
candidate="${1:?Supply a MineageBasics JAR}"
fixture=$(mktemp -d /tmp/mineage-basics-lifecycle.XXXXXX)
echo "$fixture"
java8="${JAVA_HOME:?Set JAVA_HOME to JDK 8}"
serverJar="${PAPER:?Set PAPER to PaperSpigot 1.8.8}"
mkdir -p "$fixture/probe"
cat > "$fixture/BasicsStateProbe.java" <<'EOF'
import java.util.UUID;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import org.originmc.fbasics.FBasics;
import org.originmc.fbasics.entity.User;

public final class BasicsStateProbe extends JavaPlugin {
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof ConsoleCommandSender)) return false;
        FBasics plugin = (FBasics) getServer().getPluginManager().getPlugin("MineageBasics");
        User user = plugin.getUsers().get(UUID.fromString("00000000-0000-0000-0000-000000000002"));
        long cooldown = user == null ? -1 : user.getModifiers().get("wilderness").getCooldown();
        getLogger().info("REVIEW book-limit=" + plugin.getSettings().getAntiGlitchSettings().getBookLimit()
                + " cooldown=" + cooldown + " adapter=" + plugin.getSettings().getFactionsVersion()
                + " pearlMode=" + plugin.getSettings().getAntiGlitchSettings().getEnderpearls().getFactionsMode());
        return true;
    }
}
EOF
cat > "$fixture/probe/plugin.yml" <<'EOF'
name: BasicsStateProbe
main: BasicsStateProbe
version: 1
depend: [MineageBasics]
commands:
  basicsstate:
    description: Inspect the controlled test state
EOF
"$java8/bin/javac" -source 8 -target 8 -classpath "$candidate:$serverJar" -d "$fixture/probe" "$fixture/BasicsStateProbe.java"
"$java8/bin/jar" cf "$fixture/BasicsStateProbe.jar" -C "$fixture/probe" .
unzip -p "$candidate" config.yml > "$fixture/default-config.yml"
node - "$fixture" "$candidate" "$java8/bin/java" "$serverJar" <<'JS'
const [fixture, candidate, java, serverJar] = process.argv.slice(2);
const assert = require('node:assert/strict');
const fs = require('node:fs');
const net = require('node:net');
const path = require('node:path');
const {spawn} = require('node:child_process');
const {setTimeout: delay} = require('node:timers/promises');
const defaults = fs.readFileSync(path.join(fixture,'default-config.yml'),'utf8');
const id='00000000-0000-0000-0000-000000000002', expiry=4102444800000;
const oldRule='  safepromote:\n'
    +'    regex: "/(?!s($| ))(|mineagebasics:)(|mineage(b|(|action)basics) )s(|p|afepromote)(| .*)"\n'
    +'    alias: "/mineagebasics safepromote %2+"\n\n';
const originalConfig=defaults.replace(/^config-version: 5$/m,'config-version: 4')
    .replace(/  safepromote:\n[\s\S]*?(?=  wilderness:\n)/,oldRule)
    .replace(/^antiglitch-book-limit: 50$/m,'antiglitch-book-limit: 12')
    .replace(/^Border-Falling-Entities: false\n/m,'');
const data={ [id]: {modifiers: { wilderness: {cooldown: expiry}}}};
const files=[];
async function server(label, initial, assertions) {
  const dir=path.join(fixture,label);
  const plugin=path.join(dir,'plugins','MineageBasics');
  fs.mkdirSync(plugin,{recursive:true});
  fs.copyFileSync(candidate,path.join(dir,'plugins','MineageBasics.jar'));
  fs.copyFileSync(path.join(fixture,'BasicsStateProbe.jar'),path.join(dir,'plugins','BasicsStateProbe.jar'));
  const config=path.join(plugin,'config.yml');
  const db=path.join(plugin,'userdata.json');
  initial({plugin,config,db});
  const port=await new Promise(resolve=>{
    const listener=net.createServer();
    listener.listen(Number(process.env.BASICS_PORT || 26141),'127.0.0.1',()=>{const active=listener.address().port;listener.close(()=>resolve(active));});
  });
  fs.writeFileSync(path.join(dir,'eula.txt'),'eula=true\n');
  fs.writeFileSync(path.join(dir,'bukkit.yml'),'settings:\n  allow-end: false\n');
  fs.writeFileSync(path.join(dir,'server.properties'),['server-ip=127.0.0.1','server-port='+port,'online-mode=false','allow-nether=false','level-type=FLAT','view-distance=3',''].join('\n'));
  const child=spawn(java,['-Xms180m','-Xmx700m','-XX:ActiveProcessorCount=2','-Dhttp.proxyHost=127.0.0.1','-Dhttp.proxyPort=1','-Dhttps.proxyHost=127.0.0.1','-Dhttps.proxyPort=1','-jar',serverJar,'nogui','--nojline'],{cwd:dir});
  let log='', exited=false;
  const done=new Promise(resolve=>child.once('exit',()=>{exited=true;resolve()}));
  for(const stream of [child.stdout,child.stderr]) stream.on('data',chunk=>log+=chunk);
  async function waitFor(test, label, ms=9000){
    const deadline=Date.now()+ms;
    while(!test()&&!exited&&Date.now()<deadline) await delay(75);
    assert.ok(test(),label+'\n'+log.split('\n').slice(-18).join('\n'));
  }
  async function command(input, expect){
    const offset=log.length;
    child.stdin.write(input+'\n');
    await waitFor(()=>expect.test(log.slice(offset)),input+' expected '+expect);
    return log.slice(offset);
  }
  try {
    await waitFor(()=>log.includes('Done ('),'server startup',50000);
    assert.match(log,/Enabling MineageBasics v1\.0\.0/);
    assert.doesNotMatch(log,/Error occurred while enabling MineageBasics/);
    await assertions({plugin,config,db,command,output:()=>log});
  } finally {
    if(!exited){
      child.stdin.write('stop\n');
      const token=setTimeout(()=>child.kill('SIGTERM'),16000);
      await done;
      clearTimeout(token);
    }
    fs.writeFileSync(path.join(dir,'server-audit.log'),log);
  }
  return {db,config,plugin};
}
async function main(){
  const migrated=await server('migration',({plugin,config,db})=>{
    fs.writeFileSync(config,originalConfig);
    fs.writeFileSync(db,JSON.stringify(data));
    fs.writeFileSync(path.join(plugin,'custom.txt'),'keep');
  },async({plugin,config,db,command})=>{
    const active=fs.readFileSync(config,'utf8');
    assert.match(active,/^config-version: 5$/m);
    assert.match(active,/^  safepromote-short:$/m);
    assert.match(active,/alias: ["']?\/mineagebasics safepromote %1\+/);
    assert.doesNotMatch(active,/\(\?!s\(/);
    assert.match(active,/^antiglitch-book-limit: 12$/m);
    assert.match(active,/^Border-Falling-Entities: false$/m);
    const backups=fs.readdirSync(plugin).filter(name=>/^config-.*\.yml\.backup$/.test(name));
    assert.equal(backups.length,1);
    assert.equal(fs.readFileSync(path.join(plugin,backups[0]),'utf8'),originalConfig);
    assert.equal(fs.readFileSync(path.join(plugin,'custom.txt'),'utf8'),'keep');
    assert.equal(JSON.parse(fs.readFileSync(db,'utf8'))[id].modifiers.wilderness.cooldown,expiry);
    await command('basicsstate',/book-limit=12 cooldown=4102444800000 adapter=AUTO/);

    fs.writeFileSync(config,'commands-enabled: [unterminated\n');
    const badYaml=await command('mineagebasics reload',/MineageBasics reload failed/);
    assert.doesNotMatch(badYaml,/Config Reloaded/);
    await command('basicsstate',/book-limit=12 cooldown=4102444800000 adapter=AUTO/);

    fs.writeFileSync(config,active.replace(/^antiglitch-book-limit: 12$/m,'antiglitch-book-limit: 17')
        .replace(/(\n  wilderness:\n    regex: )[^\r\n]+/,'$1"["'));
    const badRegex=await command('mineagebasics reload',/MineageBasics reload failed/);
    assert.match(badRegex,/commands-modifiers\.wilderness\.regex/);
    await command('basicsstate',/book-limit=12 cooldown=4102444800000 adapter=AUTO/);

    for (const [pattern, replacement, error] of [
      [/^antiglitch-book-limit: 12$/m,'antiglitch-book-limit: null',/antiglitch-book-limit must have a value at line/],
      [/^antiglitch-book-limit: 12$/m,'antiglitch-book-limit:',/antiglitch-book-limit must have a value at line/],
      [/^    alias: .*mineagebasics wilderness.*$/m,'    alias: 73',/commands-modifiers\.wilderness\.alias must be text/],
      [/^    alias: .*mineagebasics wilderness.*$/m,'    alias: wilderness',/commands-modifiers\.wilderness\.alias must be empty text or a single command/],
      [/^    cooldown: 300$/m,'    cooldown: -90',/commands-modifiers\.wilderness\.cooldown must be a non-negative integer/],
      [/^    warmup: 5$/m,'    warmup: -1',/commands-modifiers\.wilderness\.warmup must be a non-negative integer/],
      [/^commands-warmup-start-message: .*$/m,'commands-warmup-start-message: 100',/commands-warmup-start-message must be text/],
      [/^(safepromote-success-commands:\n[ ]*- )[^\n]+/m,'$1" "',/safepromote-success-commands\[0\] must be a single/],
      [/^antiglitch-nether-roof: true$/m,'antiglitch-nether-roof: "true"',/antiglitch-nether-roof must be true or false/],
      [/^antiglitch-enderpearls-cooldown: 15$/m,'antiglitch-enderpearls-cooldown: "15"',/antiglitch-enderpearls-cooldown must be an integer/],
      [/^antiglitch-enderpearls-factions: \[\]$/m,'antiglitch-enderpearls-factions: SafeZone',/antiglitch-enderpearls-factions must be a list/],
      [/^antiglitch-book-limit: 12$/m,'antiglitch-book-limit: 12\nantiglitch-book-limit: 3',/Duplicate configuration key 'antiglitch-book-limit'/],
      [/^    range: 2500$/m,'    range: 2500.75',/wilderness-worlds\.world\.range must be an integer/],
      [/^antiglitch-enderpearls-factions-mode: BLACKLIST$/m,'antiglitch-enderpearls-factions-mode: blacklists',/antiglitch-enderpearls-factions-mode must be BLACKLIST or WHITELIST/]
    ]) {
      const altered=active.replace(pattern,replacement);
      assert.notEqual(altered,active,'Fixture pattern must match '+pattern);
      fs.writeFileSync(config,altered);
      const rejected=await command('mineagebasics reload',/MineageBasics reload failed/);
      assert.match(rejected,error);
      await command('basicsstate',/book-limit=12 cooldown=4102444800000 adapter=AUTO pearlMode=BLACKLIST/);
    }
    fs.writeFileSync(config,Buffer.concat([Buffer.from(active), Buffer.from([0xc3, 0x28])]));
    await command('mineagebasics reload',/MineageBasics reload failed/);
    await command('basicsstate',/book-limit=12 cooldown=4102444800000 adapter=AUTO/);
    console.log('PASS malformed UTF-8, YAML nulls, numeric or missing alias syntax, negative timing, invalid messages and promotion commands leave live settings intact');

    fs.writeFileSync(config,active.replace(/^antiglitch-book-limit: 12$/m,'antiglitch-book-limit: 19')
        .replace(/^factions-version: .*$/m,'factions-version: none')
        .replace(/^antiglitch-enderpearls-factions-mode: BLACKLIST$/m,'antiglitch-enderpearls-factions-mode: whitelist'));
    await command('mineagebasics reload',/Config Reloaded/);
    await command('basicsstate',/book-limit=19 cooldown=4102444800000 adapter=NONE pearlMode=WHITELIST/);
    console.log('PASS exact config backup and preserved live settings/data on upgrade and rejected reloads');
  });
  assert.equal(JSON.parse(fs.readFileSync(migrated.db,'utf8'))[id].modifiers.wilderness.cooldown,expiry);
  const restarted=await server('restart',({config,db})=>{
    fs.copyFileSync(migrated.config,config);
    fs.copyFileSync(migrated.db,db);
  },async({command})=>{
    await command('basicsstate',/book-limit=19 cooldown=4102444800000 adapter=NONE pearlMode=WHITELIST/);
    console.log('PASS shutdown save and cooldown recovery on restart');
  });
  assert.equal(JSON.parse(fs.readFileSync(restarted.db,'utf8'))[id].modifiers.wilderness.cooldown,expiry);

  const broken='{"broken":';
  const preserved=await server('corrupt',({db,config})=>{
    fs.writeFileSync(db,broken);
    fs.writeFileSync(config,originalConfig.replace('    alias: "/mineagebasics safepromote %2+"','    alias: "/mineagebasics safepromote %2+"\n    permission: custom.promote'));
  },async({command,output,config})=>{
    const upgraded=fs.readFileSync(config,'utf8');
    assert.doesNotMatch(upgraded,/^  safepromote-short:$/m);
    assert.match(upgraded,/permission: custom\.promote/);
    assert.match(upgraded,/\(\?!s\(/);
    console.log('PASS migration preserves customized Safe Promote definitions');
    assert.match(output(),/The original file is preserved and cooldown saves are paused/);
    await command('basicsstate',/book-limit=12 cooldown=-1 adapter=AUTO/);
  });
  assert.equal(fs.readFileSync(preserved.db,'utf8'),broken);
  console.log('PASS malformed cooldown database kept byte-for-byte through shutdown');

  for (const [label, brokenData, expectedError] of [
    ['missing-expiry', JSON.stringify({ [id]: {modifiers: {wilderness: {}, home: {cooldown: expiry}}}}), /Missing cooldown/],
    ['duplicate-expiry', '{"'+id+'":{"modifiers":{"wilderness":{"cooldown":'+expiry+',"cooldown":0}}}}', /Duplicate cooldown/],
    ['mistyped-expiry', JSON.stringify({ [id]: {modifiers: {wilderness: {cooldown:String(expiry)}}}}), /Expected a non-negative integer cooldown/],
    ['fractional-expiry', JSON.stringify({ [id]: {modifiers: {wilderness: {cooldown:expiry+0.5}}}}), /Expected a non-negative integer cooldown/],
    ['missing-section', JSON.stringify({ [id]: {}}), /Missing modifiers section/]
  ]) {
    const result=await server(label,({db,config})=>{
      fs.writeFileSync(db,brokenData);
      fs.writeFileSync(config,defaults);
    },async({command,output})=>{
      assert.match(output(),/The original file is preserved and cooldown saves are paused/);
      assert.match(output(),expectedError);
      await command('basicsstate',/book-limit=50 cooldown=-1 adapter=AUTO/);
    });
    assert.equal(fs.readFileSync(result.db,'utf8'),brokenData);
  }
  console.log('PASS incomplete and invalid cooldown records preserve the original file byte-for-byte, including other valid entries');
  const legacy=await server('legacy-empty',({db,config})=>{
    fs.writeFileSync(db,'');
    fs.writeFileSync(config,defaults.replace(/^commands-warmup-start-message: .*$/m,'commands-warmup-start-message: ""'));
  },async({command,output})=>{
    await command('basicsstate',/book-limit=50 cooldown=-1 adapter=AUTO/);
    assert.doesNotMatch(output(),/cooldown saves are paused/);
  });
  assert.deepEqual(JSON.parse(fs.readFileSync(legacy.db,'utf8')),{});
  console.log('PASS legacy empty cooldown file and explicit empty config text are accepted');
}
main().catch(error=>{console.error(error);process.exitCode=1;});
JS
