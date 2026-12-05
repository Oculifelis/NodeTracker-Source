package com.nodetracker;

import com.leclowndu93150.thaumaturge.api.aspect.IAspect;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;

/**
 * The original's GuiMain: the scanned nodes of one dimension, ten to a page. The six primal icons along the top filter
 * the list to nodes holding that aspect; the column heads sort by distance or by a primal (most first). Each row can be
 * marked for the arrow or deleted. The bottom row cycles dimensions, clears the arrow and opens the config.
 */
final class NodeListScreen extends Screen {
    private static final List<String> PRIMALS = List.of("aer", "aqua", "ignis", "ordo", "perditio", "terra");
    private static final int WIDE = 416;
    private static final int ROWS = 10;
    private static final int ROW_H = 14;
    private static final int TOP = 56;

    private final List<TrackedNode> shown = new ArrayList<>();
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
        refresh();
        // Filters: all, then one per primal (icon drawn over the button).
        addRenderableWidget(Button.builder(Component.translatable("nodeatlas.screen.all"), b -> filter("all"))
                .bounds(width / 2 - 4 * 24, 8, 22, 22).build());
        for (int i = 0; i < PRIMALS.size(); i++) {
            String aspect = aspectId(PRIMALS.get(i));
            addRenderableWidget(Button.builder(Component.empty(), b -> filter(aspect)).bounds(width / 2 - 3 * 24 + i * 24, 8, 22, 22).build());
        }
        // Column heads that sort.
        addRenderableWidget(Button.builder(Component.translatable("nodeatlas.screen.distance"), b -> sort("distance"))
                .bounds(left, TOP - 16, 26, 12).build());
        for (int i = 0; i < PRIMALS.size(); i++) {
            String aspect = aspectId(PRIMALS.get(i));
            addRenderableWidget(Button.builder(Component.empty(), b -> sort(aspect)).bounds(primalX(i) - 2, top - 16, 22, 12).build());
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
        var player = Minecraft.getInstance().player;
        for (TrackedNode n : NodeLog.nodes()) {
            if (n.dimension().equals(dimension) && (filter.equals("all") || n.amount(filter) > 0)) {
                shown.add(n);
            }
        }
        Comparator<TrackedNode> byDistance = Comparator.comparingDouble(n -> player == null ? 0 : flatDistance(n));
        shown.sort(sort.equals("distance") ? byDistance : Comparator.<TrackedNode>comparingInt(n -> -n.amount(sort)).thenComparing(byDistance));
        scroll = Math.max(0, Math.min(scroll, shown.size() - rowCount));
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
        for (int i = 0; i < PRIMALS.size(); i++) {
            String aspect = aspectId(PRIMALS.get(i));
            icon(g, aspect, width / 2 - 3 * 24 + i * 24 + 3, 11, 16);
            icon(g, aspect, primalX(i) + 4, top - 16, 12);
            if (aspect.equals(filter)) {
                g.fill(width / 2 - 3 * 24 + i * 24, 31, width / 2 - 3 * 24 + i * 24 + 22, 32, 0xFFFFFFFF);
            }
        }
        if (filter.equals("all")) {
            g.fill(width / 2 - 4 * 24, 31, width / 2 - 4 * 24 + 22, 32, 0xFFFFFFFF);
        }
        int head = 0xFFAAAAAA;
        g.text(font, Component.translatable("nodeatlas.screen.position"), left + 28, TOP - 14, head, false);
        g.text(font, Component.translatable("nodeatlas.screen.type"), left + 100, TOP - 14, head, false);
        g.text(font, Component.translatable("nodeatlas.screen.other"), otherX(), top - 14, head, false);

        TrackedNode marked = NodeLog.marked();
        for (int r = 0; r < rowCount && scroll + r < shown.size(); r++) {
            TrackedNode n = shown.get(scroll + r);
            int y = top + r * rowHeight + 2;
            boolean isMarked = marked != null && marked.sameSpot(n.dimension(), n.pos());
            int colour = isMarked ? 0xFF55FFFF : 0xFFFFFFFF;
            g.text(font, String.valueOf((int) Math.round(flatDistance(n))), left + 2, y, colour, false);
            g.text(font, fit(n.pos().getX() + " " + n.pos().getY() + " " + n.pos().getZ(), 70), left + 28, y, colour, false);
            Component type = Component.translatable("nodeatlas.type." + n.type());
            if (n.modifier().isPresent()) {
                type = Component.translatable("nodeatlas.type_modified", Component.translatable("nodeatlas.modifier." + n.modifier().get()), type);
            }
            g.text(font, fit(type.getString(), 74), left + 100, y, n.tools().isEmpty() && !n.drainerNearby() ? colour : 0xFFFFAA00, false);
            for (int i = 0; i < PRIMALS.size(); i++) {
                int amount = n.amount(aspectId(PRIMALS.get(i)));
                if (amount > 0) {
                    g.text(font, String.valueOf(amount), primalX(i) + 4, y + (compact ? ROW_H : 0), colour, false);
                }
            }
            int ox = otherX();
            for (Map.Entry<String, Integer> e : n.aspects().entrySet()) {
                if (PRIMALS.stream().noneMatch(p -> aspectId(p).equals(e.getKey())) && ox < otherX() + 28) {
                    icon(g, e.getKey(), ox, y - 1 + (compact ? ROW_H : 0), 8);
                    ox += 9;
                }
            }
        }
        if (shown.isEmpty()) {
            Component hint = Component.translatable("nodeatlas.screen.empty");
            g.text(font, hint, (width - font.width(hint)) / 2, TOP + 20, 0xFFAAAAAA, false);
        }
        int by = top + rowCount * rowHeight + 8;
        String dim = dimension.getNamespace().equals("minecraft") ? dimension.getPath() : dimension.toString();
        dim = fit(dim, dimensionNextX() - left - 20);
        g.text(font, dim, (left + 16 + dimensionNextX() - font.width(dim)) / 2, by + 5, 0xFFFFFFFF, false);
        String count = shown.isEmpty() ? "0" : (scroll + 1) + "-" + Math.min(shown.size(), scroll + rowCount) + " / " + shown.size();
        g.text(font, count, width / 2 - font.width(count) / 2, by + 22, 0xFFAAAAAA, false);
    }

    private int primalX(int i) {
        return left + (compact ? 2 : 176) + i * 23;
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

    private static String aspectId(String primal) {
        return "thaumaturge:" + primal;
    }

    private double flatDistance(TrackedNode n) {
        var p = Minecraft.getInstance().player;
        if (p == null) {
            return 0;
        }
        double dx = n.pos().getX() + 0.5 - p.getX();
        double dz = n.pos().getZ() + 0.5 - p.getZ();
        return Math.sqrt(dx * dx + dz * dz);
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
