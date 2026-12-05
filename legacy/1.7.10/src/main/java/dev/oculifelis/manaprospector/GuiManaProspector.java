package dev.oculifelis.manaprospector;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.StatCollector;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class GuiManaProspector extends GuiScreen {
    final int dimension;
    final boolean fluid;
    private final int id, originX, originZ, side, radius;
    private final Cell[] cells;
    private final Map<String, SurveyEntry> totals = new LinkedHashMap<>();
    private final List<SurveyEntry> choices = new ArrayList<>();
    private String filter;
    private int cellSize, left, top, listX, listWidth, rows, offset, received;
    private GuiButton previous, next, theme;

    GuiManaProspector(SurveyPacket open) {
        id = open.id;
        dimension = open.dimension;
        fluid = open.fluid;
        originX = open.x;
        originZ = open.z;
        radius = open.radius;
        side = radius * 2 + 1;
        cells = new Cell[side * side];
    }

    boolean accepts(SurveyPacket packet) {
        return packet.id == id && Math.abs((long) packet.x - originX) <= radius && Math.abs((long) packet.z - originZ) <= radius;
    }

    void update(SurveyPacket p) {
        int index = (p.z - originZ + radius) * side + p.x - originX + radius;
        Cell cell = cells[index];
        if (cell == null) {
            cells[index] = cell = new Cell(p.loaded, p.center);
            received++;
        }
        for (SurveyEntry entry : p.entries) {
            if (cell.entries.put(entry.id, entry) != null) continue;
            SurveyEntry total = totals.get(entry.id);
            if (total == null) totals.put(entry.id, entry.copy());
            else total.amount = (int) Math.min(Integer.MAX_VALUE, (long) total.amount + entry.amount);
        }
        if (!p.entries.isEmpty()) {
            choices.clear();
            choices.addAll(totals.values());
            choices.sort(Comparator.comparing(GuiManaProspector::label, String.CASE_INSENSITIVE_ORDER).thenComparing(e -> e.id));
        }
    }

    @Override
    public void initGui() {
        int span = Math.min(height - 74, width - 148);
        cellSize = Math.max(3, Math.min(22, span / side));
        listWidth = Math.min(132, width - cellSize * side - 18);
        left = (width - cellSize * side - 9 - listWidth) / 2;
        top = Math.max(29, (height - cellSize * side) / 2 - 4);
        listX = left + side * cellSize + 9;
        rows = Math.max(1, (height - top - 58) / 12 - 1);
        buttonList.clear();
        theme = new GuiButton(0, left, height - 25, 91, 19, "");
        previous = new GuiButton(1, listX, height - 25, 30, 19, "<");
        next = new GuiButton(2, listX + 33, height - 25, 30, 19, ">");
        buttonList.add(theme);
        buttonList.add(previous);
        buttonList.add(next);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 0) ClientProxy.dark = !ClientProxy.dark;
        if (button.id == 1) offset = Math.max(0, offset - rows);
        if (button.id == 2) offset = Math.min(Math.max(0, choices.size() - 1), offset + rows);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        super.mouseClicked(mouseX, mouseY, button);
        int dy = mouseY - top;
        if (button != 0 || mouseX < listX || mouseX >= listX + listWidth || dy < 0) return;
        if (dy < 12) {
            filter = null;
        } else if (dy / 12 <= rows) {
            int i = offset + dy / 12 - 1;
            if (i < choices.size()) {
                String key = choices.get(i).id;
                filter = key.equals(filter) ? null : key;
            }
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTick) {
        boolean dark = ClientProxy.dark;
        int text = dark ? 0xfff2f1e8 : 0xff202020;
        drawRect(0, 0, width, height, dark ? 0xf21b2025 : 0xf2e8e6dd);
        fontRendererObj.drawString(I18n.format(fluid ? "manaprospector.fluid" : "manaprospector.ore"), left, top - 17, text);
        int frame = dark ? 0xff69737c : 0xff777168;
        drawRect(left - 1, top - 1, left + side * cellSize, top + side * cellSize, frame);
        for (int i = 0; i < cells.length; i++) {
            int x = left + (i % side) * cellSize, y = top + (i / side) * cellSize;
            Cell cell = cells[i];
            int color = dark ? 0xff313940 : 0xffaca99d;
            if (cell != null) {
                color = cell.loaded ? (dark ? 0xff46525b : 0xffd6d3c7) : (dark ? 0xff20252a : 0xff8a887f);
                SurveyEntry entry = cell.selected(filter);
                if (entry != null) color = 0xff000000 | entry.color;
            }
            drawRect(x, y, x + cellSize - 1, y + cellSize - 1, color);
            if (cell != null && cell.center) drawRect(x, y, x + 2, y + 2, frame);
            if (i == radius * side + radius) {
                int mid = cellSize / 2;
                drawRect(x + mid - 1, y + mid - 1, x + mid + 2, y + mid + 2, 0xff101010);
                drawRect(x + mid, y + mid, x + mid + 1, y + mid + 1, 0xffffffff);
            }
        }
        drawChoice(I18n.format("manaprospector.all"), null, top, text);
        for (int i = 0; i < rows && i + offset < choices.size(); i++) {
            SurveyEntry entry = choices.get(i + offset);
            int y = top + (i + 1) * 12;
            drawRect(listX, y + 1, listX + 7, y + 8, 0xff000000 | entry.color);
            drawChoice(label(entry), entry.id, y, text);
        }
        fontRendererObj.drawString(I18n.format("manaprospector.progress", received, cells.length), left, height - 38, text);
        previous.enabled = offset > 0;
        next.enabled = offset + rows < choices.size();
        theme.displayString = I18n.format(dark ? "manaprospector.light" : "manaprospector.dark");
        super.drawScreen(mouseX, mouseY, partialTick);
        int dx = mouseX - left, dz = mouseY - top;
        if (dx >= 0 && dz >= 0 && dx < side * cellSize && dz < side * cellSize) {
            int cx = dx / cellSize, cz = dz / cellSize;
            List<String> tip = new ArrayList<>();
            tip.add(I18n.format("manaprospector.chunk", originX - radius + cx, originZ - radius + cz));
            Cell cell = cells[cz * side + cx];
            if (cell == null || !cell.loaded || cell.entries.isEmpty()) {
                tip.add(I18n.format(cell == null ? "manaprospector.pending" : !cell.loaded ? "manaprospector.unloaded" : "manaprospector.empty"));
            } else {
                List<String> lines = new ArrayList<>();
                for (SurveyEntry e : cell.entries.values()) lines.add(label(e) + "  " + e.amount);
                Collections.sort(lines, String.CASE_INSENSITIVE_ORDER);
                tip.addAll(lines);
            }
            drawHoveringText(tip, mouseX, mouseY, fontRendererObj);
        }
    }

    private void drawChoice(String name, String key, int y, int text) {
        boolean chosen = key == null ? filter == null : key.equals(filter);
        if (chosen) drawRect(listX + 8, y - 1, listX + listWidth, y + 10, ClientProxy.dark ? 0xff465764 : 0xffc5c3b5);
        fontRendererObj.drawString(fontRendererObj.trimStringToWidth(name, listWidth - 11), listX + 10, y, text);
    }

    private static String label(SurveyEntry e) {
        return StatCollector.canTranslate(e.languageKey) ? StatCollector.translateToLocal(e.languageKey) : e.fallback;
    }

    @Override
    public boolean doesGuiPauseGame() { return false; }

    private static final class Cell {
        final boolean loaded, center;
        final Map<String, SurveyEntry> entries = new LinkedHashMap<>();
        Cell(boolean loaded, boolean center) { this.loaded = loaded; this.center = center; }

        SurveyEntry selected(String filter) {
            if (filter != null) return entries.get(filter);
            SurveyEntry best = null;
            for (SurveyEntry e : entries.values()) {
                if (best == null || e.amount > best.amount || (e.amount == best.amount && e.id.compareTo(best.id) < 0)) best = e;
            }
            return best;
        }
    }
}
