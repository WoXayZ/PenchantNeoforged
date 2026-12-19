package archives.tater.penchant.client.gui.screen;

import archives.tater.penchant.Penchant;
import archives.tater.penchant.client.gui.ScrollbarComponent;
import archives.tater.penchant.client.gui.widget.EnchantmentSlotWidget;
import archives.tater.penchant.client.gui.widget.SearchBox;
import archives.tater.penchant.menu.PenchantmentMenu;
import archives.tater.penchant.util.PenchantmentHelper;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CyclingSlotBackground;
import net.minecraft.client.model.BookModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import com.mojang.datafixers.util.Either;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;

import java.util.List;
import java.util.Locale;

import static java.util.Objects.requireNonNull;
import static net.minecraft.util.Mth.clamp;
import static net.minecraft.util.Mth.lerp;

public class PenchantmentScreen extends AbstractContainerScreen<PenchantmentMenu> {
    private static final ResourceLocation TEXTURE = Penchant.id("textures/gui/container/enchanting_table.png");
    private static final ResourceLocation BOOK_TEXTURE = ResourceLocation.withDefaultNamespace("textures/entity/enchanting_table_book.png");
    private static final ResourceLocation SCROLLLER_TEXTURE = Penchant.id("container/enchanting_table/scroller");
    private static final ResourceLocation BOOK_ICON_TEXTURE = Penchant.id("container/enchanting_table/book");
    private static final ResourceLocation GRINDSTONE_ICON_TEXTURE = Penchant.id("container/enchanting_table/grindstone");
    private static final int INFO_ICON_SIZE = 9;
    public static final ResourceLocation LAPIS_LAZULI_SLOT_TEXTURE = ResourceLocation.withDefaultNamespace("container/slot/lapis_lazuli");
    public static final ResourceLocation BOOK_SLOT_TEXTURE = Penchant.id("container/slot/book");
    private static final List<ResourceLocation> INGREDIENT_SLOT_TEXTURES = List.of(
            LAPIS_LAZULI_SLOT_TEXTURE,
            BOOK_SLOT_TEXTURE
    );
    private static final List<ResourceLocation> INGREDIENT_SLOT_TEXTURES_NO_DISENCHANT = List.of(
            LAPIS_LAZULI_SLOT_TEXTURE
    );
    private static final Component ENCHANTING_SLOT_TOOLTIP = Component.translatable("container.penchant.enchant.slot.enchant");
    private static final Component INGREDIENT_SLOT_TOOLTIP = Component.translatable("container.penchant.enchant.slot.ingredient");
    private static final Component INGREDIENT_SLOT_DISENCHANT_TOOLTIP = Component.translatable("container.penchant.enchant.slot.ingredient.disenchant");
    private static final int TOOLTIP_WIDTH = 115;
    private static final int SEARCH_X = 60;
    private static final int SEARCH_Y = 7;
    private static final int SEARCH_WIDTH = EnchantmentSlotWidget.WIDTH + 1 + 6;
    private static final int SEARCH_HEIGHT = 12;
    private static final int LIST_Y = 19;

    private final ScrollbarComponent scrollbar = new ScrollbarComponent(
            SCROLLLER_TEXTURE,
            6,
            19,
            60,
            EnchantmentSlotWidget.WIDTH + 1,
            60,
            this::rebuildWidgets
    );

    private final CyclingSlotBackground secondSlotBackground = new CyclingSlotBackground(1);

    private final RandomSource random = RandomSource.create();
    private @Nullable BookModel bookModel;
    private @Nullable SearchBox searchBox;
    private String query = "";
    private boolean rebuildingSearch;

    public float flip;
    public float oFlip;
    public float flipT;
    public float flipA;
    public float open;
    public float oOpen;
    private ItemStack last = ItemStack.EMPTY;
    private int lastExperienceLevel;

    public PenchantmentScreen(PenchantmentMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        imageWidth = 206;
        imageHeight = 177;
        inventoryLabelX = 23;
        inventoryLabelY = imageHeight - 94;
        menu.setSlotChangeListener(this::rebuildWidgets);
    }

    @Override
    protected void init() {
        super.init();
        // minecraft is assigned by Screen.init(Minecraft, ...) before this method runs. It is still null in the constructor.
        lastExperienceLevel = minecraft.player == null ? 0 : minecraft.player.experienceLevel;
        bookModel = new BookModel(minecraft.getEntityModels().bakeLayer(ModelLayers.BOOK));
        addSearchBox();
        var displayedEnchantments = visibleEnchantments();
        var stack = menu.getEnchantingStack();
        scrollbar.update(
                leftPos + 192,
                topPos + LIST_Y,
                leftPos + 60,
                topPos + LIST_Y,
                displayedEnchantments.size() - 4
        );

        var creative = requireNonNull(minecraft.player).isCreative();
        if (!menu.isEnchanting() && !menu.isDisenchanting()) return;
        var registries = minecraft.level.registryAccess();
        var disenchanting = menu.isDisenchanting();
        for (var i = 0; i < 5; i++) {
            var index = scrollbar.getPosition() + i;
            if (index >= displayedEnchantments.size()) break;
            var enchantment = displayedEnchantments.get(index);
            if (disenchanting)
                addRenderableWidget(new EnchantmentSlotWidget(
                        leftPos + 60,
                        topPos + LIST_Y + i * EnchantmentSlotWidget.HEIGHT,
                        enchantment,
                        getIncompatible(menu.getIngredientStack(), enchantment, registries),
                        !PenchantmentHelper.hasEnchantment(menu.getIngredientStack(), enchantment),
                        creative || PenchantmentHelper.getBookRequirement(enchantment) <= menu.getBookCount()
                ));
            else
                addRenderableWidget(new EnchantmentSlotWidget(
                        leftPos + 60,
                        topPos + LIST_Y + i * EnchantmentSlotWidget.HEIGHT,
                        enchantment,
                        getIncompatible(stack, enchantment, registries),
                        PenchantmentHelper.canEnchant(stack, enchantment, registries),
                        PenchantmentHelper.hasEnchantment(stack, enchantment),
                        creative || !menu.getIngredientStack().isEmpty(),
                        creative || PenchantmentHelper.getBookRequirement(enchantment) <= menu.getBookCount(),
                        creative || PenchantmentHelper.getXpLevelCost(enchantment) <= menu.getPlayerXp(),
                        creative || menu.isAvailable(enchantment)
                ));
        }
    }

    private void addSearchBox() {
        if (searchBox == null) {
            searchBox = new SearchBox(font, leftPos + SEARCH_X, topPos + SEARCH_Y, SEARCH_WIDTH, SEARCH_HEIGHT, Component.translatable("screen.penchant.search"));
            searchBox.setValue(query);
            searchBox.setResponder(this::onSearch);
        } else {
            searchBox.setX(leftPos + SEARCH_X);
            searchBox.setY(topPos + SEARCH_Y);
        }
        addRenderableWidget(searchBox);
    }

    private void onSearch(String text) {
        if (rebuildingSearch || text.equals(query)) return;
        query = text;
        int cursor = searchBox.getCursorPosition();
        boolean focused = searchBox.isFocused();
        rebuildingSearch = true;
        try {
            if (scrollbar.getPosition() != 0) scrollbar.setPosition(0);
            else rebuildWidgets();
        } finally {
            rebuildingSearch = false;
        }
        if (searchBox != null && focused) {
            setFocused(searchBox);
            searchBox.setCursorPosition(Math.min(cursor, searchBox.getValue().length()));
        }
    }

    private List<Holder<Enchantment>> visibleEnchantments() {
        var displayed = menu.getDisplayedEnchantments();
        var needle = query.trim().toLowerCase(Locale.ROOT);
        if (needle.isEmpty()) return displayed;
        return displayed.stream().filter(enchantment -> matches(enchantment, needle)).toList();
    }

    private static boolean matches(Holder<Enchantment> enchantment, String needle) {
        if (enchantment.value().description().getString().toLowerCase(Locale.ROOT).contains(needle)) return true;
        return enchantment.unwrapKey().map(key -> key.location().toString().contains(needle)).orElse(false);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (searchBox != null && searchBox.isFocused()) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                if (!searchBox.getValue().isEmpty()) {
                    searchBox.setValue("");
                    return true;
                }
                searchBox.setFocused(false);
            } else {
                searchBox.keyPressed(keyCode, scanCode, modifiers);
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (searchBox != null && (searchBox.isFocused() || getFocused() == searchBox))
            return searchBox.charTyped(codePoint, modifiers);
        return super.charTyped(codePoint, modifiers);
    }

    private List<Holder<Enchantment>> getIncompatible(ItemStack stack, Holder<Enchantment> enchantment, HolderLookup.Provider registries) {
        if (PenchantmentHelper.hasEnchantment(stack, enchantment)) return List.of();
        return PenchantmentHelper.getEnchantments(stack).keySet().stream()
                .filter(other -> !PenchantmentHelper.areCompatible(enchantment, other, stack, registries))
                .toList();
    }

    @Override
    public void containerTick() {
        super.containerTick();
        if (minecraft.player != null && minecraft.player.experienceLevel != lastExperienceLevel) {
            lastExperienceLevel = minecraft.player.experienceLevel;
            rebuildWidgets();
        }
        secondSlotBackground.tick(menu.canDisenchant() ? INGREDIENT_SLOT_TEXTURES : INGREDIENT_SLOT_TEXTURES_NO_DISENCHANT);
        tickBook();
    }

    @Override
    protected void rebuildWidgets() {
        boolean focused = searchBox != null && searchBox.isFocused();
        int cursor = searchBox == null ? 0 : searchBox.getCursorPosition();
        super.rebuildWidgets();
        if (searchBox != null && focused) {
            setFocused(searchBox);
            searchBox.setCursorPosition(Math.min(cursor, searchBox.getValue().length()));
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (searchBox != null && searchBox.mouseClicked(mouseX, mouseY, button)) {
            setFocused(searchBox);
            return true;
        }
        return scrollbar.mouseClicked(mouseX, mouseY, button) || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return scrollbar.mouseDragged(mouseX, mouseY, button) || super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        scrollbar.mouseReleased();
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return scrollbar.mouseScrolled(mouseX, mouseY, scrollY) || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, x, y, 0.0F, 0.0F, imageWidth, imageHeight, 256, 256);
        renderBook(graphics, x, y);
        renderInfoBar(graphics);

        secondSlotBackground.render(menu, graphics, partialTick, leftPos, topPos);

        scrollbar.render(graphics);
    }

    private void renderBook(GuiGraphics guiGraphics, int x, int y) {
        var partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        var open = lerp(partialTick, oOpen, this.open);
        var flip = lerp(partialTick, oFlip, this.flip);
        var x0 = x + 14;
        var y0 = y + 30;
        var x1 = x0 + 38;
        var y1 = y0 + 31;
        guiGraphics.submitBookModelRenderState(requireNonNull(bookModel), BOOK_TEXTURE, 40.0F, open, flip, x0, y0, x1, y1);
    }

    private void renderInfoBar(GuiGraphics graphics) {
        var font = Minecraft.getInstance().font;
        var count = Integer.toString(menu.getBookCount());
        var status = menu.hasDisenchanter() ? "✔" : "❌";
        var countWidth = font.width(count);
        var statusWidth = font.width(status);
        var totalWidth = INFO_ICON_SIZE + 2 + countWidth + 4 + INFO_ICON_SIZE + 2 + statusWidth;
        var x = leftPos + 32 - totalWidth / 2;
        var y = topPos + 23;

        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, BOOK_ICON_TEXTURE, x, y, INFO_ICON_SIZE, INFO_ICON_SIZE);
        x += INFO_ICON_SIZE + 2;
        graphics.drawString(font, count, x, y + 1, 0xFF606060, false);
        x += countWidth + 4;
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, GRINDSTONE_ICON_TEXTURE, x, y, INFO_ICON_SIZE, INFO_ICON_SIZE);
        x += INFO_ICON_SIZE + 2;
        graphics.drawString(font, status, x, y + 1, 0xFF606060, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);
        if (hoveredSlot != null && !hoveredSlot.hasItem() && hoveredSlot.index <= 1) {
            var slotTooltip = hoveredSlot.index == 0
                    ? ENCHANTING_SLOT_TOOLTIP
                    : menu.canDisenchant()
                            ? INGREDIENT_SLOT_DISENCHANT_TOOLTIP
                            : INGREDIENT_SLOT_TOOLTIP;
            graphics.setComponentTooltipFromElementsForNextFrame(
                    font,
                    font.splitIgnoringLanguage(slotTooltip, TOOLTIP_WIDTH).stream().map(Either::<FormattedText, net.minecraft.world.inventory.tooltip.TooltipComponent>left).toList(),
                    mouseX,
                    mouseY,
                    ItemStack.EMPTY
            );
        }
    }

    public void tickBook() {
        var stack = menu.getEnchantingStack();
        if (!ItemStack.matches(stack, last)) {
            last = stack;
            do {
                flipT = flipT + (random.nextInt(4) - random.nextInt(4));
            } while (flip <= flipT + 1.0F && flip >= flipT - 1.0F);
        }

        oFlip = flip;
        oOpen = open;

        open = clamp(open + (!menu.getDisplayedEnchantments().isEmpty() ? 0.2F : -0.2F), 0.0F, 1.0F);
        var f = clamp((flipT - flip) * 0.4F, -0.2F, 0.2F);
        flipA = flipA + (f - flipA) * 0.9F;
        flip = flip + flipA;
    }
}
