package archives.tater.penchant.mixin.compat.mekanismmachines;

import archives.tater.penchant.compat.MekanismMachinesProgress;

import mekanism.common.tile.base.TileEntityMekanism;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = TileEntityMekanism.class, remap = false)
public class MachineTickMixin {
    @Inject(method = "onUpdateServer", at = @At("HEAD"))
    private void penchant$progressWhileActive(CallbackInfo ci) {
        MekanismMachinesProgress.onServerTick((TileEntityMekanism) (Object) this);
    }
}
