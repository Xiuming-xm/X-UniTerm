package com.xiuming.xuniterm.fabric;

import com.xiuming.xcore.fabric.XCoreConfigScreen;
import com.xiuming.xuniterm.client.MiniTerminalOverlay;
import com.xiuming.xuniterm.client.UniTermClient;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.loader.api.FabricLoader;

public final class XUniTermFabric implements ClientModInitializer
{
    @Override
    public void onInitializeClient()
    {
        try
        {
            UniTermClient.installScreenFactory((store, parent) -> new XCoreConfigScreen(store, parent, "xuniterm.config.title"));
            UniTermClient.init(FabricLoader.getInstance().getGameDir(), "fabric");
            ClientTickEvents.END_CLIENT_TICK.register(UniTermClient::tick);
            HudRenderCallback.EVENT.register((graphics, tickDelta) -> MiniTerminalOverlay.render(graphics));
        }
        catch (Throwable t)
        {
            System.out.println("[XUniTerm] fabric startup failed: " + t);
        }
    }
}
