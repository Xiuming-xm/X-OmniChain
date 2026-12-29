package com.xiuming.xomnichain.chain;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class OreFamily
{

    private static final String[] PREFIXES = { "deepslate_", "slate_", "other_" };

    private OreFamily()
    {
    }

    public static String of(BlockState state)
    {
        return of(state.getBlock());
    }

    public static String of(Block block)
    {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);

        if (id == null)
        {
            return "";
        }

        String path = id.getPath();

        if (!path.endsWith("_ore"))
        {
            return "";
        }

        String base = path.substring(0, path.length() - 4);

        for (String prefix : PREFIXES)
        {
            if (base.startsWith(prefix))
            {
                base = base.substring(prefix.length());
                break;
            }
        }

        return base.isEmpty() ? "" : id.getNamespace() + ":" + base;
    }
}
