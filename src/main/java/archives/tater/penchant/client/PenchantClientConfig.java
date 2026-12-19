package archives.tater.penchant.client;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Client configuration, backed by Forge's {@link ForgeConfigSpec}.
 */
public final class PenchantClientConfig {
    public static final String FILE_NAME = "penchant/client.toml";

    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue SHOW_LEVEL_UP_NOTIFICATION;

    static {
        var builder = new ForgeConfigSpec.Builder();

        SHOW_LEVEL_UP_NOTIFICATION = builder
                .comment("If notification should be shown when an enchantment levels up")
                .define("showLevelUpNotification", true);

        SPEC = builder.build();
    }

    private PenchantClientConfig() {}
}
