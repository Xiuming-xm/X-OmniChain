package com.xiuming.xomnichain.chain;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import com.xiuming.xomnichain.config.ChainGroup;
import com.xiuming.xomnichain.config.XocConfig;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class BlockMatcher implements Predicate<BlockState>
{
    private final XocConfig cfg;
    private final ChainMode mode;
    private final Block originBlock;
    private final boolean originIsOurs;
    private final List<ChainGroup> groups;

    private final boolean sameFamily;
    private final String originFamily;
    private final boolean originPassable;

    private final boolean originThin;

    private final boolean plantMode;
    private final String originNamespace;
    private final boolean originGrowing;

    private final String originOreFamily;

    private static final List<Set<String>> BUILT_IN_GROUPS = List.of(
            Set.of("malum:runewood_log", "malum:exposed_runewood_log"));

    private final int builtInGroup;

    private final Map<BlockState, Boolean> cache = new IdentityHashMap<>();

    public BlockMatcher(BlockState originState, XocConfig cfg, ChainMode mode)
    {
        this(originState, cfg, mode, false);
    }

    public BlockMatcher(BlockState originState, XocConfig cfg, ChainMode mode, boolean sameFamily)
    {
        this(originState, cfg, mode, sameFamily, false);
    }

    public BlockMatcher(BlockState originState, XocConfig cfg, ChainMode mode, boolean sameFamily,
                        boolean plantMode)
    {
        this.cfg = cfg;
        this.mode = mode;
        this.originBlock = originState.getBlock();
        this.groups = new ArrayList<>();

        for (ChainGroup group : cfg.groups)
        {
            if ((mode == ChainMode.BLAST ? group.blast : group.normal) && group.matches(originState))
            {
                this.groups.add(group);
            }
        }

        String originId = BuiltInRegistries.BLOCK.getKey(this.originBlock).toString();
        int builtIn = -1;

        for (int i = 0; i < BUILT_IN_GROUPS.size(); i++)
        {
            if (BUILT_IN_GROUPS.get(i).contains(originId))
            {
                builtIn = i;
                break;
            }
        }

        this.builtInGroup = builtIn;

        this.originIsOurs = TargetCollector.isCandidate(originState, cfg);

        this.sameFamily = sameFamily;
        this.originFamily = BlockFamily.of(this.originBlock);
        this.originPassable = (sameFamily || plantMode) && PlantProbe.isPassable(originState);
        this.plantMode = plantMode && !"minecraft".equals(namespaceOf(this.originBlock));
        this.originNamespace = this.plantMode ? namespaceOf(this.originBlock) : "";
        this.originGrowing = this.plantMode && PlantProbe.isPlant(originState);

        this.originOreFamily = cfg.oreFamily ? OreFamily.of(originState) : "";
        this.originThin = !PlantProbe.isFullBlock(originState);
    }

    @Override
    public boolean test(BlockState state)
    {
        Boolean cached = this.cache.get(state);

        if (cached != null)
        {
            return cached;
        }

        boolean result = this.compute(state);
        this.cache.put(state, result);

        return result;
    }

    private boolean compute(BlockState state)
    {
        if (!TargetCollector.isCandidate(state, this.cfg))
        {
            return false;
        }

        if (state.getBlock() == this.originBlock)
        {
            return true;
        }

        if (this.builtInGroup >= 0 && BUILT_IN_GROUPS.get(this.builtInGroup).contains(
                BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString()))
        {
            return true;
        }

        if (!this.originOreFamily.isEmpty() && this.originOreFamily.equals(OreFamily.of(state)))
        {
            return true;
        }

        boolean sameSegment = PlantParts.samePlant(this.originBlock, state.getBlock());

        if (sameSegment && ((this.originThin && !PlantProbe.isFullBlock(state))
                || (PlantParts.isColumnPart(this.originBlock) && PlantParts.isColumnPart(state.getBlock()))))
        {
            return true;
        }

        if (this.sameFamily && !this.originFamily.isEmpty() && this.originPassable
                && PlantProbe.isPassable(state) && this.originFamily.equals(BlockFamily.of(state.getBlock())))
        {
            return true;
        }

        if (this.plantMode && this.originGrowing && PlantProbe.isPlant(state)
                && this.originNamespace.equals(namespaceOf(state.getBlock())))
        {
            return true;
        }

        if (!this.originIsOurs)
        {
            return false;
        }

        if (this.mode == ChainMode.NORMAL && !this.cfg.normalUsesGroups)
        {
            return false;
        }

        for (ChainGroup group : this.groups)
        {
            if (group.matches(state))
            {
                return true;
            }
        }

        return false;
    }

    private static String namespaceOf(Block block)
    {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);

        return id == null ? "" : id.getNamespace();
    }
}
