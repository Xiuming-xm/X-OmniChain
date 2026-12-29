package com.xiuming.xomnichain.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.xiuming.xomnichain.chain.FastBreak;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(Level.class)
public abstract class LevelMixin
{
    @Inject(
            method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
            at = @At("HEAD"),
            cancellable = true,
            require = 1)
    private void xoc$fastBreakFlags(BlockPos pos, BlockState state, int flags, int recursionLeft,
                                    CallbackInfoReturnable<Boolean> cir)
    {
        if (flags != FastBreak.FLAGS && FastBreak.matches(pos))
        {
            cir.setReturnValue(((Level) (Object) this).setBlock(pos, state, FastBreak.FLAGS, recursionLeft));
        }
    }
}
