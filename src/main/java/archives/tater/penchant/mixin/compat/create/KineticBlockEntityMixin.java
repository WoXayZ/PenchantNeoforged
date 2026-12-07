package archives.tater.penchant.mixin.compat.create;

import archives.tater.penchant.compat.CreateMachineryProgress;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = KineticBlockEntity.class, remap = false)
public abstract class KineticBlockEntityMixin {
    @Shadow
    protected float speed;

    @Inject(method = "tick", at = @At("HEAD"))
    private void penchant$progressWhileRunning(CallbackInfo ci) {
        CreateMachineryProgress.onTick((BlockEntity) (Object) this, speed);
    }

    @Inject(method = "write", at = @At("TAIL"))
    private void penchant$writeProgress(CompoundTag compound, boolean clientPacket, CallbackInfo ci) {
        CreateMachineryProgress.write((BlockEntity) (Object) this, compound);
    }

    @Inject(method = "read", at = @At("TAIL"))
    private void penchant$readProgress(CompoundTag compound, boolean clientPacket, CallbackInfo ci) {
        CreateMachineryProgress.read((BlockEntity) (Object) this, compound);
    }
}
