package com.xiuming.xomnichain.neoforge;

import com.xiuming.xomnichain.event.BreakWatch;
import com.xiuming.xomnichain.event.CommandEvents;
import com.xiuming.xomnichain.event.CommonEvents;
import com.xiuming.xomnichain.event.DropEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

final class NeoForgeEvents
{
    private NeoForgeEvents()
    {
    }

    static void register()
    {
        NeoForge.EVENT_BUS.addListener((ServerStartingEvent event) ->
                CommonEvents.onServerStarting(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) ->
                CommonEvents.onServerStopping(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) ->
                CommonEvents.onServerTick(event.getServer()));
        NeoForge.EVENT_BUS.addListener((BlockEvent.BreakEvent event) ->
        {
            if (event.getPlayer() instanceof ServerPlayer player
                    && CommonEvents.onBlockBreak(player, event.getPos(), event.getState(), event.isCanceled()))
            {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, BlockEvent.BreakEvent.class,
                event -> BreakWatch.observe(event.getPos(), event.getState(), event.isCanceled()));
        NeoForge.EVENT_BUS.addListener((ExplosionEvent.Detonate event) ->
        {
            if (event.getLevel() instanceof ServerLevel level)
            {
                CommonEvents.onExplosion(level, event.getAffectedBlocks());
            }
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, PlayerInteractEvent.RightClickBlock.class,
                event -> CommonEvents.onRightClickBlockSnapshot(new NeoForgeBlockUseContext(event)));
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, PlayerInteractEvent.RightClickBlock.class,
                event -> CommonEvents.onRightClickBlockBackpack(new NeoForgeBlockUseContext(event)));
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, PlayerInteractEvent.RightClickBlock.class,
                event -> CommonEvents.onRightClickBlockPreempt(new NeoForgeBlockUseContext(event)));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, PlayerInteractEvent.RightClickBlock.class,
                event -> CommonEvents.onRightClickBlock(new NeoForgeBlockUseContext(event)));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, PlayerInteractEvent.RightClickItem.class,
                event -> CommonEvents.onRightClickItem(new NeoForgeItemUseContext(event)));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) ->
        {
            if (event.getEntity() instanceof ServerPlayer player)
            {
                CommonEvents.onLogin(player);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) ->
        {
            if (event.getEntity() instanceof ServerPlayer player)
            {
                CommonEvents.onLogout(player);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent event) ->
        {
            if (event.getEntity() instanceof ServerPlayer player)
            {
                CommonEvents.onChangedDimension(player);
            }
        });
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) ->
                CommandEvents.register(event.getDispatcher()));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, BlockDropsEvent.class, event ->
        {
            ServerPlayer breaker = event.getBreaker() instanceof ServerPlayer player ? player : null;
            DropEvents.onBlockDrops(event.getLevel(), event.getPos(), event.getState(), breaker,
                    event.getDrops());
        });
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent event) ->
        {
            if (event.getLevel() instanceof ServerLevel level && event.getEntity() instanceof ItemEntity item
                    && DropEvents.onDirectDrop(level, item.getItem()))
            {
                event.setCanceled(true);
            }
        });
    }
}
