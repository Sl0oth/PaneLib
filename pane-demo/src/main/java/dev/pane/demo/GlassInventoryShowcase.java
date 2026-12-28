package dev.pane.demo;

import dev.pane.ui.*;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The full player inventory made of liquid glass over the running world: armor and offhand beside
 * the live player model, a 2x2 crafting grid, 27 storage slots and the hotbar. The world is captured
 * beneath the screen, so the slab and every glass slot bend the real terrain. It rises in on a
 * spring, hovered slots swell, and Escape breaks it into voxels.
 *
 * <p>Motion reads its time from the screen value {@code clock} (milliseconds) when one is set, so a
 * capture can step it one fixed frame at a time; otherwise it runs on the real clock.</p>
 */
public final class GlassInventoryShowcase {
    private static final int INK = 0xFFFBF7EE, MUTED = 0xC8EDE6D8, GOLD = 0xFFF4C766;
    private static final String FONT = ExampleFonts.FAMILY;
    private static final float CELL = 56, STEP = 63, PAD = 26, R = 26, TOP = 62;
    private static final float PW = PAD * 2 + 8 * STEP + CELL, BLOCK = 3 * STEP + CELL, STORE = TOP + BLOCK + 22;
    private static final float HOT = STORE + 3 * STEP + 18, PH = HOT + CELL + 24, CX = PW - PAD - (2 * STEP - 7) - 124, GRID = TOP + 22;
    /** The player's stage (offhand in its corner), the model inside it, and the card describing the selected item. */
    private static final UiRect WELL = new UiRect(PAD + STEP, TOP, CX - 14 - PAD - STEP, BLOCK),
        PLAYER = new UiRect(WELL.x() + 14, TOP + 8, WELL.width() - 96, BLOCK - 46), CARD = new UiRect(CX, TOP + BLOCK - 82, PW - PAD - CX, 82);
    static final int RISE_MS = 1350, STORAGE = 10, HOTBAR = 37;
    private static final UiTimeline SPRING = UiTimeline.starting(0).to(1, 1000, UiEasing.SPRING);
    // A strong, deep rim so the terrain visibly bends at the edges; a light body blur keeps it glass, not frost.
    private static final UiGlass SLAB = new UiGlass(64, 110, 1.5F, 0x5C120E0C, .9F, 1, 0x66000000);
    private static final UiGlass LENS = new UiGlass(12, 16, 1.4F, 0x1CFFFFFF, .5F, .85F, 0);
    private static final UiGlass RECESS = new UiGlass(10, 22, 4, 0x38000000, .4F, .55F, 0);
    private record Entry(ItemStack stack, String name, String note) {
        int count() { return stack.getCount(); }
    }
    private record Slot(float x, float y, float size, Entry entry) {
        UiRect at(float scale) { float s = size * scale; return new UiRect(x + (size - s) / 2, y + (size - s) / 2, s, s); }
    }
    private static Entry e(Item item, int count, String name, String note) { return new Entry(new ItemStack(item, count), name, note); }
    /** Indices: 0-3 armor, 4 offhand, 5-8 crafting, 9 result, {@link #STORAGE} storage (row by row), {@link #HOTBAR} hotbar. */
    private static final List<Slot> SLOTS = layout(
        e(Items.DIAMOND_HELMET, 1, "Diamond Helmet", "+3 armor"), e(Items.DIAMOND_CHESTPLATE, 1, "Diamond Chestplate", "+8 armor"),
        e(Items.DIAMOND_LEGGINGS, 1, "Diamond Leggings", "+6 armor"), e(Items.DIAMOND_BOOTS, 1, "Diamond Boots", "+3 armor"),
        e(Items.TOTEM_OF_UNDYING, 1, "Totem of Undying", "Cheats death once"),
        e(Items.COAL, 1, "Coal", "Fuel, and half a torch"), null, e(Items.STICK, 1, "Stick", "The other half"), null,
        e(Items.TORCH, 4, "Torch", "Coal over a stick makes four"),
        // Storage, three rows of nine.
        e(Items.IRON_INGOT, 41, "Iron Ingot", "Smelted from raw iron"), e(Items.GOLD_INGOT, 17, "Gold Ingot", "Piglins love it"),
        e(Items.DIAMOND, 12, "Diamond", "Found deep below"), e(Items.EMERALD, 30, "Emerald", "Villagers trade for these"), null,
        e(Items.REDSTONE, 64, "Redstone Dust", "Carries a signal"), e(Items.LAPIS_LAZULI, 33, "Lapis Lazuli", "Pays for enchanting"), null,
        e(Items.AMETHYST_SHARD, 24, "Amethyst Shard", "Crafts a spyglass"),
        e(Items.ARROW, 64, "Arrow", "Ammo for the bow"), null, e(Items.ENDER_PEARL, 16, "Ender Pearl", "Teleports where it lands"),
        e(Items.GOLDEN_APPLE, 3, "Golden Apple", "Regeneration II"), e(Items.BREAD, 9, "Bread", "Restores 5 hunger"), null,
        e(Items.STRING, 14, "String", "Bows and fishing rods"), e(Items.BONE, 7, "Bone", "Grind it into bone meal"), e(Items.GUNPOWDER, 5, "Gunpowder", "Dropped by creepers"),
        null, e(Items.SPYGLASS, 1, "Spyglass", "Zoom in on far-off things"), e(Items.ENDER_EYE, 2, "Eye of Ender", "Points to the stronghold"), null,
        e(Items.BLAZE_ROD, 6, "Blaze Rod", "Fuels a brewing stand"), e(Items.EXPERIENCE_BOTTLE, 8, "Bottle o' Enchanting", "Bursts into experience"),
        null, e(Items.BOOK, 3, "Book", "Ready for an enchantment"), e(Items.NAME_TAG, 1, "Name Tag", "Names a mob for good"),
        // Hotbar.
        e(Items.DIAMOND_SWORD, 1, "Diamond Sword", "7 attack damage"), e(Items.DIAMOND_PICKAXE, 1, "Diamond Pickaxe", "Mines obsidian"),
        e(Items.DIAMOND_AXE, 1, "Diamond Axe", "9 attack damage"), e(Items.BOW, 1, "Bow", "Hold to draw, release"),
        e(Items.TORCH, 48, "Torch", "Light level 14"), e(Items.COOKED_BEEF, 24, "Steak", "Restores 8 hunger"),
        e(Items.WATER_BUCKET, 1, "Water Bucket", "Breaks a long fall"), e(Items.GOLDEN_CARROT, 32, "Golden Carrot", "The best saturation"), null);
    /** The armor slots, worn by the player model. */
    private static final List<ItemStack> WORN = SLOTS.subList(0, 4).stream().map(slot -> slot.entry().stack()).toList();
    private static final UiPlayerPreview POSE = UiPlayerPreview.standing().bodyYaw(200).heightFraction(.84F).followPointer(true);
    private static final int FILLED = (int) SLOTS.subList(STORAGE, SLOTS.size()).stream().filter(slot -> slot.entry() != null).count();
    /** Clock value of the latest paint, so a capture knows its frame is on screen. */
    static volatile double paintedClock = Double.NaN;

    /** Per-screen motion state kept between paints. */
    private static final class State {
        final UiLayer world = new UiLayer();
        final VoxelShatter shatter = new VoxelShatter();
        final float[] swell = new float[SLOTS.size()], velocity = new float[SLOTS.size()];
        double springAt = Double.NaN;
    }

    private GlassInventoryShowcase() {}

    private static List<Slot> layout(Entry... entries) {
        var slots = new ArrayList<Slot>();
        for (int i = 0; i < 4; i++) slots.add(new Slot(PAD, TOP + i * STEP, CELL, entries[i]));
        slots.add(new Slot(WELL.right() - 12 - CELL, WELL.bottom() - 12 - CELL, CELL, entries[4]));
        for (int i = 0; i < 4; i++) slots.add(new Slot(CX + (i % 2) * STEP, GRID + (i / 2) * STEP, CELL, entries[5 + i]));
        slots.add(new Slot(PW - PAD - CELL - 8, GRID + STEP / 2 - 4, CELL + 8, entries[9]));
        for (int i = 0; i < 36; i++) slots.add(new Slot(PAD + (i % 9) * STEP, i < 27 ? STORE + (i / 9) * STEP : HOT, CELL, entries[STORAGE + i]));
        return List.copyOf(slots);
    }

    public static UiScreen createScreen() {
        var state = new State();
        var doc = UiDocument.builder("Glass inventory").shell(UiShell.NONE).theme(UiTheme.dark())
            .scaling(UiScaling.fixed().reference(1440, 900).adaptivity(1).range(.25F, 8)).renderSettings(UiRenderSettings.typography())
            .page(new UiPage("inventory", "Glass inventory", "", GOLD, ui -> paint(ui, state))).build();
        NativeOverlayRenderer overlay = o -> {
            var player = Minecraft.getInstance().player;
            o.playerPreview("player", player == null ? null : player.getSkin(), POSE, WORN);
            for (int i = 0; i < SLOTS.size(); i++) {
                Entry e = SLOTS.get(i).entry();
                if (e == null) continue;
                o.item("item" + i, e.stack());
                o.item("detail" + i, e.stack());
                if (e.count() > 1) o.text("count" + i, Integer.toString(e.count()),
                    UiMinecraftTextStyle.hud().alignment(UiMinecraftTextStyle.Alignment.RIGHT));
            }
            o.bounds("cursor").ifPresent(b -> cursor(o, b));
        };
        var options = UiScreenOptions.builder().backdrop(UiBackdrop.NONE).worldSnapshot(true).pauseGame(true)
            .onClose(screen -> {
                if (screen.booleanValue("closing", false)) return true;
                screen.setValue("shatter:at", now(screen.value("clock")));
                screen.setValue("closing", true);
                return true;
            }).build();
        UiScreen screen = UiScreen.create(doc, overlay, (s, event) -> {
            if (event.type() == UiEventType.ACTION && event.key().startsWith("select:"))
                s.setValue("selected", (double) Integer.parseInt(event.key().substring(7)));
        }, options);
        screen.setValue("open:at", now(null));
        return screen;
    }

    private static double now(Object clock) { return clock instanceof Number n ? n.doubleValue() : System.nanoTime() / 1e6; }

    private static void paint(UiContext ui, State st) {
        var g = ui.canvas();
        float w = ui.width(), h = ui.height(), px = Math.round((w - PW) / 2), py = Math.round((h - PH) / 2 + 10);
        double now = now(ui.value("clock"));
        boolean live = !(ui.value("clock") instanceof Number);
        UiWorldSnapshot world = ui.worldSnapshot().orElse(null);
        if (world == null) return;
        paintedClock = now;
        UiRect page = new UiRect(0, 0, w, h);
        g.cachedLayer(st.world, List.of(world.revision(), Math.round(w), Math.round(h)), page, c -> c.image(world.image(), page, UiImageOptions.photo()));
        int selected = (int) ui.numberValue("selected", HOTBAR);
        double broken = now - ui.numberValue("shatter:at", Double.NaN);
        boolean closing = ui.booleanValue("closing", false);
        if (broken >= 0 && broken < VoxelShatter.MILLIS) {
            st.shatter.paint(g, new UiRect(px, py, PW, PH), R, List.of(world.revision(), selected, Math.round(w)),
                c -> { c.image(world.image(), page, UiImageOptions.photo()); c.withTranslation(px, py, () -> body(c, null, -1, selected, null)); },
                px + PW / 2, py, broken, !closing, (x, y) -> tone(world, x / w, y / h));
            // The live player model stays until the cubes over its well start to move.
            UiRect well = PLAYER.translate(px, py);
            if ((closing ? broken : VoxelShatter.MILLIS - broken) < st.shatter.launch(well))
                ui.nativeSlot("player", well.x(), well.y(), well.width(), well.height());
            if (live) ui.loop(1000, null);
            return;
        }
        if (closing) {
            if (live && broken >= VoxelShatter.MILLIS) Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(null));
            return;
        }
        double since = now - ui.numberValue("open:at", -1e9);
        if (since < 0) return;
        // Rises from below on a spring that overshoots its place, fading in over the first frames.
        float rise = since >= RISE_MS ? 1 : SPRING.valueAt(since * 1000 / 850);
        float alpha = (float) Math.min(1, since / 180), dy = (1 - rise) * 220;
        UiPointer pointer = ui.pointer(0, 0, w, h);
        float lx = pointer.x() - px, ly = pointer.y() - py - dy;
        int hovered = -1;
        for (int i = 0; i < SLOTS.size(); i++) if (SLOTS.get(i).at(1).contains(lx, ly)) hovered = i;
        boolean springing = spring(st, hovered, now);
        final int hover = hovered, shown = shown(hovered, selected);
        // Slots pop in as a diagonal wave from the top left once the slab is up; a hovered slot swells on its spring.
        float[] pops = new float[SLOTS.size()];
        for (int i = 0; i < pops.length; i++) {
            double popAt = since - 200 - (SLOTS.get(i).x() + SLOTS.get(i).y()) / STEP * 28;
            pops[i] = (popAt <= 0 ? 0 : popAt >= 600 ? 1 : SPRING.valueAt(popAt * 1000 / 600)) * (1 + .2F * st.swell[i]);
        }
        g.withOpacity(alpha, () -> ui.withTranslation(px, py + dy, t -> body(t.canvas(), t, hover, selected, pops)));
        ui.withTranslation(px, py + dy, t -> {
            if (alpha > .6F) t.nativeSlot("player", PLAYER.x(), PLAYER.y(), PLAYER.width(), PLAYER.height());
            for (int i = 0; i < pops.length; i++) {
                if (pops[i] < .15F || SLOTS.get(i).entry() == null) continue;
                UiRect s = SLOTS.get(i).at(pops[i]);
                t.nativeSlot("item" + i, s.x() + s.width() * .19F, s.y() + s.height() * .19F, s.width() * .62F, s.height() * .62F);
                t.nativeSlot("count" + i, s.x() + 4, s.y() + s.height() - 16, s.width() - 9, 11);
            }
            if (alpha > .6F) t.nativeSlot("detail" + shown, CARD.x() + 17, CARD.y() + 17, 48, 48);
        });
        if (ui.booleanValue("cursor", false) && pointer.inside()) ui.nativeSlot("cursor", pointer.x(), pointer.y(), 1, 1);
        if (live && (since < RISE_MS + 400 || springing)) ui.loop(1000, null);
    }

    /**
     * The inventory in its own coordinates. With {@code ui} it registers slot targets for live
     * Minecraft rendering; without, as in the shatter's cached layer, it draws item sprites itself.
     */
    private static void body(UiCanvas g, UiContext ui, int hovered, int selected, float[] pops) {
        g.liquidGlass(0, 0, PW, PH, R, SLAB);
        g.withRoundedClip(0, 0, PW, PH, R, () -> g.radialRect(0x1EFFF4DC, 0x00FFF4DC, PW * .2F, -40, 380, 0, 0, PW, PH, 0));
        g.dashedRoundRect(0x33FFF4DC, 1.2F, 5, 9, 9, PW - 18, PH - 18, R - 9);
        g.text("Inventory", PAD + 2, 18, 24, INK, Font.BOLD, FONT);
        String filled = FILLED + " / 36";
        g.text(filled, PW - PAD - 2 - g.textWidth(filled, 14, Font.BOLD, FONT), 26, 14, MUTED, Font.BOLD, FONT);
        // The player's stage: name beneath the model, the offhand labelled in its corner.
        g.liquidGlass(WELL.x(), WELL.y(), WELL.width(), WELL.height(), 18, RECESS);
        g.innerShadow(0x55000000, 10, WELL.x(), WELL.y(), WELL.width(), WELL.height(), 18);
        var player = Minecraft.getInstance().player;
        g.text(player == null ? "Explorer" : player.getName().getString(), WELL.x() + 16, WELL.bottom() - 30, 14, INK, Font.BOLD, FONT);
        UiRect offhand = SLOTS.get(4).at(1);
        g.text("OFFHAND", offhand.x() + 1, offhand.y() - 17, 9, GOLD, Font.BOLD, FONT);
        g.text("CRAFTING", CX + 2, TOP + 2, 10, GOLD, Font.BOLD, FONT);
        g.line(0x40F4C766, 1, CX + 70, TOP + 9, PW - PAD, TOP + 9);
        // The arrow from grid to result.
        float ay = GRID + STEP - 4, ax = (CX + STEP + CELL + PW - PAD - CELL - 8) / 2 - 18;
        g.path().moveTo(ax, ay - 5).lineTo(ax + 24, ay - 5).lineTo(ax + 24, ay - 11).lineTo(ax + 36, ay).lineTo(ax + 24, ay + 11)
            .lineTo(ax + 24, ay + 5).lineTo(ax, ay + 5).close().fill(0xB3F4C766);
        // The hotbar sits apart in its own recessed tray.
        g.liquidGlass(PAD - 9, HOT - 9, 8 * STEP + CELL + 18, CELL + 18, 18, RECESS);
        for (int i = 0; i < SLOTS.size(); i++) {
            Slot slot = SLOTS.get(i);
            float pop = pops == null ? 1 : pops[i];
            if (pop <= .02F) continue;
            boolean on = i == selected, hover = i == hovered;
            UiRect s = slot.at(pop);
            if (ui != null) ui.clickArea("slot" + i, "select:" + i, slot.x(), slot.y(), slot.size(), slot.size());
            if (on || hover) g.glow(on ? 0x66F4C766 : 0x40FFF4DC, 12, s.x(), s.y(), s.width(), s.height(), 13);
            g.liquidGlass(s.x(), s.y(), s.width(), s.height(), 13 * pop, hover ? LENS.withTint(0x30FFFFFF) : LENS);
            if (on) g.strokeRoundRect(GOLD, 2, s.x() + 1, s.y() + 1, s.width() - 2, s.height() - 2, 12 * pop);
            if (ui == null && slot.entry() != null) sprite(g, slot.entry(), s, true);
        }
        // A card for what the pointer is over, or else the selected item, with its own icon.
        g.liquidGlass(CARD.x(), CARD.y(), CARD.width(), CARD.height(), 16, RECESS);
        Entry e = SLOTS.get(shown(hovered, selected)).entry();
        if (e != null) {
            // Sized so its sprite matches the 48-unit icon Minecraft draws there live.
            float k = 48 / .62F;
            if (ui == null) sprite(g, e, new UiRect(CARD.x() + 41 - k / 2, CARD.y() + 41 - k / 2, k, k), false);
            float tx = CARD.x() + 80, size = g.fitTextSize(e.name(), CARD.right() - 12 - tx, 17, Font.BOLD, FONT);
            g.text(hovered == shown(hovered, selected) ? "POINTING AT" : "SELECTED", tx, CARD.y() + 16, 9, GOLD, Font.BOLD, FONT);
            g.text(e.name(), tx, CARD.y() + 31, size, INK, Font.BOLD, FONT);
            g.text(e.note(), tx, CARD.y() + 54, 12, MUTED, Font.PLAIN, FONT);
        }
    }

    /** The slot the card describes: the hovered one when it holds something, else the selected one. */
    private static int shown(int hovered, int selected) {
        return hovered >= 0 && SLOTS.get(hovered).entry() != null ? hovered : selected;
    }

    private static void sprite(UiCanvas g, Entry e, UiRect slot, boolean count) {
        String path = BuiltInRegistries.ITEM.getKey(e.stack().getItem()).getPath();
        float inset = slot.width() * .19F;
        g.minecraftImage(Identifier.withDefaultNamespace("textures/" + (path.equals("torch") ? "block/" : "item/") + path + ".png"),
            new UiRect(slot.x() + inset, slot.y() + inset, slot.width() - inset * 2, slot.height() - inset * 2), UiImageOptions.pixelArt());
        if (count && e.count() > 1) {
            String n = Integer.toString(e.count());
            float tx = slot.right() - 7 - g.textWidth(n, 13, Font.BOLD, FONT), ty = slot.bottom() - 21;
            g.text(n, tx + 1, ty + 1, 13, 0xFF3A3A3A, Font.BOLD, FONT);
            g.text(n, tx, ty, 13, INK, Font.BOLD, FONT);
        }
    }

    /** Springs each slot toward swollen while hovered; fixed 4 ms steps keep stepped captures identical. */
    private static boolean spring(State st, int hovered, double now) {
        double from = Double.isNaN(st.springAt) ? now : st.springAt;
        int steps = (int) Math.min(250, Math.max(0, (now - from) / 4));
        st.springAt = from + steps * 4;
        boolean moving = false;
        for (int i = 0; i < st.swell.length; i++) {
            float target = i == hovered ? 1 : 0;
            for (int s = 0; s < steps; s++) {
                st.velocity[i] += ((target - st.swell[i]) * 520 - st.velocity[i] * 19) * .004F;
                st.swell[i] += st.velocity[i] * .004F;
            }
            moving |= Math.abs(target - st.swell[i]) > .002F || Math.abs(st.velocity[i]) > .01F;
        }
        return moving;
    }

    /** The glass over the world at a point, for the voxels' side faces. */
    private static int tone(UiWorldSnapshot world, float u, float v) {
        var image = world.image();
        int x = Math.max(0, Math.min(image.getWidth() - 1, (int) (u * image.getWidth())));
        int y = Math.max(0, Math.min(image.getHeight() - 1, (int) (v * image.getHeight())));
        return UiCanvas.mix(0xFF000000 | image.getRGB(x, y), 0xFF2A211C, .4F);
    }

    /** A plain arrow pointer drawn by Minecraft above the item icons, for captures where the OS cursor is not recorded. */
    private static void cursor(NativeOverlayContext o, NativeBounds b) {
        String[] art = {"B", "BB", "BWB", "BWWB", "BWWWB", "BWWWWB", "BWWWWWB", "BWWWWWWB", "BWWWWWWWB", "BWWWWWWWWB",
            "BWWWWWBBBBB", "BWWBWWB", "BWB BWWB", "BB  BWWB", "B    BWWB", "     BWWB", "      BB"};
        double scale = Minecraft.getInstance().getWindow().getGuiScale();
        var gfx = o.graphics();
        gfx.pose().pushMatrix();
        gfx.pose().translate((float) (b.x() / scale), (float) (b.y() / scale));
        gfx.pose().scale(1.25F, 1.25F);
        for (int row = 0; row < art.length; row++) for (int col = 0; col < art[row].length(); col++) {
            char ch = art[row].charAt(col);
            if (ch != ' ') gfx.fill(col, row, col + 1, row + 1, ch == 'B' ? 0xFF16130F : 0xFFFFFFFF);
        }
        gfx.pose().popMatrix();
    }
}
