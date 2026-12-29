package com.xiuming.xomnichain.mixin;

import java.util.function.Supplier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.xiuming.xomnichain.event.DropEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

@Mixin(Block.class)
public abstract class BlockPopResourceMixin
{
    @Inject(
            method = "popResource(Lnet/minecraft/world/level/Level;Ljava/util/function/Supplier;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 1)
    private static void xoc$capturePopResource(Level level, Supplier<ItemEntity> entitySupplier, ItemStack stack,
                                             CallbackInfo ci)
    {
        if (level instanceof ServerLevel server && DropEvents.onPopResource(server,
                entitySupplier != null && entitySupplier.get() != null ? entitySupplier.get().blockPosition() : null,
                stack))
        {
            ci.cancel();
        }
    }
}
