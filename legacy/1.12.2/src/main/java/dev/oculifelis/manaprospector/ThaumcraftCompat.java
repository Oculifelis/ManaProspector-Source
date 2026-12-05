package dev.oculifelis.manaprospector;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import thaumcraft.api.ThaumcraftApi;
import thaumcraft.api.aspects.AspectList;
import thaumcraft.api.aspects.AspectRegistryEvent;

public final class ThaumcraftCompat {
    @SubscribeEvent public void registerAspects(AspectRegistryEvent event) {
        ThaumcraftApi.registerComplexObjectTag(new ItemStack(ManaProspector.MANASTEEL), new AspectList());
        ThaumcraftApi.registerComplexObjectTag(new ItemStack(ManaProspector.TERRASTEEL), new AspectList());
    }
}
