package dev.delesk1jx.skyrule.core;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * One running weather sequence. The current step is kept as a normal claim; this object only remembers
 * what comes next, so the sequence keeps going after a restart.
 */
public final class SequenceRun {
    public final String source;
    public final Scope scope;
    public final ResourceLocation dimension;
    @Nullable
    public final UUID player;
    public final int priority;
    public final List<SequenceStep> steps;
    public final boolean loop;
    public final boolean random;
    /** Step indexes in the order they are played. */
    public final List<Integer> order;
    public int position;
    /** Game time when the current step ends, or -1 when it lasts forever. */
    public long stepEndsAt;

    public SequenceRun(String source, Scope scope, ResourceLocation dimension, @Nullable UUID player, int priority,
                       List<SequenceStep> steps, boolean loop, boolean random, List<Integer> order, int position,
                       long stepEndsAt) {
        this.source = source;
        this.scope = scope;
        this.dimension = dimension;
        this.player = player;
        this.priority = priority;
        this.steps = List.copyOf(steps);
        this.loop = loop;
        this.random = random;
        this.order = new ArrayList<>(order);
        this.position = position;
        this.stepEndsAt = stepEndsAt;
    }

    public int currentStepIndex() {
        return this.order.get(this.position);
    }

    public SequenceStep currentStep() {
        return this.steps.get(this.currentStepIndex());
    }

    public String claimSource() {
        return this.source + "#sequence";
    }

    public boolean matchesTarget(Scope scope, ResourceLocation target, @Nullable UUID player) {
        if (this.scope != scope) {
            return false;
        }
        if (scope == Scope.DIMENSION) {
            return this.dimension.equals(target);
        }
        return this.player != null && this.player.equals(player);
    }
}
