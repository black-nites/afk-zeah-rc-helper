package com.sketti.afkzeahrchelper;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

public class AfkZeahRcHelperPluginTest
{
	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(AfkZeahRcHelperPlugin.class);
		RuneLite.main(args);
	}
}
