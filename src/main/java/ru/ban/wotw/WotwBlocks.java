package ru.ban.wotw;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Красная трава и слой чёрного порошка появятся на M2 и M4. */
public final class WotwBlocks {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(WotwMod.MODID);

    private WotwBlocks() {
    }

    static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
    }
}
