package com.xiuming.xomnichain.chain;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;

public final class BlockFamily
{

    private static final Map<Block, String> CACHE = new HashMap<>();

    private BlockFamily()
    {
    }

    public static String of(Block block)
    {
        return CACHE.computeIfAbsent(block, BlockFamily::compute);
    }

    private static String compute(Block block)
    {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);

        if (id == null)
        {
            return "";
        }

        String path = id.getPath();
        int cut = path.lastIndexOf('_');

        if (cut <= 0)
        {
            return "";
        }

        return id.getNamespace() + ":" + path.substring(0, cut);
    }
}
