// Type declarations for Skyrule scripts (config/skyrule/scripts/*.js).
// Add this file to your editor project or use /// <reference path="skyrule-api.d.ts" />.

type SkyruleWeather = "clear" | "rain" | "thunder";

interface SkyrulePlayer {
    readonly name: string;
    readonly uuid: string;
    readonly dimension: string;
    readonly biome: string;
    readonly x: number;
    readonly y: number;
    readonly z: number;
    readonly tags: string[];
}

interface SkyruleEvent {
    readonly type: string;
    readonly id: string;
    readonly from: string;
    readonly to: string;
    /** Damage type id for deaths and kills, empty otherwise. */
    readonly source: string;
    readonly player: SkyrulePlayer | null;
}

interface SkyruleWeatherOptions {
    /** A number of seconds or a string like "30s", "5m", "2h", "1d". Omit or pass "forever" for no timer. */
    duration?: string | number;
    priority?: number;
    /** Optional stable id for Weather.cancelById. */
    id?: string;
    /** Fade time for rain and thunder levels: seconds, a string like "30s", or "instant". */
    transition?: string | number;
}

interface SkyruleClaim {
    readonly source: string;
    readonly weather: SkyruleWeather;
    readonly priority: number;
    /** Seconds left, or -1 when the claim lasts until replaced. */
    readonly remaining: number;
    readonly id: string | null;
    readonly declarative: boolean;
}

interface SkyruleWeatherApi {
    /** Sets the weather of a dimension. */
    set(dimension: string, weather: SkyruleWeather, options?: SkyruleWeatherOptions): void;
    /** Sets visual-only weather for one player. */
    setForPlayer(player: SkyrulePlayer | string, weather: SkyruleWeather, options?: SkyruleWeatherOptions): void;
    /** Sets the default weather of a dimension. Use it at the top level of a script. */
    default(dimension: string, weather: SkyruleWeather): void;
    /** Cancels all non-default dimension claims. */
    cancelAll(dimension: string): void;
    /** Cancels all personal weather for a player. */
    cancelPlayer(player: SkyrulePlayer | string): void;

    /** Current weather id of a dimension: "clear", "rain" or "thunder". */
    get(dimension: string): SkyruleWeather;
    /** Weather the player currently sees, including personal weather. */
    getForPlayer(player: SkyrulePlayer | string): SkyruleWeather;
    isRaining(dimension: string): boolean;
    isThundering(dimension: string): boolean;
    /** Seconds left on the winning claim, 0 when vanilla weather is in charge, -1 forever. */
    getRemaining(dimension: string): number;
    /** Active dimension claims, highest priority first. */
    getClaims(dimension: string): SkyruleClaim[];
    /** Cancels non-default claims and sequences from a rule or script source. Returns how many were removed. */
    cancelBySource(source: string): number;
    /** Cancels claims with the given options.id. Returns how many were removed. */
    cancelById(id: string): number;
}

interface SkyrulePlayerEvents {
    advancement(handler: (event: SkyruleEvent) => void): void;
    advancement(advancementId: string, handler: (event: SkyruleEvent) => void): void;
    death(handler: (event: SkyruleEvent) => void): void;
    respawn(handler: (event: SkyruleEvent) => void): void;
    join(handler: (event: SkyruleEvent) => void): void;
    sleep(handler: (event: SkyruleEvent) => void): void;
    dimensionChange(handler: (event: SkyruleEvent) => void): void;
    biomeChange(handler: (event: SkyruleEvent) => void): void;
}

interface SkyruleWeatherEvents {
    interval(duration: string | number, handler: (event: SkyruleEvent) => void): void;
    command(id: string, handler: (event: SkyruleEvent) => void): void;
}

interface SkyruleConsole {
    log(...args: unknown[]): void;
    info(...args: unknown[]): void;
    warn(...args: unknown[]): void;
    error(...args: unknown[]): void;
}

declare const Weather: SkyruleWeatherApi;
declare const PlayerEvents: SkyrulePlayerEvents;
declare const WeatherEvents: SkyruleWeatherEvents;
declare const console: SkyruleConsole;
