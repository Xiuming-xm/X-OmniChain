package com.xiuming.xomnichain.client.config;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public final class BlockNameFilter
{
    private BlockNameFilter()
    {
    }

    public static List<String> resolve(List<String> terms)
    {
        Set<String> out = new LinkedHashSet<>();

        if (terms == null || terms.isEmpty())
        {
            return new ArrayList<>(out);
        }

        List<String> needles = new ArrayList<>(terms.size());

        for (String term : terms)
        {
            String trimmed = term == null ? "" : term.trim();

            if (!trimmed.isEmpty())
            {
                needles.add(trimmed.toLowerCase(Locale.ROOT));
            }
        }

        if (needles.isEmpty())
        {
            return new ArrayList<>(out);
        }

        for (Block block : BuiltInRegistries.BLOCK)
        {
            if (block == Blocks.AIR || block == Blocks.CAVE_AIR || block == Blocks.VOID_AIR)
            {
                continue;
            }

            ResourceLocation key = BuiltInRegistries.BLOCK.getKey(block);
            String id = key.toString();
            String lowerId = id.toLowerCase(Locale.ROOT);
            boolean matched = false;

            for (String needle : needles)
            {
                if (lowerId.contains(needle))
                {
                    matched = true;
                    break;
                }
            }

            if (!matched)
            {

                String name = block.getName().getString().toLowerCase(Locale.ROOT);

                for (String needle : needles)
                {
                    if (name.contains(needle))
                    {
                        matched = true;
                        break;
                    }
                }
            }

            if (matched)
            {
                out.add(id);
            }
        }

        return new ArrayList<>(out);
    }
}
