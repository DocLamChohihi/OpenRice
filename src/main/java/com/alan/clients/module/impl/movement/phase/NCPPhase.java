package com.alan.clients.module.impl.movement.phase;

import com.alan.clients.component.impl.player.RotationComponent;
import com.alan.clients.component.impl.player.rotationcomponent.MovementFix;
import com.alan.clients.module.impl.movement.Phase;
import com.alan.clients.newevent.Listener;
import com.alan.clients.newevent.annotations.EventLink;
import com.alan.clients.newevent.impl.motion.PreMotionEvent;
import com.alan.clients.newevent.impl.motion.PushOutOfBlockEvent;
import com.alan.clients.newevent.impl.other.MoveEvent;
import com.alan.clients.newevent.impl.other.TeleportEvent;
import com.alan.clients.util.vector.Vector2f;
import com.alan.clients.util.packet.PacketUtil;
import com.alan.clients.util.player.MoveUtil;
import com.alan.clients.util.player.PlayerUtil;
import com.alan.clients.value.Mode;
import net.minecraft.network.play.client.C03PacketPlayer;

public final class NCPPhase extends Mode<Phase> {
    private boolean phasing;
    private boolean collided;
    private int phaseTicks = -1;
    private int rotationTicks;

    @EventLink
    private final Listener<MoveEvent> onMove = var1x -> {
        boolean colliding = PlayerUtil.vk();
        if (this.phaseTicks >= 0 && colliding) {
            this.collided = true;
        }

        if (this.phaseTicks >= 0 && this.collided && !colliding) {
            this.phasing = false;
            this.phaseTicks = -1;
        } else {
            if (aEg.thePlayer.isCollidedHorizontally && this.phaseTicks != 0) {
                this.startPhase();
            }

            if (this.phaseTicks >= 0) {
                if (this.phaseTicks == 0) {
                    applyMove(var1x, 0.0);
                    if (MoveUtil.isMoving()) {
                        double direction = MoveUtil.direction();
                        aEg.thePlayer.setPosition(
                            aEg.thePlayer.posX - Math.sin(direction) * 6.000000238415E-4,
                            aEg.thePlayer.posY,
                            aEg.thePlayer.posZ + Math.cos(direction) * 6.000000238415E-4
                        );
                    }
                } else {
                    if (!colliding) {
                        this.phasing = false;
                        applyMove(var1x, 0.0);
                        return;
                    }

                    applyMove(var1x, this.phasing ? 0.617 : 0.03);
                }

                this.phaseTicks++;
            }
        }
    };

    @EventLink
    private final Listener<PreMotionEvent> onPreMotion = var1x -> {
        float yaw = var1x.getYaw();
        float pitch = var1x.getPitch();
        boolean rotate = false;
        if (aEg.gameSettings.keyBindSneak.isKeyDown() && !MoveUtil.isMoving()) {
            double posY = aEg.thePlayer.posY;
            if (PlayerUtil.ad(0.0010000000474974513) && !PlayerUtil.vk()) {
                aEg.thePlayer.setPosition(aEg.thePlayer.posX, posY - 1.0, aEg.thePlayer.posZ);
                var1x.setPosY(posY - 1.0);
                var1x.setForcedPositionUpdate(true);
                yaw += 10.0F;
                rotate = true;
                aEg.thePlayer.motionY = 0.0;
            } else if (posY == (int)posY) {
                aEg.thePlayer.setPosition(aEg.thePlayer.posX, posY - 0.3, aEg.thePlayer.posZ);
            }
        }

        if (this.phaseTicks > 0 && this.phasing && PlayerUtil.vk()) {
            this.rotationTicks++;
            yaw += (float)Math.sin(this.rotationTicks) * 5.0F;
            pitch += (float)Math.cos(this.rotationTicks) * 5.0F;
            rotate = true;
        }

        if (rotate) {
            RotationComponent.d(false);
            RotationComponent.setRotations(new Vector2f(yaw, pitch), 10.0, MovementFix.OFF);
        }

        if (this.phaseTicks >= 0) {
            var1x.setForcedPositionUpdate(true);
        }
    };

    /**
     * 6.9.95 adds PreMotionEvent#k(boolean) (forced position update) to force a movement
     * packet. The 6.9.5 player sends from its own fields, so force that same decision by
     * making its 20-tick position refresh timer due. This runs after all normal listeners.
     */
    @EventLink(value = -101)
    private final Listener<PreMotionEvent> onPreMotionForcePacket = var1x -> {
        if (var1x.isForcedPositionUpdate()) {
            aEg.thePlayer.positionUpdateTicks = 20;
        }
    };

    @EventLink
    private final Listener<TeleportEvent> onTeleport = var1x -> {
        var1x.setYaw(aEg.thePlayer.pl);
        var1x.setPitch(aEg.thePlayer.rotationPitch);
        this.phasing = true;
    };

    @EventLink
    private final Listener<PushOutOfBlockEvent> onPushOutOfBlock = var1x -> var1x.setCancelled(true);

    public NCPPhase(String var1, Phase var2) {
        super(var1, var2);
    }

    @Override
    public void onEnable() {
        this.phasing = false;
        this.collided = false;
        this.rotationTicks = 0;
        this.phaseTicks = -1;
        if (aEg.thePlayer != null && aEg.thePlayer.isCollidedHorizontally) {
            this.startPhase();
        }
    }

    private void startPhase() {
        if (this.phaseTicks < 0) {
            this.collided = false;
        }

        this.phaseTicks = 0;
        if (aEg.thePlayer.onGround) {
            PacketUtil.send(
                new C03PacketPlayer.C04PacketPlayerPosition(
                    aEg.thePlayer.posX,
                    aEg.thePlayer.posY + 0.0626,
                    aEg.thePlayer.posZ,
                    false
                )
            );
        }
    }

    private static void applyMove(MoveEvent event, double speed) {
        MoveUtil.setMoveEvent(event, speed);
        aEg.thePlayer.motionX = event.getPosX();
        aEg.thePlayer.motionZ = event.getPosZ();
    }
}
