package com.cobblestead;

import com.cobblemon.mod.common.block.entity.PokemonPastureBlockEntity;
import com.mojang.logging.LogUtils;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;

@Mod(Cobblestead.MOD_ID)
public final class Cobblestead {
    public static final String MOD_ID = "cobblestead";
    public static final Logger LOGGER = LogUtils.getLogger();
    /** Set by the mixin plugin once the hook really landed in Cobbleworkers. */
    public static final String HOOKED = "cobblestead.hooked";

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);
    public static final DeferredBlock<CampHallBlock> CAMP_HALL = BLOCKS.registerBlock("camp_hall", CampHallBlock::new,
        BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.5f).sound(SoundType.WOOD).noOcclusion().pushReaction(PushReaction.BLOCK));

    private static final DeferredRegister<LootItemConditionType> CONDITIONS = DeferredRegister.create(Registries.LOOT_CONDITION_TYPE, MOD_ID);
    public static final Supplier<LootItemConditionType> CAMP_LEVEL =
        CONDITIONS.register("camp_level", () -> new LootItemConditionType(CampLevelCondition.CODEC));

    /** At most one locked-jobs reminder per player and minute. */
    private static final long REMINDER_TICKS = 20 * 60;
    private final Map<UUID, Long> reminded = new HashMap<>();

    public Cobblestead(IEventBus modBus, ModContainer container) {
        ITEMS.registerSimpleBlockItem(CAMP_HALL);
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        CONDITIONS.register(modBus);
        container.registerConfig(ModConfig.Type.SERVER, CobblesteadConfig.SPEC);
        modBus.addListener(CobblesteadConfig::changed);
        modBus.addListener(DeliverAll::register);
        modBus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) event.accept(CAMP_HALL);
        });
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> event.addListener(new CampLevels()));
        NeoForge.EVENT_BUS.addListener(CobblesteadCommands::register);
        NeoForge.EVENT_BUS.addListener(this::onServerStarted);
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
            Halls.clear();
            OfflineProgress.clear();
        });
        NeoForge.EVENT_BUS.addListener(this::onLogin);
        Teams.onJoin(Camps::joined);
        NeoForge.EVENT_BUS.addListener(this::onPastureUsed);
    }

    private void onServerStarted(ServerStartedEvent event) {
        reminded.clear();
        CampData.get(event.getServer()); // fills Halls before the first worker asks
        try {
            Class.forName("accieo.cobbleworkers.systems.PastureSystem"); // loads it, so the mixin has run
        } catch (ClassNotFoundException ignored) {
            // Reported just below.
        }
        if (Boolean.getBoolean(HOOKED)) LOGGER.info("Camp levels control Cobbleworkers jobs");
        else LOGGER.error("This Cobbleworkers version isn't supported: every job works everywhere, whatever the camp level");
    }

    /** Catches up with levels the team reached while this player was away. */
    private void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            CampData.Camp camp = Camps.of(player);
            if (camp != null) Camps.award(player, camp);
        }
    }

    private void onPastureUsed(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getEntity() instanceof ServerPlayer player)) return;
        BlockEntity found = player.level().getBlockEntity(event.getPos());
        if (!(found instanceof PokemonPastureBlockEntity)) found = player.level().getBlockEntity(event.getPos().below());
        if (!(found instanceof PokemonPastureBlockEntity pasture)) return;
        long now = player.level().getGameTime();
        Long last = reminded.get(player.getUUID());
        if (last != null && now - last < REMINDER_TICKS) return;
        Component locked = JobGate.lockedIn(player.serverLevel(), pasture);
        if (locked == null) return;
        reminded.put(player.getUUID(), now);
        player.sendSystemMessage(locked.copy().withStyle(ChatFormatting.GRAY));
    }
}
