package clouds.smoke.mixin;
import net.minecraft.client.renderer.CloudRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(CloudRenderer.class)
abstract class VanillaClouds {
    @Inject(method="prepare(ILnet/minecraft/client/CloudStatus;FILnet/minecraft/world/phys/Vec3;JF)V",at=@At("HEAD"),cancellable=true)
    private void smoke$replace(CallbackInfo ci) { ci.cancel(); }
}
