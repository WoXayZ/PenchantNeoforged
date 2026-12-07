package archives.tater.penchant.mixin.compat.mekanismenchantables;

import archives.tater.penchant.compat.MekanismMachinesProgress;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(targets = "mekanism.common.block.BlockMekanism", remap = false)
public class BlockPlacedMixin {
    @Inject(method = "setPlacedBy", at = @At("HEAD"), remap = true)
    private void penchant$captureProgress(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack, CallbackInfo ci) {
        MekanismMachinesProgress.capturePlaced(level, pos, stack);
    }
}
