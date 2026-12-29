package com.xiuming.xomnichain.chain;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.CandleCakeBlock;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DaylightDetectorBlock;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.DragonEggBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.state.BlockState;

public enum UseKind
{
    BREAK("break"),
    HOE("hoe"),
    PATH("path"),
    HARVEST("harvest"),
    PLANT("plant"),
    STRIP("strip"),
    WAX_OFF("wax_off"),
    SCRAPE("scrape"),
    SHEAR("shear"),
    KNIFE("knife"),
    WRENCH("wrench"),
    APPLY("apply"),
    INTERACT("interact");

    private final String id;

    UseKind(String id)
    {
        this.id = id;
    }

    public String id()
    {
        return this.id;
    }

    public String translationKey()
    {
        return "xomnichain.kind." + this.id;
    }

    public boolean isRightClick()
    {
        return this != BREAK;
    }

    public static UseKind classify(ItemStack held, BlockState state)
    {
        return classify(held, state, null, null);
    }

    public static UseKind classify(ItemStack held, BlockState state, Level level, BlockPos pos)
    {
        if (state == null || state.isAir())
        {
            return BREAK;
        }

        if (isAxe(held))
        {
            if (isWaxed(state))
            {
                return WAX_OFF;
            }

            if (isScrapable(state))
            {
                return SCRAPE;
            }

            if (isStrippable(state))
            {
                return STRIP;
            }
        }

        if (held.getItem() instanceof HoeItem && isTillable(state))
        {
            return HOE;
        }

        if (held.getItem() instanceof ShovelItem && isTillable(state))
        {
            return PATH;
        }

        if (CropOps.isCrop(state))
        {
            return HARVEST;
        }

        if (PlantParts.isCane(state))
        {
            boolean base = pos == null || level == null || PlantParts.isBottom(level, pos, state);

            return base ? BREAK : HARVEST;
        }

        if (isKnife(held) && isPlantish(state) && !isCropLike(state))
        {
            return KNIFE;
        }

        if (CropOps.isSoil(state) && isPlantable(held))
        {
            return PLANT;
        }

        if (held.getItem() instanceof ShearsItem && isShearTarget(state))
        {
            return SHEAR;
        }

        if (isWrench(held))
        {
            return WRENCH;
        }

        if (isCreateApplication(held, state, level))
        {
            return APPLY;
        }

        if (isInteractive(state, level, pos) && !(held.getItem() instanceof BlockItem))
        {
            return INTERACT;
        }

        return BREAK;
    }

    private static boolean isPlantish(BlockState state)
    {
        return PlantProbe.isPassable(state) || PlantProbe.isPlant(state);
    }

    private static boolean isTillable(BlockState state)    {
        Block block = state.getBlock();

        return state.is(BlockTags.DIRT)
                || block == Blocks.GRASS_BLOCK
                || block == Blocks.DIRT_PATH
                || block == Blocks.ROOTED_DIRT
                || block == Blocks.COARSE_DIRT;
    }

    private static boolean isCropLike(BlockState state)
    {
        Block block = state.getBlock();

        return block instanceof CropBlock || block instanceof NetherWartBlock
                || block instanceof StemBlock || block instanceof FarmBlock;
    }

    private static boolean isPlantable(ItemStack stack)
    {
        return CropOps.isSeedItem(stack);
    }

    private static boolean isAxe(ItemStack stack)
    {
        if (stack.isEmpty())
        {
            return false;
        }

        if (stack.getItem() instanceof AxeItem)
        {
            return true;
        }

        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        String path = id == null ? "" : id.getPath();

        return path.equals("axe") || path.endsWith("_axe");
    }

    private static boolean isStrippable(BlockState state)
    {
        if (state.is(BlockTags.LOGS))
        {
            return true;
        }

        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());

        if (id == null || id.getPath().startsWith("stripped_"))
        {
            return false;
        }

        return BuiltInRegistries.BLOCK.containsKey(
                ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "stripped_" + id.getPath()));
    }

    private static boolean isShearTarget(BlockState state)
    {
        if (state.getBlock() instanceof BeehiveBlock
                && state.getValue(BeehiveBlock.HONEY_LEVEL) >= BeehiveBlock.MAX_HONEY_LEVELS)
        {
            return true;
        }

        return state.is(Blocks.PUMPKIN);
    }

    private static boolean isWrench(ItemStack stack)
    {
        if (stack.isEmpty())
        {
            return false;
        }

        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());

        return id != null && id.getPath().contains("wrench");
    }

    private static boolean isWaxed(BlockState state)
    {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());

        if (id == null || !id.getPath().startsWith("waxed_"))
        {
            return false;
        }

        Block bare = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(
                id.getNamespace(), id.getPath().substring("waxed_".length())));

        return bare instanceof WeatheringCopper;
    }

    private static boolean isScrapable(BlockState state)
    {
        if (!(state.getBlock() instanceof WeatheringCopper copper))
        {
            return false;
        }

        return copper.getAge() != WeatheringCopper.WeatherState.UNAFFECTED;
    }

    private static boolean isKnife(ItemStack stack)
    {
        if (stack.isEmpty())
        {
            return false;
        }

        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());

        if (id == null)
        {
            return false;
        }

        String path = id.getPath();

        return path.endsWith("_knife") || path.endsWith("_machete") || path.equals("knife");
    }

    private static final Map<Block, Boolean> MENU_CACHE = new HashMap<>();

    private static boolean isInteractive(BlockState state, Level level, BlockPos pos)
    {
        Block block = state.getBlock();

        if (block instanceof ButtonBlock || block instanceof LeverBlock
                || block instanceof DoorBlock || block instanceof TrapDoorBlock
                || block instanceof FenceGateBlock || block instanceof CakeBlock
                || block instanceof CandleCakeBlock || block instanceof CandleBlock
                || block instanceof ComposterBlock || block instanceof NoteBlock
                || block instanceof JukeboxBlock || block instanceof BellBlock
                || block instanceof FlowerPotBlock || block instanceof RespawnAnchorBlock
                || block instanceof DaylightDetectorBlock || block instanceof DiodeBlock
                || block instanceof TntBlock || block instanceof DragonEggBlock)
        {
            return true;
        }

        Boolean cached = MENU_CACHE.get(block);

        if (cached != null)
        {
            return cached;
        }

        boolean hasMenu = level != null && pos != null && state.getMenuProvider(level, pos) != null;
        MENU_CACHE.put(block, hasMenu);

        return hasMenu;
    }

    private static final Map<Item, Map<Block, Boolean>> APPLICATION_CACHE = new HashMap<>();

    private static boolean typeProbed;
    private static RecipeType<?> applicationType;

    private static List<RecipeHolder<?>> applicationRecipes;
    private static RecipeManager applicationSource;

    private static boolean isCreateApplication(ItemStack held, BlockState state, Level level)
    {
        if (level == null || held.isEmpty())
        {
            return false;
        }

        Map<Block, Boolean> byBlock = APPLICATION_CACHE.get(held.getItem());

        if (byBlock != null)
        {
            Boolean cached = byBlock.get(state.getBlock());

            if (cached != null)
            {
                return cached;
            }
        }

        boolean result = false;

        try
        {
            RecipeType<?> type = applicationType();

            if (type != null)
            {
                ItemStack target = new ItemStack(state.getBlock().asItem());

                if (!target.isEmpty())
                {
                    for (RecipeHolder<?> holder : applicationRecipes(level.getRecipeManager()))
                    {

                        var ingredients = holder.value().getIngredients();

                        if (ingredients.size() < 2)
                        {
                            continue;
                        }

                        if (ingredients.get(1).test(held) && ingredients.get(0).test(target))
                        {
                            result = true;

                            break;
                        }
                    }
                }
            }
        }
        catch (Throwable ignored)
        {
            result = false;
        }

        APPLICATION_CACHE.computeIfAbsent(held.getItem(), k -> new HashMap<>())
                .put(state.getBlock(), result);

        return result;
    }

    private static List<RecipeHolder<?>> applicationRecipes(RecipeManager manager)
    {
        if (applicationRecipes != null && applicationSource == manager)
        {
            return applicationRecipes;
        }

        var all = manager.getRecipes();

        List<RecipeHolder<?>> filtered = new ArrayList<>();
        RecipeType<?> type = applicationType();

        if (type != null)
        {
            for (RecipeHolder<?> holder : all)
            {
                if (holder.value().getType() == type)
                {
                    filtered.add(holder);
                }
            }
        }

        applicationRecipes = filtered;
        applicationSource = manager;

        APPLICATION_CACHE.clear();

        return filtered;
    }

    private static RecipeType<?> applicationType()
    {
        if (typeProbed)
        {
            return applicationType;
        }

        typeProbed = true;

        try
        {
            applicationType = BuiltInRegistries.RECIPE_TYPE.get(
                    ResourceLocation.fromNamespaceAndPath("create", "item_application"));
        }
        catch (Throwable ignored)
        {
            applicationType = null;
        }

        return applicationType;
    }
}
