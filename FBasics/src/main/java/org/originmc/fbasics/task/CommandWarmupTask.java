/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-15. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.task;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.originmc.fbasics.FBasics;
import org.originmc.fbasics.entity.CommandModifier;
import org.originmc.fbasics.settings.CommandModifierGroupSettings;
import org.originmc.fbasics.util.DurationUtils;
import org.originmc.fbasics.util.MessageUtils;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

@Data
@ToString(exclude = {"modifier", "participants"})
@EqualsAndHashCode(exclude = {"modifier", "participants"})
public final class CommandWarmupTask implements Runnable {

    private final int taskId;

    private final CommandModifierGroupSettings settings;

    private final CommandModifier modifier;

    private final WeakReference<Player> player;

    private final FBasics plugin;

    private boolean running = true;

    private final Runnable dispatch;
    private final List<CommandModifier> participants = new ArrayList<>();
    private boolean cancelOnMove;
    private boolean cancelOnDamage;

    public CommandWarmupTask(FBasics plugin, Player player, CommandModifierGroupSettings settings,
                             CommandModifier modifier, Runnable dispatch) {
        this.plugin = plugin;
        this.player = new WeakReference<>(player);
        this.settings = settings;
        this.modifier = modifier;
        this.dispatch = dispatch;
        this.cancelOnMove = settings.isWarmupCancelOnMove();
        this.cancelOnDamage = settings.isWarmupCancelOnDamage();
        this.taskId = Bukkit.getScheduler().runTaskTimer(plugin, this, 10, 10).getTaskId();
    }

    public void attach(CommandModifier participant, CommandModifierGroupSettings rule, long deadline) {
        if (participant != modifier) participants.add(participant);
        cancelOnMove |= rule.isWarmupCancelOnMove();
        cancelOnDamage |= rule.isWarmupCancelOnDamage();
        participant.setWarmup(deadline);
        participant.setTask(this);
    }

    @Override
    public void run() {
        if (!running) return;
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

    private void detach(CommandModifier participant) {
        if (participant.getTask() == this) {
            participant.setTask(null);
            participant.setWarmup(0);
        }
    }

    public void cancel(boolean inform) {
        if (!running) return;
        running = false;
        detach(modifier);
        for (CommandModifier participant : participants) detach(participant);
        participants.clear();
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
