package com.xiuming.xomnichain.fabric;

import com.xiuming.xomnichain.event.BreakWatch;
import com.xiuming.xomnichain.event.CommandEvents;
import com.xiuming.xomnichain.event.CommonEvents;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

final class FabricEvents
{
    private FabricEvents()
    {
    }

    static void register()
    {
        ServerLifecycleEvents.SERVER_STARTING.register(server -> CommonEvents.onServerStarting(server));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> CommonEvents.onServerStopping(server));
        ServerTickEvents.END_SERVER_TICK.register(server -> CommonEvents.onServerTick(server));

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
        {
            if (handler.player instanceof ServerPlayer player)
            {
                CommonEvents.onLogin(player);
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
        {
            if (handler.player instanceof ServerPlayer player)
            {
                CommonEvents.onLogout(player);
            }
        });
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) ->
                CommonEvents.onChangedDimension(player));

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                CommandEvents.register(dispatcher));

        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) ->
        {
            if (!(world instanceof ServerLevel) || !(player instanceof ServerPlayer serverPlayer))
            {
                return true;
            }

            BlockState current = state;
            boolean cancel = CommonEvents.onBlockBreak(serverPlayer, pos, current, false);

            BreakWatch.observe(pos, current, cancel);

            return !cancel;
        });

        UseBlockCallback.EVENT.register((player, world, hand, hitResult) ->
        {
            BlockHitResult hit = hitResult;
            FabricBlockUseContext context = new FabricBlockUseContext(player, hand, hit);

            CommonEvents.onRightClickBlockSnapshot(context);
            CommonEvents.onRightClickBlockBackpack(context);

            if (!context.isCanceled())
            {
                CommonEvents.onRightClickBlockPreempt(context);
            }

            if (!context.isCanceled())
            {
                CommonEvents.onRightClickBlock(context);
            }

            return context.isCanceled() ? context.cancellationResult() : InteractionResult.PASS;
        });

        UseItemCallback.EVENT.register((player, world, hand) ->
        {
            ItemStack held = player.getItemInHand(hand);
            FabricItemUseContext context = new FabricItemUseContext(player, hand, held);

            CommonEvents.onRightClickItem(context);

            return context.isCanceled() ? InteractionResultHolder.consume(held) : InteractionResultHolder.pass(held);
        });
    }
}
