package com.alan.clients.module.impl.movement.flight;

import com.alan.clients.module.impl.movement.Flight;
import com.alan.clients.newevent.Listener;
import com.alan.clients.newevent.annotations.EventLink;
import com.alan.clients.newevent.impl.motion.PreUpdateEvent;
import com.alan.clients.newevent.impl.motion.StrafeEvent;
import com.alan.clients.newevent.impl.other.WorldChangeEvent;
import com.alan.clients.newevent.impl.packet.PacketReceiveEvent;
import com.alan.clients.newevent.impl.packet.PacketSendEvent;
import com.alan.clients.util.packet.PacketUtil;
import com.alan.clients.value.Mode;
import com.alan.clients.value.impl.NumberValue;
import java.util.Deque;
import java.util.concurrent.ConcurrentLinkedDeque;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C0BPacketEntityAction;
import net.minecraft.network.play.server.S32PacketConfirmTransaction;
import org.lwjgl.input.Keyboard;

public final class WatchdogBoatFlight extends Mode<Flight> {
    private static final long BOAT_TIMER_MS = 1000L;
    private static final double BOAT_LAUNCH_MOTION = 0.42;

    private final NumberValue speed = new NumberValue("Speed", this, 1, 0.1, 9.5, 0.1);
    private final Deque<S32PacketConfirmTransaction> queuedTransactions = new ConcurrentLinkedDeque<>();

    private double verticalMotion;
    private EntityBoat boat;
    private boolean started;
    private boolean boatInvalidated;
    private long timerEnd;

    @EventLink
    public final Listener<WorldChangeEvent> onWorldChange = event -> {
        if (this.getParent().isEnabled()) {
            this.getParent().toggle();
        }
    };

    @EventLink
    public final Listener<PacketSendEvent> onPacketSend = event -> {
        if (this.isSneakStart(event.dq())) {
            event.setCancelled(true);
        }
    };

    @EventLink
    public final Listener<PacketReceiveEvent> onPacketReceive = event -> {
        if (this.started && event.getPacket() instanceof S32PacketConfirmTransaction transaction) {
            this.queuedTransactions.offer(transaction);
            event.setCancelled(true);
        }
    };

    @EventLink
    public final Listener<PreUpdateEvent> onPreUpdate = event -> {
        this.tickBoatState();

        if (this.isTimerActive()) {
            this.verticalMotion = 0.0;
            this.zeroMotion();
        } else if (this.boatInvalidated) {
            this.verticalMotion = 0.0;

            if (aEg.currentScreen == null) {
                if (Keyboard.isKeyDown(aEg.gameSettings.keyBindJump.getKeyCode())) {
                    this.verticalMotion = BOAT_LAUNCH_MOTION;
                } else if (Keyboard.isKeyDown(aEg.gameSettings.keyBindSneak.getKeyCode())) {
                    this.verticalMotion = -BOAT_LAUNCH_MOTION;
                }

                aEg.gameSettings.keyBindSneak.setPressed(false);
            }
        }
    };

    @EventLink
    public final Listener<StrafeEvent> onStrafe = event -> {
        if (this.isTimerActive()) {
            this.zeroMotion();
            event.setStrafe(0.0F);
            event.setForward(0.0F);
            event.setFriction(0.0F);
        } else if (this.boatInvalidated) {
            if (aEg.thePlayer.posY % 1.0 != 0.0) {
                aEg.thePlayer.motionY = this.verticalMotion;
            }

            aEg.thePlayer.motionX = 0.0;
            aEg.thePlayer.motionZ = 0.0;
            event.setFriction(this.speed.wo().floatValue());
        }
    };

    public WatchdogBoatFlight(String name, Flight parent) {
        super(name, parent);
    }

    @Override
    public void onEnable() {
        this.reset();
    }

    @Override
    public void onDisable() {
        this.flushQueuedTransactions();
        this.reset();
        this.zeroMotion();

        if (aEg.gameSettings != null) {
            int key = aEg.gameSettings.keyBindSneak.getKeyCode();
            KeyBinding.setKeyBindState(key, Keyboard.isKeyDown(key));
        }
    }

    private void tickBoatState() {
        if (this.isTimerActive()) {
            this.zeroMotion();
        }

        if (!this.started && aEg.thePlayer.ridingEntity instanceof EntityBoat ridingBoat) {
            this.boat = ridingBoat;
            aEg.thePlayer.swingItem();
            PacketUtil.send(new C02PacketUseEntity(this.boat, C02PacketUseEntity.Action.ATTACK));
            this.started = true;
            this.timerEnd = System.currentTimeMillis() + BOAT_TIMER_MS;
            this.zeroMotion();
        }

        if (this.started && !this.boatInvalidated && this.isBoatGone()) {
            this.boatInvalidated = true;
            this.timerEnd = System.currentTimeMillis() + BOAT_TIMER_MS;
            this.zeroMotion();
        }
    }

    private boolean isBoatGone() {
        return this.boat == null
            || this.boat.isDead
            || aEg.theWorld == null
            || aEg.theWorld.getEntityByID(this.boat.getEntityId()) != this.boat;
    }

    private boolean isSneakStart(net.minecraft.network.Packet<?> packet) {
        if (!(packet instanceof C0BPacketEntityAction action)) {
            return false;
        }

        return action.getAction() == C0BPacketEntityAction.Action.START_SNEAKING
            && (aEg.thePlayer.ridingEntity instanceof EntityBoat || this.boat != null);
    }

    private boolean isTimerActive() {
        return this.timerEnd > System.currentTimeMillis();
    }

    private void zeroMotion() {
        if (aEg.thePlayer != null) {
            aEg.thePlayer.motionX = 0.0;
            aEg.thePlayer.motionY = 0.0;
            aEg.thePlayer.motionZ = 0.0;
        }
    }

    private void flushQueuedTransactions() {
        S32PacketConfirmTransaction packet;
        while ((packet = this.queuedTransactions.poll()) != null) {
            if (aEg.getNetHandler() != null) {
                try {
                    packet.processPacket(aEg.getNetHandler());
                } catch (Exception ignored) {
                }
            }
        }
    }

    private void reset() {
        this.boat = null;
        this.started = false;
        this.boatInvalidated = false;
        this.timerEnd = 0L;
        this.verticalMotion = 0.0;
        this.queuedTransactions.clear();
    }
}
