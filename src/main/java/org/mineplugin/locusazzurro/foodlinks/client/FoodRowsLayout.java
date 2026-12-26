package org.mineplugin.locusazzurro.foodlinks.client;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Where the gems, link lines and effect icons of the food HUD go. Positions are GUI pixels from the left edge of the
 * food icons and the bottom of the lowest row (so y is negative). Free of game classes: it only changes with the foods
 * in the slots, so the overlay builds it once per change and just draws it every frame.
 */
public record FoodRowsLayout(List<Gem> gems, List<Rect> lines, List<Rect> cuts, List<Icon> icons) {

    public static final int ROW_H = 18;
    public static final int GEM_SIZE = 6;
    private static final int GROUPS = 4;
    private static final int GEM_X = 21;
    private static final int COLUMN_W = 12;
    private static final int GEM_Y = 5;
    // Two gems of one food in the same group move this far up and down
    private static final int STACK_SHIFT = 4;
    private static final int ICON_STEP = 10;
    // Strength of a gem or line whose effect is blocked, in percent
    private static final int DIM = 65;
    private static final int CUT_COLOR = 0xFFE83A3A;

    /** An effect as the HUD knows it: its group (column) and color. */
    public record Mark(String id, int group, int color) {}

    /** What one food gives and blocks, each in display order. */
    public record Food(List<Mark> gives, List<Mark> blocks) {}

    public enum GemKind { EMPTY, GIVES, BLOCKS }

    public record Gem(int x, int y, int color, GemKind kind) {}

    public record Rect(int x, int y, int w, int h, int color) {}

    public record Icon(Mark mark, int x, int y, boolean blocked) {}

    private record Cell(int row, int y, Mark mark, GemKind kind) {}

    /** Top of a row's food icon; row 0 is the lowest. */
    public static int rowY(int row) {
        return -(row + 1) * ROW_H;
    }

    /** @param linked effects whose combo is complete, blocked ones included */
    public static FoodRowsLayout of(List<Food> foods, Set<Mark> linked) {
        FoodRowsLayout layout = new FoodRowsLayout(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        Set<Mark> blocked = new HashSet<>();
        for (Food food : foods) blocked.addAll(food.blocks);
        for (int group = 0; group < GROUPS; group++) layout.addGroup(group, foods, linked, blocked);
        return layout;
    }

    private void addGroup(int group, List<Food> foods, Set<Mark> linked, Set<Mark> blocked) {
        int x = GEM_X + group * COLUMN_W;
        // From the lowest gem to the highest
        List<Cell> cells = new ArrayList<>();
        for (int row = 0; row < foods.size(); row++) addCells(cells, row, group, foods.get(row), linked);
        for (Cell cell : cells) {
            int color = cell.mark == null ? 0xFFFFFFFF : cell.mark.color;
            gems.add(new Gem(x, cell.y, cell.kind == GemKind.GIVES && blocked.contains(cell.mark) ? dim(color) : color, cell.kind));
        }

        List<Mark> groupLinks = new ArrayList<>();
        for (Food food : foods) {
            for (Mark mark : food.gives) {
                if (mark.group == group && linked.contains(mark) && !groupLinks.contains(mark)) groupLinks.add(mark);
            }
        }
        int wrapped = 0;
        for (int i = 0; i < groupLinks.size(); i++) {
            Mark mark = groupLinks.get(i);
            boolean isBlocked = blocked.contains(mark);
            icons.add(new Icon(mark, x - 1, rowY(foods.size() - 1) - 11 - i * ICON_STEP, isBlocked));
            if (addLine(x, cells, mark, isBlocked, wrapped % 2 == 0)) wrapped++;
        }
    }

    /** At most two gems per food and group: a blocker above what the food gives, linked effects first. */
    private static void addCells(List<Cell> cells, int row, int group, Food food, Set<Mark> linked) {
        List<Mark> gives = new ArrayList<>(food.gives.stream().filter(mark -> mark.group == group).toList());
        gives.sort((a, b) -> Boolean.compare(linked.contains(b), linked.contains(a)));
        List<Mark> blocks = food.blocks.stream().filter(mark -> mark.group == group).toList();
        int y = rowY(row) + GEM_Y;
        if (gives.isEmpty() && blocks.isEmpty()) {
            cells.add(new Cell(row, y, null, GemKind.EMPTY));
        } else if (gives.size() + blocks.size() == 1) {
            cells.add(gives.isEmpty() ? new Cell(row, y, blocks.get(0), GemKind.BLOCKS) : new Cell(row, y, gives.get(0), GemKind.GIVES));
        } else {
            boolean lowerGives = !gives.isEmpty();
            boolean upperBlocks = !blocks.isEmpty();
            cells.add(lowerGives ? new Cell(row, y + STACK_SHIFT, gives.get(0), GemKind.GIVES)
                    : new Cell(row, y + STACK_SHIFT, blocks.get(1), GemKind.BLOCKS));
            cells.add(upperBlocks ? new Cell(row, y - STACK_SHIFT, blocks.get(0), GemKind.BLOCKS)
                    : new Cell(row, y - STACK_SHIFT, gives.get(1), GemKind.GIVES));
        }
    }

    /**
     * Joins the gems of a complete combo: a straight line if they follow each other, else a thinner one beside the
     * column, so it never runs through a gem that isn't part of the link.
     * @return whether the line runs beside the column
     */
    private boolean addLine(int x, List<Cell> cells, Mark mark, boolean isBlocked, boolean left) {
        List<Integer> at = new ArrayList<>();
        for (int i = 0; i < cells.size(); i++) {
            if (cells.get(i).kind == GemKind.GIVES && cells.get(i).mark.equals(mark)) at.add(i);
        }
        if (at.size() < 2) return false;
        boolean straight = at.get(at.size() - 1) - at.get(0) == at.size() - 1;
        int color = isBlocked ? dim(mark.color) : mark.color;
        int lineX = straight ? x + 2 : left ? x - 2 : x + GEM_SIZE + 1;
        for (int i = 1; i < at.size(); i++) {
            Cell lower = cells.get(at.get(i - 1)), upper = cells.get(at.get(i));
            int top = upper.y + 2, bottom = lower.y + 2;
            if (straight) {
                lines.add(new Rect(lineX, top, 2, bottom - top, color));
            } else {
                lines.add(new Rect(lineX, top, 1, bottom - top + 1, color));
                int stubX = Math.min(lineX, x + 3);
                int stubW = Math.abs(x + 3 - lineX);
                lines.add(new Rect(stubX, top, stubW, 1, color));
                lines.add(new Rect(stubX, bottom, stubW, 1, color));
            }
            // In the gap under the upper food's board, clear of the gems
            if (isBlocked) addCut(lineX - 1, rowY(upper.row) + 15);
        }
        return !straight;
    }

    private void addCut(int x, int y) {
        for (int i = 0; i < 4; i++) {
            cuts.add(new Rect(x + i, y + i, 1, 1, CUT_COLOR));
            cuts.add(new Rect(x + 3 - i, y + i, 1, 1, CUT_COLOR));
        }
    }

    private static int dim(int color) {
        int r = (color >> 16 & 255) * DIM / 100, g = (color >> 8 & 255) * DIM / 100, b = (color & 255) * DIM / 100;
        return color & 0xFF000000 | r << 16 | g << 8 | b;
    }
}
