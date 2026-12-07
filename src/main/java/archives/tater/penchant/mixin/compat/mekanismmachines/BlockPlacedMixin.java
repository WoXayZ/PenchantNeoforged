package archives.tater.penchant.mixin.compat.mekanismmachines;

import archives.tater.penchant.compat.MekanismMachinesProgress;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Block.class)
public class BlockPlacedMixin {
    @Inject(method = "setPlacedBy", at = @At("HEAD"))
    private void penchant$captureProgress(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack, CallbackInfo ci) {
        MekanismMachinesProgress.capturePlaced(level, pos, stack);
    }
}
