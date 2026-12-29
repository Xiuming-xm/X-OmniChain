package com.xiuming.xomnichain.chain;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.xiuming.xomnichain.config.ServerConfigStore;
import com.xiuming.xomnichain.config.XocConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

public final class DropCapture
{
    private static final ThreadLocal<Capture> CURRENT = new ThreadLocal<>();

    private static final Map<UUID, Origin> ORIGINS = new HashMap<>();

    private DropCapture()
    {
    }

    public record Origin(ServerPlayer player, BlockPos pos, List<ItemStack> drops)
    {
    }

    public static void expectOrigin(ServerPlayer player, BlockPos pos)
    {
        ORIGINS.put(player.getUUID(), new Origin(player, pos.immutable(), new ArrayList<>()));
    }

    public static Origin claimOrigin(ServerPlayer player, BlockPos pos)
    {
        Origin origin = ORIGINS.get(player.getUUID());

        return origin != null && origin.pos().equals(pos) ? origin : null;
    }

    public static Origin claimOriginAt(ServerLevel level, BlockPos pos)
    {
        for (Origin origin : ORIGINS.values())
        {
            if (origin.pos().equals(pos)
                    && origin.player().level().dimension().equals(level.dimension()))
            {
                return origin;
            }
        }

        return null;
    }

    public static List<ItemStack> takeOrigin(ServerPlayer player)
    {
        Origin origin = ORIGINS.remove(player.getUUID());

        return origin == null ? List.of() : origin.drops();
    }

    public static void flushStale()
    {
        if (ORIGINS.isEmpty())
        {
            return;
        }

        Iterator<Map.Entry<UUID, Origin>> it = ORIGINS.entrySet().iterator();

        while (it.hasNext())
        {
            Origin origin = it.next().getValue();

            if (ChainEngine.isBusy(origin.player()))
            {
                continue;
            }

            it.remove();

            if (origin.drops().isEmpty())
            {
                continue;
            }

            try
            {
                XocConfig cfg = ServerConfigStore.get(origin.player());
                DropRouter.route(origin.player(), origin.drops(), cfg.routeToContainers);
            }
            catch (RuntimeException e)
            {
                for (ItemStack stack : origin.drops())
                {
                    DropRouter.dropAtFeet(origin.player(), stack);
                }
            }

            DropRouter.releaseWhenIdle(origin.player());
        }
    }

    public static void begin(ServerPlayer player)
    {
        Capture capture = CURRENT.get();

        if (capture == null)
        {
            capture = new Capture(player);
            CURRENT.set(capture);
        }

        capture.depth++;
    }

    public static boolean isActive()
    {
        return CURRENT.get() != null;
    }

    public static ServerPlayer owner()
    {
        Capture capture = CURRENT.get();

        return capture == null ? null : capture.player;
    }

    public static void addDrop(ItemStack stack)
    {
        Capture capture = CURRENT.get();

        if (capture != null && !stack.isEmpty())
        {
            capture.drops.add(stack.copy());
        }
    }

    public static void addDropOwned(ItemStack stack)
    {
        Capture capture = CURRENT.get();

        if (capture != null && !stack.isEmpty())
        {
            capture.drops.add(stack);
        }
    }

    public static List<ItemStack> end()
    {
        Capture capture = CURRENT.get();

        if (capture == null)
        {
            return List.of();
        }

        capture.depth--;

        if (capture.depth > 0)
        {
            return List.of();
        }

        CURRENT.remove();

        return capture.drops;
    }

    private static final class Capture
    {
        private final ServerPlayer player;
        private final List<ItemStack> drops = new ArrayList<>();
        private int depth;

        private Capture(ServerPlayer player)
        {
            this.player = player;
        }
    }
}
