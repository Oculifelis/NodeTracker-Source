package com.nodetracker;

import com.leclowndu93150.thaumaturge.api.aspect.IAspect;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;

/**
 * The original's GuiMain: the scanned nodes of one dimension, ten to a page. The primal icons along the top (the six base
 * primals, then any primal a datapack adds) filter the list to nodes holding that aspect; the column heads sort by
 * distance or by a primal (most first). Each row can be
 * marked for the arrow or deleted. The bottom row cycles dimensions, clears the arrow and opens the config.
 */
final class NodeListScreen extends Screen {
    private static final int WIDE = 416;
    private static final int ROWS = 10;
    private static final int ROW_H = 14;
    private static final int TOP = 56;

    private final List<TrackedNode> shown = new ArrayList<>();
    private final Map<TrackedNode, Double> distances = new IdentityHashMap<>();
    private List<String> primals = AtlasView.BASE_PRIMALS;
    private Identifier seenFrom;
    private double seenX;
    private double seenZ;
    private boolean dimensionHasNodes;
    private Identifier dimension;
    private String filter = "all";
    private String sort = "distance";
    private int scroll;
    private int left;
    private int tableWidth;
    private boolean compact;
    private int top;
    private int rowHeight;
    private int rowCount;

    NodeListScreen() {
        super(Component.translatable("nodeatlas.screen.title"));
        var level = Minecraft.getInstance().level;
        dimension = level == null ? Identifier.withDefaultNamespace("overworld") : level.dimension().identifier();
    }

    @Override
    protected void init() {
        tableWidth = Math.min(width, WIDE);
        left = (width - tableWidth) / 2;
        compact = tableWidth < WIDE;
        top = compact ? TOP + 16 : TOP;
        rowHeight = compact ? ROW_H * 2 : ROW_H;
        rowCount = Math.max(1, Math.min(ROWS, (height - top - 40) / rowHeight));
        primals = registeredPrimals();
        refresh();
        // Filters: all, then one per primal (icon drawn over the button).
        addRenderableWidget(Button.builder(Component.translatable("nodeatlas.screen.all"), b -> filter("all"))
                .bounds(filterX(-1), 8, 22, 22).build());
        for (int i = 0; i < primals.size(); i++) {
            String aspect = primals.get(i);
            addRenderableWidget(Button.builder(Component.empty(), b -> filter(aspect)).bounds(filterX(i), 8, 22, 22).build());
        }
        // Column heads that sort.
        addRenderableWidget(Button.builder(Component.translatable("nodeatlas.screen.distance"), b -> sort("distance"))
                .bounds(left, TOP - 16, 26, 12).build());
        for (int i = 0; i < primals.size(); i++) {
            String aspect = primals.get(i);
            addRenderableWidget(Button.builder(Component.empty(), b -> sort(aspect)).bounds(primalX(i) - 2, top - 16, step() - 1, 12).build());
        }
        // Rows.
        for (int r = 0; r < rowCount && scroll + r < shown.size(); r++) {
            TrackedNode node = shown.get(scroll + r);
            int y = top + r * rowHeight;
            addRenderableWidget(Button.builder(Component.translatable("nodeatlas.screen.mark"), b -> {
                NodeLog.mark(node);
                onClose();
            }).bounds(left + tableWidth - 60, y, 32, 12).build());
            addRenderableWidget(Button.builder(Component.translatable("nodeatlas.screen.delete"), b -> {
                if (!NodeLog.tryRemove(node)) {
                    minecraft.gui.setOverlayMessage(Component.translatable("nodeatlas.message.save_failed"), false);
                }
                rebuildWidgets();
            }).bounds(left + tableWidth - 26, y, 26, 12).build());
        }
        // Bottom: dimension, paging, clear arrow, config.
        int by = top + rowCount * rowHeight + 8;
        addRenderableWidget(Button.builder(Component.literal("<"), b -> cycleDimension(-1)).bounds(left, by, 16, 18).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> cycleDimension(1)).bounds(dimensionNextX(), by, 16, 18).build());
        addRenderableWidget(Button.builder(Component.literal("▲"), b -> page(-1)).bounds(pageX(), by, 18, 18).build());
        addRenderableWidget(Button.builder(Component.literal("▼"), b -> page(1)).bounds(pageX() + 22, by, 18, 18).build());
        addRenderableWidget(Button.builder(Component.translatable("nodeatlas.screen.clear_arrow"), b -> {
            NodeLog.mark(null);
            onClose();
        }).bounds(left + tableWidth - 150, by, 74, 18).build());
        addRenderableWidget(Button.builder(Component.translatable("nodeatlas.screen.config"), b ->
                minecraft.setScreen(new ConfigurationScreen(NodeTracker.container, this))).bounds(left + tableWidth - 72, by, 72, 18).build());
    }

    private void refresh() {
        shown.clear();
        distances.clear();
        dimensionHasNodes = false;
        var player = Minecraft.getInstance().player;
        seenFrom = player == null ? null : player.level().dimension().identifier();
        seenX = player == null ? 0 : player.getX();
        seenZ = player == null ? 0 : player.getZ();
        for (TrackedNode n : NodeLog.nodes()) {
            if (n.dimension().equals(dimension)) {
                dimensionHasNodes = true;
                if (filter.equals("all") || n.amount(filter) > 0) {
                    shown.add(n);
                    distances.put(n, AtlasView.flatDistance(n.dimension(), n.pos(), seenFrom, seenX, seenZ));
                }
            }
        }
        // One distance per rebuild, so the numbers shown always match the order.
        shown.sort(AtlasView.order(sort, distances::get));
        scroll = Math.max(0, Math.min(scroll, shown.size() - rowCount));
    }

    @Override
    public void tick() {
        super.tick();
        var player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        double dx = player.getX() - seenX;
        double dz = player.getZ() - seenZ;
        if (!player.level().dimension().identifier().equals(seenFrom) || dx * dx + dz * dz >= 4) {
            rebuildWidgets();
        }
    }

    private List<String> registeredPrimals() {
        var level = Minecraft.getInstance().level;
        List<String> found = new ArrayList<>();
        if (level != null) {
            level.registryAccess().lookup(IAspect.REGISTRY_KEY).ifPresent(r -> r.entrySet().forEach(e -> {
                if (e.getValue().isPrimal()) {
                    found.add(e.getKey().identifier().toString());
                }
            }));
        }
        return AtlasView.primals(found);
    }

    private void filter(String aspect) {
        filter = aspect;
        sort = "distance";
        scroll = 0;
        rebuildWidgets();
    }

    private void sort(String key) {
        sort = key;
        scroll = 0;
        rebuildWidgets();
    }

    private void page(int dir) {
        scroll = Math.max(0, Math.min(scroll + dir, shown.size() - rowCount));
        rebuildWidgets();
    }

    private void cycleDimension(int dir) {
        LinkedHashSet<Identifier> dims = new LinkedHashSet<>();
        var level = Minecraft.getInstance().level;
        if (level != null) {
            dims.add(level.dimension().identifier());
        }
        NodeLog.nodes().forEach(n -> dims.add(n.dimension()));
        List<Identifier> list = new ArrayList<>(dims);
        list.sort(Comparator.comparing(Identifier::toString));
        int i = Math.max(0, list.indexOf(dimension));
        dimension = list.get(Math.floorMod(i + dir, list.size()));
        scroll = 0;
        rebuildWidgets();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0) {
            page(scrollY > 0 ? -1 : 1);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (NodeTracker.NODE_LIST.matches(event)) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        int headIcon = Math.min(12, step() - 3);
        for (int i = 0; i < primals.size(); i++) {
            String aspect = primals.get(i);
            icon(g, aspect, filterX(i) + 3, 11, 16);
            icon(g, aspect, primalX(i) - 2 + (step() - 1 - headIcon) / 2, top - 16 + (12 - headIcon) / 2, headIcon);
            if (aspect.equals(filter)) {
                g.fill(filterX(i), 31, filterX(i) + 22, 32, 0xFFFFFFFF);
            }
        }
        if (filter.equals("all")) {
            g.fill(filterX(-1), 31, filterX(-1) + 22, 32, 0xFFFFFFFF);
        }
        int head = 0xFFAAAAAA;
        g.text(font, Component.translatable("nodeatlas.screen.position"), left + 28, TOP - 14, head, false);
        g.text(font, Component.translatable("nodeatlas.screen.type"), left + 100, TOP - 14, head, false);
        g.text(font, Component.translatable("nodeatlas.screen.other"), otherX(), top - 14, head, false);

        TrackedNode marked = NodeLog.marked();
        TrackedNode hovered = null;
        TrackedNode hoveredType = null;
        for (int r = 0; r < rowCount && scroll + r < shown.size(); r++) {
            TrackedNode n = shown.get(scroll + r);
            int y = top + r * rowHeight + 2;
            boolean isMarked = marked != null && marked.sameSpot(n.dimension(), n.pos());
            int colour = isMarked ? 0xFF55FFFF : 0xFFFFFFFF;
            g.text(font, AtlasView.distanceText(distance(n)), left + 2, y, colour, false);
            g.text(font, fit(n.pos().getX() + " " + n.pos().getY() + " " + n.pos().getZ(), 70), left + 28, y, colour, false);
            if (mouseX >= left && mouseX < left + 98 && mouseY >= y - 2 && mouseY < y - 2 + ROW_H) {
                hovered = n;
            }
            boolean inRow = mouseY >= y - 2 && mouseY < y - 2 + rowHeight;
            if (inRow && (mouseX >= left + 100 && mouseX < left + 174 || mouseX >= otherX() && mouseX < otherX() + 30)) {
                hoveredType = n;
            }
            Component type = Component.translatable("nodeatlas.type." + n.type());
            if (n.modifier().isPresent()) {
                type = Component.translatable("nodeatlas.type_modified", Component.translatable("nodeatlas.modifier." + n.modifier().get()), type);
            }
            g.text(font, fit(type.getString(), 74), left + 100, y, n.tools().isEmpty() && !n.drainerNearby() ? colour : 0xFFFFAA00, false);
            for (int i = 0; i < primals.size(); i++) {
                int amount = n.amount(primals.get(i));
                if (amount > 0) {
                    g.text(font, String.valueOf(amount), primalX(i) + (step() >= 23 ? 4 : 1), y + (compact ? ROW_H : 0), colour, false);
                }
            }
            int ox = otherX();
            for (Map.Entry<String, Integer> e : n.aspects().entrySet()) {
                if (!primals.contains(e.getKey()) && ox < otherX() + 28) {
                    icon(g, e.getKey(), ox, y - 1 + (compact ? ROW_H : 0), 8);
                    ox += 9;
                }
            }
        }
        if (shown.isEmpty()) {
            Component hint = emptyHint();
            g.text(font, hint, (width - font.width(hint)) / 2, TOP + 20, 0xFFAAAAAA, false);
        }
        int by = top + rowCount * rowHeight + 8;
        String dim = dimension.getNamespace().equals("minecraft") ? dimension.getPath() : dimension.toString();
        dim = fit(dim, dimensionNextX() - left - 20);
        g.text(font, dim, (left + 16 + dimensionNextX() - font.width(dim)) / 2, by + 5, 0xFFFFFFFF, false);
        String count = shown.isEmpty() ? "0" : (scroll + 1) + "-" + Math.min(shown.size(), scroll + rowCount) + " / " + shown.size();
        g.text(font, count, width / 2 - font.width(count) / 2, by + 22, 0xFFAAAAAA, false);
        if (hovered != null) {
            g.setTooltipForNextFrame(font, where(hovered), java.util.Optional.empty(), mouseX, mouseY);
        } else if (hoveredType != null) {
            g.setTooltipForNextFrame(font, details(hoveredType), java.util.Optional.empty(), mouseX, mouseY);
        }
    }

    /**
     * The full position and distance of a row, and when it was last scanned (the original's distance tooltip), shown
     * when its position or distance is hovered.
     */
    private List<Component> where(TrackedNode n) {
        double d = distance(n);
        BlockPos p = n.pos();
        Component place = Double.isNaN(d) ? Component.translatable("nodeatlas.screen.where_other", p.getX(), p.getY(), p.getZ())
                : Component.translatable("nodeatlas.screen.where", p.getX(), p.getY(), p.getZ(), Math.round(d));
        String time = AtlasView.scannedAt(n.seen(), java.time.ZoneId.systemDefault(), java.util.Locale.getDefault());
        return List.of(place, Component.translatable("nodeatlas.screen.last_scanned", time).withStyle(ChatFormatting.GRAY));
    }

    /** The original's type tooltip: every compound aspect with its amount, the node type and its state. */
    private List<Component> details(TrackedNode n) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("nodeatlas.screen.compounds").withStyle(ChatFormatting.DARK_GREEN));
        Map<String, Integer> compounds = AtlasView.compounds(n.aspects(), primals);
        if (compounds.isEmpty()) {
            lines.add(Component.translatable("nodeatlas.screen.none"));
        }
        compounds.forEach((aspect, amount) -> {
            String fallback = aspect.substring(aspect.indexOf(':') + 1);
            lines.add(Component.translatable("nodeatlas.screen.aspect_amount",
                    Component.translatableWithFallback(AtlasView.aspectKey(aspect), fallback), amount));
        });
        lines.add(Component.translatable("nodeatlas.screen.type_line", Component.translatable("nodeatlas.type." + n.type()))
                .withStyle(ChatFormatting.DARK_GREEN));
        n.modifier().ifPresent(m -> lines.add(Component.translatable("nodeatlas.screen.state_line",
                Component.translatable("nodeatlas.modifier." + m)).withStyle(ChatFormatting.DARK_RED)));
        return lines;
    }

    private Component emptyHint() {
        var level = Minecraft.getInstance().level;
        var scanner = level == null ? java.util.Optional.<net.minecraft.world.item.Item>empty() : ScanItems.firstScanner(level.registryAccess());
        String key = AtlasView.emptyKey(dimensionHasNodes, scanner.isPresent(), NodeConfig.GOGGLE_SCAN.get());
        return scanner.isPresent() && key.equals("nodeatlas.screen.empty")
                ? Component.translatable(key, scanner.get().getDefaultInstance().getHoverName()) : Component.translatable(key);
    }

    private double distance(TrackedNode n) {
        Double d = distances.get(n);
        return d == null ? Double.NaN : d;
    }

    private int filterX(int i) {
        int extra = Math.max(0, primals.size() - AtlasView.BASE_PRIMALS.size());
        return width / 2 - 3 * 24 - extra * 12 + i * 24;
    }

    private int step() {
        return AtlasView.columnStep(primals.size(), otherX() - (left + (compact ? 2 : 176)) - 4);
    }

    private int primalX(int i) {
        return left + (compact ? 2 : 176) + i * step();
    }

    private int otherX() {
        return left + (compact ? 148 : 318);
    }

    private int pageX() {
        return Math.min(width / 2 - 20, left + tableWidth - 194);
    }

    private int dimensionNextX() {
        return Math.min(left + 124, pageX() - 18);
    }

    /** Draws an aspect's own Thaumaturge icon (32x32 texture) at the given size, if the aspect is known here. */
    private static void icon(GuiGraphicsExtractor g, String aspect, int x, int y, int size) {
        var level = Minecraft.getInstance().level;
        Identifier id = Identifier.tryParse(aspect);
        if (level == null || id == null) {
            return;
        }
        level.registryAccess().lookup(IAspect.REGISTRY_KEY).flatMap(r -> r.getOptional(id)).ifPresent(a ->
                g.blit(RenderPipelines.GUI_TEXTURED, a.texture(), x, y, 0f, 0f, size, size, 32, 32, 32, 32));
    }

    /** Cuts text that would run into the next column, marking the cut with a dot. */
    private String fit(String text, int width) {
        return font.width(text) <= width ? text : font.plainSubstrByWidth(text, width - font.width(".")) + ".";
    }
}
