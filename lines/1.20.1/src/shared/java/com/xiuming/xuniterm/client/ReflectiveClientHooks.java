package com.xiuming.xuniterm.client;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;

public final class ReflectiveClientHooks implements ClientHooks {
    @Override
    public void addOverlayWidget(Screen screen, GuiEventListener widget) {
        if (screen == null || widget == null) return;
        final java.util.List<?> children = overlayChildren(screen);
        if (children == null) return;
        try {
            final java.util.List<Object> raw = (java.util.List<Object>) children;
            if (!raw.contains(widget)) raw.add(widget);
        } catch (Throwable ignored) {

        }
    }

    @Override
    public void removeOverlayWidget(Screen screen, GuiEventListener widget) {
        if (screen == null || widget == null) return;
        final java.util.List<?> children = overlayChildren(screen);
        if (children == null) return;
        try {
            final java.util.List<Object> raw = (java.util.List<Object>) children;
            raw.remove(widget);
            if (screen.getFocused() == widget) focusOverlayWidget(screen, null);
        } catch (Throwable ignored) {

        }
    }

    @Override
    public void focusOverlayWidget(Screen screen, GuiEventListener widget) {
        if (screen == null) return;
        try {
            final Method set = findMethod(screen.getClass(), "setFocused", GuiEventListener.class);
            if (set != null) {
                set.setAccessible(true);
                set.invoke(screen, widget);
            }
        } catch (Throwable ignored) {

            try {
                final Field field = findField(screen.getClass(), "focused");
                if (field != null) {
                    field.setAccessible(true);
                    field.set(screen, widget);
                }
            } catch (Throwable ignored2) {

            }
        }
    }

    private static java.util.List<?> overlayChildren(Screen screen) {
        try {
            final Method children = findMethod(screen.getClass(), "children");
            if (children != null) {
                children.setAccessible(true);
                final Object result = children.invoke(screen);
                if (result instanceof java.util.List<?> list) return list;
            }
        } catch (Throwable ignored) {

        }
        try {
            final Field field = findField(screen.getClass(), "children");
            if (field != null) {
                field.setAccessible(true);
                final Object result = field.get(screen);
                if (result instanceof java.util.List<?> list) return list;
            }
        } catch (Throwable ignored) {

        }
        return null;
    }

    private static Method findMethod(Class<?> type, String name, Class<?>... params) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try {
                return c.getDeclaredMethod(name, params);
            } catch (NoSuchMethodException ignored) {

            }
        }
        return null;
    }

    private static Field findField(Class<?> type, String name) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try {
                return c.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {

            }
        }
        return null;
    }

    private static final String QS_OLD = "net.kyrptonaught.quickshulker.network.OpenShulkerPacket";
    private static final String QS_NEO_PAYLOAD = "com.ice2974.quickshulkerneoforged.neoforge.network.NeoForgeOpenHostItemPayload";
    private static final String QS_NEO_INTENT = "com.ice2974.quickshulkerneoforged.common.network.OpenHostItemIntent";
    private static final String QS_NEO_RESOLVER = "com.ice2974.quickshulkerneoforged.neoforge.NeoForgeHostSlotResolver";
    private static final String QS_NEO_BUILTIN = "com.ice2974.quickshulkerneoforged.common.open.BuiltinQuickOpenables";
    private static final String QS_NEO_NETWORK = "com.ice2974.quickshulkerneoforged.neoforge.network.NeoForgeQuickShulkerNetwork";

    @Override
    public void sendUseBlock(LocalPlayer player, InteractionHand hand, BlockHitResult hit) {
        if (player == null || player.connection == null || hit == null) return;
        player.connection.send(new ServerboundUseItemOnPacket(hand, hit, 0));
    }

    @Override
    public boolean supportsQuickShulker() {
        final String channel = quickShulkerChannel();
        if (channel == null) return false;
        try {
            final Class<?> fabric = classOrNull("net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking");
            if (fabric != null) return probeFabric(fabric, channel);
            final Class<?> neo = classOrNull("net.neoforged.neoforge.network.registration.NetworkRegistry");
            if (neo != null) return probeNeoForge(neo, channel);
            final Class<?> forge = classOrNull("net.minecraftforge.network.NetworkRegistry");
            if (forge != null) return probeForge(forge);
        } catch (Throwable ignored) {

        }
        return false;
    }

    @Override
    public boolean sendQuickShulker(int menuSlotIndex) {
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || menuSlotIndex < 0) return false;
        try {
            final Class<?> old = classOrNull(QS_OLD);
            if (old != null) {
                final Method send = old.getMethod("sendOpenPacket", int.class);
                send.invoke(null, menuSlotIndex);
                return true;
            }
            final Class<?> payload = classOrNull(QS_NEO_PAYLOAD);
            final Class<?> intent = classOrNull(QS_NEO_INTENT);
            final Class<?> resolver = classOrNull(QS_NEO_RESOLVER);
            final Class<?> builtin = classOrNull(QS_NEO_BUILTIN);
            final Class<?> network = classOrNull(QS_NEO_NETWORK);
            if (payload == null || intent == null || resolver == null || builtin == null || network == null) return false;
            if (menuSlotIndex >= mc.player.containerMenu.slots.size()) return false;
            final Slot slot = mc.player.containerMenu.getSlot(menuSlotIndex);
            final Method forSlot = resolver.getMethod("forPlayerInventorySlot", Player.class, AbstractContainerMenu.class, Slot.class);
            final Object opt = forSlot.invoke(null, mc.player, mc.player.containerMenu, slot);
            if (!(opt instanceof Optional<?> o) || o.isEmpty()) return false;
            final Object host = o.get();
            final Object type = builtin.getField("SHULKER_BOX").get(null);
            final String typeId = String.valueOf(type.getClass().getMethod("id").invoke(type));
            final Class<?> triggerClass = Class.forName("com.ice2974.quickshulkerneoforged.common.open.QuickOpenTrigger");
            final Object trigger = Enum.valueOf(triggerClass.asSubclass(Enum.class), "INVENTORY_KEYBIND");
            final Constructor<?> intentCtor = intent.getConstructor(String.class, host.getClass(), triggerClass);
            final Object openIntent = intentCtor.newInstance(typeId, host, trigger);
            final Object packet = payload.getConstructor(intent).newInstance(openIntent);
            network.getMethod("sendOpenHostItem", payload).invoke(null, packet);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static String quickShulkerChannel() {
        try {
            final Class<?> old = classOrNull(QS_OLD);
            if (old != null) {
                final Object id = old.getField("OPEN_SHULKER_PACKET").get(null);
                if (id != null) return String.valueOf(id);
            }
            final Class<?> payload = classOrNull(QS_NEO_PAYLOAD);
            if (payload != null) {
                final Object type = payload.getField("TYPE").get(null);
                final Object id = type == null ? null : type.getClass().getMethod("id").invoke(type);
                if (id != null) return String.valueOf(id);
            }
        } catch (Throwable ignored) {

        }
        return null;
    }

    private static boolean probeFabric(Class<?> cpn, String channel) throws Exception {
        final Object rl = resourceLocation(channel);
        if (rl == null) return false;
        for (Method m : cpn.getMethods()) {
            if (!m.getName().equals("canSend") || m.getParameterCount() != 1) continue;
            if (!m.getParameterTypes()[0].isInstance(rl)) continue;
            final Object result = m.invoke(null, rl);
            return Boolean.TRUE.equals(result);
        }
        return false;
    }

    private static boolean probeNeoForge(Class<?> registry, String channel) throws Exception {
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getConnection() == null) return false;
        final Object rl = resourceLocation(channel);
        if (rl == null) return false;
        final Object connection = mc.getConnection();
        for (Method m : registry.getMethods()) {
            if (!m.getName().equals("hasChannel") || m.getParameterCount() != 2) continue;
            if (!m.getParameterTypes()[0].isInstance(connection) || !m.getParameterTypes()[1].isInstance(rl)) continue;
            return Boolean.TRUE.equals(m.invoke(null, connection, rl));
        }
        return false;
    }

    private static boolean probeForge(Class<?> registry) {
        try {
            final Object mods = registry.getMethod("getServerNonVanillaNetworkMods").invoke(null);
            if (mods instanceof List<?> list) {
                for (Object o : list) {
                    final String id = String.valueOf(o);
                    if (id.equals("quickshulker") || id.equals("quickshulkerneoforged")) return true;
                }
            }
        } catch (Throwable ignored) {

        }
        return false;
    }

    private static Object resourceLocation(String id) throws Exception {
        Class<?> rl = classOrNull("net.minecraft.resources.Identifier");
        if (rl == null) rl = classOrNull("net.minecraft.resources.ResourceLocation");
        if (rl == null) return null;
        final Method tryParse = rl.getMethod("tryParse", String.class);
        return tryParse.invoke(null, id);
    }

    @Override
    public boolean hasRecipeViewer() {
        return classOrNull("dev.emi.emi.api.EmiApi") != null || classOrNull("mezz.jei.common.Internal") != null;
    }

    @Override
    public String recipeViewerName() {
        final boolean emi = classOrNull("dev.emi.emi.api.EmiApi") != null;
        final boolean jei = classOrNull("mezz.jei.common.Internal") != null;
        if (emi && jei) return "EMI+JEI";
        if (emi) return "EMI";
        if (jei) return "JEI";
        return "";
    }

    @Override
    public boolean syncRecipeViewerSearch(String text) {
        final String value = text == null ? "" : text;
        boolean done = false;
        try {
            final Class<?> emi = classOrNull("dev.emi.emi.api.EmiApi");
            if (emi != null) {
                emi.getMethod("setSearchText", String.class).invoke(null, value);
                done = true;
            }
        } catch (Throwable ignored) {

        }
        try {
            final Object runtime = jeiRuntime();
            if (runtime != null) {
                final Object filter = runtime.getClass().getMethod("getIngredientFilter").invoke(runtime);
                if (filter != null) {
                    filter.getClass().getMethod("setFilterText", String.class).invoke(filter, value);
                    done = true;
                }
            }
        } catch (Throwable ignored) {

        }
        return done;
    }

    @Override
    public boolean openRecipeViewerUses(ItemStack stack) {
        return openRecipeViewer(stack, "displayUses", "OUTPUT");
    }

    @Override
    public boolean openRecipeViewerRecipes(ItemStack stack) {
        return openRecipeViewer(stack, "displayRecipes", "INPUT");
    }

    private static boolean openRecipeViewer(ItemStack stack, String emiMethod, String role) {
        if (stack == null || stack.isEmpty()) return false;
        boolean done = false;
        try {
            final Class<?> emi = classOrNull("dev.emi.emi.api.EmiApi");
            final Class<?> stackClass = classOrNull("dev.emi.emi.api.stack.ItemEmiStack");
            if (emi != null && stackClass != null) {
                final Object emiStack = stackClass.getConstructor(ItemStack.class).newInstance(stack.copy());
                for (Method m : emi.getMethods()) {
                    if (!m.getName().equals(emiMethod) || m.getParameterCount() != 1) continue;
                    if (!m.getParameterTypes()[0].isInstance(emiStack)) continue;
                    m.invoke(null, emiStack);
                    done = true;
                    break;
                }
            }
        } catch (Throwable ignored) {

        }
        try {
            final Object runtime = jeiRuntime();
            if (runtime != null) {
                final Object helpers = runtime.getClass().getMethod("getJeiHelpers").invoke(runtime);
                final Object factory = helpers.getClass().getMethod("getFocusFactory").invoke(helpers);
                final Class<?> vanilla = Class.forName("mezz.jei.api.constants.VanillaTypes");
                final Object itemType = vanilla.getField("ITEM_STACK").get(null);
                final Class<?> roleClass = Class.forName("mezz.jei.api.recipe.RecipeIngredientRole");
                final Object roleValue = Enum.valueOf(roleClass.asSubclass(Enum.class), role);
                Object focus = null;
                for (Method m : factory.getClass().getMethods()) {
                    if (!m.getName().equals("createFocus") || m.getParameterCount() != 3) continue;
                    if (!m.getParameterTypes()[0].isInstance(roleValue)) continue;
                    if (!m.getParameterTypes()[1].isInstance(itemType)) continue;
                    focus = m.invoke(factory, roleValue, itemType, stack.copy());
                    break;
                }
                if (focus != null) {
                    final Object gui = runtime.getClass().getMethod("getRecipesGui").invoke(runtime);
                    for (Method m : gui.getClass().getMethods()) {
                        if (!m.getName().equals("show") || m.getParameterCount() != 1) continue;
                        if (!m.getParameterTypes()[0].isInstance(List.of(focus))) continue;
                        m.invoke(gui, List.of(focus));
                        done = true;
                        break;
                    }
                }
            }
        } catch (Throwable ignored) {

        }
        return done;
    }

    private static Object jeiRuntime() {
        try {
            final Class<?> internal = classOrNull("mezz.jei.common.Internal");
            if (internal == null) return null;
            return internal.getMethod("getJeiRuntime").invoke(null);
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Override
    public boolean externalRelocationActive() {
        try {
            final Class<?> c = classOrNull("com.xiuming.xtfctools.feature.RemotePickup");
            if (c == null) return false;
            return Boolean.TRUE.equals(c.getMethod("isActive").invoke(null));
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static Class<?> classOrNull(String name) {
        try {
            return Class.forName(name);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
