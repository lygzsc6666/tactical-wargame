package com.tacticalwargame.registry;

import com.tacticalwargame.TacticalWargame;
import com.tacticalwargame.item.BattleStationItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModItems {

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, TacticalWargame.MOD_ID);

    public static final RegistryObject<Item> BATTLE_STATION =
            ITEMS.register("battle_station", () -> new BattleStationItem(new Item.Properties()));

    private ModItems() {
    }

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
    }
}
