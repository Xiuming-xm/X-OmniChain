package com.xiuming.xomnichain.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.material.Fluid;

@Mixin(BucketItem.class)
public interface BucketContentAccessor
{
    @Accessor("content")
    Fluid xoc$content();
}
