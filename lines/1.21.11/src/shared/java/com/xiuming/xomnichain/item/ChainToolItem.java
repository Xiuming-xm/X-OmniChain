package com.xiuming.xomnichain.item;

import java.util.List;
import java.util.function.Consumer;

import com.xiuming.xomnichain.compat.ae2.Ae2Bridge;
import com.xiuming.xomnichain.compat.backpack.BackpackBridge;
import com.xiuming.xomnichain.container.BoundContainers;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

public class ChainToolItem extends Item
{

    public static final String ROOT = "xomnichain:chain_tool";

    public static final int PRIORITY_MIN = -2048;
    public static final int PRIORITY_MAX = 2048;

    public ChainToolItem(Properties properties)
    {

        super(properties.stacksTo(1));

        com.xiuming.xomnichain.XOmniChain.CHAIN_TOOL = this;
    }

    @Override
    public InteractionResult useOn(UseOnContext context)
    {
        Level level = context.getLevel();
        ItemStack stack = context.getItemInHand();
        BlockPos pos = context.getClickedPos();
        boolean backpack = context.isSecondaryUseActive() && BackpackBridge.isBackpack(level, pos);

        if (level.isClientSide())
        {

            return backpack || Ae2Bridge.isAvailable()
                    ? InteractionResult.SUCCESS : InteractionResult.PASS;
        }

        if (!(context.getPlayer() instanceof ServerPlayer player)
                || !(level instanceof ServerLevel serverLevel))
        {
            return InteractionResult.PASS;
        }

        if (backpack)
        {
            return bindBackpack(player, pos, stack);
        }

        if (!Ae2Bridge.isAvailable())
        {
            player.displayClientMessage(Component.translatable("xomnichain.message.chain_tool_no_ae"), true);

            return InteractionResult.PASS;
        }

        if (!Ae2Bridge.canBind(serverLevel, pos))
        {
            player.displayClientMessage(Component.translatable("xomnichain.message.chain_tool_not_network"),
                    true);

            return InteractionResult.PASS;
        }

        bind(stack, serverLevel.dimension(), pos);
        player.displayClientMessage(Component.translatable("xomnichain.message.chain_tool_bound",
                pos.getX(), pos.getY(), pos.getZ()), true);

        String warning = networkWarning(player, pos);

        if (warning != null)
        {
            player.displayClientMessage(Component.translatable(warning), true);
        }

        return InteractionResult.SUCCESS;
    }

    public static InteractionResult bindBackpack(ServerPlayer player, BlockPos pos, ItemStack stack)
    {
        if (BoundContainers.isBound(player, pos))
        {
            BoundContainers.unbind(player, pos);
            BoundContainers.sync(player);
            player.displayClientMessage(Component.translatable("xomnichain.message.unbound_one",
                    pos.getX(), pos.getY(), pos.getZ()), true);

            return InteractionResult.SUCCESS;
        }

        BackpackBridge.Capture capture = BackpackBridge.capture(player.level(), pos);
        BoundContainers.BindResult result = BoundContainers.bind(player, pos, priority(stack));

        if (result != BoundContainers.BindResult.OK)
        {
            String key = switch (result)
            {
                case ALREADY -> "xomnichain.message.bind_already";
                case AE_USE_TOOL -> "xomnichain.message.bind_ae_use_tool";
                default -> "xomnichain.message.bind_failed";
            };
            player.displayClientMessage(Component.translatable(key), true);

            return InteractionResult.SUCCESS;
        }

        BoundContainers.sync(player);
        String uuid = capture == null ? "?" : capture.uuid().toString().substring(0, 8);
        player.displayClientMessage(Component.translatable("xomnichain.message.bind_backpack", uuid),
                true);

        return InteractionResult.SUCCESS;
    }

    private static String networkWarning(ServerPlayer player, BlockPos pos)
    {
        var dimension = player.level().dimension();
        String described = com.xiuming.xomnichain.compat.ae2.Ae2Bridge.describeFluidNetwork(
                player, dimension, pos);

        if (described == null)
        {
            return "xomnichain.message.bind_network_unreachable";
        }

        int fluids = fluidsIn(described);

        if (fluids > 0)
        {
            return null;
        }

        return "xomnichain.message.bind_network_no_fluid_cell";
    }

    private static int fluidsIn(String described)
    {
        int at = described.indexOf("fluids=");

        if (at < 0)
        {
            return 0;
        }

        int start = at + "fluids=".length();
        int end = start;

        while (end < described.length() && Character.isDigit(described.charAt(end)))
        {
            end++;
        }

        try
        {
            return Integer.parseInt(described.substring(start, end));
        }
        catch (NumberFormatException e)
        {
            return 0;
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag)
    {
        super.appendHoverText(stack, context, display, tooltip, flag);

        if (!isBound(stack))
        {
            tooltip.accept(Component.translatable("xomnichain.tooltip.chain_tool_unbound")
                    .withStyle(ChatFormatting.GRAY));
            tooltip.accept(Component.translatable("xomnichain.tooltip.chain_tool_backpack")
                    .withStyle(ChatFormatting.DARK_GRAY));

            return;
        }

        BlockPos pos = pos(stack);
        ResourceKey<Level> dimension = dimension(stack);
        tooltip.accept(Component.translatable("xomnichain.tooltip.chain_tool_bound",
                dimension.identifier().toString(), pos.getX(), pos.getY(), pos.getZ())
                .withStyle(ChatFormatting.AQUA));
        tooltip.accept(Component.translatable("xomnichain.tooltip.chain_tool_priority", priority(stack))
                .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("xomnichain.tooltip.chain_tool_hint")
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.accept(Component.translatable("xomnichain.tooltip.chain_tool_backpack")
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public boolean isFoil(ItemStack stack)
    {

        return isBound(stack) || super.isFoil(stack);
    }

    private static CompoundTag root(ItemStack stack)
    {
        CompoundTag data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();

        return data.contains(ROOT) ? data.getCompoundOrEmpty(ROOT) : new CompoundTag();
    }

    private static void write(ItemStack stack, CompoundTag tag)
    {
        CompoundTag data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();

        if (tag.isEmpty())
        {
            data.remove(ROOT);
        }
        else
        {
            data.put(ROOT, tag);
        }

        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
    }

    public static void bind(ItemStack stack, ResourceKey<Level> dimension, BlockPos pos)
    {
        CompoundTag tag = root(stack);
        tag.putString("dimension", dimension.identifier().toString());
        tag.putLong("pos", pos.asLong());

        if (!tag.contains("priority"))
        {
            tag.putInt("priority", 0);
        }

        write(stack, tag);
    }

    public static boolean isBound(ItemStack stack)
    {
        return stack.is(com.xiuming.xomnichain.XOmniChain.CHAIN_TOOL)
                && root(stack).contains("pos")
                && root(stack).contains("dimension");
    }

    public static ResourceKey<Level> dimension(ItemStack stack)
    {
        return ResourceKey.create(Registries.DIMENSION,
                Identifier.parse(root(stack).getStringOr("dimension", "")));
    }

    public static BlockPos pos(ItemStack stack)
    {
        return BlockPos.of(root(stack).getLongOr("pos", 0L));
    }

    public static int priority(ItemStack stack)
    {
        return root(stack).getIntOr("priority", 0);
    }

    public static void setPriority(ItemStack stack, int priority)
    {
        CompoundTag tag = root(stack);
        tag.putInt("priority", Math.max(PRIORITY_MIN, Math.min(PRIORITY_MAX, priority)));
        write(stack, tag);
    }
}
