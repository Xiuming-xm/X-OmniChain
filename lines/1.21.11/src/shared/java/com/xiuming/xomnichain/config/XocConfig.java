package com.xiuming.xomnichain.config;

import java.util.ArrayList;
import java.util.List;

import com.xiuming.xomnichain.chain.ChainMode;
import com.xiuming.xomnichain.chain.ShapeKind;
import net.minecraft.world.level.block.state.BlockState;

public final class XocConfig
{
    public ChainMode mode = ChainMode.NORMAL;

    public int miningCooldownTicks = 10;

    public int normalMaxBlocks = 2048;

    public int normalStep = 2;

    public int blastChunkRadius = 1;

    public ShapeKind shapeKind = ShapeKind.SMALL_TUNNEL;

    public int shapeMaxDistance = 40;

    public boolean shapeStopAtGap = false;

    public int shapeWidth = 2;

    public int shapeHeight = 1;

    public int blastWarnThreshold = 32768;

    public int blastConfirmMinTicks = 10;

    public int blocksPerTick = 1024;

    public int tickBudgetMs = 30;

    public int toolDurabilityReserve = 1;

    public boolean requireCorrectTool = true;

    public boolean chainBlockEntities = true;

    public boolean normalUsesGroups = true;

    public boolean normalDiagonal = true;

    public boolean wideGrass = true;

    public int undoWindowTicks = 200;

    public boolean enableRightClickActions = true;

    public boolean enableStrip = true;
    public boolean enableScrape = true;
    public boolean enableTill = true;
    public boolean enablePath = true;
    public boolean enableHarvest = true;
    public boolean enableKnife = true;
    public boolean enableShear = true;
    public boolean enableWrench = true;
    public boolean enableApply = true;

    public boolean allows(com.xiuming.xomnichain.chain.UseKind kind)
    {
        if (!this.enableRightClickActions)
        {
            return false;
        }

        return switch (kind)
        {
            case STRIP -> this.enableStrip;
            case WAX_OFF, SCRAPE -> this.enableScrape;
            case HOE -> this.enableTill;
            case PATH -> this.enablePath;
            case HARVEST, PLANT -> this.enableHarvest;
            case KNIFE -> this.enableKnife;
            case SHEAR -> this.enableShear;
            case WRENCH -> this.enableWrench;
            case APPLY -> this.enableApply;
            case BREAK, INTERACT -> true;
        };
    }

    public boolean fastBreak = true;

    public boolean routeToContainers = true;

    public boolean routeToNetworks = true;

    public boolean onlyMinerPickup = true;

    public boolean bindWholeStructure = true;

    public int structureScanLimit = 1024;

    public boolean showModeList = true;

    public String hudAnchor = "crosshair_right";

    public int hudOffsetX = 12;
    public int hudOffsetY = -24;

    public boolean chainInteractAll = false;

    public boolean leafDropCapture = true;

    public boolean leafInstantSweep = false;

    public int previewAlpha = 72;

    public int previewLimit = 2048;

    public boolean incrementalPreview = false;

    public final BlockFilter forceUpdate = new BlockFilter();

    public final BlockFilter bypassToolCheck = new BlockFilter();

    public final BlockFilter forceBreak = new BlockFilter();

    public int oreScanRadius = 0;

    public boolean oreFamily = true;

    public int revision = 0;

    public final List<ChainGroup> groups = new ArrayList<>();

    public static XocConfig defaults()
    {
        XocConfig cfg = new XocConfig();

        ChainGroup ores = new ChainGroup("ores")
                .addTags("c:ores", "forge:ores")
                .addBlocks("minecraft:ancient_debris");
        ores.normal = false;
        ores.blast = true;
        cfg.groups.add(ores);

        return cfg;
    }

    public XocConfig copy()
    {
        XocConfig out = new XocConfig();
        out.mode = this.mode;
        out.miningCooldownTicks = this.miningCooldownTicks;
        out.normalMaxBlocks = this.normalMaxBlocks;
        out.normalStep = this.normalStep;
        out.blastChunkRadius = this.blastChunkRadius;
        out.blastWarnThreshold = this.blastWarnThreshold;
        out.blastConfirmMinTicks = this.blastConfirmMinTicks;
        out.shapeKind = this.shapeKind;
        out.shapeMaxDistance = this.shapeMaxDistance;
        out.shapeStopAtGap = this.shapeStopAtGap;
        out.shapeWidth = this.shapeWidth;
        out.shapeHeight = this.shapeHeight;
        out.blocksPerTick = this.blocksPerTick;
        out.tickBudgetMs = this.tickBudgetMs;
        out.toolDurabilityReserve = this.toolDurabilityReserve;
        out.requireCorrectTool = this.requireCorrectTool;
        out.chainBlockEntities = this.chainBlockEntities;
        out.normalUsesGroups = this.normalUsesGroups;
        out.normalDiagonal = this.normalDiagonal;
        out.wideGrass = this.wideGrass;
        out.undoWindowTicks = this.undoWindowTicks;
        out.enableRightClickActions = this.enableRightClickActions;
        out.enableStrip = this.enableStrip;
        out.enableScrape = this.enableScrape;
        out.enableTill = this.enableTill;
        out.enablePath = this.enablePath;
        out.enableHarvest = this.enableHarvest;
        out.enableKnife = this.enableKnife;
        out.enableShear = this.enableShear;
        out.enableWrench = this.enableWrench;
        out.enableApply = this.enableApply;
        out.fastBreak = this.fastBreak;
        out.routeToContainers = this.routeToContainers;
        out.routeToNetworks = this.routeToNetworks;
        out.onlyMinerPickup = this.onlyMinerPickup;
        out.bindWholeStructure = this.bindWholeStructure;
        out.structureScanLimit = this.structureScanLimit;
        out.showModeList = this.showModeList;
        out.hudAnchor = this.hudAnchor;
        out.hudOffsetX = this.hudOffsetX;
        out.hudOffsetY = this.hudOffsetY;
        out.chainInteractAll = this.chainInteractAll;
        out.leafDropCapture = this.leafDropCapture;
        out.leafInstantSweep = this.leafInstantSweep;
        out.previewAlpha = this.previewAlpha;
        out.previewLimit = this.previewLimit;
        out.incrementalPreview = this.incrementalPreview;
        out.forceUpdate.copyFrom(this.forceUpdate);
        out.bypassToolCheck.copyFrom(this.bypassToolCheck);
        out.forceBreak.copyFrom(this.forceBreak);
        out.oreScanRadius = this.oreScanRadius;
        out.oreFamily = this.oreFamily;
        out.revision = this.revision;

        for (ChainGroup group : this.groups)
        {
            out.groups.add(group.copy());
        }

        return out;
    }

    public void invalidateCaches()
    {
        this.forceUpdate.invalidate();
        this.bypassToolCheck.invalidate();
        this.forceBreak.invalidate();

        for (ChainGroup group : this.groups)
        {
            group.invalidate();
        }
    }
}
