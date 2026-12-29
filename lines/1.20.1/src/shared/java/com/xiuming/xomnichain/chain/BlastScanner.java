package com.xiuming.xomnichain.chain;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import com.xiuming.xomnichain.config.XocConfig;
import net.minecraft.core.BlockPos;
import com.mojang.datafixers.util.Either;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ChunkStatus;

public final class BlastScanner
{

    public static final int MAX_QUEUE = 1 << 20;

    private static final int LOOKAHEAD = 16;

    private static final int GIVE_UP_TICKS = 1200;

    private final ServerLevel level;
    private final XocConfig cfg;
    private final java.util.function.Predicate<BlockState> matcher;
    private final UUID owner;
    private final List<ChunkPos> chunks;

    private final ChunkPos center;

    private final int[] sectionOrder;

    private final boolean[] finished;
    private final int[] sectionCursor;
    private final int[] waitTicks;

    private final boolean[] failureLogged;

    private final Map<Integer, CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>>> loading =
            new HashMap<>();

    private int cursor;

    private int scannedChunks;

    private boolean done;
    private boolean truncated;

    private int matched;

    private boolean spilled;

    private boolean streaming;

    private int unloaded;

    public BlastScanner(ServerLevel level, BlockPos origin, XocConfig cfg,
                        java.util.function.Predicate<BlockState> matcher, UUID owner)
    {
        this.level = level;
        this.cfg = cfg;
        this.matcher = matcher;
        this.owner = owner;
        this.center = new ChunkPos(origin);
        this.chunks = chunkOrder(this.center, cfg.blastChunkRadius);
        this.finished = new boolean[this.chunks.size()];
        this.sectionCursor = new int[this.chunks.size()];
        this.waitTicks = new int[this.chunks.size()];
        this.failureLogged = new boolean[this.chunks.size()];
        this.sectionOrder = sectionOrder(origin.getY());
    }

    private static List<ChunkPos> chunkOrder(ChunkPos center, int radius)
    {
        List<ChunkPos> out = new ArrayList<>((2 * radius + 1) * (2 * radius + 1));

        for (int dx = -radius; dx <= radius; dx++)
        {
            for (int dz = -radius; dz <= radius; dz++)
            {
                out.add(new ChunkPos(center.x + dx, center.z + dz));
            }
        }

        out.sort(Comparator.comparingDouble(pos ->
        {
            double dx = pos.x - center.x;
            double dz = pos.z - center.z;

            return dx * dx + dz * dz;
        }));

        return out;
    }

    private int[] sectionOrder(int playerY)
    {
        int count = this.level.getSectionsCount();
        Integer[] order = new Integer[count];

        for (int i = 0; i < count; i++)
        {
            order[i] = i;
        }

        int playerSection = this.level.getSectionIndex(playerY);

        java.util.Arrays.sort(order, Comparator.comparingInt(i -> Math.abs(i - playerSection)));

        int[] out = new int[count];

        for (int i = 0; i < count; i++)
        {
            out[i] = order[i];
        }

        return out;
    }

    public boolean isDone()
    {
        return this.done;
    }

    public boolean isTruncated()
    {
        return false;
    }

    public int matched()
    {
        return this.matched;
    }

    public boolean isStreaming()
    {
        return this.streaming;
    }

    public boolean spilled()
    {
        return this.spilled;
    }

    public void beginStreaming()
    {
        if (!this.spilled)
        {
            return;
        }

        java.util.Arrays.fill(this.finished, false);
        java.util.Arrays.fill(this.sectionCursor, 0);
        java.util.Arrays.fill(this.waitTicks, 0);
        java.util.Arrays.fill(this.failureLogged, false);
        this.loading.clear();
        this.cursor = 0;
        this.scannedChunks = 0;
        this.done = false;
        this.matched = 0;
        this.spilled = false;
        this.truncated = false;
        this.unloaded = 0;
        this.streaming = true;
    }

    public int chunkCount()
    {
        return this.chunks.size();
    }

    public ChunkPos waitingChunk()
    {
        if (this.done || this.cursor >= this.chunks.size())
        {
            return null;
        }

        ChunkPos pos = this.chunks.get(this.cursor);

        return this.level.getChunkSource().getChunkNow(pos.x, pos.z) == null ? pos : null;
    }

    public int waitedTicks()
    {
        return this.cursor < this.waitTicks.length ? this.waitTicks[this.cursor] : 0;
    }

    public int unloadedChunks()
    {
        return this.unloaded;
    }

    public void pendingChunks(int max, java.util.List<ChunkPos> out)
    {
        out.clear();

        if (this.done || this.cursor >= this.chunks.size())
        {
            return;
        }

        ChunkPos first = this.chunks.get(this.cursor);
        double hereDx = first.x - this.center.x;
        double hereDz = first.z - this.center.z;
        double here = hereDx * hereDx + hereDz * hereDz;

        for (int i = this.cursor; i < this.chunks.size() && out.size() < max; i++)
        {
            if (this.finished[i])
            {
                continue;
            }

            ChunkPos pos = this.chunks.get(i);
            double dx = pos.x - this.center.x;
            double dz = pos.z - this.center.z;

            if (dx * dx + dz * dz > here + 0.5D)
            {
                break;
            }

            out.add(pos);
        }

        for (int i = this.cursor; i < this.chunks.size() && out.size() < max; i++)
        {
            if (this.finished[i] == false && out.contains(this.chunks.get(i)) == false)
            {
                out.add(this.chunks.get(i));
            }
        }
    }

    public int chunksDone()
    {
        return this.done ? this.chunks.size() : this.scannedChunks;
    }

    public void scan(long deadlineNanos, Collection<BlockPos> out)
    {
        if (this.done)
        {
            return;
        }

        if (this.streaming && out.size() >= MAX_QUEUE)
        {

            this.advanceCursor();

            return;
        }

        int windowEnd = Math.min(this.chunks.size(), this.cursor + LOOKAHEAD);

        for (int i = this.cursor; i < windowEnd; i++)
        {
            if (this.finished[i])
            {
                continue;
            }

            ChunkPos pos = this.chunks.get(i);

            ChunkForcer.ensureOne(this.level, pos, this.owner);

            LevelChunk chunk = this.level.getChunkSource().getChunkNow(pos.x, pos.z);

            if (chunk == null)
            {

                this.waitTicks[i]++;

                if (i == this.cursor && this.waitTicks[i] > GIVE_UP_TICKS)
                {
                    com.xiuming.xomnichain.XOmniChain.LOGGER.warn(
                            "[chain] chunk {},{} never loaded, skipped", pos.x, pos.z);
                    this.unloaded++;
                    this.finished[i] = true;
                    this.loading.remove(i);
                    continue;
                }

                chunk = this.pollChunk(i, pos);

                if (chunk == null)
                {
                    continue;
                }
            }

            this.waitTicks[i] = 0;
            this.finished[i] = this.scanChunk(chunk, pos, i, out, deadlineNanos);

            if (this.finished[i])
            {
                this.scannedChunks++;
                this.loading.remove(i);
            }

            if (System.nanoTime() > deadlineNanos)
            {
                break;
            }
        }

        this.advanceCursor();
    }

    private LevelChunk pollChunk(int index, ChunkPos pos)
    {
        CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>> future = this.loading.get(index);

        if (future == null)
        {
            ChunkForcer.ensureOne(this.level, pos, this.owner);

            try
            {
                future = this.level.getChunkSource().getChunkFuture(pos.x, pos.z, ChunkStatus.FULL, true);
                this.loading.put(index, future);
            }
            catch (RuntimeException e)
            {
                this.logLoadFailure(index, pos, e.toString());
                return null;
            }
        }

        if (!future.isDone())
        {
            return null;
        }

        this.loading.remove(index);

        try
        {
            Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure> result = future.join();

            if (result == null)
            {
                this.logLoadFailure(index, pos, "null chunk result");
                return null;
            }

            ChunkAccess access = result.left().orElse(null);

            if (access == null)
            {
                this.logLoadFailure(index, pos,
                        result.right().map(Object::toString).orElse("chunk load failed"));
                return null;
            }

            if (access instanceof LevelChunk levelChunk)
            {
                return levelChunk;
            }

            this.logLoadFailure(index, pos,
                    "unexpected chunk type " + (access == null ? "null" : access.getClass().getName()));
            return null;
        }
        catch (RuntimeException e)
        {
            this.logLoadFailure(index, pos, e.toString());
            return null;
        }
    }

    private void logLoadFailure(int index, ChunkPos pos, String reason)
    {
        if (index < 0 || index >= this.failureLogged.length || this.failureLogged[index])
        {
            return;
        }

        this.failureLogged[index] = true;
        com.xiuming.xomnichain.XOmniChain.LOGGER.warn(
                "[chain] scan: chunk {},{} async load failed: {}", pos.x, pos.z, reason);
    }

    private void advanceCursor()
    {
        while (this.cursor < this.chunks.size() && this.finished[this.cursor])
        {
            this.cursor++;
        }

        if (this.cursor >= this.chunks.size())
        {
            this.done = true;
        }
    }

    private boolean scanChunk(LevelChunk chunk, ChunkPos pos, int index, Collection<BlockPos> out,
                             long deadlineNanos)
    {
        LevelChunkSection[] sections = chunk.getSections();
        int baseX = pos.getMinBlockX();
        int baseZ = pos.getMinBlockZ();
        int cursor = this.sectionCursor[index];

        for (; cursor < this.sectionOrder.length; cursor++)
        {
            int sectionIndex = this.sectionOrder[cursor];

            if (sectionIndex >= sections.length)
            {
                continue;
            }

            LevelChunkSection section = sections[sectionIndex];

            if (section != null && !section.hasOnlyAir() && section.maybeHas(this.matcher))
            {
                int baseY = chunk.getSectionYFromSectionIndex(sectionIndex) << 4;
                BlockState first = section.getBlockState(0, 0, 0);

                boolean uniform = !section.maybeHas(other -> other != first);

                if (uniform && this.matcher.test(first))
                {
                    for (int x = 0; x < 16; x++)
                    {
                        for (int z = 0; z < 16; z++)
                        {
                            for (int y = 0; y < 16; y++)
                            {
                                collect(out, baseX + x, baseY + y, baseZ + z);
                            }
                        }
                    }
                }
                else
                {
                    for (int x = 0; x < 16; x++)
                    {
                        for (int z = 0; z < 16; z++)
                        {
                            for (int y = 0; y < 16; y++)
                            {
                                if (this.matcher.test(section.getBlockState(x, y, z)))
                                {
                                    collect(out, baseX + x, baseY + y, baseZ + z);
                                }
                            }
                        }
                    }
                }
            }

            if (System.nanoTime() > deadlineNanos)
            {
                this.sectionCursor[index] = cursor + 1;

                return false;
            }

            if (this.streaming && out.size() >= MAX_QUEUE)
            {

                this.sectionCursor[index] = cursor + 1;

                return false;
            }
        }

        this.sectionCursor[index] = this.sectionOrder.length;

        return true;
    }

    private void collect(Collection<BlockPos> out, int x, int y, int z)
    {
        this.matched++;

        if (this.streaming || out.size() < MAX_QUEUE)
        {
            out.add(new BlockPos(x, y, z));
        }
        else
        {
            this.spilled = true;
        }
    }
}
