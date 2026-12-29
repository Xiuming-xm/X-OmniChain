package com.xiuming.xomnichain.chain;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.xiuming.xomnichain.compat.ae2.Ae2Bridge;
import com.xiuming.xomnichain.compat.backpack.BackpackBridge;
import com.xiuming.xomnichain.container.BoundContainers;
import com.xiuming.xomnichain.config.ServerConfigStore;
import com.xiuming.xomnichain.container.ChainTools;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import com.xiuming.xomnichain.platform.XocPlatform;
import com.xiuming.xomnichain.platform.ItemHandler;

public final class DropRouter
{

    private static final int PARK_LOAD_TICKS = 1200;

    private static final Map<UUID, List<Parked>> PARKED = new HashMap<>();

    private static final java.util.Set<UUID> RELEASE_PENDING = new java.util.HashSet<>();

    private static final Map<UUID, Long> LAST_WARN = new HashMap<>();

    private static final class Parked
    {
        private ItemStack stack;
        private final long since;

        private Parked(ItemStack stack, long since)
        {
            this.stack = stack;
            this.since = since;
        }
    }

    private static final class Target
    {
        private final ServerLevel level;
        private final BlockPos pos;
        private final List<ItemHandler> handlers;

        private Target(ServerLevel level, BlockPos pos, List<ItemHandler> handlers)
        {
            this.level = level;
            this.pos = pos;
            this.handlers = handlers;
        }
    }

    private record Resolved(List<Target> targets, int pending)
    {
    }

    private DropRouter()
    {
    }

    public static void route(ServerPlayer player, List<ItemStack> drops, boolean useContainers)
    {
        if (drops == null || drops.isEmpty())
        {
            return;
        }

        if (useContainers && com.xiuming.xomnichain.event.KeyState.isBypassHeld(player))
        {
            useContainers = false;
        }

        List<ItemStack> merged = merge(drops);

        if (useContainers)
        {
            merged = throughChainTools(player, merged);

            if (merged.isEmpty())
            {
                return;
            }
        }

        if (!useContainers || !BoundContainers.hasBindings(player))
        {
            for (ItemStack stack : merged)
            {
                if (!stack.isEmpty())
                {
                    dropAtFeet(player, stack);
                }
            }

            return;
        }

        List<BoundContainers.Binding> bindings = BoundContainers.sortedAll(player);
        Resolved resolved = resolve(player, bindings);

        for (ItemStack stack : merged)
        {
            if (stack.isEmpty())
            {
                continue;
            }

            stack = tryInsert(resolved.targets(), stack);

            if (stack.isEmpty())
            {
                continue;
            }

            if (resolved.pending() > 0)
            {

                park(player, stack);
            }
            else
            {

                dropAtFeet(player, stack);

                if (!bindings.isEmpty())
                {
                    warnFull(player);
                }
            }
        }

    }

    public static void holdContainers(ServerPlayer player)
    {
        for (BoundContainers.Binding binding : BoundContainers.sortedAll(player))
        {
            if (binding.isBackpack())
            {
                continue;
            }

            ServerLevel level = player.getServer().getLevel(binding.dimension());

            if (level != null && !level.isLoaded(binding.pos()))
            {
                ChunkForcer.holdContainer(level, binding.pos(), player.getUUID());
            }
        }
    }

    private static Resolved resolve(ServerPlayer player, List<BoundContainers.Binding> bindings)
    {
        List<Target> out = new ArrayList<>(bindings.size());
        int pending = 0;

        for (BoundContainers.Binding binding : bindings)
        {
            if (binding.isBackpack())
            {
                BackpackBridge.Access access = BackpackBridge.access(player, binding.dimension(),
                        binding.pos(), binding.uuid(), binding.backpack());
                List<ItemHandler> handlers = access == null || access.items() == null
                        ? List.of() : List.of(access.items());
                out.add(new Target(player.serverLevel(), binding.pos(), handlers));

                continue;
            }

            ServerLevel target = player.getServer().getLevel(binding.dimension());

            if (target == null)
            {
                continue;
            }

            if (!target.isLoaded(binding.pos()))
            {
                ChunkForcer.holdContainer(target, binding.pos(), player.getUUID());
                pending++;

                continue;
            }

            int used = 0;

            for (BlockPos member : binding.positions())
            {
                if (used++ >= MAX_MEMBERS_PER_BINDING)
                {
                    break;
                }

                if (!target.isLoaded(member))
                {
                    continue;
                }

                out.add(new Target(target, member, handlers(target, member)));
            }
        }

        return new Resolved(out, pending);
    }

    public static void releaseWhenIdle(ServerPlayer player)
    {
        List<Parked> list = PARKED.get(player.getUUID());

        if (list != null && !list.isEmpty())
        {
            RELEASE_PENDING.add(player.getUUID());

            return;
        }

        ChunkForcer.releaseContainers(player.getServer(), player.getUUID());
    }

    public static void retry(MinecraftServer server)
    {
        if (PARKED.isEmpty())
        {
            return;
        }

        Iterator<Map.Entry<UUID, List<Parked>>> outer = PARKED.entrySet().iterator();

        while (outer.hasNext())
        {
            Map.Entry<UUID, List<Parked>> entry = outer.next();
            ServerPlayer player = server == null ? null : server.getPlayerList().getPlayer(entry.getKey());

            if (player == null)
            {
                outer.remove();
                RELEASE_PENDING.remove(entry.getKey());

                continue;
            }

            Resolved resolved = resolve(player, BoundContainers.sortedAll(player));
            List<Parked> list = entry.getValue();
            long now = player.serverLevel().getGameTime();

            for (Iterator<Parked> each = list.iterator(); each.hasNext(); )
            {
                Parked parked = each.next();
                ItemStack stack = tryInsert(resolved.targets(), parked.stack);
                parked.stack = stack;

                if (stack.isEmpty())
                {
                    each.remove();

                    continue;
                }

                if (resolved.pending() > 0)
                {

                    if (now - parked.since < PARK_LOAD_TICKS)
                    {
                        continue;
                    }

                    dropAtFeet(player, stack);
                    warnLoadTimeout(player);
                    each.remove();

                    continue;
                }

                dropAtFeet(player, stack);

                if (!resolved.targets().isEmpty())
                {
                    warnFull(player);
                }

                each.remove();
            }

            if (list.isEmpty())
            {
                outer.remove();

                if (RELEASE_PENDING.remove(entry.getKey()) || !ChainEngine.isBusy(player))
                {
                    ChunkForcer.releaseContainers(server, entry.getKey());
                }
            }
        }
    }

    public static void clear(ServerPlayer player)
    {
        List<Parked> parked = PARKED.remove(player.getUUID());

        if (parked != null)
        {
            for (Parked held : parked)
            {
                if (held.stack.isEmpty())
                {
                    continue;
                }

                try
                {
                    dropAtFeet(player, held.stack);
                }
                catch (RuntimeException | LinkageError ignored)
                {

                }
            }
        }

        LAST_WARN.remove(player.getUUID());
        RELEASE_PENDING.remove(player.getUUID());
    }

    private static final int MAX_MEMBERS_PER_BINDING = 32;

    private static void park(ServerPlayer player, ItemStack stack)
    {
        PARKED.computeIfAbsent(player.getUUID(), key -> new ArrayList<>(2))
                .add(new Parked(stack, player.serverLevel().getGameTime()));
    }

    private static void warnFull(ServerPlayer player)
    {
        warn(player, "xomnichain.message.container_full");
    }

    private static void warnLoadTimeout(ServerPlayer player)
    {
        warn(player, "xomnichain.message.container_timeout");
    }

    private static void warn(ServerPlayer player, String key)
    {
        long now = player.serverLevel().getGameTime();
        Long last = LAST_WARN.get(player.getUUID());

        if (last != null && now - last < 40L)
        {
            return;
        }

        LAST_WARN.put(player.getUUID(), now);
        player.displayClientMessage(Component.translatable(key), true);
    }

    public static void dropAtFeet(ServerPlayer player, ItemStack stack)
    {
        Level level = player.level();
        ItemEntity entity = new ItemEntity(level,
                player.getX(), player.getY() + 0.1D, player.getZ(), stack);

        entity.setDeltaMovement(0.0D, 0.0D, 0.0D);

        entity.setThrower(player.getUUID());

        if (ServerConfigStore.get(player).onlyMinerPickup)
        {
            entity.setTarget(player.getUUID());
        }

        level.addFreshEntity(entity);
    }

    private static List<ItemStack> throughChainTools(ServerPlayer player, List<ItemStack> stacks)
    {
        if (!Ae2Bridge.isAvailable() || !ServerConfigStore.get(player).routeToNetworks
                || !ChainTools.hasBound(player))
        {
            return stacks;
        }

        List<ItemStack> rest = new ArrayList<>(stacks.size());
        boolean refused = false;

        for (ItemStack stack : stacks)
        {
            ItemStack leftover = ChainTools.insert(player, stack);

            if (!leftover.isEmpty())
            {
                rest.add(leftover);
                refused = true;
            }
        }

        if (refused)
        {
            warnFull(player);
        }

        return rest;
    }

    private static ItemStack tryInsert(List<Target> targets, ItemStack stack)
    {
        for (Target target : targets)
        {

            for (ItemHandler handler : target.handlers)
            {
                for (int slot = 0; slot < handler.getSlots() && !stack.isEmpty(); slot++)
                {
                    stack = handler.insertItem(slot, stack, false);
                }

                if (stack.isEmpty())
                {
                    return stack;
                }
            }
        }

        return stack;
    }

    private static List<ItemHandler> handlers(Level level, BlockPos pos)
    {
        List<ItemHandler> out = new ArrayList<>(BoundContainers.SIDES.length);

        for (Direction side : BoundContainers.SIDES)
        {
            ItemHandler handler = XocPlatform.itemHandler(level, pos, side);

            if (handler != null)
            {
                out.add(handler);
            }
        }

        return out;
    }

    private static List<ItemStack> merge(List<ItemStack> input)
    {
        Map<Integer, List<ItemStack>> buckets = new HashMap<>();
        List<ItemStack> out = new ArrayList<>();

        for (ItemStack stack : input)
        {
            if (stack.isEmpty())
            {
                continue;
            }

            int remaining = stack.getCount();
            List<ItemStack> open = buckets.computeIfAbsent(
                    java.util.Objects.hash(stack.getItem(), stack.getTag()), ignored -> new ArrayList<>(2));

            for (ItemStack bucket : open)
            {
                if (remaining <= 0)
                {
                    break;
                }

                if (!ItemStack.isSameItemSameTags(bucket, stack))
                {
                    continue;
                }

                int space = bucket.getMaxStackSize() - bucket.getCount();

                if (space <= 0)
                {
                    continue;
                }

                int moved = Math.min(space, remaining);
                bucket.grow(moved);
                remaining -= moved;
            }

            while (remaining > 0)
            {
                ItemStack fresh = stack.copyWithCount(Math.min(remaining, stack.getMaxStackSize()));
                remaining -= fresh.getCount();
                open.add(fresh);
                out.add(fresh);
            }
        }

        return out;
    }
}
