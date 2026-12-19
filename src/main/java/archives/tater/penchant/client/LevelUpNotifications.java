package archives.tater.penchant.client;

import archives.tater.penchant.network.EnchantmentLevelUpPayload;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.world.item.ItemStack;
import java.util.ArrayList;
import java.util.List;

/**
 * Action-bar notice when an enchantment levels up. Several level-ups inside 60 ticks are joined.
 */
public final class LevelUpNotifications {
    private static final int TIMEOUT = 60;
    private static final List<EnchantmentLevelUpPayload> RECENT = new ArrayList<>();
    private static int timeout;

    private LevelUpNotifications() {}

    public static void accept(EnchantmentLevelUpPayload payload) {
        if (!PenchantClientConfig.SHOW_LEVEL_UP_NOTIFICATION.get()) return;
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        RECENT.add(payload);
        timeout = TIMEOUT;
        player.displayClientMessage(ComponentUtils.formatList(RECENT, Component.literal(", "), LevelUpNotifications::line), true);
    }

    public static void tick() {
        if (timeout > 0 && --timeout <= 0) RECENT.clear();
    }

    public static void clear() {
        RECENT.clear();
        timeout = 0;
    }

    private static Component line(EnchantmentLevelUpPayload payload) {
        return Component.translatable(
                "penchant.level_up",
                payload.enchantment().value().description().copy().withStyle(ChatFormatting.LIGHT_PURPLE),
                Component.translatable("enchantment.level." + payload.level()),
                notificationName(payload.stack())
        );
    }

    private static Component notificationName(ItemStack stack) {
        return stack.getHoverName();
    }
}
