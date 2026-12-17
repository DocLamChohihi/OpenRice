package com.alan.clients.module.impl.movement.flight;

import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C03PacketPlayer.C06PacketPlayerPosLook;

/**
 * Immutable teleport target used by PredictionTest's early-confirm tracker.
 * Port of hackclient.rise.ahz.
 */
final class TeleportTarget {
    final double x;
    final double y;
    final double z;
    final float yaw;
    final float pitch;

    TeleportTarget(double x, double y, double z, float yaw, float pitch) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
    }

    /** Exact full target comparison. */
    boolean matches(TeleportTarget other) {
        return this.samePosition(other) && sameFloat(this.yaw, other.yaw) && sameFloat(this.pitch, other.pitch);
    }

    /** Exact position comparison, ignoring rotation. */
    boolean samePosition(TeleportTarget other) {
        return sameDouble(this.x, other.x) && sameDouble(this.y, other.y) && sameDouble(this.z, other.z);
    }

    C03PacketPlayer.C06PacketPlayerPosLook toPacket() {
        return new C06PacketPlayerPosLook(this.x, this.y, this.z, this.yaw, this.pitch, false);
    }

    boolean isFinite() {
        return Double.isFinite(this.x)
            && Double.isFinite(this.y)
            && Double.isFinite(this.z)
            && Float.isFinite(this.yaw)
            && Float.isFinite(this.pitch);
    }

    static boolean sameDouble(double a, double b) {
        return Double.doubleToRawLongBits(a) == Double.doubleToRawLongBits(b);
    }

    static boolean sameFloat(float a, float b) {
        return Float.floatToRawIntBits(a) == Float.floatToRawIntBits(b);
    }

    @Override
    public String toString() {
        return String.format("xyz=(%a,%a,%a) yaw=%a pitch=%a", this.x, this.y, this.z, this.yaw, this.pitch);
    }
}
