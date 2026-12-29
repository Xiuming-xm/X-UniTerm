package com.xiuming.xuniterm.forge;

import com.xiuming.xcore.forge.XCoreConfigScreen;
import com.xiuming.xuniterm.client.MiniTerminalOverlay;
import com.xiuming.xuniterm.client.UniTermClient;

import net.minecraft.client.Minecraft;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.loading.FMLPaths;

public final class XUniTermForgeClient
{
    private XUniTermForgeClient() {}

    public static void init()
    {
        try
        {
            UniTermClient.installScreenFactory((store, parent) -> new XCoreConfigScreen(store, parent, "xuniterm.config.title"));
            UniTermClient.init(FMLPaths.GAMEDIR.get(), "forge");
            ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                    () -> new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> UniTermClient.configScreen(parent)));
            MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent event) ->
            {
                if (event.phase == TickEvent.Phase.END)
                {
                    UniTermClient.tick(Minecraft.getInstance());
                }
            });
            MinecraftForge.EVENT_BUS.addListener((RenderGuiEvent.Post event) -> MiniTerminalOverlay.render(event.getGuiGraphics()));
        }
        catch (Throwable t)
        {
            System.out.println("[XUniTerm] forge startup failed: " + t);
        }
    }
}
