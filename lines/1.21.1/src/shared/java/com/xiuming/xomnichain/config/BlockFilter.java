package com.xiuming.xomnichain.config;

import java.util.List;

import net.minecraft.world.level.block.state.BlockState;

public final class BlockFilter
{
    private final ChainGroup group = new ChainGroup("filter");

    public List<String> blocks()
    {
        return this.group.blocks;
    }

    public List<String> tags()
    {
        return this.group.tags;
    }

    public boolean isEmpty()
    {
        return this.group.isEmpty();
    }

    public boolean matches(BlockState state)
    {

        return !this.group.isEmpty() && this.group.matches(state);
    }

    public void invalidate()
    {
        this.group.invalidate();
    }

    public void clear()
    {
        this.group.blocks.clear();
        this.group.tags.clear();
        this.group.invalidate();
    }

    public void copyFrom(BlockFilter other)
    {
        this.clear();
        this.group.blocks.addAll(other.group.blocks);
        this.group.tags.addAll(other.group.tags);
        this.group.invalidate();
    }
}
