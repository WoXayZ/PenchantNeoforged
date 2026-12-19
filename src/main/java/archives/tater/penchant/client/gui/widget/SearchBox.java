package archives.tater.penchant.client.gui.widget;

import archives.tater.penchant.Penchant;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Search field drawn with the table's search sprites. Right click clears the text.
 */
public class SearchBox extends EditBox {
    private static final Identifier TEXTURE = Penchant.id("container/enchanting_table/search");
    private static final Identifier TEXTURE_HIGHLIGHTED = Penchant.id("container/enchanting_table/search_highlighted");

    public SearchBox(Font font, int x, int y, int width, int height, Component hint) {
        super(font, x, y, width, height, hint);
        setBordered(false);
        setMaxLength(48);
        setTextColor(0xFFE0E0E0);
        setHint(hint);
    }

    @Override
    public void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, isFocused() || isHovered() ? TEXTURE_HIGHLIGHTED : TEXTURE, getX(), getY(), getWidth(), getHeight());
        graphics.pose().pushMatrix();
        graphics.pose().translate(4.0F, 2.0F);
        super.extractWidgetRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.pose().popMatrix();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 1 && isMouseOver(event.x(), event.y())) {
            setValue("");
            setFocused(true);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }
}
