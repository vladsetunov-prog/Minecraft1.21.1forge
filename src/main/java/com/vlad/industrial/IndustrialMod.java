package com.vlad.industrial;

import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import java.util.List;
import java.util.function.Supplier;

import com.vlad.industrial.stirling.StirlingBlock;
import com.vlad.industrial.stirling.StirlingBlockEntity;
import com.vlad.industrial.stirling.StirlingMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraftforge.common.util.ForgeSoundType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(IndustrialMod.MODID)
public class IndustrialMod {
    public static final String MODID = "industrial";

    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, MODID);
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, MODID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MODID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, MODID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(ForgeRegistries.MENU_TYPES, MODID);

    public static final RegistryObject<SoundEvent> FURNACE_BURN_SOUND = sound("block.furnace_burn");

    private static RegistryObject<SoundEvent> sound(String name) {
        return SOUNDS.register(name,
                () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, name)));
    }

    public static final RegistryObject<SoundEvent> VILLAGER_PANIC_SOUND = sound("entity.villager_panic");
    public static final RegistryObject<SoundEvent> VILLAGER_DOOR_SOUND = sound("entity.villager_door");
    public static final RegistryObject<SoundEvent> MASK_SOUND = sound("item.gas_mask_breath");
    public static final RegistryObject<SoundEvent> DETECTOR_SOUND = sound("block.smoke_detector");

    public static final RegistryObject<Block> FIRE_BRICK_BLOCK = BLOCKS.register("fire_brick_block",
            () -> new FireBrickBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.SAND)
                    .requiresCorrectToolForDrops()
                    .strength(2.0F, 6.0F)
                    .sound(SoundType.TUFF_BRICKS)));

    public static final RegistryObject<Item> FIRE_BRICK_SLAB = withItem("fire_brick_slab",
            () -> new SlabBlock(BlockBehaviour.Properties.ofFullCopy(FIRE_BRICK_BLOCK.get())));
    public static final RegistryObject<Item> FIRE_BRICK_STAIRS = withItem("fire_brick_stairs",
            () -> new StairBlock(FIRE_BRICK_BLOCK.get().defaultBlockState(),
                    BlockBehaviour.Properties.ofFullCopy(FIRE_BRICK_BLOCK.get())));

    private static BlockBehaviour.Properties furnaceProperties() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.SAND)
                .requiresCorrectToolForDrops()
                .strength(2.0F, 6.0F)
                .pushReaction(PushReaction.BLOCK)
                .sound(SoundType.TUFF_BRICKS);
    }

    public static final RegistryObject<Block> CONTROLLER = BLOCKS.register("furnace_controller",
            () -> new ControllerBlock(furnaceProperties()));
    public static final RegistryObject<Block> CHIMNEY = BLOCKS.register("furnace_chimney",
            () -> new ChimneyBlock(furnaceProperties()));

    public static final RegistryObject<BlockEntityType<FurnaceBlockEntity>> FURNACE_ENTITY = BLOCK_ENTITIES.register("blast_furnace",
            () -> BlockEntityType.Builder.of(FurnaceBlockEntity::new, CHIMNEY.get()).build(null));
    public static final RegistryObject<MenuType<FurnaceMenu>> FURNACE_MENU = MENUS.register("blast_furnace",
            () -> new MenuType<>(FurnaceMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final RegistryObject<Block> STEEL_BLOCK = BLOCKS.register("steel_block",
            () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .requiresCorrectToolForDrops()
                    .strength(5.0F, 6.0F)
                    .sound(SoundType.METAL)));
    public static final RegistryObject<Item> STEEL_BLOCK_ITEM = ITEMS.register("steel_block",
            () -> new BlockItem(STEEL_BLOCK.get(), new Item.Properties()));
    public static final RegistryObject<Item> STEEL_SWORD = ITEMS.register("steel_sword",
            () -> new SwordItem(SteelTier.INSTANCE, new Item.Properties()
                    .attributes(SwordItem.createAttributes(SteelTier.INSTANCE, 3, -2.4F))));

    public static final RegistryObject<SoundEvent> PIPE_PLACE_SOUND = sound("block.pipe_place");

    /** Metal sounds, with our own sound for placing. */
    private static final ForgeSoundType PIPE_SOUND_TYPE = new ForgeSoundType(1.0F, 1.0F,
            () -> SoundEvents.METAL_BREAK, () -> SoundEvents.METAL_STEP, PIPE_PLACE_SOUND,
            () -> SoundEvents.METAL_HIT, () -> SoundEvents.METAL_FALL);

    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, MODID);
    public static final RegistryObject<MobEffect> SMOKE_EFFECT = EFFECTS.register("smoke", SmokeEffect::new);
    public static final RegistryObject<SoundEvent> COUGH_SOUND = sound("entity.cough");

    public static final List<RegistryObject<Item>> EXHAUST_ITEMS = List.of(
            exhaust("exhaust_pipe_thin", 1.5, 1),
            exhaust("exhaust_pipe_medium", 2.5, 2),
            exhaust("exhaust_pipe_thick", 3.5, 3),
            exhaust("exhaust_pipe_huge", 5, 4));
    /** Old adapter: kept so that existing worlds do not lose blocks. Pipes no longer need it. */
    public static final RegistryObject<Item> OLD_ADAPTER = exhaust("exhaust_adapter", 3.5, 4);

    public static final List<RegistryObject<Item>> ITEM_PIPES = List.of(
            itemPipe("item_pipe_thin", 1.5, 1),
            itemPipe("item_pipe_medium", 2.5, 4),
            itemPipe("item_pipe_thick", 3.5, 16),
            itemPipe("item_pipe_huge", 5, 64));
    public static final List<RegistryObject<Item>> CABLES = List.of(
            cable("cable_thin", 1),
            cable("cable_medium", 2),
            cable("cable_thick", 3),
            cable("cable_huge", 4));

    private static RegistryObject<Item> exhaust(String name, double radius, int capacity) {
        return withItem(name, () -> new ExhaustPipeBlock(connectorProperties(PIPE_SOUND_TYPE), radius, capacity));
    }

    private static RegistryObject<Item> itemPipe(String name, double radius, int throughput) {
        return withItem(name, () -> new ItemPipeBlock(connectorProperties(PIPE_SOUND_TYPE), radius, throughput));
    }

    private static RegistryObject<Item> cable(String name, double radius) {
        RegistryObject<Block> block = BLOCKS.register(name,
                () -> new CableBlock(connectorProperties(SoundType.WOOL), radius));
        RegistryObject<Item>[] item = new RegistryObject[1];
        RegistryObject<Block> flat = BLOCKS.register("flat_" + name, () -> new FlatCableBlock(
                connectorProperties(SoundType.WOOL), radius, () -> new ItemStack(item[0].get())));
        item[0] = ITEMS.register(name, () -> new CableItem(block.get(), flat, new Item.Properties()));
        return item[0];
    }

    private static BlockBehaviour.Properties connectorProperties(SoundType sound) {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.METAL)
                .requiresCorrectToolForDrops()
                .strength(3.0F, 6.0F)
                .noOcclusion()
                .sound(sound);
    }

    private static RegistryObject<Item> withItem(String name, Supplier<Block> factory) {
        RegistryObject<Block> block = BLOCKS.register(name, factory);
        return ITEMS.register(name, () -> new BlockItem(block.get(), new Item.Properties()));
    }

    public static final RegistryObject<Item> GAS_MASK = ITEMS.register("gas_mask", GasMaskItem::new);

    public static final RegistryObject<Item> STEEL_INGOT = ITEMS.register("steel_ingot",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> FIRE_CLAY = ITEMS.register("fire_clay",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> FIRE_BRICK = ITEMS.register("fire_brick",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> FIRE_BRICK_BLOCK_ITEM = ITEMS.register("fire_brick_block",
            () -> new BlockItem(FIRE_BRICK_BLOCK.get(), new Item.Properties()));

    public static final RegistryObject<SoundEvent> STIRLING_SOUND = sound("block.stirling_run");
    public static final RegistryObject<Block> STIRLING = BLOCKS.register("stirling_engine",
            () -> new StirlingBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .requiresCorrectToolForDrops()
                    .strength(5.0F, 6.0F)
                    .noOcclusion()
                    .pushReaction(PushReaction.BLOCK)
                    .sound(SoundType.METAL)));
    public static final RegistryObject<Item> STIRLING_ITEM = ITEMS.register("stirling_engine",
            () -> new BlockItem(STIRLING.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<StirlingBlockEntity>> STIRLING_ENTITY = BLOCK_ENTITIES.register(
            "stirling_engine",
            () -> BlockEntityType.Builder.of(StirlingBlockEntity::new, STIRLING.get()).build(null));
    public static final RegistryObject<MenuType<StirlingMenu>> STIRLING_MENU = MENUS.register("stirling_engine",
            () -> new MenuType<>(StirlingMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final RegistryObject<Block> CAMO_EXHAUST = BLOCKS.register("camo_exhaust",
            () -> new CamoExhaustBlock(connectorProperties(SoundType.METAL)));
    public static final RegistryObject<Item> CAMO_EXHAUST_ITEM = ITEMS.register("camo_exhaust",
            () -> new BlockItem(CAMO_EXHAUST.get(), new Item.Properties()));
    public static final RegistryObject<Block> ELECTRIC_PORT = BLOCKS.register("electric_port",
            () -> new ElectricPortBlock(connectorProperties(SoundType.METAL)));
    public static final RegistryObject<Item> ELECTRIC_PORT_ITEM = ITEMS.register("electric_port",
            () -> new BlockItem(ELECTRIC_PORT.get(), new Item.Properties()));
    public static final RegistryObject<Block> VENT_PORT = BLOCKS.register("vent_port",
            () -> new VentPortBlock(connectorProperties(SoundType.METAL)));
    public static final RegistryObject<Item> VENT_PORT_ITEM = ITEMS.register("vent_port",
            () -> new BlockItem(VENT_PORT.get(), new Item.Properties()));
    public static final RegistryObject<Block> ITEM_PORT = BLOCKS.register("item_port",
            () -> new ItemPortBlock(connectorProperties(SoundType.METAL)));
    public static final RegistryObject<Item> ITEM_PORT_ITEM = ITEMS.register("item_port",
            () -> new BlockItem(ITEM_PORT.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<CamoBlockEntity>> CAMO_ENTITY = BLOCK_ENTITIES.register(
            "camo_exhaust", () -> BlockEntityType.Builder.of(CamoBlockEntity::new, CAMO_EXHAUST.get(),
                    ELECTRIC_PORT.get(), VENT_PORT.get(), ITEM_PORT.get()).build(null));

    public static final RegistryObject<Block> ELECTRIC_LAMP = BLOCKS.register("electric_lamp",
            () -> new ElectricLampBlock(deviceProperties(SoundType.LANTERN)
                    .lightLevel(state -> state.getValue(DeviceBlock.POWERED) ? 15 : 0)));
    public static final RegistryObject<Item> ELECTRIC_LAMP_ITEM = ITEMS.register("electric_lamp",
            () -> new BlockItem(ELECTRIC_LAMP.get(), new Item.Properties()));
    public static final RegistryObject<Block> SMOKE_DETECTOR = BLOCKS.register("smoke_detector",
            () -> new SmokeDetectorBlock(deviceProperties(SoundType.METAL)));
    public static final RegistryObject<Item> SMOKE_DETECTOR_ITEM = ITEMS.register("smoke_detector",
            () -> new BlockItem(SMOKE_DETECTOR.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<DeviceBlockEntity>> DEVICE_ENTITY = BLOCK_ENTITIES.register(
            "device", () -> BlockEntityType.Builder.of(DeviceBlockEntity::new, ELECTRIC_LAMP.get(),
                    SMOKE_DETECTOR.get()).build(null));

    private static BlockBehaviour.Properties deviceProperties(SoundType sound) {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.METAL)
                .strength(1.0F, 3.0F)
                .noOcclusion()
                .pushReaction(PushReaction.DESTROY)
                .sound(sound);
    }

    public static final RegistryObject<SoundEvent> BLAST_DOOR_SOUND = sound("block.blast_door");
    public static final RegistryObject<SoundEvent> PRINTER_SOUND = sound("block.printer");
    public static final RegistryObject<SoundEvent> PRINTER_DONE_SOUND = sound("block.printer_done");
    public static final RegistryObject<SoundEvent> SMALL_DOOR_SOUND = sound("block.blast_door_small");
    public static final RegistryObject<Block> BLAST_DOOR_LARGE = BLOCKS.register("blast_door_large",
            () -> new BlastDoorBlock(doorProperties(), 3, 3));
    public static final RegistryObject<Block> BLAST_DOOR = BLOCKS.register("blast_door",
            () -> new BlastDoorBlock(doorProperties(), 1, 2));
    private static BlockBehaviour.Properties doorProperties() {
        return BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .requiresCorrectToolForDrops()
                    .strength(30.0F, 1200.0F)
                    .noOcclusion()
                    .pushReaction(PushReaction.BLOCK)
                    .sound(SoundType.NETHERITE_BLOCK);
    }
    public static final RegistryObject<Item> BLAST_DOOR_LARGE_ITEM = ITEMS.register("blast_door_large",
            () -> new BlockItem(BLAST_DOOR_LARGE.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<BlastDoorBlockEntity>> BLAST_DOOR_ENTITY = BLOCK_ENTITIES.register(
            "blast_door", () -> BlockEntityType.Builder.of(BlastDoorBlockEntity::new, BLAST_DOOR_LARGE.get(),
                    BLAST_DOOR.get())
                    .build(null));

    public static final RegistryObject<Item> BLAST_DOOR_ITEM = ITEMS.register("blast_door",
            () -> new BlockItem(BLAST_DOOR.get(), new Item.Properties()));

    private static BlockBehaviour.Properties machineProperties() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.METAL)
                .requiresCorrectToolForDrops()
                .strength(5.0F, 6.0F)
                .noOcclusion()
                .pushReaction(PushReaction.BLOCK)
                .sound(SoundType.METAL);
    }

    public static final RegistryObject<Block> ASSEMBLER = BLOCKS.register("assembler",
            () -> new AssemblerBlock(machineProperties()));
    public static final RegistryObject<Item> ASSEMBLER_ITEM = ITEMS.register("assembler",
            () -> new BlockItem(ASSEMBLER.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<AssemblerBlockEntity>> ASSEMBLER_ENTITY = BLOCK_ENTITIES.register(
            "assembler", () -> BlockEntityType.Builder.of(AssemblerBlockEntity::new, ASSEMBLER.get()).build(null));
    public static final RegistryObject<MenuType<AssemblerMenu>> ASSEMBLER_MENU = MENUS.register("assembler",
            () -> new MenuType<>(AssemblerMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final RegistryObject<Block> WINDMILL = BLOCKS.register("windmill",
            () -> new WindmillBlock(machineProperties()));
    public static final RegistryObject<Item> WINDMILL_ITEM = ITEMS.register("windmill",
            () -> new BlockItem(WINDMILL.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<WindmillBlockEntity>> WINDMILL_ENTITY = BLOCK_ENTITIES.register(
            "windmill", () -> BlockEntityType.Builder.of(WindmillBlockEntity::new, WINDMILL.get()).build(null));
    private static final DeferredRegister<RecipeType<?>> RECIPE_TYPES =
            DeferredRegister.create(ForgeRegistries.RECIPE_TYPES, MODID);
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, MODID);
    public static final RegistryObject<RecipeType<AssemblingRecipe>> ASSEMBLING = RECIPE_TYPES.register("assembling",
            () -> RecipeType.simple(ResourceLocation.fromNamespaceAndPath(MODID, "assembling")));
    public static final RegistryObject<RecipeSerializer<AssemblingRecipe>> ASSEMBLING_SERIALIZER =
            SERIALIZERS.register("assembling", AssemblingRecipe.Serializer::new);
    public static final RegistryObject<Item> GAS_DETECTOR = ITEMS.register("gas_detector",
            () -> new Item(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Block> VAULT = BLOCKS.register("vault",
            () -> new VaultBlock(machineProperties()));
    public static final RegistryObject<Item> VAULT_ITEM = ITEMS.register("vault",
            () -> new BlockItem(VAULT.get(), new Item.Properties().stacksTo(1)));
    public static final RegistryObject<BlockEntityType<VaultBlockEntity>> VAULT_ENTITY = BLOCK_ENTITIES.register(
            "vault", () -> BlockEntityType.Builder.of(VaultBlockEntity::new, VAULT.get()).build(null));
    public static final RegistryObject<MenuType<VaultMenu>> VAULT_MENU = MENUS.register("vault",
            () -> new MenuType<>(VaultMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final RegistryObject<Item> MINER_MASK = ITEMS.register("miner_mask", MinerMaskItem::new);
    public static final RegistryObject<Item> HANDCUFFS = ITEMS.register("handcuffs",
            () -> new Item(new Item.Properties().stacksTo(16)));
    public static final RegistryObject<SoundEvent> VOMIT_SOUND = sound("entity.vomit");

    public static final RegistryObject<Item> WRENCH = ITEMS.register("wrench", WrenchItem::new);
    public static final RegistryObject<Item> SCRAPER = ITEMS.register("scraper", ScraperItem::new);

    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.industrial"))
                    .icon(() -> new ItemStack(FIRE_BRICK.get()))
                    .displayItems((params, output) -> {
                        output.accept(FIRE_CLAY.get());
                        output.accept(FIRE_BRICK.get());
                        output.accept(FIRE_BRICK_BLOCK_ITEM.get());
                        output.accept(FIRE_BRICK_SLAB.get());
                        output.accept(FIRE_BRICK_STAIRS.get());
                        output.accept(STEEL_INGOT.get());
                        output.accept(STEEL_BLOCK_ITEM.get());
                        output.accept(STEEL_SWORD.get());
                        output.accept(GAS_MASK.get());
                        output.accept(WRENCH.get());
                        output.accept(SCRAPER.get());
                        output.accept(STIRLING_ITEM.get());
                        output.accept(CAMO_EXHAUST_ITEM.get());
                        output.accept(ELECTRIC_PORT_ITEM.get());
                        output.accept(ELECTRIC_LAMP_ITEM.get());
                        output.accept(SMOKE_DETECTOR_ITEM.get());
                        output.accept(BLAST_DOOR_LARGE_ITEM.get());
                        output.accept(BLAST_DOOR_ITEM.get());
                        output.accept(ASSEMBLER_ITEM.get());
                        output.accept(WINDMILL_ITEM.get());
                        output.accept(VENT_PORT_ITEM.get());
                        output.accept(MINER_MASK.get());
                        output.accept(HANDCUFFS.get());
                        output.accept(GAS_DETECTOR.get());
                        output.accept(ITEM_PORT_ITEM.get());
                        output.accept(VAULT_ITEM.get());
                        EXHAUST_ITEMS.forEach(item -> output.accept(item.get()));
                        ITEM_PIPES.forEach(item -> output.accept(item.get()));
                        CABLES.forEach(item -> output.accept(item.get()));
                    })
                    .build());

    public IndustrialMod() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        SOUNDS.register(bus);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        TABS.register(bus);
        BLOCK_ENTITIES.register(bus);
        MENUS.register(bus);
        RECIPE_TYPES.register(bus);
        SERIALIZERS.register(bus);
        EFFECTS.register(bus);
        Net.register();
    }
}
