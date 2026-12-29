package com.xiuming.xomnichain.forge;

import com.xiuming.xomnichain.event.BreakWatch;
import com.xiuming.xomnichain.event.CommandEvents;
import com.xiuming.xomnichain.event.CommonEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;

final class ForgeEvents
{
    private ForgeEvents()
    {
    }

    static void register()
    {
        IEventBus bus = MinecraftForge.EVENT_BUS;

        bus.addListener((ServerStartingEvent event) -> CommonEvents.onServerStarting(event.getServer()));
        bus.addListener((ServerStoppingEvent event) -> CommonEvents.onServerStopping(event.getServer()));
        bus.addListener((TickEvent.ServerTickEvent event) ->
        {
            if (event.phase == TickEvent.Phase.END)
            {
                CommonEvents.onServerTick(event.getServer());
            }
        });

        bus.addListener((BlockEvent.BreakEvent event) ->
        {
            if (event.getPlayer() instanceof ServerPlayer player
                    && CommonEvents.onBlockBreak(player, event.getPos(), event.getState(), event.isCanceled()))
            {
                event.setCanceled(true);
            }
        });
        bus.addListener(EventPriority.LOWEST, true, BlockEvent.BreakEvent.class,
                event -> BreakWatch.observe(event.getPos(), event.getState(), event.isCanceled()));

        bus.addListener((ExplosionEvent.Detonate event) ->
        {
            if (event.getLevel() instanceof ServerLevel level)
            {
                CommonEvents.onExplosion(level, event.getAffectedBlocks());
            }
        });

        bus.addListener(EventPriority.HIGHEST, false, PlayerInteractEvent.RightClickBlock.class,
                event -> CommonEvents.onRightClickBlockSnapshot(new ForgeBlockUseContext(event)));
        bus.addListener(EventPriority.HIGHEST, false, PlayerInteractEvent.RightClickBlock.class,
                event -> CommonEvents.onRightClickBlockBackpack(new ForgeBlockUseContext(event)));
        bus.addListener(EventPriority.HIGHEST, false, PlayerInteractEvent.RightClickBlock.class,
                event -> CommonEvents.onRightClickBlockPreempt(new ForgeBlockUseContext(event)));
        bus.addListener(EventPriority.LOWEST, true, PlayerInteractEvent.RightClickBlock.class,
                event -> CommonEvents.onRightClickBlock(new ForgeBlockUseContext(event)));
        bus.addListener(EventPriority.LOWEST, true, PlayerInteractEvent.RightClickItem.class,
                event -> CommonEvents.onRightClickItem(new ForgeItemUseContext(event)));

        bus.addListener((PlayerEvent.PlayerLoggedInEvent event) ->
        {
            if (event.getEntity() instanceof ServerPlayer player)
            {
                CommonEvents.onLogin(player);
            }
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent event) ->
        {
            if (event.getEntity() instanceof ServerPlayer player)
            {
                CommonEvents.onLogout(player);
            }
        });
        bus.addListener((PlayerEvent.PlayerChangedDimensionEvent event) ->
        {
            if (event.getEntity() instanceof ServerPlayer player)
            {
                CommonEvents.onChangedDimension(player);
            }
        });

        bus.addListener((RegisterCommandsEvent event) -> CommandEvents.register(event.getDispatcher()));
    }
}
