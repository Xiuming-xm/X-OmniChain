package com.xiuming.xomnichain.event;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;

import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.compat.ae2.Ae2Bridge;
import com.xiuming.xomnichain.container.BoundContainers;
import com.xiuming.xomnichain.container.BoundFluid;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.material.Fluid;
import com.xiuming.xomnichain.platform.FluidStack;
import com.xiuming.xomnichain.platform.FluidHandler;

public final class CommandEvents
{
    private CommandEvents()
    {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher)
    {
        dispatcher.register(Commands.literal("xoc")
                .then(Commands.literal("fluid")
                        .then(Commands.argument("fluid", StringArgumentType.string())
                                .executes(context -> fluid(context.getSource(),
                                        StringArgumentType.getString(context, "fluid")))))
                .then(Commands.literal("sources")
                        .executes(context -> fluid(context.getSource(), "minecraft:water"))));
    }

    private static int fluid(CommandSourceStack source, String fluidId)
    {
        ServerPlayer player;

        try
        {
            player = source.getPlayerOrException();
        }
        catch (Exception e)
        {
            source.sendFailure(Component.literal("必须由玩家执行"));

            return 0;
        }

        ResourceLocation id = ResourceLocation.tryParse(fluidId);
        Fluid fluid = id == null ? null : BuiltInRegistries.FLUID.get(id);

        if (fluid == null)
        {
            source.sendFailure(Component.literal("未知流体: " + fluidId));

            return 0;
        }

        StringBuilder report = new StringBuilder();
        report.append("[chain] /xoc fluid ").append(fluidId).append('\n');

        var networks = BoundFluid.networks(player);
        int containers = BoundFluid.sources(player).size() - networks.size();

        report.append("[chain] sources: containers=").append(containers)
                .append(" networks=").append(networks.size()).append('\n');

        if (containers == 0 && networks.isEmpty())
        {
            report.append("[chain]   没有任何容器来源（世界容器 0，连接工具网络 0）").append('\n');
        }

        int index = 0;

        for (BoundContainers.Binding binding : BoundFluid.sources(player))
        {
            report.append("[chain]   [").append(index++).append("] ");

            if (BoundFluid.isNetwork(binding))
            {
                report.append("network   ").append(binding.pos().toShortString())
                        .append(" dim=").append(binding.dimension().location());

                FluidStack probe = new FluidStack(fluid, BoundFluid.BUCKET);
                int accept = Ae2Bridge.insertFluid(player, player.level().dimension(),
                        binding.pos(), probe, true);
                int take = Ae2Bridge.extractFluid(player, player.level().dimension(),
                        binding.pos(), probe, true);
                boolean kind = Ae2Bridge.hasFluidKind(player, player.level().dimension(),
                        binding.pos(), probe);

                report.append(" insert=").append(accept).append('/').append(BoundFluid.BUCKET);
                report.append(" extract=").append(take).append('/').append(BoundFluid.BUCKET);
                report.append(" hasKind=").append(kind);
                report.append('\n').append("[chain]       ")
                        .append(String.valueOf(Ae2Bridge.describeFluidNetwork(player,
                                player.level().dimension(), binding.pos())));
            }
            else
            {
                var handler = BoundFluid.handler(player.level(), binding.pos());

                report.append("container ").append(binding.pos().toShortString())
                        .append(" dim=").append(binding.dimension().location());
                report.append(" tank=").append(handler != null);
                report.append(" accept=");

                if (handler == null)
                {
                    report.append('?');
                }
                else
                {
                    report.append(handler.fill(new FluidStack(fluid, BoundFluid.BUCKET),
                                    FluidHandler.FluidAction.SIMULATE))
                            .append('/').append(BoundFluid.BUCKET);
                }
            }

            report.append('\n');
        }

        int capacity = BoundFluid.capacity(player, fluid);
        int stored = BoundFluid.stored(player, fluid);

        report.append("[chain] capacity=").append(capacity)
                .append(" stored=").append(stored).append('\n');
        report.append("[chain] verdict: ").append(verdict(capacity, stored, containers,
                networks.size()));

        String text = report.toString();
        XOmniChain.LOGGER.info(text);
        source.sendSuccess(() -> Component.literal(text), false);

        return 1;
    }

    private static String verdict(int capacity, int stored, int containers, int networks)
    {
        if (containers == 0 && networks == 0)
        {
            return "没有任何容器来源：先用绑定模式绑世界容器，或用连接工具绑 AE 网络";
        }

        if (networks > 0 && capacity <= 0 && stored <= 0)
        {
            return "有网络绑定但容量与存量都是 0：看上面 network 行的 insert/extract/hasKind 与网格诊断";
        }

        if (capacity <= 0)
        {
            return "容器存在但都不接受这种流体（可能是储罐类型不匹配，或网络已满）";
        }

        return "容器可用";
    }
}
