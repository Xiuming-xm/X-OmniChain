package com.xiuming.xomnichain.config;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class ChainGroup
{
    public String id;
    public boolean normal = true;
    public boolean blast = true;
    public final List<String> blocks = new ArrayList<>();
    public final List<String> tags = new ArrayList<>();

    private transient List<TagKey<Block>> resolvedTags;
    private transient List<Block> resolvedBlocks;
    private transient java.util.Map<Block, Boolean> cache;

    public ChainGroup()
    {
    }

    public ChainGroup(String id)
    {
        this.id = id;
    }

    public ChainGroup addBlocks(String... ids)
    {
        java.util.Collections.addAll(this.blocks, ids);
        this.invalidate();

        return this;
    }

    public ChainGroup addTags(String... ids)
    {
        java.util.Collections.addAll(this.tags, ids);
        this.invalidate();

        return this;
    }

    public void invalidate()
    {
        this.resolvedTags = null;
        this.resolvedBlocks = null;
        this.cache = null;
    }

    public boolean isEmpty()
    {
        return this.blocks.isEmpty() && this.tags.isEmpty();
    }

    public boolean matches(BlockState state)
    {
        Block block = state.getBlock();
        java.util.Map<Block, Boolean> map = this.cache;

        if (map == null)
        {
            map = new java.util.HashMap<>();
            this.cache = map;
        }

        Boolean cached = map.get(block);

        if (cached != null)
        {
            return cached;
        }

        boolean result = this.computeMatch(state);
        map.put(block, result);

        return result;
    }

    private boolean computeMatch(BlockState state)
    {
        if (this.resolvedBlocks == null)
        {
            this.resolvedBlocks = new ArrayList<>(this.blocks.size());

            for (String id : this.blocks)
            {
                ResourceLocation key = ResourceLocation.tryParse(id);
                Block block = key == null ? null : BuiltInRegistries.BLOCK.get(key);

                if (block != null && block != net.minecraft.world.level.block.Blocks.AIR)
                {
                    this.resolvedBlocks.add(block);
                }
            }
        }

        if (this.resolvedBlocks.contains(state.getBlock()))
        {
            return true;
        }

        if (this.resolvedTags == null)
        {
            this.resolvedTags = new ArrayList<>(this.tags.size());

            for (String id : this.tags)
            {
                ResourceLocation key = ResourceLocation.tryParse(id);

                if (key != null)
                {
                    this.resolvedTags.add(TagKey.create(Registries.BLOCK, key));
                }
            }
        }

        for (TagKey<Block> tag : this.resolvedTags)
        {
            if (state.is(tag))
            {
                return true;
            }
        }

        return false;
    }

    public ChainGroup copy()
    {
        ChainGroup out = new ChainGroup(this.id);
        out.normal = this.normal;
        out.blast = this.blast;
        out.blocks.addAll(this.blocks);
        out.tags.addAll(this.tags);

        return out;
    }
}
