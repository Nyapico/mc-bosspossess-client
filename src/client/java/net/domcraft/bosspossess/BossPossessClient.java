package net.domcraft.bosspossess;

import com.google.gson.Gson;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.Locale;
import net.domcraft.bosspossess.network.SkillPayload;
import net.domcraft.bosspossess.network.StatePayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class BossPossessClient implements ClientModInitializer {
    private static final Gson GSON = new Gson();
    private static final Logger LOGGER = LoggerFactory.getLogger("bosspossess");
    // 0.2.0: 技はホイール（R 長押し）で選び、右クリックで撃つ。1〜9 番の直接キーは残すが既定では割り当てない
    private static final int SKILL_KEY_COUNT = 9;

    private final KeyMapping[] skillKeys = new KeyMapping[SKILL_KEY_COUNT];
    private KeyMapping wheelKey;
    // Fabric の受信・切断・tick・HUD コールバックはいずれもクライアントスレッドで扱う。
    private PossessionState state = PossessionState.INACTIVE;
    private long receivedAtNanos;
    private int selected;

    @Override
    public void onInitializeClient() {
        PayloadTypeRegistry.playC2S().register(SkillPayload.TYPE, SkillPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(StatePayload.TYPE, StatePayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(StatePayload.TYPE, (payload, context) -> receiveState(payload));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clearState());

        wheelKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.bosspossess.wheel", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, "key.categories.bosspossess"));
        for (int i = 0; i < skillKeys.length; i++) {
            skillKeys[i] = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                    "key.bosspossess.skill_" + (i + 1), InputConstants.Type.KEYSYM,
                    InputConstants.UNKNOWN.getValue(), "key.categories.bosspossess"));
        }
        // 右クリックはバニラの使用処理（handleKeybinds）より先に受け取るため tick の頭で見る
        ClientTickEvents.START_CLIENT_TICK.register(this::startTick);
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
                ResourceLocation.fromNamespaceAndPath("bosspossess", "skills"), this::renderHud);
    }

    private void receiveState(StatePayload payload) {
        long received = System.nanoTime();
        try {
            PossessionState next = GSON.fromJson(payload.json(), PossessionState.class);
            if (next == null) {
                throw new IllegalArgumentException("状態データがありません。");
            }
            state = next;
            receivedAtNanos = received;
            if (selected >= state.skills().size()) {
                selected = 0;
            }
        } catch (RuntimeException exception) {
            clearState();
            LOGGER.warn("BossPossess の状態データを読み込めませんでした。");
        }
    }

    private void clearState() {
        state = PossessionState.INACTIVE;
        receivedAtNanos = 0L;
        selected = 0;
    }

    PossessionState state() {
        return state;
    }

    double elapsedSeconds() {
        return Math.max(0.0, (System.nanoTime() - receivedAtNanos) / 1_000_000_000.0);
    }

    int selected() {
        return selected;
    }

    void select(int index) {
        if (index >= 0 && index < state.skills().size()) {
            selected = index;
        }
    }

    InputConstants.Key wheelKey() {
        return KeyBindingHelper.getBoundKeyOf(wheelKey);
    }

    boolean isWheelKey(int keyCode, int scanCode) {
        return wheelKey.matches(keyCode, scanCode);
    }

    private void send(Minecraft client, int index) {
        if (state.active() && index >= 0 && index < state.skills().size() && index < 32
                && client.player != null && client.getConnection() != null) {
            // クールダウン中でも送信する。使用可否の判断はサーバーに任せる。
            ClientPlayNetworking.send(new SkillPayload(index + 1));
        }
    }

    private void startTick(Minecraft client) {
        if (!state.active() || client.player == null) {
            return;
        }
        // 乗り移り中の右クリックは選んだ技の発動に使う（斧の使用などはサーバーでも止めている）
        while (client.options.keyUse.consumeClick()) {
            if (client.screen == null) {
                send(client, selected);
            }
        }
    }

    private void tick(Minecraft client) {
        while (wheelKey.consumeClick()) {
            if (state.active() && client.screen == null && !state.skills().isEmpty()) {
                client.setScreen(new WheelScreen(this));
            }
        }
        for (int i = 0; i < skillKeys.length; i++) {
            // 独自キーのクリックだけを消費する。入力のキャンセルは行わない。
            while (skillKeys[i].consumeClick()) {
                send(client, i);
            }
        }
    }

    private void renderHud(GuiGraphics graphics, DeltaTracker deltaTracker) {
        if (!state.active()) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client.screen instanceof WheelScreen) {
            return;
        }
        int lineHeight = client.font.lineHeight + 4;
        int x = 8;
        int y = Math.max(8, graphics.guiHeight() / 2 - lineHeight * 2);
        graphics.drawString(client.font, Component.literal(state.boss())
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD), x, y, 0xFFFFFFFF);
        if (!state.skills().isEmpty()) {
            PossessionState.Skill skill = state.skills().get(Math.min(selected, state.skills().size() - 1));
            double remaining = skill.remainingSeconds(elapsedSeconds());
            Component cooldown = remaining <= 0.0
                    ? Component.translatable("hud.bosspossess.ready").withStyle(ChatFormatting.GREEN)
                    : Component.translatable("hud.bosspossess.cooldown", String.format(Locale.ROOT, "%.1f", remaining))
                            .withStyle(ChatFormatting.GRAY);
            graphics.drawString(client.font, Component.translatable("hud.bosspossess.selected",
                    Component.literal(skill.name()).withStyle(ChatFormatting.GOLD)).append("  ").append(cooldown),
                    x, y + lineHeight, 0xFFFFFFFF);
        }
        graphics.drawString(client.font, Component.translatable("hud.bosspossess.hint",
                wheelKey.getTranslatedKeyMessage()).withStyle(ChatFormatting.DARK_GRAY), x, y + lineHeight * 2, 0xFFFFFFFF);
    }
}
