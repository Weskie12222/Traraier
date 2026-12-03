package com.ironhorse;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Iron Horse: coal-powered delivery trains, pillager ambushes and a train guard. */
public class IronHorse implements ModInitializer {
	public static final String MOD_ID = "ironhorse";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static Block TRAIN_TRACK;
	public static Item TRAIN_TRACK_ITEM;

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, id("train_track"));
		TRAIN_TRACK = Registry.register(BuiltInRegistries.BLOCK, blockKey,
				new TrainTrackBlock(BlockBehaviour.Properties.of()
						.strength(1.5f, 6.0f)
						.sound(SoundType.METAL)
						.noOcclusion()
						.setId(blockKey)));

		ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id("train_track"));
		TRAIN_TRACK_ITEM = Registry.register(BuiltInRegistries.ITEM, itemKey,
				new BlockItem(TRAIN_TRACK, new Item.Properties().setId(itemKey).useBlockDescriptionPrefix()));

		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
				.register(tab -> tab.accept(TRAIN_TRACK_ITEM));

		TrainManager.init();
		LOGGER.info("Iron Horse loaded - all aboard!");
	}
}
