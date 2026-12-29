package com.xiuming.xomnichain.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;

public final class XocRenderTypes
{
    private static ShaderInstance lineShader;
    private static RenderType solidLines;
    private static RenderType hiddenLines;

    private XocRenderTypes()
    {
    }

    public static void acceptShader(ShaderInstance shader)
    {
        lineShader = shader;
        reset();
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
            solidLines = create("xoc_solid_lines", true);
        }

        return solidLines;
    }

    public static RenderType hiddenLines()
    {
        if (hiddenLines == null)
        {
            hiddenLines = create("xoc_hidden_lines", false);
        }

        return hiddenLines;
    }

    private static RenderType create(String name, boolean depthTested)
    {
        if (shader() == null)
        {
            return RenderType.lines();
        }

        return RenderType.create(name, DefaultVertexFormat.POSITION_COLOR_NORMAL,
                VertexFormat.Mode.LINES, 1536, false, false,
                RenderType.CompositeState.builder()
                        .setShaderState(new RenderStateShard.ShaderStateShard(XocRenderTypes::shader))
                        .setTransparencyState(translucent())
                        .setCullState(new RenderStateShard.CullStateShard(false))
                        .setDepthTestState(new RenderStateShard.DepthTestStateShard(
                                depthTested ? "lequal" : "always", depthTested ? 515 : 519))
                        .setWriteMaskState(new RenderStateShard.WriteMaskStateShard(true, false))
                        .createCompositeState(false));
    }

    private static ShaderInstance shader()
    {
        if (lineShader == null)
        {
            try
            {
                Minecraft minecraft = Minecraft.getInstance();

                if (minecraft == null || minecraft.getResourceManager() == null)
                {
                    return null;
                }

                lineShader = new ShaderInstance(minecraft.getResourceManager(), "xoc_lines",
                        DefaultVertexFormat.POSITION_COLOR_NORMAL);
            }
            catch (Exception error)
            {
                return null;
            }
        }

        return lineShader;
    }

    private static RenderStateShard.TransparencyStateShard translucent()
    {
        return new RenderStateShard.TransparencyStateShard("translucent", () ->
        {
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                    GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        }, RenderSystem::disableBlend);
    }
}
