package com.alan.clients.module.impl.player.scaffold.tower;

import com.alan.clients.module.impl.movement.Speed;
import com.alan.clients.module.impl.player.Scaffold;
import com.alan.clients.newevent.Listener;
import com.alan.clients.newevent.annotations.EventLink;
import com.alan.clients.newevent.impl.input.MoveInputEvent;
import com.alan.clients.newevent.impl.motion.PreUpdateEvent;
import com.alan.clients.newevent.impl.motion.StrafeEvent;
import com.alan.clients.util.player.MoveUtil;
import com.alan.clients.util.player.PlayerUtil;
import com.alan.clients.value.Mode;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.Vec3;

/**
 * Port of the 6.9.95 "Rewound Tower" scaffold mode.
 * The display label was recovered from the 6.9.95 encrypted string table.
 */
public final class RewoundTower extends Mode<Scaffold> {
    @EventLink(value = 0)
    private final Listener<MoveInputEvent> onMoveInput = var1x -> {
        if (this.isTowering()) {
            var1x.setJump(false);
        }
    };
    @EventLink(value = 0)
    private final Listener<StrafeEvent> onStrafe = var1x -> {
        if (this.isTowering() && (var1x.getForward() != 0.0F || var1x.getStrafe() != 0.0F)) {
            Speed speed = this.e(Speed.class);
            if (speed == null || !speed.isEnabled() || !speed.getMode().wo().getName().equals("NCP")) {
                double allowed = MoveUtil.getAllowedHorizontalDistance();
                if (!aEg.thePlayer.isSprinting()) {
                    allowed /= 1.2999999523162842;
                }

                var1x.setSpeed(allowed * 0.98);
            }
        }
    };
    @EventLink(value = 1)
    private final Listener<PreUpdateEvent> onPreUpdate = var1x -> {
        if (this.isTowering()) {
            if (aEg.thePlayer.onGround) {
                aEg.thePlayer.motionY = MoveUtil.jumpMotion();
            } else {
                double posY = aEg.thePlayer.posY;
                double floorY = Math.floor(posY);
                double fraction = posY - floorY;
                double motionY = aEg.thePlayer.motionY;
                boolean goingUp = motionY > 0.0 && fraction <= 0.00153598;
                boolean goingDown = motionY < 0.0 && fraction <= 0.025;
                if ((goingUp || goingDown) && PlayerUtil.ad(fraction + 0.001)) {
                    aEg.thePlayer.setPosition(aEg.thePlayer.posX, floorY, aEg.thePlayer.posZ);
                    aEg.thePlayer.motionY = MoveUtil.jumpMotion();
                }
            }
        }
    };

    public RewoundTower(String var1, Scaffold var2) {
        super(var1, var2);
    }

    public boolean isTowering() {
        return aEg.thePlayer != null
            && aEg.gameSettings.keyBindJump.isKeyDown()
            && !aEg.thePlayer.isInWater()
            && !aEg.thePlayer.isInLava()
            && !aEg.thePlayer.capabilities.isFlying
            && !aEg.thePlayer.isRiding();
    }

    /**
     * Predicted supporting block column used by the mode. The 6.9.95 Scaffold does not
     * currently invoke this helper directly, but it is kept for parity with the mode body.
     */
    public Vec3 getPlacementPosition() {
        double x = aEg.thePlayer.posX;
        double y = aEg.thePlayer.posY;
        double z = aEg.thePlayer.posZ;
        double floorY = Math.floor(y);
        double motionX = aEg.thePlayer.motionX;
        double motionY = aEg.thePlayer.motionY;
        double motionZ = aEg.thePlayer.motionZ;
        double fraction = y - floorY;
        if (!aEg.thePlayer.onGround && motionY > 0.0 && fraction > 0.00153598) {
            float forward = aEg.thePlayer.movementInput.moveForward * 0.98F;
            float strafe = aEg.thePlayer.movementInput.moveStrafe * 0.98F;
            double length = Math.max(1.0, Math.hypot(forward, strafe));
            double factor = aEg.thePlayer.jumpMovementFactor / length;
            double yaw = Math.toRadians(aEg.thePlayer.pr);
            double offsetX = (strafe * Math.cos(yaw) - forward * Math.sin(yaw)) * factor;
            double offsetZ = (forward * Math.cos(yaw) + strafe * Math.sin(yaw)) * factor;
            AxisAlignedBB box = aEg.thePlayer.getEntityBoundingBox();

            for (int i = 0; i < 3; i++) {
                motionX += offsetX;
                motionZ += offsetZ;
                AxisAlignedBB nextBox = box.offset(motionX, motionY, motionZ);
                if (!aEg.theWorld.getCollidingBoundingBoxes(aEg.thePlayer, nextBox).isEmpty()) {
                    break;
                }

                x += motionX;
                y += motionY;
                z += motionZ;
                box = nextBox;
                if (y >= floorY + 1.0) {
                    break;
                }

                motionX *= 0.91;
                motionY = MoveUtil.predictedMotion(motionY);
                motionZ *= 0.91;
            }

            if (y < floorY + 1.0) {
                x = aEg.thePlayer.posX;
                z = aEg.thePlayer.posZ;
            }
        }

        BlockPos pos = new BlockPos(x, floorY - 1.0, z);
        if (!aEg.theWorld.getBlockState(pos).getBlock().canPlaceBlockAt(aEg.theWorld, pos)) {
            pos = new BlockPos(aEg.thePlayer.posX, floorY - 1.0, aEg.thePlayer.posZ);
            if (!aEg.theWorld.getBlockState(pos).getBlock().canPlaceBlockAt(aEg.theWorld, pos)) {
                return null;
            }
        }

        Vec3 vec = new Vec3(pos.getX(), pos.getY(), pos.getZ());
        return PlayerUtil.getEnumFacing(vec) != null
            ? vec
            : PlayerUtil.a(pos.getX() + 0.5 - aEg.thePlayer.posX, 0.0, pos.getZ() + 0.5 - aEg.thePlayer.posZ, (int)floorY);
    }
}
