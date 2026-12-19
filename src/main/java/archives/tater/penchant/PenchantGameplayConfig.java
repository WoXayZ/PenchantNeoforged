package archives.tater.penchant;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.enchantment.Enchantment;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * World gameplay options. Stored with the world and synced to clients, so a change applies to that world
 * immediately, including worlds created before the option existed.
 */
public final class PenchantGameplayConfig {
    public static final String FILE_NAME = Penchant.MOD_ID + "/gameplay.toml";

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.DoubleValue PROGRESSION_MULTIPLIER;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> LEVEL_CAPS;

    private static List<? extends String> cachedCaps = List.of();
    private static Map<ResourceLocation, Integer> capByEnchantment = Map.of();

    static {
        var builder = new ModConfigSpec.Builder();

        builder.comment(
                "How fast enchantments level up from use.",
                "Modpacks can ship a default in defaultconfigs/penchant/gameplay.toml.",
                "The value is saved with the world and synced to clients, so editing it changes existing worlds."
        ).push("progression");

        PROGRESSION_MULTIPLIER = builder
                .comment(
                        "Multiplies how much use an enchantment needs before it levels up.",
                        "1 keeps the default speed. 2 makes leveling twice as slow. 0.5 makes it twice as fast.",
                        "Stacks with an enchantment's datapack progress_cost_factor and any per-item cost factor."
                )
                .defineInRange("multiplier", 1.0D, 0.05D, 1000.0D);

        LEVEL_CAPS = builder
                .comment(
                        "Stops an enchantment from leveling past the given level.",
                        "One entry per line, written as namespace:path=level. Example: some_mod:excavate=1",
                        "The table still applies level 1. An item already above the cap keeps that level and stops there.",
                        "Enchantments missing from this list keep the maximum defined by their own mod."
                )
                .defineListAllowEmpty("levelCaps", List.of(), () -> "namespace:enchantment=1", PenchantGameplayConfig::validCap);

        builder.pop();
        SPEC = builder.build();
    }

    public static double progressionMultiplier() {
        return SPEC.isLoaded() ? PROGRESSION_MULTIPLIER.get() : 1.0D;
    }

    /**
     * The lower of the enchantment's own maximum and a configured cap.
     * No entry means the enchantment's own maximum.
     */
    public static int cap(Holder<Enchantment> enchantment, int naturalMax) {
        if (!SPEC.isLoaded()) return naturalMax;
        var listed = List.copyOf(LEVEL_CAPS.get());
        if (!listed.equals(cachedCaps)) {
            cachedCaps = listed;
            capByEnchantment = parseCaps(listed);
        }
        var id = enchantment.unwrapKey().map(key -> key.location()).orElse(null);
        if (id == null) return naturalMax;
        var cap = capByEnchantment.get(id);
        if (cap == null) return naturalMax;
        return Math.min(naturalMax, cap);
    }

    private static boolean validCap(Object value) {
        return value instanceof String text && parseCap(text) != null;
    }

    private static Map<ResourceLocation, Integer> parseCaps(List<? extends String> listed) {
        var parsed = new HashMap<ResourceLocation, Integer>();
        for (var text : listed) {
            var cap = parseCap(text);
            if (cap == null) {
                Penchant.LOGGER.warn("Ignoring enchantment level cap '{}'. Expected namespace:path=level.", text);
                continue;
            }
            parsed.put(cap.id(), cap.level());
        }
        return Map.copyOf(parsed);
    }

    private static Cap parseCap(String text) {
        if (text == null) return null;
        var separator = text.lastIndexOf('=');
        if (separator <= 0 || separator == text.length() - 1) return null;
        var id = ResourceLocation.tryParse(text.substring(0, separator).trim().toLowerCase(Locale.ROOT));
        if (id == null) return null;
        int level;
        try {
            level = Integer.parseInt(text.substring(separator + 1).trim());
        } catch (NumberFormatException e) {
            return null;
        }
        if (level < 1) return null;
        return new Cap(id, level);
    }

    private record Cap(ResourceLocation id, int level) {}

    private PenchantGameplayConfig() {}
}
