package dev.skyevents;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SkyEventsClient implements ClientModInitializer {
    public static final String MOD_ID = "skyevents";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    /** Opens the settings screen. Default key: K (can be changed in Controls). */
    private static KeyMapping openConfigKey;

    @Override
    public void onInitializeClient() {
        SkyConfig.load();
        SkyParticles.register();

        openConfigKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.skyevents.open_config",
                InputConstants.KEY_K,
                KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"))));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (openConfigKey.consumeClick()) {
                ScreenOpener.open(mc, new SkyConfigScreen());
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(SkyEventManager::tick);
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> SkyCommand.register(dispatcher));
    }
}
