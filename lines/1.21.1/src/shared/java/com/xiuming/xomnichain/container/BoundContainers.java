package com.xiuming.xomnichain.container;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.chain.ChunkForcer;
import com.xiuming.xomnichain.compat.ae2.Ae2Bridge;
import com.xiuming.xomnichain.compat.backpack.BackpackBridge;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import com.xiuming.xomnichain.net.XocNet;
import com.xiuming.xomnichain.platform.XocPlatform;
import com.xiuming.xomnichain.platform.FluidHandler;
import com.xiuming.xomnichain.platform.ItemHandler;

public final class BoundContainers
{

    private static final String KEY = "xomnichain:containers";

    private static final String PENDING_KEY = "xomnichain:bind_prio";

    public static final Direction[] SIDES = {
            Direction.UP, Direction.NORTH, Direction.SOUTH,
            Direction.EAST, Direction.WEST, Direction.DOWN
    };

    public static final int MIN_PRIORITY = -2048;
    public static final int MAX_PRIORITY = 2048;

    public record Binding(ResourceKey<Level> dimension, BlockPos pos, int priority, List<BlockPos> members,
                          boolean network, String uuid, ItemStack backpack)
    {
        public Binding(ResourceKey<Level> dimension, BlockPos pos, int priority, List<BlockPos> members)
        {
            this(dimension, pos, priority, members, false, "", ItemStack.EMPTY);
        }

        public Binding(ResourceKey<Level> dimension, BlockPos pos, int priority, List<BlockPos> members,
                       boolean network)
        {
            this(dimension, pos, priority, members, network, "", ItemStack.EMPTY);
        }

        public Binding(ResourceKey<Level> dimension, BlockPos pos, int priority)
        {
            this(dimension, pos, priority, List.of(pos), false, "", ItemStack.EMPTY);
        }

        public boolean isBackpack()
        {
            return this.uuid != null && !this.uuid.isEmpty();
        }

        public List<BlockPos> positions()
        {
            return this.members.isEmpty() ? List.of(this.pos) : this.members;
        }
    }

    private BoundContainers()
    {
    }

    private static CompoundTag data(ServerPlayer player)
    {
        CompoundTag root = XocPlatform.playerPersisted(player);
        CompoundTag persisted = root.getCompound("PlayerPersisted");

        if (root.contains(KEY, Tag.TAG_LIST))
        {
            persisted.put(KEY, root.getList(KEY, Tag.TAG_COMPOUND));
            root.remove(KEY);
        }

        if (root.get("PlayerPersisted") != persisted)
        {
            root.put("PlayerPersisted", persisted);
        }

        return persisted;
    }

    public static List<Binding> all(ServerPlayer player)
    {
        List<Binding> out = new ArrayList<>();
        ListTag list = data(player).getList(KEY, Tag.TAG_COMPOUND);

        for (int i = 0; i < list.size(); i++)
        {
            CompoundTag entry = list.getCompound(i);
            ResourceLocation id = ResourceLocation.tryParse(entry.getString("dim"));

            if (id == null)
            {
                continue;
            }

            BlockPos anchor = new BlockPos(entry.getInt("x"), entry.getInt("y"), entry.getInt("z"));
            List<BlockPos> members = new ArrayList<>();

            if (entry.contains("members", Tag.TAG_LONG_ARRAY))
            {
                for (long packed : entry.getLongArray("members"))
                {
                    members.add(BlockPos.of(packed));
                }
            }

            if (members.isEmpty())
            {
                members.add(anchor);
            }

            ItemStack backpack = ItemStack.EMPTY;

            if (entry.contains("backpack"))
            {
                backpack = ItemStack.parse(player.registryAccess(), entry.get("backpack"))
                        .orElse(ItemStack.EMPTY);
            }

            out.add(new Binding(ResourceKey.create(Registries.DIMENSION, id), anchor,
                    entry.getInt("prio"), List.copyOf(members), entry.getBoolean("network"),
                    entry.getString("uuid"), backpack));
        }

        return out;
    }

    public static List<BlockPos> get(ServerPlayer player)
    {
        ResourceKey<Level> here = player.level().dimension();
        List<BlockPos> out = new ArrayList<>();

        for (Binding binding : all(player))
        {
            if (binding.dimension().equals(here))
            {
                out.add(binding.pos());
            }
        }

        return out;
    }

    public static List<BlockPos> sorted(ServerPlayer player)
    {
        List<BlockPos> list = get(player);
        BlockPos origin = player.blockPosition();
        list.sort(Comparator.comparingDouble(pos -> pos.distSqr(origin)));

        return list;
    }

    public static List<Binding> sortedAll(ServerPlayer player)
    {
        List<Binding> list = all(player);
        ResourceKey<Level> here = player.level().dimension();
        BlockPos origin = player.blockPosition();

        list.sort(Comparator
                .comparingInt(Binding::priority).reversed()
                .thenComparing((Binding binding) -> !binding.dimension().equals(here))
                .thenComparingDouble(binding -> binding.pos().distSqr(origin)));

        return list;
    }

    public record PriorityChange(int priority, boolean bound)
    {
    }

    public static PriorityChange cyclePriority(ServerPlayer player, int direction)
    {
        HitResult hit = player.pick(6.0D, 1.0F, false);
        BlockPos pos = null;

        if (hit instanceof BlockHitResult blockHit)
        {
            pos = blockHit.getBlockPos();
        }

        CompoundTag data = data(player);
        ListTag list = data.getList(KEY, Tag.TAG_COMPOUND);
        String dimension = player.level().dimension().location().toString();
        int result = Integer.MIN_VALUE;

        for (int i = 0; i < list.size(); i++)
        {
            CompoundTag entry = list.getCompound(i);

            if (!dimension.equals(entry.getString("dim")))
            {
                continue;
            }

            BlockPos entryPos = new BlockPos(entry.getInt("x"), entry.getInt("y"), entry.getInt("z"));

            if (!entryPos.equals(pos))
            {
                continue;
            }

            int priority = Math.max(MIN_PRIORITY, Math.min(MAX_PRIORITY, entry.getInt("prio") + direction));
            entry.putInt("prio", priority);
            result = priority;
            break;
        }

        if (result != Integer.MIN_VALUE)
        {
            data.put(KEY, list);

            return new PriorityChange(result, true);
        }

        int pending = Math.max(MIN_PRIORITY, Math.min(MAX_PRIORITY, pendingPriority(player) + direction));
        data.putInt(PENDING_KEY, pending);

        return new PriorityChange(pending, false);
    }

    public static int pendingPriority(ServerPlayer player)
    {
        return Math.max(MIN_PRIORITY, Math.min(MAX_PRIORITY, data(player).getInt(PENDING_KEY)));
    }

    public enum BindResult
    {

        OK,

        ALREADY,

        FAILED,

        AE_USE_TOOL
    }

    public static BindResult bind(ServerPlayer player, BlockPos pos)
    {
        return bind(player, pos, pendingPriority(player));
    }

    public static BindResult bind(ServerPlayer player, BlockPos pos, int priority)
    {
        Level level = player.level();

        boolean aeGridHost = level instanceof net.minecraft.server.level.ServerLevel serverLevel
                && Ae2Bridge.isAvailable() && Ae2Bridge.canBind(serverLevel, pos);

        if (aeGridHost)
        {
            XOmniChain.LOGGER.info("[chain] bind refused at {} ({}): AE grid host, use the chain tool",
                    pos, level.getBlockState(pos).getBlock());

            return BindResult.AE_USE_TOOL;
        }

        boolean items = handler(level, pos) != null;
        boolean fluid = BoundFluid.isContainer(level, pos);

        if (!items && !fluid)
        {

            net.minecraft.world.level.block.entity.BlockEntity entity = level.getBlockEntity(pos);

            XOmniChain.LOGGER.info("[chain] bind refused at {} ({}, {}): no item handler and no fluid handler",
                    pos, level.getBlockState(pos).getBlock(),
                    entity == null ? "no block entity" : entity.getClass().getName());

            return BindResult.FAILED;
        }

        XOmniChain.LOGGER.info("[chain] bind {} at {}: item={} fluid={} backpack={}",
                pos, level.getBlockState(pos).getBlock(), items, fluid,
                BackpackBridge.isBackpack(level, pos)
                        ? BackpackBridge.capture((ServerLevel) level, pos) : null);

        for (Binding existing : all(player))
        {
            if (existing.positions().contains(pos))
            {
                return BindResult.ALREADY;
            }
        }

        List<BlockPos> members = List.of(pos.immutable());

        if (com.xiuming.xomnichain.config.ServerConfigStore.get(player).bindWholeStructure)
        {
            List<BlockPos> scanned = MultiBlockScanner.scan(level, pos,
                    com.xiuming.xomnichain.config.ServerConfigStore.get(player).structureScanLimit);

            if (scanned.size() > 1)
            {
                members = List.copyOf(scanned);
            }
        }

        String backpackUuid = "";
        ItemStack backpackStack = ItemStack.EMPTY;

        if (level instanceof ServerLevel serverLevel)
        {
            BackpackBridge.Capture capture = BackpackBridge.capture(serverLevel, pos);

            if (capture != null)
            {
                backpackUuid = capture.uuid().toString();
                backpackStack = capture.stack();
            }
        }

        CompoundTag data = data(player);
        ListTag list = data.getList(KEY, Tag.TAG_COMPOUND);
        CompoundTag entry = new CompoundTag();
        entry.putInt("x", pos.getX());
        entry.putInt("y", pos.getY());
        entry.putInt("z", pos.getZ());
        entry.putString("dim", level.dimension().location().toString());

        entry.putInt("prio", Math.max(MIN_PRIORITY, Math.min(MAX_PRIORITY, priority)));

        if (!backpackUuid.isEmpty())
        {
            entry.putString("uuid", backpackUuid);
            entry.put("backpack", backpackStack.save(player.registryAccess()));
        }

        long[] packed = new long[members.size()];

        for (int i = 0; i < packed.length; i++)
        {
            packed[i] = members.get(i).asLong();
        }

        entry.putLongArray("members", packed);

        list.add(entry);
        data.put(KEY, list);

        return BindResult.OK;
    }

    public static void unbindAll(ServerPlayer player)
    {
        data(player).remove(KEY);
        ChunkForcer.releaseContainers(player.getServer(), player.getUUID());
    }

    public static boolean hasBindings(ServerPlayer player)
    {
        CompoundTag data = data(player);

        return data.contains(KEY, Tag.TAG_LIST) && !data.getList(KEY, Tag.TAG_COMPOUND).isEmpty();
    }

    public static boolean isBound(ServerPlayer player, BlockPos pos)
    {
        for (Binding binding : all(player))
        {
            if (binding.positions().contains(pos))
            {
                return true;
            }
        }

        return false;
    }

    public static int sizeOf(ServerPlayer player, BlockPos pos)
    {
        for (Binding binding : all(player))
        {
            if (binding.positions().contains(pos))
            {
                return binding.positions().size();
            }
        }

        return 0;
    }

    public static boolean unbind(ServerPlayer player, BlockPos pos)
    {
        CompoundTag data = data(player);
        ListTag list = data.getList(KEY, Tag.TAG_COMPOUND);
        ListTag kept = new ListTag();
        String dimension = player.level().dimension().location().toString();
        boolean removed = false;

        for (int i = 0; i < list.size(); i++)
        {
            CompoundTag entry = list.getCompound(i);
            BlockPos entryPos = new BlockPos(entry.getInt("x"), entry.getInt("y"), entry.getInt("z"));

            if (!removed && dimension.equals(entry.getString("dim")) && contains(entry, entryPos, pos))
            {
                removed = true;
                continue;
            }

            kept.add(entry);
        }

        data.put(KEY, kept);

        if (removed)
        {
            ChunkForcer.releaseContainer(player.serverLevel(), pos, player.getUUID());
        }

        return removed;
    }

    private static boolean contains(CompoundTag entry, BlockPos anchor, BlockPos pos)
    {
        if (anchor.equals(pos))
        {
            return true;
        }

        if (!entry.contains("members", Tag.TAG_LONG_ARRAY))
        {
            return false;
        }

        for (long packed : entry.getLongArray("members"))
        {
            if (BlockPos.of(packed).equals(pos))
            {
                return true;
            }
        }

        return false;
    }

    public static void sync(ServerPlayer player)
    {
        List<BlockPos> positions = new ArrayList<>();
        List<Integer> priorities = new ArrayList<>();
        ResourceKey<Level> here = player.level().dimension();

        for (Binding binding : all(player))
        {
            if (binding.dimension().equals(here))
            {
                positions.add(binding.pos());
                priorities.add(binding.priority());
            }
        }

        XocNet.sendToPlayer(player,
                new com.xiuming.xomnichain.net.BoundSyncPayload(positions, priorities,
                        pendingPriority(player)));
    }

    public static ItemHandler handler(Level level, BlockPos pos)
    {
        for (Direction side : SIDES)
        {
            ItemHandler handler = XocPlatform.itemHandler(level, pos, side);

            if (handler != null)
            {
                return handler;
            }
        }

        return null;
    }

    public static boolean isValid(Level level, BlockPos pos)
    {

        return level.isLoaded(pos) && (handler(level, pos) != null || BoundFluid.isContainer(level, pos));
    }

    public static FluidHandler fluidHandler(Level level, BlockPos pos)
    {
        return BoundFluid.handler(level, pos);
    }

    private static int pruneTicks;

    public static void tickPrune(net.minecraft.server.MinecraftServer server)
    {
        if (++pruneTicks < 100)
        {
            return;
        }

        pruneTicks = 0;

        for (ServerPlayer player : server.getPlayerList().getPlayers())
        {
            if (!hasBindings(player))
            {
                continue;
            }

            if (prune(player))
            {
                sync(player);
            }
        }
    }

    public static boolean prune(ServerPlayer player)
    {
        CompoundTag data = data(player);
        ListTag list = data.getList(KEY, Tag.TAG_COMPOUND);
        ListTag kept = new ListTag();
        String dimension = player.level().dimension().location().toString();

        for (int i = 0; i < list.size(); i++)
        {
            CompoundTag entry = list.getCompound(i);

            if (!dimension.equals(entry.getString("dim")))
            {
                kept.add(entry);
                continue;
            }

            BlockPos pos = new BlockPos(entry.getInt("x"), entry.getInt("y"), entry.getInt("z"));

            if (entry.contains("uuid") && !entry.getString("uuid").isEmpty())
            {
                kept.add(entry);
                continue;
            }

            boolean loaded = player.level().isLoaded(pos);
            boolean keep;

            if (!loaded)
            {

                keep = true;
            }
            else if (entry.getBoolean("network"))
            {

                keep = false;
            }
            else
            {
                keep = handler(player.level(), pos) != null
                        || BoundFluid.isContainer(player.level(), pos);
            }

            if (keep)
            {
                kept.add(entry);
            }
            else
            {

                if (entry.getBoolean("network"))
                {
                    XOmniChain.LOGGER.info("[chain] prune dropped legacy AE binding at {}: "
                            + "networks are bound with the chain tool now", pos);
                }
                else
                {
                    XOmniChain.LOGGER.info("[chain] prune dropped binding at {} ({}): "
                                    + "block gone or no longer storage",
                            pos, player.level().getBlockState(pos).getBlock());
                }
            }
        }

        data.put(KEY, kept);

        return kept.size() != list.size();
    }

    public static ResourceLocation id(String path)
    {
        return ResourceLocation.fromNamespaceAndPath("xomnichain", path);
    }
}
