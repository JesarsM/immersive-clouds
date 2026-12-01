package clouds.smoke.mixin;

import clouds.smoke.CloudSettingsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.layouts.*;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(OptionsScreen.class)
abstract class CloudOptionsMenu {
    @ModifyArg(method="init", at=@At(value="INVOKE", target="Lnet/minecraft/client/gui/layouts/HeaderAndFooterLayout;addToFooter(Lnet/minecraft/client/gui/layouts/LayoutElement;)Lnet/minecraft/client/gui/layouts/LayoutElement;"), index=0)
    private LayoutElement addCloudSettings(LayoutElement done) {
        LinearLayout row = LinearLayout.horizontal().spacing(4);
        row.addChild(Button.builder(Component.literal("Immersive Clouds"), b ->
            Minecraft.getInstance().gui.setScreen(new CloudSettingsScreen((OptionsScreen)(Object)this))).width(150).build());
        if (done instanceof Button button) button.setWidth(150);
        row.addChild(done);
        return row;
    }
}
