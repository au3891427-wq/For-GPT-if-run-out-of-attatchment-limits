package id.hadziq.arenasystem.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;

/**
 * Client-owned input binding for ArenaSystem skills.
 *
 * <p>The semantic input is sent through arenasystem:spinstriker_input when the
 * connected server advertises that channel. The vanilla use-item action is
 * retained as a compatibility path for non-SpinStriker class abilities and
 * older server builds. The current server cancels vanilla use for SpinStriker
 * items, so only this custom client input can activate them.</p>
 */
final class ArenaSystemKeybinds {
    private static final String CATEGORY = "key.categories.arenasystem";
    private static final String TRANSLATION_KEY = "key.arenasystem_client.use_skill";
    private static final int INPUT_USE_HELD_SKILL = 1;

    private static KeyMapping useSkillKey;

    private ArenaSystemKeybinds() {
    }

    static void initialize() {
        PayloadTypeRegistry.serverboundPlay().register(
                SpinStrikerInputPayload.TYPE,
                SpinStrikerInputPayload.CODEC
        );

        useSkillKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                TRANSLATION_KEY,
                InputConstants.Type.KEYSYM,
                InputConstants.UNKNOWN.getValue(),
                CATEGORY));

        ClientTickEvents.END_CLIENT_TICK.register(ArenaSystemKeybinds::onEndClientTick);
    }

    private static void onEndClientTick(Minecraft client) {
        while (useSkillKey.consumeClick()) {
            triggerSkillUse(client);
        }
    }

    private static void triggerSkillUse(Minecraft client) {
        if (client.player == null || client.level == null || client.gameMode == null || client.screen != null) {
            return;
        }

        LocalPlayer player = client.player;
        boolean customInputSent = false;
        if (ClientPlayNetworking.canSend(SpinStrikerInputPayload.TYPE)) {
            ClientPlayNetworking.send(new SpinStrikerInputPayload());
            customInputSent = true;
        }

        // Keep the existing item-use alias for other ArenaSystem classes.
        // SpinStriker items are blocked by the server's vanilla interaction listener.
        InteractionResult result = client.gameMode.useItem(player, InteractionHand.MAIN_HAND);
        if (result != null && result.consumesAction()) {
            player.swing(InteractionHand.MAIN_HAND);
        } else if (customInputSent) {
            player.swing(InteractionHand.MAIN_HAND);
        }
    }

    private record SpinStrikerInputPayload() implements CustomPacketPayload {
        private static final Type<SpinStrikerInputPayload> TYPE = new Type<>(
                Identifier.fromNamespaceAndPath("arenasystem", "spinstriker_input")
        );

        private static final StreamCodec<RegistryFriendlyByteBuf, SpinStrikerInputPayload> CODEC =
                StreamCodec.of(
                        (buffer, payload) -> buffer.writeByte(INPUT_USE_HELD_SKILL),
                        buffer -> {
                            int action = buffer.readUnsignedByte();
                            if (action != INPUT_USE_HELD_SKILL) {
                                throw new IllegalArgumentException("Unsupported ArenaSystem input action: " + action);
                            }
                            return new SpinStrikerInputPayload();
                        }
                );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
