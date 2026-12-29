package com.xiuming.xomnichain.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.xiuming.xomnichain.client.ClientEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;

@Mixin(MouseHandler.class)
public abstract class MouseScrollMixin
{
    @Inject(method = "onScroll(JDD)V", at = @At("HEAD"), cancellable = true, require = 1)
    private void xoc$onScroll(long window, double xOffset, double yOffset, CallbackInfo ci)
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft != null && ClientEvents.onScroll(minecraft, yOffset))
        {
            ci.cancel();
        }
    }
}
