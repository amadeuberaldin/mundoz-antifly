package com.amadeu.mundozantifly;

import net.fabricmc.api.ModInitializer;

public class MundoZAntiFlyMod implements ModInitializer {

    public static final String MOD_ID = "mundoz_antifly";

    @Override
    public void onInitialize() {
        AntiFlyTracker.register();
        AntiFlyJoinWarning.register();
        AntiFlyCommands.register();

        System.out.println("[MundoZ AntiFly] Mod iniciado.");
    }
}
