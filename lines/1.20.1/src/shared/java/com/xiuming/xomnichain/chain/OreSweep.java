package com.xiuming.xomnichain.chain;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

public final class OreSweep
{
    private OreSweep()
    {
    }

    public static boolean isOre(BlockState state)
    {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());

        return id != null && id.getPath().endsWith("_ore");
    }

    public static int append(ServerLevel level, BlockPos origin, BlockState originState,
                             int radius, List<BlockPos> out, int limit)
    {
        if (radius <= 0 || !isOre(originState))
        {
            return 0;
        }

        ResourceLocation originId = BuiltInRegistries.BLOCK.getKey(originState.getBlock());

        if (originId == null)
        {
            return 0;
        }

        String namespace = originId.getNamespace();
        Set<BlockPos> known = new HashSet<>(out);
        List<BlockPos> added = new ArrayList<>();

        for (int dx = -radius; dx <= radius; dx++)
        {
            for (int dy = -radius; dy <= radius; dy++)
            {
                for (int dz = -radius; dz <= radius; dz++)
                {
                    if (out.size() + added.size() >= limit)
                    {
                        break;
                    }

                    BlockPos pos = origin.offset(dx, dy, dz);

                    if (!known.add(pos) || !level.isLoaded(pos))
                    {
                        continue;
                    }

                    BlockState state = level.getBlockState(pos);

                    if (!isOre(state))
                    {
                        continue;
                    }

                    ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());

                    if (id != null && namespace.equals(id.getNamespace()))
                    {
                        added.add(pos);
                    }
                }
            }
        }

        out.addAll(added);

        return added.size();
    }
}
