package archives.tater.penchant.mixin.compat.mekanismmachines;

import archives.tater.penchant.compat.MekanismMachinesProgress;

import mekanism.common.tile.base.TileEntityMekanism;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = TileEntityMekanism.class, remap = false)
public class MachineDataMixin {
    @Inject(method = "saveAdditional", at = @At("TAIL"), remap = true)
    private void penchant$writeProgress(CompoundTag tag, CallbackInfo ci) {
        MekanismMachinesProgress.write((BlockEntity) (Object) this, tag);
    }

    @Inject(method = "load", at = @At("TAIL"), remap = true)
    private void penchant$readProgress(CompoundTag tag, CallbackInfo ci) {
        MekanismMachinesProgress.read((BlockEntity) (Object) this, tag);
    }
}
