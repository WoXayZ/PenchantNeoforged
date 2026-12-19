package archives.tater.penchant.client.gui.widget;

import archives.tater.penchant.Penchant;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * Search field drawn with the table's search sprites. Right click clears the text.
 * 1.20.1 has no sprite atlas blit, so the textures are drawn with {@link GuiGraphics#blit}.
 */
public class SearchBox extends EditBox {
    private static final ResourceLocation TEXTURE = Penchant.id("textures/gui/sprites/container/enchanting_table/search.png");
    private static final ResourceLocation TEXTURE_HIGHLIGHTED = Penchant.id("textures/gui/sprites/container/enchanting_table/search_highlighted.png");
    private static final int TEXTURE_WIDTH = 122;
    private static final int TEXTURE_HEIGHT = 12;

    public SearchBox(Font font, int x, int y, int width, int height, Component hint) {
        super(font, x, y, width, height, hint);
        setBordered(false);
        setMaxLength(48);
        setTextColor(0xFFE0E0E0);
        setHint(hint);
    }

    @Override
    public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.blit(isFocused() || isHovered() ? TEXTURE_HIGHLIGHTED : TEXTURE, getX(), getY(), getWidth(), getHeight(), 0.0F, 0.0F, TEXTURE_WIDTH, TEXTURE_HEIGHT, TEXTURE_WIDTH, TEXTURE_HEIGHT);
        graphics.pose().pushPose();
        graphics.pose().translate(4.0F, 2.0F, 0.0F);
        super.renderWidget(graphics, mouseX, mouseY, partialTick);
        graphics.pose().popPose();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 1 && isMouseOver(mouseX, mouseY)) {
            setValue("");
            setFocused(true);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
