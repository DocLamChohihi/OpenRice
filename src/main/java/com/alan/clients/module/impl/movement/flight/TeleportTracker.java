package com.alan.clients.module.impl.movement.flight;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Predicts the position of the next 1.8 teleport acknowledgement and learns repeated
 * movement vectors from real server corrections. Port of hackclient.rise.ahw.
 *
 * The tracker never sends packets itself; PredictionTest decides when a planned target
 * may be accepted into the player's position.
 */
final class TeleportTracker {
    private static final int MAX_PENDING = 64;

    private final Deque<PendingReply> pending = new ArrayDeque<>();
    private TeleportTarget planned;
    private int plannedTick;
    private int acceptTick;
    private TeleportTarget lastTarget;
    private double deltaX;
    private double deltaZ;
    private int consistentDeltas;
    private boolean hasVector;
    private boolean serverReplied;
    private int matchedPendingTick = -1;
    private String error;
    private String waiting;

    void reset() {
        this.pending.clear();
        this.planned = null;
        this.lastTarget = null;
        this.deltaX = this.deltaZ = 0.0;
        this.consistentDeltas = 0;
        this.hasVector = this.serverReplied = false;
        this.matchedPendingTick = -1;
        this.error = null;
        this.waiting = null;
    }

    TeleportMatch observe(TeleportTarget target) {
        this.matchedPendingTick = -1;
        if (this.error != null) {
            return TeleportMatch.PASS;
        }

        if (!target.isFinite()) {
            this.fail("non-finite teleport");
            return TeleportMatch.FAILED;
        }

        if (this.waiting != null) {
            this.reset();
            this.lastTarget = target;
            return TeleportMatch.RESYNC;
        }

        if (this.planned != null && this.planned.matches(target)) {
            this.reset();
            this.lastTarget = target;
            return TeleportMatch.RESYNC;
        }

        if (this.serverReplied && this.lastTarget != null && this.lastTarget.matches(target)) {
            this.fail("server repeated an already observed target; newer replies outstanding=" + this.pending.size());
            return TeleportMatch.FAILED;
        }

        boolean matched = false;
        if (!this.pending.isEmpty()) {
            TeleportTarget firstPending = this.pending.peekFirst().target;
            int checked = 0;

            for (PendingReply reply : this.pending) {
                checked++;
                if (reply.target.matches(target)) {
                    matched = true;
                    this.matchedPendingTick = reply.dispatchTick;
                    break;
                }
            }

            if (!matched) {
                this.fail(
                    "target mismatch: expected " + firstPending + " actual " + target
                        + String.format(
                            " deltaXYZ=(%a,%a,%a) deltaYaw=%a deltaPitch=%a",
                            target.x - firstPending.x,
                            target.y - firstPending.y,
                            target.z - firstPending.z,
                            target.yaw - firstPending.yaw,
                            target.pitch - firstPending.pitch
                        )
                );
                return TeleportMatch.FAILED;
            }

            while (checked-- > 0) {
                this.pending.removeFirst();
            }
        }

        if (!matched) {
            this.planned = null;
        }

        if (this.lastTarget != null && !matched) {
            double nextDeltaX = target.x - this.lastTarget.x;
            double nextDeltaZ = target.z - this.lastTarget.z;
            boolean samePlane = TeleportTarget.sameDouble(target.y, this.lastTarget.y)
                && TeleportTarget.sameFloat(target.yaw, this.lastTarget.yaw)
                && TeleportTarget.sameFloat(target.pitch, this.lastTarget.pitch);
            if (samePlane
                && Double.isFinite(nextDeltaX)
                && Double.isFinite(nextDeltaZ)
                && (nextDeltaX != 0.0 || nextDeltaZ != 0.0)) {
                this.consistentDeltas = this.hasVector
                    && TeleportTarget.sameDouble(nextDeltaX, this.deltaX)
                    && TeleportTarget.sameDouble(nextDeltaZ, this.deltaZ)
                    ? this.consistentDeltas + 1
                    : 0;
                this.deltaX = nextDeltaX;
                this.deltaZ = nextDeltaZ;
                this.hasVector = true;
            } else {
                this.hasVector = false;
                this.consistentDeltas = 0;
            }
        }

        this.lastTarget = target;
        return matched ? TeleportMatch.MATCH : TeleportMatch.PASS;
    }

    TeleportTarget plan(int tick, int timeout, int window, TeleportTarget start, TeleportTarget move) {
        return this.plan(tick, timeout, window, start, move, true);
    }

    TeleportTarget plan(int tick, int timeout, int window, int delayTicks, TeleportTarget start, TeleportTarget move) {
        TeleportTarget target = this.plan(tick, timeout, window, start, move, false);
        if (target != null) {
            this.planned = target;
            this.plannedTick = tick;
            this.acceptTick = tick + Math.max(0, delayTicks);
        }

        return target;
    }

    private TeleportTarget plan(
        int tick,
        int timeout,
        int window,
        TeleportTarget start,
        TeleportTarget move,
        boolean addPending
    ) {
        this.expire(tick, timeout);
        if (this.planned != null || this.waiting != null) {
            return null;
        }

        if (this.error != null || this.lastTarget == null || !this.hasVector || this.consistentDeltas < 1) {
            return null;
        }

        if (!start.isFinite() || !move.isFinite()) {
            this.fail("non-finite movement");
            return null;
        }

        if (TeleportTarget.sameFloat(move.yaw, this.lastTarget.yaw)
            && TeleportTarget.sameFloat(move.pitch, this.lastTarget.pitch)) {
            if (this.currentOrigin().samePosition(start)) {
                if (this.pending.size() >= Math.max(1, Math.min(MAX_PENDING, window))) {
                    this.wait("prediction window full; waiting for a real correction");
                    return null;
                }

                return this.advance(tick, timeout, window, move.yaw, move.pitch, addPending);
            }

            if (!this.serverReplied && this.pending.isEmpty()) {
                this.hasVector = false;
                this.consistentDeltas = 0;
                return null;
            }

            this.fail("movement origin mismatch: expected " + this.currentOrigin() + " actual " + start);
            return null;
        }

        if (!this.pending.isEmpty()) {
            this.wait("rotation changed with predicted replies outstanding");
        } else {
            this.hasVector = false;
            this.consistentDeltas = 0;
        }

        return null;
    }

    private TeleportTarget currentOrigin() {
        return this.pending.isEmpty() ? this.lastTarget : this.pending.peekLast().target;
    }

    private TeleportTarget advance(int tick, int timeout, int window, float yaw, float pitch, boolean addPending) {
        this.expire(tick, timeout);
        if (this.error != null || this.waiting != null || this.planned != null) {
            return null;
        }

        if (this.lastTarget != null
            && this.hasVector
            && this.consistentDeltas >= 1
            && this.pending.size() < Math.max(1, Math.min(MAX_PENDING, window))
            && TeleportTarget.sameFloat(yaw, this.lastTarget.yaw)
            && TeleportTarget.sameFloat(pitch, this.lastTarget.pitch)) {
            TeleportTarget origin = this.currentOrigin();
            TeleportTarget next = new TeleportTarget(origin.x + this.deltaX, origin.y, origin.z + this.deltaZ, origin.yaw, origin.pitch);
            if (next.isFinite() && !next.matches(origin)) {
                if (addPending) {
                    this.pending.addLast(new PendingReply(next, tick));
                    this.serverReplied = true;
                }

                return next;
            }

            this.fail("step cannot advance the target");
            return null;
        }

        return null;
    }

    boolean hasPlan() {
        return this.planned != null;
    }

    int plannedTick() {
        return this.planned == null ? -1 : this.plannedTick;
    }

    int acceptTick() {
        return this.planned == null ? -1 : this.acceptTick;
    }

    TeleportTarget accept(int tick, int timeout) {
        this.expire(tick, timeout);
        if (this.planned == null || this.error != null || this.waiting != null || tick < this.acceptTick) {
            return null;
        }

        if (tick > this.acceptTick) {
            this.fail("planned reply missed its dispatch tick");
            return null;
        }

        TeleportTarget target = this.planned;
        this.planned = null;
        this.pending.addLast(new PendingReply(target, tick));
        this.serverReplied = true;
        return target;
    }

    void fail(String reason) {
        if (this.error == null) {
            this.error = reason;
        }

        this.pending.clear();
        this.planned = null;
    }

    private void wait(String reason) {
        if (this.error == null && this.waiting == null) {
            this.waiting = reason;
        }

        this.planned = null;
    }

    private void expire(int tick, int timeout) {
        if (!this.pending.isEmpty() && tick - this.pending.peekFirst().dispatchTick > timeout) {
            this.wait("prediction feedback timed out; waiting for a real correction");
            this.pending.clear();
        }
    }

    String waitingReason() {
        return this.waiting;
    }

    int pendingCount() {
        return this.pending.size();
    }

    int matchedDispatchTick() {
        return this.matchedPendingTick;
    }

    String error() {
        return this.error;
    }

    private static final class PendingReply {
        final TeleportTarget target;
        final int dispatchTick;

        PendingReply(TeleportTarget target, int dispatchTick) {
            this.target = target;
            this.dispatchTick = dispatchTick;
        }
    }
}
