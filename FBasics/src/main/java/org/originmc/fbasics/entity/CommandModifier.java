/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.entity;

import lombok.Data;
import org.originmc.fbasics.task.CommandWarmupTask;

@Data
public final class CommandModifier {

    private final String name;

    private long cooldown;

    private long warmup;

    private CommandWarmupTask task;

}
