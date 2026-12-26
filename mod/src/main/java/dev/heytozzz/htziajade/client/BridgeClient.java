package dev.heytozzz.htziajade.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class BridgeClient implements ClientModInitializer {
    static final Logger LOGGER = LoggerFactory.getLogger("HtzIAJadeBridge");

    @Override
    public void onInitializeClient() {
        PayloadTypeRegistry.clientboundPlay().register(BridgePayload.TYPE, BridgePayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(BridgePayload.TYPE,
                (payload, context) -> context.client().execute(() -> BridgeData.read(payload.data())));
        ClientPlayConnectionEvents.DISCONNECT.register(
                (handler, client) -> client.execute(BridgeData::clear));
    }
}
