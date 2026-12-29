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
import net.minecraft.resources.Identifier;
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
        boolean hadPersisted = root.contains("PlayerPersisted");
        CompoundTag persisted = root.getCompoundOrEmpty("PlayerPersisted");

        if (root.contains(KEY))
        {
            persisted.put(KEY, root.getListOrEmpty(KEY));
            root.remove(KEY);
        }

        if (!hadPersisted)
        {
            root.put("PlayerPersisted", persisted);
        }

        return persisted;
    }

    public static List<Binding> all(ServerPlayer player)
    {
        List<Binding> out = new ArrayList<>();
        ListTag list = data(player).getListOrEmpty(KEY);

        for (int i = 0; i < list.size(); i++)
        {
            CompoundTag entry = list.getCompoundOrEmpty(i);
            Identifier id = Identifier.tryParse(entry.getStringOr("dim", ""));

            if (id == null)
            {
                continue;
            }

            BlockPos anchor = new BlockPos(entry.getIntOr("x", 0), entry.getIntOr("y", 0), entry.getIntOr("z", 0));
            List<BlockPos> members = new ArrayList<>();

            if (entry.contains("members"))
            {
                for (long packed : entry.getLongArray("members").orElse(new long[0]))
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
                backpack = ItemStack.CODEC.parse(
                        player.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE),
                        entry.get("backpack")).result().orElse(ItemStack.EMPTY);
            }

            out.add(new Binding(ResourceKey.create(Registries.DIMENSION, id), anchor,
                    entry.getIntOr("prio", 0), List.copyOf(members), entry.getBooleanOr("network", false),
                    entry.getStringOr("uuid", ""), backpack));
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
        ListTag list = data.getListOrEmpty(KEY);
        String dimension = player.level().dimension().identifier().toString();
        int result = Integer.MIN_VALUE;

        for (int i = 0; i < list.size(); i++)
        {
            CompoundTag entry = list.getCompoundOrEmpty(i);

            if (!dimension.equals(entry.getStringOr("dim", "")))
            {
                continue;
            }

            BlockPos entryPos = new BlockPos(entry.getIntOr("x", 0), entry.getIntOr("y", 0), entry.getIntOr("z", 0));

            if (!entryPos.equals(pos))
            {
                continue;
            }

            int priority = Math.max(MIN_PRIORITY, Math.min(MAX_PRIORITY, entry.getIntOr("prio", 0) + direction));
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
        return Math.max(MIN_PRIORITY, Math.min(MAX_PRIORITY, data(player).getIntOr(PENDING_KEY, 0)));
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
        ListTag list = data.getListOrEmpty(KEY);
        CompoundTag entry = new CompoundTag();
        entry.putInt("x", pos.getX());
        entry.putInt("y", pos.getY());
        entry.putInt("z", pos.getZ());
        entry.putString("dim", level.dimension().identifier().toString());

        entry.putInt("prio", Math.max(MIN_PRIORITY, Math.min(MAX_PRIORITY, priority)));

        if (!backpackUuid.isEmpty())
        {
            entry.putString("uuid", backpackUuid);
            ItemStack.CODEC.encodeStart(
                    player.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE),
                    backpackStack).result().ifPresent(tag -> entry.put("backpack", tag));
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
        ChunkForcer.releaseContainers(player.level().getServer(), player.getUUID());
    }

    public static boolean hasBindings(ServerPlayer player)
    {
        CompoundTag data = data(player);

        return data.contains(KEY) && !data.getListOrEmpty(KEY).isEmpty();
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
        ListTag list = data.getListOrEmpty(KEY);
        ListTag kept = new ListTag();
        String dimension = player.level().dimension().identifier().toString();
        boolean removed = false;

        for (int i = 0; i < list.size(); i++)
        {
            CompoundTag entry = list.getCompoundOrEmpty(i);
            BlockPos entryPos = new BlockPos(entry.getIntOr("x", 0), entry.getIntOr("y", 0), entry.getIntOr("z", 0));

            if (!removed && dimension.equals(entry.getStringOr("dim", "")) && contains(entry, entryPos, pos))
            {
                removed = true;
                continue;
            }

            kept.add(entry);
        }

        data.put(KEY, kept);

        if (removed)
        {
            ChunkForcer.releaseContainer(player.level(), pos, player.getUUID());
        }

        return removed;
    }

    private static boolean contains(CompoundTag entry, BlockPos anchor, BlockPos pos)
    {
        if (anchor.equals(pos))
        {
            return true;
        }

        if (!entry.contains("members"))
        {
            return false;
        }

        for (long packed : entry.getLongArray("members").orElse(new long[0]))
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
        ListTag list = data.getListOrEmpty(KEY);
        ListTag kept = new ListTag();
        String dimension = player.level().dimension().identifier().toString();

        for (int i = 0; i < list.size(); i++)
        {
            CompoundTag entry = list.getCompoundOrEmpty(i);

            if (!dimension.equals(entry.getStringOr("dim", "")))
            {
                kept.add(entry);
                continue;
            }

            BlockPos pos = new BlockPos(entry.getIntOr("x", 0), entry.getIntOr("y", 0), entry.getIntOr("z", 0));

            if (entry.contains("uuid") && !entry.getStringOr("uuid", "").isEmpty())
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
            else if (entry.getBooleanOr("network", false))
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

                if (entry.getBooleanOr("network", false))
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

    public static Identifier id(String path)
    {
        return Identifier.fromNamespaceAndPath("xomnichain", path);
    }
}
