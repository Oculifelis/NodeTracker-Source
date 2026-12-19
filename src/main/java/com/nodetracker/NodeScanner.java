package com.nodetracker;

import com.leclowndu93150.thaumaturge.api.items.GogglesAccess;
import com.leclowndu93150.thaumaturge.content.aura.node.BlockEntityNode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The original's RightClickEvent: using the Thaumometer, or right-clicking while wearing revealing goggles (the
 * original's Lens of Order and Entropy), logs the aura node looked at. Nodes have no hitbox, so the look ray is walked
 * block by block up to {@link #REACH}, stopping at the first solid block.
 */
final class NodeScanner {
    static final double REACH = 16.0;
    /** How far from a scanned node the blocks tagged as node tools are looked for. */
    static final int TOOL_RADIUS = 8;
    static final TagKey<Block> NODE_TOOLS = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("nodeatlas", "node_tools"));
    static final TagKey<Block> NODE_DRAINERS = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("nodeatlas", "node_drainers"));

    private NodeScanner() {
    }

    static void onUse(InteractionHand hand) {
        Minecraft mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }
        var registries = mc.level.registryAccess();
        boolean mainScans = NodeConfig.GOGGLE_SCAN.get() && GogglesAccess.wearsRevealingGear(player)
                || ScanItems.accepts(player.getItemInHand(InteractionHand.MAIN_HAND), registries);
        // One key press asks for the main hand first and then the off hand. It is one scan either way.
        boolean scans = hand == InteractionHand.MAIN_HAND ? mainScans
                : !mainScans && ScanItems.accepts(player.getItemInHand(hand), registries);
        if (!scans) {
            return;
        }
        Vec3 eye = player.getEyePosition();
        LookRay.find(eye, eye.add(player.getViewVector(1.0F).scale(REACH)),
                pos -> mc.level.getBlockEntity(pos) instanceof BlockEntityNode,
                pos -> mc.level.getBlockState(pos).isSolidRender(mc.level, pos)).ifPresent(pos -> {
            if (mc.level.getBlockEntity(pos) instanceof BlockEntityNode node) {
                log(node, pos);
            }
        });
    }

    private static void log(BlockEntityNode node, BlockPos pos) {
        Map<String, Integer> aspects = new LinkedHashMap<>();
        for (var entry : node.getAspects().sortedByAmount()) {
            entry.aspect().unwrapKey().ifPresent(k -> aspects.merge(k.location().toString(), entry.amount(), Integer::sum));
        }
        Minecraft mc = Minecraft.getInstance();
        var dim = mc.level.dimension().location();
        boolean known = NodeLog.has(dim, pos);
        // A drained node only updates an entry that is already there.
        if (aspects.isEmpty() && !known) {
            return;
        }
        var isDrainer = AtlasTags.blocks(NODE_DRAINERS, mc.level.registryAccess());
        var isTool = AtlasTags.blocks(NODE_TOOLS, mc.level.registryAccess());
        List<String> tools = new ArrayList<>();
        Component firstTool = null;
        Component firstDrainer = null;
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-TOOL_RADIUS, -TOOL_RADIUS, -TOOL_RADIUS),
                pos.offset(TOOL_RADIUS, TOOL_RADIUS, TOOL_RADIUS))) {
            BlockState state = mc.level.getBlockState(p);
            boolean drainer = isDrainer.test(state);
            if (!drainer && !isTool.test(state)) {
                continue;
            }
            if (drainer && firstDrainer == null) {
                firstDrainer = state.getBlock().getName();
            }
            String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
            if (!tools.contains(id)) {
                tools.add(id);
                if (firstTool == null) {
                    firstTool = state.getBlock().getName();
                }
            }
        }
        boolean saved = NodeLog.record(new TrackedNode(dim, pos.immutable(), node.getNodeType().getSerializedName(),
                Optional.ofNullable(node.getNodeModifier()).map(m -> m.getSerializedName()), aspects, System.currentTimeMillis(), List.copyOf(tools), firstDrainer != null));
        mc.player.displayClientMessage(!saved ? Component.translatable("nodeatlas.message.save_failed")
                : firstDrainer != null ? Component.translatable("nodeatlas.message.near_tool", pos.getX(), pos.getY(), pos.getZ(), firstDrainer)
                : firstTool != null ? Component.translatable("nodeatlas.message.near_tool", pos.getX(), pos.getY(), pos.getZ(), firstTool)
                : Component.translatable(known ? "nodeatlas.message.updated" : "nodeatlas.message.logged",
                pos.getX(), pos.getY(), pos.getZ()), true);
    }
}
