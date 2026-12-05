package dev.oculifelis.manaprospector;

import gregtech.api.interfaces.IOreMaterial;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

final class SurveyEntry {
    final String id, languageKey, fallback;
    final int color;
    int amount;

    SurveyEntry(String id, String languageKey, String fallback, int color, int amount) {
        this.id = id;
        this.languageKey = languageKey;
        this.fallback = fallback;
        this.color = color & 0xffffff;
        this.amount = amount;
    }

    static SurveyEntry ore(IOreMaterial material) {
        short[] rgba = material.getRGBA();
        return new SurveyEntry(material.getInternalName(), material.getLocalizedNameKey(), material.getDefaultLocalName(),
            ((rgba[0] & 255) << 16) | ((rgba[1] & 255) << 8) | (rgba[2] & 255), 1);
    }

    static SurveyEntry fluid(FluidStack stack) {
        Fluid fluid = stack.getFluid();
        return new SurveyEntry(fluid.getName(), fluid.getUnlocalizedName(stack), fluid.getLocalizedName(stack), fluid.getColor(stack), stack.amount);
    }

    SurveyEntry copy() { return new SurveyEntry(id, languageKey, fallback, color, amount); }
}
