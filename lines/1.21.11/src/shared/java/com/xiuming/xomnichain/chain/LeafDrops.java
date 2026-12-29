package com.xiuming.xomnichain.chain;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.xiuming.xomnichain.config.ServerConfigStore;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

public final class LeafDrops
{

    private static final int EXPIRE_TICKS = 200;

    private static final int PAD = 8;

    private static final int MAX_PENDING = 1024;

    public record Bounds(int minX, int minY, int minZ, int maxX, int maxY, int maxZ)
    {
        public boolean contains(BlockPos pos, int pad)
        {
            return pos.getX() >= this.minX - pad && pos.getX() <= this.maxX + pad
                    && pos.getY() >= this.minY - pad && pos.getY() <= this.maxY + pad
                    && pos.getZ() >= this.minZ - pad && pos.getZ() <= this.maxZ + pad;
        }

        public Bounds expand(int pad)
        {
            return new Bounds(this.minX - pad, this.minY - pad, this.minZ - pad,
                    this.maxX + pad, this.maxY + pad, this.maxZ + pad);
        }
    }

    private static final class Window
    {
        private final ResourceKey<Level> dimension;
        private int minX;
        private int minY;
        private int minZ;
        private int maxX;
        private int maxY;
        private int maxZ;
        private long expire;

        private Window(ResourceKey<Level> dimension, BlockPos origin)
        {
            this.dimension = dimension;
            this.minX = this.maxX = origin.getX();
            this.minY = this.maxY = origin.getY();
            this.minZ = this.maxZ = origin.getZ();
        }

        private void grow(BlockPos pos)
        {
            this.minX = Math.min(this.minX, pos.getX());
            this.maxX = Math.max(this.maxX, pos.getX());
            this.minY = Math.min(this.minY, pos.getY());
            this.maxY = Math.max(this.maxY, pos.getY());
            this.minZ = Math.min(this.minZ, pos.getZ());
            this.maxZ = Math.max(this.maxZ, pos.getZ());
        }

        private boolean contains(BlockPos pos)
        {
            return pos.getX() >= this.minX - PAD && pos.getX() <= this.maxX + PAD
                    && pos.getY() >= this.minY - PAD && pos.getY() <= this.maxY + PAD
                    && pos.getZ() >= this.minZ - PAD && pos.getZ() <= this.maxZ + PAD;
        }

        private Bounds bounds()
        {
            return new Bounds(this.minX, this.minY, this.minZ, this.maxX, this.maxY, this.maxZ);
        }
    }

    private static final Map<UUID, Window> WINDOWS = new HashMap<>();
    private static final Map<UUID, List<ItemStack>> PENDING = new HashMap<>();

    private LeafDrops()
    {
    }

    public static void open(ServerPlayer player, BlockPos origin)
    {
        Window window = new Window(player.level().dimension(), origin);
        window.expire = now(player) + EXPIRE_TICKS;
        WINDOWS.put(player.getUUID(), window);
    }

    public static void extend(ServerPlayer player, BlockPos pos)
    {
        Window window = WINDOWS.get(player.getUUID());

        if (window == null || !window.dimension.equals(player.level().dimension()))
        {
            open(player, pos);

            return;
        }

        window.grow(pos);
        window.expire = Math.max(window.expire, now(player) + EXPIRE_TICKS);
    }

    public static Bounds bounds(ServerPlayer player)
    {
        Window window = WINDOWS.get(player.getUUID());

        return window == null ? null : window.bounds();
    }

    public static boolean capture(ServerLevel level, BlockPos pos, BlockState state, ServerPlayer breaker,
                                  List<ItemEntity> drops)
    {
        if (WINDOWS.isEmpty() || breaker != null)
        {
            return false;
        }

        if (drops.isEmpty() || !state.is(BlockTags.LEAVES))
        {
            return false;
        }

        List<ItemStack> target = target(level, pos);

        if (target == null)
        {
            return false;
        }

        for (ItemEntity entity : drops)
        {
            if (!entity.getItem().isEmpty())
            {
                target.add(entity.getItem().copy());
            }
        }

        return true;
    }

    public static boolean captureStack(ServerLevel level, BlockPos pos, ItemStack stack)
    {
        if (WINDOWS.isEmpty() || level == null || stack.isEmpty())
        {
            return false;
        }

        if (!level.getBlockState(pos).is(BlockTags.LEAVES))
        {
            return false;
        }

        List<ItemStack> target = target(level, pos);

        if (target == null)
        {
            return false;
        }

        target.add(stack.copy());

        return true;
    }

    private static List<ItemStack> target(ServerLevel level, BlockPos pos)
    {
        long now = level.getGameTime();

        for (Map.Entry<UUID, Window> entry : WINDOWS.entrySet())
        {
            Window window = entry.getValue();

            if (!window.dimension.equals(level.dimension()) || now > window.expire
                    || !window.contains(pos))
            {
                continue;
            }

            ServerPlayer player = level.getServer() == null
                    ? null
                    : level.getServer().getPlayerList().getPlayer(entry.getKey());

            if (player == null || !ServerConfigStore.get(player).leafDropCapture)
            {
                continue;
            }

            List<ItemStack> target = PENDING.computeIfAbsent(entry.getKey(), key -> new ArrayList<>(8));

            if (target.size() >= MAX_PENDING)
            {

                return null;
            }

            return target;
        }

        return null;
    }

    public static void tick(MinecraftServer server)
    {
        if (!PENDING.isEmpty())
        {
            Iterator<Map.Entry<UUID, List<ItemStack>>> iterator = PENDING.entrySet().iterator();

            while (iterator.hasNext())
            {
                Map.Entry<UUID, List<ItemStack>> entry = iterator.next();
                iterator.remove();

                ServerPlayer player = server == null
                        ? null
                        : server.getPlayerList().getPlayer(entry.getKey());

                if (player == null)
                {
                    continue;
                }

                route(player, entry.getValue());
            }
        }

        if (!WINDOWS.isEmpty())
        {
            long now = server == null ? Long.MAX_VALUE : server.overworld().getGameTime();
            WINDOWS.entrySet().removeIf(entry -> now > entry.getValue().expire);
        }
    }

    public static void clear(ServerPlayer player)
    {
        WINDOWS.remove(player.getUUID());

        List<ItemStack> pending = PENDING.remove(player.getUUID());

        if (pending != null && !pending.isEmpty())
        {
            route(player, pending);
        }
    }

    private static void route(ServerPlayer player, List<ItemStack> stacks)
    {
        if (stacks.isEmpty())
        {
            return;
        }

        try
        {
            DropRouter.route(player, stacks, ServerConfigStore.get(player).routeToContainers);
        }
        catch (RuntimeException | LinkageError e)
        {
            for (ItemStack stack : stacks)
            {
                DropRouter.dropAtFeet(player, stack);
            }
        }
    }

    private static long now(ServerPlayer player)
    {
        return player.level().getServer() == null ? 0L : player.level().getServer().overworld().getGameTime();
    }
}
