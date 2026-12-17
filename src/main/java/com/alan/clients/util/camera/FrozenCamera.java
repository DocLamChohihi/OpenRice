package com.alan.clients.util.camera;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;

/**
 * Source-level port of 6.9.95 hackclient.rise.aje.
 *
 * The 6.9.5 renderer has no pre-camera hook, so FrozenEntityRenderer applies this
 * override after getMouseOver and restores it at the end of renderWorld.
 */
public final class FrozenCamera {
    private static Entity entity;
    private static long freezeCount;
    private static double frozenX;
    private static double frozenY;
    private static double frozenZ;
    private static double previousX;
    private static double previousY;
    private static double previousZ;
    private static double targetX;
    private static double targetY;
    private static double targetZ;
    private static double smoothing;
    private static boolean active;
    private static double savedX;
    private static double savedY;
    private static double savedZ;
    private static double savedLastTickX;
    private static double savedLastTickY;
    private static double savedLastTickZ;
    private static double savedPrevX;
    private static double savedPrevY;
    private static double savedPrevZ;
    private static float savedCameraYaw;
    private static float savedPrevCameraYaw;
    private static float savedCameraPitch;
    private static float savedPrevCameraPitch;
    private static AxisAlignedBB savedBoundingBox;
    private static int renderFrames;
    private static double lastFrameX;
    private static double lastFrameY;
    private static double lastFrameZ;

    private FrozenCamera() {
    }

    private static void log(String message) {
        System.out.println("[FrozenCamera] " + System.currentTimeMillis() + " " + message);
    }

    public static int takeRenderFrameCount() {
        int frames = renderFrames;
        renderFrames = 0;
        return frames;
    }

    public static String status() {
        return String.format(
            "frozen=(%.3f, %.3f, %.3f) prev=(%.3f, %.3f, %.3f) lastFrame=(%.3f, %.3f, %.3f) smoothing=%.1f",
            frozenX,
            frozenY,
            frozenZ,
            previousX,
            previousY,
            previousZ,
            lastFrameX,
            lastFrameY,
            lastFrameZ,
            smoothing
        );
    }

    public static void freeze(Entity entity) {
        log(String.format("freeze at (%.3f, %.3f, %.3f)", entity.posX, entity.posY, entity.posZ));
        FrozenCamera.entity = entity;
        freezeCount++;
        frozenX = entity.posX;
        frozenY = entity.posY;
        frozenZ = entity.posZ;
        previousX = frozenX;
        previousY = frozenY;
        previousZ = frozenZ;
        targetX = frozenX;
        targetY = frozenY;
        targetZ = frozenZ;
    }

    public static void setSmoothing(double smoothing) {
        FrozenCamera.smoothing = Math.max(0.0, smoothing);
    }

    public static void setTarget(double x, double y, double z) {
        if (entity != null) {
            targetX = x;
            targetY = y;
            targetZ = z;
            if (!(smoothing > 0.0)) {
                previousX = frozenX;
                previousY = frozenY;
                previousZ = frozenZ;
                frozenX = x;
                frozenY = y;
                frozenZ = z;
            }
        }
    }

    public static void tick() {
        previousX = frozenX;
        previousY = frozenY;
        previousZ = frozenZ;
        if (entity != null) {
            if (smoothing <= 0.0) {
                frozenX = targetX;
                frozenY = targetY;
                frozenZ = targetZ;
            } else {
                double factor = 1.0 - Math.exp(-smoothing / 20.0);
                frozenX = frozenX + (targetX - frozenX) * factor;
                frozenY = frozenY + (targetY - frozenY) * factor;
                frozenZ = frozenZ + (targetZ - frozenZ) * factor;
            }
        }
    }

    public static void release() {
        if (entity != null) {
            log("release; " + status());
        }

        entity = null;
    }

    public static boolean isFrozen() {
        return entity != null;
    }

    public static long freezeCount() {
        return freezeCount;
    }

    public static double frozenX() {
        return frozenX;
    }

    public static double frozenZ() {
        return frozenZ;
    }

    /**
     * 6.9.95 aje.wG. Called immediately after the renderer's getMouseOver pass
     * and before the world passes so mouse interaction still uses the real
     * player position.
     */
    public static void beginRender() {
        Minecraft minecraft = Minecraft.getMinecraft();
        Entity viewEntity = minecraft.getRenderViewEntity();
        if (entity != null && viewEntity == entity && !entity.isDead) {
            float partialTicks = minecraft.timer.bWm;
            lastFrameX = previousX + (frozenX - previousX) * partialTicks;
            lastFrameY = previousY + (frozenY - previousY) * partialTicks;
            lastFrameZ = previousZ + (frozenZ - previousZ) * partialTicks;
            renderFrames++;
            savedX = entity.posX;
            savedY = entity.posY;
            savedZ = entity.posZ;
            savedLastTickX = entity.lastTickPosX;
            savedLastTickY = entity.lastTickPosY;
            savedLastTickZ = entity.lastTickPosZ;
            savedPrevX = entity.prevPosX;
            savedPrevY = entity.prevPosY;
            savedPrevZ = entity.prevPosZ;
            savedBoundingBox = entity.getEntityBoundingBox();
            entity.posX = frozenX;
            entity.posY = frozenY;
            entity.posZ = frozenZ;
            entity.lastTickPosX = entity.prevPosX = previousX;
            entity.lastTickPosY = entity.prevPosY = previousY;
            entity.lastTickPosZ = entity.prevPosZ = previousZ;
            entity.setEntityBoundingBox(
                savedBoundingBox.offset(frozenX - savedX, frozenY - savedY, frozenZ - savedZ)
            );
            if (entity instanceof EntityPlayer player) {
                savedCameraYaw = player.cameraYaw;
                savedPrevCameraYaw = player.prevCameraYaw;
                savedCameraPitch = player.cameraPitch;
                savedPrevCameraPitch = player.prevCameraPitch;
                player.cameraYaw = player.prevCameraYaw = player.cameraPitch = player.prevCameraPitch = 0.0F;
            }

            active = true;
        } else {
            if (entity != null) {
                log(
                    "DROPPED by render pass: "
                        + (entity.isDead ? "entity is dead" : "render view entity changed")
                        + "; "
                        + status()
                );
            }

            entity = null;
        }
    }

    /**
     * 6.9.95 aje.wH. Restores the entity state saved by beginRender.
     */
    public static void endRender() {
        if (active) {
            active = false;
            Entity restoreEntity = entity != null ? entity : Minecraft.getMinecraft().getRenderViewEntity();
            if (restoreEntity != null) {
                restoreEntity.posX = savedX;
                restoreEntity.posY = savedY;
                restoreEntity.posZ = savedZ;
                restoreEntity.lastTickPosX = savedLastTickX;
                restoreEntity.lastTickPosY = savedLastTickY;
                restoreEntity.lastTickPosZ = savedLastTickZ;
                restoreEntity.prevPosX = savedPrevX;
                restoreEntity.prevPosY = savedPrevY;
                restoreEntity.prevPosZ = savedPrevZ;
                restoreEntity.setEntityBoundingBox(savedBoundingBox);
                if (restoreEntity instanceof EntityPlayer player) {
                    player.cameraYaw = savedCameraYaw;
                    player.prevCameraYaw = savedPrevCameraYaw;
                    player.cameraPitch = savedCameraPitch;
                    player.prevCameraPitch = savedPrevCameraPitch;
                }
            }
        }
    }
}
