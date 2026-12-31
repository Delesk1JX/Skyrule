package dev.delesk1jx.skyrule.core;

import dev.delesk1jx.skyrule.platform.Platform;
import dev.delesk1jx.skyrule.platform.WeatherStore;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * Runs weather sequences. Every step is applied as a normal claim with the sequence's source, so
 * priorities, status output and the saved active weather all work the same way as for single claims.
 */
public final class SequenceManager {
    private final WeatherStore store;
    private final ClaimManager claims;

    public SequenceManager(WeatherStore store, ClaimManager claims) {
        this.store = store;
        this.claims = claims;
    }

    public List<SequenceRun> runs() {
        return this.store.sequences();
    }

    public void start(WeatherEngine engine, String source, Scope scope, ResourceLocation dimension,
                      @Nullable UUID player, List<SequenceStep> steps, boolean loop, boolean random, int priority) {
        if (steps.isEmpty()) {
            return;
        }
        if (scope == Scope.PLAYER && (!Platform.get().personalWeather() || player == null)) {
            return;
        }
        long now = engine.gameTime();
        ResourceLocation target = scope == Scope.DIMENSION ? Platform.get().weatherKey(dimension) : dimension;
        this.store.sequences().removeIf(run -> run.source.equals(source) && run.matchesTarget(scope, target, player));

        List<Integer> order = new ArrayList<>(steps.size());
        for (int i = 0; i < steps.size(); i++) {
            order.add(i);
        }
        if (random) {
            shuffle(order, engine);
        }

        SequenceRun run = new SequenceRun(source, scope, target, player, priority, steps, loop, random, order, 0, -1L);
        SequenceStep first = run.currentStep();
        long duration = first.forever() ? -1L : first.durationTicks();
        run.stepEndsAt = duration > 0L ? now + duration : -1L;
        this.store.sequences().add(run);
        this.claims.addClaim(run.claimSource(), scope, target, player, first.weather(), duration, priority, false,
                null, 0L, now);
        this.store.markDirty();
    }

    public void tick(WeatherEngine engine, long now) {
        List<SequenceRun> runs = this.store.sequences();
        if (runs.isEmpty()) {
            return;
        }
        boolean changed = false;
        Iterator<SequenceRun> iterator = runs.iterator();
        while (iterator.hasNext()) {
            SequenceRun run = iterator.next();
            if (run.scope == Scope.PLAYER && !Platform.get().personalWeather()) {
                continue;
            }
            if (run.stepEndsAt < 0L || now < run.stepEndsAt) {
                continue;
            }
            changed = true;
            if (!this.advance(engine, run, now)) {
                iterator.remove();
            }
        }
        if (changed) {
            this.store.markDirty();
        }
    }

    private boolean advance(WeatherEngine engine, SequenceRun run, long now) {
        int nextPosition = run.position + 1;
        if (nextPosition >= run.order.size()) {
            if (!run.loop) {
                return false;
            }
            run.order.clear();
            for (int i = 0; i < run.steps.size(); i++) {
                run.order.add(i);
            }
            if (run.random) {
                shuffle(run.order, engine);
            }
            nextPosition = 0;
        }
        run.position = nextPosition;
        SequenceStep step = run.currentStep();
        long duration = step.forever() ? -1L : step.durationTicks();
        run.stepEndsAt = duration > 0L ? now + duration : -1L;
        this.claims.addClaim(run.claimSource(), run.scope, run.dimension, run.player, step.weather(), duration,
                run.priority, false, null, 0L, now);
        return true;
    }

    private static void shuffle(List<Integer> order, WeatherEngine engine) {
        for (int i = order.size() - 1; i > 0; i--) {
            int j = (int) Math.floor(engine.nextRandom() * (i + 1));
            int value = order.get(i);
            order.set(i, order.get(j));
            order.set(j, value);
        }
    }

    public boolean cancelDimensionClaims(ResourceLocation dimension) {
        ResourceLocation target = Platform.get().weatherKey(dimension);
        return this.store.sequences().removeIf(run -> run.scope == Scope.DIMENSION && run.dimension.equals(target));
    }

    public boolean cancelPlayerClaims(UUID player) {
        return this.store.sequences().removeIf(run -> run.scope == Scope.PLAYER && player.equals(run.player));
    }

    public int cancelBySource(String source) {
        int before = this.store.sequences().size();
        this.store.sequences().removeIf(run -> run.source.equals(source) || run.source.startsWith(source + "#"));
        return before - this.store.sequences().size();
    }

    /** Future runs for a dimension, used by the forecast command. */
    public List<SequenceRun> dimensionRuns(ResourceLocation dimension) {
        ResourceLocation target = Platform.get().weatherKey(dimension);
        List<SequenceRun> result = new ArrayList<>();
        for (SequenceRun run : this.store.sequences()) {
            if (run.scope == Scope.DIMENSION && run.dimension.equals(target)) {
                result.add(run);
            }
        }
        return result;
    }
}
