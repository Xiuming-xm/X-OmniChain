package com.xiuming.xomnichain.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.xiuming.xomnichain.chain.DropCapture;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.phys.Vec3;

@Mixin(ExperienceOrb.class)
public abstract class ExperienceOrbMixin
{
    @Inject(
            method = "award(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/phys/Vec3;I)V",
            at = @At("HEAD"),
            cancellable = true,

            require = 1)
    private static void xoc$awardToPlayer(ServerLevel level, Vec3 pos, int amount, CallbackInfo ci)
    {
        ServerPlayer player = DropCapture.owner();

        if (player != null)
        {
            player.giveExperiencePoints(amount);
            ci.cancel();
        }
    }
}
