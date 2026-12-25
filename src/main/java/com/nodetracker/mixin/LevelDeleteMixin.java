package com.nodetracker.mixin;

import com.nodetracker.LegacyFiles;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A save deleted from the world list (or the demo world reset) takes its node log with it, as in the original. */
@Mixin(LevelStorageSource.LevelStorageAccess.class)
public class LevelDeleteMixin {
    @Inject(method = "deleteLevel", at = @At("RETURN"))
    private void nodeatlas$forgetNodes(CallbackInfo ci) {
        String name = ((LevelStorageSource.LevelStorageAccess) (Object) this).getLevelId();
        LegacyFiles.forgetWorld(Minecraft.getInstance().gameDirectory.toPath(), name);
    }
}
