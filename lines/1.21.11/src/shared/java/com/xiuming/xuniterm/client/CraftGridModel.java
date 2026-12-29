package com.xiuming.xuniterm.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.xiuming.xuniterm.api.craft.CraftIngredient;
import com.xiuming.xuniterm.api.craft.CraftRecipe;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

public final class CraftGridModel {
    public static final int SIZE = 3;

    public static final String PLAYER_CRAFT_KEY = "@player_craft";

    public static final class Binding {
        public final String containerKey;
        public final int slot;

        Binding(String containerKey, int slot) {
            this.containerKey = containerKey == null ? "" : containerKey;
            this.slot = slot;
        }

        public boolean playerCraft() { return PLAYER_CRAFT_KEY.equals(containerKey); }
    }

    public static final class Cell {
        public final int row;
        public final int col;

        public final ContainerRecord record;
        public final ContainerRecord.Slot slot;

        Cell(int row, int col, ContainerRecord record, ContainerRecord.Slot slot) {
            this.row = row;
            this.col = col;
            this.record = record;
            this.slot = slot;
        }

        public boolean playerCraft() { return record == null; }
        public int index() { return row * SIZE + col; }
        public String identityKey() { return slot.identityKey; }
        public String itemId() { return slot.itemId; }
        public String displayName() { return slot.displayName; }
        public int count() { return slot.count; }
        public int maxStack() { return Math.max(1, slot.maxStack); }
    }

    public static final class Target {
        public final ContainerRecord record;
        public final int slot;

        Target(ContainerRecord record, int slot) {
            this.record = record;
            this.slot = slot;
        }

        public boolean playerCraft() { return record == null; }

        public static Target playerCraft(int slot) {
            return new Target(null, slot);
        }
    }

    public static final class Match {
        public final CraftRecipe recipe;
        public final int[] cellByIngredient;

        public final int[] craftSlotByIngredient;
        public final int size;
        public final ItemStack icon;

        Match(CraftRecipe recipe, int[] cellByIngredient, int[] craftSlotByIngredient, int size, ItemStack icon) {
            this.recipe = recipe;
            this.cellByIngredient = cellByIngredient == null ? new int[0] : cellByIngredient.clone();
            this.craftSlotByIngredient = craftSlotByIngredient == null ? new int[0] : craftSlotByIngredient.clone();
            this.size = size;
            this.icon = icon == null ? ItemStack.EMPTY : icon;
        }

        public boolean craftable() {
            return recipe != null;
        }
    }

    private static final Binding[][] CELLS = new Binding[SIZE][SIZE];

    private static final boolean[] PENDING = new boolean[SIZE * SIZE];
    private static int size = 2;

    private CraftGridModel() {}

    public static int size() {
        return size;
    }

    public static void setSize(int newSize) {
        final int clamped = Math.max(2, Math.min(SIZE, newSize));
        if (clamped == size) return;
        for (int r = 0; r < SIZE; r++) {
            for (int c = 0; c < SIZE; c++) {
                if (r >= clamped || c >= clamped) {
                    CELLS[r][c] = null;
                    PENDING[r * SIZE + c] = false;
                }
            }
        }
        size = clamped;
    }

    public static void clearAll() {
        for (int r = 0; r < SIZE; r++) Arrays.fill(CELLS[r], null);
        Arrays.fill(PENDING, false);
    }

    public static void markPending(int row, int col) {
        if (row >= 0 && row < SIZE && col >= 0 && col < SIZE) PENDING[row * SIZE + col] = true;
    }

    public static void clearPending(int row, int col) {
        if (row >= 0 && row < SIZE && col >= 0 && col < SIZE) PENDING[row * SIZE + col] = false;
    }

    public static Binding binding(int row, int col) {
        if (row < 0 || row >= SIZE || col < 0 || col >= SIZE) return null;
        return CELLS[row][col];
    }

    public static int playerCraftSlot(int row, int col) {
        return row >= 0 && row < 2 && col >= 0 && col < 2 ? 1 + row * 2 + col : -1;
    }

    public static boolean isPlayerCraftCell(int row, int col) {
        return playerCraftSlot(row, col) >= 0;
    }

    public static int boundChestCellCount() {
        int n = 0;
        for (int r = 0; r < SIZE; r++) {
            for (int c = 0; c < SIZE; c++) {
                final Binding b = CELLS[r][c];
                if (b != null && !b.playerCraft()) n++;
            }
        }
        return n;
    }

    public static void bind(int row, int col, String containerKey, int slot) {
        if (row < 0 || row >= size || col < 0 || col >= size) return;
        if (PLAYER_CRAFT_KEY.equals(containerKey)) {
            bindPlayerCraft(row, col);
            return;
        }

        if (playerCraftSlot(row, col) >= 0) return;
        CELLS[row][col] = new Binding(containerKey, slot);
    }

    public static void bindPlayerCraft(int row, int col) {
        final int pSlot = playerCraftSlot(row, col);
        if (pSlot < 0 || row >= size || col >= size) return;
        CELLS[row][col] = new Binding(PLAYER_CRAFT_KEY, pSlot);
    }

    public static void unbind(int row, int col) {
        if (row < 0 || row >= SIZE || col < 0 || col >= SIZE) return;
        CELLS[row][col] = null;
    }

    public static boolean isBoundSlot(String containerKey, int slot) {
        if (containerKey == null || PLAYER_CRAFT_KEY.equals(containerKey)) return false;
        for (int r = 0; r < SIZE; r++) {
            for (int c = 0; c < SIZE; c++) {
                final Binding b = CELLS[r][c];
                if (b != null && b.slot == slot && containerKey.equals(b.containerKey)) return true;
            }
        }
        return false;
    }

    public static boolean isBoundSlotAt(BlockPos pos, int menuIndex) {
        if (pos == null || menuIndex < 0) return false;
        for (ContainerRecord rec : ContainerDatabase.all()) {
            if (rec.containsPart(pos.getX(), pos.getY(), pos.getZ()) && isBoundSlot(rec.key(), menuIndex)) return true;
        }
        return false;
    }

    public static Cell resolve(Minecraft mc, int row, int col) {
        final Binding b = binding(row, col);
        if (b == null) {

            final int pSlot = playerCraftSlot(row, col);
            return pSlot >= 0 ? resolvePlayerCraft(mc, row, col, pSlot) : null;
        }
        if (b.playerCraft()) return resolvePlayerCraft(mc, row, col, b.slot);
        final ContainerRecord rec = recordByKey(b.containerKey);
        if (rec == null) return null;
        if (mc != null && mc.level != null && !rec.dimension.isEmpty()
                && !rec.dimension.equals(mc.level.dimension().identifier().toString())) return null;
        for (ContainerRecord.Slot s : rec.slots) {
            if (s.index == b.slot && s.count > 0) return new Cell(row, col, rec, s);
        }
        return null;
    }

    private static Cell resolvePlayerCraft(Minecraft mc, int row, int col, int menuSlot) {
        if (mc == null || mc.player == null || mc.player.inventoryMenu == null) return null;
        final AbstractContainerMenu menu = mc.player.inventoryMenu;
        if (menuSlot < 1 || menuSlot > 4 || menuSlot >= menu.slots.size()) return null;
        final ItemStack st = menu.slots.get(menuSlot).getItem();
        if (st == null || st.isEmpty()) return null;
        final ContainerRecord.Slot sl = new ContainerRecord.Slot(menuSlot,
                StackIds.itemId(st), StackIds.identityKey(st), st.getHoverName().getString(),
                st.getCount(), st.getMaxStackSize());
        sl.icon = TerminalIndex.rememberIcon(st);
        return new Cell(row, col, null, sl);
    }

    public static ContainerRecord recordByKey(String key) {
        if (key == null || key.isEmpty()) return null;
        final String[] parts = key.split(",");
        if (parts.length != 3) return null;
        try {
            return ContainerDatabase.findAny(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static void refresh(Minecraft mc) {
        for (int r = 0; r < SIZE; r++) {
            for (int c = 0; c < SIZE; c++) {
                if (PENDING[r * SIZE + c]) continue;
                if (CELLS[r][c] != null && resolve(mc, r, c) == null) CELLS[r][c] = null;
            }
        }
    }

    public static boolean hasAny(Minecraft mc) {
        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                if (resolve(mc, r, c) != null) return true;
            }
        }
        return false;
    }

    public static Target findPlacement(Minecraft mc, int row, int col, String identityKey) {
        if (mc == null || mc.player == null || identityKey == null || identityKey.isEmpty()) return null;
        final int pSlot = playerCraftSlot(row, col);
        if (pSlot >= 0) {

            if (mc.player.inventoryMenu == null || pSlot >= mc.player.inventoryMenu.slots.size()) return null;
            final ItemStack live = mc.player.inventoryMenu.slots.get(pSlot).getItem();
            if (!live.isEmpty() && !identityKey.equals(StackIds.identityKey(live))) return null;
            return Target.playerCraft(pSlot);
        }
        final Binding b = binding(row, col);
        if (b != null) {
            final ContainerRecord rec = recordByKey(b.containerKey);
            if (rec != null && !rec.nested && rec.containerSlots > b.slot && b.slot >= 0) {
                ContainerRecord.Slot found = null;
                for (ContainerRecord.Slot s : rec.slots) {
                    if (s.index == b.slot) { found = s; break; }
                }
                if (found != null) {
                    if (!identityKey.equals(found.identityKey)) return null;
                    return new Target(rec, b.slot);
                }
                if (!isBoundSlot(rec.key(), b.slot)) return new Target(rec, b.slot);
            }
        }
        for (ContainerRecord rec : ContainerTargets.nearby(mc)) {
            if (rec.nested) continue;
            for (int i = 0; i < rec.containerSlots; i++) {
                if (isBoundSlot(rec.key(), i)) continue;
                if (!slotEmpty(rec, i)) continue;
                return new Target(rec, i);
            }
        }
        return null;
    }

    private static boolean slotEmpty(ContainerRecord rec, int index) {
        for (ContainerRecord.Slot s : rec.slots) {
            if (s.index == index && s.count > 0) return false;
        }
        return true;
    }

    public static Match match(Minecraft mc) {
        if (mc == null || mc.player == null || mc.level == null) return null;
        final int[] occupied = new int[size * size];
        int occupiedCount = 0;
        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                final Cell cell = resolve(mc, r, c);
                if (cell != null && cell.count() > 0) occupied[occupiedCount++] = r * SIZE + c;
            }
        }
        if (occupiedCount == 0) return null;
        for (CraftRecipe recipe : RecipeCatalog.all(mc)) {
            if (recipe.gridWidth() > size || recipe.gridHeight() > size) continue;
            final int ingredientCount = recipe.ingredients().size();
            if (ingredientCount <= 0) continue;
            final int[] mapping = new int[ingredientCount];
            final int[] craftSlots = new int[ingredientCount];
            Arrays.fill(mapping, -1);
            Arrays.fill(craftSlots, -1);
            final boolean ok = recipe.shapeless()
                    ? matchShapeless(mc, recipe, occupied, occupiedCount, mapping, craftSlots)
                    : matchShaped(mc, recipe, mapping, craftSlots);
            if (!ok) continue;
            final ItemStack icon = iconForIdentity(mc, recipe.output().identityKey());
            return new Match(recipe, mapping, craftSlots, size, icon);
        }
        return null;
    }

    private static boolean matchShaped(Minecraft mc, CraftRecipe recipe, int[] mapping, int[] craftSlots) {
        final int w = recipe.gridWidth();
        final int h = recipe.gridHeight();
        final int[] ingredientAt = new int[w * h];
        Arrays.fill(ingredientAt, -1);
        for (int i = 0; i < recipe.ingredients().size(); i++) {
            final int index = recipe.ingredients().get(i).gridIndex();
            if (index < 0 || index >= ingredientAt.length) return false;
            ingredientAt[index] = i;
        }
        for (int oy = 0; oy <= size - h; oy++) {
            for (int ox = 0; ox <= size - w; ox++) {
                for (int mirror = 0; mirror < 2; mirror++) {
                    Arrays.fill(mapping, -1);
                    Arrays.fill(craftSlots, -1);
                    boolean ok = true;
                    for (int r = 0; r < size && ok; r++) {
                        for (int c = 0; c < size; c++) {
                            final int pr = r - oy;
                            final int pc = c - ox;
                            final Cell cell = resolve(mc, r, c);
                            final boolean occupied = cell != null && cell.count() > 0;
                            if (pr >= 0 && pr < h && pc >= 0 && pc < w) {
                                final int localCol = mirror == 0 ? pc : (w - 1 - pc);
                                final int ingredientIndex = ingredientAt[pr * w + localCol];
                                if (ingredientIndex >= 0) {
                                    final CraftIngredient ing = recipe.ingredients().get(ingredientIndex);
                                    if (!occupied || !ing.accepts(cell.identityKey()) || cell.count() < ing.count()) {
                                        ok = false;
                                        break;
                                    }
                                    mapping[ingredientIndex] = r * SIZE + c;
                                    craftSlots[ingredientIndex] = 1 + (oy + pr) * size + (ox + localCol);
                                } else if (occupied) {
                                    ok = false;
                                    break;
                                }
                            } else if (occupied) {
                                ok = false;
                                break;
                            }
                        }
                    }
                    if (ok) return true;
                }
            }
        }
        return false;
    }

    private static boolean matchShapeless(Minecraft mc, CraftRecipe recipe, int[] occupied, int occupiedCount,
                                           int[] mapping, int[] craftSlots) {
        if (recipe.ingredients().size() != occupiedCount) return false;
        for (int i = 0; i < craftSlots.length; i++) craftSlots[i] = 1 + i;
        return matchShapelessRec(mc, recipe, occupied, occupiedCount, mapping, 0, new boolean[occupiedCount]);
    }

    private static boolean matchShapelessRec(Minecraft mc, CraftRecipe recipe, int[] occupied, int occupiedCount,
                                              int[] mapping, int ingredientIndex, boolean[] used) {
        if (ingredientIndex >= recipe.ingredients().size()) return true;
        final CraftIngredient ingredient = recipe.ingredients().get(ingredientIndex);
        for (int j = 0; j < occupiedCount; j++) {
            if (used[j]) continue;
            final Cell cell = cellAt(mc, occupied[j]);
            if (cell == null || cell.count() < ingredient.count() || !ingredient.accepts(cell.identityKey())) continue;
            used[j] = true;
            mapping[ingredientIndex] = occupied[j];
            if (matchShapelessRec(mc, recipe, occupied, occupiedCount, mapping, ingredientIndex + 1, used)) return true;
            used[j] = false;
            mapping[ingredientIndex] = -1;
        }
        return false;
    }

    public static Cell cellAt(Minecraft mc, int index) {
        if (index < 0 || index >= SIZE * SIZE) return null;
        return resolve(mc, index / SIZE, index % SIZE);
    }

    public static ItemStack iconForIdentity(Minecraft mc, String identityKey) {
        if (identityKey == null || identityKey.isEmpty()) return ItemStack.EMPTY;

        final ItemStack cached = TerminalIndex.iconFor(identityKey);
        if (!cached.isEmpty()) return cached;
        if (mc != null && mc.player != null) {
            for (int i = 0; i < 36; i++) {
                final ItemStack stack = mc.player.getInventory().getItem(i);
                if (!stack.isEmpty() && identityKey.equals(StackIds.identityKey(stack))) return copyIcon(stack);
            }
            if (mc.player.inventoryMenu != null) {
                for (int i = 0; i <= 4 && i < mc.player.inventoryMenu.slots.size(); i++) {
                    final ItemStack stack = mc.player.inventoryMenu.slots.get(i).getItem();
                    if (stack != null && !stack.isEmpty() && identityKey.equals(StackIds.identityKey(stack))) {
                        return copyIcon(stack);
                    }
                }
            }
        }
        return registryIcon(itemIdOf(identityKey));
    }

    public static String itemIdOf(String identityKey) {
        if (identityKey == null) return "";
        final int bar = identityKey.indexOf('|');
        return bar > 0 ? identityKey.substring(0, bar) : identityKey;
    }

    private static ItemStack registryIcon(String itemId) {
        if (itemId == null || itemId.isEmpty()) return ItemStack.EMPTY;
        final Identifier id = Identifier.tryParse(itemId);
        if (id == null) return ItemStack.EMPTY;
        final Item item = BuiltInRegistries.ITEM.get(id).map(ref -> ref.value()).orElse(null);
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    private static ItemStack copyIcon(ItemStack stack) {
        final ItemStack copy = stack.copy();
        copy.setCount(1);
        return copy;
    }

    public static List<Cell> cells(Minecraft mc) {
        final List<Cell> out = new ArrayList<>();
        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                final Cell cell = resolve(mc, r, c);
                if (cell != null) out.add(cell);
            }
        }
        return out;
    }

    public static String describe(Minecraft mc, int row, int col) {
        final Binding b = binding(row, col);
        final int pSlot = playerCraftSlot(row, col);
        if (b == null && pSlot < 0) return "-";
        final Cell cell = resolve(mc, row, col);
        final String target = b == null ? "@player:" + pSlot
                : (b.playerCraft() ? "@player" : b.containerKey) + ":" + b.slot;
        return target + (cell == null ? " (empty)" : " " + cell.identityKey() + " x" + cell.count());
    }

    static boolean sameBlock(ContainerRecord a, ContainerRecord b) {
        return a != null && b != null && a.x == b.x && a.y == b.y && a.z == b.z;
    }

    static BlockPos posOf(ContainerRecord rec) {
        return new BlockPos(rec.x, rec.y, rec.z);
    }
}
