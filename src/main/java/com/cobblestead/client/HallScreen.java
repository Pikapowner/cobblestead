package com.cobblestead.client;

import com.cobblestead.DeliverAll;
import com.cobblestead.HallView;
import com.cobblestead.HallView.Kind;
import com.cobblestead.HallView.Line;
import com.cobblestead.Need;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

/** The Camp Hall's screen: what the next level needs, and what it brings. */
public final class HallScreen extends Screen {
    private static final ResourceLocation FRAME = ResourceLocation.withDefaultNamespace("textures/block/oak_planks.png");
    private static final int WIDTH = 236, BORDER = 5, PAD = 9, HEADER = 40, FOOTER = 26, ROW = 18, SECTION = 12;
    private static final int PAPER = 0xFFF1E6CB, SHADE = 0xFFE3D4B0, INK = 0xFF4A3722, FADED = 0xFF8A7352, GREEN = 0xFF4C8C2B, RED = 0xFFC8372D, TRACK = 0xFFD2C09A, WOOD = 0xFF9A7443, WOOD_LIT = 0xFFB28A54;

    /** A checklist line with what the client works out itself: its icons and how many the player carries. */
    private static final class Entry {
        final Line line;
        final List<ItemStack> icons;
        int carried;

        Entry(Line line) {
            this.line = line;
            this.icons = line.kind() != Kind.MILESTONE ? Need.icons(line.target(), line.kind() == Kind.BUILD)
                : List.of(line.icon().isEmpty() ? new ItemStack(Items.NETHER_STAR) : line.icon());
        }
    }

    /** Flat, in the colours of the screen. The page you're on is underlined and can't be pressed. */
    private static final class WoodButton extends Button {
        private final boolean selected;

        WoodButton(int x, int y, int width, String key, boolean selected, OnPress press) {
            super(x, y, width, 16, Component.translatable(key), press, DEFAULT_NARRATION);
            this.selected = selected;
            this.active = !selected;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
            var font = Minecraft.getInstance().font;
            if (!selected) g.fill(getX(), getY(), getX() + width, getY() + height, !active ? SHADE : isHoveredOrFocused() ? WOOD_LIT : WOOD);
            else g.fill(getX() + 4, getY() + height - 2, getX() + width - 4, getY() + height, WOOD);
            int color = selected ? INK : active ? 0xFFFFF8E6 : FADED;
            g.drawString(font, getMessage(), getX() + (width - font.width(getMessage())) / 2, getY() + 4, color, false);
        }
    }

    private HallView view;
    private List<Entry> entries = List.of();
    private boolean rewards;
    private double scroll;
    private int left, top, bottom;
    private Button handIn;

    private HallScreen(HallView view) {
        super(Component.empty());
        this.view = view;
    }

    /** Opens the screen, or refreshes it when it's already open. */
    public static void show(HallView view) {
        Minecraft game = Minecraft.getInstance();
        if (game.screen instanceof HallScreen open && open.view.hall().equals(view.hall())) {
            boolean levelled = open.view.level() != view.level();
            open.view = view;
            if (levelled) open.scroll = 0;
            open.rebuildWidgets();
        } else {
            game.setScreen(new HallScreen(view));
        }
    }

    @Override
    protected void init() {
        entries = view.next().map(goal -> goal.lines().stream().map(Entry::new).toList()).orElse(List.of());
        if (view.next().isEmpty()) rewards = false;
        // As tall as the longer page, so switching pages doesn't move anything
        int wanted = HEADER + footer() + Math.max(tasksHeight(), rewardsHeight()) + 2 * BORDER;
        int panel = Math.min(wanted, height - 8);
        left = (width - WIDTH) / 2;
        top = (height - panel) / 2;
        bottom = top + panel;
        scroll = Mth.clamp(scroll, 0, maxScroll());
        handIn = null;
        if (view.next().isEmpty()) return;
        int y = bottom - BORDER - 21, x = left + BORDER + PAD - 2;
        addRenderableWidget(new WoodButton(x, y, 46, "cobblestead.screen.tasks", !rewards, b -> page(false)));
        addRenderableWidget(new WoodButton(x + 48, y, 54, "cobblestead.screen.rewards", rewards, b -> page(true)));
        if (view.next().get().lines().stream().anyMatch(line -> line.kind() == Kind.DELIVER && !line.done())) {
            handIn = addRenderableWidget(new WoodButton(left + WIDTH - BORDER - PAD - 96, y, 98, "cobblestead.screen.hand_in", false,
                b -> PacketDistributor.sendToServer(new DeliverAll(view.hall()))));
        }
        tick();
    }

    private void page(boolean rewards) {
        this.rewards = rewards;
        scroll = 0;
        rebuildWidgets();
    }

    /** What the player carries can change while the screen is open. */
    @Override
    public void tick() {
        boolean any = false;
        for (Entry entry : entries) {
            if (entry.line.kind() != Kind.DELIVER) continue;
            entry.carried = 0;
            for (ItemStack icon : entry.icons) entry.carried += minecraft.player.getInventory().countItem(icon.getItem());
            any |= !entry.line.done() && entry.carried > 0;
        }
        if (handIn != null && (handIn.active != any || handIn.getTooltip() == null)) {
            handIn.active = any;
            handIn.setTooltip(Tooltip.create(Component.translatable(any ? "cobblestead.screen.hand_in.tip" : "cobblestead.screen.hand_in.none")));
        }
    }

    private int textWidth() {
        return WIDTH - 2 * (BORDER + PAD);
    }

    private int tasksHeight() {
        if (entries.isEmpty()) return 30;
        return entries.size() * ROW + (int) entries.stream().map(e -> e.line.kind()).distinct().count() * SECTION;
    }

    private int rewardsHeight() {
        return view.next().map(goal -> goal.opens().map(this::blockHeight).orElse(0) + goal.improves().map(this::blockHeight).orElse(0)).orElse(0);
    }

    private int blockHeight(Component text) {
        return SECTION + font.split(text, textWidth()).size() * 10 + 6;
    }

    /** No buttons at the last level. */
    private int footer() {
        return view.next().isPresent() ? FOOTER : 0;
    }

    private int bodyTop() {
        return top + BORDER + HEADER;
    }

    private int bodyBottom() {
        return bottom - BORDER - footer();
    }

    private int maxScroll() {
        return Math.max(0, (rewards ? rewardsHeight() : tasksHeight()) - (bodyBottom() - bodyTop()));
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        scroll = Mth.clamp(scroll - dy * 12, 0, maxScroll());
        return true;
    }

    /** The inventory key closes it, as for any other block. */
    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (super.keyPressed(key, scan, modifiers)) return true;
        if (!minecraft.options.keyInventory.matches(key, scan)) return false;
        onClose();
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.renderBackground(g, mouseX, mouseY, delta);
        int right = left + WIDTH;
        g.blit(FRAME, left, top, 0, 0, WIDTH, bottom - top, 16, 16);
        g.fill(left + BORDER, top + BORDER, right - BORDER, bottom - BORDER, PAPER);
        g.fill(left + BORDER, top + BORDER, right - BORDER, bodyTop() - 4, SHADE);
        header(g);
        g.enableScissor(left + BORDER, bodyTop(), right - BORDER, bodyBottom());
        int y = bodyTop() - (int) scroll;
        if (rewards) rewards(g, view.next().get(), y);
        else tasks(g, y);
        g.disableScissor();
        if (view.next().isEmpty()) {
            int line = bodyTop() + 6;
            for (FormattedCharSequence text : font.split(Component.translatable("cobblestead.max"), textWidth())) {
                g.drawString(font, text, left + (WIDTH - font.width(text)) / 2, line, GREEN, false);
                line += 10;
            }
        }
        int hidden = maxScroll();
        if (hidden > 0) {
            int area = bodyBottom() - bodyTop(), size = Math.max(12, area * area / (area + hidden)), at = bodyTop() + (int) ((area - size) * scroll / hidden);
            g.fill(right - BORDER - 4, bodyTop(), right - BORDER - 2, bodyBottom(), TRACK);
            g.fill(right - BORDER - 4, at, right - BORDER - 2, at + size, FADED);
        }
    }

    private void header(GuiGraphics g) {
        int x = left + BORDER + PAD, y = top + BORDER + 5;
        g.drawString(font, Component.translatable("cobblestead.title", view.level(), view.name()), x, y, INK, false);
        if (view.next().isPresent()) {
            g.drawString(font, Component.translatable("cobblestead.screen.next", view.next().get().level(), view.next().get().name()), x, y + 11, FADED, false);
        }
        // One segment per level: green when reached, red for the one in progress
        int levels = Math.min(view.lastLevel(), 20), w = (textWidth() - (levels - 1) * 2) / levels;
        for (int i = 0; i < levels; i++) {
            int from = x + i * (w + 2), fill = i < view.level() ? w : i == view.level() ? (int) (w * progress()) : 0;
            g.fill(from, y + 23, from + w, y + 27, TRACK);
            g.fill(from, y + 23, from + fill, y + 27, i < view.level() ? GREEN : RED);
        }
    }

    /** How far the next level is: every line weighs the same. */
    private double progress() {
        return entries.stream().mapToDouble(e -> (double) Math.min(e.line.have(), e.line.need()) / e.line.need()).average().orElse(0);
    }

    private void tasks(GuiGraphics g, int y) {
        int x = left + BORDER + PAD, right = left + WIDTH - BORDER - PAD;
        Kind section = null;
        for (Entry entry : entries) {
            Line line = entry.line;
            if (line.kind() != section) {
                section = line.kind();
                g.drawString(font, title(section), x, y + 2, FADED, false);
                y += SECTION;
            }
            if (!entry.icons.isEmpty()) g.renderItem(entry.icons.get((int) (Util.getMillis() / 1000 % entry.icons.size())), x, y + 1);
            String count = line.done() ? "✔" : line.kind() == Kind.MILESTONE ? "" : line.have() + "/" + line.need();
            int countWidth = font.width(count);
            g.drawString(font, count, right - countWidth, y + (line.kind() == Kind.MILESTONE ? 5 : 2), line.done() ? GREEN : INK, false);
            int extra = line.done() ? 0 : Math.min(entry.carried, line.need() - line.have());
            if (extra > 0) {
                String more = "+" + extra;
                countWidth += font.width(more) + 4;
                g.drawString(font, more, right - countWidth, y + 2, GREEN, false);
            }
            String text = font.plainSubstrByWidth(line.text().getString(), right - x - 26 - countWidth);
            if (line.kind() == Kind.MILESTONE) {
                g.drawString(font, text, x + 22, y + 5, line.done() ? GREEN : INK, false);
            } else {
                g.drawString(font, text, x + 22, y + 2, line.done() ? GREEN : INK, false);
                int from = x + 22, width = right - from;
                g.fill(from, y + 13, right, y + 15, TRACK);
                g.fill(from, y + 13, from + (int) ((long) width * line.have() / line.need()), y + 15, line.done() ? GREEN : RED);
            }
            y += ROW;
        }
    }

    private void rewards(GuiGraphics g, HallView.Goal goal, int y) {
        if (goal.opens().isPresent()) y = block(g, "cobblestead.screen.jobs", goal.opens().get(), y);
        if (goal.improves().isPresent()) block(g, "cobblestead.screen.loot", goal.improves().get(), y);
    }

    private int block(GuiGraphics g, String title, Component text, int y) {
        int x = left + BORDER + PAD;
        g.drawString(font, Component.translatable(title), x, y + 2, FADED, false);
        y += SECTION;
        for (FormattedCharSequence line : font.split(text, textWidth())) {
            g.drawString(font, line, x, y + 1, INK, false);
            y += 10;
        }
        return y + 6;
    }

    private static Component title(Kind kind) {
        return Component.translatable("cobblestead.screen." + kind.name().toLowerCase(java.util.Locale.ROOT));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        if (rewards || mouseY < bodyTop() || mouseY >= bodyBottom() || mouseX < left + BORDER || mouseX >= left + WIDTH - BORDER) return;
        int y = bodyTop() - (int) scroll;
        Kind section = null;
        for (Entry entry : entries) {
            if (entry.line.kind() != section) {
                section = entry.line.kind();
                y += SECTION;
            }
            if (mouseY >= y && mouseY < y + ROW) {
                List<Component> tip = new ArrayList<>();
                tip.add(entry.line.text());
                tip.add(Component.translatable("cobblestead.screen." + section.name().toLowerCase(java.util.Locale.ROOT) + ".tip").withStyle(net.minecraft.ChatFormatting.GRAY));
                if (section == Kind.DELIVER) tip.add(Component.translatable("cobblestead.screen.carried", entry.carried).withStyle(net.minecraft.ChatFormatting.GRAY));
                g.renderComponentTooltip(font, tip, mouseX, mouseY);
                return;
            }
            y += ROW;
        }
    }
}
