package com.alan.clients.module.impl.player;

import com.alan.clients.component.impl.player.BadPacketsComponent;
import com.alan.clients.component.impl.player.RotationComponent;
import com.alan.clients.component.impl.player.SlotComponent;
import com.alan.clients.component.impl.player.rotationcomponent.MovementFix;
import com.alan.clients.module.Module;
import com.alan.clients.module.api.Category;
import com.alan.clients.module.api.ModuleInfo;
import com.alan.clients.newevent.Listener;
import com.alan.clients.newevent.annotations.EventLink;
import com.alan.clients.newevent.impl.input.MoveInputEvent;
import com.alan.clients.newevent.impl.motion.PostMotionEvent;
import com.alan.clients.newevent.impl.motion.PreMotionEvent;
import com.alan.clients.newevent.impl.motion.PreUpdateEvent;
import com.alan.clients.newevent.impl.motion.StrafeEvent;
import com.alan.clients.newevent.impl.other.WorldChangeEvent;
import com.alan.clients.util.RayCastUtil;
import com.alan.clients.util.player.MoveUtil;
import com.alan.clients.util.player.SlotUtil;
import com.alan.clients.util.rotation.RotationUtil;
import com.alan.clients.util.vector.Vector2f;
import com.alan.clients.value.impl.BooleanValue;
import com.alan.clients.value.impl.BoundsNumberValue;
import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

@ModuleInfo(
    aliases = {"Auto Block-In", "Auto Enclose", "Block In", "Self Trap", "Surround", "Instant Bunker"},
    description = "Builds a block enclosure around you.",
    category = Category.PLAYER
)
public final class AutoBlockIn extends Module {
    private static final double RANGE = 4.5;
    private static final int[][] DIRECTIONS = {{0, 1}, {-1, 0}, {0, -1}, {1, 0}};
    private static final double[] SAMPLE_OFFSETS = {0.5, 0.2, 0.8};

    private final BoundsNumberValue rotationSpeed = new BoundsNumberValue("Rotation Speed", this, 5, 10, 0, 10, 1);
    private final BooleanValue disableWhenAirborne = new BooleanValue("Disable When Airborne", this, false);

    private int directionIndex;
    private int lastCenterTick = Integer.MIN_VALUE;
    private int lastRotationTick = -1;
    private int slot = -1;
    private PlacementTarget target;

    @EventLink
    private final Listener<WorldChangeEvent> onWorldChange = event -> this.setEnabled(false);

    @EventLink(value = 1)
    private final Listener<PreUpdateEvent> onPreUpdate = event -> {
        this.clear();

        if (aEg.thePlayer == null || aEg.theWorld == null || aEg.thePlayer.isDead || this.disableWhenAirborne.wo() && !aEg.thePlayer.onGround) {
            this.setEnabled(false);
            return;
        }

        if (this.canAct() && !aEg.thePlayer.inventory.cIU && !this.isRotating()) {
            this.slot = this.findSlot();

            if (this.slot < 0) {
                this.setEnabled(false);
                return;
            }

            this.target = this.findTarget();

            if (this.target == null && this.isCentered() && aEg.thePlayer.onGround && Math.hypot(aEg.thePlayer.motionX, aEg.thePlayer.motionZ) < 0.03) {
                this.setEnabled(false);
                return;
            }

            this.lastRotationTick = aEg.thePlayer.ticksExisted;

            if (this.target != null) {
                SlotComponent.setSlot(this.slot);
                double speed = this.rotationSpeed.wv().doubleValue();

                if (speed != 0.0) {
                    RotationComponent.setRotations(this.target.rotation, speed, MovementFix.TRADITIONAL);
                }
            }
        }
    };

    @EventLink(value = -1)
    private final Listener<PostMotionEvent> onPostMotion = event -> {
        if (this.isValidSession()
            && this.target != null
            && SlotComponent.bQ() == this.slot
            && this.isValidBlockItem(SlotComponent.getItemStack())
            && !BadPacketsComponent.bad(false, true, true, true, true)
            && (this.lastCenterTick == Integer.MIN_VALUE || aEg.thePlayer.ticksExisted - this.lastCenterTick >= 2)) {
            MovingObjectPosition movingObjectPosition = RayCastUtil.c(RotationComponent.fn, RANGE);

            if (this.matches(movingObjectPosition, this.target.support, this.target.facing) && this.isPositionAvailable(this.target.position)) {
                if (aEg.playerController.onPlayerRightClick(
                    aEg.thePlayer,
                    aEg.theWorld,
                    SlotComponent.getItemStack(),
                    movingObjectPosition.getBlockPos(),
                    movingObjectPosition.sideHit,
                    movingObjectPosition.hitVec
                )) {
                    aEg.thePlayer.swingItem();
                    this.lastCenterTick = aEg.thePlayer.ticksExisted;
                }
            }
        }
    };

    @EventLink(value = -1)
    private final Listener<MoveInputEvent> onMoveInput = event -> {
        if (this.isValidSession()) {
            event.setForward(0.0F);
            event.setStrafe(0.0F);

            if (!this.isCentered()) {
                double d0 = Math.floor(aEg.thePlayer.posX) + 0.5 - aEg.thePlayer.posX;
                double d1 = Math.floor(aEg.thePlayer.posZ) + 0.5 - aEg.thePlayer.posZ;
                double d2 = Math.toDegrees(Math.atan2(d1, d0)) - 90.0;
                float yaw = RotationComponent.bd() && RotationComponent.fk != null ? RotationComponent.fk.x : aEg.thePlayer.pl;
                double best = Double.POSITIVE_INFINITY;

                for (int forward = -1; forward <= 1; forward++) {
                    for (int strafe = -1; strafe <= 1; strafe++) {
                        if (forward != 0 || strafe != 0) {
                            double direction = Math.toDegrees(MoveUtil.direction(yaw, forward, strafe));
                            double difference = Math.abs(MathHelper.wrapAngleTo180_double(direction - d2));

                            if (difference < best) {
                                best = difference;
                                event.setForward(forward);
                                event.setStrafe(strafe);
                            }
                        }
                    }
                }
            }
        }
    };

    @EventLink(value = -1)
    private final Listener<StrafeEvent> onStrafe = event -> {
        if (this.isValidSession()) {
            aEg.thePlayer.setSprinting(false);
        }
    };

    @EventLink(value = -1)
    private final Listener<PreMotionEvent> onPreMotion = event -> {
        if (this.isValidSession()) {
            aEg.thePlayer.setSprinting(false);
            event.setSprinting(false);
        }
    };

    @Override
    public void onEnable() {
        this.clear();
        this.lastCenterTick = Integer.MIN_VALUE;

        if (aEg.thePlayer != null && aEg.theWorld != null) {
            this.directionIndex = Math.floorMod(Math.round(aEg.thePlayer.pl / 90.0F), 4);
        } else {
            this.setEnabled(false);
        }
    }

    @Override
    public void onDisable() {
        this.clear();
    }

    private PlacementTarget findTarget() {
        BlockPos feet = new BlockPos(aEg.thePlayer);
        BlockPos head = feet.up(2);

        if (this.canPlaceAt(head)) {
            PlacementTarget placementTarget = this.findPlacement(head);

            if (placementTarget != null) {
                return placementTarget;
            }

            for (int i = 0; i < 4; i++) {
                int[] direction = DIRECTIONS[(this.directionIndex + i) % 4];
                placementTarget = this.findPlacement(head.add(direction[0], 0, direction[1]));

                if (placementTarget != null) {
                    return placementTarget;
                }
            }
        }

        for (int i = 0; i < 4; i++) {
            int[] direction = DIRECTIONS[(this.directionIndex + i) % 4];

            for (int y = -1; y <= 1; y++) {
                PlacementTarget placementTarget = this.findPlacement(feet.add(direction[0], y, direction[1]));

                if (placementTarget != null) {
                    return placementTarget;
                }
            }
        }

        return null;
    }

    private PlacementTarget findPlacement(BlockPos position) {
        if (!this.isPositionAvailable(position)) {
            return null;
        }

        PlacementTarget best = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        Vec3 eyePosition = aEg.thePlayer.getPositionEyes(1.0F);

        for (EnumFacing facing : EnumFacing.values()) {
            BlockPos support = position.offset(facing.getOpposite());

            if (aEg.theWorld.isBlockLoaded(support)) {
                Block block = aEg.theWorld.getBlockState(support).getBlock();

                if (block.isFullCube() && !(block instanceof BlockContainer) && !SlotUtil.interactList.contains(block)) {
                    for (double offset1 : SAMPLE_OFFSETS) {
                        for (double offset2 : SAMPLE_OFFSETS) {
                            double x = facing.getAxis() == EnumFacing.Axis.X ? (facing == EnumFacing.EAST ? 1 : 0) : offset1;
                            double y = facing.getAxis() == EnumFacing.Axis.Y
                                ? (facing == EnumFacing.UP ? 1 : 0)
                                : (facing.getAxis() == EnumFacing.Axis.X ? offset1 : offset2);
                            double z = facing.getAxis() == EnumFacing.Axis.Z ? (facing == EnumFacing.SOUTH ? 1 : 0) : offset2;
                            Vec3 point = new Vec3(support.getX() + x, support.getY() + y, support.getZ() + z);
                            double distance = eyePosition.distanceTo(point);

                            if (!(distance > RANGE)) {
                                Vector2f rotation = RotationUtil.h(point);
                                double score = distance + Math.abs(MathHelper.wrapAngleTo180_float(rotation.x - aEg.thePlayer.pl)) * 0.01;

                                if (score < bestDistance && this.matches(RayCastUtil.c(rotation, RANGE), support, facing)) {
                                    best = new PlacementTarget(position, support, facing, rotation);
                                    bestDistance = score;
                                }
                            }
                        }
                    }
                }
            }
        }

        return best;
    }

    private boolean matches(MovingObjectPosition movingObjectPosition, BlockPos blockPos, EnumFacing enumFacing) {
        return movingObjectPosition != null
            && movingObjectPosition.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK
            && blockPos.equals(movingObjectPosition.getBlockPos())
            && movingObjectPosition.sideHit == enumFacing;
    }

    private boolean canPlaceAt(BlockPos blockPos) {
        return aEg.theWorld.isBlockLoaded(blockPos) && aEg.theWorld.getBlockState(blockPos).getBlock().canPlaceBlockAt(aEg.theWorld, blockPos);
    }

    private boolean isPositionAvailable(BlockPos blockPos) {
        return this.canPlaceAt(blockPos)
            && aEg.theWorld.getWorldBorder().contains(blockPos)
            && aEg.theWorld.checkNoEntityCollision(new AxisAlignedBB(blockPos, blockPos.add(1, 1, 1)));
    }

    private boolean isValidBlockItem(ItemStack itemStack) {
        if (itemStack != null && itemStack.stackSize > 0 && itemStack.getItem() instanceof ItemBlock) {
            Block block = ((ItemBlock)itemStack.getItem()).getBlock();
            return block.isFullCube() && !SlotUtil.blacklist.contains(block);
        }

        return false;
    }

    private int findSlot() {
        int currentItem = aEg.thePlayer.inventory.currentItem;

        for (int i = 0; i < 9; i++) {
            int slot = (currentItem + i) % 9;

            if (this.isValidBlockItem(aEg.thePlayer.inventory.getStackInSlot(slot))) {
                return slot;
            }
        }

        return -1;
    }

    private boolean isCentered() {
        double x = aEg.thePlayer.posX - Math.floor(aEg.thePlayer.posX);
        double z = aEg.thePlayer.posZ - Math.floor(aEg.thePlayer.posZ);
        return x >= 0.31 && x <= 0.69 && z >= 0.31 && z <= 0.69;
    }

    private boolean isRotating() {
        return RotationComponent.bd() && RotationComponent.bK();
    }

    private boolean canAct() {
        return aEg.thePlayer != null
            && aEg.theWorld != null
            && !aEg.thePlayer.isDead
            && aEg.currentScreen == null
            && !aEg.thePlayer.isUsingItem()
            && !aEg.playerController.isSpectator()
            && !aEg.playerController.getIsHittingBlock()
            && aEg.thePlayer.openContainer == aEg.thePlayer.inventoryContainer;
    }

    private boolean isValidSession() {
        return aEg.thePlayer != null && this.lastRotationTick == aEg.thePlayer.ticksExisted && this.canAct();
    }

    private void clear() {
        this.lastRotationTick = -1;
        this.slot = -1;
        this.target = null;
    }

    private static final class PlacementTarget {
        private final BlockPos position;
        private final BlockPos support;
        private final EnumFacing facing;
        private final Vector2f rotation;

        private PlacementTarget(BlockPos position, BlockPos support, EnumFacing facing, Vector2f rotation) {
            this.position = position;
            this.support = support;
            this.facing = facing;
            this.rotation = rotation;
        }
    }
}
