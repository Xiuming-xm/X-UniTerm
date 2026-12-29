package com.xiuming.xuniterm.neoforge;

import com.xiuming.xcore.neoforge.XCoreConfigScreen;
import com.xiuming.xuniterm.client.MiniTerminalOverlay;
import com.xiuming.xuniterm.client.UniTermClient;

import net.minecraft.client.Minecraft;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

public final class XUniTermNeoForgeClient
{
    private XUniTermNeoForgeClient() {}

    public static void init(ModContainer modContainer)
    {
        try
        {
            UniTermClient.installScreenFactory((store, parent) -> new XCoreConfigScreen(store, parent, "xuniterm.config.title"));
            UniTermClient.init(FMLPaths.GAMEDIR.get(), "neoforge");
            modContainer.registerExtensionPoint(IConfigScreenFactory.class, (container, parent) -> UniTermClient.configScreen(parent));
            NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> UniTermClient.tick(Minecraft.getInstance()));
            NeoForge.EVENT_BUS.addListener((RenderGuiEvent.Post event) -> MiniTerminalOverlay.render(event.getGuiGraphics()));
        }
        catch (Throwable t)
        {
            System.out.println("[XUniTerm] neoforge startup failed: " + t);
        }
    }
}
