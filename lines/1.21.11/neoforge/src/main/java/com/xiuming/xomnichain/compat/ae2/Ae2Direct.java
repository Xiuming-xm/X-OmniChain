package com.xiuming.xomnichain.compat.ae2;

import com.xiuming.xomnichain.chain.ChunkForcer;
import appeng.api.AECapabilities;
import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IInWorldGridNodeHost;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.storage.IStorageService;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.fluids.FluidStack;

final class Ae2Direct
{
    private Ae2Direct()
    {
    }

    static boolean canBind(ServerLevel level, BlockPos pos)
    {
        return grid(level, pos) != null;
    }

    static boolean looksLikeGridHost(ServerLevel level, BlockPos pos)
    {
        if (level == null || !level.isLoaded(pos))
        {
            return false;
        }

        if (canBind(level, pos))
        {
            return true;
        }

        BlockEntity entity = level.getBlockEntity(pos);

        if (entity instanceof IInWorldGridNodeHost)
        {
            return true;
        }

        if (AECapabilities.IN_WORLD_GRID_NODE_HOST.getCapability(level, pos, level.getBlockState(pos), entity, null) != null)
        {
            return true;
        }

        if (entity != null)
        {
            String type = entity.getClass().getName().toLowerCase(java.util.Locale.ROOT);

            if (type.contains("appeng") || type.contains("gridnode") || type.contains("cablebus")
                    || type.contains("mecontroller") || type.contains("medrive"))
            {
                return true;
            }
        }

        var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(
                level.getBlockState(pos).getBlock());

        if (id == null)
        {
            return false;
        }

        return "ae2".equals(id.getNamespace()) || "appliedenergistics2".equals(id.getNamespace());
    }

    static int insert(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos, ItemStack stack)
    {
        ServerLevel level = player.level().getServer() == null ? null : player.level().getServer().getLevel(dimension);

        if (level == null || !level.isLoaded(pos))
        {
            return 0;
        }

        IGrid grid = grid(level, pos);

        if (grid == null)
        {
            return 0;
        }

        IStorageService storage = grid.getStorageService();

        if (storage == null)
        {
            return 0;
        }

        MEStorage inventory = storage.getInventory();

        if (inventory == null)
        {
            return 0;
        }

        AEItemKey key = AEItemKey.of(stack);

        if (key == null)
        {
            return 0;
        }

        long inserted = inventory.insert(key, stack.getCount(), Actionable.MODULATE,
                IActionSource.ofPlayer(player));

        return (int) Math.max(0L, Math.min(inserted, stack.getCount()));
    }

    static int extract(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos,
                       ItemStack stack, boolean simulate)
    {
        ServerLevel level = player.level().getServer() == null ? null : player.level().getServer().getLevel(dimension);

        if (level == null || !level.isLoaded(pos))
        {
            return 0;
        }

        IGrid grid = grid(level, pos);

        if (grid == null)
        {
            return 0;
        }

        IStorageService storage = grid.getStorageService();

        if (storage == null)
        {
            return 0;
        }

        MEStorage inventory = storage.getInventory();

        if (inventory == null)
        {
            return 0;
        }

        AEItemKey key = AEItemKey.of(stack);

        if (key == null)
        {
            return 0;
        }

        long taken = inventory.extract(key, stack.getCount(),
                simulate ? Actionable.SIMULATE : Actionable.MODULATE, IActionSource.ofPlayer(player));

        return (int) Math.max(0L, Math.min(taken, stack.getCount()));
    }

    static int insertFluid(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos,
                           FluidStack stack, boolean simulate)
    {
        MEStorage inventory = fluidStorage(player, dimension, pos);
        AEFluidKey key = stack.isEmpty() || inventory == null ? null : AEFluidKey.of(stack);

        if (key == null)
        {
            return 0;
        }

        long inserted = inventory.insert(key, stack.getAmount(),
                simulate ? Actionable.SIMULATE : Actionable.MODULATE, IActionSource.ofPlayer(player));

        return (int) Math.max(0L, Math.min(inserted, stack.getAmount()));
    }

    private static AEFluidKey matchFluidKey(MEStorage inventory, FluidStack stack)
    {
        AEFluidKey exact = AEFluidKey.of(stack);

        if (exact == null || inventory == null)
        {
            return exact;
        }

        try
        {
            KeyCounter present = inventory.getAvailableStacks();

            if (present == null)
            {
                return exact;
            }

            for (AEKey key : present.keySet())
            {
                if (AEFluidKey.matches(key, stack))
                {
                    return (AEFluidKey) key;
                }
            }
        }
        catch (RuntimeException ignored)
        {

        }

        return exact;
    }

    static int extractFluid(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos,
                            FluidStack stack, boolean simulate)
    {
        MEStorage inventory = fluidStorage(player, dimension, pos);
        AEFluidKey key = stack.isEmpty() || inventory == null ? null : matchFluidKey(inventory, stack);

        if (key == null)
        {
            return 0;
        }

        long taken = inventory.extract(key, stack.getAmount(),
                simulate ? Actionable.SIMULATE : Actionable.MODULATE, IActionSource.ofPlayer(player));

        return (int) Math.max(0L, Math.min(taken, stack.getAmount()));
    }

    static int storedFluid(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos, FluidStack stack)
    {
        MEStorage inventory = fluidStorage(player, dimension, pos);
        AEFluidKey key = stack.isEmpty() || inventory == null ? null : matchFluidKey(inventory, stack);

        if (key == null)
        {
            return 0;
        }

        long have = inventory.extract(key, Long.MAX_VALUE, Actionable.SIMULATE,
                IActionSource.ofPlayer(player));

        return (int) Math.max(0L, Math.min(have, Integer.MAX_VALUE));
    }

    static boolean hasFluidKind(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos,
                                FluidStack stack)
    {
        MEStorage inventory = fluidStorage(player, dimension, pos);

        if (inventory == null || stack.isEmpty())
        {
            return false;
        }

        try
        {
            KeyCounter present = inventory.getAvailableStacks();

            if (present == null)
            {
                return false;
            }

            for (AEKey key : present.keySet())
            {
                if (AEFluidKey.matches(key, stack))
                {
                    return true;
                }
            }
        }
        catch (RuntimeException ignored)
        {
            return false;
        }

        return false;
    }

    private static MEStorage fluidStorage(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos)
    {
        ServerLevel level = player.level().getServer() == null ? null : player.level().getServer().getLevel(dimension);

        if (level == null)
        {
            return null;
        }

        if (!level.isLoaded(pos))
        {
            ChunkForcer.holdContainer(level, pos, player.getUUID());

            return null;
        }

        IGrid grid = grid(level, pos);
        IStorageService storage = grid == null ? null : grid.getStorageService();

        return storage == null ? null : storage.getInventory();
    }

    static String describeFluidNetwork(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos)
    {
        ServerLevel level = player.level().getServer() == null ? null : player.level().getServer().getLevel(dimension);

        if (level == null || !level.isLoaded(pos))
        {
            return "chunk not loaded";
        }

        IGrid grid = grid(level, pos);

        if (grid == null)
        {
            return null;
        }

        IStorageService storage = grid.getStorageService();
        MEStorage inventory = storage == null ? null : storage.getInventory();

        StringBuilder out = new StringBuilder();
        out.append("nodes=").append(grid.size());

        try
        {
            var energy = grid.getEnergyService();

            out.append(" powered=").append(energy != null && energy.isNetworkPowered());

            if (energy != null)
            {
                out.append(" energy=").append((long) energy.getStoredPower())
                        .append('/').append((long) energy.getMaxStoredPower());
            }
        }
        catch (RuntimeException e)
        {
            out.append(" energy=?").append(e.getClass().getSimpleName());
        }

        if (inventory == null)
        {
            return out.append(" inventory=null").toString();
        }

        try
        {
            KeyCounter present = inventory.getAvailableStacks();
            int fluids = 0;
            int items = 0;
            StringBuilder kinds = new StringBuilder();

            if (present != null)
            {
                for (AEKey key : present.keySet())
                {
                    long amount = present.get(key);

                    if (AEFluidKey.is(key))
                    {
                        fluids++;

                        if (kinds.length() < 160)
                        {
                            if (kinds.length() > 0)
                            {
                                kinds.append(", ");
                            }

                            kinds.append(key.toString()).append('=').append(amount);
                        }
                    }
                    else
                    {
                        items++;
                    }
                }
            }

            out.append(" fluids=").append(fluids).append('[').append(kinds).append(']');
            out.append(" items=").append(items);
        }
        catch (RuntimeException e)
        {
            out.append(" fluids=?").append(e.getClass().getSimpleName());
        }

        String eco = Eco2Probe.describe(level, pos);

        if (eco != null)
        {
            out.append(' ').append(eco);
        }

        AEFluidKey water = AEFluidKey.of(net.minecraft.world.level.material.Fluids.WATER);

        if (water != null)
        {
            IActionSource source = IActionSource.ofPlayer(player);

            try
            {
                out.append(" insertProbe=").append(inventory.insert(water, AEFluidKey.AMOUNT_BUCKET,
                        Actionable.SIMULATE, source)).append('/').append(AEFluidKey.AMOUNT_BUCKET);
                out.append(" extractProbe=").append(inventory.extract(water, AEFluidKey.AMOUNT_BUCKET,
                        Actionable.SIMULATE, source)).append('/').append(AEFluidKey.AMOUNT_BUCKET);
            }
            catch (RuntimeException e)
            {
                out.append(" probe=?").append(e.getClass().getSimpleName());
            }
        }

        return out.toString();
    }

    static CompoundTag describe(ServerLevel level, BlockPos pos)
    {
        IGrid grid = grid(level, pos);

        if (grid == null)
        {
            return null;
        }

        CompoundTag tag = new CompoundTag();
        tag.putInt("nodes", grid.size());
        tag.putBoolean("empty", grid.isEmpty());
        tag.putString("pivot", String.valueOf(grid.getPivot() == null ? null
                : grid.getPivot().getVisualRepresentation()));

        return tag;
    }

    private static IGrid grid(ServerLevel level, BlockPos pos)
    {
        BlockEntity blockEntity = level.getBlockEntity(pos);

        if (blockEntity instanceof IInWorldGridNodeHost host)
        {
            IGrid grid = fromNodeHost(host);

            if (grid != null)
            {
                return grid;
            }
        }

        IInWorldGridNodeHost host = AECapabilities.IN_WORLD_GRID_NODE_HOST.getCapability(level, pos,
                level.getBlockState(pos), level.getBlockEntity(pos), null);

        return host == null ? null : fromNodeHost(host);
    }

    private static IGrid fromNodeHost(IInWorldGridNodeHost host)
    {
        for (Direction side : Direction.values())
        {
            try
            {
                IGridNode node = host.getGridNode(side);

                if (node != null && node.getGrid() != null)
                {
                    return node.getGrid();
                }
            }
            catch (RuntimeException ignored)
            {

            }
        }

        try
        {
            IGridNode node = host.getGridNode(null);

            return node == null ? null : node.getGrid();
        }
        catch (RuntimeException ignored)
        {
            return null;
        }
    }
}
