package dev.oculifelis.manaprospector.test;

import com.gregtechceu.gtceu.api.gui.misc.ProspectorMode;
import com.gregtechceu.gtceu.api.item.ComponentItem;
import dev.oculifelis.manaprospector.ManaProspector;
import dev.oculifelis.manaprospector.ManaProspectorBehavior;
import dev.oculifelis.manaprospector.ProspectorConfig;
import dev.oculifelis.manaprospector.ProspectorTier;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.minecraft.core.registries.BuiltInRegistries;
import vazkii.botania.api.mana.ManaItem;

@Mod("manaprospector_test")
@GameTestHolder("manaprospector_test")
@PrefixGameTestTemplate(false)
public final class ProspectorTests {
    private static ManaProspectorBehavior behavior(Item item) {
        return ((ComponentItem) item).getComponents().stream().filter(ManaProspectorBehavior.class::isInstance)
                .map(ManaProspectorBehavior.class::cast).findFirst().orElseThrow();
    }

    private static ItemStack tablet(int mana) {
        Item tablet = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("botania", "mana_tablet"));
        ItemStack stack = new ItemStack(tablet);
        if (mana > 0) manaOf(stack).addMana(mana);
        return stack;
    }

    private static ManaItem manaOf(ItemStack stack) {
        return java.util.Objects.requireNonNull(ManaItem.LOOKUP.find(stack), "Not a mana item");
    }

    private static ServerPlayer survivalPlayer(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.getMinecraft(helper.getLevel());
        player.getInventory().clearContent();
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    @GameTest(template = "empty")
    public static void bothItemsRegister(GameTestHelper helper) {
        for (String path : new String[]{"manasteel_prospector", "terrasteel_prospector"}) {
            Item item = BuiltInRegistries.ITEM.get(ManaProspector.id(path));
            helper.assertTrue(item != null && item != Items.AIR, "Missing item " + path);
            helper.assertTrue(item instanceof ComponentItem, "Not a GregTech component item " + path);
            helper.assertTrue(new ItemStack(item).getMaxStackSize() == 1, "Stacks above 1 " + path);
        }
        var manasteel = behavior(ManaProspector.MANASTEEL_PROSPECTOR.get());
        var terrasteel = behavior(ManaProspector.TERRASTEEL_PROSPECTOR.get());
        helper.assertTrue(manasteel.tier() == ProspectorTier.MANASTEEL, "Wrong manasteel tier");
        helper.assertTrue(terrasteel.tier() == ProspectorTier.TERRASTEEL, "Wrong terrasteel tier");
        helper.assertTrue(manasteel.modes().equals(java.util.List.of(ProspectorMode.ORE)), "Manasteel modes " + manasteel.modes());
        helper.assertTrue(terrasteel.modes().contains(ProspectorMode.ORE) && terrasteel.modes().contains(ProspectorMode.FLUID),
                "Terrasteel modes " + terrasteel.modes());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void radiusAndCostComeFromConfig(GameTestHelper helper) {
        helper.assertTrue(ProspectorConfig.SPEC.isLoaded(), "Server config not loaded");
        var manasteel = behavior(ManaProspector.MANASTEEL_PROSPECTOR.get());
        var terrasteel = behavior(ManaProspector.TERRASTEEL_PROSPECTOR.get());
        helper.assertTrue(manasteel.widgetRadius() == ProspectorConfig.MANASTEEL_RADIUS.get() + 1, "Manasteel radius not from config");
        helper.assertTrue(terrasteel.widgetRadius() == ProspectorConfig.TERRASTEEL_RADIUS.get() + 1, "Terrasteel radius not from config");
        helper.assertTrue(ProspectorTier.MANASTEEL.manaPerScan() == ProspectorConfig.MANASTEEL_COST.get(), "Manasteel cost not from config");
        helper.assertTrue(ProspectorTier.TERRASTEEL.manaPerScan() == ProspectorConfig.TERRASTEEL_COST.get(), "Terrasteel cost not from config");
        int radius = ProspectorConfig.MANASTEEL_RADIUS.get();
        int cost = ProspectorConfig.MANASTEEL_COST.get();
        try {
            ProspectorConfig.MANASTEEL_RADIUS.set(5);
            ProspectorConfig.MANASTEEL_COST.set(1234);
            helper.assertTrue(manasteel.widgetRadius() == 6, "Radius change not picked up");
            helper.assertTrue(ProspectorTier.MANASTEEL.manaPerScan() == 1234, "Cost change not picked up");
        } finally {
            ProspectorConfig.MANASTEEL_RADIUS.set(radius);
            ProspectorConfig.MANASTEEL_COST.set(cost);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void scanDrainsManaFromTablet(GameTestHelper helper) {
        for (var item : new Item[]{ManaProspector.MANASTEEL_PROSPECTOR.get(), ManaProspector.TERRASTEEL_PROSPECTOR.get()}) {
            ServerPlayer player = survivalPlayer(helper);
            int cost = behavior(item).tier().manaPerScan();
            helper.assertTrue(cost > 0, "Default cost is zero");
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
            ItemStack tablet = tablet(100_000);
            player.getInventory().setItem(9, tablet);
            var result = item.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
            helper.assertTrue(result.getResult() != InteractionResult.FAIL, "Scan refused with a full tablet");
            int left = manaOf(player.getInventory().getItem(9)).getMana();
            helper.assertTrue(left == 100_000 - cost, "Tablet has " + left + ", expected " + (100_000 - cost));
            player.closeContainer();
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void scanRefusedWithoutMana(GameTestHelper helper) {
        Item item = ManaProspector.MANASTEEL_PROSPECTOR.get();
        int cost = behavior(item).tier().manaPerScan();
        ServerPlayer player = survivalPlayer(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
        var result = item.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(result.getResult() == InteractionResult.FAIL, "Scan ran with no mana items");
        player.getInventory().setItem(9, tablet(cost - 1));
        result = item.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(result.getResult() == InteractionResult.FAIL, "Scan ran with too little mana");
        helper.assertTrue(manaOf(player.getInventory().getItem(9)).getMana() == cost - 1, "Mana taken on a refused scan");
        player.getInventory().clearContent();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void recipesResolve(GameTestHelper helper) {
        var level = helper.getLevel();
        for (var item : new Item[]{ManaProspector.MANASTEEL_PROSPECTOR.get(), ManaProspector.TERRASTEEL_PROSPECTOR.get()}) {
            var id = BuiltInRegistries.ITEM.getKey(item);
            var holder = level.getRecipeManager().byKey(id).orElse(null);
            helper.assertTrue(holder != null, "No recipe " + id);
            var recipe = holder.value();
            helper.assertTrue(recipe.getResultItem(level.registryAccess()).is(item), "Wrong result " + id);
            recipe.getIngredients().stream().filter(i -> !i.isEmpty()).forEach(i ->
                    helper.assertTrue(i.getItems().length > 0, "Unavailable ingredient in " + id));
            helper.assertTrue(recipe.getIngredients().stream().filter(i -> !i.isEmpty()).count() == 9, "Recipe not a full grid " + id);
        }
        helper.succeed();
    }

    /** Checks what src/gametest/kubejs/server_scripts/mptest.js changed. Passes with a log line when KubeJS is absent. */
    @GameTest(template = "empty")
    public static void kubejsScriptApplied(GameTestHelper helper) {
        if (!net.neoforged.fml.ModList.get().isLoaded("kubejs")) {
            org.slf4j.LoggerFactory.getLogger("manaprospector_test").info("KUBEJS SKIP: kubejs not loaded");
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var recipes = level.getRecipeManager();
        var holder = recipes.byKey(ManaProspector.id("manasteel_prospector")).orElse(null);
        helper.assertTrue(holder != null, "manasteel_prospector recipe missing");
        boolean tinted = false, pane = false;
        for (var in : holder.value().getIngredients()) {
            for (ItemStack s : in.getItems()) {
                tinted |= s.is(Items.TINTED_GLASS);
                pane |= s.is(Items.GLASS_PANE);
            }
        }
        helper.assertTrue(tinted && !pane, "replaceInput not applied (tinted glass " + tinted + ", glass pane " + pane + ")");
        var added = recipes.byKey(ResourceLocation.fromNamespaceAndPath("kubejs", "mptest_terrasteel_to_diamond")).orElse(null);
        helper.assertTrue(added != null, "added shapeless recipe missing");
        helper.assertTrue(added.value().getResultItem(level.registryAccess()).is(Items.DIAMOND), "added recipe has the wrong result");
        helper.assertTrue(added.value().getIngredients().get(0).test(new ItemStack(ManaProspector.TERRASTEEL_PROSPECTOR.get())),
                "added recipe does not take the terrasteel prospector");
        var tag = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, ResourceLocation.fromNamespaceAndPath("kubejs_test", "prospectors"));
        helper.assertTrue(new ItemStack(ManaProspector.TERRASTEEL_PROSPECTOR.get()).is(tag), "tag add not applied");
        helper.assertTrue(!new ItemStack(ManaProspector.MANASTEEL_PROSPECTOR.get()).is(tag), "tag landed on the wrong item");
        org.slf4j.LoggerFactory.getLogger("manaprospector_test").info("KUBEJS PASS: replaceInput, shapeless add and tag add applied");
        helper.succeed();
    }
}
