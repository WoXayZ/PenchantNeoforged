package archives.tater.penchant.client.gui.screen;

import archives.tater.penchant.Penchant;
import archives.tater.penchant.client.gui.ScrollbarComponent;
import archives.tater.penchant.client.gui.widget.EnchantmentSlotWidget;
import archives.tater.penchant.client.gui.widget.SearchBox;
import archives.tater.penchant.menu.PenchantmentMenu;
import archives.tater.penchant.util.PenchantmentHelper;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CyclingSlotBackground;
import net.minecraft.client.model.BookModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static java.util.Objects.requireNonNull;
import static net.minecraft.util.Mth.clamp;
import static net.minecraft.util.Mth.lerp;

public class PenchantmentScreen extends AbstractContainerScreen<PenchantmentMenu> {
    private static final ResourceLocation TEXTURE = Penchant.id("textures/gui/container/enchanting_table.png");
    private static final ResourceLocation BOOK_TEXTURE = new ResourceLocation("textures/entity/enchanting_table_book.png");
    private static final ResourceLocation SCROLLER_TEXTURE = Penchant.id("textures/gui/sprites/container/enchanting_table/scroller.png");
    private static final ResourceLocation BOOK_ICON = Penchant.id("textures/gui/sprites/container/enchanting_table/book.png");
    private static final ResourceLocation GRINDSTONE_ICON = Penchant.id("textures/gui/sprites/container/enchanting_table/grindstone.png");
    private static final ResourceLocation LAPIS_SLOT = new ResourceLocation("item/empty_slot_lapis_lazuli");
    private static final ResourceLocation BOOK_SLOT = Penchant.id("item/empty_slot_book");
    private static final List<ResourceLocation> INGREDIENT_SLOT_TEXTURES = List.of(LAPIS_SLOT, BOOK_SLOT);
    private static final List<ResourceLocation> INGREDIENT_SLOT_TEXTURES_NO_DISENCHANT = List.of(LAPIS_SLOT);
    private static final int INFO_ICON_SIZE = 8;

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
            SCROLLER_TEXTURE, 6, 19, 60, EnchantmentSlotWidget.WIDTH + 1, 60, this::rebuildEnchantmentButtons
    );
    private final CyclingSlotBackground secondSlotBackground = new CyclingSlotBackground(1);
    private final RandomSource random = RandomSource.create();
    private final List<EnchantmentSlotWidget> enchantmentButtons = new ArrayList<>();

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

    public PenchantmentScreen(PenchantmentMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 206;
        imageHeight = 177;
        inventoryLabelX = 23;
        inventoryLabelY = imageHeight - 94;
        menu.setSlotChangeListener(this::rebuildEnchantmentButtons);
    }

    @Override
    protected void init() {
        super.init();
        // minecraft is assigned by Screen.init(Minecraft, ...) before this method runs. It is still null in the constructor.
        lastExperienceLevel = minecraft.player == null ? 0 : minecraft.player.experienceLevel;
        bookModel = new BookModel(minecraft.getEntityModels().bakeLayer(ModelLayers.BOOK));
        addSearchBox();
        rebuildEnchantmentButtons();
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
            else rebuildEnchantmentButtons();
        } finally {
            rebuildingSearch = false;
        }
        if (searchBox != null && focused) {
            setFocused(searchBox);
            searchBox.setCursorPosition(Math.min(cursor, searchBox.getValue().length()));
        }
    }

    private List<Enchantment> visibleEnchantments() {
        var displayed = menu.getDisplayedEnchantments();
        var needle = query.trim().toLowerCase(Locale.ROOT);
        if (needle.isEmpty()) return displayed;
        return displayed.stream().filter(enchantment -> matches(enchantment, needle)).toList();
    }

    private static boolean matches(Enchantment enchantment, String needle) {
        if (Component.translatable(enchantment.getDescriptionId()).getString().toLowerCase(Locale.ROOT).contains(needle)) return true;
        var id = BuiltInRegistries.ENCHANTMENT.getKey(enchantment);
        return id != null && id.toString().contains(needle);
    }

    private void rebuildEnchantmentButtons() {
        enchantmentButtons.forEach(this::removeWidget);
        enchantmentButtons.clear();

        List<Enchantment> displayed = visibleEnchantments();
        ItemStack stack = menu.getEnchantingStack();
        scrollbar.update(leftPos + 192, topPos + LIST_Y, leftPos + 60, topPos + LIST_Y, displayed.size() - 5);

        if (!menu.isEnchanting() && !menu.isDisenchanting()) return;

        boolean creative = requireNonNull(minecraft.player).getAbilities().instabuild;
        boolean disenchanting = menu.isDisenchanting();

        for (int i = 0; i < 5; i++) {
            int index = scrollbar.getPosition() + i;
            if (index >= displayed.size()) break;
            Enchantment enchantment = displayed.get(index);

            EnchantmentSlotWidget button;
            if (disenchanting) {
                button = new EnchantmentSlotWidget(
                        leftPos + 60, topPos + LIST_Y + i * EnchantmentSlotWidget.HEIGHT,
                        enchantment,
                        getIncompatible(stack, enchantment),
                        true,
                        creative || PenchantmentHelper.getBookRequirement(enchantment) <= menu.getBookCount(),
                        () -> menu.clientSelect(enchantment)
                );
            } else {
                boolean hasLapis = creative || PenchantmentMenu.isEnchantingIngredient(menu.getIngredientStack());
                button = new EnchantmentSlotWidget(
                        leftPos + 60, topPos + LIST_Y + i * EnchantmentSlotWidget.HEIGHT,
                        enchantment,
                        getIncompatible(stack, enchantment),
                        PenchantmentHelper.canEnchant(stack, enchantment),
                        PenchantmentHelper.hasEnchantment(stack, enchantment),
                        hasLapis,
                        creative || PenchantmentHelper.getBookRequirement(enchantment) <= menu.getBookCount(),
                        creative || PenchantmentHelper.getXpLevelCost(enchantment) <= menu.getPlayerXp(),
                        creative || menu.isAvailable(enchantment),
                        () -> menu.clientSelect(enchantment)
                );
            }
            enchantmentButtons.add(button);
            addRenderableWidget(button);
        }
    }

    private List<Enchantment> getIncompatible(ItemStack stack, Enchantment enchantment) {
        if (PenchantmentHelper.hasEnchantment(stack, enchantment)) return List.of();
        return PenchantmentHelper.getEnchantments(stack).keySet().stream()
                .filter(other -> !PenchantmentHelper.areCompatible(enchantment, other, stack))
                .toList();
    }

    @Override
    protected void containerTick() {
        if (minecraft.player != null && minecraft.player.experienceLevel != lastExperienceLevel) {
            lastExperienceLevel = minecraft.player.experienceLevel;
            rebuildEnchantmentButtons();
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
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        return scrollbar.mouseScrolled(mouseX, mouseY, delta) || super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight, 256, 256);
        renderBook(graphics, leftPos, topPos, partialTick);

        var font = Minecraft.getInstance().font;
        String bookCount = Integer.toString(menu.getBookCount());
        // Match 1.21.1: icons + status share the same muted gray (no green/red tint).
        String status = menu.hasDisenchanter() ? "✔" : "❌";
        int gap = font.width(" ");
        int thin = 2;
        int infoWidth = INFO_ICON_SIZE + thin + font.width(bookCount) + gap + INFO_ICON_SIZE + thin + font.width(status);
        int x = leftPos + 32 - infoWidth / 2;
        int y = topPos + 23;
        float gray = 0x60 / 255f;
        graphics.setColor(gray, gray, gray, 1f);
        graphics.blit(BOOK_ICON, x, y, 0, 0, INFO_ICON_SIZE, INFO_ICON_SIZE, INFO_ICON_SIZE, INFO_ICON_SIZE);
        x += INFO_ICON_SIZE + thin;
        graphics.setColor(1f, 1f, 1f, 1f);
        graphics.drawString(font, bookCount, x, y, 0xFF606060, false);
        x += font.width(bookCount) + gap;
        graphics.setColor(gray, gray, gray, 1f);
        graphics.blit(GRINDSTONE_ICON, x, y, 0, 0, INFO_ICON_SIZE, INFO_ICON_SIZE, INFO_ICON_SIZE, INFO_ICON_SIZE);
        x += INFO_ICON_SIZE + thin;
        graphics.setColor(1f, 1f, 1f, 1f);
        graphics.drawString(font, status, x, y, 0xFF606060, false);

        secondSlotBackground.render(menu, graphics, partialTick, leftPos, topPos);
        scrollbar.render(graphics);
    }

    private void renderBook(GuiGraphics guiGraphics, int x, int y, float partialTick) {
        float open = lerp(partialTick, oOpen, this.open);
        float flip = lerp(partialTick, oFlip, this.flip);
        PoseStack poseStack = guiGraphics.pose();
        poseStack.pushPose();
        poseStack.translate(x + 14 + 19, y + 19 + 16, 50.0F);
        float f2 = 1.0F - open;
        f2 = 1.0F - f2 * f2 * f2;
        f2 *= 90.0F / (flip + 90.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-90.0F - f2 * 20.0F));
        float f3 = lerp(partialTick, oFlip, this.flip);
        poseStack.translate(1.0F, (f3 + 0.25F) * 0.1F, 0.0F);
        float f4 = 1.0F - (f3 + 0.75F) * 0.1F;
        poseStack.scale(f4, f4, f4);
        float f5 = -(f3 + 0.2F) * 20.0F;
        poseStack.mulPose(Axis.XP.rotationDegrees(f5));
        poseStack.mulPose(Axis.YP.rotationDegrees(80.0F));
        requireNonNull(bookModel).setupAnim(0.0F, f3, Mth.clamp(open, 0.0F, 1.0F), 1.0F);
        var bufferSource = guiGraphics.bufferSource();
        bookModel.render(poseStack, bufferSource.getBuffer(RenderType.entitySolid(BOOK_TEXTURE)), 15728880, 0, 1f, 1f, 1f, 1f);
        bufferSource.endBatch();
        poseStack.popPose();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (hoveredSlot != null && !hoveredSlot.hasItem() && hoveredSlot.index <= 1) {
            graphics.renderTooltip(font, font.split(
                    hoveredSlot.index == 0
                            ? ENCHANTING_SLOT_TOOLTIP
                            : menu.canDisenchant() ? INGREDIENT_SLOT_DISENCHANT_TOOLTIP : INGREDIENT_SLOT_TOOLTIP,
                    TOOLTIP_WIDTH), mouseX, mouseY);
        }
    }

    public void tickBook() {
        ItemStack stack = menu.getEnchantingStack();
        if (!ItemStack.matches(stack, last)) {
            last = stack.copy();
            do {
                flipT += random.nextInt(4) - random.nextInt(4);
            } while (flip <= flipT + 1.0F && flip >= flipT - 1.0F);
        }
        oFlip = flip;
        oOpen = open;
        open = clamp(open + (!menu.getDisplayedEnchantments().isEmpty() ? 0.2F : -0.2F), 0.0F, 1.0F);
        float f = clamp((flipT - flip) * 0.4F, -0.2F, 0.2F);
        flipA += (f - flipA) * 0.9F;
        flip += flipA;
    }
}
