package archives.tater.penchant.compat;

import archives.tater.penchant.Penchant;
import archives.tater.penchant.component.EnchantmentProgress;
import archives.tater.penchant.network.EnchantmentLevelUpPacket;
import archives.tater.penchant.network.PenchantNetworking;
import archives.tater.penchant.registry.PenchantEnchantmentTags;
import archives.tater.penchant.util.PenchantmentHelper;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.fml.ModList;

import java.lang.reflect.Method;
import java.util.Map;

/**
 * Collar enchantments are copied onto the pet and the tag is consumed, so they never lose durability
 * and never pass through Penchant's item progress. A pet attack or a hit taken by the pet grants
 * one point, stored on the pet. When a collar is taken back, Domestication Innovation rebuilds it
 * from the pet's enchantment levels, so the new levels come back with the collar.
 */
public final class PetCollarProgress {
    private static final String PROGRESS_TAG = "PenchantCollarProgress";

    private static final boolean DOMESTICATION = loaded();
    private static final Method GET_ENCHANTS = method("getEnchants", LivingEntity.class);
    private static final Method ADD_ENCHANT = method("addEnchant", LivingEntity.class, EnchantmentInstance.class);
    private static final Method GET_OWNER = method("getOwnerOf", net.minecraft.world.entity.Entity.class);
    private static final Method HAS_COLLAR = method("hasCollar", LivingEntity.class);

    private PetCollarProgress() {}

    public static void onLivingDamage(LivingDamageEvent event) {
        if (!DOMESTICATION || GET_ENCHANTS == null) return;
        if (event.isCanceled() || event.getAmount() <= 0) return;
        grant(event.getEntity());
        if (event.getSource().getEntity() instanceof LivingEntity attacker && attacker != event.getEntity())
            grant(attacker);
    }

    private static void grant(LivingEntity pet) {
        if (pet.level().isClientSide() || !hasCollar(pet)) return;
        var enchants = enchants(pet);
        if (enchants == null || enchants.isEmpty()) return;

        var owner = owner(pet);
        var progressTag = progressTag(pet);
        boolean leveled = false;

        for (var entry : enchants.entrySet()) {
            ResourceLocation id = entry.getKey();
            Enchantment enchantment = BuiltInRegistries.ENCHANTMENT.get(id);
            if (enchantment == null) continue;
            int level = entry.getValue();
            if (PenchantEnchantmentTags.isNoLeveling(enchantment)) continue;

            int next = progressTag.getInt(id.toString()) + 1;
            while (level < PenchantmentHelper.getMaxLevel(enchantment)) {
                int cost = EnchantmentProgress.getMaxProgress(enchantment, level, collarSample());
                if (next < cost) break;
                next -= cost;
                level++;
                leveled = true;
                writeEnchant(pet, enchantment, level);
                if (owner instanceof ServerPlayer player) {
                    var named = collarSample();
                    named.setHoverName(pet.getDisplayName());
                    PenchantNetworking.sendLevelUp(player, new EnchantmentLevelUpPacket(named, enchantment, level));
                }
            }
            if (level >= PenchantmentHelper.getMaxLevel(enchantment)) next = 0;
            progressTag.putInt(id.toString(), next);
        }

        pet.getPersistentData().put(PROGRESS_TAG, progressTag);
        if (!leveled) return;
        if (owner instanceof ServerPlayer player) {
            player.level().playSound(null, pet.getX(), pet.getY(), pet.getZ(), net.minecraft.sounds.SoundEvents.ENCHANTMENT_TABLE_USE, pet.getSoundSource(), 1, 1);
        }
    }

    /** Collar tags have no durability, so the cost uses the same floor of 1 as other undamageable gear. */
    private static ItemStack collarSample() {
        return new ItemStack(Items.NAME_TAG);
    }

    private static CompoundTag progressTag(LivingEntity pet) {
        var data = pet.getPersistentData();
        return data.contains(PROGRESS_TAG) ? data.getCompound(PROGRESS_TAG).copy() : new CompoundTag();
    }

    @SuppressWarnings("unchecked")
    private static Map<ResourceLocation, Integer> enchants(LivingEntity pet) {
        try {
            return (Map<ResourceLocation, Integer>) GET_ENCHANTS.invoke(null, pet);
        } catch (ReflectiveOperationException e) {
            Penchant.LOGGER.warn("Could not read pet collar enchantments", e);
            return null;
        }
    }

    private static void writeEnchant(LivingEntity pet, Enchantment enchantment, int level) {
        try {
            ADD_ENCHANT.invoke(null, pet, new EnchantmentInstance(enchantment, level));
        } catch (ReflectiveOperationException e) {
            Penchant.LOGGER.warn("Could not write pet collar enchantments", e);
        }
    }

    private static boolean hasCollar(LivingEntity pet) {
        try {
            return HAS_COLLAR != null && Boolean.TRUE.equals(HAS_COLLAR.invoke(null, pet));
        } catch (ReflectiveOperationException e) {
            return pet instanceof TamableAnimal;
        }
    }

    private static LivingEntity owner(LivingEntity pet) {
        try {
            var owner = GET_OWNER.invoke(null, pet);
            return owner instanceof LivingEntity living ? living : null;
        } catch (ReflectiveOperationException e) {
            return pet instanceof TamableAnimal tamable ? tamable.getOwner() : null;
        }
    }

    private static boolean loaded() {
        var list = ModList.get();
        return list != null && list.isLoaded("domesticationinnovation");
    }

    private static Method method(String name, Class<?>... parameters) {
        if (!DOMESTICATION) return null;
        try {
            return Class.forName("com.github.alexthe668.domesticationinnovation.server.entity.TameableUtils")
                    .getMethod(name, parameters);
        } catch (ReflectiveOperationException e) {
            Penchant.LOGGER.warn("Pet collar compat could not find TameableUtils.{}", name);
            return null;
        }
    }
}
