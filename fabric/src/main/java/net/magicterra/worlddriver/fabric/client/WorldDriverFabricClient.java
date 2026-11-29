package net.magicterra.worlddriver.fabric.client;

import com.mojang.authlib.GameProfile;
import java.time.Instant;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.magicterra.worlddriver.WorldDriverClientEvents;
import net.magicterra.worlddriver.WorldDriverCommon;
import net.magicterra.worlddriver.application.client.ClientChat;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.resources.Identifier;

/**
 * Fabric client entry. Only loaded under Dist.CLIENT — Fabric Loader skips client entrypoints on a dedicated-server
 * install — so referencing {@link WorldDriverClientEvents} here doesn't drag client classes into dedi-server
 * classloading. The client entrypoint already runs on the render thread, so the client API is installed here directly,
 * then the client hooks are subscribed.
 */
public final class WorldDriverFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        WorldDriverClientEvents.install();
        ClientTickEvents.START_CLIENT_TICK.register(mc -> WorldDriverClientEvents.clientTickStart());
        ClientTickEvents.END_CLIENT_TICK.register(mc -> WorldDriverClientEvents.clientTickEnd());
        ClientLifecycleEvents.CLIENT_STOPPING.register(WorldDriverClientEvents::clientStopping);
        // Last, so the "Bot is driving" badge draws over every other HUD element.
        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath(WorldDriverCommon.MOD_ID, "driving_badge"),
                (graphics, delta) -> WorldDriverClientEvents.hudRendered(graphics));
        // Leaving a server: MinecraftDisconnectMixin. Fabric's disconnect event can come from a
        // network thread, and the hook runs on the render thread.
        // Packet-level chat tap for mc.client.chat.history / awaitReplyMs —
        // GAME carries system lines (command feedback, /say, server broadcasts),
        // CHAT carries player chat. Capture policy (overlay exclusion, sender→
        // kind classification) lives in ClientChat.recordReceived, shared with
        // NeoForge. The CANCELED variants keep the tap alive under chat-filter
        // mods that veto lines to redisplay them: the readback channel records
        // what the server delivered, not what survived other mods' filters.
        // Normal and CANCELED register the SAME method so they can't drift.
        ClientReceiveMessageEvents.GAME.register(WorldDriverFabricClient::onGameMessage);
        ClientReceiveMessageEvents.GAME_CANCELED.register(WorldDriverFabricClient::onGameMessage);
        ClientReceiveMessageEvents.CHAT.register(WorldDriverFabricClient::onChatMessage);
        ClientReceiveMessageEvents.CHAT_CANCELED.register(WorldDriverFabricClient::onChatMessage);
    }

    private static void onGameMessage(Component message, boolean overlay) {
        ClientChat.recordReceived(message, null, overlay);
    }

    @SuppressWarnings("PMD.UnusedFormalParameter") // Fabric API's CHAT callback fixes the parameter list
    private static void onChatMessage(
            Component message,
            PlayerChatMessage signedMessage,
            GameProfile sender,
            ChatType.Bound params,
            Instant receptionTimestamp) {
        ClientChat.recordReceived(message, sender != null ? sender.id() : null, false);
    }
}
