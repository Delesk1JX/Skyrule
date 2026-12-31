package dev.delesk1jx.skyrule.core;

/** One weather step of a sequence action. A non-positive duration lasts until replaced. */
public record SequenceStep(WeatherType weather, long durationTicks) {
    public boolean forever() {
        return this.durationTicks <= 0L;
    }
}
