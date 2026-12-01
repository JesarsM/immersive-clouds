package clouds.smoke;

import java.io.IOException;
import java.util.EnumMap;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class CloudSettingsScreen extends Screen {
    private final Screen parent;
    private final EnumMap<CloudOption,Integer> draft = new EnumMap<>(CloudOption.class);

    public CloudSettingsScreen(Screen parent) {
        super(Component.literal("Immersive Clouds"));
        this.parent = parent;
        for (CloudOption option : CloudOption.values()) draft.put(option, option.current);
    }

    @Override protected void init() {
        int w = Math.min(260, width - 16);
        int x = (width-w)/2, y = Math.max(0, (height-147)/2);
        addRenderableWidget(new StringWidget(x,y,w,16,title,font));
        y += 22;
        for (CloudOption option : CloudOption.values()) {
            addRenderableWidget(new OptionSlider(x,y,w,option));
            y += 24;
        }
        int half = (w-4)/2;
        addRenderableWidget(Button.builder(Component.literal("Reset defaults"), b -> {
            for (CloudOption option : CloudOption.values()) draft.put(option, option.initial);
            rebuildWidgets();
        }).bounds(x,y,half,20).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(x+half+4,y,half,20).build());
    }

    @Override public void onClose() {
        for (CloudOption option : CloudOption.values()) option.current = draft.get(option);
        try { CloudOption.save(); }
        catch (IOException ex) {
            org.slf4j.LoggerFactory.getLogger("Immersive Clouds").warn("Cloud settings applied but could not be saved", ex);
        }
        minecraft.gui.setScreen(parent);
    }

    private final class OptionSlider extends AbstractSliderButton {
        private final CloudOption option;
        OptionSlider(int x,int y,int width,CloudOption option) {
            super(x,y,width,20,Component.empty(),(draft.get(option)-option.min)/(double)(option.max-option.min));
            this.option = option;
            updateMessage();
        }
        @Override protected void applyValue() {
            int steps = (option.max-option.min)/option.step;
            draft.put(option,option.min+(int)Math.round(value*steps)*option.step);
        }
        @Override protected void updateMessage() {
            int amount = draft.get(option);
            setMessage(Component.literal(option.label + ": " + (option == CloudOption.HEIGHT && amount>0 ? "+" : "") + amount + option.unit));
        }
    }
}
