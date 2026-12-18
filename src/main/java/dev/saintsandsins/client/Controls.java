package dev.saintsandsins.client;

import dev.saintsandsins.mixin.MinecraftClientAccessor;
import dev.saintsandsins.mixin.MouseAccessor;
import dev.saintsandsins.npc.CorinthioNpcEntity;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.block.AbstractChestBlock;
import net.minecraft.block.AbstractFurnaceBlock;
import net.minecraft.block.AnvilBlock;
import net.minecraft.block.BarrelBlock;
import net.minecraft.block.BedBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.ButtonBlock;
import net.minecraft.block.CraftingTableBlock;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.FenceGateBlock;
import net.minecraft.block.LeverBlock;
import net.minecraft.block.TrapdoorBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.Camera;
import net.minecraft.client.util.Window;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.Angerable;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.MiningToolItem;
import net.minecraft.item.SwordItem;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.lwjgl.glfw.GLFW;

import java.util.Comparator;
import java.util.List;

/**
 * MMO-style mouse and movement, active in Corinthio worlds only:
 * <ul>
 *   <li>The cursor is free. Left-drag orbits the camera, right-drag steers the character (mouselook), both buttons run forward.</li>
 *   <li>Left-click selects a target (or clears it). Right-click interacts: talk to NPCs, open doors and chests, place blocks,
 *       use items, auto-attack hostiles. Hold right-click on a plain block to gather (mine) it.</li>
 *   <li>A/D turn the character (they strafe while right-dragging), Q/E strafe, Num Lock autoruns, Tab targets the nearest enemy.</li>
 * </ul>
 */
public final class Controls {
    private Controls() {}

    public static boolean leftDown, rightDown, allowLock, autorun, autoAttack, walking;
    /** Cursor position (window pixels) where the current drag started; picking uses it while the cursor is hidden. */
    private static double anchorX = -1, anchorY = -1;
    private static double dragDist;
    public static int skipDeltaFrames;
    private enum RightAction { NONE, USE, MINE }
    private static RightAction rightAction = RightAction.NONE;
    /** -1..1, A/D turning this tick. */
    public static float turn;
    private static long lastFrame;
    /** The entity under the cursor at any range (for left-click targeting). */
    public static Entity hovered;

    static final float TURN_DEG_PER_SEC = 180f;
    private static final double DRAG_THRESHOLD = 6, PICK_RANGE = 48;
    /** Extra reach for talking/attacking (the camera sits far back, so 3 blocks feels short). Vanilla servers allow +3. */
    static final double REACH_BONUS = 2.0;

    public static void reset() {
        leftDown = rightDown = allowLock = autorun = autoAttack = walking = false;
        rightAction = RightAction.NONE;
        hovered = null;
    }

    // ------------------------------------------------------------------ mouse buttons

    public static void onButton(MinecraftClient c, int button, int action) {
        boolean press = action == GLFW.GLFW_PRESS;
        if (action == GLFW.GLFW_REPEAT) return;
        if (press && button == GLFW.GLFW_MOUSE_BUTTON_LEFT && !c.mouse.isCursorLocked() && Hud.click(c, c.mouse.getX(), c.mouse.getY())) return;
        if (press && !c.mouse.isCursorLocked()) {
            double[] cur = cursor(c);
            anchorX = cur[0]; anchorY = cur[1];
            pick(c, c.gameRenderer.getCamera());      // pick at the exact click position, not last frame's
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if (press) { leftDown = true; dragDist = 0; }
            else if (leftDown) {
                leftDown = false;
                if (dragDist < DRAG_THRESHOLD) leftClick(c);
            }
        } else if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            if (press) { rightDown = true; dragDist = 0; rightPress(c); }
            else if (rightDown) { rightDown = false; releaseRight(c); }
        } else return;
        if (leftDown || rightDown) {
            if (!c.mouse.isCursorLocked()) {
                allowLock = true;
                c.mouse.lockCursor();
                allowLock = false;
                skipDeltaFrames = 3;
                ((MinecraftClientAccessor) c).saintsandsins$setAttackCooldown(0);   // lockCursor sets a long attack delay
            }
        } else if (c.mouse.isCursorLocked()) {
            releaseCursor(c);
        }
    }

    /** Shows the cursor again where the drag began. */
    public static void releaseCursor(MinecraftClient c) {
        c.mouse.unlockCursor();
        if (anchorX >= 0) {
            GLFW.glfwSetCursorPos(c.getWindow().getHandle(), anchorX, anchorY);
            ((MouseAccessor) c.mouse).saintsandsins$setX(anchorX);
            ((MouseAccessor) c.mouse).saintsandsins$setY(anchorY);
        }
    }

    /** Raw mouse movement while a button is held. */
    public static void onDrag(MinecraftClient c, double dx, double dy) {
        dragDist += Math.abs(dx) + Math.abs(dy);
        if (rightDown && dragDist >= DRAG_THRESHOLD && rightAction != RightAction.NONE) releaseRight(c);   // became a mouselook drag
    }

    private static void leftClick(MinecraftClient c) {
        if (hovered instanceof LivingEntity le && le.isAlive()) setTarget(le);
        else { ClientState.targetId = -1; autoAttack = false; }
    }

    private static void rightPress(MinecraftClient c) {
        var p = c.player;
        if (p == null) return;
        // the character turns to face where the camera was looking
        if (ClientState.freeYaw != 0 || ClientState.freePitch != 0) {
            p.setYaw(p.getYaw() + MathHelper.wrapDegrees(ClientState.freeYaw));
            p.setPitch(MathHelper.clamp(p.getPitch() + ClientState.freePitch, -89.9f, 89.9f));
            p.prevYaw = p.getYaw(); p.prevPitch = p.getPitch();
            ClientState.freeYaw = ClientState.freePitch = 0;
        }
        rightAction = RightAction.NONE;
        if (hovered instanceof LivingEntity le && le.isAlive()) {
            setTarget(le);
            if (isHostile(le)) { autoAttack = true; return; }
            if (!(c.crosshairTarget instanceof EntityHitResult)) { tooFar(c); return; }
            pressUse(c);
            return;
        }
        if (c.crosshairTarget instanceof BlockHitResult bh && bh.getType() == HitResult.Type.BLOCK) {
            BlockState s = c.world.getBlockState(bh.getBlockPos());
            ItemStack held = p.getMainHandStack();
            boolean use = usable(s) || held.getItem() instanceof BlockItem
                    || !held.isEmpty() && !(held.getItem() instanceof MiningToolItem) && !(held.getItem() instanceof SwordItem);
            if (use) pressUse(c);
            else { c.options.attackKey.setPressed(true); rightAction = RightAction.MINE; }
            return;
        }
        if (!p.getMainHandStack().isEmpty() || !p.getOffHandStack().isEmpty()) pressUse(c);
    }

    private static void pressUse(MinecraftClient c) {
        KeyBinding.onKeyPressed(KeyBindingHelper.getBoundKeyOf(c.options.useKey));
        c.options.useKey.setPressed(true);
        rightAction = RightAction.USE;
    }

    private static void releaseRight(MinecraftClient c) {
        c.options.useKey.setPressed(false);
        c.options.attackKey.setPressed(false);
        rightAction = RightAction.NONE;
    }

    private static void tooFar(MinecraftClient c) {
        c.player.sendMessage(Text.literal("You are too far away.").formatted(Formatting.RED), true);
    }

    static boolean usable(BlockState s) {
        var b = s.getBlock();
        return b instanceof BlockWithEntity || b instanceof DoorBlock || b instanceof TrapdoorBlock || b instanceof FenceGateBlock
                || b instanceof ButtonBlock || b instanceof LeverBlock || b instanceof CraftingTableBlock || b instanceof BedBlock
                || b instanceof AnvilBlock || b instanceof AbstractChestBlock<?> || b instanceof BarrelBlock || b instanceof AbstractFurnaceBlock;
    }

    public static boolean isHostile(Entity e) {
        return e instanceof Monster || e instanceof Angerable a && a.getAngryAt() != null;
    }

    static void setTarget(LivingEntity e) {
        if (ClientState.targetId != e.getId()) autoAttack = false;
        ClientState.targetId = e.getId();
    }

    // ------------------------------------------------------------------ per-tick

    static void tick(MinecraftClient c) {
        var p = c.player;
        if (p == null || c.currentScreen != null) return;
        // WoW characters run by default; Numpad / toggles walking
        boolean moving = p.input != null && p.input.movementForward > 0;
        c.options.sprintKey.setPressed(moving && !walking);
        // auto-attack the target
        Entity t = ClientState.targetId == -1 ? null : c.world.getEntityById(ClientState.targetId);
        if (!(t instanceof LivingEntity le) || !le.isAlive()) { autoAttack = false; return; }
        if (autoAttack && p.getAttackCooldownProgress(0.5f) >= 1f) {
            if (!p.canInteractWithEntity(le, 0.0)) return;
            Vec3d to = le.getPos().subtract(p.getPos()).normalize();
            Vec3d look = Vec3d.fromPolar(0, p.getYaw());
            if (to.x * look.x + to.z * look.z < 0) {
                if (p.age % 20 == 0) p.sendMessage(Text.literal("You are facing the wrong way!").formatted(Formatting.RED), true);
                return;
            }
            c.interactionManager.attackEntity(p, le);
            p.swingHand(Hand.MAIN_HAND);
        }
    }

    /**
     * The cursor is hidden only while a button is held. If a release is ever missed (focus lost mid-drag, a window
     * opened over the game, a lag spike), the drag would stay stuck and the cursor would never come back, so the real
     * button state is checked every frame.
     */
    private static void syncButtons(MinecraftClient c) {
        long h = c.getWindow().getHandle();
        boolean usable = c.currentScreen == null && c.isWindowFocused();
        if (leftDown && (!usable || GLFW.glfwGetMouseButton(h, GLFW.GLFW_MOUSE_BUTTON_LEFT) != GLFW.GLFW_PRESS)) {
            leftDown = false;
            dragDist = DRAG_THRESHOLD;          // a lost release is never a click
        }
        if (rightDown && (!usable || GLFW.glfwGetMouseButton(h, GLFW.GLFW_MOUSE_BUTTON_RIGHT) != GLFW.GLFW_PRESS)) {
            rightDown = false;
            releaseRight(c);
        }
        if (!leftDown && !rightDown && c.currentScreen == null && c.mouse.isCursorLocked()) releaseCursor(c);
    }

    /** Called every frame: smooth A/D turning, and the camera swinging back behind a moving character. */
    public static void frame(MinecraftClient c) {
        long now = System.nanoTime();
        float dt = lastFrame == 0 ? 0 : Math.min(0.1f, (now - lastFrame) / 1e9f);
        lastFrame = now;
        syncButtons(c);
        var p = c.player;
        if (p == null || c.currentScreen != null) return;
        if (turn != 0) {
            float d = -turn * TURN_DEG_PER_SEC * dt;
            p.setYaw(p.getYaw() + d);
            p.prevYaw += d;
            if (leftDown) ClientState.freeYaw -= d;       // an orbiting camera stays put while the character turns
        }
        boolean movingNow = p.input != null && (p.input.movementForward != 0 || p.input.movementSideways != 0 || turn != 0);
        // WoW "smart" follow: once you move, the camera swings back behind you horizontally; the pitch you chose stays
        if (!leftDown && movingNow && ClientState.freeYaw != 0) {
            ClientState.freeYaw = MathHelper.wrapDegrees(ClientState.freeYaw);
            ClientState.freeYaw -= ClientState.freeYaw * Math.min(1f, dt * 4f);
            if (Math.abs(ClientState.freeYaw) < 0.2f) ClientState.freeYaw = 0;
        }
        // smooth zoom
        ClientState.zoom += (ClientState.targetZoom - ClientState.zoom) * Math.min(1f, dt * 10f);
    }

    // ------------------------------------------------------------------ picking under the cursor

    /** The real cursor position in window pixels; Mouse.x/y can lag behind when the cursor is free and no screen is open. */
    static double[] cursor(MinecraftClient c) {
        double[] x = new double[1], y = new double[1];
        GLFW.glfwGetCursorPos(c.getWindow().getHandle(), x, y);
        return new double[] { x[0], y[0] };
    }

    /** Replaces the crosshair target with whatever is under the mouse cursor. */
    public static void pick(MinecraftClient c, Camera cam) {
        var p = c.player;
        if (p == null || c.world == null) return;
        Window win = c.getWindow();
        double mx, my;
        if (c.mouse.isCursorLocked() && anchorX >= 0) { mx = anchorX; my = anchorY; }
        else { double[] cur = cursor(c); mx = cur[0]; my = cur[1]; }
        double nx = mx / win.getWidth() * 2 - 1, ny = 1 - my / win.getHeight() * 2;
        double tanH = Math.tan(Math.toRadians(c.options.getFov().getValue()) / 2);
        double aspect = (double) win.getFramebufferWidth() / Math.max(1, win.getFramebufferHeight());
        Vec3d fwd = Vec3d.fromPolar(cam.getPitch(), cam.getYaw());
        Vec3d right = fwd.crossProduct(new Vec3d(0, 1, 0));
        if (right.lengthSquared() < 1e-6) right = Vec3d.fromPolar(0, cam.getYaw() + 90);
        right = right.normalize();
        Vec3d up = right.crossProduct(fwd).normalize();
        Vec3d dir = fwd.add(right.multiply(nx * tanH * aspect)).add(up.multiply(ny * tanH)).normalize();
        Vec3d start = cam.getPos(), end = start.add(dir.multiply(PICK_RANGE));

        BlockHitResult block = c.world.raycast(new RaycastContext(start, end, RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, p));
        double blockDist = block.getType() == HitResult.Type.MISS ? PICK_RANGE * PICK_RANGE : block.getPos().squaredDistanceTo(start);
        EntityHitResult ent = ProjectileUtil.raycast(p, start, end, new Box(start, end).expand(1.0),
                e -> e != p && !e.isSpectator() && e.canHit(), blockDist);
        hovered = ent != null ? ent.getEntity() : null;

        HitResult result = BlockHitResult.createMissed(end, Direction.getFacing(dir.x, dir.y, dir.z), net.minecraft.util.math.BlockPos.ofFloored(end));
        Entity targeted = null;
        if (ent != null) {
            if (p.canInteractWithEntity(ent.getEntity(), REACH_BONUS)) { result = ent; targeted = ent.getEntity(); }
        } else if (block.getType() == HitResult.Type.BLOCK && p.canInteractWithBlockAt(block.getBlockPos(), 0.0)) {
            result = block;
        }
        c.crosshairTarget = result;
        c.targetedEntity = targeted;
    }

    // ------------------------------------------------------------------ keys

    /** Tab: the nearest enemy in front of you, then the next nearest on each press. */
    static void tabTarget(MinecraftClient c) {
        var p = c.player;
        Vec3d look = Vec3d.fromPolar(0, p.getYaw() + ClientState.freeYaw);
        List<LivingEntity> list = c.world.getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(30), e ->
                e != p && e.isAlive() && !(e instanceof PlayerEntity) && !(e instanceof CorinthioNpcEntity) && isHostile(e)
                        && look.dotProduct(e.getPos().subtract(p.getPos()).multiply(1, 0, 1).normalize()) > 0.1 && p.canSee(e));
        if (list.isEmpty()) { c.player.sendMessage(Text.literal("No enemies nearby.").formatted(Formatting.GRAY), true); return; }
        list.sort(Comparator.comparingDouble(e -> e.squaredDistanceTo(p)));
        int i = 0;
        for (int k = 0; k < list.size(); k++) if (list.get(k).getId() == ClientState.targetId) { i = (k + 1) % list.size(); break; }
        setTarget(list.get(i));
    }
}
