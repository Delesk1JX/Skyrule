package dev.delesk1jx.skyrule.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.resources.ResourceLocation;

/** Builds a forecast from active claims and the future steps of running sequences. */
final class WeatherForecast {
    private static final long HORIZON_TICKS = 5L * 24000L;
    private static final int MAX_SIMULATED_STEPS = 64;

    private WeatherForecast() {
    }

    static List<ForecastEntry> build(WeatherEngine engine, ResourceLocation dimension, int maxEntries) {
        long now = engine.gameTime();
        long horizon = now + HORIZON_TICKS;
        List<SimClaim> simulated = new ArrayList<>();
        Set<Long> times = new TreeSet<>();
        long maxSequence = 0L;

        for (Claim claim : engine.claims().claimsFor(Scope.DIMENSION, dimension, null, now)) {
            long end = claim.expiresAt < 0L ? Long.MAX_VALUE : claim.expiresAt;
            simulated.add(new SimClaim(Long.MIN_VALUE, end, claim.weather, claim.source, claim.priority,
                    claim.sequence, false));
            maxSequence = Math.max(maxSequence, claim.sequence);
            if (end > now && end <= horizon) {
                times.add(end);
            }
        }

        long virtualSequence = maxSequence + 1L;
        for (SequenceRun run : engine.sequences().dimensionRuns(dimension)) {
            if (run.stepEndsAt < 0L || run.stepEndsAt > horizon) {
                continue;
            }
            long cursor = run.stepEndsAt;
            List<Integer> order = new ArrayList<>(run.order);
            int position = run.position;
            boolean approximate = false;
            int generated = 0;
            while (cursor <= horizon && generated < MAX_SIMULATED_STEPS) {
                int nextPosition = position + 1;
                if (nextPosition >= order.size()) {
                    if (!run.loop) {
                        break;
                    }
                    position = 0;
                    if (run.random) {
                        // The real order of later cycles depends on random rolls; use listed order and mark it.
                        order = identity(run.steps.size());
                        approximate = true;
                    }
                    nextPosition = 0;
                } else {
                    position = nextPosition;
                }
                SequenceStep step = run.steps.get(order.get(position));
                long end = step.forever() ? Long.MAX_VALUE : cursor + step.durationTicks();
                simulated.add(new SimClaim(cursor, end, step.weather(), run.source + " (sequence)", run.priority,
                        virtualSequence++, approximate));
                if (cursor > now) {
                    times.add(cursor);
                }
                if (end == Long.MAX_VALUE || end > horizon) {
                    break;
                }
                times.add(end);
                cursor = end;
                generated++;
            }
        }

        List<ForecastEntry> entries = new ArrayList<>();
        ForecastEntry current = winnerAt(simulated, now);
        if (current.vanilla()) {
            current = new ForecastEntry(now, engine.currentWeather(dimension), null, 0, true, true);
        }
        entries.add(current);
        ForecastEntry last = current;
        for (long time : times) {
            if (time <= now) {
                continue;
            }
            if (entries.size() > maxEntries) {
                break;
            }
            ForecastEntry next = winnerAt(simulated, time);
            if (sameOutcome(last, next)) {
                continue;
            }
            entries.add(next);
            last = next;
        }
        return entries;
    }

    private static List<Integer> identity(int size) {
        List<Integer> order = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            order.add(i);
        }
        return order;
    }

    private static boolean sameOutcome(ForecastEntry first, ForecastEntry second) {
        if (first.vanilla() != second.vanilla()) {
            return false;
        }
        if (first.vanilla()) {
            return true;
        }
        return first.weather() == second.weather() && java.util.Objects.equals(first.source(), second.source());
    }

    private static ForecastEntry winnerAt(List<SimClaim> claims, long time) {
        SimClaim best = null;
        for (SimClaim claim : claims) {
            if (claim.start <= time && time < claim.end) {
                if (best == null || claim.priority > best.priority
                        || (claim.priority == best.priority && claim.sequence > best.sequence)) {
                    best = claim;
                }
            }
        }
        if (best == null) {
            return new ForecastEntry(time, WeatherType.CLEAR, null, 0, true, true);
        }
        return new ForecastEntry(time, best.weather, best.source, best.priority, best.approximate, false);
    }

    private static final class SimClaim {
        final long start;
        final long end;
        final WeatherType weather;
        final String source;
        final int priority;
        final long sequence;
        final boolean approximate;

        SimClaim(long start, long end, WeatherType weather, String source, int priority, long sequence,
                 boolean approximate) {
            this.start = start;
            this.end = end;
            this.weather = weather;
            this.source = source;
            this.priority = priority;
            this.sequence = sequence;
            this.approximate = approximate;
        }
    }
}
