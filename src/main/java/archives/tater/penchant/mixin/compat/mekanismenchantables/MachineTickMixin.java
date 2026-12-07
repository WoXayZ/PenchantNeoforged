package archives.tater.penchant.mixin.compat.mekanismenchantables;

import archives.tater.penchant.compat.MekanismMachinesProgress;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.level.block.entity.BlockEntity;

@Mixin(targets = "mekanism.common.tile.base.TileEntityMekanism", remap = false)
public class MachineTickMixin {
    @Inject(method = "onUpdateServer", at = @At("HEAD"))
    private void penchant$progressWhileActive(CallbackInfoReturnable<Boolean> cir) {
        MekanismMachinesProgress.onServerTick((BlockEntity) (Object) this);
    }
}
