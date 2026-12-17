package com.alan.clients.util.camera;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.resources.IResourceManager;

/**
 * Hooks 6.9.95 aje.wG/wH into the 6.9.5 EntityRenderer.renderWorld sequence.
 *
 * 6.9.95 runs aje.wG after getMouseOver and before the world passes. The 6.9.5
 * renderer has no event at that point, so this subclass captures the first
 * getMouseOver call made by renderWorld and then applies the frozen camera.
 */
public final class FrozenEntityRenderer extends EntityRenderer {
    private boolean renderingWorld;
    private boolean mouseOverCaptured;

    public FrozenEntityRenderer(Minecraft minecraft, IResourceManager resourceManager) {
        super(minecraft, resourceManager);
    }

    @Override
    public void renderWorld(float partialTicks, long finishTimeNano) {
        this.renderingWorld = true;
        this.mouseOverCaptured = false;
        try {
            super.renderWorld(partialTicks, finishTimeNano);
        } finally {
            this.renderingWorld = false;
            FrozenCamera.endRender();
        }
    }

    @Override
    public void getMouseOver(float partialTicks) {
        super.getMouseOver(partialTicks);
        if (this.renderingWorld && !this.mouseOverCaptured) {
            this.mouseOverCaptured = true;
            FrozenCamera.beginRender();
        }
    }
}
