package com.xiuming.xomnichain.client;

import java.util.OptionalDouble;
import java.util.function.Supplier;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;

public final class XocRenderTypes
{

    private static final double SOLID_WIDTH = 2.5D;

    private static final double HIDDEN_WIDTH = 1.5D;

    private static ShaderInstance lineShader;
    private static RenderType solidLines;
    private static RenderType hiddenLines;

    private XocRenderTypes()
    {
    }

    public static void acceptShader(ShaderInstance shader)
    {
        lineShader = shader;
        solidLines = null;
        hiddenLines = null;
    }

    public static void reset()
    {
        solidLines = null;
        hiddenLines = null;
    }

    public static RenderType solidLines()
    {
        if (solidLines == null)
        {
            solidLines = create("xoc_solid_lines", SOLID_WIDTH, true);
        }

        return solidLines;
    }

    public static RenderType hiddenLines()
    {
        if (hiddenLines == null)
        {
            hiddenLines = create("xoc_hidden_lines", HIDDEN_WIDTH, false);
        }

        return hiddenLines;
    }

    private static RenderType create(String name, double width, boolean depthTested)
    {
        if (lineShader == null)
        {
            return RenderType.lines();
        }

        Supplier<ShaderInstance> shader = () -> lineShader;

        RenderType.CompositeState state = RenderType.CompositeState.builder()
                .setShaderState(new RenderStateShard.ShaderStateShard(shader))
                .setLineState(new RenderStateShard.LineStateShard(OptionalDouble.of(width)))
                .setLayeringState(RenderStateShard.NO_LAYERING)
                .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                .setCullState(RenderStateShard.NO_CULL)
                .setDepthTestState(depthTested ? RenderStateShard.LEQUAL_DEPTH_TEST : RenderStateShard.NO_DEPTH_TEST)
                .createCompositeState(false);

        return RenderType.create(name, DefaultVertexFormat.POSITION_COLOR_NORMAL,
                VertexFormat.Mode.LINES, 1536, false, false, state);
    }
}
