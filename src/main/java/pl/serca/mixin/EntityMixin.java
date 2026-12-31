package pl.serca.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.serca.SercaHud;

// Moby i inne byty nie przepychaja gracza
@Mixin(Entity.class)
public class EntityMixin {
    @Inject(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void serca$bezBytow(Entity inny, CallbackInfo ci) {
        Object gracz = Minecraft.getInstance().player;
        if (gracz != null && ((Object) this == gracz || inny == gracz) && SercaHud.bezPchaniaAktywne()) {
            ci.cancel();
        }
    }
}
