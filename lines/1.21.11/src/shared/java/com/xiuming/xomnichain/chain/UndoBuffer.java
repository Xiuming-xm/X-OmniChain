package com.xiuming.xomnichain.chain;

import com.xiuming.xomnichain.platform.XocPlatform;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.xiuming.xomnichain.compat.ae2.Ae2Bridge;
import com.xiuming.xomnichain.compat.backpack.BackpackBridge;
import com.xiuming.xomnichain.config.ServerConfigStore;
import com.xiuming.xomnichain.container.BoundContainers;
import com.xiuming.xomnichain.container.ChainTools;
import com.xiuming.xomnichain.item.ChainToolItem;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import com.xiuming.xomnichain.platform.ItemHandler;

public final class UndoBuffer
{

    public static final int MAX_ENTRIES = 16384;

    public record Entry(BlockPos pos, BlockState state, CompoundTag nbt)
    {
    }

    private static final class Snapshot
    {
        private final ServerLevel level;
        private final List<Entry> entries;
        private final List<ItemStack> want;
        private final long expireTick;
        private final ItemStack tool;
        private final int toolSlot;

        private Snapshot(ServerLevel level, List<Entry> entries, List<ItemStack> want, long expireTick,
                         ItemStack tool, int toolSlot)
        {
            this.level = level;
            this.entries = entries;
            this.want = want;
            this.expireTick = expireTick;
            this.tool = tool;
            this.toolSlot = toolSlot;
        }
    }

    private static final Map<UUID, Snapshot> BUFFERS = new HashMap<>();

    private static final int SYNC_INTERVAL = 20;

    private static int syncTimer;

    private UndoBuffer()
    {
    }

    public static void push(ServerPlayer player, ServerLevel level, List<Entry> entries,
                            List<ItemStack> want, int windowTicks, ItemStack tool, int toolSlot)
    {
        if (windowTicks <= 0 || entries.isEmpty())
        {
            BUFFERS.remove(player.getUUID());

            return;
        }

        List<ItemStack> merged = new ArrayList<>();

        for (ItemStack stack : want)
        {
            if (!stack.isEmpty())
            {
                merged.add(stack.copy());
            }
        }

        BUFFERS.put(player.getUUID(), new Snapshot(level, new ArrayList<>(entries), merged,
                level.getGameTime() + windowTicks,
                tool == null || tool.isEmpty() ? ItemStack.EMPTY : tool.copy(), toolSlot));
    }

    public static boolean discard(ServerPlayer player)
    {
        return BUFFERS.remove(player.getUUID()) != null;
    }

    public static boolean available(ServerPlayer player)
    {
        return BUFFERS.containsKey(player.getUUID());
    }

    public static int secondsLeft(ServerPlayer player)
    {
        Snapshot snapshot = BUFFERS.get(player.getUUID());

        if (snapshot == null)
        {
            return 0;
        }

        long left = snapshot.expireTick - snapshot.level.getGameTime();

        return left <= 0L ? 0 : (int) ((left + 19L) / 20L);
    }

    public static void tick(MinecraftServer server)
    {
        if (BUFFERS.isEmpty())
        {
            syncTimer = 0;

            return;
        }

        boolean sync = ++syncTimer >= SYNC_INTERVAL;

        if (sync)
        {
            syncTimer = 0;
        }

        Iterator<Map.Entry<UUID, Snapshot>> iterator = BUFFERS.entrySet().iterator();

        while (iterator.hasNext())
        {
            Map.Entry<UUID, Snapshot> entry = iterator.next();
            Snapshot snapshot = entry.getValue();

            ServerPlayer owner = server.getPlayerList().getPlayer(entry.getKey());

            if (snapshot.level.getGameTime() >= snapshot.expireTick)
            {
                iterator.remove();

                if (owner != null)
                {
                    DropRouter.releaseWhenIdle(owner);

                    ChainEngine.sendUndoStatus(owner);
                }
            }
            else if (sync && owner != null)
            {

                ChainEngine.sendUndoStatus(owner);
            }
        }
    }

    public static boolean undo(ServerPlayer player)
    {
        Snapshot snapshot = BUFFERS.get(player.getUUID());

        if (snapshot == null)
        {
            player.displayClientMessage(Component.translatable("xomnichain.message.undo_none"), true);

            return false;
        }

        if (snapshot.level.getGameTime() >= snapshot.expireTick)
        {
            BUFFERS.remove(player.getUUID());
            player.displayClientMessage(Component.translatable("xomnichain.message.undo_none"), true);

            return false;
        }

        if (player.level() != snapshot.level)
        {

            player.displayClientMessage(Component.translatable("xomnichain.message.undo_wrong_dim"), true);

            return false;
        }

        if (!take(player, snapshot.want, true))
        {

            if (requestContainers(player))
            {
                player.displayClientMessage(Component.translatable("xomnichain.message.undo_loading"), true);
            }
            else
            {
                player.displayClientMessage(Component.translatable("xomnichain.message.undo_missing"), true);
            }

            return false;
        }

        take(player, snapshot.want, false);

        int restored = 0;
        int blocked = 0;

        for (int i = snapshot.entries.size() - 1; i >= 0; i--)
        {
            Entry entry = snapshot.entries.get(i);

            if (!snapshot.level.isLoaded(entry.pos()))
            {
                blocked++;
                continue;
            }

            BlockState current = snapshot.level.getBlockState(entry.pos());

            if (!current.isAir() && !current.canBeReplaced())
            {
                blocked++;
                continue;
            }

            try
            {

                int flags = entry.state().getBlock() instanceof net.minecraft.world.level.block.LiquidBlock
                        ? Block.UPDATE_CLIENTS
                        : Block.UPDATE_ALL;

                snapshot.level.setBlock(entry.pos(), entry.state(), flags);

                if (entry.nbt() != null)
                {
                    BlockEntity entity = snapshot.level.getBlockEntity(entry.pos());

                    if (entity != null)
                    {
                        entity.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, snapshot.level.registryAccess(), entry.nbt()));
                        entity.setChanged();
                    }
                }

                restored++;
            }
            catch (RuntimeException | LinkageError e)
            {

                blocked++;
            }
        }

        BUFFERS.remove(player.getUUID());

        restoreTool(player, snapshot);

        DropRouter.releaseWhenIdle(player);

        if (blocked > 0)
        {
            player.displayClientMessage(Component.translatable("xomnichain.message.undo_partial",
                    restored, blocked), true);
        }
        else
        {
            player.displayClientMessage(Component.translatable("xomnichain.message.undo_done",
                    restored), true);
        }

        return true;
    }

    private static boolean requestContainers(ServerPlayer player)
    {
        boolean requested = false;

        for (BoundContainers.Binding binding : BoundContainers.sortedAll(player))
        {
            if (binding.isBackpack())
            {
                continue;
            }

            ServerLevel target = player.level().getServer().getLevel(binding.dimension());

            if (target != null && !target.isLoaded(binding.pos()))
            {
                ChunkForcer.holdContainer(target, binding.pos(), player.getUUID());
                requested = true;
            }
        }

        return requested;
    }

    private static boolean take(ServerPlayer player, List<ItemStack> want, boolean simulate)
    {
        if (want.isEmpty())
        {
            return true;
        }

        List<ItemStack> need = new ArrayList<>(want.size());

        for (ItemStack stack : want)
        {
            need.add(stack.copy());
        }

        var inventory = player.getInventory();

        for (int slot = 0; slot < inventory.getContainerSize(); slot++)
        {
            ItemStack held = inventory.getItem(slot);

            if (held.isEmpty())
            {
                continue;
            }

            int taken = consume(need, held);

            if (taken > 0 && !simulate)
            {
                held.shrink(taken);

                if (held.isEmpty())
                {
                    inventory.setItem(slot, ItemStack.EMPTY);
                }
            }

            if (allEmpty(need))
            {
                return true;
            }
        }

        if (!allEmpty(need))
        {
            takeFromNetworks(player, need, simulate);
        }

        if (allEmpty(need))
        {
            return true;
        }

        for (BoundContainers.Binding binding : BoundContainers.sortedAll(player))
        {
            List<ItemHandler> handlers = new ArrayList<>();

            if (binding.isBackpack())
            {
                BackpackBridge.Access access = BackpackBridge.access(player, binding.dimension(),
                        binding.pos(), binding.uuid(), binding.backpack());

                if (access != null && access.items() != null)
                {
                    handlers.add(access.items());
                }
            }
            else
            {
                ServerLevel target = player.level().getServer().getLevel(binding.dimension());

                if (target == null || !target.isLoaded(binding.pos()))
                {
                    continue;
                }

                for (Direction side : BoundContainers.SIDES)
                {
                    ItemHandler handler = XocPlatform.itemHandler(target, binding.pos(), side);

                    if (handler != null)
                    {
                        handlers.add(handler);
                    }
                }
            }

            for (ItemHandler handler : handlers)
            {
                for (int slot = 0; slot < handler.getSlots(); slot++)
                {
                    ItemStack held = handler.getStackInSlot(slot);

                    if (held.isEmpty())
                    {
                        continue;
                    }

                    int taken = consume(need, held);

                    if (taken > 0 && !simulate)
                    {
                        handler.extractItem(slot, taken, false);
                    }

                    if (allEmpty(need))
                    {
                        return true;
                    }
                }
            }
        }

        return allEmpty(need);
    }

    private static void takeFromNetworks(ServerPlayer player, List<ItemStack> need, boolean simulate)
    {
        if (!Ae2Bridge.isAvailable() || !ServerConfigStore.get(player).routeToNetworks)
        {
            return;
        }

        for (ItemStack tool : ChainTools.boundSorted(player))
        {
            if (allEmpty(need))
            {
                return;
            }

            ResourceKey<Level> dimension = ChainToolItem.dimension(tool);
            net.minecraft.core.BlockPos pos = ChainToolItem.pos(tool);

            for (ItemStack missing : need)
            {
                if (missing.isEmpty())
                {
                    continue;
                }

                int taken = Ae2Bridge.extract(player, dimension, pos, missing, simulate);

                if (taken > 0)
                {
                    missing.shrink(Math.min(taken, missing.getCount()));
                }
            }
        }
    }

    private static void restoreTool(ServerPlayer player, Snapshot snapshot)
    {
        if (snapshot.tool == null || snapshot.tool.isEmpty())
        {
            return;
        }

        var inventory = player.getInventory();
        int size = inventory.getContainerSize();

        for (int pass = 0; pass < 2; pass++)
        {
            for (int slot = 0; slot < size; slot++)
            {
                boolean preferred = slot == snapshot.toolSlot;

                if ((pass == 0) != preferred)
                {
                    continue;
                }

                ItemStack current = inventory.getItem(slot);

                if (current.isEmpty() || current.getItem() != snapshot.tool.getItem())
                {
                    continue;
                }

                ItemStack restored = snapshot.tool.copy();
                restored.setCount(current.getCount());
                inventory.setItem(slot, restored);
                inventory.setChanged();
                player.containerMenu.broadcastChanges();

                return;
            }
        }

        int target = -1;

        if (snapshot.toolSlot >= 0 && snapshot.toolSlot < Math.min(size, 36)
                && inventory.getItem(snapshot.toolSlot).isEmpty())
        {
            target = snapshot.toolSlot;
        }
        else
        {
            for (int slot = 0; slot < Math.min(size, 36); slot++)
            {
                if (inventory.getItem(slot).isEmpty())
                {
                    target = slot;
                    break;
                }
            }
        }

        if (target >= 0)
        {
            inventory.setItem(target, snapshot.tool.copy());
            inventory.setChanged();
            player.containerMenu.broadcastChanges();
        }
    }

    private static int consume(List<ItemStack> need, ItemStack held)
    {
        int taken = 0;

        for (ItemStack missing : need)
        {
            if (missing.isEmpty())
            {
                continue;
            }

            if (!ItemStack.isSameItemSameComponents(missing, held))
            {
                continue;
            }

            int move = Math.min(missing.getCount(), held.getCount() - taken);

            if (move <= 0)
            {
                break;
            }

            missing.shrink(move);
            taken += move;

            if (taken >= held.getCount())
            {
                break;
            }
        }

        return taken;
    }

    private static boolean allEmpty(List<ItemStack> need)
    {
        for (ItemStack stack : need)
        {
            if (!stack.isEmpty())
            {
                return false;
            }
        }

        return true;
    }
}
