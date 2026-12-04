package dev.bgcombat.client;

import dev.bgcombat.client.animation.AnimationSystem;
import dev.bgcombat.client.fx.EffectsManager;
import dev.bgcombat.combat.CombatAction;
import dev.bgcombat.combat.DashDirection;
import dev.bgcombat.combat.PlayerStateManager;
import dev.bgcombat.combat.data.AttackDefinition;
import dev.bgcombat.combat.state.CombatStateType;
import dev.bgcombat.config.CombatConfig;
import dev.bgcombat.network.NetworkManager;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * The local player's side of the combat system.
 * <p>
 * It PREDICTS the server: the same {@link PlayerStateManager} rules and the same config timings are run
 * locally, so an input plays its animation instantly while the request travels to the server. The server
 * answers with the real outcome: an {@code action} echo (confirmed, possibly with a different variant),
 * a {@code reject} (cancel the prediction) or a {@code self_state} (authoritative stun/cooldowns).
 */
public final class ClientCombatController {
    public static final ClientCombatController INSTANCE = new ClientCombatController();
    private static final int INPUT_BUFFER_TICKS = 4;

    // ------------------------------------------------------------------ toggles
    private boolean combatModeEnabled = true;
    private boolean active;

    // ------------------------------------------------------------------ predicted state machine
    private long clientTicks;
    private CombatStateType type = CombatStateType.IDLE;
    private int stateTicks;
    private int stateDuration = -1;
    private AttackDefinition attack;
    private int nextComboIndex;
    private long comboExpiresAt;
    private final long[] dashReadyAt = new long[DashDirection.values().length];
    private DashDirection dashDirection = DashDirection.FORWARD;
    private Vec3d dashVector = Vec3d.ZERO;
    private long blockAllowedAt;
    private int hoverTicks;
    private float guard = -1;

    // ------------------------------------------------------------------ inputs / network
    private int seq;
    /** Sequence number of the action currently predicted (attack or dash). */
    private int predictedSeq = -1;
    private CombatAction predictedAction;
    private int m1BufferAge = -1;
    private boolean sentBlockHeld;
    private int stepTicks;
    private Vec3d stepVector = Vec3d.ZERO;

    private ClientCombatController() {}

    // ================================================================== queries

    public boolean isActive() {
        return active;
    }

    public boolean isCombatModeEnabled() {
        return combatModeEnabled;
    }

    public CombatStateType type() {
        return type;
    }

    public boolean isBlockingVisual() {
        return active && (type == CombatStateType.BLOCKING || type == CombatStateType.BLOCK_STAGGER);
    }

    public boolean isMovementLocked() {
        return type.isIncapacitated();
    }

    public float guard() {
        return guard < 0 ? CombatConfig.get().guardMax : guard;
    }

    /** Remaining cooldown of a dash direction, 0..1. */
    public float dashCooldownFraction(DashDirection dir) {
        long remaining = dashReadyAt[dir.ordinal()] - clientTicks;
        if (remaining <= 0) return 0f;
        return MathHelper.clamp(remaining / (float) Math.max(1, dir.cooldown(CombatConfig.get())), 0f, 1f);
    }

    public long ticks() {
        return clientTicks;
    }

    // ================================================================== lifecycle

    public void reset() {
        combatModeEnabled = CombatConfig.get().combatModeDefaultOn;
        active = false;
        type = CombatStateType.IDLE;
        stateTicks = 0;
        stateDuration = -1;
        attack = null;
        nextComboIndex = 0;
        comboExpiresAt = 0;
        java.util.Arrays.fill(dashReadyAt, 0);
        blockAllowedAt = 0;
        hoverTicks = 0;
        guard = -1;
        predictedSeq = -1;
        predictedAction = null;
        m1BufferAge = -1;
        sentBlockHeld = false;
        stepTicks = 0;
    }

    /** Sends the current combat mode to the server (on join and on toggle). */
    public void syncCombatMode() {
        if (!ClientPlayNetworking.canSend(NetworkManager.C2S_COMBAT_MODE)) return;
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeBoolean(combatModeEnabled);
        ClientPlayNetworking.send(NetworkManager.C2S_COMBAT_MODE, buf);
    }

    // ================================================================== input hooks

    /**
     * Called by MinecraftClientMixin when the vanilla attack key is pressed.
     *
     * @return true if the press was consumed as an M1 (vanilla attack/mining suppressed)
     */
    public boolean interceptAttack() {
        if (!active) return false;
        m1BufferAge = 0;
        return true;
    }

    // ================================================================== tick

    /** START of every client tick. */
    public void tick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) return;
        if (client.isPaused()) return;
        clientTicks++;
        CombatConfig cfg = CombatConfig.get();

        // ---------------------------------------------------------- toggle
        while (KeybindManager.TOGGLE_COMBAT.wasPressed()) {
            combatModeEnabled = !combatModeEnabled;
            syncCombatMode();
            player.sendMessage(Text.translatable(combatModeEnabled ? "message.bgcombat.combat_on" : "message.bgcombat.combat_off"), true);
        }

        boolean wasActive = active;
        active = combatModeEnabled && player.isAlive() && !player.isSpectator()
                && (!cfg.requireEmptyHand || player.getMainHandStack().isEmpty());
        if (!active && wasActive) {
            if (type == CombatStateType.BLOCKING) setType(CombatStateType.IDLE, -1);
            if (predictedAction != null && predictedAction.isAttack()) AnimationSystem.stopAction(player, 3);
            m1BufferAge = -1;
        }

        // ---------------------------------------------------------- predicted timeline
        stateTicks++;
        switch (type) {
            case ATTACKING -> {
                if (attack == null || stateTicks >= attack.totalTicks()) {
                    if (attack != null && attack.action().isFinisher()) {
                        setType(CombatStateType.ENDLAG, cfg.comboEndlagTicks);
                        nextComboIndex = 0;
                    } else {
                        setType(CombatStateType.IDLE, -1);
                    }
                }
            }
            case DASHING, HITSTUN, BLOCK_STAGGER, GUARD_BROKEN, KNOCKDOWN, ENDLAG -> {
                if (stateDuration >= 0 && stateTicks >= stateDuration) {
                    setType(type == CombatStateType.BLOCK_STAGGER && sentBlockHeld ? CombatStateType.BLOCKING : CombatStateType.IDLE, -1);
                }
            }
            default -> {
            }
        }
        if (guard < 0) guard = cfg.guardMax;
        if (!isBlockingVisual() && guard < cfg.guardMax) guard = Math.min(cfg.guardMax, guard + cfg.guardRegenPerSecond / 20f);

        // ---------------------------------------------------------- movement: dash, attack step, hover
        applyMovement(player, cfg);

        if (!active) {
            sendBlock(false);
            return;
        }
        boolean inGui = client.currentScreen != null;

        // ---------------------------------------------------------- block
        boolean blockDown = !inGui && KeybindManager.BLOCK.isPressed();
        sendBlock(blockDown);
        if (blockDown && clientTicks >= blockAllowedAt
                && (type == CombatStateType.IDLE || type == CombatStateType.ATTACKING)
                && PlayerStateManager.canStartBlock(type, stateTicks, attack)) {
            setType(CombatStateType.BLOCKING, -1);
        } else if (!blockDown && type == CombatStateType.BLOCKING) {
            setType(CombatStateType.IDLE, -1);
        }

        // ---------------------------------------------------------- dash
        while (KeybindManager.DASH.wasPressed()) {
            if (!inGui) tryDash(client, player, cfg);
        }

        // ---------------------------------------------------------- M1 (press buffered, hold repeats)
        if (!inGui && client.options.attackKey.isPressed() && m1BufferAge < 0
                && PlayerStateManager.canStartM1(type, stateTicks, attack)) {
            m1BufferAge = 0;
        }
        if (m1BufferAge >= 0) {
            if (PlayerStateManager.canStartM1(type, stateTicks, attack)) {
                startM1(client, player, cfg);
                m1BufferAge = -1;
            } else if (++m1BufferAge > INPUT_BUFFER_TICKS || !PlayerStateManager.canBufferM1(type)) {
                m1BufferAge = -1;
            }
        }
    }

    private void setType(CombatStateType t, int duration) {
        type = t;
        stateTicks = 0;
        stateDuration = duration;
        if (t != CombatStateType.ATTACKING) attack = null;
    }

    private void sendBlock(boolean held) {
        if (held == sentBlockHeld) return;
        sentBlockHeld = held;
        if (!ClientPlayNetworking.canSend(NetworkManager.C2S_BLOCK)) return;
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeBoolean(held);
        ClientPlayNetworking.send(NetworkManager.C2S_BLOCK, buf);
    }

    private void startM1(MinecraftClient client, ClientPlayerEntity player, CombatConfig cfg) {
        if (clientTicks > comboExpiresAt) nextComboIndex = 0;
        boolean airborne = !player.isOnGround() && !player.isTouchingWater();
        boolean jumpHeld = client.options.jumpKey.isPressed();
        int index = nextComboIndex;
        CombatAction action = CombatAction.attackFor(index, airborne, jumpHeld);
        AttackDefinition def = AttackDefinition.of(action);

        setType(CombatStateType.ATTACKING, def.totalTicks());
        attack = def;
        nextComboIndex = (index + 1) % 4;
        comboExpiresAt = clientTicks + def.totalTicks() + cfg.comboResetTicks;

        seq++;
        predictedSeq = seq;
        predictedAction = action;
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(seq);
        buf.writeBoolean(airborne);
        buf.writeBoolean(jumpHeld);
        ClientPlayNetworking.send(NetworkManager.C2S_M1, buf);

        // small lunge on the ground, hover in the air (air combos)
        float rad = player.getYaw() * MathHelper.RADIANS_PER_DEGREE;
        Vec3d forward = new Vec3d(-MathHelper.sin(rad), 0, MathHelper.cos(rad));
        if (airborne) {
            hoverTicks = Math.max(hoverTicks, cfg.airHoverTicks / 2);
        } else {
            stepVector = forward.multiply(cfg.m1StepForward * (action.isFinisher() ? 1.6 : 1.0));
            stepTicks = 2;
        }

        AnimationSystem.playAction(player, action);
        EffectsManager.onAction(player, action);
    }

    private void tryDash(MinecraftClient client, ClientPlayerEntity player, CombatConfig cfg) {
        if (!PlayerStateManager.canStartDash(type, stateTicks, attack)) return;
        if (player.isFallFlying() || player.hasVehicle()) return;
        DashDirection dir = readDashDirection(player);
        if (clientTicks < dashReadyAt[dir.ordinal()]) return;

        setType(CombatStateType.DASHING, cfg.dashDurationTicks);
        dashDirection = dir;
        dashVector = dir.vector(player.getYaw()).multiply(dir.speed(cfg));
        long readyAt = clientTicks + dir.cooldown(cfg);
        if (cfg.dashSharedCooldown) {
            java.util.Arrays.fill(dashReadyAt, readyAt);
        } else {
            dashReadyAt[dir.ordinal()] = readyAt;
            if (dir == DashDirection.LEFT) dashReadyAt[DashDirection.RIGHT.ordinal()] = readyAt;
            if (dir == DashDirection.RIGHT) dashReadyAt[DashDirection.LEFT.ordinal()] = readyAt;
        }
        m1BufferAge = -1;

        seq++;
        predictedSeq = seq;
        predictedAction = dir.action;
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(seq);
        buf.writeByte(dir.ordinal());
        ClientPlayNetworking.send(NetworkManager.C2S_DASH, buf);

        AnimationSystem.playAction(player, dir.action);
        EffectsManager.onAction(player, dir.action);
    }

    /** A/D → side dash, S → back dash, otherwise (W or nothing) → forward dash. */
    private static DashDirection readDashDirection(ClientPlayerEntity player) {
        boolean left = player.input.pressingLeft, right = player.input.pressingRight;
        if (left != right) return left ? DashDirection.LEFT : DashDirection.RIGHT;
        if (player.input.pressingBack && !player.input.pressingForward) return DashDirection.BACK;
        return DashDirection.FORWARD;
    }

    private void applyMovement(ClientPlayerEntity player, CombatConfig cfg) {
        Vec3d v = player.getVelocity();
        if (type == CombatStateType.DASHING) {
            // Constant speed for most of the dash, eased out over the last two ticks.
            double ease = stateTicks >= cfg.dashDurationTicks - 2 ? 0.55 : 1.0;
            double y = player.isOnGround() ? v.y : Math.max(v.y * 0.6, -0.12);
            player.setVelocity(dashVector.x * ease, y, dashVector.z * ease);
            player.fallDistance = 0;
        } else if (stepTicks > 0) {
            stepTicks--;
            player.setVelocity(v.x + stepVector.x, v.y, v.z + stepVector.z);
        }
        if (hoverTicks > 0) {
            hoverTicks--;
            Vec3d nv = player.getVelocity();
            if (!player.isOnGround() && nv.y < -0.04) {
                player.setVelocity(nv.x, -0.04, nv.z);
                player.fallDistance = 0;
            }
        }
    }

    // ================================================================== server answers

    /** The server refused a predicted action. */
    public void onReject(MinecraftClient client, int rejectedSeq) {
        if (rejectedSeq != predictedSeq || client.player == null) return;
        if (type == CombatStateType.ATTACKING || type == CombatStateType.DASHING) {
            if (type == CombatStateType.DASHING) {
                Vec3d v = client.player.getVelocity();
                client.player.setVelocity(v.x * 0.2, v.y, v.z * 0.2);
            }
            setType(CombatStateType.IDLE, -1);
            AnimationSystem.stopAction(client.player, 3);
        }
        predictedSeq = -1;
        predictedAction = null;
    }

    /** The server confirmed (or started) an action on the local player. */
    public void onOwnAction(MinecraftClient client, CombatAction action, int actionSeq) {
        ClientPlayerEntity player = client.player;
        if (player == null) return;
        if (actionSeq >= 0 && actionSeq == predictedSeq) {
            if (action != predictedAction && action.isAttack()) {
                // the server chose another variant (e.g. ground vs air): follow it
                attack = AttackDefinition.of(action);
                predictedAction = action;
                AnimationSystem.playAction(player, action, 1);
            }
            return;
        }
        if (actionSeq < 0) {
            // server-originated (knockdown get-up, guard break): play it
            AnimationSystem.playAction(player, action);
        }
    }

    /** Authoritative state from the server. */
    public void onSelfState(CombatStateType serverType, int serverTicks, int serverDuration, int serverHover, float serverGuard,
                            int serverNextCombo, int[] dashRemaining, int blockRemaining) {
        guard = serverGuard;
        hoverTicks = Math.max(hoverTicks, serverHover);
        for (int i = 0; i < dashReadyAt.length && i < dashRemaining.length; i++) {
            dashReadyAt[i] = Math.max(dashReadyAt[i], clientTicks + dashRemaining[i]);
        }
        blockAllowedAt = Math.max(blockAllowedAt, clientTicks + blockRemaining);

        // Stun-like states are imposed by the server: adopt them immediately (this cancels predictions).
        boolean imposed = serverType.isIncapacitated() || serverType == CombatStateType.BLOCK_STAGGER
                || serverType == CombatStateType.ENDLAG;
        if (imposed && type != serverType) {
            type = serverType;
            stateTicks = serverTicks;
            stateDuration = serverDuration;
            attack = null;
            m1BufferAge = -1;
            predictedSeq = -1;
            if (serverType.isIncapacitated()) nextComboIndex = 0;
        } else if (serverType == CombatStateType.IDLE && type.isIncapacitated()) {
            setType(CombatStateType.IDLE, -1);
        } else if (serverType == CombatStateType.IDLE && type == CombatStateType.IDLE) {
            nextComboIndex = serverNextCombo;
        }
    }
}
