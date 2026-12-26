package dev.bgblades.client.fx;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * 0.151: what Null's domain takes away is gone (combat/VoidBlocks, on the server), but in the film those inside still see it behind him (the user's wish):
 * this client writes down what stood there as the move begins, puts it back in its own world while the picture is black, and takes it away again
 * once the ink of the film covers everything. Nobody else sees it and the server knows nothing of it.
 */
final class VoidGhosts {
    private record Was(BlockPos pos, BlockState state, CompoundTag tag) {}

    private record Shown(Was was, BlockState now) {}

    private final ClientLevel level;
    private final List<Was> before = new ArrayList<>();
    private final List<Shown> shown = new ArrayList<>();

    VoidGhosts(ClientLevel level, Vec3 middle, double radius) {
        this.level = level;
        int reach = Mth.ceil(radius) + 2, cx = Mth.floor(middle.x), cz = Mth.floor(middle.z), floor = Mth.floor(middle.y + 0.01);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = cx - reach; x <= cx + reach; x++) for (int z = cz - reach; z <= cz + reach; z++) for (int y = floor - 1; y <= floor + reach; y++) {
            double dx = x + 0.5 - middle.x, dy = y + 0.5 - middle.y, dz = z + 0.5 - middle.z;
            if (dx * dx + dy * dy + dz * dz > reach * reach) continue;
            BlockState s = level.getBlockState(p.set(x, y, z));
            if (s.isAir()) continue;
            BlockEntity b = s.hasBlockEntity() ? level.getBlockEntity(p) : null;
            before.add(new Was(p.immutable(), s, b == null ? null : b.saveWithFullMetadata()));
        }
    }

    /** Back into the picture, all that the server has taken away by now; not what would stand between the camera and him. */
    void show(Predicate<BlockPos> inTheWay) {
        for (Was w : before) {
            BlockState now = level.getBlockState(w.pos);
            if (now == w.state || !now.isAir() && !now.is(Blocks.BARRIER) || inTheWay.test(w.pos)) continue;
            put(w.pos, w.state);
            if (w.tag != null) {
                BlockEntity b = level.getBlockEntity(w.pos);
                if (b != null) b.load(w.tag);
            }
            shown.add(new Shown(w, now));
        }
    }

    /** As the server has it. */
    void hide() {
        for (Shown s : shown) if (level.getBlockState(s.was.pos) == s.was.state) put(s.was.pos, s.now);
        shown.clear();
    }

    /** Drawn anew, and no word to the blocks beside it. */
    private void put(BlockPos p, BlockState s) {
        level.setBlock(p, s, 2 | 16);
    }

    int count() {
        return shown.size();
    }
}
