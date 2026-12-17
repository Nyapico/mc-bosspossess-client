package net.domcraft.bosspossess;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 技のホイール。ホイールのキーを押している間だけ開く。
 * 技に分類（group）が 2 つ以上あれば 2 段: まず分類の輪が出て、マウスを分類の方へ振ると、その分類の技の輪に切り替わる。
 * 技の輪では、切り替えた瞬間のマウスの位置を中心として、振った向きの技を選ぶ（カーソルを中央へ戻す処理は環境によって効かないため）。
 * キーを離すと、技の輪で向けていた技を選んで閉じる。分類の輪で離したときは何も変えない。
 */
public final class WheelScreen extends Screen {
    private final BossPossessClient owner;
    /** 分類の名前（技の並び順に初めて出た順）。1 つ以下なら 1 段 */
    private final List<String> groups = new ArrayList<>();
    /** 今出している技（全体の番号）。分類の輪のときは空 */
    private final List<Integer> items = new ArrayList<>();
    private String group = null;
    private double refX = Double.NaN;
    private double refY = Double.NaN;
    private int hovered = -1;

    WheelScreen(BossPossessClient owner) {
        super(Component.translatable("gui.bosspossess.wheel"));
        this.owner = owner;
        PossessionState state = owner.state();
        for (PossessionState.Skill skill : state.skills()) {
            if (!skill.group().isEmpty() && !groups.contains(skill.group())) {
                groups.add(skill.group());
            }
        }
        if (groups.size() <= 1) {
            for (int i = 0; i < state.skills().size(); i++) {
                items.add(i);
            }
            group = "";
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // ぼかしは使わず、うっすら暗くするだけ（周りが見えるように）
        graphics.fill(0, 0, this.width, this.height, 0x50000000);
    }

    private boolean inGroupRing() {
        return group == null;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        PossessionState state = owner.state();
        if (!state.active() || state.skills().isEmpty()) {
            return;
        }
        int cx = this.width / 2;
        int cy = this.height / 2;
        if (Double.isNaN(refX)) {
            refX = cx;
            refY = cy;
        }
        double rx = Math.min(this.width * 0.30, 170);
        double ry = Math.min(this.height * 0.30, 100);
        int count = inGroupRing() ? groups.size() : items.size();
        double dx = mouseX - refX;
        double dy = mouseY - refY;
        hovered = indexAt(dx, dy, count);
        // 分類の輪: 分類の方へ十分振ったら、その分類の技の輪へ
        if (inGroupRing() && hovered >= 0 && Math.sqrt(dx * dx / (rx * rx) + dy * dy / (ry * ry)) > 0.45) {
            enterGroup(groups.get(hovered), mouseX, mouseY);
            count = items.size();
            hovered = -1;
        }
        double elapsed = owner.elapsedSeconds();
        for (int i = 0; i < count; i++) {
            double angle = Math.toRadians(-90 + 360.0 * i / count);
            int x = cx + (int) Math.round(Math.cos(angle) * rx);
            int y = cy + (int) Math.round(Math.sin(angle) * ry);
            String name;
            double left = 0;
            boolean chosen = false;
            if (inGroupRing()) {
                name = groups.get(i);
                chosen = owner.selected() < state.skills().size()
                        && name.equals(state.skills().get(owner.selected()).group());
            } else {
                int index = items.get(i);
                PossessionState.Skill skill = state.skills().get(index);
                name = skill.name();
                left = skill.remainingSeconds(elapsed);
                chosen = index == owner.selected();
            }
            int w = this.font.width(name) + 10;
            int h = this.font.lineHeight + 8;
            int color = i == hovered ? 0xD0E08A1E : (left > 0 ? 0x90303030 : 0xA0101010);
            if (chosen) {
                graphics.fill(x - w / 2 - 1, y - h / 2 - 1, x + w / 2 + 1, y + h / 2 + 1, 0xFFFFD34D);
            }
            graphics.fill(x - w / 2, y - h / 2, x + w / 2, y + h / 2, color);
            graphics.drawCenteredString(this.font, name, x, y - this.font.lineHeight / 2 + 1, left > 0 ? 0xFF9A9A9A : 0xFFFFFFFF);
            if (left > 0) {
                graphics.drawCenteredString(this.font, String.format(Locale.ROOT, "%.0fs", Math.ceil(left)), x, y + h / 2 + 1, 0xFFB0B0B0);
            }
        }
        // 中央: 分類の輪なら案内、技の輪なら分類名と向けている技
        if (inGroupRing()) {
            graphics.drawCenteredString(this.font, Component.translatable("gui.bosspossess.pick_group")
                    .withStyle(ChatFormatting.GRAY), cx, cy - this.font.lineHeight / 2, 0xFFFFFFFF);
        } else {
            if (!group.isEmpty()) {
                graphics.drawCenteredString(this.font, Component.literal(group).withStyle(ChatFormatting.GRAY),
                        cx, cy - this.font.lineHeight * 2, 0xFFFFFFFF);
            }
            int show = hovered >= 0 ? items.get(hovered) : -1;
            if (show >= 0) {
                graphics.drawCenteredString(this.font, Component.literal(state.skills().get(show).name())
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), cx, cy - this.font.lineHeight / 2, 0xFFFFFFFF);
            }
        }
    }

    private void enterGroup(String name, double mouseX, double mouseY) {
        group = name;
        items.clear();
        List<PossessionState.Skill> skills = owner.state().skills();
        for (int i = 0; i < skills.size(); i++) {
            if (name.equals(skills.get(i).group())) {
                items.add(i);
            }
        }
        // ここからは今のマウスの位置を中心にして、振った向きで選ぶ
        refX = mouseX;
        refY = mouseY;
    }

    /** 中心からのずれ (dx, dy) の向きにある項目の番号。中心付近なら -1。 */
    static int indexAt(double dx, double dy, int count) {
        if (count <= 0 || dx * dx + dy * dy < 14 * 14) {
            return -1;
        }
        double deg = Math.toDegrees(Math.atan2(dy, dx)) + 90;   // 真上を 0 度・時計回り
        double slot = 360.0 / count;
        deg = ((deg + slot / 2) % 360 + 360) % 360;
        return (int) Math.floor(deg / slot) % count;
    }

    @Override
    public void tick() {
        // ホイールのキーを離していたら選んで閉じる（素早く離して画面が開く前に離れていた場合も）
        Minecraft client = Minecraft.getInstance();
        InputConstants.Key key = owner.wheelKey();
        if (key.getType() == InputConstants.Type.KEYSYM && key.getValue() >= 0
                && !InputConstants.isKeyDown(client.getWindow().getWindow(), key.getValue())) {
            chooseAndClose();
        }
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (owner.isWheelKey(keyCode, scanCode)) {
            chooseAndClose();
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (inGroupRing()) {
            // 分類の輪でクリックしたら、その分類へ
            int count = groups.size();
            int index = indexAt(mouseX - refX, mouseY - refY, count);
            if (index >= 0) {
                enterGroup(groups.get(index), mouseX, mouseY);
            }
            return true;
        }
        chooseAndClose();
        return true;
    }

    private void chooseAndClose() {
        if (!inGroupRing() && hovered >= 0 && hovered < items.size()) {
            owner.select(items.get(hovered));
        }
        this.onClose();
    }
}
