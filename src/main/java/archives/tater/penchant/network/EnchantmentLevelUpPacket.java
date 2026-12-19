package archives.tater.penchant.network;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record EnchantmentLevelUpPacket(ItemStack stack, Enchantment enchantment, int level) {
    public static void encode(EnchantmentLevelUpPacket packet, FriendlyByteBuf buf) {
        buf.writeItem(packet.stack);
        buf.writeVarInt(BuiltInRegistries.ENCHANTMENT.getId(packet.enchantment));
        buf.writeVarInt(packet.level);
    }

    public static EnchantmentLevelUpPacket decode(FriendlyByteBuf buf) {
        ItemStack stack = buf.readItem();
        Enchantment enchantment = BuiltInRegistries.ENCHANTMENT.byId(buf.readVarInt());
        int level = buf.readVarInt();
        return new EnchantmentLevelUpPacket(stack, enchantment, level);
    }

    public static void handle(EnchantmentLevelUpPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            if (packet.enchantment != null) {
                archives.tater.penchant.client.LevelUpNotifications.accept(packet);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
