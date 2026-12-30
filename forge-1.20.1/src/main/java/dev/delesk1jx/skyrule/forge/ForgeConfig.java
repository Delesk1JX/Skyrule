package dev.delesk1jx.skyrule.forge;

import net.minecraftforge.common.ForgeConfigSpec;

public final class ForgeConfig {
    public static final ForgeConfigSpec SPEC;

    public static final ForgeConfigSpec.BooleanValue PERSONAL_WEATHER;
    public static final ForgeConfigSpec.IntValue COMMAND_PERMISSION_LEVEL;
    public static final ForgeConfigSpec.IntValue SCRIPT_HANDLER_INSTRUCTIONS;
    public static final ForgeConfigSpec.IntValue SCRIPT_LOAD_INSTRUCTIONS;
    public static final ForgeConfigSpec.IntValue SCRIPT_STACK_DEPTH;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

        builder.push("weather");
        PERSONAL_WEATHER = builder
                .comment("Send personal weather to players. This only changes what the player sees and hears; the server weather stays the same.")
                .define("personalWeather", true);
        builder.pop();

        builder.push("commands");
        COMMAND_PERMISSION_LEVEL = builder
                .comment("Permission level needed for /skyrule commands. 2 is the vanilla operator level.")
                .defineInRange("permissionLevel", 2, 0, 4);
        builder.pop();

        builder.push("scripts");
        SCRIPT_HANDLER_INSTRUCTIONS = builder
                .comment("How many JavaScript instructions one event handler may run before it is stopped. 0 disables the limit.")
                .defineInRange("handlerInstructionLimit", 5_000_000, 0, 1_000_000_000);
        SCRIPT_LOAD_INSTRUCTIONS = builder
                .comment("How many JavaScript instructions one script file may run while loading. 0 disables the limit.")
                .defineInRange("loadInstructionLimit", 20_000_000, 0, 1_000_000_000);
        SCRIPT_STACK_DEPTH = builder
                .comment("Maximum JavaScript call depth.")
                .defineInRange("maxCallDepth", 256, 16, 4096);
        builder.pop();

        SPEC = builder.build();
    }

    private ForgeConfig() {
    }
}
