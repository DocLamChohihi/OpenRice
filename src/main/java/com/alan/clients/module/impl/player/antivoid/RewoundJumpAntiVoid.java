package com.alan.clients.module.impl.player.antivoid;

import com.alan.clients.module.impl.player.AntiVoid;
import com.alan.clients.newevent.Listener;
import com.alan.clients.newevent.annotations.EventLink;
import com.alan.clients.newevent.impl.motion.PreMotionEvent;
import com.alan.clients.util.packet.PacketUtil;
import com.alan.clients.util.player.MoveUtil;
import com.alan.clients.value.Mode;
import com.alan.clients.value.impl.BooleanValue;
import com.alan.clients.value.impl.NumberValue;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.util.AxisAlignedBB;

public class RewoundJumpAntiVoid extends Mode<AntiVoid> {
    private final NumberValue distance = new NumberValue("Distance", this, 5, 0, 10, 1);
    private final BooleanValue jumpToLastGround = new BooleanValue("Jump To Last Ground", this, false);
    private final NumberValue motion = new NumberValue("Motion", this, 1, 0.1, 5, 0.1, this.jumpToLastGround::wo);
    private boolean jumped;

    @EventLink
    public final Listener<PreMotionEvent> onPreMotionEvent = var1x -> {
        double difference = aEg.thePlayer.aI - aEg.thePlayer.posY;
        if (aEg.thePlayer.onGround || difference <= this.distance.wo().doubleValue() || !this.isAboveVoid()) {
            this.jumped = false;
        } else if (!this.jumped) {
            PacketUtil.send(new C03PacketPlayer(true));
            aEg.thePlayer.motionY = this.jumpToLastGround.wo()
                ? getJumpMotion(difference + 0.25)
                : this.motion.wo().doubleValue();
            this.jumped = true;
        }
    };

    public RewoundJumpAntiVoid(String var1, AntiVoid var2) {
        super(var1, var2);
    }

    @Override
    public void onEnable() {
        this.jumped = false;
    }

    private boolean isAboveVoid() {
        AxisAlignedBB bb = aEg.thePlayer.getEntityBoundingBox();
        if (bb.minY <= 0.0) {
            return true;
        }

        AxisAlignedBB below = new AxisAlignedBB(
            bb.minX + 0.001,
            0.0,
            bb.minZ + 0.001,
            bb.maxX - 0.001,
            bb.minY - 0.001,
            bb.maxZ - 0.001
        );
        return aEg.theWorld.getCollidingBoundingBoxes(aEg.thePlayer, below).isEmpty();
    }

    private static double getJumpMotion(double distance) {
        double low = 0.0;
        double high = 10.0;

        for (int i = 0; i < 40; i++) {
            double middle = (low + high) / 2.0;
            if (getDistanceForMotion(middle) >= distance) {
                high = middle;
            } else {
                low = middle;
            }
        }

        return high;
    }

    private static double getDistanceForMotion(double motion) {
        double traveled = 0.0;

        while (motion > 0.0) {
            traveled += motion;
            motion = MoveUtil.predictedMotion(motion);
        }

        return traveled;
    }
}
