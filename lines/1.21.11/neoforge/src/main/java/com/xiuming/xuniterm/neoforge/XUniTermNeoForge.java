package com.xiuming.xuniterm.neoforge;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;

@Mod("xuniterm")
public final class XUniTermNeoForge
{
    public XUniTermNeoForge(IEventBus modBus, ModContainer modContainer)
    {
        if (!isClient())
        {
            return;
        }

        try
        {
            Class.forName("com.xiuming.xuniterm.neoforge.XUniTermNeoForgeClient")
                    .getMethod("init", ModContainer.class)
                    .invoke(null, modContainer);
        }
        catch (Throwable t)
        {
            System.out.println("[XUniTerm] neoforge startup failed: " + t);
        }
    }

    private static boolean isClient()
    {
        try
        {
            final Class<?> env = Class.forName("net.neoforged.fml.loading.FMLEnvironment");

            try
            {
                return "CLIENT".equals(String.valueOf(env.getMethod("getDist").invoke(null)));
            }
            catch (NoSuchMethodException older)
            {
                return "CLIENT".equals(String.valueOf(env.getField("dist").get(null)));
            }
        }
        catch (ReflectiveOperationException absent)
        {
            return false;
        }
    }
}
