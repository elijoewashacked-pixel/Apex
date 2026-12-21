package com.apex.client.gui;

import com.apex.client.ApexProfileManager;
import com.apex.client.config.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/** Named save/load/delete UI for full Apex visual profiles. */
public final class ApexProfileManagerScreen extends Screen {
    private final Screen parent;
    private EditBox nameBox;
    private List<String> profiles = List.of();
    private String selected;
    private String status = "PROFILES ARE STORED LOCALLY IN CONFIG/APEX-PROFILES";
    private int panelX, panelY, panelW, panelH;
    private int listTop, selectedIndex = -1, listScroll;

    public ApexProfileManagerScreen(Screen parent) {
        super(Component.literal("Apex Profile Manager"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        panelW = Math.min(560, width - 24);
        panelH = Math.min(500, height - 24);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;
        nameBox = new EditBox(font, panelX + 18, panelY + 70, panelW - 36, 22,
                Component.literal("Profile name"));
        nameBox.setHint(Component.literal("Enter a name (up to 32 characters)"));
        nameBox.setMaxLength(32);
        nameBox.setBordered(false);
        nameBox.setTextColor(0xFFEAF3FF);
        addRenderableWidget(nameBox);
        listTop = panelY + 116;
        refreshProfiles();
    }

    private void refreshProfiles() {
        profiles = ApexProfileManager.profiles();
        if (selected != null && !profiles.contains(selected)) selected = null;
        selectedIndex = selected == null ? -1 : profiles.indexOf(selected);
        int visibleRows = Math.max(1, (panelY + panelH - 94 - listTop) / 34);
        listScroll = Math.max(0, Math.min(listScroll, Math.max(0, profiles.size() - visibleRows)));
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, 0x82030A16);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        ApexTheme theme = ApexTheme.current();
        ApexEditorComponents.drawGlassSurface(g, panelX, panelY, panelX + panelW,
                panelY + panelH, 16, 0xE20A1422, 86, 50, com.apex.client.VisualSettings.accentColor);
        ApexEditorComponents.drawText(g, font, "APEX  /  PROFILE MANAGER",
                panelX + 18, panelY + 16, theme.textPrimary(), theme);
        ApexEditorComponents.drawText(g, font, "SAVE COMPLETE HUD, VIEWMODEL, THEME AND CAMERA CONFIGURATIONS",
                panelX + 18, panelY + 36, theme.textSecondary(), theme);
        ApexEditorComponents.drawRow(g, panelX + 14, panelY + 64, panelW - 28, 34,
                theme, false, false);
        ApexEditorComponents.drawText(g, font, status, panelX + 18, panelY + 104,
                theme.textSecondary(), theme);

        int rowY = listTop;
        int maxRows = Math.max(1, (panelY + panelH - 94 - listTop) / 34);
        for (int row = 0; row < Math.min(maxRows, profiles.size() - listScroll); row++) {
            int i = listScroll + row;
            String item = profiles.get(i);
            int y = rowY + row * 34;
            boolean active = item.equals(selected);
            boolean hovered = inside(mouseX, mouseY, panelX + 16, y, panelW - 32, 28);
            ApexEditorComponents.drawRow(g, panelX + 16, y, panelW - 32, 28,
                    theme, hovered, active);
            ApexEditorComponents.drawText(g, font, item, panelX + 27, y + 9,
                    theme.textPrimary(), theme);
            if (active) ApexEditorComponents.drawText(g, font, "SELECTED",
                    panelX + panelW - 83, y + 9, theme.textPrimary(), theme);
        }
        if (profiles.isEmpty()) {
            ApexEditorComponents.drawText(g, font, "NO SAVED PROFILES YET",
                    panelX + 22, listTop + 12, theme.textSecondary(), theme);
        }
        int buttonsY = panelY + panelH - 66;
        drawButton(g, mouseX, mouseY, panelX + 18, buttonsY, 72, 26, "SAVE NEW", true);
        drawButton(g, mouseX, mouseY, panelX + 96, buttonsY, 78, 26, "OVERWRITE", selected != null);
        drawButton(g, mouseX, mouseY, panelX + 180, buttonsY, 52, 26, "LOAD", selected != null);
        drawButton(g, mouseX, mouseY, panelX + 238, buttonsY, 58, 26, "DELETE", selected != null);
        drawButton(g, mouseX, mouseY, panelX + 302, buttonsY, 58, 26, "EXPORT", selected != null);
        drawButton(g, mouseX, mouseY, panelX + 366, buttonsY, 58, 26, "IMPORT", true);
        drawButton(g, mouseX, mouseY, panelX + 430, buttonsY, 70, 26, "FOLDER", true);
        drawButton(g, mouseX, mouseY, panelX + panelW - 84, panelY + 16, 66, 22, "DONE", true);
        super.render(g, mouseX, mouseY, delta);
    }

    private void drawButton(GuiGraphics g, int mx, int my, int x, int y,
                            int w, int h, String label, boolean enabled) {
        ApexEditorComponents.drawButton(g, font, x, y, w, h, label, enabled,
                inside(mx, my, x, y, w, h), false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return super.mouseClicked(event, doubleClick);
        double mx = event.x(), my = event.y();
        if (inside(mx, my, panelX + panelW - 84, panelY + 16, 66, 22)) {
            onClose(); return true;
        }
        int buttonsY = panelY + panelH - 66;
        if (inside(mx, my, panelX + 18, buttonsY, 72, 26)) {
            if (ApexProfileManager.save(nameBox.getValue())) {
                selected = nameBox.getValue().trim();
                refreshProfiles();
                status = "PROFILE SAVED";
            } else status = "INVALID NAME OR SAVE FAILED";
            return true;
        }
        if (inside(mx, my, panelX + 96, buttonsY, 78, 26)) {
            if (selected != null && ApexProfileManager.save(selected)) status = "PROFILE OVERWRITTEN";
            else status = "SAVE FAILED";
            refreshProfiles(); return true;
        }
        if (inside(mx, my, panelX + 180, buttonsY, 52, 26)) {
            if (selected != null && ApexProfileManager.load(selected)) {
                status = "PROFILE LOADED";
                ClientConfig.save();
            } else status = "LOAD FAILED";
            return true;
        }
        if (inside(mx, my, panelX + 238, buttonsY, 58, 26)) {
            if (selected != null && ApexProfileManager.delete(selected)) {
                status = "PROFILE DELETED"; selected = null; refreshProfiles();
            } else status = "DELETE FAILED";
            return true;
        }
        if (inside(mx, my, panelX + 302, buttonsY, 58, 26)) {
            status = selected != null && ApexProfileManager.exportToDialog(selected)
                    ? "PROFILE EXPORTED" : "EXPORT CANCELLED OR FAILED";
            return true;
        }
        if (inside(mx, my, panelX + 366, buttonsY, 58, 26)) {
            String imported = ApexProfileManager.importFromDialog();
            if (imported != null) {
                selected = imported;
                nameBox.setValue(imported);
                status = "IMPORTED  ·  " + imported;
                refreshProfiles();
            } else status = "IMPORT CANCELLED OR INVALID JSON";
            return true;
        }
        if (inside(mx, my, panelX + 430, buttonsY, 70, 26)) {
            status = ApexProfileManager.openFolder() ? "OPENED PROFILE FOLDER" : "FOLDER UNAVAILABLE";
            return true;
        }
        int maxRows = Math.max(1, (panelY + panelH - 94 - listTop) / 34);
        for (int row = 0; row < Math.min(maxRows, profiles.size() - listScroll); row++) {
            int i = listScroll + row;
            int y = listTop + row * 34;
            if (inside(mx, my, panelX + 16, y, panelW - 32, 28)) {
                selectedIndex = i;
                selected = profiles.get(i);
                nameBox.setValue(selected);
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY,
                                 double horizontalAmount, double verticalAmount) {
        int maxRows = Math.max(1, (panelY + panelH - 94 - listTop) / 34);
        if (inside(mouseX, mouseY, panelX + 12, listTop,
                panelW - 24, maxRows * 34)) {
            listScroll = Math.max(0, Math.min(Math.max(0, profiles.size() - maxRows),
                    listScroll - (int) Math.signum(verticalAmount)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public void onClose() {
        ClientConfig.save();
        Minecraft.getInstance().setScreen(parent);
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    @Override
    public boolean isPauseScreen() { return false; }
}