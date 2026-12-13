/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.task;

import lombok.Data;
import lombok.ToString;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.originmc.fbasics.FBasics;
import org.originmc.fbasics.entity.CommandModifier;
import org.originmc.fbasics.settings.CommandModifierGroupSettings;
import org.originmc.fbasics.util.DurationUtils;
import org.originmc.fbasics.util.MessageUtils;

import java.lang.ref.WeakReference;

@Data
@ToString(exclude = "modifier")
public final class CommandWarmupTask implements Runnable {

    private final int taskId;

    private final CommandModifierGroupSettings settings;

    private final CommandModifier modifier;

    private final WeakReference<Player> player;

    private final FBasics plugin;

    private boolean running = true;

    private final Runnable dispatch;

    public CommandWarmupTask(FBasics plugin, Player player, CommandModifierGroupSettings settings,
                             CommandModifier modifier, Runnable dispatch) {
        this.plugin = plugin;
        this.player = new WeakReference<>(player);
        this.settings = settings;
        this.modifier = modifier;
        this.dispatch = dispatch;
        this.taskId = Bukkit.getScheduler().runTaskTimer(plugin, this, 10, 10).getTaskId();
    }

    @Override
    public void run() {
        // Cancel the task if the player is no longer online.
        Player player = this.player.get();
        if (!isCurrent(player)) {
            cancel(false);
            return;
        }

        // Do nothing if warmup is still not complete.
        if (DurationUtils.calculateRemaining(modifier.getWarmup()) > 0) {
            return;
        }

        // Release the repeating task before command execution can throw or start another request.
        cancel(false);
        dispatch.run();
    }

    public void cancel(boolean inform) {
        running = false;
        if (modifier.getTask() == this) {
            modifier.setTask(null);
            modifier.setWarmup(0);
        }
        Bukkit.getScheduler().cancelTask(taskId);

        Player player = this.player.get();
        if (inform && isCurrent(player)) {
            MessageUtils.sendMessage(player, plugin.getSettings().getCommandSettings().getWarmupFailedMessage());
        }
    }

    public boolean belongsTo(Player session) {
        return player.get() == session;
    }

    private boolean isCurrent(Player session) {
        return session != null && session.isOnline() && Bukkit.getPlayer(session.getUniqueId()) == session;
    }

}
