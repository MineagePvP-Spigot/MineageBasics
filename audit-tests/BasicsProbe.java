import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.command.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.*;
import org.bukkit.plugin.java.JavaPlugin;
import org.originmc.fbasics.FBasics;
import org.originmc.fbasics.entity.User;
import org.originmc.fbasics.entity.CommandModifier;
import org.originmc.fbasics.task.CommandWarmupTask;

public class BasicsProbe extends JavaPlugin {
    private int sent;
    @Override public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (label.equals("basicaction")) {
            getLogger().info("ACTION " + (++sent));
            return true;
        }
        if (!(sender instanceof ConsoleCommandSender)) return false;
        Player p = Bukkit.getPlayerExact("BasicsPlayer");
        FBasics plugin = (FBasics) Bukkit.getPluginManager().getPlugin("MineageBasics");
        if (p == null) throw new IllegalStateException("Client missing");
        if (args[0].equals("run") || args[0].equals("alt")) {
            PlayerCommandPreprocessEvent event = new PlayerCommandPreprocessEvent(p, args[0].equals("run") ? "/basicfirst" : "/basicaction");
            Bukkit.getPluginManager().callEvent(event);
            if (!event.isCancelled()) Bukkit.dispatchCommand(p, event.getMessage().substring(1));
        } else if (args[0].equals("move")) {
            Bukkit.getPluginManager().callEvent(new PlayerMoveEvent(p, p.getLocation(), p.getLocation().add(1,0,0)));
        } else if (args[0].equals("damage")) {
            Bukkit.getPluginManager().callEvent(new EntityDamageEvent(p, EntityDamageEvent.DamageCause.CUSTOM, 1.0));
        } else if (args[0].equals("quit")) {
            Bukkit.getPluginManager().callEvent(new PlayerQuitEvent(p, ""));
        } else if (args[0].equals("cleanup")) {
            plugin.cleanDatabase();
        }
        User u = plugin.getOrCreateUser(p.getUniqueId());
        int active=0,cd=0;
        long duration=0;
        for (CommandModifier m: u.getModifiers().values()) {
            CommandWarmupTask task=m.getTask();
            if (task!=null && task.isRunning()) active++;
            duration=Math.max(duration, m.getWarmup()-System.currentTimeMillis());
            if (m.getCooldown()>System.currentTimeMillis()) cd++;
        }
        getLogger().info("BASIC " + args[0] + " sent=" + sent + " active=" + active + " cooldown=" + cd + " remaining=" + duration);
        return true;
    }
}
