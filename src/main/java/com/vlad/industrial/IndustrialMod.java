package com.vlad.industrial;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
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

    public static final RegistryObject<SoundEvent> FIRE_BRICK_SOUND = SOUNDS.register("block.fire_brick",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, "block.fire_brick")));

    private static final ForgeSoundType FIRE_BRICK_SOUND_TYPE = new ForgeSoundType(1.0F, 1.0F,
            FIRE_BRICK_SOUND, FIRE_BRICK_SOUND, FIRE_BRICK_SOUND, FIRE_BRICK_SOUND, FIRE_BRICK_SOUND);

    public static final RegistryObject<Block> FIRE_BRICK_BLOCK = BLOCKS.register("fire_brick_block",
            () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.SAND)
                    .requiresCorrectToolForDrops()
                    .strength(2.0F, 6.0F)
                    .sound(FIRE_BRICK_SOUND_TYPE)));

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
                    })
                    .build());

    public IndustrialMod() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        SOUNDS.register(bus);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        TABS.register(bus);
    }
}
