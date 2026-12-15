const fs=require('node:fs'), os=require('node:os'), path=require('node:path'), assert=require('node:assert/strict');
const {execFileSync: exec, spawn}=require('node:child_process');
const {createClient}=require('minecraft-protocol');
const delay=ms=>new Promise(resolve=>setTimeout(resolve,ms));
const jar=path.resolve(process.argv[2]), server=path.resolve(process.env.PAPER), port=Number(process.argv[3]||26140), baseline=process.argv[4]==='before';
const home=fs.mkdtempSync(path.join(os.tmpdir(),'basics-check-')), plug=path.join(home,'plugins','MineageBasics'), lang=path.join(plug,'lang.yml');
const write=(n,s)=>fs.writeFileSync(path.join(home,n),s);
fs.mkdirSync(plug,{recursive:true}); fs.mkdirSync(path.join(home,'classes'));
console.log('Fixture',home);
fs.copyFileSync(jar,path.join(home,'plugins','MineageBasics.jar'));
exec('javac',['-cp',jar+path.delimiter+server,'-d',path.join(home,'classes'),path.join(__dirname,'BasicsProbe.java')]);
write('classes/plugin.yml','name: BasicsProbe\nmain: BasicsProbe\nversion: 1\ndepend: [MineageBasics]\ncommands:\n  basictest: {}\n  basicaction: {}\n');
exec('jar',['cf',path.join(home,'plugins','BasicsProbe.jar'),'-C',path.join(home,'classes'),'.']);
const config=exec('unzip',['-p',jar,'config.yml'],{encoding:'utf8'}).replace('commands-modifiers:\n',`commands-modifiers:
  short:
    regex: "/basicfirst"
    priority: LOW
    alias: "/basicaction"
    warmup: 1
    cooldown: 5
    warmup-cancel-on-move: true
  long:
    regex: "/basicaction"
    priority: HIGH
    warmup: 3
    cooldown: 5
    warmup-cancel-on-damage: true
`);
write('plugins/MineageBasics/config.yml',config);
write('plugins/MineageBasics/lang.yml','Prefix: "[Style]"\nreload:\n  success: "OK"\n');
write('eula.txt','eula=true\n'); write('bukkit.yml','settings:\n  allow-end: false\n');
write('server.properties','server-ip=127.0.0.1\nserver-port='+port+'\nonline-mode=false\nallow-nether=false\nlevel-type=FLAT\nspawn-animals=false\nspawn-monsters=false\nview-distance=3\n');
const child=spawn('java',['-Xms150m','-Xmx500m','-XX:ActiveProcessorCount=2','-Dhttp.proxyHost=127.0.0.1','-Dhttp.proxyPort=1','-Dhttps.proxyHost=127.0.0.1','-Dhttps.proxyPort=1','-jar',server,'nogui','--nojline'],{cwd:home});
let log='', ended=false, client;
const stop=new Promise(resolve=>child.once('exit',()=>{ended=true;resolve()}));
for (const stream of [child.stdout,child.stderr]) stream.on('data',data=>log+=data);
async function wait(check, label, max=8500){
 const start=Date.now(); while(!check()&&!ended&&Date.now()-start<max) await delay(30);
 if (!check()) throw Error('Timeout '+label+'\n'+log.split('\n').slice(-16).join('\n'));
}
async function send(text,pattern){
 const i=log.length; child.stdin.write(text+'\n');
 await wait(()=>pattern.test(log.slice(i)),text+' expecting '+pattern);
 const result=log.slice(i).match(pattern)[0]; console.log(result); return result;
}
async function test(k){ return send('basictest '+k,new RegExp('BASIC '+k+' .*')) }
async function run(){
 await wait(()=>log.includes('Done ('),'startup',60000);
 client=createClient({host:'127.0.0.1',port,username:'BasicsPlayer',auth:'offline',version:'1.8.8'});
 await wait(()=>log.includes('logged in with entity id'),'login');
 await delay(500);
 const reload=pattern=>send('mineagebasics reload',pattern);
 await reload(/\[Style\].*OK/);
 const start=await test('run');
 if(!baseline) {assert.match(start,/active=2/); assert.ok(Number(start.split('remaining=')[1])>2250)}
 const damaged=await test('damage');
 if(!baseline) assert.match(damaged,/active=0/);
 await reload(/\[Style\].*OK/);
 await test('run'); const m=await test('move'); assert.match(m,/active=0/);
 await test('run'); const dup=await test('alt');
 if(!baseline) assert.match(dup,/active=2/);
 await delay(1750); const midway=await test('state');
 if(!baseline) assert.match(midway,/sent=0 active=2/);
 await delay(2000); const done=await test('cleanup');
 if(!baseline) assert.match(done,/sent=1 active=0 cooldown=2/);
 await test('run');
 fs.writeFileSync(lang,'# editing\n');
 await reload(baseline?/Config Reloaded/:/Could not read lang.yml/);
 fs.writeFileSync(lang,'Prefix: "[Style]"\nreload:\n  success: "OK"\n');
 await reload(/\[Style\].*OK/);
 await send('mineagebasics version',/MineageBasics.*1\.0\.0/);
 assert.doesNotMatch(log,/Could not pass event|Error occurred while enabling|Exception in thread/);
 console.log(baseline?'Baseline observations complete':'PASS stacked warmups, movement, damage, delayed dispatch, duplicate prevention, cooldown persistence, blank lang rollback, reload recovery, version');
}
run().catch(e=>{console.error(e);process.exitCode=1}).finally(async()=>{
 if(client)client.end();
 if(!ended){ child.stdin.write('stop\n'); const t=setTimeout(()=>child.kill(),15000);await stop;clearTimeout(t) }
 write('test.log',log);
});
