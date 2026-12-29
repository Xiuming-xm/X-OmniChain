package com.xiuming.xomnichain.client.config;

import java.util.List;

import com.xiuming.xcore.client.ConfigScreenBase;
import com.xiuming.xcore.config.ConfigSchema;
import com.xiuming.xcore.config.ConfigStore;
import com.xiuming.xcore.config.OptionKind;
import com.xiuming.xcore.config.OptionSpec;
import com.xiuming.xcore.config.OptionValue;
import com.xiuming.xcore.config.StructuredListValue;
import com.xiuming.xcore.client.hud.XCoreHudEditScreen;
import com.xiuming.xcore.hud.HudAnchor;
import com.xiuming.xomnichain.client.ClientConfig;
import com.xiuming.xomnichain.client.HudRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public final class XocUiSelfCheck
{
    private static final Logger LOGGER = LogManager.getLogger("xomnichain.ui-selftest");

    private static boolean active;
    private static boolean done;
    private static int phase;
    private static int waitTicks;
    private static int totalTicks;
    private static StructuredListValue savedForceGroups;
    private static boolean temporaryForceGroup;

    private XocUiSelfCheck()
    {
    }

    public static void install()
    {
        if (!Boolean.getBoolean("xomnichain.selftest.ui"))
        {
            return;
        }

        active = true;
        LOGGER.info("[xoc-ui-selftest] install");
    }

    public static void tick(Minecraft minecraft)
    {
        if (!active || done || minecraft == null)
        {
            return;
        }

        totalTicks++;

        if (totalTicks > 3600)
        {
            LOGGER.error("[xoc-ui-selftest] TIMEOUT phase={} ticks={}", phase, totalTicks);
            done = true;
            minecraft.stop();
            return;
        }

        if (waitTicks > 0)
        {
            waitTicks--;
            return;
        }

        try
        {
            switch (phase)
            {
                case 0:
                    if (totalTicks < 20 || minecraft.screen == null || minecraft.getOverlay() != null)
                    {
                        return;
                    }

                    XocConfigManager.openGui();
                    phase = 1;
                    waitTicks = 5;
                    break;

                case 1:
                    expect(minecraft, "XCoreConfigScreen", "配置界面已打开");
                    expectSchemaShape();
                    expectDefaultCollapsed(minecraft);
                    shot(minecraft, "xoc-v17-config-main");
                    openGroupPage(minecraft, "groups", 0);
                    phase = 2;
                    waitTicks = 5;
                    break;

                case 2:
                    expect(minecraft, "XCoreConfigScreen", "连锁组字段页已打开");
                    expectTitle(minecraft, "xomnichain.config.name.groups");
                    expectCompactModal(minecraft, "连锁组条目使用紧凑模态");
                    shot(minecraft, "xoc-v17-group-modal");
                    close(minecraft);
                    phase = 3;
                    waitTicks = 2;
                    break;

                case 3:
                    expect(minecraft, "XCoreConfigScreen", "从连锁组字段页返回配置屏");
                    prepareForceGroup();
                    openGroupPage(minecraft, "force_update_groups", 0);
                    phase = 4;
                    waitTicks = 5;
                    break;

                case 4:
                    expect(minecraft, "XCoreConfigScreen", "强制更新组字段页已打开");
                    expectTitle(minecraft, "xomnichain.config.name.forceUpdateGroups");
                    expectCompactModal(minecraft, "强制更新组条目使用紧凑模态");
                    close(minecraft);
                    phase = 5;
                    waitTicks = 2;
                    break;

                case 5:
                    expect(minecraft, "XCoreConfigScreen", "从强制更新组字段页返回配置屏");
                    restoreForceGroup();
                    openAction("edit_hud");
                    phase = 6;
                    waitTicks = 5;
                    break;

                case 6:
                    expect(minecraft, "XCoreHudEditScreen", "HUD 编辑屏已打开");
                    shot(minecraft, "xoc-v17-hud-editor");
                    exerciseHudScreen(minecraft);
                    close(minecraft);
                    phase = 7;
                    waitTicks = 2;
                    break;

                case 7:
                    expect(minecraft, "XCoreConfigScreen", "从 HUD 编辑屏返回配置屏");
                    close(minecraft);
                    phase = 8;
                    waitTicks = 2;
                    break;

                case 8:
                    LOGGER.info("[xoc-ui-selftest] DONE");
                    done = true;
                    minecraft.stop();
                    break;

                default:
                    break;
            }
        }
        catch (Throwable error)
        {
            LOGGER.error("[xoc-ui-selftest] FAIL", error);
            done = true;
            minecraft.stop();
        }
    }

    private static void expect(Minecraft minecraft, String simpleClassName, String message)
    {
        Screen screen = minecraft.screen;

        if (screen == null || !screen.getClass().getSimpleName().equals(simpleClassName))
        {
            throw new IllegalStateException(message + " 失败，当前界面="
                    + (screen == null ? "null" : screen.getClass().getName()));
        }

        LOGGER.info("[xoc-ui-selftest] OK {}", message);
    }

    private static void expectCompactModal(Minecraft minecraft, String message)
    {
        Screen screen = minecraft.screen;

        if (!(screen instanceof ConfigScreenBase base) || !base.compactModal())
        {
            throw new IllegalStateException(message + " 失败，当前界面="
                    + (screen == null ? "null" : screen.getClass().getName()));
        }

        LOGGER.info("[xoc-ui-selftest] OK {}", message);
    }

    private static void expectDefaultCollapsed(Minecraft minecraft)
    {
        Screen screen = minecraft.screen;

        if (!(screen instanceof ConfigScreenBase))
        {
            throw new IllegalStateException("配置屏不是 ConfigScreenBase");
        }

        ConfigScreenBase base = (ConfigScreenBase) screen;

        if (!base.isGroupCollapsed("chain_actions") || !base.isGroupCollapsed("advanced"))
        {
            throw new IllegalStateException("默认折叠未生效: chain_actions="
                    + base.isGroupCollapsed("chain_actions") + " advanced=" + base.isGroupCollapsed("advanced"));
        }

        LOGGER.info("[xoc-ui-selftest] OK 默认折叠已生效: chain_actions / advanced");
    }

    private static void expectSchemaShape()
    {
        ConfigSchema schema = XocConfigManager.schema();
        OptionSpec bool = schema == null ? null : schema.find("route_to_containers");
        boolean section = schema != null && schema.groups().stream()
                .anyMatch(group -> "chain_actions".equals(group.id())
                        && group.section() && group.collapsedByDefault());

        if (bool == null || bool.kind() != OptionKind.BOOLEAN || !section)
        {
            throw new IllegalStateException("配置结构不符合 v1.7.1：布尔开关="
                    + (bool != null && bool.kind() == OptionKind.BOOLEAN) + " 折叠分组=" + section);
        }

        LOGGER.info("[xoc-ui-selftest] OK 布尔选项使用开关，chain_actions 为默认折叠分组");
    }

    private static void shot(Minecraft minecraft, String name)
    {
        try
        {
            minecraft.gameRenderer.render(minecraft.getDeltaTracker(), true);
            Screenshot.grab(minecraft.gameDirectory, minecraft.getMainRenderTarget(),
                    component -> { });
            LOGGER.info("[xoc-ui-selftest] OK 截图 {}", name);
        }
        catch (Throwable error)
        {
            LOGGER.warn("[xoc-ui-selftest] 截图失败 {}: {}", name, String.valueOf(error));
        }
    }

    private static void expectTitle(Minecraft minecraft, String labelKey)
    {
        Screen screen = minecraft.screen;
        String base = Component.translatable(labelKey).getString();

        if (screen == null || !screen.getTitle().getString().startsWith(base))
        {
            throw new IllegalStateException("字段页标题不正确，期望以 " + base + " 开头，实际="
                    + (screen == null ? "null" : screen.getTitle().getString()));
        }

        LOGGER.info("[xoc-ui-selftest] OK 字段页标题: {}", base);
    }

    private static void openGroupPage(Minecraft minecraft, String optionId, int index)
    {
        Screen screen = minecraft.screen;

        if (!(screen instanceof ConfigScreenBase base))
        {
            throw new IllegalStateException("配置屏不是 ConfigScreenBase: "
                    + (screen == null ? "null" : screen.getClass().getName()));
        }

        if (!base.openStructuredItemForTest(optionId, index))
        {
            throw new IllegalStateException("打不开结构化组字段页: " + optionId + "[" + index + "]");
        }
    }

    private static void prepareForceGroup()
    {
        ConfigStore store = XocConfigManager.store();
        savedForceGroups = store.get("force_update_groups").asStructuredList();
        temporaryForceGroup = savedForceGroups.size() == 0;

        if (!temporaryForceGroup)
        {
            return;
        }

        StructuredListValue.Item item = XocChainGroups.toStructured(
                List.of(new XocChainGroups.Group("ui_force_test")), true).items().get(0);
        store.set("force_update_groups", OptionValue.ofStructuredList(savedForceGroups.add(item)));
        LOGGER.info("[xoc-ui-selftest] OK 临时强制更新组已准备");
    }

    private static void restoreForceGroup()
    {
        if (temporaryForceGroup && savedForceGroups != null)
        {
            XocConfigManager.store().set("force_update_groups", OptionValue.ofStructuredList(savedForceGroups));
            LOGGER.info("[xoc-ui-selftest] OK 临时强制更新组已恢复");
        }

        temporaryForceGroup = false;
    }

    private static void openAction(String optionId)
    {
        OptionSpec spec = XocConfigManager.schema() == null ? null : XocConfigManager.schema().find(optionId);
        ConfigStore store = XocConfigManager.store();

        if (spec == null || spec.action() == null || store == null)
        {
            throw new IllegalStateException("ACTION 选项缺失或没有回调: " + optionId);
        }

        spec.action().accept(store);
    }

    private static void close(Minecraft minecraft)
    {
        if (minecraft.screen != null)
        {
            minecraft.screen.onClose();
        }
    }

    private static void exerciseHudScreen(Minecraft minecraft)
    {
        Screen screen = minecraft.screen;
        int[] size = HudRenderer.measurePreview(minecraft);
        int[] origin = HudRenderer.panelOrigin(ClientConfig.get(), screen.width, screen.height,
                size[0], size[1]);
        int oldX = XocConfigManager.store().get("hud_offset_x").asInt();
        int oldY = XocConfigManager.store().get("hud_offset_y").asInt();
        HudAnchor anchor = HudAnchor.byId(ClientConfig.get().hudAnchor);

        if (!screen.mouseClicked(new MouseButtonEvent(origin[0] + 4.0D, origin[1] + 4.0D,
                new MouseButtonInfo(0, 0)), false))
        {
            throw new IllegalStateException("HUD 编辑屏没有接收面板点击");
        }

        if (!screen.mouseDragged(new MouseButtonEvent(origin[0] + 14.0D, origin[1] + 14.0D,
                new MouseButtonInfo(0, 0)), 10.0D, 10.0D))
        {
            throw new IllegalStateException("HUD 编辑屏没有接收拖动");
        }

        screen.mouseReleased(new MouseButtonEvent(origin[0] + 14.0D, origin[1] + 14.0D,
                new MouseButtonInfo(0, 0)));
        int newX = XocConfigManager.store().get("hud_offset_x").asInt();
        int newY = XocConfigManager.store().get("hud_offset_y").asInt();

        int expectedX = oldX + 10 * anchor.signX();
        int expectedY = oldY + 10 * anchor.signY();

        if (newX != expectedX || newY != expectedY)
        {
            throw new IllegalStateException("HUD 拖动偏移不正确: anchor=" + anchor.id()
                    + " old=" + oldX + "," + oldY + " new=" + newX + "," + newY);
        }

        XocConfigManager.setInt("hud_offset_x", oldX);
        XocConfigManager.setInt("hud_offset_y", oldY);
        XocConfigManager.applyAndPush();

        if (XocConfigManager.store().get("hud_offset_x").asInt() != oldX
                || XocConfigManager.store().get("hud_offset_y").asInt() != oldY)
        {
            throw new IllegalStateException("HUD 拖动测试后恢复失败");
        }

        LOGGER.info("[xoc-ui-selftest] OK HUD 编辑屏拖拽写回偏移并恢复");
    }
}
