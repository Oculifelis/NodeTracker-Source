package com.nodetracker;

import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;

/** Walks every block a look ray crosses, in order. */
final class LookRay {
    private LookRay() {
    }

    /** The first wanted block, or empty when a blocking one comes first or the ray ends. */
    static Optional<BlockPos> find(Vec3 from, Vec3 to, Predicate<BlockPos> wanted, Predicate<BlockPos> blocking) {
        return BlockGetter.<Optional<BlockPos>, Void>traverseBlocks(from, to, null, (context, pos) -> {
            if (wanted.test(pos)) {
                return Optional.of(pos.immutable());
            }
            return blocking.test(pos) ? Optional.empty() : null;
        }, context -> Optional.empty());
    }
}
