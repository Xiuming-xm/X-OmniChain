package com.xiuming.xomnichain.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.xiuming.xomnichain.event.DropEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;

@Mixin(ServerLevel.class)
public abstract class ServerLevelDropMixin
{
    @Inject(
            method = "addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z",
            at = @At("HEAD"),
            cancellable = true,
            require = 1)
    private void xoc$captureDirectDrop(Entity entity, CallbackInfoReturnable<Boolean> cir)
    {
        if (entity instanceof ItemEntity item
                && DropEvents.onDirectDrop((ServerLevel) (Object) this, item.getItem()))
        {
            cir.setReturnValue(false);
        }
    }
}
