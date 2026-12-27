package com.vlad.industrial;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.common.util.ForgeSoundType;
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

    public static final RegistryObject<SoundEvent> FIRE_BRICK_PLACE_SOUND = sound("block.fire_brick_place");
    public static final RegistryObject<SoundEvent> FURNACE_BURN_SOUND = sound("block.furnace_burn");

    private static RegistryObject<SoundEvent> sound(String name) {
        return SOUNDS.register(name,
                () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, name)));
    }

    public static final RegistryObject<SoundEvent> FIRE_BRICK_SOUND = SOUNDS.register("block.fire_brick",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, "block.fire_brick")));

    private static final ForgeSoundType FIRE_BRICK_SOUND_TYPE = new ForgeSoundType(1.0F, 1.0F,
            FIRE_BRICK_PLACE_SOUND, FIRE_BRICK_SOUND, FIRE_BRICK_PLACE_SOUND, FIRE_BRICK_SOUND, FIRE_BRICK_SOUND);

    public static final RegistryObject<Block> FIRE_BRICK_BLOCK = BLOCKS.register("fire_brick_block",
            () -> new FireBrickBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.SAND)
                    .requiresCorrectToolForDrops()
                    .strength(2.0F, 6.0F)
                    .sound(FIRE_BRICK_SOUND_TYPE)));

    private static BlockBehaviour.Properties furnaceProperties() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.SAND)
                .requiresCorrectToolForDrops()
                .strength(2.0F, 6.0F)
                .pushReaction(PushReaction.BLOCK)
                .sound(FIRE_BRICK_SOUND_TYPE);
    }

    public static final RegistryObject<Block> CONTROLLER = BLOCKS.register("furnace_controller",
            () -> new ControllerBlock(furnaceProperties()
                    .lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 13 : 0)));
    public static final RegistryObject<Block> CHIMNEY = BLOCKS.register("furnace_chimney",
            () -> new ChimneyBlock(furnaceProperties()));

    public static final RegistryObject<BlockEntityType<FurnaceBlockEntity>> FURNACE_ENTITY = BLOCK_ENTITIES.register("blast_furnace",
            () -> BlockEntityType.Builder.of(FurnaceBlockEntity::new, CHIMNEY.get()).build(null));
    public static final RegistryObject<MenuType<FurnaceMenu>> FURNACE_MENU = MENUS.register("blast_furnace",
            () -> new MenuType<>(FurnaceMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final RegistryObject<Item> STEEL_INGOT = ITEMS.register("steel_ingot",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> FIRE_CLAY = ITEMS.register("fire_clay",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> FIRE_BRICK = ITEMS.register("fire_brick",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> FIRE_BRICK_BLOCK_ITEM = ITEMS.register("fire_brick_block",
            () -> new BlockItem(FIRE_BRICK_BLOCK.get(), new Item.Properties()));

    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.industrial"))
                    .icon(() -> new ItemStack(FIRE_BRICK.get()))
                    .displayItems((params, output) -> {
                        output.accept(FIRE_CLAY.get());
                        output.accept(FIRE_BRICK.get());
                        output.accept(FIRE_BRICK_BLOCK_ITEM.get());
                        output.accept(STEEL_INGOT.get());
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
    }
}
