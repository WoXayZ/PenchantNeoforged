package archives.tater.penchant.client;

import archives.tater.penchant.network.EnchantmentLevelUpPacket;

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
    private static final List<EnchantmentLevelUpPacket> RECENT = new ArrayList<>();
    private static int timeout;

    private LevelUpNotifications() {}

    public static void accept(EnchantmentLevelUpPacket packet) {
        if (!PenchantClientConfig.SPEC.isLoaded() || !PenchantClientConfig.SHOW_LEVEL_UP_NOTIFICATION.get()) return;
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        RECENT.add(packet);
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

    private static Component line(EnchantmentLevelUpPacket packet) {
        return Component.translatable(
                "penchant.level_up",
                Component.translatable(packet.enchantment().getDescriptionId()).withStyle(ChatFormatting.LIGHT_PURPLE),
                Component.translatable("enchantment.level." + packet.level()),
                notificationName(packet.stack())
        );
    }

    private static Component notificationName(ItemStack stack) {
        return stack.getHoverName();
    }
}
