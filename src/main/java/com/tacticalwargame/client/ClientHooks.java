package com.tacticalwargame.client;

import com.tacticalwargame.client.screen.ModeSelectScreen;
import net.minecraft.client.Minecraft;

public final class ClientHooks {

    private ClientHooks() {
    }

    /** Called from the item's use() on the client thread. */
    public static void openModeSelect() {
        Minecraft.getInstance().setScreen(new ModeSelectScreen());
    }
}
