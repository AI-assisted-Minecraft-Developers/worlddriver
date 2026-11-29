package net.magicterra.worlddriver.fabric.mixin;

import net.fabricmc.fabric.impl.registry.sync.RegistrySyncManager;
import net.magicterra.worlddriver.game.body.BotConfiguration;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fabric API's registry sync left out of a bot's configuration.
 *
 * <p>It disconnects a client that cannot take the sync whenever a modded registry is synced, which any pack with
 * content does. A bot cannot take it and needs none: its client is the server whose registries the sync would copy.
 */
@Mixin(value = RegistrySyncManager.class, remap = false)
abstract class RegistrySyncManagerMixin {

    @Inject(method = "configureClient", at = @At("HEAD"), cancellable = true)
    @SuppressWarnings({"PMD.UnusedPrivateMethod", "PMD.UnusedFormalParameter"}) // Mixin calls it; target fixes params
    private static void worlddriver$skipBots(
            ServerConfigurationPacketListenerImpl handler, MinecraftServer server, CallbackInfo ci) {
        if (BotConfiguration.configuresBot(handler)) {
            ci.cancel();
        }
    }
}
