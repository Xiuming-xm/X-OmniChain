package com.xiuming.xomnichain.chain;

import com.xiuming.xomnichain.platform.XocPlatform;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.config.ServerConfigStore;
import com.xiuming.xomnichain.config.XocConfig;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

public final class ChainBenchmark
{
    private static final boolean ENABLED = Boolean.getBoolean("xomnichain.selftest.chain");
    private static final int START_TICK = 200;
    private static final int PLATFORM_Y = 240;
    private static final int LAYERS = 8;
    private static final int RADIUS = 1;
    private static final int CHUNK_BASE = 20000;
    private static final int THROUGHPUT_BASE = 26000;
    private static final int CHUNK_WAIT_LIMIT = 2400;
    private static final int THROUGHPUT_WAIT_LIMIT = 1200;

    private static int phase;
    private static int wait;
    private static ServerLevel level;
    private static ServerPlayer player;
    private static BlockPos origin;
    private static ChainJob job;
    private static int loadedBefore;
    private static int chunkCount;
    private static int throughputExpected;
    private static int throughputChunkX;
    private static int throughputChunkZ;

    private ChainBenchmark()
    {
    }

    public static void tick(MinecraftServer server)
    {
        if (!ENABLED || phase >= 4)
        {
            return;
        }

        try
        {
            if (phase == 0)
            {
                if (server.getTickCount() < START_TICK)
                {
                    return;
                }

                if (beginChunkTest(server))
                {
                    phase = 1;
                    wait = 0;
                }
                else
                {
                    fail("chunk-test setup found no window with unloaded neighbours");
                }
            }
            else if (phase == 1)
            {
                wait++;

                if (wait > CHUNK_WAIT_LIMIT)
                {
                    fail("chunk-test timeout");
                    return;
                }

                pollChunkTest();
            }
            else if (phase == 2)
            {
                wait++;

                if (wait < 20)
                {
                    return;
                }

                if (beginThroughput(server))
                {
                    phase = 3;
                    wait = 0;
                }
                else
                {
                    fail("throughput setup failed");
                }
            }
            else if (phase == 3)
            {
                wait++;

                if (wait > THROUGHPUT_WAIT_LIMIT)
                {
                    fail("throughput timeout");
                    return;
                }

                pollThroughput();
            }
        }
        catch (Throwable error)
        {
            XOmniChain.LOGGER.error("[bench] exception", error);
            fail("exception: " + error);
        }
    }

    private static boolean beginChunkTest(MinecraftServer server) throws Exception
    {
        level = server.overworld();

        for (int attempt = 0; attempt < 12; attempt++)
        {
            int cx = CHUNK_BASE + attempt * 64;
            int cz = CHUNK_BASE + attempt * 64;
            level.getChunk(cx, cz);
            int loaded = countLoaded(cx, cz);

            if (loaded >= 9)
            {
                continue;
            }

            UUID uuid = UUID.randomUUID();
            player = XocPlatform.createFakePlayer(level, uuid, "xoc-bench");

            if (player == null)
            {
                fail("fake player unavailable on this loader");
                return false;
            }
            origin = new BlockPos(cx * 16 + 8, PLATFORM_Y, cz * 16 + 8);
            loadedBefore = loaded;
            level.setBlock(origin, Blocks.IRON_BLOCK.defaultBlockState(), 2);
            configure(false);
            preparePlayer();

            ChainJob started = startJob(origin, Blocks.IRON_BLOCK.defaultBlockState());

            if (started == null || started.scanner == null)
            {
                return false;
            }

            job = started;
            chunkCount = started.scanner.chunkCount();
            XOmniChain.LOGGER.info("[bench] chunk-test start origin={} loadedBefore={} chunks={}",
                    origin, loadedBefore, chunkCount);

            return true;
        }

        return false;
    }

    private static void pollChunkTest() throws Exception
    {
        if (ChainEngine.isRunning(player))
        {
            return;
        }

        if (job == null || job.scanner == null)
        {
            fail("chunk-test job missing");
            return;
        }

        int chunksDone = job.scanner.chunksDone();
        int unloaded = job.scanner.unloadedChunks();
        boolean ok = loadedBefore < 9 && chunksDone >= 9 && unloaded == 0;

        XOmniChain.LOGGER.info("[bench] async-chunk {} loadedBefore={} chunks={} done={} unloaded={} ticks={}",
                ok ? "PASS" : "FAIL", loadedBefore, chunkCount, chunksDone, unloaded,
                level.getGameTime() - job.startGameTime);

        cleanupOrigin();

        if (!ok)
        {
            fail("chunk-test assertion failed");
            return;
        }

        job = null;
        phase = 2;
        wait = 0;
    }

    private static boolean beginThroughput(MinecraftServer server) throws Exception
    {
        level = server.overworld();
        int cx = THROUGHPUT_BASE;
        int cz = THROUGHPUT_BASE;
        throughputChunkX = cx;
        throughputChunkZ = cz;

        for (int dx = -RADIUS; dx <= RADIUS; dx++)
        {
            for (int dz = -RADIUS; dz <= RADIUS; dz++)
            {
                level.getChunk(cx + dx, cz + dz);
            }
        }

        BlockState testBlock = Blocks.DIRT.defaultBlockState();

        for (int dx = -RADIUS; dx <= RADIUS; dx++)
        {
            for (int dz = -RADIUS; dz <= RADIUS; dz++)
            {
                int baseX = (cx + dx) * 16;
                int baseZ = (cz + dz) * 16;

                for (int x = 0; x < 16; x++)
                {
                    for (int z = 0; z < 16; z++)
                    {
                        for (int y = 0; y < LAYERS; y++)
                        {
                            level.setBlock(new BlockPos(baseX + x, PLATFORM_Y + y, baseZ + z), testBlock, 2);
                        }
                    }
                }
            }
        }

        origin = new BlockPos(cx * 16 + 8, PLATFORM_Y, cz * 16 + 8);
        int platform = countPlatform(Blocks.DIRT);
        int inChunks = countChunkBlocks(Blocks.DIRT);
        throughputExpected = inChunks;
        configure(true);
        preparePlayer();

        XOmniChain.LOGGER.info("[bench] throughput fill platform={} inChunks={}",
                platform, inChunks);
        ChainJob started = startJob(origin, testBlock);

        if (started == null || started.scanner == null)
        {
            return false;
        }

        job = started;
        XOmniChain.LOGGER.info("[bench] throughput start origin={} expected={} loadedChunks=9",
                origin, throughputExpected);

        return true;
    }

    private static void pollThroughput()
    {
        if (ChainEngine.isRunning(player))
        {
            return;
        }

        if (job == null)
        {
            fail("throughput job missing");
            return;
        }

        long ticks = Math.max(1L, level.getGameTime() - job.startGameTime);
        int displayed = job.displayDone();
        double seconds = ticks / 20.0D;
        double rate = seconds <= 0.0D ? 0.0D : displayed / seconds;
        int scanned = job.scanner == null ? -1 : job.scanner.chunksDone();
        int unloaded = job.scanner == null ? -1 : job.scanner.unloadedChunks();
        int remainingPlatform = countPlatform(Blocks.DIRT);
        int remainingInChunks = countChunkBlocks(Blocks.DIRT);
        boolean ok = displayed >= throughputExpected && unloaded == 0 && scanned >= 9;

        XOmniChain.LOGGER.info(
                "[bench] throughput {} done={} displayed={} expected={} ticks={} seconds={} rate={} blocks/s "
                        + "costUs={} spentMs={} scanned={} unloaded={} skipped={} refused={} errored={} total={} "
                        + "remainingPlatform={} remainingInChunks={}",
                ok ? "PASS" : "FAIL", job.done, displayed, throughputExpected, ticks,
                String.format(Locale.ROOT, "%.2f", seconds),
                String.format(Locale.ROOT, "%.0f", rate),
                job.breakAttempts == 0 ? 0 : job.breakNanos / job.breakAttempts / 1000L,
                job.breakNanos / 1_000_000L, scanned, unloaded, job.skipped, job.refused,
                job.errored, job.total, remainingPlatform, remainingInChunks);

        cleanupPlatform();
        ServerConfigStore.unload(player.getUUID());
        job = null;

        if (ok)
        {
            XOmniChain.LOGGER.info("[bench] DONE PASS");
            phase = 4;
        }
        else
        {
            fail("throughput assertion failed");
        }
    }

    private static void configure(boolean requireTool)
    {
        XocConfig cfg = ServerConfigStore.get(player);
        cfg.mode = ChainMode.BLAST;
        cfg.blastChunkRadius = RADIUS;
        cfg.blastWarnThreshold = Integer.MAX_VALUE;
        cfg.requireCorrectTool = requireTool;
        cfg.blocksPerTick = 1024;
        cfg.tickBudgetMs = 30;
        cfg.miningCooldownTicks = 0;
    }

    private static void preparePlayer()
    {
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(XOmniChain.CHAIN_TOOL));
        player.setPos(origin.getX() + 0.5D, origin.getY() + LAYERS + 2.0D, origin.getZ() + 0.5D);
    }

    private static ChainJob startJob(BlockPos pos, BlockState state) throws Exception
    {
        if (!ChainEngine.requestStart(player, pos, state, ChainAction.BREAK, null))
        {
            XOmniChain.LOGGER.warn("[bench] requestStart rejected at {}", pos);
            return null;
        }

        Field pendingField = ChainEngine.class.getDeclaredField("PENDING");
        pendingField.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<UUID, Object> pending = (Map<UUID, Object>) pendingField.get(null);
        Object pendingStart = pending.remove(player.getUUID());

        if (pendingStart == null)
        {
            return null;
        }

        Method start = ChainEngine.class.getDeclaredMethod("start", ServerPlayer.class, pendingStart.getClass());
        start.setAccessible(true);

        try
        {
            start.invoke(null, player, pendingStart);
        }
        catch (InvocationTargetException error)
        {
            XOmniChain.LOGGER.error("[bench] start rejected", error.getCause());
            return null;
        }

        return jobs().get(player.getUUID());
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, ChainJob> jobs() throws Exception
    {
        Field jobsField = ChainEngine.class.getDeclaredField("JOBS");
        jobsField.setAccessible(true);
        return (Map<UUID, ChainJob>) jobsField.get(null);
    }

    private static int countLoaded(int cx, int cz)
    {
        int loaded = 0;

        for (int dx = -RADIUS; dx <= RADIUS; dx++)
        {
            for (int dz = -RADIUS; dz <= RADIUS; dz++)
            {
                if (level.getChunkSource().getChunkNow(cx + dx, cz + dz) != null)
                {
                    loaded++;
                }
            }
        }

        return loaded;
    }

    private static void cleanupOrigin()
    {
        if (level != null && origin != null)
        {
            level.setBlock(origin, Blocks.AIR.defaultBlockState(), 2);
        }
    }

    private static int countPlatform(Block block)
    {
        int count = 0;

        for (int dx = -RADIUS; dx <= RADIUS; dx++)
        {
            for (int dz = -RADIUS; dz <= RADIUS; dz++)
            {
                int baseX = (throughputChunkX + dx) * 16;
                int baseZ = (throughputChunkZ + dz) * 16;

                for (int x = 0; x < 16; x++)
                {
                    for (int z = 0; z < 16; z++)
                    {
                        for (int y = 0; y < LAYERS; y++)
                        {
                            if (level.getBlockState(new BlockPos(baseX + x, PLATFORM_Y + y, baseZ + z))
                                    .is(block))
                            {
                                count++;
                            }
                        }
                    }
                }
            }
        }

        return count;
    }

    private static int countChunkBlocks(Block block)
    {
        int count = 0;
        int minY = level.getMinBuildHeight();
        int maxY = level.getMaxBuildHeight();

        for (int dx = -RADIUS; dx <= RADIUS; dx++)
        {
            for (int dz = -RADIUS; dz <= RADIUS; dz++)
            {
                int baseX = (throughputChunkX + dx) * 16;
                int baseZ = (throughputChunkZ + dz) * 16;

                for (int x = 0; x < 16; x++)
                {
                    for (int z = 0; z < 16; z++)
                    {
                        for (int y = minY; y < maxY; y++)
                        {
                            if (level.getBlockState(new BlockPos(baseX + x, y, baseZ + z)).is(block))
                            {
                                count++;
                            }
                        }
                    }
                }
            }
        }

        return count;
    }

    private static void cleanupPlatform()
    {
        if (level == null)
        {
            return;
        }

        if (throughputChunkX != 0 || throughputChunkZ != 0)
        {
            for (int dx = -RADIUS; dx <= RADIUS; dx++)
            {
                for (int dz = -RADIUS; dz <= RADIUS; dz++)
                {
                    int baseX = (throughputChunkX + dx) * 16;
                    int baseZ = (throughputChunkZ + dz) * 16;

                    for (int x = 0; x < 16; x++)
                    {
                        for (int z = 0; z < 16; z++)
                        {
                            for (int y = 0; y < LAYERS; y++)
                            {
                                level.setBlock(new BlockPos(baseX + x, PLATFORM_Y + y, baseZ + z),
                                        Blocks.AIR.defaultBlockState(), 2);
                            }
                        }
                    }
                }
            }
        }

        if (origin != null)
        {
            AABB box = new AABB(origin).inflate(64.0D, 48.0D, 64.0D);

            for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, box))
            {
                item.discard();
            }
        }
    }

    private static void fail(String reason)
    {
        XOmniChain.LOGGER.error("[bench] FAIL {}", reason);
        XOmniChain.LOGGER.info("[bench] DONE FAIL");
        phase = 5;
    }
}
