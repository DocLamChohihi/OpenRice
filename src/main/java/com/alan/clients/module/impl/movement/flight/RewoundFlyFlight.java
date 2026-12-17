package com.alan.clients.module.impl.movement.flight;

import com.alan.clients.component.impl.render.NotificationComponent;
import com.alan.clients.module.impl.movement.Flight;
import com.alan.clients.module.impl.movement.Speed;
import com.alan.clients.newevent.Listener;
import com.alan.clients.newevent.annotations.EventLink;
import com.alan.clients.newevent.impl.motion.PreMotionEvent;
import com.alan.clients.newevent.impl.other.MoveEvent;
import com.alan.clients.newevent.impl.other.TeleportEvent;
import com.alan.clients.util.packet.PacketUtil;
import com.alan.clients.util.player.MoveUtil;
import com.alan.clients.value.Mode;
import com.alan.clients.value.impl.BooleanValue;
import com.alan.clients.value.impl.NumberValue;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C03PacketPlayer.C04PacketPlayerPosition;
import org.lwjgl.input.Keyboard;

public final class RewoundFlyFlight extends Mode<Flight> {
    private static final double VANILLA_KICK_OFFSET = -0.04;
    private static final int VANILLA_KICK_INTERVAL = 40;
    private static final double DROP_DISTANCE = 3.0;
    private static final int HOVER_FAIL_TICKS = 200;
    private static final int FREE_END_TICKS = 90;

    private final NumberValue speed = new NumberValue("Speed", this, 1.2, 0.8, 2, 0.05);
    private final NumberValue liftOff = new NumberValue("Lift-off", this, 2.14, 1, 3, 0.01);
    private final NumberValue friction = new NumberValue("Friction", this, 159.9, 20, 400, 0.1);
    private final NumberValue dropSpeed = new NumberValue("Drop Speed", this, 4, 0.5, 8, 0.1);
    private final NumberValue damageTimer = new NumberValue("Damage Timer", this, 1.0, 0.1, 3, 0.05);
    private final NumberValue boostTimer = new NumberValue("Boost Timer", this, 1.2, 0.1, 3, 0.05);
    private final NumberValue boostTimerDuration = new NumberValue("Boost Timer Duration (ms)", this, 1250, 50, 5000, 50);
    private final NumberValue glideTimer = new NumberValue("Glide Timer", this, 1.0, 0.1, 3, 0.05);
    private final NumberValue disablerSpeed = new NumberValue("Disabler Speed", this, 1.2, 0.2, 5, 0.05);
    private final BooleanValue vanillaKickBypass = new BooleanValue("Vanilla Kick Bypass", this, true);
    private final BooleanValue alwaysBoost = new BooleanValue("Always Boost (Test)", this, true);

    private State state = State.FLY;
    private double moveSpeed;
    private int flyTicks;
    private int moveTicks;
    private int stateTicks;
    private boolean lifted;
    private int boostTick;
    private Speed cachedSpeed;

    @EventLink
    public final Listener<PreMotionEvent> onPreMotion = event -> {
        aEg.timer.dzD = switch (this.state) {
            case FLY -> this.getTimerSpeed();
            case DROP -> this.glideTimer.wo().floatValue();
            default -> 1.0F;
        };

        if (this.state == State.FLY) {
            event.setOnGround(true);
        }
    };

    @EventLink
    public final Listener<TeleportEvent> onTeleport = event -> {
        if (this.state == State.HOVER || this.state == State.HOVER_RISE) {
            this.state = State.FREE;
            this.stateTicks = 0;
            NotificationComponent.a("Rewound Fly", "Hover disabler active for 4.5 seconds", 3000);
        }
    };

    @EventLink(value = 4)
    public final Listener<MoveEvent> onMove = event -> {
        this.moveTicks++;
        this.stateTicks++;

        switch (this.state) {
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
        }
    };

    public RewoundFlyFlight(String name, Flight parent) {
        super(name, parent);
    }

    @Override
    public void onEnable() {
        this.moveSpeed = 0.0;
        this.flyTicks = 0;
        this.moveTicks = 0;
        this.stateTicks = 0;
        this.lifted = false;

        if (!MoveUtil.isMoving()) {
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
        MoveUtil.stop();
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

        float step = 0.42F;
        int count = (int) Math.ceil(MoveUtil.fallDistanceForDamage() / step);
        this.sendPositionSequence(count);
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

    private void disableSpeed() {
        Speed speedModule = this.e(Speed.class);
        if (this.cachedSpeed == null && speedModule != null && speedModule.isEnabled()) {
            speedModule.setEnabled(false);
            this.cachedSpeed = speedModule;
        }
    }

    private float getTimerSpeed() {
        if (!this.lifted) {
            return this.flyTicks < 2 ? this.damageTimer.wo().floatValue() : this.glideTimer.wo().floatValue();
        }

        return (this.moveTicks - this.boostTick) * 50L < this.boostTimerDuration.wo().intValue()
            ? this.boostTimer.wo().floatValue()
            : this.glideTimer.wo().floatValue();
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

    private void setMovement(MoveEvent event, double speed) {
        double direction = MoveUtil.direction();
        event.setPosX(-Math.sin(direction) * speed);
        event.setPosZ(Math.cos(direction) * speed);
    }

    private void sendPositionSequence(int count) {
        if (!aEg.thePlayer.onGround) {
            return;
        }

        double x = aEg.thePlayer.posX;
        double y = aEg.thePlayer.posY;
        double z = aEg.thePlayer.posZ;

        for (int i = 0; i < count; i++) {
            PacketUtil.send(new C04PacketPlayerPosition(x, y + 0.42F, z, false));
            PacketUtil.send(new C04PacketPlayerPosition(x, y, z, false));
        }

        PacketUtil.send(new C03PacketPlayer(true));
    }

    private enum State {
        FLY,
        WAIT_LAND,
        DROP,
        HOVER_RISE,
        HOVER,
        FREE
    }
}
