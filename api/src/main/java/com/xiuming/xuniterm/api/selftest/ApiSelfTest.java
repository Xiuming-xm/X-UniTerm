package com.xiuming.xuniterm.api.selftest;

import com.xiuming.xuniterm.api.action.ClickSemantics;
import com.xiuming.xuniterm.api.action.ClickStep;
import com.xiuming.xuniterm.api.action.ExactTakePlanner;
import com.xiuming.xuniterm.api.action.Intent;
import com.xiuming.xuniterm.api.action.ExactTakePlanner.Result;
import com.xiuming.xuniterm.api.craft.CraftBackup;
import com.xiuming.xuniterm.api.craft.CraftCheck;
import com.xiuming.xuniterm.api.craft.CraftInput;
import com.xiuming.xuniterm.api.compat.QuickShulkerMode;
import com.xiuming.xuniterm.api.compat.QuickShulkerPolicy;
import com.xiuming.xuniterm.api.craft.CraftIngredient;
import com.xiuming.xuniterm.api.craft.CraftPlan;
import com.xiuming.xuniterm.api.craft.CraftPlanner;
import com.xiuming.xuniterm.api.craft.CraftRecipe;
import com.xiuming.xuniterm.api.craft.CraftSequenceBuilder;
import com.xiuming.xuniterm.api.craft.CraftResult;
import com.xiuming.xuniterm.api.craft.CraftSequence;
import com.xiuming.xuniterm.api.craft.CraftStep;
import com.xiuming.xuniterm.api.craft.CraftStepType;
import com.xiuming.xuniterm.api.model.ItemIdentity;
import com.xiuming.xuniterm.api.model.ReachFilter;
import com.xiuming.xuniterm.api.model.ReachPolicy;
import com.xiuming.xuniterm.api.model.RelocationPath;
import com.xiuming.xuniterm.api.query.PinyinIndex;
import com.xiuming.xuniterm.api.query.QueryParser;
import com.xiuming.xuniterm.api.query.SearchCompleter;
import com.xiuming.xuniterm.api.query.SearchDoc;
import com.xiuming.xuniterm.api.query.SearchText;
import com.xiuming.xuniterm.api.screen.ScreenPolicy;
import com.xiuming.xuniterm.api.sort.CountBasis;
import com.xiuming.xuniterm.api.sort.FillDirection;
import com.xiuming.xuniterm.api.sort.MoveKind;
import com.xiuming.xuniterm.api.sort.CrossContainer;
import com.xiuming.xuniterm.api.sort.CrossSortPlan;
import com.xiuming.xuniterm.api.sort.CrossSortPlanner;
import com.xiuming.xuniterm.api.sort.CrossSortPolicy;
import com.xiuming.xuniterm.api.sort.GlobalSortPlan;
import com.xiuming.xuniterm.api.sort.GlobalSortPlanner;
import com.xiuming.xuniterm.api.sort.SlotSnapshot;
import com.xiuming.xuniterm.api.sort.SortKey;
import com.xiuming.xuniterm.api.sort.SortMove;
import com.xiuming.xuniterm.api.sort.SortOrder;
import com.xiuming.xuniterm.api.sort.SortPlan;
import com.xiuming.xuniterm.api.sort.SortPlanner;
import com.xiuming.xuniterm.api.sort.SortPolicy;
import com.xiuming.xuniterm.api.sort.SortSimulator;
import com.xiuming.xuniterm.api.sort.TerminalSortMode;
import java.util.ArrayList;
import java.util.List;

public final class ApiSelfTest {
   private static int ok;
   private static int fail;

   private ApiSelfTest() {
   }

   public static void main(String[] var0) {
      testClickSemantics();
      testExactTake();
      testReach();
      testScreen();
      testQuery();
      testCompleter();
      testSort();
      testCraft();
      testCraftPlanner();
      testCrossSort();
      testGlobalSort();
      testRelocation();
      testQuickShulker();
      System.out.println("[XUT-API] SELFTEST DONE ok=" + ok + " fail=" + fail);
      if (fail > 0) {
         System.exit(1);
      }
   }

   private static void check(boolean var0, String var1) {
      if (var0) {
         ok++;
      } else {
         fail++;
         System.out.println("[XUT-API] FAIL " + var1);
      }
   }

   private static void testClickSemantics() {
      check(ClickSemantics.resolve(false, 0, false) == Intent.TAKE_ALL_TO_CURSOR, "click.empty.left");
      check(ClickSemantics.resolve(false, 1, false) == Intent.TAKE_HALF_TO_CURSOR, "click.empty.right");
      check(ClickSemantics.resolve(false, 0, true) == Intent.SHIFT_TAKE_ALL_TO_INVENTORY, "click.empty.shift.left");
      check(ClickSemantics.resolve(false, 1, true) == Intent.SHIFT_TAKE_HALF_TO_INVENTORY, "click.empty.shift.right");
      check(ClickSemantics.resolve(true, 0, false) == Intent.PLACE_ALL_FROM_CURSOR, "click.has.left");
      check(ClickSemantics.resolve(true, 1, false) == Intent.PLACE_ONE_FROM_CURSOR, "click.has.right");
      check(ClickSemantics.resolve(true, 0, true) == Intent.PLACE_ALL_FROM_CURSOR, "click.has.shift.left");
      check(ClickSemantics.resolve(true, 1, true) == Intent.PLACE_ONE_FROM_CURSOR, "click.has.shift.right");
      check(ClickSemantics.resolve(false, 2, false) == null, "click.invalid.button");
      check(ClickSemantics.panelClick(true) == Intent.RETURN_CURSOR_TO_INVENTORY, "click.panel.has");
      check(ClickSemantics.panelClick(false) == null, "click.panel.empty");

      for (Intent var3 : Intent.values()) {
         check(!ClickSemantics.usesQuickMove(var3), "click.no.quickmove." + var3);
      }
   }

   private static void testExactTake() {
      for (int var0 = 1; var0 <= 64; var0++) {
         Result var1 = ExactTakePlanner.planTake(64, var0, 3);
         boolean var2 = var1.ok() && var1.cursorCount() == var0 && var1.slotCount() == 64 - var0 && var1.steps().size() == 1 + (64 - var0);

         for (ClickStep var4 : var1.steps()) {
            if (var4.slot() != 3 || var4.shift() || ClickSemantics.usesQuickMove(var4.intent())) {
               var2 = false;
            }
         }

         if (var0 == 64) {
            var2 &= var1.steps().size() == 1
               && ((ClickStep)var1.steps().get(0)).left()
               && ((ClickStep)var1.steps().get(0)).intent() == Intent.TAKE_ALL_TO_CURSOR;
         } else {
            var2 &= ((ClickStep)var1.steps().get(0)).left() && ((ClickStep)var1.steps().get(0)).intent() == Intent.TAKE_ALL_TO_CURSOR;

            for (int var10 = 1; var10 < var1.steps().size(); var10++) {
               var2 &= ((ClickStep)var1.steps().get(var10)).right() && ((ClickStep)var1.steps().get(var10)).intent() == Intent.PLACE_ONE_FROM_CURSOR;
            }
         }

         check(var2, "take.exact." + var0);
         int var11 = var1.cursorCount();
         int var14 = var1.slotCount();
         check(var11 + var14 == 64, "take.conserve." + var0);
         check(var11 == var0, "take.requested." + var0);
      }

      check(!ExactTakePlanner.planTake(10, 11, 0).ok(), "take.insufficient");
      check(!ExactTakePlanner.planTake(10, 0, 0).ok(), "take.zero");
      check(!ExactTakePlanner.planTake(10, 5, -1).ok(), "take.invalid.slot");
      check(!ExactTakePlanner.planTake(0, 1, 0).ok(), "take.empty");
      Result var5 = ExactTakePlanner.planStore(64, 64, 2, 64);
      check(
         var5.ok()
            && var5.cursorCount() == 0
            && var5.slotCount() == 64
            && var5.steps().size() == 1
            && ((ClickStep)var5.steps().get(0)).intent() == Intent.PLACE_ALL_FROM_CURSOR,
         "store.exact.all"
      );
      Result var6 = ExactTakePlanner.planStore(64, 3, 2, 10);
      check(var6.ok() && var6.cursorCount() == 61 && var6.slotCount() == 3 && var6.steps().size() == 3, "store.exact.part");

      for (ClickStep var12 : var6.steps()) {
         check(var12.right() && var12.intent() == Intent.PLACE_ONE_FROM_CURSOR && !var12.shift(), "store.step");
      }

      check(!ExactTakePlanner.planStore(10, 5, 2, 3).ok(), "store.target.full");
      check(!ExactTakePlanner.planStore(0, 1, 2, 10).ok(), "store.empty");

      for (int var9 = 1; var9 <= 32; var9++) {
         for (int var13 = 1; var13 <= var9; var13 += 5) {
            Result var15 = ExactTakePlanner.planStore(var9, var13, 1, 64);
            check(var15.ok() && var15.cursorCount() + var13 == var9 && var15.slotCount() == var13, "store.conserve." + var9 + "." + var13);
         }
      }
   }

   private static void testReach() {
      check(ReachPolicy.effectiveRange(5.5, false) == 5.5, "reach.default");
      check(ReachPolicy.effectiveRange(7.0, false) == 6.0, "reach.clamp.normal");

      check(ReachPolicy.effectiveRange(7.0, true) == 50.0, "reach.bypass.max");
      check(ReachPolicy.effectiveRange(5.5, true) == 50.0, "reach.bypass.overrides_config");
      check(ReachPolicy.effectiveRange(60.0, true) == 50.0, "reach.clamp.bypass");
      check(ReachPolicy.effectiveRange(60.0, false) == 6.0, "reach.clamp.both");
      check(ReachPolicy.effectiveRange(3.2, false) == 3.2, "reach.custom");
      check(ReachPolicy.effectiveRange(0.0, false) == 5.5, "reach.zero.default");
      check(ReachPolicy.effectiveRange(-1.0, false) == 5.5, "reach.negative.default");
      check(ReachPolicy.effectiveRange(Double.NaN, false) == 5.5, "reach.nan.default");
      check(ReachPolicy.isReachable(5.5, 5.5, false), "reach.edge");
      check(!ReachPolicy.isReachable(5.6, 5.5, false), "reach.beyond");
      check(ReachPolicy.isReachable(6.0, 10.0, false), "reach.clamped.normal");
      check(!ReachPolicy.isReachable(6.1, 10.0, false), "reach.clamped.normal.beyond");
      check(ReachPolicy.isReachable(50.0, 100.0, true), "reach.clamped.bypass");
      check(!ReachPolicy.isReachable(50.1, 100.0, true), "reach.clamped.bypass.beyond");
      check(ReachPolicy.matchesFilter(ReachFilter.ALL, false) && ReachPolicy.matchesFilter(ReachFilter.ALL, true), "reach.filter.all");
      check(
         ReachPolicy.matchesFilter(ReachFilter.REACHABLE_ONLY, true) && !ReachPolicy.matchesFilter(ReachFilter.REACHABLE_ONLY, false), "reach.filter.reachable"
      );
      check(
         ReachPolicy.matchesFilter(ReachFilter.UNREACHABLE_ONLY, false) && !ReachPolicy.matchesFilter(ReachFilter.UNREACHABLE_ONLY, true),
         "reach.filter.unreachable"
      );
   }

   private static void testScreen() {
      check(
         ScreenPolicy.matches("net.minecraft.client.gui.screens.inventory.ChestScreen", "net.minecraft.client.gui.screens.inventory.ChestScreen"),
         "screen.exact"
      );
      check(ScreenPolicy.matches("net.example.*", "net.example.gui.Foo"), "screen.regex.star");
      check(ScreenPolicy.matches("*.ChestScreen", "a.b.ChestScreen"), "screen.star.suffix");
      check(ScreenPolicy.matches(".*", "anything"), "screen.any");
      check(!ScreenPolicy.matches("net.example.*", "org.other.Foo"), "screen.nomatch");
      check(ScreenPolicy.matchesList("a.Screen, b.*", "b.c.D"), "screen.list");
      check(ScreenPolicy.isEnabled("c", "a,b"), "screen.enabled");
      check(!ScreenPolicy.isEnabled("b", "a,b"), "screen.disabled");
      check(ScreenPolicy.isDefaultExpanded("x", "x", "", ""), "screen.fixed");
      check(ScreenPolicy.isDefaultExpanded("y", "", "y", ""), "screen.expanded");
      check(!ScreenPolicy.isDefaultExpanded("x", "x", "", "x"), "screen.disabled.wins");
      check(!ScreenPolicy.isDefaultExpanded("z", "x", "y", ""), "screen.not.expanded");
      check(ScreenPolicy.parseList(" a , b ; a ").equals(List.of("a", "b")), "screen.parse");
      check(ScreenPolicy.joinList(List.of("a", "b")).equals("a,b"), "screen.join");
   }

   private static void testQuery() {
      check(SearchText.matches("石头", "shitou"), "pinyin.full");
      check(SearchText.matches("石头", "st"), "pinyin.initials");
      check(SearchText.matches("石头", "石头"), "pinyin.han");
      check(!PinyinIndex.matches("石头", "shi'tou"), "pinyin.syllable.raw");
      check(PinyinIndex.matches("石头", "shi"), "pinyin.syllables");
      SearchDoc var0 = new SearchDoc("Create Sandstone", List.of("create", "机械动力"), List.of("minecraft:sandstone"), "A stone block");
      SearchDoc var1 = new SearchDoc("Gravel", List.of("minecraft"), List.of("minecraft:gravel"), "Loose rocks");
      check(QueryParser.parse("").matches(var0), "query.empty");
      check(QueryParser.parse("   ").isEmpty(), "query.blank");
      check(QueryParser.parse("@create").matches(var0) && !QueryParser.parse("@create").matches(var1), "query.mod");
      check(QueryParser.parse("@机械动力").matches(var0), "query.mod.cn");
      check(!QueryParser.parse("@create !sand").matches(var0), "query.not");
      check(QueryParser.parse("!sand").matches(var1) && !QueryParser.parse("!sand").matches(var0), "query.not.plain");
      check(QueryParser.parse("gravel | sandstone").matches(var0) && QueryParser.parse("gravel | sandstone").matches(var1), "query.or");
      check(!QueryParser.parse("sand & gravel").matches(var0) && !QueryParser.parse("sand & gravel").matches(var1), "query.and");
      check(QueryParser.parse("#logs").matches(new SearchDoc("Oak Log", List.of(), List.of("minecraft:logs"), "")), "query.tag");
      check(QueryParser.parse("$stone").matches(var0) && !QueryParser.parse("$stone").matches(var1), "query.tooltip");
      check(QueryParser.parse("!@create").matches(var1) && !QueryParser.parse("!@create").matches(var0), "query.not.mod");
      check(QueryParser.parse("|").matches(var1), "query.only.or");
   }

   private static void testCompleter() {
      List var0 = List.of("Create", "createaddition", "cre", "crimson", "stone");
      List var1 = SearchCompleter.complete("cre", var0);
      check(
         var1.size() == 3 && ((String)var1.get(0)).equals("cre") && ((String)var1.get(1)).equals("createaddition") && ((String)var1.get(2)).equals("Create"),
         "complete.order"
      );
      check(SearchCompleter.complete("zzz", var0).isEmpty(), "complete.none");
      check(SearchCompleter.sanitize("Create | Iron & / x\\\"y").equals("CreateIronxy"), "complete.sanitize");
      ArrayList var2 = new ArrayList();

      for (int var3 = 0; var3 < 200; var3++) {
         var2.add("item" + var3);
      }

      List var4 = SearchCompleter.complete("item", var2);
      check(var4.size() == 64, "complete.cap");
      check(((String)SearchCompleter.complete("item", var2).get(0)).equals("item0"), "complete.shortest");
   }

   private static ItemIdentity id(String var0, String var1, int var2) {
      return new ItemIdentity("k:" + var1 + ":" + var0, var1 + ":" + var0, var0, var1, var2);
   }

   private static SlotSnapshot snap(int var0, ItemIdentity var1, long var2, int var4, boolean var5) {
      return new SlotSnapshot(var0, var1, var2, var4, var5);
   }

   private static void testSort() {
      ItemIdentity var0 = id("cobble", "minecraft", 1);
      ItemIdentity var1 = id("dirt", "minecraft", 2);
      ItemIdentity var2 = id("iron", "minecraft", 3);
      List var3 = List.of(
         snap(0, var0, 64L, 64, false),
         snap(1, var1, 32L, 64, false),
         snap(2, var0, 10L, 64, false),
         snap(3, null, 0L, 0, false),
         snap(4, var1, 5L, 64, true),
         snap(5, null, 0L, 0, false)
      );
      SortPlan var4 = SortPlanner.plan(var3, SortPolicy.defaults());
      check(!var4.isSkipped() && !var4.noOp() && var4.expectedTotal() == 111L, "sort.basic.plan");
      check(var4.expectedFinal().size() == 6, "sort.basic.size");
      check(
         ((SlotSnapshot)var4.expectedFinal().get(0)).identity().equals(var0) && ((SlotSnapshot)var4.expectedFinal().get(0)).count() == 64L, "sort.basic.slot0"
      );
      check(
         ((SlotSnapshot)var4.expectedFinal().get(1)).identity().equals(var0) && ((SlotSnapshot)var4.expectedFinal().get(1)).count() == 10L, "sort.basic.slot1"
      );
      check(
         ((SlotSnapshot)var4.expectedFinal().get(2)).identity().equals(var1) && ((SlotSnapshot)var4.expectedFinal().get(2)).count() == 32L, "sort.basic.slot2"
      );
      check(((SlotSnapshot)var4.expectedFinal().get(3)).isEmpty() && ((SlotSnapshot)var4.expectedFinal().get(5)).isEmpty(), "sort.basic.empties");
      check(
         ((SlotSnapshot)var4.expectedFinal().get(4)).locked()
            && ((SlotSnapshot)var4.expectedFinal().get(4)).count() == 5L
            && ((SlotSnapshot)var4.expectedFinal().get(4)).identity().equals(var1),
         "sort.basic.locked"
      );
      SortPlan var5 = SortPlanner.plan(var4.expectedFinal(), SortPolicy.defaults());
      check(var5.noOp() && var5.moves().isEmpty() && !var5.isSkipped(), "sort.idempotent");
      com.xiuming.xuniterm.api.sort.SortSimulator.Result var6 = SortSimulator.apply(var3, var4.moves());
      check(var6.ok() && var6.total() == 111L && var6.snapshots().equals(var4.expectedFinal()), "sort.simulate");
      SortPlan var7 = SortPlanner.plan(var3, SortPolicy.defaults());
      check(var4.moves().equals(var7.moves()) && var4.estimatedClicks() == var7.estimatedClicks(), "sort.deterministic");

      for (SortMove var9 : var4.moves()) {
         check(var9.kind() != MoveKind.SWAP || var9.fromSlot() != 4 && var9.toSlot() != 4, "sort.locked.not.moved");
      }

      SortPolicy var20 = new SortPolicy(SortKey.TOTAL_QUANTITY, SortOrder.DESC, FillDirection.ROWS, false, true, 1L);
      SortPlan var21 = SortPlanner.plan(var3, var20);
      check(var21.isSkipped() && var21.skipReason().equals("budget_exceeded") && var21.moves().isEmpty() && var21.noOp(), "sort.budget");
      check(var21.expectedFinal().equals(var3), "sort.budget.keeps.input");
      SortPlan var10 = SortPlanner.plan(
         List.of(snap(0, var0, 40L, 64, false), snap(1, var0, 30L, 64, false), snap(2, null, 0L, 0, false)), SortPolicy.defaults()
      );
      check(
         ((SlotSnapshot)var10.expectedFinal().get(0)).count() == 64L
            && ((SlotSnapshot)var10.expectedFinal().get(1)).count() == 6L
            && ((SlotSnapshot)var10.expectedFinal().get(2)).isEmpty(),
         "sort.merge.split"
      );
      check(
         var10.moves().size() == 1 && ((SortMove)var10.moves().get(0)).kind() == MoveKind.MERGE_INTO && ((SortMove)var10.moves().get(0)).count() == 24L,
         "sort.merge.move"
      );
      check(var10.expectedTotal() == 70L, "sort.merge.total");
      SortPlan var11 = SortPlanner.plan(var10.expectedFinal(), SortPolicy.defaults());
      check(var11.noOp() && var11.moves().isEmpty(), "sort.merge.idempotent");
      SortPolicy var12 = new SortPolicy(SortKey.STACK_QUANTITY, SortOrder.DESC, FillDirection.ROWS, false, true, 120L);
      SortPlan var13 = SortPlanner.plan(List.of(snap(0, var0, 10L, 64, false), snap(1, var1, 64L, 64, false), snap(2, var2, 64L, 64, false)), var12);
      check(
         ((SlotSnapshot)var13.expectedFinal().get(0)).identity().equals(var1)
            && ((SlotSnapshot)var13.expectedFinal().get(1)).identity().equals(var2)
            && ((SlotSnapshot)var13.expectedFinal().get(2)).identity().equals(var0),
         "sort.stack.desc"
      );
      check(var13.expectedTotal() == 138L, "sort.stack.total");
      SortPlan var14 = SortPlanner.plan(List.of(snap(0, var0, 1L, 1, false), snap(1, var0, 1L, 1, false)), SortPolicy.defaults());
      check(
         var14.noOp() && ((SlotSnapshot)var14.expectedFinal().get(0)).count() == 1L && ((SlotSnapshot)var14.expectedFinal().get(1)).count() == 1L,
         "sort.nonstackable"
      );
      long var15 = 9223372036854775802L;
      SortPlan var17 = SortPlanner.plan(
         List.of(snap(0, var0, var15, Integer.MAX_VALUE, false), snap(1, var1, 10L, Integer.MAX_VALUE, false)), SortPolicy.defaults()
      );
      check(var17.expectedTotal() == Long.MAX_VALUE, "sort.total.saturate");
      check(!var17.isSkipped(), "sort.oversized.accepted");
      SortPlan var18 = SortPlanner.plan(List.of(snap(0, var0, 1L, 64, false), snap(0, var1, 1L, 64, false)), SortPolicy.defaults());
      check(var18.skipReason().equals("invalid_snapshot"), "sort.invalid.duplicate");
      SortPlan var19 = SortPlanner.plan(List.of(snap(0, null, 0L, 0, false)), SortPolicy.defaults());
      check(var19.noOp() && var19.expectedTotal() == 0L, "sort.empty");
      check(TerminalSortMode.values().length == 5 && CountBasis.values().length == 2, "sort.enums");
   }

   private static void testCraft() {
      CraftInput var0 = new CraftInput(0, "minecraft:oak_planks", 4L);
      CraftInput var1 = new CraftInput(1, "minecraft:stick", 2L);
      CraftResult var2 = new CraftResult("minecraft:wooden_sword", 1L);
      CraftPlan var3 = new CraftPlan("minecraft:wooden_sword", 3, 3, List.of(var0, var1), var2, List.of("container@1"), List.of());
      check(var3.totalInputCount() == 6L, "craft.total");
      check(var3.isCraftable(), "craft.craftable");
      CraftInput var4 = new CraftInput(2, "minecraft:diamond", 1L);
      CraftPlan var5 = new CraftPlan("minecraft:wooden_sword", 3, 3, List.of(var0, var4), var2, List.of(), List.of(var4));
      check(!var5.isCraftable() && var5.missingKeys().equals(List.of("minecraft:diamond")), "craft.missing");
      CraftSequence var6 = new CraftSequence(
         "minecraft:wooden_sword",
         List.of(
            new CraftStep(CraftStepType.TAKE_FROM_SOURCE, 1, -1, "minecraft:oak_planks", 4L),
            new CraftStep(CraftStepType.PLACE_INTO_GRID, -1, 0, "minecraft:oak_planks", 4L),
            new CraftStep(CraftStepType.TAKE_FROM_SOURCE, 2, -1, "minecraft:stick", 2L),
            new CraftStep(CraftStepType.PLACE_INTO_GRID, -1, 1, "minecraft:stick", 2L),
            new CraftStep(CraftStepType.TAKE_PRODUCT, 0, -1, "minecraft:wooden_sword", 1L)
         ),
         List.of(new CraftBackup(5, "minecraft:oak_planks", 12L)),
         var2,
         true
      );
      check(CraftCheck.verify(var3, var6).isEmpty(), "craft.verify.ok");
      check(
         var6.totalTakenFromSources() == 6L && var6.totalPlacedIntoGrid() == 6L && var6.totalProductTaken() == 1L && var6.backupTotal() == 12L,
         "craft.conserve"
      );
      CraftSequence var7 = new CraftSequence("minecraft:wooden_sword", var6.steps(), var6.backups(), var2, false);
      check(CraftCheck.verify(var3, var7).equals("missing_crafting_table"), "craft.need.table");
      CraftSequence var8 = new CraftSequence("minecraft:wooden_sword", var6.steps(), var6.backups(), new CraftResult("minecraft:wooden_sword", 2L), true);
      check(CraftCheck.verify(var3, var8).equals("output_mismatch"), "craft.output");
      CraftSequence var9 = new CraftSequence(
         "minecraft:wooden_sword",
         List.of(
            new CraftStep(CraftStepType.TAKE_FROM_SOURCE, 1, -1, "minecraft:oak_planks", 4L),
            new CraftStep(CraftStepType.PLACE_INTO_GRID, -1, 0, "minecraft:oak_planks", 4L),
            new CraftStep(CraftStepType.TAKE_FROM_SOURCE, 2, -1, "minecraft:stick", 1L),
            new CraftStep(CraftStepType.PLACE_INTO_GRID, -1, 1, "minecraft:stick", 1L),
            new CraftStep(CraftStepType.TAKE_PRODUCT, 0, -1, "minecraft:wooden_sword", 1L)
         ),
         List.of(),
         var2,
         true
      );
      check(CraftCheck.verify(var3, var9).equals("input_conservation"), "craft.input");
   }

   private static void testCraftPlanner() {
      final CraftResult stickOut = new CraftResult("minecraft:stick", 4);
      final CraftIngredient planks = new CraftIngredient(0, 1, List.of("minecraft:oak_planks", "minecraft:spruce_planks"), List.of());
      final CraftIngredient plank2 = new CraftIngredient(1, 1, List.of("minecraft:oak_planks", "minecraft:spruce_planks"), List.of());
      final CraftRecipe recipe = new CraftRecipe("minecraft:stick", 2, 2,
              List.of(planks, plank2), stickOut, List.of(new CraftResult("minecraft:bowl", 1)), false);
      check(recipe.fits2x2() && recipe.output().count() == 4, "craft.recipe");
      check(planks.accepts("minecraft:oak_planks|{}") && !planks.accepts("minecraft:stick|{}"), "craft.ingredient");
      final java.util.Map<String, Long> avail = new java.util.LinkedHashMap<>();
      avail.put("minecraft:oak_planks|{}", 2L);
      final CraftPlan plan = CraftPlanner.plan(recipe, avail);
      check(plan.isCraftable() && plan.totalInputCount() == 2, "craft.plan.ok");
      check(plan.inputs().get(0).identityKey().equals("minecraft:oak_planks|{}"), "craft.plan.choose");
      final CraftSequence seq = CraftSequenceBuilder.build(plan, recipe, CraftSequenceBuilder.uniformSlots(
              List.of("minecraft:oak_planks|{}"), 3));
      check(seq.steps().size() == 6 && seq.product().count() == 4, "craft.sequence");
      check(CraftCheck.verify(plan, seq).isEmpty(), "craft.sequence.verify");
      check(seq.steps().stream().anyMatch(s -> s.type() == CraftStepType.RETURN_LEFTOVER), "craft.sequence.leftover");
      final java.util.Map<String, Long> lack = new java.util.LinkedHashMap<>();
      lack.put("minecraft:oak_planks|{}", 1L);
      final CraftPlan missing = CraftPlanner.plan(recipe, lack);
      check(!missing.isCraftable() && missing.missing().size() == 1, "craft.plan.missing");
      check(QuickShulkerMode.values().length == 3, "compat.quickshulker.enum");
   }

   private static void testGlobalSort() {
      final ItemIdentity cobble = new ItemIdentity("minecraft:cobblestone|", "minecraft:cobblestone", "Cobblestone", "minecraft", 1);
      final ItemIdentity dirt = new ItemIdentity("minecraft:dirt|", "minecraft:dirt", "Dirt", "minecraft", 2);
      final GlobalSortPlanner.Container a = new GlobalSortPlanner.Container("a", List.of(
              new SlotSnapshot(0, cobble, 64, 64, false), new SlotSnapshot(1, null, 0, 0, false)));
      final GlobalSortPlanner.Container b = new GlobalSortPlanner.Container("b", List.of(
              new SlotSnapshot(0, dirt, 32, 64, false)));
      final SortPolicy byName = new SortPolicy(SortKey.DISPLAY_NAME, SortOrder.ASC, FillDirection.ROWS, false, false, 120L);
      final GlobalSortPlan plan = GlobalSortPlanner.plan(List.of(a, b), byName);
      check(!plan.isSkipped() && plan.expectedTotal() == 96L, "global.sort.total");
      check(plan.moves().stream().anyMatch(m -> m.sourceContainer().equals("b") && m.targetContainer().equals("a")), "global.sort.cross-move");
      check(GlobalSortPlanner.plan(List.of(
              new GlobalSortPlanner.Container("a", List.of(
                      new SlotSnapshot(0, cobble, 64, 64, false), new SlotSnapshot(1, dirt, 32, 64, false))),
              new GlobalSortPlanner.Container("b", List.of())), byName).noOp(), "global.sort.noop");
      check(GlobalSortPlanner.plan(List.of(a, b), new SortPolicy(SortKey.TOTAL_QUANTITY, SortOrder.DESC,
              FillDirection.ROWS, false, false, -1L)).expectedTotal() == 96L, "global.sort.no-cap");
      check(GlobalSortPlanner.total(List.of(a, b)) == 96L, "global.sort.sum");
   }

   private static void testCrossSort() {
      final ItemIdentity cobble = new ItemIdentity("minecraft:cobblestone|", "minecraft:cobblestone", "Cobblestone", "minecraft", 1);
      final List<SlotSnapshot> a = List.of(
              new SlotSnapshot(0, cobble, 64, 64, false),
              new SlotSnapshot(1, cobble, 10, 64, false),
              new SlotSnapshot(2, null, 0, 0, false));
      final List<SlotSnapshot> b = List.of(
              new SlotSnapshot(0, cobble, 50, 64, false),
              new SlotSnapshot(1, null, 0, 0, false));
      final CrossSortPolicy policy = new CrossSortPolicy(SortPolicy.defaults(), false, List.of(), 3, 100);
      final CrossSortPlan plan = CrossSortPlanner.plan(List.of(
              new CrossContainer("a", a, false), new CrossContainer("b", b, false)), policy);
      check(!plan.noOp() && plan.moves().size() >= 1 && plan.expectedTotal() == 124L, "cross.merge.plan");
      final CrossSortPlan budget = CrossSortPlanner.plan(List.of(
              new CrossContainer("a", a, false), new CrossContainer("b", b, false)),
              new CrossSortPolicy(SortPolicy.defaults(), false, List.of(), 3, 1));
      check(budget.isSkipped() && budget.moves().isEmpty(), "cross.merge.budget");
      final CrossSortPolicy mainOnly = new CrossSortPolicy(SortPolicy.defaults(), false, List.of(), 3, 100, true);
      final CrossSortPlan mainPlan = CrossSortPlanner.plan(List.of(
              new CrossContainer("a", a, true), new CrossContainer("b", b, false)), mainOnly);
      check(mainPlan.moves().stream().allMatch(m -> m.targetKey().equals("a")), "cross.merge.main-only");
      final CrossSortPlan idem = CrossSortPlanner.plan(List.of(
              new CrossContainer("a", List.of(new SlotSnapshot(0, cobble, 64, 64, false)), false),
              new CrossContainer("b", List.of(new SlotSnapshot(0, cobble, 64, 64, false)), false)), policy);
      check(idem.noOp(), "cross.merge.noop");
   }
   private static void testQuickShulker() {
      final QuickShulkerPolicy.Resolution auto = QuickShulkerPolicy.resolve(QuickShulkerMode.AUTO, true);
      check(auto.enabled() && !auto.fallbackOff(), "qs.auto.on");
      final QuickShulkerPolicy.Resolution autoOff = QuickShulkerPolicy.resolve(QuickShulkerMode.AUTO, false);
      check(!autoOff.enabled() && !autoOff.fallbackOff(), "qs.auto.off");
      final QuickShulkerPolicy.Resolution forced = QuickShulkerPolicy.resolve(QuickShulkerMode.ON, true);
      check(forced.enabled() && forced.nextMode() == QuickShulkerMode.ON, "qs.on.ok");
      final QuickShulkerPolicy.Resolution fallback = QuickShulkerPolicy.resolve(QuickShulkerMode.ON, false);
      check(!fallback.enabled() && fallback.fallbackOff() && fallback.nextMode() == QuickShulkerMode.OFF, "qs.on.fallback");
      final QuickShulkerPolicy.Resolution off = QuickShulkerPolicy.resolve(QuickShulkerMode.OFF, true);
      check(!off.enabled() && !off.fallbackOff(), "qs.off");
      check(QuickShulkerPolicy.afterRejected(QuickShulkerMode.ON) == QuickShulkerMode.OFF && QuickShulkerPolicy.afterRejected(QuickShulkerMode.AUTO) == QuickShulkerMode.AUTO, "qs.reject");
   }

   private static void testRelocation() {
      final RelocationPath.Point a = new RelocationPath.Point(0.0D, 64.0D, 0.0D);
      final RelocationPath.Point b = new RelocationPath.Point(20.0D, 65.0D, 0.0D);
      final List<RelocationPath.Point> path = RelocationPath.plan(a, b, 4.0D);
      check(path.size() == 6, "relocation.steps");
      RelocationPath.Point prev = a;
      boolean maxOk = true;
      for (final RelocationPath.Point p : path) { if (prev.distanceTo(p) > 4.000001D) maxOk = false; prev = p; }
      check(maxOk && prev.distanceTo(b) < 1.0e-9, "relocation.step-limit");
      final List<RelocationPath.Point> back = RelocationPath.back(a, path);
      check(back.size() == path.size() && back.get(back.size() - 1).distanceTo(a) < 1.0e-9, "relocation.back");
      check(RelocationPath.plan(a, a, 4.0D).isEmpty(), "relocation.zero");
      check(ReachPolicy.effectiveRange(99.0D, false) == 6.0D && ReachPolicy.effectiveRange(99.0D, true) == 50.0D, "reach.clamp");
      check(ReachPolicy.isReachable(5.5D, 5.5D, false) && !ReachPolicy.isReachable(5.6D, 5.5D, false), "reach.boundary");
   }
}
