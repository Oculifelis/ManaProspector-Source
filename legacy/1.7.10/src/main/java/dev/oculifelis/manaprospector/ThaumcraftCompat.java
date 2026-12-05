package dev.oculifelis.manaprospector;

import net.minecraft.item.ItemStack;
import thaumcraft.api.ThaumcraftApi;
import thaumcraft.api.aspects.AspectList;

final class ThaumcraftCompat {
    static void register() {
        ThaumcraftApi.registerComplexObjectTag(new ItemStack(ManaProspector.manasteel), new AspectList());
        ThaumcraftApi.registerComplexObjectTag(new ItemStack(ManaProspector.terrasteel), new AspectList());
    }
}
