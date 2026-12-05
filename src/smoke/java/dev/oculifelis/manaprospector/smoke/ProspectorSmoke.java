package dev.oculifelis.manaprospector.smoke;

import com.gregtechceu.gtceu.api.gui.texture.ProspectingTexture;
import com.gregtechceu.gtceu.api.gui.widget.ProspectingMapWidget;
import com.lowdragmc.lowdraglib.gui.modular.ModularUIGuiContainer;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.mojang.logging.LogUtils;
import com.gregtechceu.gtceu.api.item.ComponentItem;
import com.gregtechceu.gtceu.api.worldgen.bedrockfluid.BedrockFluidDefinition;
import com.gregtechceu.gtceu.api.worldgen.bedrockfluid.BedrockFluidVeinSavedData;
import com.gregtechceu.gtceu.api.worldgen.bedrockfluid.FluidVeinWorldEntry;
import com.gregtechceu.gtceu.data.worldgen.GTBedrockFluids;
import dev.oculifelis.manaprospector.ManaProspector;
import dev.oculifelis.manaprospector.ManaProspectorBehavior;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import dev.oculifelis.manaprospector.ProspectorTier;
import java.io.File;
import java.io.FileReader;
import java.io.Reader;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.TooltipFlag;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import vazkii.botania.api.mana.ManaItem;

/**
 * Dev-only client smoke for the prospector map screen. Inert unless manasmoke.properties is in the game directory.
 * Makes a normal world, then for each case gives the player a prospector (and a mana tablet), uses the item the way
 * a player does (client use packet), waits for the map to fill, saves a screenshot and logs MANASMOKE lines.
 * The hiddentest kit (passive mode) keeps the window hidden, muted and off the mouse.
 */
@Mod("manaprospector_smoke")
public final class ProspectorSmoke {
    private static final Logger LOG = LogUtils.getLogger();
    private static final String WORLD = "manasmoke";

    /** NONE: plain use. FORCE_FLUIDS: fill the chunks around the player with four non-oil bedrock fluid veins first.
     *  SWITCH: sneak and use twice, the mode must cycle and the mode name must show in chat. */
    private enum Extra { NONE, FORCE_FLUIDS, SWITCH }

    private record Case(String name, String item, int mode, int tabletMana, boolean creative, boolean expectOpen, ProspectorTier tier, Extra extra) {
        Case(String name, String item, int mode, int tabletMana, boolean creative, boolean expectOpen, ProspectorTier tier) {
            this(name, item, mode, tabletMana, creative, expectOpen, tier, Extra.NONE);
        }
    }

    /** Forced veins, one per quadrant around the player: north-west, north-east, south-west, south-east. */
    private static final List<ResourceKey<BedrockFluidDefinition>> FORCED = List.of(
            GTBedrockFluids.NATURAL_GAS, GTBedrockFluids.SALT_WATER, GTBedrockFluids.HEAVY_OIL, GTBedrockFluids.LAVA);

    private static final List<Case> CASES = List.of(
            new Case("manasteel_ore", "manasteel_prospector", 0, 100_000, false, true, ProspectorTier.MANASTEEL),
            new Case("terrasteel_ore", "terrasteel_prospector", 0, 100_000, false, true, ProspectorTier.TERRASTEEL),
            new Case("terrasteel_fluid", "terrasteel_prospector", 1, 100_000, false, true, ProspectorTier.TERRASTEEL),
            new Case("terrasteel_fluid_colours", "terrasteel_prospector", 1, 100_000, false, true, ProspectorTier.TERRASTEEL, Extra.FORCE_FLUIDS),
            new Case("terrasteel_switch", "terrasteel_prospector", 0, 100_000, false, false, ProspectorTier.TERRASTEEL, Extra.SWITCH),
            new Case("manasteel_nomana", "manasteel_prospector", 0, 0, false, false, ProspectorTier.MANASTEEL),
            new Case("terrasteel_nomana", "terrasteel_prospector", 0, 0, false, false, ProspectorTier.TERRASTEEL),
            new Case("manasteel_lowmana", "manasteel_prospector", 0, 1_999, false, false, ProspectorTier.MANASTEEL),
            new Case("manasteel_creative", "manasteel_prospector", 0, 0, true, true, ProspectorTier.MANASTEEL));

    private static boolean creating;
    private static boolean finished;
    private static int fails;
    private static int idle;
    private static long startedAt;

    private enum Phase { JOIN, PREP, EQUIP, OPENED, SCAN, SHOT, READ, CLOSE, NEXT, GAMETEST }
    private static final int GAMETESTS = 6;

    private static Phase phase = Phase.JOIN;
    private static int caseIndex = -1;
    private static int wait;
    private static int stable;
    private static int lastCount = -1;
    private static int sinceOpen;
    private static volatile boolean serverDone;
    private static volatile int manaBefore;
    private static volatile int manaAfter;
    private static volatile int modeAfter;
    private static int switchStep;
    private static final List<String> messages = new ArrayList<>();
    private static final List<Component> allMessages = new ArrayList<>();

    public ProspectorSmoke() {
        if (!FMLEnvironment.dist.isClient()) return;
        // armed by the hiddentest runner in passive mode (it writes hiddentest.properties), or by a manual manasmoke.properties
        File f = FMLPaths.GAMEDIR.get().resolve("hiddentest.properties").toFile();
        boolean armed = false;
        try {
            if (f.isFile()) {
                Properties p = new Properties();
                try (Reader r = new FileReader(f)) {
                    p.load(r);
                }
                armed = Boolean.parseBoolean(p.getProperty("passive", "false"));
            }
        } catch (Exception e) {
            LOG.error("MANASMOKE cannot read {}", f, e);
        }
        if (!armed && !FMLPaths.GAMEDIR.get().resolve("manasmoke.properties").toFile().isFile()) return;
        LOG.info("MANASMOKE armed");
        NeoForge.EVENT_BUS.addListener(ProspectorSmoke::tick);
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, ClientChatReceivedEvent.System.class, e -> {
            String text = e.getMessage().getString();
            messages.add(text);
            allMessages.add(e.getMessage());
            LOG.info("MANASMOKE message (overlay={}): {}", e.isOverlay(), text);
        });
    }

    private static void tick(ClientTickEvent.Post e) {
        if (finished) return;
        Minecraft mc = Minecraft.getInstance();
        mc.mouseHandler.releaseMouse();
        try {
            step(mc);
        } catch (Throwable t) {
            LOG.error("MANASMOKE step failed", t);
            fail("step threw " + t);
            end(mc);
        }
    }

    private static void fail(String what) {
        fails++;
        LOG.info("MANASMOKE FAIL {}", what);
    }

    private static void pass(String what) {
        LOG.info("MANASMOKE PASS {}", what);
    }

    private static void step(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            if (!creating && mc.screen != null && !(mc.screen instanceof TitleScreen) && mc.getOverlay() == null && ++idle > 200) {
                mc.setScreen(new TitleScreen());
                idle = 0;
            }
            if (!creating && mc.screen instanceof TitleScreen title && mc.getOverlay() == null) {
                creating = true;
                startedAt = System.nanoTime();
                mc.options.pauseOnLostFocus = false;
                mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.0);
                mc.options.framerateLimit().set(30);
                mc.options.renderDistance().set(6);
                mc.options.simulationDistance().set(6);
                deleteOldWorld(mc);
                LevelSettings s = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT);
                LOG.info("MANASMOKE creating normal world {}", WORLD);
                mc.createWorldOpenFlows().createFreshLevel(WORLD, s, new WorldOptions(20261113L, false, false),
                        ra -> ra.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.NORMAL).value().createWorldDimensions(), title);
            }
            return;
        }
        if (startedAt != 0 && System.nanoTime() - startedAt > 12L * 60L * 1_000_000_000L) {
            fail("overall timeout");
            end(mc);
            return;
        }
        switch (phase) {
            case JOIN -> {
                if (++wait == 1) LOG.info("MANASMOKE joined world as {}", mc.player.getName().getString());
                // let spawn chunks load and the player land
                if (wait > 160 && mc.player.onGround()) {
                    LOG.info("MANASMOKE start at {} {} {}", (int) mc.player.getX(), (int) mc.player.getY(), (int) mc.player.getZ());
                    langCheck(mc);
                    next();
                }
            }
            case NEXT -> next();
            case GAMETEST -> gametest(mc);
            case PREP -> prep(mc);
            case EQUIP -> {
                if (!serverDone) return;
                Case c = CASES.get(caseIndex);
                Item item = BuiltInRegistries.ITEM.get(ManaProspector.id(c.item()));
                if (mc.player.getMainHandItem().getItem() != item) {
                    if (++wait > 200) {
                        fail(c.name() + " client never received the prospector in the main hand");
                        phase = Phase.NEXT;
                    }
                    return;
                }
                if (c.extra() == Extra.SWITCH) {
                    // hold sneak the way a player does; the server learns it from the client's shift-key packet
                    mc.options.keyShift.setDown(true);
                    if (!mc.player.isShiftKeyDown()) {
                        if (++wait > 200) {
                            fail(c.name() + " player never started sneaking");
                            mc.options.keyShift.setDown(false);
                            phase = Phase.NEXT;
                        }
                        return;
                    }
                    if (++sinceOpen < 10) return;
                }
                if (++wait < 10) return;
                messages.clear();
                LOG.info("MANASMOKE [{}] using {} (mode {}, survival={}, mana before={})", c.name(), c.item(), c.mode(),
                        !c.creative(), manaBefore);
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                phase = Phase.OPENED;
                wait = 0;
                sinceOpen = 0;
                stable = 0;
                lastCount = -1;
                switchStep = 0;
                serverDone = false;
            }
            case OPENED -> {
                Case c = CASES.get(caseIndex);
                if (c.extra() == Extra.SWITCH) {
                    switchCase(mc, c);
                    return;
                }
                if (!c.expectOpen()) {
                    // shoot while the action-bar message is still on screen, judge a little later
                    if (++wait == 25) shot(mc, "manasmoke_" + c.name() + ".png");
                    if (wait < 80) return;
                    String cls = mc.screen == null ? "none" : mc.screen.getClass().getName();
                    LOG.info("MANASMOKE [{}] screen after use: {}; messages: {}", c.name(), cls, messages);
                    if (mc.screen == null && messages.stream().anyMatch(m -> m.toLowerCase().contains("mana"))) {
                        pass(c.name() + " no map opened and a mana message was shown " + messages);
                    } else {
                        fail(c.name() + " expected no map and a mana message, got screen " + cls + " messages " + messages);
                    }
                    phase = Phase.READ;
                    wait = 0;
                    serverDone = false;
                    readMana(mc);
                    return;
                }
                if (mc.screen instanceof ModularUIGuiContainer) {
                    LOG.info("MANASMOKE [{}] screen opened: {}", c.name(), mc.screen.getClass().getName());
                    phase = Phase.SCAN;
                } else if (++wait > 200) {
                    fail(c.name() + " no map screen within 200 ticks, screen=" + (mc.screen == null ? "none" : mc.screen.getClass().getName()));
                    phase = Phase.READ;
                    wait = 0;
                    serverDone = false;
                    readMana(mc);
                }
            }
            case SCAN -> {
                Case c = CASES.get(caseIndex);
                if (!(mc.screen instanceof ModularUIGuiContainer screen)) {
                    fail(c.name() + " map screen closed during the scan");
                    phase = Phase.READ;
                    serverDone = false;
                    readMana(mc);
                    return;
                }
                sinceOpen++;
                int count = entryCells(screen);
                if (sinceOpen % 40 == 0) LOG.info("MANASMOKE [{}] scan tick {}: {} filled cells", c.name(), sinceOpen, count);
                stable = count == lastCount ? stable + 1 : 0;
                lastCount = count;
                // done when something filled in and stayed unchanged, or after a long cap
                if ((count > 0 && stable >= 120 && sinceOpen > 200) || sinceOpen > 1500) {
                    phase = Phase.SHOT;
                    wait = 0;
                }
            }
            case SHOT -> {
                Case c = CASES.get(caseIndex);
                if (wait == 0) {
                    describe(mc, c);
                    shot(mc, "manasmoke_" + c.name() + ".png");
                }
                if (++wait > 20) {
                    phase = Phase.READ;
                    wait = 0;
                    serverDone = false;
                    readMana(mc);
                }
            }
            case READ -> {
                if (!serverDone) return;
                Case c = CASES.get(caseIndex);
                int taken = manaBefore - manaAfter;
                int cost = c.tier().manaPerScan();
                int expected = c.tabletMana() == 0 || c.creative() ? 0 : (c.expectOpen() ? cost : 0);
                LOG.info("MANASMOKE [{}] mana before={} after={} taken={} configured cost={} expected taken={}", c.name(),
                        manaBefore, manaAfter, taken, cost, expected);
                if (taken == expected) pass(c.name() + " mana taken " + taken + " (config " + cost + ")");
                else fail(c.name() + " mana taken " + taken + " but expected " + expected);
                phase = Phase.CLOSE;
                wait = 0;
            }
            case CLOSE -> {
                if (wait == 0 && mc.screen != null) mc.player.closeContainer();
                if (++wait > 20) phase = Phase.NEXT;
            }
        }
    }

    /** Sneak-use cycles the mode: check the stored mode, the chat message and that no map opened, twice. */
    private static void switchCase(Minecraft mc, Case c) {
        mc.options.keyShift.setDown(true);
        wait++;
        if (wait == 20) shot(mc, "manasmoke_" + c.name() + (switchStep == 0 ? "" : "_2") + ".png");
        if (wait == 30) readMode(mc);
        if (wait < 30 || !serverDone) {
            if (wait > 200) {
                fail(c.name() + " server never answered the mode read");
                mc.options.keyShift.setDown(false);
                phase = Phase.CLOSE;
                wait = 0;
            }
            return;
        }
        Item item = BuiltInRegistries.ITEM.get(ManaProspector.id(c.item()));
        ManaProspectorBehavior behavior = ((ComponentItem) item).getComponents().stream().filter(ManaProspectorBehavior.class::isInstance)
                .map(ManaProspectorBehavior.class::cast).findFirst().orElseThrow();
        int n = behavior.modes().size();
        int expected = (c.mode() + switchStep + 1) % n;
        String name = Component.translatable(behavior.modes().get(expected).unlocalizedName).getString();
        String cls = mc.screen == null ? "none" : mc.screen.getClass().getName();
        LOG.info("MANASMOKE [{}] switch {}: stored mode {} (expected {} of {}), screen {}, messages {}", c.name(), switchStep + 1,
                modeAfter, expected, n, cls, messages);
        if (modeAfter == expected && mc.screen == null && messages.stream().anyMatch(m -> m.contains(name))) {
            pass(c.name() + " switch " + (switchStep + 1) + " moved to mode " + expected + " and showed '" + name + "'");
        } else {
            fail(c.name() + " switch " + (switchStep + 1) + " expected mode " + expected + " and message '" + name + "', got mode "
                    + modeAfter + " screen " + cls + " messages " + messages);
        }
        if (++switchStep < 2) {
            messages.clear();
            serverDone = false;
            wait = 0;
            mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
            return;
        }
        mc.options.keyShift.setDown(false);
        phase = Phase.READ;
        wait = 0;
        serverDone = false;
        readMana(mc);
    }

    private static void readMode(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        server.execute(() -> {
            ServerPlayer sp = server.getPlayerList().getPlayers().get(0);
            modeAfter = sp.getInventory().getItem(0).getOrDefault(ManaProspector.MODE, 0);
            serverDone = true;
        });
    }

    /** Puts one forced bedrock fluid vein in every chunk around the player, a different fluid per quadrant. */
    private static void forceFluids(MinecraftServer server, ServerPlayer sp) {
        ServerLevel level = sp.serverLevel();
        BedrockFluidVeinSavedData data = BedrockFluidVeinSavedData.getOrCreate(level);
        ResourceKey<Registry<BedrockFluidDefinition>> regKey = ResourceKey.createRegistryKey(FORCED.get(0).registry());
        HolderLookup.RegistryLookup<BedrockFluidDefinition> lookup = server.registryAccess().lookupOrThrow(regKey);
        ChunkPos at = sp.chunkPosition();
        int r = ProspectorTier.TERRASTEEL.radius() + 2;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                Holder<BedrockFluidDefinition> def = lookup.getOrThrow(FORCED.get((dx < 0 ? 0 : 1) + (dz < 0 ? 0 : 2)));
                data.veinFluids.put(new ChunkPos(at.x + dx, at.z + dz),
                        new FluidVeinWorldEntry(def, 150, BedrockFluidVeinSavedData.MAXIMUM_VEIN_OPERATIONS));
            }
        }
        data.setDirty();
        LOG.info("MANASMOKE forced fluid veins {} around chunk {}", FORCED.stream().map(k -> k.location().toString()).toList(), at);
    }

    private static void next() {
        caseIndex++;
        wait = 0;
        if (caseIndex >= CASES.size()) {
            phase = Phase.GAMETEST;
            return;
        }
        phase = Phase.PREP;
    }

    /** Runs every manaprospector_test GameTest on the integrated server and reads the pass/fail chat lines. */
    private static void gametest(Minecraft mc) {
        if (wait == 0) {
            messages.clear();
            var server = mc.getSingleplayerServer();
            server.execute(() -> {
                ServerPlayer sp = server.getPlayerList().getPlayers().get(0);
                sp.setGameMode(GameType.CREATIVE);
                LOG.info("MANASMOKE GAMETEST running: test runall");
                server.getCommands().performPrefixedCommand(sp.createCommandSourceStack().withPermission(4), "test runall");
            });
        }
        wait++;
        long passed = messages.stream().filter(m -> m.contains(" passed!")).count();
        long failed = messages.stream().filter(m -> m.contains(" failed!")).count();
        if (passed + failed >= GAMETESTS || wait > 2400) {
            for (String m : messages) if (m.contains(" passed!") || m.contains(" failed!")) LOG.info("MANASMOKE GAMETEST line: {}", m);
            if (passed == GAMETESTS && failed == 0) pass("gametests " + passed + "/" + GAMETESTS + " passed");
            else fail("gametests passed " + passed + " failed " + failed + " of " + GAMETESTS);
            phase = Phase.JOIN;
            finishUp();
        }
    }

    private static void finishUp() {
        Minecraft mc = Minecraft.getInstance();
        Map<String, String> chat = new LinkedHashMap<>();
        for (Component m : allMessages) collectKeys(m, chat);
        List<String> rawChat = new ArrayList<>();
        chat.forEach((k, v) -> { if (!Language.getInstance().has(k)) rawChat.add(k); });
        for (Component m : allMessages) if (looksRaw(m.getString())) rawChat.add(m.getString());
        LOG.info("MANASMOKE LANG chat: {} messages, keys {}", allMessages.size(), chat.keySet());
        if (allMessages.isEmpty()) fail("lang: no chat or overlay message was seen");
        else if (rawChat.isEmpty()) pass("lang chat messages translated (" + allMessages.size() + " messages, " + chat.size() + " keys)");
        else fail("lang chat raw keys " + rawChat);
        LOG.info("MANASMOKE RESULT {} ({} fail lines)", fails == 0 ? "PASS" : "FAIL", fails);
        end(mc);
    }

    private static void end(Minecraft mc) {
        finished = true;
        LOG.info("MANASMOKE done");
        mc.stop();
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

    private static void prep(Minecraft mc) {
        Case c = CASES.get(caseIndex);
        var server = mc.getSingleplayerServer();
        serverDone = false;
        phase = Phase.EQUIP;
        wait = 0;
        sinceOpen = 0;
        server.execute(() -> {
            ServerPlayer sp = server.getPlayerList().getPlayers().get(0);
            sp.setGameMode(c.creative() ? GameType.CREATIVE : GameType.SURVIVAL);
            sp.getInventory().clearContent();
            if (c.extra() == Extra.FORCE_FLUIDS) forceFluids(server, sp);
            Item item = BuiltInRegistries.ITEM.get(ManaProspector.id(c.item()));
            ItemStack stack = new ItemStack(item);
            if (c.mode() != 0) stack.set(ManaProspector.MODE, c.mode());
            sp.getInventory().setItem(0, stack);
            sp.getInventory().selected = 0;
            int before = 0;
            if (c.tabletMana() > 0 || c.name().endsWith("lowmana")) {
                ItemStack tab = tablet(c.tabletMana());
                sp.getInventory().setItem(1, tab);
                before = manaOf(tab).getMana();
            }
            manaBefore = before;
            serverDone = true;
        });
    }

    private static void readMana(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        server.execute(() -> {
            ServerPlayer sp = server.getPlayerList().getPlayers().get(0);
            ItemStack tab = sp.getInventory().getItem(1);
            manaAfter = tab.isEmpty() ? 0 : manaOf(tab).getMana();
            serverDone = true;
        });
    }

    private static ProspectingMapWidget findMap(ModularUIGuiContainer screen) {
        for (Widget w : screen.modularUI.getFlatWidgetCollection()) {
            if (w instanceof ProspectingMapWidget m) return m;
        }
        return null;
    }

    private static Object field(Object o, String name) throws ReflectiveOperationException {
        Field f = o.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }

    /** Filled cells of the map texture: one per chunk cell that holds at least one entry. */
    private static int entryCells(ModularUIGuiContainer screen) {
        try {
            ProspectingMapWidget m = findMap(screen);
            if (m == null) return 0;
            ProspectingTexture t = (ProspectingTexture) field(m, "texture");
            if (t == null) return 0;
            int n = 0;
            for (Object[][] a : t.data) {
                if (a == null) continue;
                for (Object[] b : a) {
                    if (b == null) continue;
                    for (Object c : b) if (c != null) n++;
                }
            }
            return n;
        } catch (ReflectiveOperationException e) {
            LOG.error("MANASMOKE cannot read the map", e);
            return 0;
        }
    }

    private static void describe(Minecraft mc, Case c) {
        try {
            ModularUIGuiContainer screen = (ModularUIGuiContainer) mc.screen;
            ProspectingMapWidget m = findMap(screen);
            ProspectingTexture t = (ProspectingTexture) field(m, "texture");
            Set<?> items = (Set<?>) field(m, "items");
            int queued = ((java.util.Collection<?>) field(m, "packetQueue")).size();
            LOG.info("MANASMOKE [{}] screen class {}; map widget present={}; texture {}x{}; filled cells={}; distinct entries listed={} {}; queued packets={}",
                    c.name(), screen.getClass().getName(), m != null, t == null ? -1 : t.getImageWidth(), t == null ? -1 : t.getImageHeight(),
                    entryCells(screen), items.size(), items.stream().limit(12).toList(), queued);
            boolean ok = m != null && t != null;
            if (!ok) fail(c.name() + " no map widget or texture");
            else if (entryCells(screen) == 0 && items.isEmpty()) {
                // the map drew but holds no entries; report it, only the ore cases must have some
                if (c.name().contains("ore")) fail(c.name() + " map has no ore entries");
                else if (c.extra() == Extra.FORCE_FLUIDS) fail(c.name() + " map has no entries for the forced fluid veins");
                else LOG.info("MANASMOKE [{}] map drew with no entries in range (a bedrock fluid vein may simply be absent here)", c.name());
            } else if (c.extra() == Extra.FORCE_FLUIDS && items.size() < FORCED.size()) {
                fail(c.name() + " expected " + FORCED.size() + " forced fluids listed, got " + items);
            } else pass(c.name() + " map rendered with entries");
        } catch (ReflectiveOperationException e) {
            fail(c.name() + " cannot inspect the map " + e);
        }
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), msg -> LOG.info("MANASMOKE screenshot {}", msg.getString()));
    }

    private static void deleteOldWorld(Minecraft mc) {
        LevelStorageSource source = mc.getLevelSource();
        if (!source.levelExists(WORLD)) return;
        try (LevelStorageSource.LevelStorageAccess access = source.createAccess(WORLD)) {
            access.deleteLevel();
        } catch (Exception e) {
            LOG.warn("MANASMOKE could not delete old world", e);
        }
    }

    /** GregTech keys the prospecting map screen and the mode switch use (the mod's own map GUI comes from GTCEu). */
    private static final List<String> GUI_KEYS = List.of("metaitem.prospector.mode.ores", "metaitem.prospector.mode.fluid",
            "metaitem.prospector.mode.bedrock_ore", "metaitem.prospector.tooltip.modes", "behavior.prospector.added_waypoint",
            "gtceu.gui.content.chance_base");

    private static boolean looksRaw(String text) {
        return text.contains("manaprospector.") || text.matches("(?s).*\\b[a-z0-9_]+\\.[a-z0-9_]+\\.[a-z0-9_.]+\\b.*");
    }

    private static void collectKeys(Component c, Map<String, String> out) {
        if (c.getContents() instanceof TranslatableContents t) {
            out.put(t.getKey(), c.getString());
            for (Object a : t.getArgs()) if (a instanceof Component ac) collectKeys(ac, out);
        }
        for (Component sib : c.getSiblings()) collectKeys(sib, out);
    }

    /** Runtime lang check: every item name, tooltip line, chat message and GUI key the mod shows resolves to English. */
    private static void langCheck(Minecraft mc) {
        Language lang = Language.getInstance();
        Map<String, String> keys = new LinkedHashMap<>();
        List<String> raw = new ArrayList<>();
        int itemCount = 0;
        for (var e : BuiltInRegistries.ITEM.entrySet()) {
            if (!e.getKey().location().getNamespace().equals(ManaProspector.MOD_ID)) continue;
            Item item = e.getValue();
            ItemStack stack = new ItemStack(item);
            itemCount++;
            List<Component> lines = stack.getTooltipLines(Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.NORMAL);
            for (Component line : lines) {
                collectKeys(line, keys);
                if (looksRaw(line.getString())) raw.add(line.getString());
            }
            LOG.info("MANASMOKE LANG {} tooltip: {}", item.getDescriptionId(), lines.stream().map(Component::getString).toList());
        }
        long blocks = BuiltInRegistries.BLOCK.keySet().stream().filter(k -> k.getNamespace().equals(ManaProspector.MOD_ID)).count();
        collectKeys(Component.translatable("message.manaprospector.not_enough_mana", 2000), keys);
        for (String k : GUI_KEYS) collectKeys(Component.translatable(k), keys);
        List<String> missing = new ArrayList<>();
        keys.forEach((k, v) -> {
            boolean ok = lang.has(k);
            LOG.info("MANASMOKE LANG {} {} -> {}", ok ? "ok" : "MISSING", k, v);
            if (!ok) missing.add(k);
        });
        LOG.info("MANASMOKE LANG {} items, {} blocks, {} keys checked", itemCount, blocks, keys.size());
        if (itemCount != 2) fail("lang: expected 2 items, found " + itemCount);
        if (missing.isEmpty() && raw.isEmpty()) pass("lang " + keys.size() + " keys translated, no raw keys in tooltips");
        else fail("lang missing keys " + missing + " raw text " + raw);
    }

}
