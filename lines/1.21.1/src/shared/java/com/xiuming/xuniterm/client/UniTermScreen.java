package com.xiuming.xuniterm.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import com.mojang.blaze3d.platform.InputConstants;
import com.xiuming.xcore.client.GuiDraw2D;
import com.xiuming.xcore.client.KeyBinds;
import com.xiuming.xcore.gui.GuiTheme;
import com.xiuming.xuniterm.api.craft.CraftInput;
import com.xiuming.xuniterm.api.craft.CraftPlan;
import com.xiuming.xuniterm.api.craft.CraftRecipe;
import com.xiuming.xuniterm.api.screen.ScreenPolicy;
import com.xiuming.xuniterm.api.sort.TerminalSortMode;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class UniTermScreen extends Screen {
    private static String lastQuery = "";
    private static String lastMiniQuery = "";
    private static CraftRecipe pendingCraftRecipe;
    private static final int CELL = 18;
    private static final int PAD = 6;
    private static final int RAIL_BTN = 18;
    private static final int RAIL_GAP = 4;
    private static final int SCROLL_W = 6;
    private static final int ARROW_W = 8;
    private static final int SIDE_GAP = 4;
    private static final int ARMOR_GAP = 4;
    private static final int AVATAR_COLS = 2;
    private static final int SIDE_CRAFT_GAP = 4;
    private static final int CRAFT_OUTPUT = CELL;
    private static final int BTN_W = 48;
    private static final int BTN_H = 14;

    private static ItemStack ghostCursor = ItemStack.EMPTY;

    private static final class OptimisticOp {
        final String identity;
        final ItemStack icon;
        final int delta;
        final int ghostCount;
        final boolean hideCursor;
        final long startedMs = System.currentTimeMillis();
        boolean settled;

        OptimisticOp(String identity, ItemStack icon, int delta, int ghostCount, boolean hideCursor) {
            this.identity = identity;
            this.icon = icon == null ? ItemStack.EMPTY : icon.copy();
            this.delta = delta;
            this.ghostCount = ghostCount;
            this.hideCursor = hideCursor;
        }
    }

    private static final List<OptimisticOp> optimisticOps = new ArrayList<>();

    private final boolean mini;
    private Screen parent;
    private EditBox search;
    private List<TerminalEntry> entries = List.of();
    private List<String> shiftOrderKeys = List.of();
    private boolean shiftOrderWasDown;
    private List<ContainerRecord> containers = List.of();
    private ContainerRecord selected;
    private List<String> tabCandidates = List.of();
    private String tabBase = "";
    private int tabIndex;
    private String completionStatus = "";
    private boolean settingValue;
    private boolean queryDirty;
    private boolean rescanRequested;
    private int scrollRow;
    private int refreshTicks;
    private int scanTicks;
    private int hovered = -1;
    private TerminalEntry lastHoveredEntry;
    private ItemStack hoveredStack = ItemStack.EMPTY;
    private final List<Component> hoveredExtraLines = new ArrayList<>();

    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    private int railW;
    private int railX;
    private int scrollX;
    private int cell;
    private int cols = 9;
    private int rows = 3;
    private int gridX;
    private int gridY;
    private int gridW;
    private int contentW;
    private int lowerX;
    private int invX;
    private int invY;
    private int dollY;
    private int avatarX;
    private int avatarY;
    private int sideColX;
    private int craftGridX;
    private int craftGridY;
    private int craftOutputX;
    private int craftOutputY;
    private int craftSize = 2;
    private int depositBtnX;
    private int depositBtnY;
    private int clearBtnX;
    private int clearBtnY;

    private static final ItemStack[] ARMOR_ICON_CACHE = new ItemStack[4];
    private static ItemStack offhandIconCache = ItemStack.EMPTY;
    private long equipGuardMs;
    private final boolean[] lastArmorIconVisible = new boolean[4];
    private boolean lastOffhandIconVisible;
    private Rect rectSearch;
    private Rect rectCollapse;
    private Rect rectClose;
    private Rect rectTitle;
    private Rect rectResize;
    private Rect rectCraftProduct;
    private Rect rectScroll;
    private boolean scrolling;
    private int visibleRows;
    private boolean overlayAttached;
    private Screen overlayHost;
    private boolean searchCapture;
    private boolean pendingSearchFocus;
    private final Map<String, Rect> buttons = new HashMap<>();
    private final Map<String, String> buttonLabels = new HashMap<>();
    private final Map<String, Integer> buttonSlots = new HashMap<>();

    private boolean filterOpen;
    private boolean filterFlushed;
    private int filterX = -1;
    private int filterY = -1;
    private boolean filterDragging;
    private int filterDragDx;
    private int filterDragDy;
    private String filterDropId;
    private Rect filterDropRect;
    private float filterDropAnim;
    private boolean filterDropClosing;
    private long filterAnimMs;
    private final Map<String, Rect> filterRows = new HashMap<>();
    private static final int FILTER_W = 216;
    private static final int FILTER_H = 128;
    private static final int FILTER_HEADER_H = 18;
    private static final int FILTER_ROW_H = 20;
    private static final int FILTER_DROP_ITEM_H = 14;
    private static final int FILTER_CTRL_X = 92;

    private boolean draggingPanel;
    private boolean resizingPanel;
    private int dragDx;
    private int dragDy;
    private int resizeStartCols;
    private int resizeStartRows;
    private int resizeStartX;
    private int resizeStartY;
    private String lastAction = "";
    private long lastActionMs;

    private boolean invPress;
    private boolean invDrag;
    private double invPressX;
    private double invPressY;
    private int invPressMenuSlot = -1;
    private AbstractContainerMenu invPressMenu;
    private int invPressContainerId = -1;
    private int invPressCraftCell = -1;
    private int invPressButton;
    private boolean invPressShift;
    private TerminalEntry invPressEntry;
    private ItemStack invPressIcon = ItemStack.EMPTY;

    private boolean shiftDrag;
    private final LinkedHashSet<Integer> shiftSlots = new LinkedHashSet<>();

    private final LinkedHashSet<Integer> backpackDragSlots = new LinkedHashSet<>();

    private boolean pointerDrag;
    private int pointerDragButton;
    private boolean pointerDragMoved;
    private int pointerDownGridIndex = -1;
    private int pointerDragStartCraft = -1;
    private final LinkedHashSet<Integer> pointerDragMenuSlots = new LinkedHashSet<>();
    private final LinkedHashSet<Integer> pointerDragEntries = new LinkedHashSet<>();
    private final LinkedHashSet<Integer> pointerDragCraftCells = new LinkedHashSet<>();
    private AbstractContainerMenu pointerDragMenu;
    private int pointerDragContainerId = -1;

    private static final Map<Integer, Integer> transitInvHide = new HashMap<>();
    private final Map<Integer, Integer> previewInvCount = new HashMap<>();
    private final Map<Integer, ItemStack> previewInvIcon = new HashMap<>();
    private final Map<String, Long> previewEntryAdd = new HashMap<>();
    private ItemStack previewCursor = ItemStack.EMPTY;
    private int previewCraftCell = -1;
    private ItemStack previewCraftIcon = ItemStack.EMPTY;
    private int previewCraftCount;

    private double lastMouseX = -1.0D;
    private double lastMouseY = -1.0D;
    private int lastInvClickSlot = -1;
    private long lastInvClickMs;

    private boolean craftTableAvailable;
    private BlockPos craftTablePos;
    private String craftStatus = "";
    private CraftGridModel.Match craftMatch;

    private record Rect(int x, int y, int w, int h) {
        boolean hit(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    public UniTermScreen(Screen parent) {
        this(parent, false);
    }

    public UniTermScreen(Screen parent, boolean mini) {
        super(Component.translatable(mini ? "xuniterm.mini.title" : "xuniterm.ui.title"));
        this.parent = parent;
        this.mini = mini;
    }

    public boolean isMini() { return mini; }

    public int[] panelBounds() {
        return new int[] {panelX, panelY, panelW, panelH};
    }

    public void flushOverlayGraphics(GuiGraphics gg) {
        gg.flush();
    }

    @Override
    public boolean isPauseScreen() { return false; }

    private Screen modalParent() {
        return overlayAttached && parent != null ? parent : this;
    }

    private void openModal(Screen next) {
        if (overlayAttached) {
            MiniTerminalOverlay.prepareModal(this.parent);
        } else {
            blurSearch();
        }
        this.minecraft.setScreen(next);
    }

    public static void open(Minecraft mc) {
        open(mc, false);
    }

    public static void openMini(Minecraft mc) {
        open(mc, true);
    }

    public static void open(Minecraft mc, boolean mini) {
        if (mc == null || mc.screen instanceof UniTermScreen) return;
        if (mini && !MiniTerminalOverlay.testEnabled()) return;
        clearGhost();
        ScreenRestorer.capture(mc);
        RecipeViewerBridge.setTerminalContext(true);
        XutLog.debug("terminal open mini=" + mini + " parent=" + (mc.screen == null ? "null" : mc.screen.getClass().getName()));
        mc.setScreen(new UniTermScreen(mc.screen, mini));
    }

    public void attachOverlay(Minecraft mc, AbstractContainerScreen<?> container) {
        this.overlayAttached = true;
        this.overlayHost = container;
        this.parent = container;
        this.minecraft = mc;
        this.font = mc.font;
        this.width = container.width;
        this.height = container.height;
        if (this.search == null) {
            this.init();
        } else {
            this.layout();
        }
    }

    public void detachOverlay() {
        this.overlayAttached = false;
        this.overlayHost = null;
        this.blurSearch();
    }

    public void reflowOverlay(int width, int height) {
        this.width = width;
        this.height = height;
        this.layout();
    }

    public void placeOverlay(int x, int y) {
        this.panelX = x;
        this.panelY = y;
        this.layout();
    }

    public void overlayTick() { this.tick(); }

    public void renderOverlay(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        this.render(gg, mouseX, mouseY, partialTick);
    }

    public int overlayWidth() {
        return this.overlayHost != null ? this.overlayHost.width : this.width;
    }

    public int overlayHeight() {
        return this.overlayHost != null ? this.overlayHost.height : this.height;
    }

    public int overlayPanelWidth() { return this.panelW; }
    public int overlayPanelHeight() { return this.panelH; }
    public Screen hostScreen() { return this.overlayHost != null ? this.overlayHost : this.parent; }
    public boolean isOverlayAttached() { return this.overlayAttached; }
    public boolean isSearchFocused() { return this.search != null && this.search.isFocused(); }
    public EditBox searchBox() { return this.search; }

    public void focusSearchIfWanted() {
        if (UniTermConfig.flag("mini.focus_search")) this.focusSearch();
    }

    public boolean isInsideOverlay(double mx, double my) {
        return (mx >= this.panelX && mx < this.panelX + this.panelW && my >= this.panelY && my < this.panelY + this.panelH)
                || (filterOpen && filterRect().hit(mx, my))
                || (filterDropRect != null && filterDropRect.hit(mx, my));
    }

    public boolean handleOverlayMouseDown(double mx, double my, int button) {
        return this.handleMouseDown(mx, my, button);
    }

    public void handleOverlayMouseDragged(double mx, double my, int button) {
        this.handleDragged(mx, my, button);
    }

    public void handleOverlayMouseUp(double mx, double my, int button) {
        this.handleMouseUp(mx, my, button);
    }

    public boolean handleOverlayScroll(double mx, double my, double delta) {
        return this.handleScroll(mx, my, delta);
    }

    private int overlayKeyAction(int keyCode, int modifiers) {
        if (keyCode == InputConstants.KEY_ESCAPE) {
            if (filterOpen) {
                filterOpen = false;
                resetFilterDrop();
                return 1;
            }
            if (search != null && search.isFocused()) {
                blurSearch();
                return 1;
            }
            return 0;
        }
        if (handleKey(keyCode, modifiers)) return 1;
        if (search != null && search.isFocused()) {
            if (keyCode == 257 || keyCode == 335) {
                blurSearch();
                return 1;
            }
            return 2;
        }
        return 0;
    }

    @Override
    protected void init() {
        super.init();
        if (mini) {
            MiniLayoutStore.load();
            cols = clamp(UniTermConfig.intVal("mini.cols"), 9, 20);
            rows = clamp(UniTermConfig.intVal("mini.rows"), 3, 24);
            cell = CELL;
            railW = 0;
            visibleRows = rows;
            panelX = MiniLayoutStore.x;
            panelY = MiniLayoutStore.y;
            if (panelX < 0) panelX = Math.max(2, this.width - (8 + cols * cell) - 8);
            if (panelY < 0) panelY = 8;
            layout();
        } else {
            cell = CELL;
            railW = 32;
            cols = clamp(UniTermConfig.intVal("terminal.grid_cols"), 9, 20);
            rows = clamp(UniTermConfig.intVal("terminal.grid_rows"), 4, 24);
            layout();
        }

        search = new EditBox(this.font, rectSearch.x(), rectSearch.y(), Math.max(40, rectSearch.w()), 18,
                Component.translatable("xuniterm.ui.search_hint"));
        search.setMaxLength(160);
        search.setBordered(false);
        search.setTextColor(0xFFD9E6EE);
        final boolean keep = mini ? UniTermConfig.flag("mini.keep_query") : UniTermConfig.flag("search.keep_query");
        final String restored = mini ? lastMiniQuery : lastQuery;
        if (keep && restored != null && !restored.isEmpty()) search.setValue(restored);
        search.setResponder(this::onQueryChanged);
        addRenderableWidget(search);
        layout();
        pendingSearchFocus = mini ? UniTermConfig.flag("mini.focus_search") : UniTermConfig.flag("search.focus_on_open");
        refresh();
        if (!mini) {
            applyPendingCraftRecipe();
            refreshCraftData();
        }
        if (!rescanRequested) {
            rescanRequested = true;
            ContainerRescanService.onTerminalOpened(this.minecraft);
        }
        RecipeViewerOverlay.onInit(this);
    }

    private static void clearGhost() {
        optimisticOps.clear();
        transitInvHide.clear();
        ghostCursor = ItemStack.EMPTY;
    }

    private static void hideTransitInv(int inv, int count) {
        if (inv < 0 || count <= 0) return;
        transitInvHide.put(inv, Math.max(transitInvHide.getOrDefault(inv, 0), count));
    }

    private static void clearTransitInv(int inv) {
        if (inv >= 0) transitInvHide.remove(inv);
    }

    private static OptimisticOp beginOptimistic(String identity, ItemStack icon,
                                                int delta, int ghostCount, boolean hideCursor) {
        if (identity == null || identity.isEmpty() || delta == 0) return null;
        final OptimisticOp op = new OptimisticOp(identity, icon, delta, ghostCount, hideCursor);
        optimisticOps.add(op);
        syncGhost();
        return op;
    }

    private static void settleOptimistic(OptimisticOp op) {
        if (op == null) return;
        op.settled = true;
        optimisticOps.remove(op);
        syncGhost();
    }

    private static long optimisticDelta(String identity) {
        if (identity == null) return 0L;
        long d = 0L;
        for (OptimisticOp op : optimisticOps) {
            if (!op.settled && identity.equals(op.identity)) d += op.delta;
        }
        return d;
    }

    private static boolean hasOptimisticStore() {
        for (OptimisticOp op : optimisticOps) {
            if (!op.settled && op.hideCursor) return true;
        }
        return false;
    }

    private static void syncGhost() {
        final long now = System.currentTimeMillis();
        optimisticOps.removeIf(op -> op.settled || now - op.startedMs > 4000L);
        final Minecraft mc = Minecraft.getInstance();
        final ItemStack carried = mc == null || mc.player == null ? ItemStack.EMPTY : MenuSlots.carried(mc);
        ItemStack ghost = ItemStack.EMPTY;
        for (OptimisticOp op : optimisticOps) {
            if (op.ghostCount <= 0 || op.icon.isEmpty()) continue;
            if (!carried.isEmpty() && op.identity.equals(StackIds.identityKey(carried))
                    && carried.getCount() >= op.ghostCount) continue;
            if (ghost.isEmpty() || op.ghostCount > ghost.getCount()) ghost = op.icon;
        }
        ghostCursor = ghost;
    }

    private void applyPendingCraftRecipe() {
        final Minecraft mc = this.minecraft;
        if (mc == null || pendingCraftRecipe == null) return;
        pasteRecipe(pendingCraftRecipe);
        pendingCraftRecipe = null;
    }

    private void pasteRecipe(CraftRecipe recipe) {
        final Minecraft mc = this.minecraft;
        if (mc == null || mc.player == null || recipe == null) return;
        final int size = craftSize;
        if (recipe.gridWidth() > size || recipe.gridHeight() > size) {
            craftStatus = tr("xuniterm.ui.craft.needs_table");
            return;
        }
        final CraftPlan plan = CraftingService.plan(mc, recipe);
        if (plan == null) return;
        final List<CraftInput> inputs = plan.inputs();

        final java.util.Map<String, Integer> missing = new java.util.LinkedHashMap<>();
        for (CraftInput input : inputs) {
            int need = (int) Math.min(64, input.count());
            for (int inv = 0; inv < 36 && need > 0; inv++) {
                final ItemStack st = mc.player.getInventory().getItem(inv);
                if (!st.isEmpty() && input.identityKey().equals(StackIds.identityKey(st))) {
                    need -= Math.min(need, st.getCount());
                }
            }
            if (need > 0) missing.merge(input.identityKey(), need, Integer::sum);
        }
        final int[] index = { 0 };
        final Runnable[] step = new Runnable[1];
        step[0] = () -> {
            while (index[0] < inputs.size()) {
                final CraftInput input = inputs.get(index[0]++);
                final int row = input.gridIndex() / recipe.gridWidth();
                final int col = input.gridIndex() % recipe.gridWidth();
                if (row < 0 || row >= size || col < 0 || col >= size) continue;
                final int need = (int) Math.min(64, input.count());
                int srcInv = -1;
                for (int inv = 0; inv < 36; inv++) {
                    final ItemStack st = mc.player.getInventory().getItem(inv);
                    if (!st.isEmpty() && input.identityKey().equals(StackIds.identityKey(st))) {
                        srcInv = inv;
                        break;
                    }
                }
                if (srcInv < 0) {

                    continue;
                }
                final int amount = Math.min(need, mc.player.getInventory().getItem(srcInv).getCount());
                final boolean started = CraftGridActions.placeFromInventory(mc, row, col, srcInv, amount, (ok, reason, moved) -> {
                    if (!ok) craftStatus = tr("xuniterm.ui.craft.fail") + ": " + reason;
                    step[0].run();
                });
                if (started) return;
                craftStatus = tr("xuniterm.ui.craft.fail") + ": busy";
                return;
            }
            craftStatus = "";
            refresh();
        };
        if (!missing.isEmpty()) {
            craftStatus = "收集材料...";
            if (!CraftingService.gatherForPaste(mc, missing, step[0])) {
                craftStatus = tr("xuniterm.ui.craft.fail") + ": busy";
            }
            return;
        }
        step[0].run();
    }

    private static int clamp(int value, int lo, int hi) {
        return Math.max(lo, Math.min(hi, value));
    }

    private void clampPanel() {
        if (panelW > this.width - 4) panelW = Math.max(200, this.width - 4);
        if (panelH > this.height - 4) panelH = Math.max(110, this.height - 4);
        if (panelX < 2) panelX = 2;
        if (panelY < 2) panelY = 2;
        if (panelX + panelW > this.width - 2) panelX = Math.max(2, this.width - panelW - 2);
        if (panelY + panelH > this.height - 2) panelY = Math.max(2, this.height - panelH - 2);
    }

    private void layout() {
        if (mini) {
            cell = CELL;
            railW = 0;
            cols = clamp(cols, 9, 20);
            rows = clamp(rows, 3, 24);
            visibleRows = rows;
            panelW = 8 + cols * cell;
            panelH = 58 + rows * cell;
            clampPanel();
            gridX = panelX + 4;
            gridY = panelY + 34;
            gridW = cols * cell;
            contentW = gridW;
            rectCollapse = new Rect(panelX + 3, panelY + 1, 13, 14);
            rectClose = new Rect(panelX + panelW - 14, panelY + 1, 13, 14);
            rectTitle = new Rect(panelX + 18, panelY + 1, Math.max(0, panelW - 34), 16);
            rectResize = new Rect(panelX + panelW - 14, panelY + panelH - 14, 14, 14);
        } else {

            cell = CELL;
            railW = 0;
            cols = clamp(cols, 9, 20);
            rows = clamp(rows, 4, 24);
            craftSize = craftTableAvailable ? 3 : 2;
            CraftGridModel.setSize(craftSize);
            contentW = cols * cell;

            final int gridBlockW = contentW + 2 + SCROLL_W;

            final int panelInnerW = gridBlockW;
            panelW = PAD * 2 + panelInnerW;

            final int chromeH = 26 + 12 + 4 * CELL + 12 + (4 * CELL + 2) + 12;
            final int maxH = Math.max(120, this.height - 8);
            final int fitRows = Math.max(1, (maxH - chromeH) / cell);

            visibleRows = Math.min(rows, fitRows);
            panelH = chromeH + visibleRows * cell;

            panelX = (this.width - panelW) / 2;
            panelY = (this.height - panelH) / 2;
            clampPanel();
            railX = Math.max(2, panelX - RAIL_GAP - RAIL_BTN);
            gridX = panelX + PAD + (panelInnerW - gridBlockW) / 2;
            gridY = panelY + 26;
            gridW = contentW;
            scrollX = gridX + contentW + 2;
            rectScroll = new Rect(scrollX, gridY, SCROLL_W, visibleRows * cell);

            final int inventoryW = 9 * CELL;
            invX = panelX + PAD + (panelInnerW - inventoryW) / 2;
            dollY = gridY + visibleRows * cell + 12;
            invY = dollY + 4 * CELL + 12;
            lowerX = invX;
            final int narrow = craftSize == 3 ? 1 : 0;
            avatarX = invX + CELL + (narrow == 1 ? 2 : ARMOR_GAP);
            avatarY = dollY;
            final int lowerRight = invX + inventoryW;
            final int arrowW = narrow == 1 ? 6 : ARROW_W;
            final int arrowGap = narrow == 1 ? 2 : 4;
            final int sideCraftGap = narrow == 1 ? 2 : SIDE_CRAFT_GAP;
            craftOutputX = lowerRight - CRAFT_OUTPUT;
            craftGridX = craftOutputX - arrowGap - arrowW - craftSize * CELL;
            craftGridY = dollY;
            craftOutputY = craftGridY + (craftSize * CELL - CRAFT_OUTPUT) / 2;
            sideColX = craftGridX - sideCraftGap - CELL;

            depositBtnY = dollY + 4 * CELL - BTN_H;
            clearBtnY = depositBtnY;
            depositBtnX = lowerRight - 36;
            clearBtnX = depositBtnX - 2 - 30;
            rectCollapse = null;
            rectClose = null;
            rectResize = new Rect(panelX + panelW - 14, panelY + panelH - 14, 14, 14);
        }
        final int searchW = mini ? Math.max(40, panelW - 8) : Math.max(40, gridW - 56);
        final int searchY = panelY + (mini ? 16 : 4);
        final int searchX = mini ? gridX : gridX + 30;
        if (search != null) {
            search.setX(searchX);
            search.setY(searchY);
            search.setWidth(searchW);
            search.setHeight(18);
        }
        rectSearch = new Rect(searchX, searchY, searchW, 18);
    }

    public void refresh() {
        final Minecraft mc = this.minecraft;
        if (mc == null || mc.player == null) {
            entries = List.of();
            containers = List.of();
            return;
        }
        CraftGridModel.refresh(mc);
        final String query = search == null ? "" : search.getValue();
        if (mini) lastMiniQuery = query; else lastQuery = query;
        if (shiftDown() && !shiftOrderKeys.isEmpty()) {

            final List<TerminalEntry> fresh = TerminalIndex.build(mc, query);
            final Map<String, TerminalEntry> byKey = new LinkedHashMap<>();
            final Map<String, TerminalEntry> oldByKey = new HashMap<>();
            for (TerminalEntry e : entries) oldByKey.put(e.identityKey, e);
            for (TerminalEntry e : fresh) byKey.put(e.identityKey, e);
            final List<TerminalEntry> ordered = new ArrayList<>();
            final List<String> keys = new ArrayList<>();
            for (String key : shiftOrderKeys) {
                final TerminalEntry e = byKey.remove(key);
                if (e != null) {
                    ordered.add(e);
                    keys.add(key);
                } else {
                    final TerminalEntry old = oldByKey.get(key);
                    if (old != null) {
                        ordered.add(new TerminalEntry(old.identityKey, old.itemId, old.displayName,
                                old.modId, old.icon, 0, 0, List.of(), old.favorite, false, old.distance));
                        keys.add(key);
                    }
                }
            }
            for (TerminalEntry e : byKey.values()) {
                ordered.add(e);
                keys.add(e.identityKey);
            }
            entries = List.copyOf(ordered);
            shiftOrderKeys = keys;
        } else {
            entries = TerminalIndex.build(mc, query);
            final List<String> keys = new ArrayList<>(entries.size());
            for (TerminalEntry e : entries) keys.add(e.identityKey);
            shiftOrderKeys = keys;
        }
        final int maxRow = maxRow();
        if (scrollRow > maxRow) scrollRow = maxRow;
        if (scrollRow < 0) scrollRow = 0;
        if (hovered >= entries.size()) hovered = -1;
        refreshContainers(mc);
        if (!mini) craftMatch = CraftGridModel.match(mc);
    }

    private void refreshContainers(Minecraft mc) {
        final List<ContainerRecord> all = new ArrayList<>();
        final String dim = mc.level == null ? "" : mc.level.dimension().location().toString();
        for (ContainerRecord rec : ContainerDatabase.all()) {
            if (!rec.dimension.isEmpty() && !rec.dimension.equals(dim)) continue;
            if (!mc.level.isLoaded(new BlockPos(rec.x, rec.y, rec.z))) continue;
            all.add(rec);
        }
        all.sort((a, b) -> Double.compare(ContainerTargets.distance(mc, a), ContainerTargets.distance(mc, b)));
        containers = List.copyOf(all);
        ContainerRecord match = null;
        if (selected != null) {
            for (ContainerRecord rec : containers) {
                if (rec.key().equals(selected.key())) { match = rec; break; }
            }
        }
        selected = match != null ? match : ContainerTargets.defaultTarget(mc);
    }

    private int maxRow() {
        return Math.max(0, (entries.size() + cols - 1) / cols - visibleRows);
    }

    private void onQueryChanged(String value) {
        if (settingValue) return;
        completionStatus = "";
        tabBase = "";
        tabCandidates = List.of();
        if (shiftDown()) {
            queryDirty = true;
            return;
        }
        queryDirty = false;
        refresh();
        updateSuggestion(value);
        if (UniTermConfig.enumIndex("compat.recipe_viewer") != 0) {
            ClientHooks.get().syncRecipeViewerSearch(value);
        }
    }

    private void updateSuggestion(String value) {
        if (search == null) return;
        if (UniTermConfig.flag("search.complete") && value != null && !value.isEmpty()) {
            final List<String> cands = TerminalIndex.complete(value, this.minecraft);
            if (!cands.isEmpty() && cands.get(0).toLowerCase(Locale.ROOT).startsWith(value.toLowerCase(Locale.ROOT))
                    && cands.get(0).length() > value.length()) {
                search.setSuggestion(cands.get(0).substring(value.length()));
            } else {
                search.setSuggestion("");
            }
        } else {
            search.setSuggestion("");
        }
    }

    private void cycleCompletion() {
        final String value = search.getValue();
        if (tabCandidates.isEmpty() || !value.startsWith(tabBase)) {
            tabBase = value;
            tabCandidates = TerminalIndex.complete(value, this.minecraft);
            tabIndex = 0;
        }
        if (tabCandidates.isEmpty()) return;
        final String pick = tabCandidates.get(tabIndex % tabCandidates.size());
        tabIndex++;
        settingValue = true;
        search.setValue(pick);
        settingValue = false;
        search.setSuggestion("");
        refresh();
        completionStatus = "[" + (((tabIndex - 1) % tabCandidates.size()) + 1) + "/" + tabCandidates.size() + "]";
    }

    public void blurSearch() {
        if (search != null) search.setFocused(false);
        this.setFocused((net.minecraft.client.gui.components.events.GuiEventListener) null);
        MiniTerminalOverlay.syncSearchFocus(this);
    }

    public void focusSearch() {
        if (search != null) {
            this.setFocused(search);
            search.setFocused(true);
        }
        MiniTerminalOverlay.syncSearchFocus(this);
    }

    public void ensureSearchCapture() {
        final boolean focused = search != null && search.isFocused();
        if (focused && !searchCapture) {
            searchCapture = true;
            KeyBinds.captureBegin();
        } else if (!focused && searchCapture) {
            searchCapture = false;
            KeyBinds.captureEnd();
        }
    }

    private boolean handleKey(int keyCode, int modifiers) {
        if (keyCode == InputConstants.KEY_ESCAPE) {
            if (filterOpen) {
                filterOpen = false;
                resetFilterDrop();
                return true;
            }
            if (overlayAttached) {
                if (search != null && search.isFocused()) blurSearch();
                return true;
            }
            onClose();
            return true;
        }
        if (search != null && search.isFocused() && keyCode == InputConstants.KEY_TAB && UniTermConfig.flag("search.complete")) {
            cycleCompletion();
            return true;
        }
        if (keyCode == InputConstants.KEY_PAGEDOWN) {
            scrollRow = Math.min(maxRow(), scrollRow + visibleRows);
            return true;
        }
        if (keyCode == InputConstants.KEY_PAGEUP) {
            scrollRow = Math.max(0, scrollRow - visibleRows);
            return true;
        }
        if (search != null && !search.isFocused()) {
            if (keyCode == InputConstants.KEY_R) { refresh(); return true; }

            final AbstractContainerMenu hoverMenu = this.minecraft == null || this.minecraft.player == null
                    ? null : this.minecraft.player.containerMenu;
            final int hoverSlot = hoveredMenuSlot(hoverMenu);
            final boolean hoverValid = hoverMenu != null && hoverSlot >= 0 && hoverSlot < hoverMenu.slots.size();
            final boolean hoverItem = hoverValid && !hoverMenu.slots.get(hoverSlot).getItem().isEmpty();
            if (keyCode == InputConstants.KEY_F) {

                if (hoverValid && !shiftDown()) {
                    MenuSlots.clickScreenSlot(this.minecraft, this.overlayHost, hoverMenu, hoverSlot, 40, ClickType.SWAP);
                    sound();
                } else {
                    toggleFavoriteHovered();
                }
                return true;
            }

            if (hoverValid && keyCode >= InputConstants.KEY_1 && keyCode <= InputConstants.KEY_9) {
                MenuSlots.clickScreenSlot(this.minecraft, this.overlayHost, hoverMenu, hoverSlot,
                        keyCode - InputConstants.KEY_1, ClickType.SWAP);
                sound();
                return true;
            }
            if (hoverItem) {
                if (keyCode == InputConstants.KEY_Q) {
                    MenuSlots.clickScreenSlot(this.minecraft, this.overlayHost, hoverMenu, hoverSlot,
                            Screen.hasControlDown() ? 1 : 0, ClickType.THROW);
                    sound();
                    return true;
                }
            }
            if (keyCode == InputConstants.KEY_Q && !MenuSlots.carried(this.minecraft).isEmpty()) {

                MenuSlots.clickScreenSlot(this.minecraft, this.overlayHost, hoverMenu, -999,
                        Screen.hasControlDown() ? 1 : 0, ClickType.THROW);
                sound();
            }
            if (keyCode == InputConstants.KEY_U) { openRecipeViewer(false); return true; }
            if (keyCode == InputConstants.KEY_I) { openRecipeViewer(true); return true; }
        }
        return false;
    }

    private int hoveredMenuSlot(AbstractContainerMenu menu) {
        if (mini || menu == null || lastMouseX < 0) return -1;
        int slot = invSlotAt(lastMouseX, lastMouseY);
        if (slot >= 0) return slot;
        slot = armorSlotAt(lastMouseX, lastMouseY);
        if (slot >= 0) return slot;
        return offhandSlotAt(lastMouseX, lastMouseY);
    }

    private int gridCellIndexAt(double mx, double my) {
        if (mx < gridX || my < gridY) return -1;
        final int c = (int) ((mx - gridX) / cell);
        final int r = (int) ((my - gridY) / cell);
        if (c < 0 || c >= cols || r < 0 || r >= visibleRows) return -1;
        return (scrollRow + r) * cols + c;
    }

    private int entryAt(double mx, double my) {
        final int index = gridCellIndexAt(mx, my);
        return index >= 0 && index < entries.size() ? index : -1;
    }

    private int menuSlotAt(double mx, double my) {
        int slot = invSlotAt(mx, my);
        if (slot >= 0) return slot;
        slot = armorSlotAt(mx, my);
        if (slot >= 0) return slot;
        return offhandSlotAt(mx, my);
    }

    private int invSlotAt(double mx, double my) {
        if (mini || this.minecraft == null || this.minecraft.player == null) return -1;
        final int c = (int) ((mx - invX) / CELL);
        if (c < 0 || c > 8) return -1;
        final int r = (int) ((my - invY) / CELL);
        final int inv;
        if (r >= 0 && r <= 2) inv = 9 + r * 9 + c;
        else if (r == 3) inv = c;
        else return -1;
        return MenuSlots.menuSlotForInv(this.minecraft.player.containerMenu, inv);
    }

    private int craftGridCellAt(double mx, double my) {
        if (mini || mx < craftGridX || my < craftGridY) return -1;
        final int c = (int) ((mx - craftGridX) / CELL);
        final int r = (int) ((my - craftGridY) / CELL);
        if (c < 0 || c >= craftSize || r < 0 || r >= craftSize) return -1;
        return r * craftSize + c;
    }

    private int armorSlotAt(double mx, double my) {
        if (mini) return -1;
        final int c = (int) ((mx - invX) / CELL);
        final int r = (int) ((my - dollY) / CELL);
        if (c != 0 || r < 0 || r > 3) return -1;
        final List<Integer> armor = armorMenuSlots();
        return r < armor.size() ? armor.get(r) : -1;
    }

    private int offhandSlotAt(double mx, double my) {
        if (mini) return -1;
        final int offY = sideOffhandY();
        if (mx < sideColX || mx >= sideColX + CELL || my < offY || my >= offY + CELL) return -1;
        return offhandMenuSlot();
    }

    private int sideOffhandY() {
        return dollY + 3 * CELL;
    }

    private List<Integer> armorMenuSlots() {
        final List<Integer> out = new ArrayList<>();
        final AbstractContainerMenu menu = this.minecraft == null || this.minecraft.player == null
                ? null : this.minecraft.player.containerMenu;
        if (menu == null) return out;
        for (int i = 0; i < menu.slots.size(); i++) {
            final Slot s = menu.slots.get(i);
            if (s.container == this.minecraft.player.getInventory()
                    && s.getContainerSlot() >= 36 && s.getContainerSlot() <= 39) out.add(i);
        }
        return out;
    }

    private int offhandMenuSlot() {
        final AbstractContainerMenu menu = this.minecraft == null || this.minecraft.player == null
                ? null : this.minecraft.player.containerMenu;
        if (menu == null) return -1;
        for (int i = 0; i < menu.slots.size(); i++) {
            final Slot s = menu.slots.get(i);
            if (s.container == this.minecraft.player.getInventory() && s.getContainerSlot() == 40) return i;
        }
        return -1;
    }

    private boolean handleMouseDown(double mx, double my, int button) {
        XutLog.debug("terminal mouse down " + mx + "," + my + " button=" + button + " screen=" + width + "x" + height);
        if (filterOpen && handleFilterMouseDown(mx, my, button)) return true;
        if (mini) {
            if (rectCollapse != null && rectCollapse.hit(mx, my)) {
                if (overlayAttached) MiniTerminalOverlay.collapseOverlay();
                else onClose();
                return true;
            }
            if (rectClose != null && rectClose.hit(mx, my)) { closeFromUser(); return true; }
            if (button == 0 && rectResize != null && rectResize.hit(mx, my)) { beginResize(mx, my); return true; }
            if (button == 0 && rectTitle != null && rectTitle.hit(mx, my)) {
                draggingPanel = true; dragDx = (int) mx - panelX; dragDy = (int) my - panelY;
                return true;
            }
        } else if (button == 0 && rectResize != null && rectResize.hit(mx, my)) {
            beginResize(mx, my);
            return true;
        }
        if (!mini && button == 0 && rectScroll != null && rectScroll.hit(mx, my)) {
            scrolling = true;
            updateScrollFromMouse(my);
            return true;
        }
        if (rectSearch != null && rectSearch.hit(mx, my)) {
            focusSearch();
            return true;
        }
        if (!mini && this.minecraft != null && this.minecraft.player != null) {
            final AbstractContainerMenu menu = this.minecraft.player.containerMenu;
            if (rectCraftProduct != null && rectCraftProduct.hit(mx, my)) {
                takeCraftProduct();
                sound();
                return true;
            }
            final int craftCell = craftGridCellAt(mx, my);

            if (craftCell >= 0 && !PointerModel.active()) {
                final CraftGridModel.Cell cell = CraftGridModel.resolve(this.minecraft,
                        craftCell / craftSize, craftCell % craftSize);
                beginInvPress(mx, my, cell == null ? ItemStack.EMPTY
                        : CraftGridModel.iconForIdentity(this.minecraft, cell.identityKey()), null, -1, button, shiftDown());
                invPressCraftCell = craftCell;
                return true;
            }
            if (!PointerModel.active()) {
                final int armorSlot = armorSlotAt(mx, my);
                if (armorSlot >= 0) {
                    MenuSlots.clickScreenSlot(this.minecraft, this.overlayHost, menu, armorSlot, button, ClickType.PICKUP);
                    sound();
                    return true;
                }
                final int offhandSlot = offhandSlotAt(mx, my);
                if (offhandSlot >= 0) {
                    MenuSlots.clickScreenSlot(this.minecraft, this.overlayHost, menu, offhandSlot, button, ClickType.PICKUP);
                    sound();
                    return true;
                }
            }
        }
        final String action = buttonAt(mx, my);
        if (action != null) {
            perform(action);
            sound();
            return true;
        }
        final int inv = invSlotAt(mx, my);
        final int index = inv < 0 ? entryAt(mx, my) : -1;
        if (!mini && this.minecraft != null && this.minecraft.player != null) {
            final AbstractContainerMenu menu = this.minecraft.player.containerMenu;

            if ((button == 0 || button == 1) && !shiftDown() && PointerModel.active()) {
                final int menuSlot = menuSlotAt(mx, my);
                final int gridIndex = menuSlot < 0 ? gridCellIndexAt(mx, my) : -1;
                final int downCraft = craftGridCellAt(mx, my);
                if (menuSlot >= 0 || gridIndex >= 0 || downCraft >= 0) {

                    final long now = System.currentTimeMillis();
                    final boolean dbl = button == 0 && menuSlot >= 0
                            && menuSlot == lastInvClickSlot && now - lastInvClickMs < 250L;
                    lastInvClickSlot = menuSlot;
                    lastInvClickMs = now;
                    if (dbl) {
                        MenuSlots.clickScreenSlot(this.minecraft, this.overlayHost, menu, menuSlot, 0,
                                ClickType.PICKUP_ALL);
                        sound();
                        return true;
                    }
                    pointerDrag = true;
                    pointerDragButton = button;
                    pointerDragMoved = false;
                    pointerDownGridIndex = gridIndex;
                    pointerDragStartCraft = downCraft;
                    pointerDragMenuSlots.clear();
                    pointerDragEntries.clear();
                    pointerDragCraftCells.clear();
                    pointerDragMenu = menu;
                    pointerDragContainerId = menu.containerId;
                    if (downCraft >= 0) pointerDragCraftCells.add(downCraft);
                    if (menuSlot >= 0) pointerDragMenuSlots.add(menuSlot);
                    else if (gridIndex >= 0 && gridIndex < entries.size()) pointerDragEntries.add(gridIndex);
                    updateDragPreview(mx, my);
                    return true;
                }
            }

            if (inv >= 0 && shiftDown() && button == 1 && menu.getCarried().isEmpty()) {
                final ItemStack src = menu.slots.get(inv).getItem();
                if (!src.isEmpty()) {
                    TerminalActions.storeInventoryCount(MenuSlots.invIndexForMenuSlot(menu, inv), 1,
                            (ok, reason, moved) -> { if (ok) refresh(); });
                    return true;
                }
            }

            if (inv >= 0 && shiftDown() && button == 0 && menu.getCarried().isEmpty()) {
                final ItemStack src = menu.slots.get(inv).getItem();
                final int invIndex = MenuSlots.invIndexForMenuSlot(menu, inv);
                if (!src.isEmpty() && invIndex >= 0) {
                    shiftDrag = true;
                    shiftSlots.clear();
                    shiftSlots.add(invIndex);
                    return true;
                }
            }

            if (inv >= 0 && (button == 0 || button == 1) && !shiftDown() && menu.getCarried().isEmpty()) {
                final ItemStack src = menu.slots.get(inv).getItem();
                if (!src.isEmpty()) {
                    beginInvPress(mx, my, src, null, inv, button, false);
                    return true;
                }
            }
        }
        if (inv >= 0) {
            if (this.minecraft != null && this.minecraft.player != null) {
                final AbstractContainerMenu menu = this.minecraft.player.containerMenu;
                final long now = System.currentTimeMillis();
                final boolean dbl = button == 0 && inv == lastInvClickSlot && now - lastInvClickMs < 250L;
                lastInvClickSlot = inv;
                lastInvClickMs = now;
                if (dbl && !menu.getCarried().isEmpty()) {

                    MenuSlots.clickScreenSlot(this.minecraft, this.overlayHost, menu, inv, 0, ClickType.PICKUP_ALL);
                } else {
                    MenuSlots.clickScreenSlot(this.minecraft, this.overlayHost, menu, inv, button, ClickType.PICKUP);
                }
                sound();
            }
            return true;
        }
        if (index >= 0 && index < entries.size()) {
            blurSearch();
            beginInvPress(mx, my, entries.get(index).icon, entries.get(index), -1, button, shiftDown());
            return true;
        }
        if (mx >= panelX && mx < panelX + panelW && my >= panelY && my < panelY + panelH) {

            blurSearch();
            return true;
        }

        if (!mini && this.minecraft != null && this.minecraft.player != null) {
            final AbstractContainerMenu menu = this.minecraft.player.containerMenu;
            if (!menu.getCarried().isEmpty()) {
                dropCarriedToWorld(menu, button);
                return true;
            }
        }
        return false;
    }

    private void dropCarriedToWorld(AbstractContainerMenu menu, int button) {
        final Minecraft mc = this.minecraft;
        if (mc == null || mc.player == null || mc.gameMode == null || menu == null) return;
        try {
            mc.gameMode.handleInventoryMouseClick(menu.containerId, -999, button == 1 ? 1 : 0, ClickType.PICKUP, mc.player);
        } catch (Throwable t) {
            XutLog.warn("drop carried failed: " + t);
        }
    }

    private void updateScrollFromMouse(double my) {
        if (rectScroll == null) return;
        final int totalRows = Math.max(visibleRows, (entries.size() + cols - 1) / cols);
        if (totalRows <= visibleRows) return;
        final int track = rectScroll.h();
        final int thumbH = Math.max(10, track * visibleRows / totalRows);
        final double ratio = (my - rectScroll.y() - thumbH / 2.0) / Math.max(1, track - thumbH);
        scrollRow = clamp((int) Math.round(ratio * (totalRows - visibleRows)), 0, totalRows - visibleRows);
    }

    private void beginResize(double mx, double my) {
        resizingPanel = true;
        resizeStartCols = cols;
        resizeStartRows = rows;
        resizeStartX = (int) mx;
        resizeStartY = (int) my;
    }

    private void closeFromUser() { onClose(); }

    private boolean handleMouseUp(double mx, double my, int button) {
        if (pointerDrag) {
            pointerDrag = false;
            final int dragButton = pointerDragButton;
            final boolean moved = pointerDragMoved;
            final int downGrid = pointerDownGridIndex;
            final List<Integer> slots = new ArrayList<>(pointerDragMenuSlots);
            final List<Integer> hitEntries = new ArrayList<>(pointerDragEntries);
            final List<Integer> craftCells = new ArrayList<>(pointerDragCraftCells);
            final Minecraft mc = this.minecraft;
            final AbstractContainerMenu menu = mc == null || mc.player == null ? null : mc.player.containerMenu;
            final boolean sameMenu = menu != null && pointerDragMenu == menu && pointerDragContainerId == menu.containerId;
            pointerDragMenuSlots.clear();
            pointerDragEntries.clear();
            pointerDragCraftCells.clear();
            pointerDragMenu = null;
            pointerDragContainerId = -1;
            pointerDownGridIndex = -1;
            pointerDragStartCraft = -1;
            clearPreview();
            if (!sameMenu) {

                if (mc != null && mc.player != null && PointerModel.active()) {
                    CarryHandoff.flushCursorToInventory(mc);
                }
                return true;
            }
            if (moved && craftCells.size() >= 2) {
                CraftGridActions.placeFromCursorMany(mc, craftCells, dragButton, (ok, reason, movedCount) -> {
                    if (!ok && PointerModel.active() && InteractionEngine.isBusy()) {
                        CarryHandoff.flushCursorToInventory(mc);
                    }
                    refresh();
                });
            } else if (moved && slots.size() >= 2) {
                distributeCarriedToMenuSlots(menu, slots, dragButton);
            } else if (moved && hitEntries.size() >= 2) {
                distributeCarriedToEntries(hitEntries, dragButton);
            } else if (downGrid >= 0) {
                final boolean one = dragButton == 1;
                if (downGrid < entries.size()) {
                    storePointerToEntry(entries.get(downGrid), one, true);
                } else {
                    TerminalActions.storePointerToNearby(one, (ok, reason, movedCount) -> {
                        if (ok) message("xuniterm.ui.store.ok", Component.literal(String.valueOf(movedCount)), Component.literal(""));
                        refresh();
                    });
                }
            } else if (slots.size() == 1 && menu != null) {
                final int slot = slots.get(0);

                if (!InteractionEngine.clickActiveSessionSlot(slot, dragButton)) {
                    MenuSlots.clickScreenSlot(mc, this.overlayHost, menu, slot, dragButton, ClickType.PICKUP);
                }
            } else if (craftCells.size() == 1 && menu != null) {
                final int cell = craftCells.get(0);
                CraftGridActions.placeFromCursor(mc, cell / craftSize, cell % craftSize, dragButton == 1,
                        (ok, reason, movedCount) -> {
                            if (!ok && PointerModel.active() && InteractionEngine.isBusy()) {
                                CarryHandoff.flushCursorToInventory(mc);
                            }
                            refresh();
                        });
            }
            sound();
            return true;
        }
        if (shiftDrag) {
            shiftDrag = false;
            final List<Integer> invs = new ArrayList<>(shiftSlots);
            shiftSlots.clear();
            if (this.minecraft != null && this.minecraft.player != null && !invs.isEmpty()) {
                if (invs.size() == 1) {

                    final int inv = invs.get(0);
                    if (TerminalActions.canStoreInventoryStack(inv)) {
                        TerminalActions.storeInventoryStack(inv, (success, reason, moved) -> {
                            if (success) message("xuniterm.ui.store.ok", Component.literal(String.valueOf(moved)), Component.literal(""));
                            refresh();
                        });
                    }
                } else {

                    TerminalActions.storeInventoryIndices(invs, (success, reason, moved) -> {
                        if (success && moved > 0) message("xuniterm.ui.store.ok", Component.literal(String.valueOf(moved)), Component.literal(""));
                        refresh();
                    });
                }
            }
            return true;
        }
        if (invPress) {
            final boolean dragged = invDrag;
            final int craftCell = craftGridCellAt(mx, my);
            final int invSlot = invSlotAt(mx, my);
            final AbstractContainerMenu menu = this.minecraft == null || this.minecraft.player == null
                    ? null : this.minecraft.player.containerMenu;
            XutLog.debug("inv mouse up " + mx + "," + my + " drag=" + dragged + " craft=" + craftCell
                    + " inv=" + invSlot + " entry=" + (invPressEntry != null) + " src=" + invPressMenuSlot
                    + " craftSrc=" + invPressCraftCell);

            if (invPressMenu != null && menu != invPressMenu) {
                resetInvPress();
                clearPreview();
                return true;
            }
            if (invPressMenuSlot >= 0 && (menu == null || invPressMenuSlot >= menu.slots.size())) {
                resetInvPress();
                clearPreview();
                return true;
            }
            if (invPressCraftCell >= 0) {
                if (dragged) {
                    final int srcCell = invPressCraftCell;
                    if (craftCell >= 0 && craftCell != srcCell) {
                        moveCraftCellToCell(srcCell, craftCell);
                    } else if (invSlot >= 0) {

                        CraftGridActions.takeFromCell(this.minecraft, srcCell / craftSize, srcCell % craftSize,
                                1, true, (ok, reason, moved) -> refresh());
                        sound();
                    }
                } else if (PointerModel.active()) {
                    CraftGridActions.placeFromCursor(this.minecraft, invPressCraftCell / craftSize,
                            invPressCraftCell % craftSize, invPressButton == 1, (ok, reason, moved) -> {
                                if (!ok) craftStatus = tr("xuniterm.ui.craft.fail") + ": " + reason;
                                refresh();
                            });
                    sound();
                } else {
                    CraftGridActions.takeFromCell(this.minecraft, invPressCraftCell / craftSize,
                            invPressCraftCell % craftSize, invPressButton, invPressShift, (ok, reason, moved) -> {
                                if (!ok && !"empty".equals(reason)) craftStatus = tr("xuniterm.ui.craft.fail") + ": " + reason;
                                refresh();
                            });
                    sound();
                }
                resetInvPress();
                return true;
            }
            if (dragged && menu != null) {
                if (craftCell >= 0) {
                    if (invPressMenuSlot >= 0) {
                        final ItemStack src = menu.slots.get(invPressMenuSlot).getItem();
                        if (!src.isEmpty()) {
                            final int amount = invPressButton == 1 ? 1 : src.getCount();
                            CraftGridActions.placeFromInventory(this.minecraft, craftCell / craftSize,
                                    craftCell % craftSize, MenuSlots.invIndexForMenuSlot(menu, invPressMenuSlot),
                                    amount, (ok, reason, moved) -> {
                                        if (!ok) craftStatus = tr("xuniterm.ui.craft.fail") + ": " + reason;
                                        refresh();
                                    });
                            sound();
                        }
                    } else if (invPressEntry != null) {
                        takeEntryThenPlaceToCell(invPressEntry, craftCell);
                        sound();
                    }
                } else if (invPressEntry == null && invPressMenuSlot >= 0 && !backpackDragSlots.isEmpty()) {

                    splitDragAcrossBackpack(menu, invPressButton);
                    sound();
                }
                resetInvPress();
                return true;
            }
            if (invPressEntry != null) {
                blurSearch();
                onEntryClick(invPressEntry, invPressButton, invPressShift);
            } else if (invPressMenuSlot >= 0 && menu != null) {
                lastInvClickSlot = invPressMenuSlot;
                lastInvClickMs = System.currentTimeMillis();
                MenuSlots.clickScreenSlot(this.minecraft, this.overlayHost, menu, invPressMenuSlot,
                        invPressButton == 1 ? 1 : 0, ClickType.PICKUP);
                sound();
            }
            resetInvPress();
            return true;
        }
        if (filterDragging) {
            filterDragging = false;
            MiniLayoutStore.save();
            return false;
        }
        if (scrolling) {
            scrolling = false;
            return false;
        }
        boolean savePosition = false;
        if (draggingPanel) {
            draggingPanel = false;
            savePosition = mini;
        }
        if (resizingPanel) {
            resizingPanel = false;
            if (mini) {
                UniTermConfig.setInt("mini.cols", cols);
                UniTermConfig.setInt("mini.rows", rows);
            } else {
                UniTermConfig.setInt("terminal.grid_cols", cols);
                UniTermConfig.setInt("terminal.grid_rows", rows);
            }
            savePosition = savePosition || mini;
            layout();
        }
        if (savePosition) {
            MiniLayoutStore.x = panelX;
            MiniLayoutStore.y = panelY;
            MiniLayoutStore.save();
        }
        return false;
    }

    private boolean handleDragged(double mx, double my, int button) {
        if (scrolling) {
            updateScrollFromMouse(my);
            return true;
        }
        if (pointerDrag) {
            pointerDragMoved = true;
            final int menuSlot = menuSlotAt(mx, my);
            final int craftCell = craftGridCellAt(mx, my);
            if (craftCell >= 0) pointerDragCraftCells.add(craftCell);
            if (menuSlot >= 0) pointerDragMenuSlots.add(menuSlot);
            else {
                final int gridIndex = entryAt(mx, my);
                if (gridIndex >= 0) pointerDragEntries.add(gridIndex);
            }
            updateDragPreview(mx, my);
            return true;
        }
        if (shiftDrag && this.minecraft != null && this.minecraft.player != null) {

            final int inv = invSlotAt(mx, my);
            final int invIndex = inv < 0 ? -1 : MenuSlots.invIndexForMenuSlot(this.minecraft.player.containerMenu, inv);
            if (invIndex >= 0) shiftSlots.add(invIndex);
            updateDragPreview(mx, my);
            return true;
        }
        if (invPress) {
            if (!invDrag) {
                final double dx = mx - invPressX;
                final double dy = my - invPressY;
                if (dx * dx + dy * dy > 9.0D) {
                    invDrag = true;
                    blurSearch();
                }
            }
            if (invDrag && invPressEntry == null && invPressMenuSlot >= 0) {
                final int inv = invSlotAt(mx, my);
                if (inv >= 0 && inv != invPressMenuSlot) backpackDragSlots.add(inv);
            }
            updateDragPreview(mx, my);
            return true;
        }
        if (filterDragging) {
            filterX = clamp((int) mx - filterDragDx, 2, Math.max(2, this.width - FILTER_W - 2));
            filterY = clamp((int) my - filterDragDy, 2, Math.max(2, this.height - FILTER_H - 2));
            MiniLayoutStore.filterX = filterX;
            MiniLayoutStore.filterY = filterY;
            return true;
        }
        if (mini && draggingPanel) {
            panelX = (int) mx - dragDx;
            panelY = (int) my - dragDy;
            clampPanel();
            layout();
            return true;
        }
        if (resizingPanel) {
            final int minRows = mini ? 3 : 4;
            final int maxRows = mini ? 24 : 24;
            final int nc = clamp(resizeStartCols + (int) Math.round((mx - resizeStartX) / (double) cell), 9, 20);
            final int nr = clamp(resizeStartRows + (int) Math.round((my - resizeStartY) / (double) cell), minRows, maxRows);
            if (nc != cols || nr != rows) {
                cols = nc;
                rows = nr;
                layout();
            }
            return true;
        }
        return false;
    }

    private boolean handleScroll(double mx, double my, double delta) {
        if (mini && (mx < panelX || mx >= panelX + panelW || my < panelY || my >= panelY + panelH)) return false;
        if (filterOpen && filterRect().hit(mx, my)) return true;
        scrollRow = Math.max(0, Math.min(maxRow(), scrollRow + (delta > 0 ? -1 : 1)));
        return true;
    }

    private void onEntryClick(TerminalEntry entry, int button, boolean shift) {
        if (entry.firstUsableSource() == null) {
            final TerminalEntry.Source invSrc = entry.firstInventorySource();
            if (invSrc != null && QuickShulkerService.isShulkerStack(entry.icon)
                    && QuickShulkerService.openInventoryIndex(this.minecraft, invSrc.slot)) {
                sound();
                return;
            }
        }
        if (!entry.reachable) {

            highlight(entry);
            return;
        }
        if (button != 0 && button != 1) return;
        if (PointerModel.active()) {

            if (PointerModel.stack(this.minecraft).isEmpty()) { clearGhost(); return; }
            storePointerToEntry(entry, button == 1, true);
            return;
        }

        final int mode = button == 1 ? TerminalActions.HALF : TerminalActions.WHOLE;

        final int maxStack = entry.icon == null || entry.icon.isEmpty() ? 64 : Math.max(1, entry.icon.getMaxStackSize());
        final int available = (int) Math.max(0, Math.min(entry.reachableCount, maxStack));
        final int ghostCount = mode == TerminalActions.HALF ? (int) Math.max(1, (available + 1L) / 2L) : available;
        final int optimisticTake = Math.min(ghostCount, maxStack);
        final OptimisticOp op = optimisticTake > 0
                ? beginOptimistic(entry.identityKey, entry.icon, -optimisticTake, optimisticTake, false) : null;
        final boolean started = TerminalActions.takeMerged(entry, mode, !shift, (success, reason, moved) -> {
            settleOptimistic(op);
            if (success) {
                message("xuniterm.ui.take.ok", Component.literal(entry.displayName), Component.literal(String.valueOf(moved)));
            } else if ("item_missing".equals(reason)) {
                message("xuniterm.ui.take.missing");
            } else if (!"unreachable".equals(reason) && !"busy".equals(reason)) {
                message("xuniterm.ui.take.fail", Component.literal(reason));
            }
            refresh();
        });
        if (!started) settleOptimistic(op);
    }

    private TerminalEntry.Source findStoreTarget(TerminalEntry entry, String identityKey, int maxStack, int amount) {
        if (identityKey == null || identityKey.isEmpty()) return null;
        for (TerminalEntry.Source s : entry.sources) {
            if (s.record == null || !s.reachable) continue;
            if (ContainerTargets.capacity(s.record, identityKey, maxStack, true) >= amount) return s;
        }
        return null;
    }

    private void highlight(TerminalEntry entry) {
        final TerminalEntry.Source src = entry.firstContainerSource();
        if (src == null || src.record == null) return;
        XutHighlightBridge.highlightParts(src.record, entry.itemId, entry.displayName + " ×" + entry.totalCount);
    }

    private void toggleFavoriteHovered() {
        if (hovered < 0 || hovered >= entries.size()) return;
        final TerminalEntry entry = entries.get(hovered);
        final String result = TerminalIndex.toggleFavorite(entry.itemId);
        message("added".equals(result) ? "xuniterm.ui.favorite.added" : "xuniterm.ui.favorite.removed",
                Component.literal(entry.displayName));
        refresh();
    }

    public void message(String key, Object... args) {
        final Minecraft mc = this.minecraft;
        if (mc != null && mc.player != null) {
            mc.player.displayClientMessage(Component.translatable(key, args), false);
        }
    }

    private void sound() {
        if (!UniTermConfig.flag("ui.sounds")) return;
        try {
            final Minecraft mc = this.minecraft;
            if (mc != null) mc.getSoundManager().play(SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
        } catch (Throwable ignored) {

        }
    }

    private GuiTheme theme() {
        final GuiTheme base = UniTermConfig.enumIndex("ui.theme") == 1 ? GuiTheme.terminalLight() : GuiTheme.terminalDark();
        final int opacity = clamp(UniTermConfig.intVal("ui.opacity"), 30, 100);
        final int alpha = Math.round(255.0F * opacity / 100.0F);
        return GuiTheme.builder()
                .background(withAlpha(base.background(), alpha))
                .panel(withAlpha(base.panel(), alpha))
                .panelAlt(withAlpha(base.panelAlt(), Math.min(255, alpha + 10)))
                .border(base.border())
                .text(base.text())
                .textMuted(base.textMuted())
                .accent(accentColor(base.accent()))
                .danger(base.danger())
                .rowHeight(base.rowHeight())
                .radius(panelRadius())
                .scrollbarWidth(base.scrollbarWidth())
                .build();
    }

    private static int panelRadius() {
        return clamp(UniTermConfig.intVal("ui.radius"), 0, 12);
    }

    private static int accentColor(int base) {
        return switch (UniTermConfig.enumIndex("ui.accent")) {
            case 1 -> 0xFF4FA37A;
            case 2 -> 0xFF8E6FC9;
            case 3 -> 0xFFC9A24F;
            case 4 -> 0xFFC96060;
            default -> base;
        };
    }

    private static int withAlpha(int argb, int alpha) {
        final int a = Math.max(0, Math.min(255, alpha));
        return (a << 24) | (argb & 0x00FFFFFF);
    }

    private String tr(String key, Object... args) {
        return Component.translatable(key, args).getString();
    }

    private void perform(String action) {
        final Minecraft mc = this.minecraft;
        if (mc == null || mc.player == null) return;
        lastAction = action;
        lastActionMs = System.currentTimeMillis();
        switch (action) {
            case "filter_settings" -> { filterOpen = !filterOpen; if (filterOpen) ensureFilterPosition(); blurSearch(); }
            case "filter_close" -> { filterOpen = false; resetFilterDrop(); }
            case "sort_run" -> runSort(mc);
            case "sort_stop" -> { GlobalSortService.requestStop(); message("xuniterm.ui.sort.stopped"); }
            case "sort_deposit" -> {
                final ContainerRecord target = selected != null ? selected : ContainerTargets.defaultTarget(mc);
                if (target == null) { message("xuniterm.ui.take.fail", Component.literal("no_target")); return; }
                TerminalActions.depositAll(target, done("xuniterm.ui.deposit.done"));
            }
            case "open_settings" -> {
                final Screen config = UniTermClient.configScreen(modalParent());
                if (config != null && config != modalParent()) openModal(config);
            }
            case "craft_clear" -> clearCraftGrid(mc);
            case "mini_fix_screen" -> {

                final Screen host = hostScreen();
                if (host == null) { message("xuniterm.ui.screen.none"); return; }
                final String id = host.getClass().getName();
                final List<String> list = new ArrayList<>(UniTermConfig.list("mini.screens"));
                if (list.contains(id)) {
                    list.remove(id);
                    UniTermConfig.setList("mini.screens", list);
                    message("xuniterm.ui.screen.disabled", Component.literal(id));
                } else {
                    list.add(id);
                    UniTermConfig.setList("mini.screens", list);
                    message("xuniterm.ui.screen.fixed", Component.literal(id));
                }
                refresh();
            }
            case "cols_dec" -> { cols = clamp(cols - 1, 9, 20); UniTermConfig.setInt("mini.cols", cols); layout(); }
            case "cols_inc" -> { cols = clamp(cols + 1, 9, 20); UniTermConfig.setInt("mini.cols", cols); layout(); }
            case "rows_dec" -> { rows = clamp(rows - 1, 3, 24); UniTermConfig.setInt("mini.rows", rows); layout(); }
            case "rows_inc" -> { rows = clamp(rows + 1, 3, 24); UniTermConfig.setInt("mini.rows", rows); layout(); }
            case "mini_reset" -> {
                MiniLayoutStore.reset();
                UniTermConfig.setInt("mini.cols", 9);
                UniTermConfig.setInt("mini.rows", 4);
                cols = 9; rows = 4;
                panelX = Math.max(2, this.width - (8 + cols * cell) - 8);
                panelY = 8;
                layout();
            }
            default -> { }
        }
    }

    private void refreshCraftData() {
        final Minecraft mc = this.minecraft;
        if (mc == null || mc.player == null || mini) {
            craftTableAvailable = false;
            craftTablePos = null;
            craftMatch = null;
            return;
        }
        final BlockPos found = CraftingService.findTable(mc);
        final boolean available = found != null;
        if (available != craftTableAvailable) {
            craftTableAvailable = available;
            layout();
        }
        craftTablePos = found;
        craftMatch = CraftGridModel.match(mc);
    }

    private void takeCraftProduct() {
        final Minecraft mc = this.minecraft;
        if (mc == null || mc.player == null) return;
        craftStatus = "";
        final boolean started = CraftGridActions.craftOnce(mc, craftSize, craftTablePos, (ok, reason, moved) -> {
            if (!ok) {
                craftStatus = tr("xuniterm.ui.craft.fail") + ": " + reason;
            } else {
                craftStatus = "";
            }
            refresh();
            refreshCraftData();
        });
        if (!started) craftStatus = tr("xuniterm.ui.craft.fail") + ": busy";
        sound();
    }

    private void clearCraftGrid(Minecraft mc) {
        if (mini || mc.player == null) return;
        CraftGridActions.unbindAll(mc);
        CraftGridActions.clearPlayerCraft(mc, (ok, reason, moved) -> refresh());
        refresh();
        sound();
    }

    private void storePointerToEntry(TerminalEntry entry, boolean one, boolean reportMessage) {
        final ItemStack held = PointerModel.stack(this.minecraft);
        if (held.isEmpty()) return;
        final String heldKey = StackIds.identityKey(held);
        final String heldName = held.getHoverName().getString();
        final int want = one ? 1 : held.getCount();
        int cap = 0;
        for (TerminalEntry.Source s : entry.sources) {
            if (s.record == null || !s.reachable) continue;
            cap += ContainerTargets.capacity(s.record, heldKey, Math.max(1, held.getMaxStackSize()), true);
        }
        final int optimisticStore = Math.min(want, cap);
        final OptimisticOp op = optimisticStore > 0
                ? beginOptimistic(heldKey, held, optimisticStore, 0, optimisticStore >= want) : null;
        final boolean started = TerminalActions.storePointerMerged(entry, one, (success, reason, moved) -> {
            settleOptimistic(op);
            if (success && reportMessage) {
                message("xuniterm.ui.store.ok", Component.literal(heldName), Component.literal(String.valueOf(moved)));
            }
            refresh();
        });
        if (!started) settleOptimistic(op);
    }

    private void takeEntryThenPlaceToCell(TerminalEntry entry, int craftCell) {
        final Minecraft mc = this.minecraft;
        if (mc == null || mc.player == null) return;
        final int want = (int) Math.min(entry.icon == null || entry.icon.isEmpty() ? 64
                : Math.max(1, entry.icon.getMaxStackSize()), Math.max(0L, entry.reachableCount));
        if (want <= 0) return;

        final boolean direct = CraftGridActions.placeFromEntry(mc, entry,
                craftCell / craftSize, craftCell % craftSize, want, (ok, reason, moved) -> {
            if (!ok && !"cross_container".equals(reason)) craftStatus = tr("xuniterm.ui.craft.fail") + ": " + reason;
            refresh();
        });
        if (direct) return;
        final TerminalEntry.Source src = entry.firstUsableSource();
        if (src == null) return;

        final int transitInv = CarryHandoff.firstEmptyInventorySlot(mc, mc.player.containerMenu);
        if (transitInv >= 0) hideTransitInv(transitInv, want);
        TerminalActions.take(src, entry.identityKey, entry.itemId, TerminalActions.EXACT, want, false,
                (success, reason, moved) -> {
                    if (success && moved > 0) {
                        placeBackpackIntoCell(mc, craftCell / craftSize, craftCell % craftSize,
                                entry.identityKey, moved, transitInv);
                    } else {
                        clearTransitInv(transitInv);
                        craftStatus = tr("xuniterm.ui.craft.fail") + ": " + reason;
                    }
                    refresh();
                });
    }

    private void placeBackpackIntoCell(Minecraft mc, int row, int col, String key, int remaining,
                                       int maskedInv) {
        if (mc == null || mc.player == null || remaining <= 0) { clearTransitInv(maskedInv); return; }
        final int[] slot = { -1 };
        for (int inv = 0; inv < 36; inv++) {
            final ItemStack st = mc.player.getInventory().getItem(inv);
            if (!st.isEmpty() && key.equals(StackIds.identityKey(st))) {
                slot[0] = inv;
                break;
            }
        }
        if (slot[0] < 0) { clearTransitInv(maskedInv); return; }
        final int amount = Math.min(remaining, mc.player.getInventory().getItem(slot[0]).getCount());
        CraftGridActions.placeFromInventory(mc, row, col, slot[0], amount, (ok, reason, moved) -> {
            clearTransitInv(maskedInv);
            if (ok && moved > 0 && remaining - moved > 0) {
                placeBackpackIntoCell(mc, row, col, key, remaining - moved, slot[0]);
            } else if (!ok) {
                craftStatus = tr("xuniterm.ui.craft.fail") + ": " + reason;
            }
            refresh();
        });
    }

    private void moveCraftCellToCell(int srcCell, int dstCell) {
        final Minecraft mc = this.minecraft;
        if (mc == null || mc.player == null) return;
        final boolean direct = CraftGridActions.moveCellToCell(mc,
                srcCell / craftSize, srcCell % craftSize, dstCell / craftSize, dstCell % craftSize,
                (ok, reason, moved) -> {
            if (!ok && !"cross_container".equals(reason)) craftStatus = tr("xuniterm.ui.craft.fail") + ": " + reason;
            refresh();
        });
        if (direct) return;
        final int sr = srcCell / craftSize;
        final int sc = srcCell % craftSize;
        final CraftGridModel.Cell src = CraftGridModel.resolve(mc, sr, sc);
        if (src == null) return;
        final String key = src.identityKey();
        final int transitInv = CarryHandoff.firstEmptyInventorySlot(mc, mc.player.containerMenu);
        if (transitInv >= 0) hideTransitInv(transitInv, src.count());
        CraftGridActions.takeFromCell(mc, sr, sc, 0, true, (ok, reason, moved) -> {
            if (ok && moved > 0) {
                placeBackpackIntoCell(mc, dstCell / craftSize, dstCell % craftSize, key, moved, transitInv);
            } else {
                clearTransitInv(transitInv);
            }
            refresh();
        });
    }

    private void beginInvPress(double mx, double my, ItemStack icon, TerminalEntry entry, int menuSlot, int button, boolean shift) {
        invPress = true;
        invDrag = false;
        invPressX = mx;
        invPressY = my;
        invPressEntry = entry;
        invPressMenuSlot = menuSlot;
        invPressMenu = this.minecraft == null || this.minecraft.player == null
                ? null : this.minecraft.player.containerMenu;
        invPressContainerId = invPressMenu == null ? -1 : invPressMenu.containerId;
        invPressCraftCell = -1;
        invPressButton = button == 1 ? 1 : 0;
        invPressShift = shift;
        invPressIcon = icon == null ? ItemStack.EMPTY : icon.copy();
        invPressIcon.setCount(1);
        backpackDragSlots.clear();
    }

    private void resetInvPress() {
        invPress = false;
        invDrag = false;
        invPressEntry = null;
        invPressMenuSlot = -1;
        invPressMenu = null;
        invPressContainerId = -1;
        invPressCraftCell = -1;
        invPressButton = 0;
        invPressShift = false;
        invPressIcon = ItemStack.EMPTY;
        backpackDragSlots.clear();
        clearPreview();
    }

    private void resetDragState() {
        pointerDrag = false;
        pointerDragStartCraft = -1;
        pointerDragMenuSlots.clear();
        pointerDragEntries.clear();
        pointerDragCraftCells.clear();
        pointerDragMenu = null;
        pointerDragContainerId = -1;
        shiftDrag = false;
        shiftSlots.clear();
        backpackDragSlots.clear();
        clearPreview();
    }

    private void clearPreview() {
        previewInvCount.clear();
        previewInvIcon.clear();
        previewEntryAdd.clear();
        previewCursor = ItemStack.EMPTY;
        previewCraftCell = -1;
        previewCraftIcon = ItemStack.EMPTY;
        previewCraftCount = 0;
    }

    private void updateDragPreview(double mx, double my) {
        clearPreview();
        final Minecraft mc = this.minecraft;
        if (mc == null || mc.player == null) return;
        final AbstractContainerMenu menu = mc.player.containerMenu;
        if (pointerDrag) {
            final ItemStack carried = MenuSlots.carried(mc);
            if (carried.isEmpty()) return;
            final int total = carried.getCount();
            final boolean craftScatter = pointerDragStartCraft >= 0
                    ? !pointerDragCraftCells.isEmpty() : pointerDragCraftCells.size() >= 2;
            final int targets = craftScatter ? pointerDragCraftCells.size()
                    : pointerDragMenuSlots.size() + pointerDragEntries.size();
            if (targets <= 0) return;
            final int per = pointerDragButton == 1 ? 1 : total / targets;
            if (per <= 0) return;
            previewCursor = carried.copy();
            previewCursor.setCount(Math.max(0, total - per * targets));
            if (craftScatter) {
                final int cell = pointerDragCraftCells.iterator().next();
                previewCraftCell = cell;
                previewCraftIcon = carried.copy();
                previewCraftCount = per;
                return;
            }
            for (int ms : pointerDragMenuSlots) {
                if (menu == null || ms < 0 || ms >= menu.slots.size()) continue;
                final ItemStack st = menu.slots.get(ms).getItem();
                final int invIdx = MenuSlots.invIndexForMenuSlot(menu, ms);
                if (invIdx >= 0) {
                    previewInvCount.put(invIdx, st.getCount() + per);
                    if (st.isEmpty()) {
                        final ItemStack preview = carried.copy();
                        preview.setCount(per);
                        previewInvIcon.put(invIdx, preview);
                    }
                }
            }
            for (int idx : pointerDragEntries) {
                if (idx < 0 || idx >= entries.size()) continue;
                final TerminalEntry e = entries.get(idx);
                previewEntryAdd.merge(e.identityKey, (long) per, Long::sum);
            }
            if (!pointerDragCraftCells.isEmpty()) {
                final int cell = pointerDragCraftCells.iterator().next();
                previewCraftCell = cell;
                previewCraftIcon = carried.copy();
                previewCraftCount = per;
            }
            return;
        }
        if (shiftDrag) {
            long total = 0;
            for (int inv : shiftSlots) {
                final ItemStack st = mc.player.getInventory().getItem(inv);
                if (st.isEmpty()) continue;
                total += st.getCount();
                previewInvCount.put(inv, 0);
                for (TerminalEntry e : entries) {
                    if (e.identityKey.equals(StackIds.identityKey(st))) {
                        previewEntryAdd.merge(e.identityKey, (long) st.getCount(), Long::sum);
                    }
                }
            }
            return;
        }
        if (invPress && invDrag && invPressIcon != null && !invPressIcon.isEmpty()) {
            previewCursor = invPressIcon.copy();
            final int cell = craftGridCellAt(mx, my);
            if (cell >= 0 && invPressMenuSlot < 0) {
                previewCraftCell = cell;
                previewCraftIcon = invPressIcon.copy();
                previewCraftCount = invPressButton == 1 ? 1 : invPressIcon.getCount();
            } else if (invPressMenuSlot >= 0 && !backpackDragSlots.isEmpty()) {
                final int total = menu != null && invPressMenuSlot >= 0 && invPressMenuSlot < menu.slots.size()
                        ? menu.slots.get(invPressMenuSlot).getItem().getCount() : 1;
                final int targets = backpackDragSlots.size();
                final int per = invPressButton == 1 ? 1 : total / targets;
                if (per > 0) previewCursor.setCount(Math.max(0, total - per * targets));
            }
        }
    }

    private void distributeCarriedToMenuSlots(AbstractContainerMenu menu, List<Integer> slots, int button) {
        final Minecraft mc = this.minecraft;
        if (mc == null || menu == null || menu.getCarried().isEmpty()) return;
        final ItemStack carried = menu.getCarried();
        final String key = StackIds.identityKey(carried);
        final int total = carried.getCount();
        final int maxStack = carried.getMaxStackSize();
        final int per = button == 1 ? 1 : total / slots.size();
        if (per <= 0) return;
        for (int slot : slots) {
            if (menu.getCarried().isEmpty()) break;
            if (slot < 0 || slot >= menu.slots.size()) continue;
            if (InventoryOps.capacity(menu, slot, key, maxStack, true) <= 0) continue;
            final int want = Math.min(per, menu.getCarried().getCount());
            for (int k = 0; k < want && !menu.getCarried().isEmpty(); k++) {
                MenuSlots.clickScreenSlot(mc, this.overlayHost, menu, slot, 1, ClickType.PICKUP);
            }
        }
    }

    private void distributeCarriedToEntries(List<Integer> indices, int button) {
        final Minecraft mc = this.minecraft;
        if (mc == null || mc.player == null) return;
        final int total = PointerModel.count(mc);
        if (total <= 0) return;
        final int per = button == 1 ? 1 : total / indices.size();
        if (per <= 0) return;
        distributeCarriedToEntriesStep(indices, 0, per);
    }

    private void distributeCarriedToEntriesStep(List<Integer> indices, int pos, int per) {
        final Minecraft mc = this.minecraft;
        if (mc == null || mc.player == null) return;
        for (int i = pos; i < indices.size(); i++) {
            if (!PointerModel.active()) { refresh(); return; }
            final int idx = indices.get(i);
            if (idx < 0 || idx >= entries.size()) continue;
            final ItemStack carried = MenuSlots.carried(mc);
            if (carried.isEmpty()) { refresh(); return; }
            final String key = StackIds.identityKey(carried);
            final OptimisticOp op = beginOptimistic(key, carried, per, 0, true);
            final int next = i + 1;
            final boolean[] sync = { true };
            final boolean started = TerminalActions.storePointerExact(entries.get(idx), per, (ok, reason, moved) -> {
                settleOptimistic(op);
                if (!sync[0]) distributeCarriedToEntriesStep(indices, next, per);
            });
            sync[0] = false;
            if (started) return;

            settleOptimistic(op);
        }
        refresh();
    }

    private void splitDragAcrossBackpack(AbstractContainerMenu menu, int button) {
        final Minecraft mc = this.minecraft;
        if (mc == null || mc.player == null || menu == null || !menu.getCarried().isEmpty()) return;
        final int source = invPressMenuSlot;
        if (source < 0 || source >= menu.slots.size()) return;
        final ItemStack srcStack = menu.slots.get(source).getItem();
        if (srcStack.isEmpty()) return;
        final String key = StackIds.identityKey(srcStack);
        final int maxStack = srcStack.getMaxStackSize();

        MenuSlots.clickScreenSlot(mc, this.overlayHost, menu, source, 0, ClickType.PICKUP);
        final ItemStack carried = menu.getCarried();
        if (carried.isEmpty() || !key.equals(StackIds.identityKey(carried))) return;
        final List<Integer> targets = new ArrayList<>();
        for (int slot : backpackDragSlots) {
            if (slot == source || slot < 0 || slot >= menu.slots.size()) continue;
            if (InventoryOps.capacity(menu, slot, key, maxStack, true) > 0) targets.add(slot);
        }
        if (targets.isEmpty()) {
            MenuSlots.clickScreenSlot(mc, this.overlayHost, menu, source, 0, ClickType.PICKUP);
            return;
        }
        if (button == 1) {

            for (int slot : targets) {
                if (menu.getCarried().isEmpty()) break;
                MenuSlots.clickScreenSlot(mc, this.overlayHost, menu, slot, 1, ClickType.PICKUP);
            }
        } else {

            final int total = menu.getCarried().getCount();
            final int per = Math.max(1, total / (targets.size() + 1));
            for (int slot : targets) {
                for (int k = 0; k < per && !menu.getCarried().isEmpty(); k++) {
                    MenuSlots.clickScreenSlot(mc, this.overlayHost, menu, slot, 1, ClickType.PICKUP);
                }
            }
        }
        if (!menu.getCarried().isEmpty()) {
            MenuSlots.clickScreenSlot(mc, this.overlayHost, menu, source, 0, ClickType.PICKUP);
        }
    }

    public List<TerminalEntry> viewerEntries() {
        final Minecraft mc = this.minecraft;
        if (mc == null || mc.player == null || mc.level == null) return List.of();
        return TerminalIndex.build(mc, "");
    }

    public static void openCraft(Minecraft mc, CraftRecipe recipe) {
        if (mc == null || mc.player == null || recipe == null) return;
        final Screen current = mc.screen;
        if (current instanceof UniTermScreen us) {
            if (!us.mini) {
                us.pasteRecipe(recipe);
                return;
            }
            pendingCraftRecipe = recipe;
            ScreenRestorer.capture(mc);
            RecipeViewerBridge.setTerminalContext(true);
            mc.setScreen(new UniTermScreen(us.hostScreen(), false));
            return;
        }
        pendingCraftRecipe = recipe;
        open(mc, false);
    }

    private void nextEnum(String id, int size) {
        UniTermConfig.setEnum(id, (UniTermConfig.enumIndex(id) + 1) % size);
    }

    private TerminalActions.Done done(String key) {
        return (success, reason, moved) -> {
            message(success ? key : "xuniterm.ui.take.fail", Component.literal(String.valueOf(moved)), Component.literal(reason));
            refresh();
        };
    }

    private void runSort(Minecraft mc) {
        if (GlobalSortService.isPlanning() || GlobalSortService.isRunning()) {
            message("xuniterm.ui.take.fail", Component.literal("busy"));
            return;
        }
        message("xuniterm.ui.sort.planning");
        if (!GlobalSortService.prepare(mc, plan -> {
            if (mc.screen != this) return;
            if (!plan.reason.isEmpty()) {
                message("xuniterm.ui.take.fail", Component.literal(plan.reason));
                return;
            }
            if (plan.noOp) {
                message("xuniterm.ui.sort.noop");
                return;
            }
            if (!plan.executable()) {
                message("xuniterm.ui.take.fail", Component.literal("no_moves"));
                return;
            }
            final Runnable run = () -> {
                if (!GlobalSortService.execute(plan, (success, reason, moved) -> {
                    if (success) message("xuniterm.ui.sort.done", Component.literal(String.valueOf(moved)));
                    else message("xuniterm.ui.take.fail", Component.literal(reason));
                    refresh();
                })) {
                    message("xuniterm.ui.take.fail", Component.literal("start_failed"));
                }
            };

            run.run();
        })) {
            message("xuniterm.ui.take.fail", Component.literal("busy"));
        }
    }

    @Override
    public void tick() {
        super.tick();
        syncGhost();
        final AbstractContainerMenu activeMenu = this.minecraft == null || this.minecraft.player == null
                ? null : this.minecraft.player.containerMenu;

        if (invPressMenu != null && activeMenu != invPressMenu) {
            resetDragState();
        } else if (pointerDrag && pointerDragMenu != null
                && (activeMenu != pointerDragMenu || activeMenu.containerId != pointerDragContainerId)) {
            clearPreview();
        }
        if (InteractionEngine.isBusy()) equipGuardMs = System.currentTimeMillis() + 200L;
        if (pendingSearchFocus) {
            pendingSearchFocus = false;
            focusSearch();
        }

        if (!mini && !resizingPanel) {
            final int wantCols = clamp(UniTermConfig.intVal("terminal.grid_cols"), 9, 20);
            final int wantRows = clamp(UniTermConfig.intVal("terminal.grid_rows"), 4, 24);
            if (wantCols != cols || wantRows != rows) {
                cols = wantCols;
                rows = wantRows;
                layout();
            }
        }
        final boolean shiftNow = shiftDown();
        if (shiftOrderWasDown && !shiftNow) {

            shiftOrderKeys = List.of();
            queryDirty = false;
            refresh();
            updateSuggestion(search == null ? "" : search.getValue());
        }
        shiftOrderWasDown = shiftNow;
        if (queryDirty && !shiftNow) {
            queryDirty = false;
            final String v = search == null ? "" : search.getValue();
            refresh();
            updateSuggestion(v);
        }
        if (++refreshTicks >= 20) {
            refreshTicks = 0;
            if (search != null) {
                final int before = entries.size();
                refresh();
                if (before != entries.size()) completionStatus = "";
            }
            if (!mini) refreshCraftData();
        }

        if (!mini && UniTermConfig.flag("scan.enabled") && UniTermConfig.flag("scan.auto_scan")
                && !InteractionEngine.isBusy() && ++scanTicks >= 20) {
            scanTicks = 0;
            ContainerRescanService.startNearby(this.minecraft);
        }
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        final long perf = XutPerf.start();
        try {
            renderInner(gg, mouseX, mouseY, partialTick);
        } finally {
            XutPerf.end("screen.render", perf);
        }
    }

    private void renderInner(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        final Minecraft mc = this.minecraft;
        if (mc == null || mc.player == null) return;
        final GuiTheme t = theme();
        final GuiDraw2D d = new GuiDraw2D(gg);
        if (mini && !overlayAttached && this.parent != null) {
            try {
                this.parent.render(gg, mouseX, mouseY, partialTick);
            } catch (Throwable ignored) {

            }
        }
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        hoveredStack = ItemStack.EMPTY;
        hoveredExtraLines.clear();
        if (!mini) {
            if (UniTermConfig.flag("ui.blur")) {
                try {
                    com.xiuming.xcore.client.blur.ScreenBlur.render(gg, this.width, this.height,
                            UniTermConfig.enumIndex("ui.theme") == 1 ? 1.0F : 0.0F);
                } catch (Throwable ignored) {
                    gg.fill(0, 0, this.width, this.height, 0xA0000000);
                }
            } else {
                gg.fill(0, 0, this.width, this.height, 0xA0000000);
            }
            RecipeViewerOverlay.updateForScreenRender(this, mouseX, mouseY);
            RecipeViewerOverlay.drawBackground(this, gg, mouseX, mouseY, partialTick);
        }
        d.roundedRect(panelX, panelY, panelW, panelH, panelRadius(), t.panel());
        if (mini && rectCollapse != null) {
            final boolean hov = rectCollapse.hit(mouseX, mouseY);
            d.roundedRect(rectCollapse.x, rectCollapse.y, rectCollapse.w, rectCollapse.h, 2.0F, hov ? t.accent() : t.panelAlt());
            gg.drawString(this.font, "U", rectCollapse.x + 3, rectCollapse.y + 2, t.text());
        }

        final int titleX = panelX + (mini ? 18 : PAD);
        final int titleW = Math.max(10, mini ? panelW - 34 : 26);
        final String titleText = mini ? this.title.getString() : tr("xuniterm.ui.terminal.short");
        gg.drawString(this.font, this.font.plainSubstrByWidth(titleText, titleW), titleX, panelY + 9, t.accent());
        if (rectClose != null) {
            final boolean hov = rectClose.hit(mouseX, mouseY);
            d.roundedRect(rectClose.x, rectClose.y, rectClose.w, rectClose.h, 2.0F, hov ? t.danger() : t.panelAlt());
            gg.drawString(this.font, "x", rectClose.x + 4, rectClose.y + 2, t.text());
        }
        buttons.clear();
        buttonLabels.clear();
        buttonSlots.clear();
        if (mini) drawMiniBar(gg, d, t, mouseX, mouseY);
        else drawRail(gg, d, t, mouseX, mouseY);
        hovered = entryAt(mouseX, mouseY);
        if (hovered >= 0 && hovered < entries.size()) lastHoveredEntry = entries.get(hovered);
        drawGrid(gg, d, t, mouseX, mouseY);
        if (!mini) {
            drawScrollBar(gg, d, t);
            drawDollAndCraft(gg, d, t, mouseX, mouseY);
            drawInventory(gg, d, t, mouseX, mouseY);
        }
        if (search != null) drawSearchBox(gg, d, t, mouseX, mouseY);
        if (!mini) drawFooter(gg, t);
        if (rectResize != null) {

            final int rx = rectResize.x + 2;
            final int ry = rectResize.y + 2;
            final boolean hover = resizingPanel || rectResize.hit(mouseX, mouseY);
            final int gripColor = hover ? t.accent() : t.textMuted();
            for (int i = 0; i < 3; i++) {
                final int step = i * 3;
                gg.fill(rx + 2 + step, ry + 8, rx + 8, ry + 9, gripColor);
                gg.fill(rx + 8, ry + 2 + step, rx + 9, ry + 9, gripColor);
            }
        }
        if (search != null && !completionStatus.isEmpty()) {
            final String status = this.font.plainSubstrByWidth(completionStatus, 26);
            gg.drawString(this.font, status, panelX + panelW - 6 - this.font.width(status), panelY + 9, t.accent());
        }
        stepFilterAnim();

        final ItemStack carried = MenuSlots.carried(mc);
        final boolean dragPredicting = pointerDrag || (invPress && invDrag);
        final ItemStack shownCursor;
        if (dragPredicting) shownCursor = previewCursor;
        else if (hasOptimisticStore()) shownCursor = ItemStack.EMPTY;
        else if (!ghostCursor.isEmpty() && carried.isEmpty()) shownCursor = ghostCursor;
        else shownCursor = carried;
        if (!shownCursor.isEmpty()) drawFloatingStack(gg, shownCursor, mouseX, mouseY);

        gg.flush();

        RecipeViewerOverlay.drawForeground(this, gg, mouseX, mouseY, partialTick);

        if (!hoveredStack.isEmpty()) {
            drawItemTooltip(gg, hoveredStack, hoveredExtraLines, mouseX, mouseY);
        } else {
            String tip = null;
            if (filterOpen && (filterRect().hit(mouseX, mouseY) || (filterDropRect != null && filterDropRect.hit(mouseX, mouseY)))) {
                tip = filterTooltip(mouseX, mouseY);
            } else {
                final String button = buttonAt(mouseX, mouseY);
                final String label = button == null ? null : buttonLabels.get(button);
                if (label != null && !label.isEmpty()) tip = label;
            }
            if (tip != null && !tip.isEmpty()) drawCustomTooltip(gg, tip, mouseX, mouseY);
        }
    }

    private void drawFloatingStack(GuiGraphics gg, ItemStack stack, int mouseX, int mouseY) {
        gg.renderItem(stack, mouseX - 8, mouseY - 8);
        gg.renderItemDecorations(this.font, stack, mouseX - 8, mouseY - 8,
                stack.getCount() > 1 ? String.valueOf(stack.getCount()) : null);
    }

    private void drawRail(GuiGraphics gg, GuiDraw2D d, GuiTheme t, int mouseX, int mouseY) {
        drawIconButton(gg, d, t, new Rect(railX, panelY + 4, RAIL_BTN, CELL),
                "整", tr("xuniterm.ui.sort_run"), "sort_run", mouseX, mouseY);
    }

    private void drawScrollBar(GuiGraphics gg, GuiDraw2D d, GuiTheme t) {
        if (rectScroll == null) return;
        d.roundedRect(rectScroll.x(), rectScroll.y(), rectScroll.w(), rectScroll.h(), 2.0F, t.panelAlt());
        final int totalRows = Math.max(visibleRows, (entries.size() + cols - 1) / cols);
        if (totalRows <= visibleRows) return;
        final int track = rectScroll.h();
        final int thumbH = Math.max(10, track * visibleRows / totalRows);
        final int thumbY = rectScroll.y() + (track - thumbH) * scrollRow / (totalRows - visibleRows);
        d.roundedRect(rectScroll.x() + 1, thumbY, rectScroll.w() - 2, thumbH, 1.5F, t.textMuted());
    }

    private void drawMiniBar(GuiGraphics gg, GuiDraw2D d, GuiTheme t, int mouseX, int mouseY) {
        int x = panelX + 4;
        final int y = panelY + panelH - 20;
        final boolean fixed = isHostScreenFixed();
        final String[][] list = new String[][] {
                {"终端", "open_big", tr("xuniterm.ui.open_big")},
                {"过滤", "filter_settings", tr("xuniterm.ui.filter")},
                {fixed ? "已固" : "固定", "mini_fix_screen", tr("xuniterm.ui.fix_screen")}
        };
        for (String[] item : list) {
            drawIconButton(gg, d, t, new Rect(x, y, 30, 18), item[0], item[2], item[1], mouseX, mouseY);
            x += 32;
        }
    }

    private boolean isHostScreenFixed() {
        final Screen host = hostScreen();
        if (host == null) return false;
        return UniTermConfig.list("mini.screens").contains(host.getClass().getName());
    }

    private void drawIconButton(GuiGraphics gg, GuiDraw2D d, GuiTheme t, Rect r, String glyph, String label, String id, int mouseX, int mouseY) {
        final boolean hover = r.hit(mouseX, mouseY);
        final boolean active = filterActive(id);
        final boolean pressed = id.equals(lastAction) && System.currentTimeMillis() - lastActionMs < 220L;
        final int fill = pressed ? t.accent()
                : blend(t.panelAlt(), t.accent(), hover ? 0.30F : (active ? 0.20F : 0.0F));
        d.roundedRect(r.x, r.y, r.w, r.h, 3.0F, fill);

        final int offset = Math.max(0, (r.w - this.font.width(glyph)) / 2);
        gg.drawString(this.font, glyph, r.x + offset, r.y + (r.h - 8) / 2, t.text());
        buttons.put(id, r);
        buttonLabels.put(id, label);
    }

    private static int blend(int a, int b, float f) {
        final float k = Math.max(0.0F, Math.min(1.0F, f));
        final int ar = (a >>> 16) & 0xFF, ag = (a >>> 8) & 0xFF, ab = a & 0xFF, aa = (a >>> 24) & 0xFF;
        final int br = (b >>> 16) & 0xFF, bg = (b >>> 8) & 0xFF, bb = b & 0xFF, ba = (b >>> 24) & 0xFF;
        return (Math.round(aa + (ba - aa) * k) << 24)
                | (Math.round(ar + (br - ar) * k) << 16)
                | (Math.round(ag + (bg - ag) * k) << 8)
                | Math.round(ab + (bb - ab) * k);
    }

    private boolean filterActive(String id) {
        return switch (id) {
            case "filter_settings" -> filterOpen || UniTermConfig.enumIndex("terminal.reach_filter") != 0
                    || UniTermConfig.flag("terminal.bypass_mode");
            default -> false;
        };
    }

    private String buttonAt(double mx, double my) {
        for (Map.Entry<String, Rect> e : buttons.entrySet()) {

            if (e.getKey().startsWith("craft_slot:")) continue;
            if (e.getValue().hit(mx, my)) return e.getKey();
        }
        return null;
    }

    private void drawButton(GuiGraphics gg, GuiDraw2D d, GuiTheme t, Rect r, String label, String id, int mouseX, int mouseY) {
        final boolean hover = r.hit(mouseX, mouseY);
        d.roundedRect(r.x, r.y, r.w, r.h, 3.0F, hover ? blend(t.panelAlt(), t.accent(), 0.32F) : t.panelAlt());
        final int tw = this.font.width(label);
        gg.drawString(this.font, this.font.plainSubstrByWidth(label, r.w - 4),
                r.x + Math.max(2, (r.w - tw) / 2), r.y + (r.h - 8) / 2, t.text());
        buttons.put(id, r);
        buttonLabels.put(id, label);
    }

    private void slotBg(GuiDraw2D d, GuiTheme t, int x, int y, boolean hover) {
        final int style = UniTermConfig.enumIndex("ui.cell_style");
        if (style == 2) {
            if (hover) d.roundedRect(x, y, CELL - 1, CELL - 1, 2.0F, blend(t.panelAlt(), t.accent(), 0.30F));
            return;
        }
        if (style == 1) {
            d.roundedRect(x, y, CELL - 1, CELL - 1, 2.0F, hover ? blend(t.panelAlt(), t.accent(), 0.16F) : t.panel());
            d.roundedRect(x, y, CELL - 1, 1.0F, 0.0F, hover ? t.accent() : t.border());
            return;
        }
        d.roundedRect(x, y, CELL - 1, CELL - 1, 1.5F, hover ? blend(t.panelAlt(), t.accent(), 0.30F) : t.panelAlt());
    }

    private void drawDollAndCraft(GuiGraphics gg, GuiDraw2D d, GuiTheme t, int mouseX, int mouseY) {
        final AbstractContainerMenu menu = this.minecraft == null || this.minecraft.player == null
                ? null : this.minecraft.player.containerMenu;

        gg.drawString(this.font, tr("xuniterm.ui.backpack"), invX, dollY - 11, t.textMuted());
        gg.drawString(this.font, tr("xuniterm.ui.craft"), craftGridX, dollY - 11, t.textMuted());

        drawButton(gg, d, t, new Rect(clearBtnX, clearBtnY, 30, BTN_H),
                tr("xuniterm.ui.craft.clear"), "craft_clear", mouseX, mouseY);
        drawButton(gg, d, t, new Rect(depositBtnX, depositBtnY, 36, BTN_H),
                tr("xuniterm.ui.btn.deposit"), "sort_deposit", mouseX, mouseY);

        final List<Integer> armor = armorMenuSlots();
        for (int row = 0; row < 4; row++) {
            final int x = invX;
            final int y = dollY + row * CELL;
            final boolean hover = mouseX >= x && mouseX < x + CELL && mouseY >= y && mouseY < y + CELL;
            slotBg(d, t, x, y, hover);
            final int slot = row < armor.size() ? armor.get(row) : -1;
            ItemStack stack = this.minecraft.player.getInventory().getItem(39 - row);
            if (!stack.isEmpty()) ARMOR_ICON_CACHE[row] = stack.copy();
            else if (System.currentTimeMillis() < equipGuardMs) stack = ARMOR_ICON_CACHE[row] == null ? ItemStack.EMPTY : ARMOR_ICON_CACHE[row];
            lastArmorIconVisible[row] = !stack.isEmpty();
            if (!stack.isEmpty()) {
                gg.renderItem(stack, x + 1, y + 1);
                gg.renderItemDecorations(this.font, stack, x + 1, y + 1,
                        stack.getCount() > 1 ? String.valueOf(stack.getCount()) : null);
                if (hover) hoveredStack = stack;
            }
            if (menu != null && slot >= 0) {
                buttons.put("armor:" + slot, new Rect(x, y, CELL, CELL));
                buttonSlots.put("armor:" + slot, slot);
                buttonLabels.put("armor:" + slot, stack.isEmpty() ? tr("xuniterm.ui.armor") : stack.getHoverName().getString());
            }
        }

        final int avatarW = AVATAR_COLS * CELL;
        final int avatarH = 4 * CELL;
        gg.fill(avatarX, avatarY, avatarX + avatarW, avatarY + avatarH, 0xFF000000);
        if (this.minecraft.player != null) {
            try {
                InventoryScreen.renderEntityInInventoryFollowsMouse(gg, avatarX, avatarY,
                        avatarW, avatarH, 30, 0.0625F,
                        (float) mouseX, (float) mouseY, this.minecraft.player);
            } catch (Throwable ex) {
                if (System.getProperty("xuniterm.runtest") != null) {
                    System.out.println("[XUT-AVATAR] render failed: " + ex);
                }
            }
        }

        final int filterBtnY = dollY;
        final int settingsBtnY = dollY + (4 * CELL - CELL) / 2;
        final int offhandBtnY = sideOffhandY();
        drawIconButton(gg, d, t, new Rect(sideColX, filterBtnY, CELL, CELL),
                "滤", tr("xuniterm.ui.filter"), "filter_settings", mouseX, mouseY);
        drawIconButton(gg, d, t, new Rect(sideColX, settingsBtnY, CELL, CELL),
                "设", tr("xuniterm.ui.settings"), "open_settings", mouseX, mouseY);
        final boolean offHover = mouseX >= sideColX && mouseX < sideColX + CELL
                && mouseY >= offhandBtnY && mouseY < offhandBtnY + CELL;
        slotBg(d, t, sideColX, offhandBtnY, offHover);
        final int offSlot = offhandMenuSlot();
        ItemStack offStack = this.minecraft.player.getInventory().getItem(40);
        if (!offStack.isEmpty()) offhandIconCache = offStack.copy();
        else if (System.currentTimeMillis() < equipGuardMs) offStack = offhandIconCache;
        lastOffhandIconVisible = !offStack.isEmpty();
        if (!offStack.isEmpty()) {
            gg.renderItem(offStack, sideColX + 1, offhandBtnY + 1);
            gg.renderItemDecorations(this.font, offStack, sideColX + 1, offhandBtnY + 1,
                    offStack.getCount() > 1 ? String.valueOf(offStack.getCount()) : null);
            if (offHover) hoveredStack = offStack;
        }
        if (menu != null && offSlot >= 0) {
            buttons.put("offhand:" + offSlot, new Rect(sideColX, offhandBtnY, CELL, CELL));
            buttonSlots.put("offhand:" + offSlot, offSlot);
            buttonLabels.put("offhand:" + offSlot, offStack.isEmpty() ? tr("xuniterm.ui.offhand") : offStack.getHoverName().getString());
        }

        for (int r = 0; r < craftSize; r++) {
            for (int c = 0; c < craftSize; c++) {
                final int x = craftGridX + c * CELL;
                final int y = craftGridY + r * CELL;
                final boolean hover = mouseX >= x && mouseX < x + CELL && mouseY >= y && mouseY < y + CELL;
                final int cellIndex = r * craftSize + c;
                final CraftGridModel.Cell cell = CraftGridModel.resolve(this.minecraft, r, c);
                slotBg(d, t, x, y, hover);
                final ItemStack stack = cell == null ? ItemStack.EMPTY
                        : CraftGridModel.iconForIdentity(this.minecraft, cell.identityKey());
                if (previewCraftCell == cellIndex && !previewCraftIcon.isEmpty()) {
                    final ItemStack shown = previewCraftIcon.copy();
                    shown.setCount(Math.max(1, previewCraftCount));
                    gg.renderItem(shown, x + 1, y + 1);
                    gg.renderItemDecorations(this.font, shown, x + 1, y + 1,
                            shown.getCount() > 1 ? String.valueOf(shown.getCount()) : null);
                    if (hover) hoveredStack = shown;
                } else if (!stack.isEmpty()) {
                    stack.setCount(cell.count());
                    gg.renderItem(stack, x + 1, y + 1);
                    gg.renderItemDecorations(this.font, stack, x + 1, y + 1,
                            cell.count() > 1 ? String.valueOf(cell.count()) : null);
                    if (hover) hoveredStack = stack;
                }
                buttons.put("craft_slot:" + cellIndex, new Rect(x, y, CELL, CELL));
                buttonLabels.put("craft_slot:" + cellIndex, cell == null ? "" : cell.displayName());
            }
        }
        final int arrowW = craftSize == 3 ? 6 : ARROW_W;
        final int arrowGap = craftSize == 3 ? 2 : 4;
        gg.drawString(this.font, "→", craftOutputX - arrowW - arrowGap,
                craftOutputY + (CRAFT_OUTPUT - 8) / 2, t.textMuted());
        final boolean productHover = mouseX >= craftOutputX && mouseX < craftOutputX + CRAFT_OUTPUT
                && mouseY >= craftOutputY && mouseY < craftOutputY + CRAFT_OUTPUT;
        slotBg(d, t, craftOutputX, craftOutputY, productHover);
        rectCraftProduct = new Rect(craftOutputX, craftOutputY, CRAFT_OUTPUT, CRAFT_OUTPUT);
        buttons.put("craft_product", rectCraftProduct);
        buttonLabels.put("craft_product", tr("xuniterm.ui.craft.product"));
        if (craftMatch != null && !craftMatch.icon.isEmpty()) {
            final ItemStack out = craftMatch.icon.copy();
            out.setCount(Math.max(1, (int) Math.min(Integer.MAX_VALUE, craftMatch.recipe.output().count())));
            gg.renderItem(out, craftOutputX + 1, craftOutputY + 1);
            gg.renderItemDecorations(this.font, out, craftOutputX + 1, craftOutputY + 1,
                    out.getCount() > 1 ? String.valueOf(out.getCount()) : null);
            if (productHover) {
                hoveredStack = out;
                hoveredExtraLines.add(Component.translatable("xuniterm.ui.craft.click_product"));
            }
        }
        if (!craftStatus.isEmpty()) {
            gg.drawString(this.font, this.font.plainSubstrByWidth(craftStatus, Math.max(40, panelW - PAD * 2)),
                    panelX + PAD, panelY + panelH - 21, t.textMuted());
        }
    }

    private void drawSearchBox(GuiGraphics gg, GuiDraw2D d, GuiTheme t, int mouseX, int mouseY) {
        final boolean focus = search.isFocused();

        final String value = search.getValue();
        final int tx = rectSearch.x() + 6;
        final int ty = rectSearch.y() + 5;
        final int maxW = rectSearch.w() - 12;
        if (value == null || value.isEmpty()) {
            if (!focus) {
                gg.drawString(this.font, this.font.plainSubstrByWidth(tr("xuniterm.ui.search_hint"), maxW), tx, ty, t.textMuted());
            }
        } else {
            final String shown = this.font.plainSubstrByWidth(value, maxW);
            gg.drawString(this.font, shown, tx, ty, t.text());
        }
        if (focus && (System.currentTimeMillis() / 500L) % 2L == 0L) {
            final int caretX = tx + this.font.width(this.font.plainSubstrByWidth(value == null ? "" : value, maxW));
            gg.fill(caretX + 1, ty - 1, caretX + 2, ty + 9, t.accent());
        }
    }

    private void drawGrid(GuiGraphics gg, GuiDraw2D d, GuiTheme t, int mouseX, int mouseY) {
        final int start = scrollRow * cols;
        for (int i = 0; i < visibleRows * cols; i++) {
            final int index = start + i;
            final int c = i % cols;
            final int r = i / cols;
            final int cx = gridX + c * cell;
            final int cy = gridY + r * cell;
            final boolean hover = index == hovered && index < entries.size();
            slotBg(d, t, cx, cy, hover);
            if (index >= entries.size()) continue;
            final TerminalEntry entry = entries.get(index);
            if (!entry.reachable) {
                gg.fill(cx, cy, cx + cell - 1, cy + cell - 1, 0xA0101018);
            }
            if (entry.icon != null) {
                gg.renderItem(entry.icon, cx + 1, cy + 1);
                if (hover) {
                    hoveredStack = entry.icon;
                    hoveredExtraLines.addAll(entryTooltipLines(entry));
                }
            }
            if (entry.favorite) gg.drawString(this.font, "*", cx + 2, cy + 2, t.accent(), true);
            if (!entry.reachable) gg.drawString(this.font, "!", cx + cell - 8, cy + 2, 0xFFFFD45C, true);
        }
        for (int i = 0; i < visibleRows * cols; i++) {
            final int index = start + i;
            if (index >= entries.size()) break;
            final TerminalEntry entry = entries.get(index);
            long count = entry.totalCount + previewEntryAdd.getOrDefault(entry.identityKey, 0L)
                    + optimisticDelta(entry.identityKey);
            if (count < 0) count = 0;
            if (count <= 1) continue;
            final String label = count > 999 ? "999+" : String.valueOf(count);
            final ItemStack icon = entry.icon == null ? ItemStack.EMPTY : entry.icon;
            if (!icon.isEmpty()) {
                gg.renderItemDecorations(this.font, icon, gridX + (i % cols) * cell + 1,
                        gridY + (i / cols) * cell + 1, label);
            }
        }
    }

    private void drawInventory(GuiGraphics gg, GuiDraw2D d, GuiTheme t, int mouseX, int mouseY) {

        for (int inv = 0; inv < 36; inv++) {
            final int row = inv < 9 ? 3 : (inv - 9) / 9;
            final int col = inv < 9 ? inv : (inv - 9) % 9;
            final int x = invX + col * CELL;
            final int y = invY + row * CELL;
            final boolean hover = mouseX >= x && mouseX < x + CELL && mouseY >= y && mouseY < y + CELL;
            slotBg(d, t, x, y, hover);
            final ItemStack stack = this.minecraft.player.getInventory().getItem(inv);
            final int shown = previewInvCount.containsKey(inv) ? previewInvCount.get(inv) : stack.getCount();
            final int displayCount = Math.max(0, shown - transitHiddenCount(inv, stack));
            if (previewInvCount.containsKey(inv)) {
                d.roundedRect(x, y, CELL - 1, CELL - 1, 2.0F, blend(t.panelAlt(), t.accent(), 0.40F));
            }
            final ItemStack base = stack.isEmpty() ? previewInvIcon.get(inv) : stack;
            if (base != null && !base.isEmpty() && displayCount > 0) {
                final ItemStack display = base.getCount() == displayCount ? base : base.copy();
                if (display.getCount() != displayCount) display.setCount(displayCount);
                gg.renderItem(display, x + 1, y + 1);
                gg.renderItemDecorations(this.font, display, x + 1, y + 1,
                        displayedCount(displayCount));
                if (hover) hoveredStack = display;
            }
        }
    }

    private static int transitHiddenCount(int inv, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        final String key = StackIds.identityKey(stack);
        int hidden = 0;
        if (inv == CarryHandoff.parkedInv() && key.equals(CarryHandoff.parkedKey())) {
            hidden += CarryHandoff.parkedCount();
        }
        if (inv == CarryHandoff.deliveringInv() && key.equals(CarryHandoff.deliveringKey())) {
            hidden += CarryHandoff.deliveringCount();
        }
        hidden += transitInvHide.getOrDefault(inv, 0);
        return Math.min(stack.getCount(), hidden);
    }

    private static String displayedCount(int count) {
        return count > 1 ? String.valueOf(count) : null;
    }

    private void drawFooter(GuiGraphics gg, GuiTheme t) {
        int count = 0;
        int free = 0;
        int total = 0;
        for (ContainerRecord rec : containers) {
            if (!ContainerTargets.reachable(this.minecraft, rec)) continue;
            count++;
            total += rec.containerSlots;
            free += Math.max(0, rec.containerSlots - rec.slots.size());
        }
        final String text = tr("xuniterm.ui.footer.stats", count, free, total);
        final String shown = this.font.plainSubstrByWidth(text, panelW - 12);

        gg.drawString(this.font, shown, panelX + PAD, panelY + panelH - 11, t.textMuted());
    }

    private void openRecipeViewer(boolean recipes) {
        if (hovered < 0 || hovered >= entries.size()) return;
        if (UniTermConfig.enumIndex("compat.recipe_viewer") == 0) {
            message("xuniterm.ui.recipe_viewer.unavailable");
            return;
        }
        final ItemStack icon = entries.get(hovered).icon;
        final boolean ok = recipes ? ClientHooks.get().openRecipeViewerRecipes(icon)
                : ClientHooks.get().openRecipeViewerUses(icon);
        if (!ok) message("xuniterm.ui.recipe_viewer.unavailable");
    }

    private void drawItemTooltip(GuiGraphics gg, ItemStack stack, List<Component> extraLines, int mouseX, int mouseY) {
        if (stack == null || stack.isEmpty() || this.minecraft == null) return;
        final List<Component> lines = new ArrayList<>(Screen.getTooltipFromItem(this.minecraft, stack));
        if (lines.isEmpty()) return;
        if (stack.getCount() > 1 && !lines.get(0).getString().startsWith("x")) {
            lines.set(0, Component.literal("x" + stack.getCount() + " ").append(lines.get(0)));
        }
        if (extraLines != null) lines.addAll(extraLines);

        gg.renderTooltip(this.font, lines, Optional.empty(), mouseX, mouseY);
    }

    private void drawCustomTooltip(GuiGraphics gg, String text, int mouseX, int mouseY) {
        final String[] lines = text.split("\\n");
        int w = 0;
        for (String line : lines) w = Math.max(w, this.font.width(line));
        final int h = lines.length * 10 + 4;
        final int x = Math.max(2, Math.min(mouseX + 8, this.width - w - 10));
        final int y = Math.max(2, Math.min(mouseY + 8, this.height - h - 4));
        gg.pose().pushPose();
        gg.pose().translate(0.0, 0.0, 400.0);
        gg.fill(x, y, x + w + 6, y + h, 0xFF101018);
        gg.fill(x, y, x + w + 6, y + 1, 0xFF3A3F5C);
        for (int i = 0; i < lines.length; i++) {
            gg.drawString(this.font, lines[i], x + 3, y + 2 + i * 10, 0xFFE6E9F5);
        }
        gg.pose().popPose();
    }

    private List<Component> entryTooltipLines(TerminalEntry entry) {
        final List<Component> out = new ArrayList<>();
        final long unreachable = Math.max(0L, entry.totalCount - entry.reachableCount);
        if (unreachable <= 0L) return out;
        out.add(Component.empty());
        out.add(Component.translatable("xuniterm.ui.tip.reachable", entry.reachableCount)
                .withColor(entry.reachableCount > 0 ? 0x55FF55 : 0x808080));
        out.add(Component.translatable("xuniterm.ui.tip.unreachable", unreachable).withColor(0xFF5555));
        TerminalEntry.Source nearest = null;
        int unreachableContainers = 0;
        final java.util.Set<String> seen = new java.util.HashSet<>();
        for (TerminalEntry.Source s : entry.sources) {
            if (s.record == null || s.reachable) continue;
            if (seen.add(s.record.key())) unreachableContainers++;
            if (nearest == null || s.distance < nearest.distance) nearest = s;
        }
        if (nearest != null) {
            out.add(Component.translatable("xuniterm.ui.tip.nearest",
                    nearest.record.x, nearest.record.y, nearest.record.z,
                    String.format(Locale.ROOT, "%.1f", nearest.distance)).withColor(0xAAAAAA));
            if (unreachableContainers > 1) {
                out.add(Component.translatable("xuniterm.ui.tip.more", unreachableContainers - 1)
                        .withColor(0x808080));
            }
        }
        if (entry.reachableCount <= 0L) {
            out.add(Component.translatable("xuniterm.ui.tip.click_to_highlight").withColor(0xFFFF55));
        }
        return out;
    }

    private String sortModeName() {
        final int i = UniTermConfig.enumIndex("terminal.sort_mode");
        final TerminalSortMode[] values = TerminalSortMode.values();
        final TerminalSortMode mode = i >= 0 && i < values.length ? values[i] : TerminalSortMode.COUNT;
        return switch (mode) {
            case COUNT -> tr("xuniterm.ui.sort.count");
            case MOD_ID -> tr("xuniterm.ui.sort.mod");
            case ITEM_ID -> tr("xuniterm.ui.sort.item");
            case DISTANCE -> tr("xuniterm.ui.sort.distance");
            case RECENT -> tr("xuniterm.ui.sort.recent");
        };
    }

    private static final String[][] FILTER_ENUMS = new String[][] {
            {"terminal.sort_mode", "xuniterm.opt.terminal.sort_mode.label", "5"},
            {"terminal.reach_filter", "xuniterm.opt.terminal.reach_filter.label", "3"},
            {"terminal.sort_count_basis", "xuniterm.opt.terminal.sort_count_basis.label", "2"}
    };
    private static final String[][] FILTER_BOOLS = new String[][] {
            {"terminal.sort_ascending", "xuniterm.opt.terminal.sort_ascending.label"},
            {"terminal.bypass_mode", "xuniterm.opt.terminal.bypass_mode.label"}
    };

    private Rect filterRect() {
        return new Rect(filterX, filterY, FILTER_W, FILTER_H);
    }

    private void ensureFilterPosition() {
        if (MiniLayoutStore.filterX >= 0 && MiniLayoutStore.filterY >= 0) {
            filterX = clamp(MiniLayoutStore.filterX, 2, Math.max(2, this.width - FILTER_W - 2));
            filterY = clamp(MiniLayoutStore.filterY, 2, Math.max(2, this.height - FILTER_H - 2));
        } else if (filterX < 0 || filterY < 0) {
            filterX = clamp(panelX + panelW - FILTER_W - 8, 2, Math.max(2, this.width - FILTER_W - 2));
            filterY = clamp(panelY + 24, 2, Math.max(2, this.height - FILTER_H - 2));
        }
    }

    private String enumLabel(String id, int index) {
        final var schema = UniTermConfig.store() == null ? null : UniTermConfig.store().schema();
        final var spec = schema == null ? null : schema.find(id);
        if (spec != null && spec.enumLabel(index) != null) {
            return Component.translatable(spec.enumLabel(index)).getString();
        }
        switch (id) {
            case "terminal.sort_mode": return sortModeName();
            case "terminal.reach_filter":
                return switch (index) {
                    case 1 -> tr("xuniterm.ui.filter.reachable");
                    case 2 -> tr("xuniterm.ui.filter.unreachable");
                    default -> tr("xuniterm.ui.filter.all");
                };
            case "terminal.sort_count_basis":
                return "TOTAL".equals(UniTermConfig.enumName(id, "REACHABLE", "TOTAL"))
                        ? tr("xuniterm.ui.basis.total") : tr("xuniterm.ui.basis.reachable");
            default: return String.valueOf(index);
        }
    }

    private int enumSize(String id) {
        final var schema = UniTermConfig.store() == null ? null : UniTermConfig.store().schema();
        final var spec = schema == null ? null : schema.find(id);
        if (spec != null && spec.enumNames() != null) return spec.enumNames().size();
        return switch (id) {
            case "terminal.sort_mode" -> 5;
            case "terminal.reach_filter" -> 3;
            default -> 2;
        };
    }

    private Rect dropRect(String id, int controlY) {
        final Rect r = filterRect();
        final int count = enumSize(id);
        return new Rect(r.x + FILTER_CTRL_X, controlY + 18, r.w - FILTER_CTRL_X - 6, count * FILTER_DROP_ITEM_H + 4);
    }

    private void closeFilterDrop() {
        if (filterDropId != null) filterDropClosing = true;
        else { filterDropAnim = 0.0F; filterDropRect = null; }
    }

    private void resetFilterDrop() {
        filterDropId = null;
        filterDropClosing = false;
        filterDropAnim = 0.0F;
        filterDropRect = null;
    }

    private void stepFilterAnim() {
        final long now = System.currentTimeMillis();
        final float dt = filterAnimMs <= 0L ? 0.016F : Math.min(0.1F, (now - filterAnimMs) / 1000.0F);
        filterAnimMs = now;
        if (filterDropId == null) {
            filterDropAnim = 0.0F;
            filterDropClosing = false;
            filterDropRect = null;
            return;
        }
        final float target = filterDropClosing ? 0.0F : 1.0F;
        filterDropAnim += (target - filterDropAnim) * Math.min(1.0F, dt * 20.0F);
        if (filterDropClosing && filterDropAnim <= 0.01F) resetFilterDrop();
    }

    private String filterTooltip(double mx, double my) {
        return "";
    }

    private boolean handleFilterMouseDown(double mx, double my, int button) {
        final Rect r = filterRect();
        if (filterDropId != null && !filterDropClosing && filterDropRect != null
                && filterDropAnim > 0.05F && filterDropRect.hit(mx, my)) {
            final int idx = (int) ((my - filterDropRect.y()) / FILTER_DROP_ITEM_H);
            if (idx >= 0 && idx < enumSize(filterDropId)) {
                UniTermConfig.setEnum(filterDropId, idx);
                refresh();
                sound();
            }
            closeFilterDrop();
            return true;
        }
        if (!r.hit(mx, my)) {
            closeFilterDrop();
            return false;
        }
        if (my >= r.y && my < r.y + FILTER_HEADER_H) {
            if (r.x + r.w - 18 <= mx && mx < r.x + r.w - 4 && my >= r.y + 2 && my < r.y + 16) {
                filterOpen = false;
                resetFilterDrop();
                return true;
            }
            closeFilterDrop();
            if (button == 0) {
                filterDragging = true;
                filterDragDx = (int) mx - filterX;
                filterDragDy = (int) my - filterY;
            }
            return true;
        }
        for (Map.Entry<String, Rect> e : filterRows.entrySet()) {
            if (!e.getValue().hit(mx, my)) continue;
            final String key = e.getKey();
            if (key.startsWith("enum:")) {
                final String id = key.substring(5);
                if (filterDropId != null && filterDropId.equals(id) && !filterDropClosing) {
                    closeFilterDrop();
                } else {
                    filterDropId = id;
                    filterDropClosing = false;
                    filterDropAnim = 0.0F;
                    filterDropRect = dropRect(id, e.getValue().y());
                }
            } else if (key.startsWith("bool:")) {
                final String id = key.substring(5);
                UniTermConfig.setBool(id, !UniTermConfig.flag(id));
                refresh();
            }
            sound();
            return true;
        }
        closeFilterDrop();
        return true;
    }

    public static void renderFilterPopupOverlay(Screen current, GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        if (!(current instanceof UniTermScreen s) || !s.filterOpen) return;
        s.flushOverlayGraphics(gg);
        s.drawFilterPopup(gg, new GuiDraw2D(gg), s.theme(), mouseX, mouseY);
    }

    private void drawFilterPopup(GuiGraphics gg, GuiDraw2D d, GuiTheme t, int mouseX, int mouseY) {
        ensureFilterPosition();
        final Rect r = filterRect();
        filterRows.clear();

        gg.flush();
        filterFlushed = true;

        final int solid = 0xFF000000 | (t.panel() & 0x00FFFFFF);
        final int solidAlt = 0xFF000000 | (t.panelAlt() & 0x00FFFFFF);
        gg.fill(r.x, r.y, r.x + r.w, r.y + r.h, solid);

        d.roundedRect(r.x, r.y, r.w, r.h, 6.0F, t.border());
        d.roundedRect(r.x + 1, r.y + 1, r.w - 2, r.h - 2, 5.0F, solid);
        d.roundedRect(r.x + 1, r.y + 1, r.w - 2, FILTER_HEADER_H, 5.0F, solidAlt);
        gg.drawString(this.font, tr("xuniterm.ui.filter.title"), r.x + 8, r.y + 5, t.accent());
        final Rect close = new Rect(r.x + r.w - 18, r.y + 2, 14, 14);
        final boolean closeHover = close.hit(mouseX, mouseY);
        d.roundedRect(close.x, close.y, close.w, close.h, 3.0F, closeHover ? t.danger() : solid);
        gg.drawString(this.font, "×", close.x + 4, close.y + 2, t.text());

        int y = r.y + FILTER_HEADER_H + 2;
        for (String[] row : FILTER_ENUMS) {
            final String id = row[0];
            final Rect rowRect = new Rect(r.x + 4, y, r.w - 8, FILTER_ROW_H - 2);
            filterRows.put("enum:" + id, rowRect);
            gg.drawString(this.font, this.font.plainSubstrByWidth(tr(row[1]), FILTER_CTRL_X - 12),
                    r.x + 7, y + 6, t.text());
            final Rect ctrl = new Rect(r.x + FILTER_CTRL_X, y + 1, r.w - FILTER_CTRL_X - 6, FILTER_ROW_H - 4);
            final boolean hover = ctrl.hit(mouseX, mouseY);
            final boolean open = filterDropId != null && !filterDropClosing && filterDropId.equals(id);
            d.roundedRect(ctrl.x, ctrl.y, ctrl.w, ctrl.h, 4.0F, open || hover ? t.accent() : t.border());
            d.roundedRect(ctrl.x + 1, ctrl.y + 1, ctrl.w - 2, ctrl.h - 2, 3.0F,
                    open || hover ? blend(solidAlt, t.accent(), 0.18F) : solidAlt);
            final String label = enumLabel(id, UniTermConfig.enumIndex(id));
            gg.drawString(this.font, this.font.plainSubstrByWidth(label, ctrl.w - 18),
                    ctrl.x + 6, ctrl.y + 4, open ? t.accent() : t.text());
            gg.drawString(this.font, "▾", ctrl.x + ctrl.w - 11, ctrl.y + 4, t.textMuted());
            y += FILTER_ROW_H;
        }
        for (String[] row : FILTER_BOOLS) {
            final String id = row[0];
            final Rect rowRect = new Rect(r.x + 4, y, r.w - 8, FILTER_ROW_H - 2);
            filterRows.put("bool:" + id, rowRect);
            final boolean on = UniTermConfig.flag(id);
            gg.drawString(this.font, this.font.plainSubstrByWidth(tr(row[1]), r.w - 48),
                    r.x + 7, y + 6, t.text());
            final int tx = r.x + r.w - 34;
            final int ty = y + 3;
            d.roundedRect(tx, ty, 26, 12, 6.0F, on ? t.accent() : solidAlt);
            d.circle(tx + 6 + 13 * (on ? 1.0F : 0.0F), ty + 6, 4.0F, on ? 0xFFFFFFFF : t.textMuted());
            y += FILTER_ROW_H;
        }

        if (filterDropId != null && filterDropAnim > 0.01F) {
            final Rect full = dropRect(filterDropId, filterRows.get("enum:" + filterDropId).y());
            final int ph = Math.max(2, Math.round(full.h() * Math.min(1.0F, filterDropAnim)));
            final Rect dr = new Rect(full.x(), full.y(), full.w(), ph);
            filterDropRect = full;
            gg.fill(dr.x(), dr.y(), dr.x() + dr.w(), dr.y() + dr.h(), solid);
            d.roundedRect(dr.x(), dr.y(), dr.w(), dr.h(), 5.0F, t.border());
            d.roundedRect(dr.x() + 1, dr.y() + 1, dr.w() - 2, Math.max(0, dr.h() - 2), 4.0F, solid);
            gg.enableScissor(dr.x(), dr.y(), dr.x() + dr.w(), dr.y() + dr.h());
            final int count = enumSize(filterDropId);
            final int current = UniTermConfig.enumIndex(filterDropId);
            for (int i = 0; i < count; i++) {
                final int iy = dr.y() + i * FILTER_DROP_ITEM_H;
                if (iy >= dr.y() + dr.h()) break;
                final boolean hover = !filterDropClosing && mouseX >= dr.x() && mouseX <= dr.x() + dr.w()
                        && mouseY >= iy && mouseY < iy + FILTER_DROP_ITEM_H;
                if (hover) d.roundedRect(dr.x() + 2, iy + 1, dr.w() - 4, FILTER_DROP_ITEM_H - 2, 3.0F, solidAlt);
                gg.drawString(this.font, this.font.plainSubstrByWidth(enumLabel(filterDropId, i), dr.w() - 20),
                        dr.x() + 7, iy + 3, i == current ? t.accent() : t.text());
                if (i == current) d.circle(dr.x() + dr.w() - 9, iy + FILTER_DROP_ITEM_H / 2.0F, 2.3F, t.accent());
            }

            gg.flush();
            gg.disableScissor();
        } else {
            filterDropRect = null;
        }

        gg.flush();
    }

    @Override
    public void onClose() {
        requestTerminalClose();
    }

    private void requestTerminalClose() {
        resetDragState();
        resetInvPress();
        clearGhost();
        CraftGridActions.unbindAll(this.minecraft);
        onCloseDone();
    }

    private void onCloseDone() {
        XutLog.debug("terminal onClose mini=" + mini + " overlay=" + overlayAttached);
        if (this.minecraft == null || this.minecraft.player == null) return;
        if (overlayAttached) {
            MiniTerminalOverlay.closeOverlay();
            return;
        }
        if (searchCapture) {
            searchCapture = false;
            KeyBinds.captureEnd();
        }
        RecipeViewerBridge.setTerminalContext(false);
        final Minecraft mc = this.minecraft;
        if (search != null) {
            if (mini) lastMiniQuery = search.getValue(); else lastQuery = search.getValue();
        }
        if (mini && mc != null) MiniTerminalOverlay.markClosed(mc);
        StealthBackend.cancel();
        if (mc != null) ScreenRestorer.requestReturn(mc, this.parent);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        super.mouseMoved(mouseX, mouseY);

        lastMouseX = mouseX;
        lastMouseY = mouseY;
    }

    @Override
    public void removed() {
        clearGhost();
        if (searchCapture) {
            searchCapture = false;
            KeyBinds.captureEnd();
        }
        super.removed();
    }

    private static Boolean testShiftOverride;

    public static void setTestShift(Boolean override) {
        testShiftOverride = override;
    }

    private static boolean shiftDown() {
        return testShiftOverride != null ? testShiftOverride : Screen.hasShiftDown();
    }

    public double[] testInvCenter(int invIndex) {
        if (mini || invIndex < 0 || invIndex > 35) return null;

        final int row = invIndex >= 9 ? (invIndex - 9) / 9 : 3;
        final int col = invIndex >= 9 ? (invIndex - 9) % 9 : invIndex;
        return new double[] { invX + col * CELL + CELL / 2.0D, invY + row * CELL + CELL / 2.0D };
    }

    public double[] testCraftCenter(int row, int col) {
        if (mini || row < 0 || row >= craftSize || col < 0 || col >= craftSize) return null;
        return new double[] { craftGridX + col * CELL + CELL / 2.0D, craftGridY + row * CELL + CELL / 2.0D };
    }

    public double[] testProductCenter() {
        if (mini || rectCraftProduct == null) return null;
        return new double[] { rectCraftProduct.x() + rectCraftProduct.w() / 2.0D,
                rectCraftProduct.y() + rectCraftProduct.h() / 2.0D };
    }

    public double[] testEntryCenter(int entryIndex) {
        if (entryIndex < 0 || entryIndex >= entries.size()) return null;
        final int r = entryIndex / cols;
        final int c = entryIndex % cols;
        if (r >= visibleRows) return null;
        return new double[] { gridX + c * cell + cell / 2.0D, gridY + r * cell + cell / 2.0D };
    }

    public int testEntryIndex(String identityKey) {
        for (int i = 0; i < entries.size(); i++) {
            if (identityKey.equals(entries.get(i).identityKey)) return i;
        }
        return -1;
    }

    public int testEntryIndexByItem(String itemId) {
        for (int i = 0; i < entries.size(); i++) {
            if (itemId.equals(entries.get(i).itemId)) return i;
        }
        return -1;
    }

    public String testStatus() {
        return craftStatus;
    }

    public int testCraftSize() { return craftSize; }
    public String testCraftStatus() { return craftStatus; }
    public int testCraftGridY() { return craftGridY; }
    public int testCraftGridX() { return craftGridX; }
    public int testInvY() { return invY; }
    public int testInvX() { return invX; }
    public int testArmorX() { return invX; }
    public int testSideColX() { return sideColX; }
    public int testAvatarX() { return avatarX; }
    public int testAvatarWidth() { return AVATAR_COLS * CELL; }
    public int testDollY() { return dollY; }
    public int testGridX() { return gridX; }
    public int testGridRight() { return gridX + gridW; }
    public int testPanelRight() { return panelX + panelW; }
    public int testCols() { return cols; }
    public void testSetCols(int c) { cols = clamp(c, 9, 20); layout(); }
    public int testArmorTopContainerSlot() {
        final List<Integer> armor = armorMenuSlots();
        if (armor.isEmpty() || this.minecraft == null || this.minecraft.player == null) return -1;
        final net.minecraft.world.inventory.AbstractContainerMenu menu = this.minecraft.player.containerMenu;
        final int slot = armor.get(0);
        return slot >= 0 && slot < menu.slots.size() ? menu.slots.get(slot).getContainerSlot() : -1;
    }
    public double[] testArmorCenter(int row) {
        if (mini || row < 0 || row > 3) return null;
        return new double[] { invX + CELL / 2.0D, dollY + row * CELL + CELL / 2.0D };
    }
    public double[] testOffhandCenter() {
        if (mini) return null;
        return new double[] { sideColX + CELL / 2.0D, dollY + 2 * CELL + 2 * SIDE_GAP + CELL / 2.0D };
    }
    public double[] testGridSlotCenter(int index) {
        if (index < 0 || scrollRow > 0) return null;
        final int r = index / cols;
        final int c = index % cols;
        if (r >= visibleRows) return null;
        return new double[] { gridX + c * cell + cell / 2.0D, gridY + r * cell + cell / 2.0D };
    }
    public int testCraftOutputRight() { return craftOutputX + CRAFT_OUTPUT; }
    public int testInvRight() { return invX + 9 * CELL; }
    public int testPanelLeft() { return panelX; }
    public int testPanelWidth() { return panelW; }
    public int testFilterBtnY() { return dollY; }
    public int testSettingsBtnY() { return dollY + (4 * CELL - CELL) / 2; }
    public int testOffhandBtnY() { return sideOffhandY(); }
    public int testDepositBtnBottom() { return depositBtnY + BTN_H; }
    public int testClearBtnX() { return clearBtnX; }
    public int testClearBtnY() { return clearBtnY; }
    public int testDepositBtnX() { return depositBtnX; }
    public int[] testFilterSize() { return new int[] { FILTER_W, FILTER_H }; }
    public float testFilterDropAnim() { return filterDropAnim; }
    public boolean testFilterIsOpen() { return filterOpen; }
    public boolean testArmorIconVisible(int row) { return row >= 0 && row < 4 && lastArmorIconVisible[row]; }
    public boolean testOffhandIconVisible() { return lastOffhandIconVisible; }
    public boolean testFilterFlushed() { return filterFlushed; }
    public void testRunSort() { perform("sort_run"); }
    public void testOpenFilter() { filterOpen = true; filterFlushed = false; ensureFilterPosition(); }
    public void testCloseFilter() { filterOpen = false; resetFilterDrop(); }
    public double[] testFilterEnumControlCenter(int index) {
        if (index < 0 || index >= FILTER_ENUMS.length) return null;
        final Rect r = filterRows.get("enum:" + FILTER_ENUMS[index][0]);
        if (r == null) return null;
        return new double[] { r.x() + r.w() - 6, r.y() + r.h() / 2.0 };
    }
    public int testScrollRight() { return scrollX + SCROLL_W; }
    public long testPreviewEntryAdd(String identityKey) {
        return previewEntryAdd.getOrDefault(identityKey, 0L);
    }
    public int testPreviewInvCount(int invIndex) {
        return previewInvCount.getOrDefault(invIndex, -1);
    }
    public int testPreviewCraftCount() { return previewCraftCount; }
    public int testPreviewCursorCount() { return previewCursor.getCount(); }
    public int testPreviewActive() {
        return previewInvCount.size() + previewEntryAdd.size()
                + (previewCursor.isEmpty() ? 0 : 1) + (previewCraftCell >= 0 ? 1 : 0)
                + (invDrag ? 1 : 0);
    }
    public boolean testKeyPressed(int keyCode) { return handleKey(keyCode, 0); }
    public void testRefreshNow() { refresh(); }
    public String testOrderKeys() { return String.join(",", shiftOrderKeys); }
    public int testMenuSlotAt(double mx, double my) { return menuSlotAt(mx, my); }
    public int testTransitHidden(int inv, ItemStack stack) { return transitHiddenCount(inv, stack); }
    public long testOptimisticDelta(String identity) { return optimisticDelta(identity); }
    public boolean testHiddenCursor() { return hasOptimisticStore(); }
    public String testDragDiag() {
        return "pointerDrag=" + pointerDrag + " moved=" + pointerDragMoved
                + " menuSlots=" + pointerDragMenuSlots + " entries=" + pointerDragEntries
                + " craftCells=" + pointerDragCraftCells + " sameMenu="
                + (pointerDragMenu != null && this.minecraft != null && this.minecraft.player != null
                && pointerDragMenu == this.minecraft.player.containerMenu
                && pointerDragContainerId == this.minecraft.player.containerMenu.containerId);
    }
    public String testEntryTooltip(String identityKey) {
        for (TerminalEntry e : entries) {
            if (identityKey.equals(e.identityKey)) {
                final StringBuilder sb = new StringBuilder();
                for (Component c : entryTooltipLines(e)) sb.append(c.getString()).append('\n');
                return sb.toString();
            }
        }
        return "";
    }

    public String testUnreachableTooltip() {
        final ContainerRecord rec = new ContainerRecord(8, -60, 2, "minecraft:overworld", 27, 0, List.of());
        final TerminalEntry.Source src = new TerminalEntry.Source(rec, 0, 65, false, 6.7D);
        final TerminalEntry e = new TerminalEntry("minecraft:chest|{}", "minecraft:chest", "箱子", "minecraft",
                new ItemStack(net.minecraft.world.item.Items.CHEST), 65, 0, List.of(src), false, false, 6.7D);
        final StringBuilder sb = new StringBuilder();
        for (Component c : entryTooltipLines(e)) sb.append(c.getString()).append('\n');
        return sb.toString();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (GlobalSortService.isPlanning() || GlobalSortService.isRunning()) return true;
        if (RecipeViewerOverlay.mouseClicked(this, mouseX, mouseY, button)) return true;
        return handleMouseDown(mouseX, mouseY, button) || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (RecipeViewerOverlay.mouseReleased(this, mouseX, mouseY, button)) {
            super.mouseReleased(mouseX, mouseY, button);
            return true;
        }
        XutLog.debug("terminal mouse released " + mouseX + "," + mouseY + " button=" + button
                + " invPress=" + invPress + " drag=" + invDrag);
        handleMouseUp(mouseX, mouseY, button);
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (RecipeViewerOverlay.mouseDragged(this, mouseX, mouseY, button, dragX, dragY)) return true;
        return handleDragged(mouseX, mouseY, button) || super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double delta) {
        if (GlobalSortService.isPlanning() || GlobalSortService.isRunning()) return true;
        if (RecipeViewerOverlay.mouseScrolled(this, mouseX, mouseY, scrollX, delta)) return true;
        return handleScroll(mouseX, mouseY, delta) || super.mouseScrolled(mouseX, mouseY, scrollX, delta);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (GlobalSortService.isPlanning() || GlobalSortService.isRunning()) {
            if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
                GlobalSortService.requestStop();
                message("xuniterm.ui.sort.stopping");
            }
            return true;
        }

        if (RecipeViewerOverlay.emiSearchActive()
                && RecipeViewerOverlay.keyPressed(keyCode, scanCode, modifiers)) return true;
        return handleKey(keyCode, modifiers)
                || RecipeViewerOverlay.keyPressed(keyCode, scanCode, modifiers)
                || super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (GlobalSortService.isPlanning() || GlobalSortService.isRunning()) return true;

        if (RecipeViewerOverlay.charTyped(codePoint, modifiers)) return true;
        return super.charTyped(codePoint, modifiers);
    }

    public boolean overlayKeyPressed(int keyCode, int scanCode, int modifiers) {
        final int action = overlayKeyAction(keyCode, modifiers);
        if (action == 1) return true;
        if (action == 2) {
            search.keyPressed(keyCode, scanCode, modifiers);
            return true;
        }
        return false;
    }

    public boolean overlayCharTyped(char codePoint, int modifiers) {
        if (search != null && search.isFocused()) {
            search.charTyped(codePoint, modifiers);
            return true;
        }
        return false;
    }
}
