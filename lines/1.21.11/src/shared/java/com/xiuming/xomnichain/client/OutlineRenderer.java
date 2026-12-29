package com.xiuming.xomnichain.client;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.chain.ChainMode;
import com.xiuming.xomnichain.client.config.XocConfigManager;
import com.xiuming.xomnichain.config.XocConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ShapeRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;

public final class OutlineRenderer
{
    private static final float[] NORMAL_RGBA = {0.44F, 0.89F, 0.75F};
    private static final float[] BOUND_RGBA = {0.38F, 0.86F, 0.45F};
    private static final float[] TOOL_RGBA = {0.62F, 0.55F, 0.95F};

    private OutlineRenderer()
    {
    }

    public static void onRenderLevel(PoseStack poseStack, Vec3 camera)
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.level == null || minecraft.player == null)
        {
            return;
        }

        boolean chainHeld = minecraft.screen == null && XocConfigManager.chainHeld();
        List<BlockPos> bound = ClientChainState.bound();

        boolean toolHeld = holdsBoundTool(minecraft);

        if (!chainHeld && bound.isEmpty() && !toolHeld)
        {
            return;
        }

        XocConfig config = ClientConfig.get();
        List<net.minecraft.world.phys.AABB> boxes = expandBound(minecraft, config, bound);
        List<net.minecraft.world.phys.AABB> tools = toolBoxes(minecraft);
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();

        poseStack.pushPose();
        poseStack.translate(-camera.x, -camera.y, -camera.z);

        RenderType solid = XocRenderTypes.solidLines();
        VertexConsumer solidConsumer = buffers.getBuffer(solid);
        draw(poseStack, solidConsumer, config, chainHeld, boxes, tools, 1.0F, 2.5F);
        buffers.endBatch(solid);

        int alpha = config.previewAlpha;

        if (alpha > 0)
        {
            RenderType hidden = XocRenderTypes.hiddenLines();
            VertexConsumer hiddenConsumer = buffers.getBuffer(hidden);
            draw(poseStack, hiddenConsumer, config, chainHeld, boxes, tools, alpha / 255.0F, 1.5F);
            buffers.endBatch(hidden);
        }

        poseStack.popPose();
    }

    private static List<net.minecraft.world.phys.AABB> expandBound(Minecraft minecraft, XocConfig config,
                                                                  List<BlockPos> anchors)
    {
        if (anchors.isEmpty() || minecraft.level == null)
        {
            return List.of();
        }

        long now = System.currentTimeMillis();
        int key = anchors.hashCode();

        if (key == expandedKey && now - expandedAt < 2000L)
        {
            return expandedCache;
        }

        List<net.minecraft.world.phys.AABB> out = new ArrayList<>(anchors.size());
        int limit = config.bindWholeStructure ? Math.min(config.structureScanLimit, 2048) : 1;

        for (BlockPos anchor : anchors)
        {
            List<BlockPos> members = limit <= 1
                    ? List.of(anchor)
                    : com.xiuming.xomnichain.container.MultiBlockScanner.scan(minecraft.level, anchor, limit);

            out.add(box(members));
        }

        expandedCache = out;
        expandedAt = now;
        expandedKey = key;

        return out;
    }

    private static int argb(float[] rgba, float alpha)
    {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));
        int r = Math.max(0, Math.min(255, Math.round(rgba[0] * 255.0F)));
        int g = Math.max(0, Math.min(255, Math.round(rgba[1] * 255.0F)));
        int b = Math.max(0, Math.min(255, Math.round(rgba[2] * 255.0F)));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static net.minecraft.world.phys.AABB box(List<BlockPos> members)
    {
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;

        for (BlockPos pos : members)
        {
            minX = Math.min(minX, pos.getX());
            minY = Math.min(minY, pos.getY());
            minZ = Math.min(minZ, pos.getZ());
            maxX = Math.max(maxX, pos.getX());
            maxY = Math.max(maxY, pos.getY());
            maxZ = Math.max(maxZ, pos.getZ());
        }

        if (minX > maxX)
        {
            return net.minecraft.world.phys.AABB.ofSize(net.minecraft.world.phys.Vec3.ZERO, 0.0D, 0.0D, 0.0D);
        }

        return new net.minecraft.world.phys.AABB(minX - INFLATE, minY - INFLATE, minZ - INFLATE,
                maxX + 1 + INFLATE, maxY + 1 + INFLATE, maxZ + 1 + INFLATE);
    }

    private static final double INFLATE = 0.02D;

    private static boolean holdsBoundTool(Minecraft minecraft)
    {
        return toolBoxes(minecraft).size() > 0;
    }

    private static List<net.minecraft.world.phys.AABB> toolBoxes(Minecraft minecraft)
    {
        if (minecraft.player == null || minecraft.level == null)
        {
            return List.of();
        }

        List<net.minecraft.world.phys.AABB> out = new ArrayList<>(2);

        addToolBox(minecraft, minecraft.player.getMainHandItem(), out);
        addToolBox(minecraft, minecraft.player.getOffhandItem(), out);

        return out;
    }

    private static void addToolBox(Minecraft minecraft, net.minecraft.world.item.ItemStack stack,
                                   List<net.minecraft.world.phys.AABB> out)
    {
        if (!stack.is(XOmniChain.CHAIN_TOOL)
                || !com.xiuming.xomnichain.item.ChainToolItem.isBound(stack))
        {
            return;
        }

        net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension =
                com.xiuming.xomnichain.item.ChainToolItem.dimension(stack);

        if (!dimension.equals(minecraft.level.dimension()))
        {
            return;
        }

        BlockPos pos = com.xiuming.xomnichain.item.ChainToolItem.pos(stack);

        if (minecraft.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit
                && hit.getBlockPos().equals(pos))
        {
            return;
        }

        out.add(new net.minecraft.world.phys.AABB(
                pos.getX() - INFLATE, pos.getY() - INFLATE, pos.getZ() - INFLATE,
                pos.getX() + 1 + INFLATE, pos.getY() + 1 + INFLATE, pos.getZ() + 1 + INFLATE));
    }

    private static List<net.minecraft.world.phys.AABB> expandedCache = List.of();
    private static long expandedAt;
    private static int expandedKey;

    private static void draw(PoseStack poseStack, VertexConsumer consumer, XocConfig config,
                             boolean chainHeld, List<net.minecraft.world.phys.AABB> bound,
                             List<net.minecraft.world.phys.AABB> tools, float alphaScale, float width)
    {
        for (net.minecraft.world.phys.AABB box : bound)
        {
            ShapeRenderer.renderShape(poseStack, consumer, Shapes.create(box), 0.0D, 0.0D, 0.0D,
                    argb(BOUND_RGBA, alphaScale), width);
        }

        for (net.minecraft.world.phys.AABB box : tools)
        {
            ShapeRenderer.renderShape(poseStack, consumer, Shapes.create(box), 0.0D, 0.0D, 0.0D,
                    argb(TOOL_RGBA, alphaScale), width);
        }

        if (!chainHeld || config.mode == ChainMode.BIND)
        {
            return;
        }

        if (config.mode == ChainMode.BLAST)
        {
            return;
        }

        renderMergedOutline(poseStack, consumer, ClientChainState.previewEdges(), NORMAL_RGBA, alphaScale);
    }

    private static void renderMergedOutline(PoseStack poseStack, VertexConsumer consumer, float[] edges,
                                            float[] color, float alpha)
    {
        PoseStack.Pose pose = poseStack.last();

        for (int i = 0; i + 5 < edges.length; i += 6)
        {

            float dx = edges[i + 3] - edges[i];
            float dy = edges[i + 4] - edges[i + 1];
            float dz = edges[i + 5] - edges[i + 2];

            consumer.addVertex(pose, edges[i], edges[i + 1], edges[i + 2])
                    .setColor(color[0], color[1], color[2], alpha)
                    .setNormal(pose, dx, dy, dz);
            consumer.addVertex(pose, edges[i + 3], edges[i + 4], edges[i + 5])
                    .setColor(color[0], color[1], color[2], alpha)
                    .setNormal(pose, dx, dy, dz);
        }
    }

}
