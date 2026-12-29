package com.xiuming.xuniterm.forge;

import net.minecraftforge.fml.common.Mod;

@Mod("xuniterm")
public final class XUniTermForge
{
    public XUniTermForge()
    {
        if (!isClient())
        {
            return;
        }

        try
        {
            Class.forName("com.xiuming.xuniterm.forge.XUniTermForgeClient")
                    .getMethod("init")
                    .invoke(null);
        }
        catch (Throwable t)
        {
            System.out.println("[XUniTerm] forge startup failed: " + t);
        }
    }

    private static boolean isClient()
    {
        try
        {
            final Class<?> env = Class.forName("net.minecraftforge.fml.loading.FMLEnvironment");
            return "CLIENT".equals(String.valueOf(env.getField("dist").get(null)));
        }
        catch (ReflectiveOperationException absent)
        {
            return false;
        }
    }
}
