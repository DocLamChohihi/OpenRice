package com.alan.clients.module.impl.movement.flight;

import com.alan.clients.component.impl.player.BlinkComponent;
import com.alan.clients.component.impl.player.PacketQueueComponent;
import com.alan.clients.component.impl.render.NotificationComponent;
import com.alan.clients.module.impl.movement.Flight;
import com.alan.clients.module.impl.movement.Speed;
import com.alan.clients.module.impl.render.FreeLook;
import com.alan.clients.newevent.Listener;
import com.alan.clients.newevent.annotations.EventLink;
import com.alan.clients.newevent.impl.input.MouseLookEvent;
import com.alan.clients.newevent.impl.motion.PostMotionEvent;
import com.alan.clients.newevent.impl.motion.PreMotionEvent;
import com.alan.clients.newevent.impl.motion.PreUpdateEvent;
import com.alan.clients.newevent.impl.other.MoveEvent;
import com.alan.clients.newevent.impl.other.TeleportEvent;
import com.alan.clients.newevent.impl.other.WorldChangeEvent;
import com.alan.clients.newevent.impl.packet.PacketReceiveEvent;
import com.alan.clients.newevent.impl.packet.PacketSendEvent;
import com.alan.clients.util.camera.FrozenCamera;
import com.alan.clients.util.packet.PacketUtil;
import com.alan.clients.util.player.MoveUtil;
import com.alan.clients.value.Mode;
import com.alan.clients.value.impl.BooleanValue;
import com.alan.clients.value.impl.NumberValue;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import de.florianmichael.vialoadingbase.ViaLoadingBase;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C03PacketPlayer.C04PacketPlayerPosition;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S08PacketPlayerPosLook.EnumFlags;
import org.lwjgl.input.Keyboard;

/**
 * Port of 6.9.95 PredictionTestMode.
 *
 * The early-confirm teleport tracker and the hidden-flight camera prediction are
 * ported in full. 6.9.95 hackclient.rise.aje is FrozenCamera, the dz mouse-look
 * cancellation event is MouseLookEvent, and the renderer position override is
 * installed through FrozenEntityRenderer.
 */
public final class PredictionTestFlight extends Mode<Flight> {
    private static final double VANILLA_KICK_OFFSET = -0.04;
    private static final int VANILLA_KICK_INTERVAL = 40;
    private static final double DROP_DISTANCE = 3.0;
    private static final int FREE_END_TICKS = 90;
    private static final int HOVER_FAIL_TICKS = 200;
    private static final double TELEPORT_DISTANCE = 0.892;
    private static final double DEFAULT_INTERVAL = 5.2;
    private static final double OVERDUE_FACTOR = 2.5;
    private static final double ANCHOR_JUMP = 0.41;
    private static final double INTERVAL_MARGIN = 1.2;
    private static final double RATE_LEARNING = 0.15;
    private static final double SMOOTHING_FAST = 1.0;
    private static final double SMOOTHING_SLOW = 0.35;
    private static final double ANCHOR_RESET_DISTANCE = 0.7;

    private final BooleanValue followServerMotion = new BooleanValue("Follow Server Motion", this, false);
    private final NumberValue speed = new NumberValue("Speed", this, 1.2, 0.8, 2, 0.05);
    private final NumberValue liftOff = new NumberValue("Lift-off", this, 2.14, 1, 3, 0.01);
    private final NumberValue friction = new NumberValue("Friction", this, 159.9, 20, 400, 0.1);
    private final NumberValue dropSpeed = new NumberValue("Drop Speed", this, 4, 0.5, 8, 0.1);
    private final NumberValue damageTimer = new NumberValue("Damage Timer", this, 1.0, 0.1, 3, 0.05);
    private final NumberValue boostTimer = new NumberValue("Boost Timer", this, 1.0, 0.1, 3, 0.05);
    private final NumberValue boostTimerDuration = new NumberValue("Boost Timer Duration (ms)", this, 1250, 50, 5000, 50);
    private final NumberValue glideTimer = new NumberValue("Glide Timer", this, 1.0, 0.1, 3, 0.05);
    private final NumberValue disablerSpeed = new NumberValue("Disabler Speed", this, 1.2, 0.2, 5, 0.05);
    private final BooleanValue vanillaKickBypass = new BooleanValue("Vanilla Kick Bypass", this, false);
    private final BooleanValue alwaysBoost = new BooleanValue("Always Boost (Test)", this, true);
    private final BooleanValue hideFlight = new BooleanValue("Hide Flight", this, false);
    private final NumberValue cameraSmoothing = new NumberValue("Camera Smoothing", this, 0, 0, 20, 0.5);
    private final BooleanValue predictTeleports = new BooleanValue("Predict Teleports", this, true, () -> !this.hideFlight.wo());
    private final BooleanValue earlyConfirm = new BooleanValue("Early Confirm (Test)", this, true);
    private final NumberValue earlyAcceptDelay = new NumberValue("Early Accept Delay (ticks)", this, 1, 0, 10, 1, () -> !this.earlyConfirm.wo());
    private final BooleanValue debugLog = new BooleanValue("Debug Log", this, true);
    private final NumberValue extraLead = new NumberValue("Extra Lead (ms)", this, 0, -200, 400, 10, () -> !this.hideFlight.wo() || !this.predictTeleports.wo());

    private State state = State.FLY;
    private double moveSpeed;
    private int flyTicks;
    private int moveTicks;
    private int stateTicks;
    private boolean lifted;
    private int boostTick;
    private Speed cachedSpeed;

    private double rate = 0.17153846153846153;
    private double interval = DEFAULT_INTERVAL;
    private boolean hadTeleport;
    private double anchorX;
    private double anchorZ;
    private int anchorTick;
    private final TeleportTracker tracker = new TeleportTracker();
    private boolean earlyConfirmStopped;
    private String waiting;
    private PacketSendEvent outgoingEvent;
    private int outgoingTick = -1;
    private boolean rotationLocked;
    private float lockedYaw;
    private float lockedPitch;
    private double direction;
    private int leadTicks;
    private double startX;
    private double startY;
    private double startZ;
    private double flightOriginX;
    private double flightOriginZ;
    private double lastTeleportX;
    private double lastTeleportY;
    private double lastTeleportZ;
    private int lastTeleportTick;
    private double anchorViewX;
    private double anchorViewY;
    private double anchorViewZ;
    private double viewX;
    private double viewY;
    private double viewZ;
    private Set<EnumFlags> pendingTeleportFlags = Collections.emptySet();

    @EventLink(value = -1)
    public final Listener<PreUpdateEvent> onPreUpdate = event -> {
        this.moveTicks++;
        this.stateTicks++;
        this.applyRotationLock();
    };

    @EventLink(value = -1)
    public final Listener<MouseLookEvent> onMouseLook = event -> {
        if (!this.rotationLocked || this.state != State.FLY) {
            return;
        }

        FreeLook freeLook = this.e(FreeLook.class);
        if (freeLook == null || freeLook.isEnabled()) {
            return;
        }

        this.applyRotationLock();
        event.setCancelled(true);
    };

    @EventLink(value = -1)
    public final Listener<PreMotionEvent> onPreMotion = event -> {
        aEg.timer.dzD = switch (this.state) {
            case FLY -> this.getTimerSpeed();
            case DROP -> this.glideTimer.wo().floatValue();
            default -> 1.0F;
        };

        if (this.state == State.FLY) {
            if (this.rotationLocked) {
                this.applyRotationLock();
                event.setYaw(this.lockedYaw);
                event.setPitch(this.lockedPitch);
            }

            event.setOnGround(true);
        }
    };

    @EventLink
    public final Listener<PostMotionEvent> onPostMotion = event -> {
        if (this.state == State.SERVER_MOTION) {
            this.debug(
                "SERVER_MOTION pos=(%a,%a,%a) motion=(%a,%a,%a) onGround=%s",
                aEg.thePlayer.posX,
                aEg.thePlayer.posY,
                aEg.thePlayer.posZ,
                aEg.thePlayer.motionX,
                aEg.thePlayer.motionY,
                aEg.thePlayer.motionZ,
                aEg.thePlayer.onGround
            );
        } else {
            this.tryEarlyConfirm();
            if (this.predictTeleports.wo() && FrozenCamera.isFrozen()) {
                this.updateFrozenView();
            } else {
                this.debug(
                    "TICK no prediction: predict=%s frozen=%s hideFlight=%s player=%s frames=%d %s",
                    this.predictTeleports.wo(),
                    FrozenCamera.isFrozen(),
                    this.hideFlight.wo(),
                    this.playerPosition(),
                    FrozenCamera.takeRenderFrameCount(),
                    FrozenCamera.status()
                );
                FrozenCamera.tick();
                FrozenCamera.setSmoothing(this.cameraSmoothing.wo().doubleValue());
            }
        }
    };

    @EventLink(value = -1)
    public final Listener<PacketSendEvent> onPacketSend = event -> {
        if (this.state == State.FLY && event.dq() instanceof C03PacketPlayer) {
            this.outgoingEvent = event;
            this.outgoingTick = this.moveTicks;
        }
    };

    @EventLink(value = -101)
    public final Listener<PacketReceiveEvent> onPacketReceive = event -> {
        if (event.isCancelled()) {
            return;
        }

        if (event.getPacket() instanceof S08PacketPlayerPosLook packet) {
            Set<EnumFlags> flags = packet.func_179834_f();
            this.pendingTeleportFlags = flags == null ? Collections.emptySet() : new HashSet<>(flags);
        }
    };

    @EventLink
    public final Listener<WorldChangeEvent> onWorldChange = event -> {
        this.rotationLocked = false;
        this.tracker.reset();
        this.earlyConfirmStopped = false;
        this.waiting = null;
        this.hadTeleport = false;
        this.outgoingEvent = null;
        this.outgoingTick = -1;
    };

    @EventLink
    public final Listener<TeleportEvent> onTeleport = event -> {
        if (event.isCancelled()) {
            return;
        }

        this.applyRotationLock();

        Set<EnumFlags> flags = this.pendingTeleportFlags;
        this.pendingTeleportFlags = Collections.emptySet();
        double targetX = flags.contains(EnumFlags.X) ? aEg.thePlayer.posX + event.getPosX() : event.getPosX();
        double targetY = flags.contains(EnumFlags.Y) ? aEg.thePlayer.posY + event.getPosY() : event.getPosY();
        double targetZ = flags.contains(EnumFlags.Z) ? aEg.thePlayer.posZ + event.getPosZ() : event.getPosZ();
        float targetYaw = flags.contains(EnumFlags.Y_ROT) ? aEg.thePlayer.pl + event.getYaw() : event.getYaw();
        float targetPitch = flags.contains(EnumFlags.X_ROT) ? aEg.thePlayer.rotationPitch + event.getPitch() : event.getPitch();

        if (this.state == State.SERVER_MOTION) {
            this.debug(
                "SERVER_MOTION received teleport xyz=(%a,%a,%a) yaw=%a pitch=%a flags=%s; native handler applies and replies",
                targetX,
                targetY,
                targetZ,
                targetYaw,
                targetPitch,
                flags
            );
        } else {
            if (this.earlyConfirm.wo() && this.state == State.FLY) {
                if (flags.contains(EnumFlags.X) || flags.contains(EnumFlags.Y) || flags.contains(EnumFlags.Z)) {
                    this.tracker.fail("relative position correction requires native handling");
                }

                TeleportTarget target = new TeleportTarget(targetX, targetY, targetZ, targetYaw, targetPitch);
                int previousPending = this.tracker.pendingCount();
                TeleportMatch match = this.tracker.observe(target);
                int replyAge = this.tracker.matchedDispatchTick() < 0
                    ? -1
                    : this.moveTicks - this.tracker.matchedDispatchTick();
                this.debug(
                    "EARLY_CONFIRM observed=%s %s flags=%s rawYaw=%a rawPitch=%a replyAge=%d pending=%d->%d",
                    match,
                    target,
                    flags,
                    event.getYaw(),
                    event.getPitch(),
                    replyAge,
                    previousPending,
                    this.tracker.pendingCount()
                );
                if (match == TeleportMatch.MATCH) {
                    this.leadTicks = Math.max(this.leadTicks, replyAge);
                    event.setCancelled(true);
                    this.debug("EARLY_CONFIRM silent match: skipped player rewind and duplicate reply");
                }

                this.reportEarlyConfirmState();
            } else if (this.state == State.FLY) {
                this.debug(
                    "NORMAL_CONFIRM target=%s flags=%s; native correction/reply before next normal movement",
                    new TeleportTarget(targetX, targetY, targetZ, targetYaw, targetPitch),
                    flags
                );
            }

            if (this.rotationLocked && !event.isCancelled()) {
                this.direction += Math.toRadians(targetYaw % 360.0F - this.lockedYaw);
                this.lockedYaw = targetYaw % 360.0F;
                this.lockedPitch = targetPitch;
            }

            if (FrozenCamera.isFrozen()) {
                if (this.predictTeleports.wo()) {
                    this.updatePredictorFromTeleport(targetX, targetY, targetZ);
                } else {
                    this.debug(
                        "TELEPORT (prediction off, view follows it) tp=(%.3f, %.3f, %.3f) player=%s",
                        targetX,
                        targetY,
                        targetZ,
                        this.playerPosition()
                    );
                    FrozenCamera.setTarget(targetX, targetY, targetZ);
                }
            } else if (this.earlyConfirm.wo() && this.state == State.FLY) {
                this.updatePredictorFromTeleport(targetX, targetY, targetZ);
            } else {
                this.debug(
                    "TELEPORT ignored by view: camera not frozen (hideFlight=%s) raw=(%.3f, %.3f, %.3f) flags=%s player=%s",
                    this.hideFlight.wo(),
                    event.getPosX(),
                    event.getPosY(),
                    event.getPosZ(),
                    flags,
                    this.playerPosition()
                );
            }

            if (this.state == State.HOVER || this.state == State.HOVER_RISE) {
                this.state = State.FREE;
                this.stateTicks = 0;
                NotificationComponent.a("Rewound Fly", "Hover disabler active for 4.5 seconds", 3000);
            }
        }
    };

    @EventLink(value = 4)
    public final Listener<MoveEvent> onMove = event -> {
        this.applyRotationLock();
        this.startX = aEg.thePlayer.posX;
        this.startY = aEg.thePlayer.posY;
        this.startZ = aEg.thePlayer.posZ;

        switch (this.state) {
            case SERVER_MOTION:
                break;
            case FLY:
                this.fly(event);
                break;
            case WAIT_LAND:
                if (aEg.thePlayer.onGround) {
                    this.startFly();
                    this.fly(event);
                } else if (aEg.thePlayer.posY < aEg.thePlayer.aI - DROP_DISTANCE) {
                    this.state = State.DROP;
                    NotificationComponent.a("Rewound Fly", "Drop Fly is activated", 3000);
                }
                break;
            case DROP:
                aEg.thePlayer.motionY = 0.0;
                event.setPosY(0.0);
                this.setMovement(event, MoveUtil.isMoving() ? this.dropSpeed.wo().doubleValue() : 0.0);
                break;
            case HOVER_RISE:
                if (aEg.thePlayer.motionY <= 0.0) {
                    this.state = State.HOVER;
                    this.hover(event);
                }
                break;
            case HOVER:
                this.hover(event);
                if (this.stateTicks > HOVER_FAIL_TICKS) {
                    NotificationComponent.a("Rewound Fly", "Hover disabler failed: no set-back", 3000);
                    this.getParent().toggle();
                }
                break;
            case FREE:
                double disabler = this.disablerSpeed.wo().doubleValue();
                boolean jump = Keyboard.isKeyDown(aEg.gameSettings.keyBindJump.getKeyCode());
                boolean sneak = Keyboard.isKeyDown(aEg.gameSettings.keyBindSneak.getKeyCode());
                double vertical = jump ? disabler / 2.0 : sneak ? -disabler / 2.0 : 0.0;
                aEg.thePlayer.motionY = vertical;
                event.setPosY(vertical);
                this.setMovement(event, MoveUtil.isMoving() ? disabler : 0.0);
                if (this.stateTicks >= FREE_END_TICKS) {
                    NotificationComponent.a("Rewound Fly", "Hover disabler ended", 2000);
                    this.getParent().toggle();
                }
                break;
            default:
                break;
        }
    };

    public PredictionTestFlight(String name, Flight parent) {
        super(name, parent);
    }

    @Override
    public void onEnable() {
        this.moveSpeed = 0.0;
        this.flyTicks = 0;
        this.moveTicks = 0;
        this.stateTicks = 0;
        this.lifted = false;
        this.hadTeleport = false;
        this.tracker.reset();
        this.earlyConfirmStopped = false;
        this.waiting = null;
        this.outgoingEvent = null;
        this.outgoingTick = -1;
        this.rotationLocked = false;
        this.leadTicks = 0;
        this.debug(
            "ENABLE build=%s player=%s onGround=%s moving=%s | serverMotion=%s hideFlight=%s predict=%s earlyConfirm=%s delayTicks=%d ahead=%.0fms smoothing=%.1f speed=%.2f | carried rate=%.4f b/tick interval=%.2f ticks",
            "predict-v23-delayed-accept",
            this.playerPosition(),
            aEg.thePlayer.onGround,
            MoveUtil.isMoving(),
            this.followServerMotion.wo(),
            this.hideFlight.wo(),
            this.predictTeleports.wo(),
            this.earlyConfirm.wo(),
            this.earlyAcceptDelay.wo().intValue(),
            this.extraLead.wo().doubleValue(),
            this.cameraSmoothing.wo().doubleValue(),
            this.speed.wo().doubleValue(),
            this.rate,
            this.interval
        );

        if (this.followServerMotion.wo()) {
            this.state = State.SERVER_MOTION;
            FrozenCamera.release();
            aEg.timer.dzD = 1.0F;
            this.disableSpeed();
            this.debug("SERVER_MOTION active: native XYZ position, velocity, friction and gravity; no damage sequence or speculative replies");
        } else if (!MoveUtil.isMoving()) {
            this.state = aEg.thePlayer.onGround ? State.HOVER_RISE : State.HOVER;
            if (this.state == State.HOVER_RISE) {
                aEg.thePlayer.jump();
            }

            NotificationComponent.a("Rewound Fly", "Hover disabler: stay still until you are set back", 3000);
        } else if (!aEg.thePlayer.onGround) {
            this.state = State.WAIT_LAND;
            this.disableSpeed();
        } else {
            this.startFly();
        }

    }

    @Override
    public void onDisable() {
        this.debug(
            "DISABLE player=%s view=(%.3f, %.3f, %.3f) anchor=(%.3f, %.3f, %.3f) hadTeleport=%s rate=%.4f interval=%.2f frozen=%s",
            this.playerPosition(),
            this.viewX,
            this.viewY,
            this.viewZ,
            this.anchorX,
            this.anchorViewY,
            this.anchorZ,
            this.hadTeleport,
            this.rate,
            this.interval,
            FrozenCamera.isFrozen()
        );
        FrozenCamera.release();
        this.rotationLocked = false;
        this.tracker.reset();
        this.outgoingEvent = null;
        if (this.state != State.SERVER_MOTION) {
            MoveUtil.stop();
        }

        aEg.timer.dzD = 1.0F;
        if (this.cachedSpeed != null) {
            this.cachedSpeed.setEnabled(true);
            this.cachedSpeed = null;
        }
    }

    private void startFly() {
        this.state = State.FLY;
        this.flyTicks = 0;
        this.disableSpeed();
        this.lockedYaw = aEg.thePlayer.pl % 360.0F;
        this.lockedPitch = aEg.thePlayer.rotationPitch;
        this.direction = MoveUtil.direction(this.lockedYaw, aEg.thePlayer.moveForward, aEg.thePlayer.moveStrafing);
        this.rotationLocked = true;
        this.applyRotationLock();
        this.leadTicks = Math.max(1, (int) Math.ceil(this.interval));
        this.rate = TELEPORT_DISTANCE / this.interval;
        this.anchorTick = this.moveTicks;
        this.startX = aEg.thePlayer.posX;
        this.flightOriginX = aEg.thePlayer.posX;
        this.startZ = aEg.thePlayer.posZ;
        this.flightOriginZ = aEg.thePlayer.posZ;
        this.lastTeleportTick = this.moveTicks;
        this.tracker.reset();
        this.earlyConfirmStopped = false;
        this.waiting = null;
        this.anchorX = this.viewX = this.anchorViewX = aEg.thePlayer.posX;
        this.anchorViewY = this.viewY = aEg.thePlayer.posY;
        this.anchorZ = this.viewZ = this.anchorViewZ = aEg.thePlayer.posZ;
        if (this.hideFlight.wo()) {
            FrozenCamera.setSmoothing(this.cameraSmoothing.wo().doubleValue());
            FrozenCamera.freeze(aEg.thePlayer);
        }

        this.debug("START_FLY player=%s frozen=%s (hideFlight=%s)", this.playerPosition(), FrozenCamera.isFrozen(), this.hideFlight.wo());
        this.debug(
            "ROTATION_LOCK yaw=%a pitch=%a direction=%a; mouse rotation disabled until flight ends",
            this.lockedYaw,
            this.lockedPitch,
            this.direction
        );
        float step = 0.42F;
        int count = (int) Math.ceil(MoveUtil.fallDistanceForDamage() / step);
        this.sendPositionSequence(count);
    }

    private void applyRotationLock() {
        if (!this.rotationLocked || this.state != State.FLY) {
            return;
        }

        aEg.thePlayer.pl = aEg.thePlayer.prevRotationYaw = this.lockedYaw;
        aEg.thePlayer.rotationPitch = aEg.thePlayer.prevRotationPitch = this.lockedPitch;
        aEg.thePlayer.pp = aEg.thePlayer.pq = this.lockedYaw;
        aEg.thePlayer.rotationYawHead = aEg.thePlayer.prevRotationYawHead = this.lockedYaw;
        aEg.thePlayer.renderYawOffset = aEg.thePlayer.prevRenderYawOffset = this.lockedYaw;
        aEg.thePlayer.po = this.lockedPitch;
    }

    private double lockedDirection() {
        return this.rotationLocked && this.state == State.FLY ? this.direction : MoveUtil.direction();
    }

    private void updateFrozenView() {
        boolean moving = MoveUtil.isMoving();
        boolean overdue = this.moveTicks - this.lastTeleportTick > this.interval * OVERDUE_FACTOR;
        boolean advancing = this.state == State.FLY && moving && !overdue;
        double previousViewX = this.viewX;
        double previousViewZ = this.viewZ;
        if (advancing
            && !this.hadTeleport
            && Math.hypot(this.anchorX - this.flightOriginX, this.anchorZ - this.flightOriginZ) >= ANCHOR_JUMP) {
            advancing = false;
        }

        if (advancing) {
            double direction = this.lockedDirection();
            double offsetX = -Math.sin(direction) * this.rate;
            double offsetZ = Math.cos(direction) * this.rate;
            this.anchorX += offsetX;
            this.anchorZ += offsetZ;
            this.viewX += offsetX;
            this.viewZ += offsetZ;
        }

        double smoothing = this.cameraSmoothing.wo().doubleValue();
        double factor = smoothing <= 0.0 ? 1.0 : 1.0 - Math.exp(-smoothing / 20.0);
        this.viewX += (this.anchorX - this.viewX) * factor;
        this.viewY += (this.anchorViewY - this.viewY) * factor;
        this.viewZ += (this.anchorZ - this.viewZ) * factor;
        FrozenCamera.setSmoothing(0.0);
        FrozenCamera.tick();
        FrozenCamera.setTarget(this.viewX, this.viewY, this.viewZ);
        this.debug(
            "TICK advancing=%s (moving=%s overdue=%s sinceTp=%d) dir=%.1f rate=%.4f | view=(%.3f, %.3f, %.3f) moved=%.4f | anchor=(%.3f, %.3f, %.3f) viewBehindAnchor=%.4f | player=%s | hasTp=%s frames=%d %s",
            advancing,
            moving,
            overdue,
            this.moveTicks - this.lastTeleportTick,
            Math.toDegrees(this.lockedDirection()),
            this.rate,
            this.viewX,
            this.viewY,
            this.viewZ,
            Math.hypot(this.viewX - previousViewX, this.viewZ - previousViewZ),
            this.anchorX,
            this.anchorViewY,
            this.anchorZ,
            Math.hypot(this.anchorX - this.viewX, this.anchorZ - this.viewZ),
            this.playerPosition(),
            this.hadTeleport,
            FrozenCamera.takeRenderFrameCount(),
            FrozenCamera.status()
        );
    }

    private boolean canEarlyConfirm() {
        if (!this.earlyConfirm.wo()) {
            this.tracker.reset();
            this.earlyConfirmStopped = false;
            this.waiting = null;
            return false;
        }

        if (this.state != State.FLY) {
            return false;
        }

        if (ViaLoadingBase.getInstance().getTargetVersion().newerThan(ProtocolVersion.v1_8)) {
            this.tracker.fail("early replies require the 1.8 acknowledgement path");
        } else if (PacketQueueComponent.cR
            || !PacketQueueComponent.cQ.isEmpty()
            || BlinkComponent.enabled) {
            this.tracker.fail(
                "packet delay component active: blink="
                    + PacketQueueComponent.cR
                    + " queued="
                    + PacketQueueComponent.cQ.size()
                    + " pingSpoof="
                    + BlinkComponent.enabled
            );
        } else if (!MoveUtil.isMoving() || aEg.thePlayer.isCollidedHorizontally) {
            this.tracker.fail("movement stopped or collided");
        }

        this.reportEarlyConfirmState();
        return this.tracker.error() == null;
    }

    private int earlyTimeout() {
        this.leadTicks = Math.max(this.leadTicks, (int) Math.ceil(this.interval));
        return Math.max(1, (int) Math.ceil(this.leadTicks * OVERDUE_FACTOR));
    }

    private void tryEarlyConfirm() {
        if (!this.canEarlyConfirm()) {
            return;
        }

        int timeout = this.earlyTimeout();
        if (this.outgoingEvent != null
            && this.outgoingTick == this.moveTicks
            && !this.outgoingEvent.isCancelled()
            && this.outgoingEvent.dq() instanceof C03PacketPlayer packet
            && packet.isMoving()) {
            TeleportTarget start = new TeleportTarget(
                this.startX,
                this.startY,
                this.startZ,
                aEg.thePlayer.pl,
                aEg.thePlayer.rotationPitch
            );
            TeleportTarget move = new TeleportTarget(
                packet.x,
                packet.y,
                packet.z,
                aEg.thePlayer.pl,
                aEg.thePlayer.rotationPitch
            );
            TeleportTarget current = new TeleportTarget(
                aEg.thePlayer.posX,
                aEg.thePlayer.posY,
                aEg.thePlayer.posZ,
                aEg.thePlayer.pl,
                aEg.thePlayer.rotationPitch
            );
            if (!move.samePosition(current)) {
                this.tracker.fail("another module changed outgoing movement coordinates");
            }

            if (packet.isRotating()
                && (TeleportTarget.sameFloat(packet.yaw, this.lockedYaw) == false
                    || TeleportTarget.sameFloat(packet.pitch, this.lockedPitch) == false)) {
                this.tracker.fail("another module changed outgoing locked rotation");
            }

            int window = Math.max(3, this.leadTicks + 2);
            if (!this.tracker.hasPlan()) {
                TeleportTarget planned = this.tracker.plan(
                    this.moveTicks,
                    timeout,
                    window,
                    this.earlyAcceptDelay.wo().intValue(),
                    start,
                    move
                );
                if (planned != null) {
                    this.debug(
                        "EARLY_CONFIRM PLAN start=%s move=%s ground=%s target=%s moveTick=%d acceptTick=%d; normal fly continues while waiting",
                        start,
                        move,
                        packet.isOnGround(),
                        planned,
                        this.moveTicks,
                        this.tracker.acceptTick()
                    );
                }
            }

            int plannedTick = this.tracker.plannedTick();
            int acceptTick = this.tracker.acceptTick();
            TeleportTarget accepted = this.tracker.accept(this.moveTicks, timeout);
            if (accepted != null) {
                aEg.thePlayer.motionX = 0.0;
                aEg.thePlayer.motionY = 0.0;
                aEg.thePlayer.motionZ = 0.0;
                aEg.thePlayer.setPositionAndRotation(
                    accepted.x,
                    accepted.y,
                    accepted.z,
                    accepted.yaw,
                    accepted.pitch
                );
                PacketUtil.sendNoEvent(accepted.toPacket());
                this.debug(
                    "EARLY_CONFIRM ACCEPT moveTick=%d acceptTick=%d reply=%s replyGround=false pending=%d; tick ends at target",
                    plannedTick,
                    this.moveTicks,
                    accepted,
                    this.tracker.pendingCount()
                );
            } else if (this.tracker.hasPlan()) {
                this.debug(
                    "EARLY_CONFIRM WAIT moveTick=%d acceptTick=%d normalMove=%s ground=%s; normal movement dispatched, no rebase",
                    plannedTick,
                    acceptTick,
                    move,
                    packet.isOnGround()
                );
            }

            this.reportEarlyConfirmState();
        } else {
            this.tracker.fail("normal movement was not dispatched this tick");
            this.reportEarlyConfirmState();
        }
    }

    private void reportEarlyConfirmState() {
        if (!this.earlyConfirmStopped && this.tracker.error() != null) {
            this.debug(
                "EARLY_CONFIRM stopped for this flight: %s; normal teleports/replies resume",
                this.tracker.error()
            );
            this.earlyConfirmStopped = true;
        }

        String currentWaiting = this.tracker.waitingReason();
        if (this.tracker.error() == null && currentWaiting != null && !currentWaiting.equals(this.waiting)) {
            this.debug(
                "EARLY_CONFIRM waiting: %s; pending=%d; normal movement continues, no new speculative replies",
                currentWaiting,
                this.tracker.pendingCount()
            );
        } else if (currentWaiting == null && this.waiting != null && this.tracker.error() == null) {
            this.debug("EARLY_CONFIRM resynced from real correction; learning a fresh vector");
        }

        this.waiting = currentWaiting;
    }

    private void updatePredictorFromTeleport(double x, double y, double z) {
        double previousAnchorX = this.anchorX;
        double previousAnchorY = this.anchorViewY;
        double previousAnchorZ = this.anchorZ;
        double previousRate = this.rate;
        int ticksSinceTeleport = this.moveTicks - this.lastTeleportTick;
        double distance = this.hadTeleport
            ? Math.hypot(x - this.lastTeleportX, z - this.lastTeleportZ)
            : -1.0;
        boolean firstTeleport = !this.hadTeleport;
        if (firstTeleport) {
            this.interval = Math.max(1.5, this.moveTicks - this.anchorTick + INTERVAL_MARGIN);
            this.rate = TELEPORT_DISTANCE / this.interval;
        } else {
            int since = this.moveTicks - this.lastTeleportTick;
            if (since > 0 && since <= 40) {
                double measuredRate = Math.hypot(x - this.lastTeleportX, z - this.lastTeleportZ) / since;
                this.rate += (measuredRate - this.rate) * RATE_LEARNING;
                this.interval += (since - this.interval) * RATE_LEARNING;
            }
        }

        this.hadTeleport = true;
        this.lastTeleportX = x;
        this.lastTeleportY = y;
        this.lastTeleportZ = z;
        this.lastTeleportTick = this.moveTicks;
        double leadDistance = this.state == State.FLY && MoveUtil.isMoving()
            ? this.rate * Math.max(0.0, this.hs() / 2.0 + this.extraLead.wo().doubleValue() / 50.0)
            : 0.0;
        double currentDirection = this.lockedDirection();
        double targetAnchorX = x - Math.sin(currentDirection) * leadDistance;
        double targetAnchorZ = z + Math.cos(currentDirection) * leadDistance;
        boolean snap = firstTeleport || Math.hypot(targetAnchorX - this.anchorX, targetAnchorZ - this.anchorZ) > ANCHOR_RESET_DISTANCE;
        double weight = snap ? SMOOTHING_FAST : SMOOTHING_SLOW;
        this.anchorX += (targetAnchorX - this.anchorX) * weight;
        this.anchorZ += (targetAnchorZ - this.anchorZ) * weight;
        this.anchorViewY = y;
        double dirX = -Math.sin(currentDirection);
        double dirZ = Math.cos(currentDirection);
        this.debug(
            "TELEPORT%s tp=(%.3f, %.3f, %.3f) sinceLast=%d ticks step=%.3f | viewAhead=%.3f anchorAhead=%.3f viewY-tpY=%.3f | lead=%.3f correction=%.3f | rate %.4f -> %.4f interval=%.2f | player=%s",
            firstTeleport ? " (first)" : "",
            x,
            y,
            z,
            ticksSinceTeleport,
            distance,
            (this.viewX - x) * dirX + (this.viewZ - z) * dirZ,
            (previousAnchorX - x) * dirX + (previousAnchorZ - z) * dirZ,
            this.viewY - y,
            leadDistance,
            Math.sqrt(
                Math.pow(this.anchorX - previousAnchorX, 2.0)
                    + Math.pow(this.anchorViewY - previousAnchorY, 2.0)
                    + Math.pow(this.anchorZ - previousAnchorZ, 2.0)
            ),
            previousRate,
            this.rate,
            this.interval,
            this.playerPosition()
        );
    }

    private void fly(MoveEvent event) {
        double allowed = MoveUtil.getAllowedHorizontalDistance();
        switch (this.flyTicks) {
            case 0:
                this.moveSpeed = allowed;
                if (aEg.thePlayer.onGround && aEg.thePlayer.motionY > 0.0) {
                    double motion = MoveUtil.predictedMotion(0.0);
                    aEg.thePlayer.motionY = motion;
                    event.setPosY(motion);
                }
                break;
            case 1:
                if (aEg.thePlayer.onGround) {
                    aEg.thePlayer.motionY = 0.3999;
                    event.setPosY(0.3999);
                    this.moveSpeed = allowed * this.liftOff.wo().doubleValue();
                    this.lifted = true;
                    this.boostTick = this.moveTicks;
                } else {
                    this.applyBoost(event);
                }
                break;
            case 2:
                if (this.lifted || this.alwaysBoost.wo()) {
                    this.moveSpeed = this.speed.wo().doubleValue();
                }

                this.applyBoost(event);
                break;
            default:
                this.applyBoost(event);
        }

        this.flyTicks++;
        if (!this.alwaysBoost.wo() && (!MoveUtil.isMoving() || aEg.thePlayer.isCollidedHorizontally)) {
            this.moveSpeed = Math.min(this.moveSpeed, allowed);
        }

        if (this.vanillaKickBypass.wo() && this.flyTicks > 2 && this.moveTicks % VANILLA_KICK_INTERVAL == 0) {
            aEg.thePlayer.motionY = 0.0;
            event.setPosY(VANILLA_KICK_OFFSET);
        }

        this.setMovement(event, MoveUtil.isMoving() ? Math.max(this.moveSpeed, allowed) : 0.0);
    }

    private void applyBoost(MoveEvent event) {
        if (this.alwaysBoost.wo()) {
            if (this.flyTicks >= 2) {
                this.moveSpeed = this.speed.wo().doubleValue();
            }
        } else {
            this.moveSpeed -= this.moveSpeed / this.friction.wo().doubleValue();
        }

        aEg.thePlayer.motionY = 0.0;
        event.setPosY(-1.0E-6);
    }

    private void hover(MoveEvent event) {
        aEg.thePlayer.motionX = 0.0;
        aEg.thePlayer.motionY = 0.0;
        aEg.thePlayer.motionZ = 0.0;
        event.setPosX(0.0);
        event.setPosY(0.0);
        event.setPosZ(0.0);
    }

    private void setMovement(MoveEvent event, double horizontal) {
        double yaw = this.lockedDirection();
        event.setPosX(-Math.sin(yaw) * horizontal);
        event.setPosZ(Math.cos(yaw) * horizontal);
    }

    private float getTimerSpeed() {
        if (!this.lifted) {
            return this.flyTicks < 2 ? this.damageTimer.wo().floatValue() : this.glideTimer.wo().floatValue();
        }

        return (this.moveTicks - this.boostTick) * 50L < this.boostTimerDuration.wo().intValue()
            ? this.boostTimer.wo().floatValue()
            : this.glideTimer.wo().floatValue();
    }

    private void disableSpeed() {
        Speed speedModule = this.e(Speed.class);
        if (this.cachedSpeed == null && speedModule != null && speedModule.isEnabled()) {
            speedModule.setEnabled(false);
            this.cachedSpeed = speedModule;
        }
    }

    private double hs() {
        return Math.max(0.0, this.interval - INTERVAL_MARGIN);
    }

    private String playerPosition() {
        return String.format("(%.3f, %.3f, %.3f)", aEg.thePlayer.posX, aEg.thePlayer.posY, aEg.thePlayer.posZ);
    }

    private void debug(String format, Object... args) {
        if (this.debugLog.wo()) {
            System.out.println(
                "[PTF] " + System.currentTimeMillis() + " t=" + this.moveTicks + " " + this.state + " " + String.format(format, args)
            );
        }
    }

    private void sendPositionSequence(int count) {
        if (!aEg.thePlayer.onGround) {
            return;
        }

        double x = aEg.thePlayer.posX;
        double y = aEg.thePlayer.posY;
        double z = aEg.thePlayer.posZ;
        for (int i = 0; i < count; i++) {
            PacketUtil.send(new C04PacketPlayerPosition(x, y + 0.42, z, false));
            PacketUtil.send(new C04PacketPlayerPosition(x, y, z, false));
        }

        PacketUtil.send(new C03PacketPlayer(true));
    }

    private enum State {
        SERVER_MOTION,
        FLY,
        WAIT_LAND,
        DROP,
        HOVER_RISE,
        HOVER,
        FREE
    }
}
