package org.originmc.fbasics;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.plugin.PluginDescriptionFile;
import org.originmc.fbasics.factions.api.FactionsVersion;
import java.io.StringReader;
import org.bukkit.configuration.file.YamlConfiguration;
import org.originmc.fbasics.entity.*;
import org.originmc.fbasics.settings.*;
import org.originmc.fbasics.util.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.logging.*;

public final class BasicsRegression {
    private static int assertions, failures;
    private static void check(boolean ok, String name) {
        assertions++;
        if (!ok) {
            failures++;
            if (failures <= 10) System.out.println("FAIL " + name);
        }
    }
    private static Tile[][][] make(int x1,int y1,int z1) {
        Tile[][][] area=new Tile[x1][y1][z1];
        for(int x=0;x<x1;x++)for(int y=0;y<y1;y++)for(int z=0;z<z1;z++) area[x][y][z]=new Tile(x,y,z);
        return area;
    }
    // Independent reference for a rectangular floor with a two-block-high player.
    private static int reference(Tile[][][] tiles) {
        int n=tiles.length,m=tiles[0][0].length;
        int[] d=new int[n*m]; Arrays.fill(d,9999); d[0]=0;
        for (int step=0;step<n*m;step++) {
            boolean changed=false;
            for(int x=0;x<n;x++) for(int z=0;z<m;z++){
                if(!tiles[x][0][z].isPassable()||!tiles[x][1][z].isPassable())continue;
                int i=x*m+z, v=d[i];
                if(x>0)v=Math.min(v,d[i-m]+1);
                if(x+1<n)v=Math.min(v,d[i+m]+1);
                if(z>0)v=Math.min(v,d[i-1]+1);
                if(z+1<m)v=Math.min(v,d[i+1]+1);
                if(v<d[i]){d[i]=v;changed=true;}
            }
            if(!changed)break;
        }
        return d[d.length-1];
    }
    private static void geometry(Random random) {
        Tile[][][] t=make(3,2,1);
        check(PathUtils.hasPath(t,t[0][0][0],t[2][0][0]),"simple corridor");
        check(PathUtils.hasPath(t,t[0][0][0],t[2][0][0]),"repeat corridor on same tiles");
        for(int sample=0;sample<500;sample++){
            int n=2+random.nextInt(9), m=2+random.nextInt(9);
            Tile[][][] a=make(n,2,m);
            for (int x=0;x<n;x++) for(int z=0;z<m;z++) {
                if(x+z>0 && random.nextInt(4)==0) a[x][random.nextInt(2)][z].setPassable(false);
            }
            int expected=reference(a);
            List<Tile> path=PathUtils.getPath(a,a[0][0][0],a[n-1][0][m-1]);
            check(expected==9999?path==null:path!=null&&path.size()==expected+1,"shortest path #"+sample);
            check(PathUtils.hasPath(a,a[0][0][0],a[n-1][0][m-1])==(expected!=9999),"reused tiles #"+sample);
            a[n-1][1][m-1].setPassable(false);
            check(!PathUtils.hasPath(a,a[0][0][0],a[n-1][0][m-1]),"low ceiling #"+sample);
        }
    }
    private static void reject(String text, String name) throws Exception {
        try{PluginConfiguration.readYaml(text.getBytes(StandardCharsets.UTF_8),"lang.yml");check(false,name);}
        catch(InvalidConfigurationException expected){check(true,name);}
    }
    private static void config() throws Exception {
        reject("# editing\n","blank lang file");
        reject("Prefix: a\nPrefix: b\n","duplicate language key");
        reject("reload.success: a\nreload:\n  success: b\n","overlapping language key");
        reject("reload:\n  success: a\nreload.success: b\n","reverse overlapping language key");
        reject("reload:\n  success: ~\n","null language value");
        YamlConfiguration yaml=PluginConfiguration.readYaml("{}".getBytes(StandardCharsets.UTF_8),"lang.yml");
        check(yaml.getKeys(false).isEmpty(),"explicit empty mapping");
        String config="commands-modifiers:\n  short:\n    regex: /basic\n    cooldown: 4\n    groups:\n      member:\n        weight: 1\n        price: 10.0\n      VIP:\n        weight: 3\n        cooldown: 3\n";
        CommandSettings settings=new CommandSettings(null);
        settings.load(PluginConfiguration.readYaml(config.getBytes(StandardCharsets.UTF_8),"config.yml"));
        CommandModifierSettings modifier=settings.getModifiers().values().iterator().next();
        check(modifier.getGroups().get("vip").getPrice()==10 && modifier.getGroups().get("vip").getCooldown()==3000,"weighted group inheritance");
        try{check(!modifier.toString().isEmpty(),"inspectable settings");}
        catch(StackOverflowError recursion){check(false,"recursive settings dump");}
    }
    private static void db() throws Exception {
        Path dir=Files.createTempDirectory("basic-db-"), db=dir.resolve("userdata.json");
        Logger quiet=Logger.getAnonymousLogger(); quiet.setLevel(Level.OFF);
        long expiry=4102444800000L;
        UUID id=UUID.randomUUID();
        UserDatabase storage=new UserDatabase(db,quiet);
        Map<UUID,User> users=storage.load();
        User player=new User();users.put(id,player);
        CommandModifier m=new CommandModifier("wild");m.setCooldown(expiry);player.getModifiers().put("wild",m);
        player.getModifiers().put("expired",new CommandModifier("expired"));
        storage.save(users); storage.close(users);
        storage=new UserDatabase(db,quiet);users=storage.load();
        check(users.get(id).getModifiers().size()==1 && users.get(id).getModifiers().get("wild").getCooldown()==expiry,"restart retains active cooldowns only");
        storage.close(users);
        for (String bad:new String[]{"{","{\"0-0-0-0-1\":{\"modifiers\":{}}}","{\""+id+"\":{\"modifiers\":{\"x\":{\"cooldown\":-1}}}}"}) {
            byte[] bytes=bad.getBytes(StandardCharsets.UTF_8);Files.write(db,bytes);
            storage=new UserDatabase(db,quiet);users=storage.load();storage.close(users);
            check(Arrays.equals(bytes,Files.readAllBytes(db)),"invalid database left intact");
        }
        Files.delete(db); Files.delete(dir);
    }
    private static PluginDescriptionFile factions(String name, String version, String main, String authors) throws Exception {
        return new PluginDescriptionFile(new StringReader("name: " + name + "\nversion: '" + version
                + "'\nmain: " + main + "\nauthors: [" + authors + "]\n"));
    }

    private static void adapters() throws Exception {
        String main = "com.massivecraft.factions.FactionsPlugin";
        String authors = "Driftay, DebuffPvP";
        FactionsVersion auto = FactionsVersion.AUTO;
        PluginDescriptionFile saber = factions("Factions", "1.0.0", main, authors);
        check(FactionsSupport.select(auto, saber) == FactionsVersion.V1_6, "renumbered Saber-Factions");
        check(FactionsSupport.select(auto, factions("Factions", "1.6.9.5-2.2.5-RC", main, authors))
                == FactionsVersion.V1_6, "original Saber-Factions version");
        check(FactionsSupport.select(auto, factions("MineageFactions", "1.0.0", main, authors))
                == FactionsVersion.MINEAGE, "MineageFactions by name");
        check(FactionsSupport.select(auto, factions("Factions", "1.0.0", main, "Mineage, DebuffPvP"))
                == FactionsVersion.MINEAGE, "Mineage author takes precedence");
        check(FactionsSupport.select(auto, factions("Factions", "1.0.0", main, "Driftay")) == null, "other fork");
        check(FactionsSupport.select(auto, factions("Factions", "1.0.0", "other.Main", authors)) == null, "other main");
        check(FactionsSupport.select(auto, factions("Other", "1.0.0", main, authors)) == null, "other plugin");
        check(FactionsSupport.select(auto, factions("Factions", "1.0.1", main, authors)) == null, "unknown version");
        check(FactionsSupport.select(auto, factions("Factions", "1.8.0", main, authors)) == FactionsVersion.V1_8, "UUID 1.8");
        check(FactionsSupport.select(auto, factions("Factions", "2.6.0", main, authors)) == FactionsVersion.V2_6, "2.6");
        for (String version : Arrays.asList("2.7", "2.8", "2.13.7")) {
            check(FactionsSupport.select(auto, factions("Factions", version, main, authors))
                    == FactionsVersion.V2_7, "MassiveCore " + version);
        }
        for (FactionsVersion configured : FactionsVersion.values()) {
            if (configured != auto) {
                check(FactionsSupport.select(configured, saber) == configured, "explicit " + configured);
            }
        }
    }

    public static void main(String[] args) throws Exception {
        long seed=args.length==0?211:Long.parseLong(args[0]);
        check(DurationUtils.format(1).equals("1 second"),"active cooldown displays 1 ms");
        check(DurationUtils.format(999).equals("1 second"),"active cooldown displays 999 ms");
        check(DurationUtils.format(59999).equals("1 minute"),"rounded minute");
        check(DurationUtils.format(60000).equals("1 minute"),"whole minute");
        check(DurationUtils.format(0).equals("0 seconds"),"zero");
        adapters();config();db();geometry(new Random(seed));
        System.out.println("Assertions="+assertions+" failures="+failures+" seed="+seed);
        if(failures>0)throw new AssertionError("MineageBasics regression failures "+failures);
    }
}
