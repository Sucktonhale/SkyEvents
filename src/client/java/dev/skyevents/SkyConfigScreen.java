package dev.skyevents;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** Settings screen: one slider (frequency in %) per sky event. Only vanilla widgets, no custom rendering. */
final class SkyConfigScreen extends Screen {
    private static final int W = 220, H = 20, GAP = 4;

    private final List<ChanceSlider> sliders = new ArrayList<>();

    SkyConfigScreen() {
        super(Component.translatable("skyevents.config.title"));
    }

    @Override
    protected void init() {
        sliders.clear();
        SkyEventType[] types = SkyEventType.values();
        int rows = types.length;
        int x = (this.width - W) / 2;
        int top = Math.max(36, (this.height - (rows * (H + GAP) + 70)) / 2 + 28);

        addCentered(this.title, top - 30);
        addCentered(Component.translatable("skyevents.config.hint"), top - 16);

        int y = top;
        for (SkyEventType t : types) {
            ChanceSlider s = new ChanceSlider(x, y, W, H, t);
            sliders.add(s);
            addRenderableWidget(s);
            y += H + GAP;
        }

        y += 6;
        int half = (W - GAP) / 2;
        addRenderableWidget(Button.builder(Component.translatable("skyevents.config.reset"), b -> {
            SkyConfig.resetAll();
            for (ChanceSlider s : sliders) s.sync();
        }).bounds(x, y, half, H).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(x + half + GAP, y, half, H).build());
    }

    private void addCentered(Component text, int y) {
        int w = this.font.width(text);
        addRenderableWidget(new StringWidget((this.width - w) / 2, y, w, 12, text, this.font));
    }

    @Override
    public void onClose() {
        SkyConfig.save();
        super.onClose();   // back to the game
    }

    private static final class ChanceSlider extends AbstractSliderButton {
        private final SkyEventType type;

        ChanceSlider(int x, int y, int w, int h, SkyEventType type) {
            super(x, y, w, h, Component.empty(), SkyConfig.percent(type) / (double) SkyConfig.MAX);
            this.type = type;
            updateMessage();
        }

        private int percent() {
            return (int) (Math.round(this.value * SkyConfig.MAX / SkyConfig.STEP) * SkyConfig.STEP);
        }

        void sync() {
            this.value = SkyConfig.percent(type) / (double) SkyConfig.MAX;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            if (type == null) return;   // called from the super constructor
            int p = percent();
            Component value = p == 0 ? Component.translatable("skyevents.config.off") : Component.literal(p + "%");
            setMessage(Component.translatable("skyevents.event." + type.id).append(": ").append(value));
        }

        @Override
        protected void applyValue() {
            SkyConfig.set(type, percent());
        }
    }
}
