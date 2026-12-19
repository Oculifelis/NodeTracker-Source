package com.nodetracker.mixin;

import com.nodetracker.AtlasTags;
import net.minecraft.client.multiplayer.TagCollector;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagNetworkSerialization;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Notes which Node Atlas tags the server sent, at login and after a data pack reload. */
@Mixin(TagCollector.class)
abstract class TagCollectorMixin {
    @Inject(method = "append", at = @At("HEAD"))
    private void nodeatlas$noteTags(ResourceKey<? extends Registry<?>> registry, TagNetworkSerialization.NetworkPayload payload, CallbackInfo ci) {
        AtlasTags.received(registry, ((NetworkPayloadAccessor) (Object) payload).nodeatlas$tags().keySet());
    }
}
