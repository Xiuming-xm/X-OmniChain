package com.xiuming.xomnichain.container;

import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.compat.ae2.Ae2Bridge;
import com.xiuming.xomnichain.item.ChainToolItem;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.ItemStack;
import com.xiuming.xomnichain.compat.backpack.BackpackBridge;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import com.xiuming.xomnichain.platform.XocPlatform;
import com.xiuming.xomnichain.platform.FluidStack;
import com.xiuming.xomnichain.platform.FluidHandler;

public final class BoundFluid
{
    private static final org.apache.logging.log4j.Logger LOGGER = XOmniChain.LOGGER;

    public static final int BUCKET = 1000;

    private BoundFluid()
    {
    }

    public static List<BoundContainers.Binding> sameDimension(ServerPlayer player)
    {
        ResourceKey<Level> here = player.level().dimension();
        List<BoundContainers.Binding> out = new ArrayList<>();

        for (BoundContainers.Binding binding : BoundContainers.sortedAll(player))
        {
            if (binding.dimension().equals(here))
            {
                out.add(binding);
            }
        }

        return out;
    }

    public static List<BoundContainers.Binding> networks(ServerPlayer player)
    {
        if (!Ae2Bridge.isAvailable())
        {
            return List.of();
        }

        List<BoundContainers.Binding> out = new ArrayList<>();

        for (ItemStack tool : ChainTools.boundSorted(player))
        {
            ResourceKey<Level> dimension = ChainToolItem.dimension(tool);
            BlockPos pos = ChainToolItem.pos(tool);

            if (dimension == null || pos == null)
            {
                continue;
            }

            out.add(new BoundContainers.Binding(dimension, pos, ChainToolItem.priority(tool),
                    List.of(pos), true));
        }

        return out;
    }

    public static List<BoundContainers.Binding> sources(ServerPlayer player)
    {
        List<BoundContainers.Binding> out = new ArrayList<>(sameDimension(player));

        ResourceKey<Level> here = player.level().dimension();

        for (BoundContainers.Binding binding : BoundContainers.all(player))
        {
            if (binding.isBackpack() && !binding.dimension().equals(here))
            {
                out.add(binding);
            }
        }

        for (BoundContainers.Binding network : networks(player))
        {
            if (!out.contains(network))
            {
                out.add(network);
            }
        }

        return out;
    }

    public static boolean isNetwork(ServerPlayer player, BlockPos pos)
    {
        for (BoundContainers.Binding binding : sources(player))
        {
            if (binding.pos().equals(pos))
            {
                return binding.network();
            }
        }

        return false;
    }

    public static boolean isNetwork(BoundContainers.Binding binding)
    {
        return binding.network();
    }

    public static boolean networkHoldsKind(ServerPlayer player, Fluid fluid)
    {
        FluidStack probe = new FluidStack(fluid, BUCKET);

        for (BoundContainers.Binding binding : networks(player))
        {
            if (Ae2Bridge.hasFluidKind(player, binding.dimension(), binding.pos(), probe))
            {
                return true;
            }
        }

        return false;
    }

    public static int capacity(ServerPlayer player, Fluid fluid)
    {
        FluidStack probe = new FluidStack(fluid, BUCKET);
        int total = 0;

        for (BoundContainers.Binding binding : sources(player))
        {

            if (isNetwork(binding))
            {
                int accepted = Ae2Bridge.insertFluid(player, binding.dimension(), binding.pos(),
                        probe, true);

                if (accepted >= BUCKET)
                {
                    return Integer.MAX_VALUE;
                }

                if (accepted > 0)
                {
                    total += accepted;
                    continue;
                }

                LOGGER.info("[chain] source network {} cannot take {}: {}",
                        binding.pos(), probe,
                        Ae2Bridge.describeFluidNetwork(player, binding.dimension(),
                                binding.pos()));

                continue;
            }

            FluidHandler handler = handler(player, binding);

            if (handler == null)
            {
                continue;
            }

            for (int tank = 0; tank < handler.getTanks(); tank++)
            {
                if (!handler.isFluidValid(tank, probe))
                {
                    continue;
                }

                FluidStack held = handler.getFluidInTank(tank);

                if (!held.isEmpty() && !held.getFluid().isSame(fluid))
                {
                    continue;
                }

                total += Math.max(0, handler.getTankCapacity(tank) - held.getAmount());
            }
        }

        return total;
    }

    public static int stored(ServerPlayer player, Fluid fluid)
    {
        int total = 0;

        for (BoundContainers.Binding binding : sources(player))
        {
            if (isNetwork(binding))
            {
                int held = Ae2Bridge.storedFluid(player, binding.dimension(), binding.pos(),
                        new FluidStack(fluid, BUCKET));

                if (held <= 0)
                {

                    LOGGER.info("[chain] source network {} holds 0 mB of {}: {}",
                            binding.pos(), fluid, Ae2Bridge.describeFluidNetwork(player,
                                    binding.dimension(), binding.pos()));
                }

                total += held;
                continue;
            }

            FluidHandler handler = handler(player, binding);

            if (handler == null)
            {
                continue;
            }

            for (int tank = 0; tank < handler.getTanks(); tank++)
            {
                FluidStack held = handler.getFluidInTank(tank);

                if (!held.isEmpty() && held.getFluid().isSame(fluid))
                {
                    total += held.getAmount();
                }
            }
        }

        return total;
    }

    public static int extract(ServerPlayer player, FluidStack stack)
    {
        List<BoundContainers.Binding> bindings = sources(player);
        int available = 0;

        for (BoundContainers.Binding binding : bindings)
        {
            if (available >= stack.getAmount())
            {
                break;
            }

            if (isNetwork(binding))
            {
                available += Ae2Bridge.extractFluid(player, binding.dimension(), binding.pos(),
                        stack.copyWithAmount(stack.getAmount() - available), true);
                continue;
            }

            FluidHandler handler = handler(player, binding);

            if (handler == null)
            {
                continue;
            }

            FluidStack drained = handler.drain(stack.copyWithAmount(stack.getAmount() - available),
                    FluidHandler.FluidAction.SIMULATE);

            if (!drained.isEmpty())
            {
                available += drained.getAmount();
            }
        }

        if (available < stack.getAmount())
        {
            return available;
        }

        int remaining = stack.getAmount();

        for (BoundContainers.Binding binding : bindings)
        {
            if (remaining <= 0)
            {
                break;
            }

            if (isNetwork(binding))
            {
                remaining -= Ae2Bridge.extractFluid(player, binding.dimension(), binding.pos(),
                        stack.copyWithAmount(remaining), false);
                continue;
            }

            FluidHandler handler = handler(player, binding);

            if (handler == null)
            {
                continue;
            }

            FluidStack drained = handler.drain(stack.copyWithAmount(remaining),
                    FluidHandler.FluidAction.EXECUTE);

            if (!drained.isEmpty())
            {
                remaining -= drained.getAmount();
            }
        }

        return stack.getAmount() - remaining;
    }

    public static boolean containersLoaded(ServerPlayer player)
    {
        List<BoundContainers.Binding> bindings = sources(player);

        if (bindings.isEmpty())
        {
            return true;
        }

        for (BoundContainers.Binding binding : bindings)
        {
            if (binding.isBackpack())
            {
                continue;
            }

            ServerLevel level = player.level().getServer() == null ? null
                    : player.level().getServer().getLevel(binding.dimension());

            if (level == null)
            {
                return false;
            }

            if (!level.isLoaded(binding.pos()))
            {
                if (isNetwork(binding))
                {

                    continue;
                }

                return false;
            }
        }

        return true;
    }

    public static String describeBindings(ServerPlayer player)
    {
        List<BoundContainers.Binding> bindings = sources(player);

        if (bindings.isEmpty())
        {
            return "none";
        }

        StringBuilder out = new StringBuilder();

        for (BoundContainers.Binding binding : bindings)
        {
            if (out.length() > 0)
            {
                out.append(", ");
            }

            out.append(binding.pos().toShortString());
            out.append(isNetwork(binding) ? "=network" : "=tank");

            out.append('@').append(binding.dimension().identifier());

            if (!isNetwork(binding) && handler(player, binding) == null)
            {
                out.append("/no-handler");
            }
        }

        return out.toString();
    }

    public static int insert(ServerPlayer player, FluidStack stack)
    {

        List<BoundContainers.Binding> bindings = sources(player);
        int accepted = 0;

        for (BoundContainers.Binding binding : bindings)
        {
            if (accepted >= stack.getAmount())
            {
                break;
            }

            if (isNetwork(binding))
            {
                accepted += Ae2Bridge.insertFluid(player, binding.dimension(), binding.pos(),
                        stack.copyWithAmount(stack.getAmount() - accepted), true);
                continue;
            }

            FluidHandler handler = handler(player, binding);

            if (handler == null)
            {
                continue;
            }

            accepted += handler.fill(stack.copyWithAmount(stack.getAmount() - accepted),
                    FluidHandler.FluidAction.SIMULATE);
        }

        if (accepted < stack.getAmount())
        {
            return accepted;
        }

        int remaining = stack.getAmount();

        for (BoundContainers.Binding binding : bindings)
        {
            if (remaining <= 0)
            {
                break;
            }

            if (isNetwork(binding))
            {
                remaining -= Ae2Bridge.insertFluid(player, binding.dimension(), binding.pos(),
                        stack.copyWithAmount(remaining), false);
                continue;
            }

            FluidHandler handler = handler(player, binding);

            if (handler == null)
            {
                continue;
            }

            remaining -= handler.fill(stack.copyWithAmount(remaining), FluidHandler.FluidAction.EXECUTE);
        }

        return stack.getAmount() - remaining;
    }

    public static FluidHandler handler(Level level, BlockPos pos)
    {
        if (!level.isLoaded(pos))
        {
            return null;
        }

        BlockEntity entity = level.getBlockEntity(pos);

        if (entity == null)
        {
            return null;
        }

        FluidHandler direct = handler(entity);

        if (direct != null)
        {
            return direct;
        }

        return controllerHandler(entity);
    }

    private static FluidHandler handler(BlockEntity entity)
    {
        if (entity == null)
        {
            return null;
        }

        Level level = entity.getLevel();
        BlockPos pos = entity.getBlockPos();

        if (level != null)
        {
            for (Direction side : BoundContainers.SIDES)
            {
                FluidHandler handler = XocPlatform.fluidHandler(level, pos, side);

                if (handler != null)
                {
                    return handler;
                }
            }

            FluidHandler anySide = XocPlatform.fluidHandler(level, pos, null);

            if (anySide != null)
            {
                return anySide;
            }
        }

        FluidHandler direct = XocPlatform.fluidHandlerOf(entity);

        if (direct != null)
        {
            return direct;
        }

        return fieldHandler(entity);
    }

    private static FluidHandler controllerHandler(BlockEntity entity)
    {
        try
        {
            Method method = entity.getClass().getMethod("getControllerBE");

            if (method.getParameterCount() != 0)
            {
                return null;
            }

            Object value = method.invoke(entity);

            if (value instanceof BlockEntity controller && controller != entity)
            {
                return handler(controller);
            }
        }
        catch (NoSuchMethodException | IllegalAccessException
               | java.lang.reflect.InvocationTargetException ignored)
        {

        }
        catch (RuntimeException ignored)
        {

        }

        return null;
    }

    public static boolean isContainer(Level level, BlockPos pos)
    {
        if (!level.isLoaded(pos))
        {
            return false;
        }

        if (handler(level, pos) != null)
        {
            return true;
        }

        BlockEntity entity = level.getBlockEntity(pos);

        if (entity != null && looksLikeFluidStorage(entity))
        {
            return true;
        }

        Identifier id = BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock());

        return id != null && nameHints(id.getPath());
    }

    private static boolean looksLikeFluidStorage(BlockEntity entity)
    {
        for (Class<?> type = entity.getClass(); type != null && type != Object.class; type = type.getSuperclass())
        {
            if (nameHints(type.getSimpleName()))
            {
                return true;
            }

            for (Class<?> implemented : type.getInterfaces())
            {
                if (nameHints(implemented.getSimpleName()))
                {
                    return true;
                }
            }

            for (Field field : type.getDeclaredFields())
            {
                if (XocPlatform.isFluidHandlerType(field.getType()))
                {
                    return true;
                }

                if (nameHints(field.getType().getSimpleName()) || nameHints(field.getName()))
                {
                    return true;
                }
            }
        }

        return false;
    }

    private static boolean nameHints(String name)
    {
        if (name == null || name.isEmpty())
        {
            return false;
        }

        String lower = name.toLowerCase(java.util.Locale.ROOT);

        return lower.contains("fluid") || lower.contains("tank") || lower.contains("vessel")
                || lower.contains("liquid") || lower.contains("boiler");
    }

    private static FluidHandler fieldHandler(BlockEntity entity)
    {
        for (Class<?> type = entity.getClass(); type != null && type != Object.class; type = type.getSuperclass())
        {
            for (java.lang.reflect.Field field : type.getDeclaredFields())
            {
                if (!XocPlatform.isFluidHandlerType(field.getType()))
                {
                    continue;
                }

                try
                {
                    field.setAccessible(true);
                    Object value = field.get(entity);
                    FluidHandler handler = XocPlatform.fluidHandlerOf(value);

                    if (handler != null)
                    {
                        return handler;
                    }
                }
                catch (ReflectiveOperationException | RuntimeException ignored)
                {

                }
            }
        }

        return null;
    }

    public static boolean hasContainer(Level level, BlockPos pos)
    {
        return handler(level, pos) != null;
    }

    private static FluidHandler handler(ServerPlayer player, BoundContainers.Binding binding)
    {
        if (binding.isBackpack())
        {
            BackpackBridge.Access access = BackpackBridge.access(player, binding.dimension(),
                    binding.pos(), binding.uuid(), binding.backpack());

            return access == null ? null : access.fluid();
        }

        ServerLevel level = player.level().getServer() == null ? null
                : player.level().getServer().getLevel(binding.dimension());

        return level == null ? null : handler(level, binding.pos());
    }
}
