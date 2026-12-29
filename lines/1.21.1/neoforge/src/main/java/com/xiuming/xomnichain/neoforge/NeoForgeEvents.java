package com.xiuming.xomnichain.neoforge;

import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.event.BreakWatch;
import com.xiuming.xomnichain.event.CommandEvents;
import com.xiuming.xomnichain.event.CommonEvents;
import com.xiuming.xomnichain.event.DropEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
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

@EventBusSubscriber(modid = XOmniChain.MOD_ID)
public final class NeoForgeEvents
{
    private NeoForgeEvents()
    {
    }

    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event)
    {
        CommonEvents.onServerStarting(event.getServer());
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event)
    {
        CommonEvents.onServerStopping(event.getServer());
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event)
    {
        CommonEvents.onServerTick(event.getServer());
    }

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event)
    {
        if (event.getPlayer() instanceof ServerPlayer player
                && CommonEvents.onBlockBreak(player, event.getPos(), event.getState(), event.isCanceled()))
        {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onBlockBreakWatch(BlockEvent.BreakEvent event)
    {
        BreakWatch.observe(event.getPos(), event.getState(), event.isCanceled());
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event)
    {
        if (event.getLevel() instanceof ServerLevel level)
        {
            CommonEvents.onExplosion(level, event.getAffectedBlocks());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickBlockSnapshot(PlayerInteractEvent.RightClickBlock event)
    {
        CommonEvents.onRightClickBlockSnapshot(new NeoForgeBlockUseContext(event));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickBlockBackpack(PlayerInteractEvent.RightClickBlock event)
    {
        CommonEvents.onRightClickBlockBackpack(new NeoForgeBlockUseContext(event));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickBlockPreempt(PlayerInteractEvent.RightClickBlock event)
    {
        CommonEvents.onRightClickBlockPreempt(new NeoForgeBlockUseContext(event));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event)
    {
        CommonEvents.onRightClickBlock(new NeoForgeBlockUseContext(event));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event)
    {
        CommonEvents.onRightClickItem(new NeoForgeItemUseContext(event));
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer player)
        {
            CommonEvents.onLogin(player);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer player)
        {
            CommonEvents.onLogout(player);
        }
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer player)
        {
            CommonEvents.onChangedDimension(player);
        }
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event)
    {
        CommandEvents.register(event.getDispatcher());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBlockDrops(BlockDropsEvent event)
    {
        ServerPlayer breaker = event.getBreaker() instanceof ServerPlayer player ? player : null;
        DropEvents.onBlockDrops(event.getLevel(), event.getPos(), event.getState(), breaker, event.getDrops());
    }

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event)
    {
        if (event.getLevel() instanceof ServerLevel level && event.getEntity() instanceof ItemEntity item
                && DropEvents.onDirectDrop(level, item.getItem()))
        {
            event.setCanceled(true);
        }
    }
}
