package com.vlad.industrial;

import com.vlad.industrial.stirling.StirlingRenderer;
import com.vlad.industrial.stirling.StirlingScreen;
import net.minecraft.client.color.block.BlockColor;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

import java.util.ArrayList;
import java.util.List;

@Mod.EventBusSubscriber(modid = IndustrialMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            MenuScreens.register(IndustrialMod.FURNACE_MENU.get(), FurnaceScreen::new);
            MenuScreens.register(IndustrialMod.STIRLING_MENU.get(), StirlingScreen::new);
            MenuScreens.register(IndustrialMod.ASSEMBLER_MENU.get(), AssemblerScreen::new);
            MenuScreens.register(IndustrialMod.VAULT_MENU.get(), VaultScreen::new);
        });
    }

    @SubscribeEvent
    public static void onRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(IndustrialMod.STIRLING_ENTITY.get(), context -> new StirlingRenderer());
        event.registerBlockEntityRenderer(IndustrialMod.BLAST_DOOR_ENTITY.get(), context -> new DoorRenderers());
        event.registerBlockEntityRenderer(IndustrialMod.WINDMILL_ENTITY.get(), context -> new MachineRenderer<>("windmill"));
        event.registerBlockEntityRenderer(IndustrialMod.ASSEMBLER_ENTITY.get(), context -> new AssemblerRenderer());
        event.registerBlockEntityRenderer(IndustrialMod.VAULT_ENTITY.get(), context -> new MachineRenderer<>("vault"));
    }

    @SubscribeEvent
    public static void onModels(ModelEvent.ModifyBakingResult event) {
        List<BlockState> camouflaged = new ArrayList<>(
                IndustrialMod.CAMO_EXHAUST.get().getStateDefinition().getPossibleStates());
        camouflaged.addAll(IndustrialMod.ELECTRIC_PORT.get().getStateDefinition().getPossibleStates());
        camouflaged.addAll(IndustrialMod.VENT_PORT.get().getStateDefinition().getPossibleStates());
        camouflaged.addAll(IndustrialMod.ITEM_PORT.get().getStateDefinition().getPossibleStates());
        // A multipart model picks its parts from the state it is asked about, so all states of a cable or
        // pipe can share one instance. The thousands of duplicates are then garbage collected.
        for (var block : net.minecraftforge.registries.ForgeRegistries.BLOCKS) {
            if (!(block instanceof LinkedBlock || block instanceof FlatCableBlock)) {
                continue;
            }
            BakedModel shared = null;
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                ModelResourceLocation location = BlockModelShaper.stateToModelLocation(state);
                BakedModel model = event.getModels().get(location);
                if (model instanceof net.minecraft.client.resources.model.MultiPartBakedModel) {
                    if (shared == null) {
                        shared = model;
                    }
                    event.getModels().put(location, shared);
                }
            }
        }
        for (BlockState state : camouflaged) {
            ModelResourceLocation location = BlockModelShaper.stateToModelLocation(state);
            BakedModel model = event.getModels().get(location);
            if (model != null) {
                event.getModels().put(location, new CamoModel(model));
            }
        }
    }

    @SubscribeEvent
    public static void onKeys(RegisterKeyMappingsEvent event) {
        event.register(GasMaskClient.WIPE);
    }

    /** Tinted disguises such as grass keep their colour. */
    @SubscribeEvent
    public static void onColors(RegisterColorHandlersEvent.Block event) {
        BlockColor color = (state, level, pos, tint) -> {
            if (level != null && pos != null && level.getBlockEntity(pos) instanceof CamoBlockEntity camo
                    && camo.mimic() != null) {
                return event.getBlockColors().getColor(camo.mimic(), level, pos, tint);
            }
            return -1;
        };
        event.register(color, IndustrialMod.CAMO_EXHAUST.get(), IndustrialMod.ELECTRIC_PORT.get(),
                IndustrialMod.VENT_PORT.get(), IndustrialMod.ITEM_PORT.get());
    }
}
