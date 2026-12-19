package archives.tater.penchant;

import archives.tater.penchant.client.BookshelfEnchantTooltip;
import archives.tater.penchant.client.FontUtils;
import archives.tater.penchant.client.KeyMappingExt;
import archives.tater.penchant.client.LevelUpNotifications;
import archives.tater.penchant.client.PenchantClientConfig;
import archives.tater.penchant.client.gui.screen.PenchantmentScreen;
import archives.tater.penchant.menu.PenchantmentMenu;
import archives.tater.penchant.component.EnchantmentProgress;
import archives.tater.penchant.enchantment.UnbreakableEffect;
import archives.tater.penchant.registry.PenchantComponents;
import archives.tater.penchant.registry.PenchantItemTags;
import archives.tater.penchant.util.PenchantmentHelper;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.InputConstants.Type;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.registries.ModifyClientRegistriesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import static archives.tater.penchant.util.PenchantUtil.containsIgnoreStyle;
import static net.minecraft.util.Util.makeDescriptionId;

@Mod(value = Penchant.MOD_ID, dist = Dist.CLIENT)
public class PenchantClient {
    public static final KeyMapping.Category PENCHANT_CATEGORY = new KeyMapping.Category(Penchant.id(Penchant.MOD_ID));

    public static final KeyMappingExt SHOW_PROGRESS_KEYBIND = new KeyMappingExt(
            makeDescriptionId("key", Penchant.id("show_progress")),
            Type.KEYBOARD,
            InputConstants.KEY_LCONTROL,
            PENCHANT_CATEGORY
    );

    private static final ThreadLocal<ItemStack> TOOLTIP_ITEM = new ThreadLocal<>();

    public static ItemStack getTooltipItem() {
        var item = TOOLTIP_ITEM.get();
        return item != null ? item : ItemStack.EMPTY;
    }

    public static void setTooltipItem(ItemStack stack) {
        TOOLTIP_ITEM.set(stack);
    }

    public static void clearTooltipItem() {
        TOOLTIP_ITEM.remove();
    }

    public PenchantClient(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, PenchantClientConfig.SPEC);

        modBus.addListener(this::onModifyClientRegistries);
        modBus.addListener(this::onRegisterKeyMappings);

        NeoForge.EVENT_BUS.addListener(this::onLoggingIn);
        NeoForge.EVENT_BUS.addListener(this::onLoggingOut);
        NeoForge.EVENT_BUS.addListener(this::onClientTick);
        // Runs last so the bars are placed against the finished tooltip, after mods such as Enchiridion
        // have restyled or reordered the enchantment lines.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, PenchantClient::onItemTooltip);
        NeoForge.EVENT_BUS.addListener(BookshelfEnchantTooltip::render);
    }

    private static void onItemTooltip(ItemTooltipEvent event) {
        var stack = event.getItemStack();
        addUnbreakableTooltip(event.getToolTip(), stack);

        if (!shouldShowProgress()) return;

        if (stack.has(DataComponents.STORED_ENCHANTMENTS) || stack.is(PenchantItemTags.MAX_LEVEL_ENCHANTMENTS)) return;

        var enchantments = stack.getEnchantments();
        if (enchantments.isEmpty()) return;
        var progress = stack.getOrDefault(PenchantComponents.ENCHANTMENT_PROGRESS, EnchantmentProgress.EMPTY);

        for (var iter = event.getToolTip().listIterator(); iter.hasNext();) {
            var line = iter.next();

            for (var entry : enchantments.entrySet()) {
                var enchantment = entry.getKey();
                if (!EnchantmentProgress.shouldShowTooltip(enchantment)) continue;
                if (!containsIgnoreStyle(line, enchantment.value().description())) continue;
                iter.add(getProgressTooltip(progress, enchantment, entry.getIntValue(), stack));
                break;
            }
        }
    }


    /** Vanilla only prints Unbreakable when the component is present; Penchant's Unbreaking V effect never sets it. */
    private static void addUnbreakableTooltip(java.util.List<Component> tooltip, ItemStack stack) {
        if (!UnbreakableEffect.isUnbreakable(stack)) return;
        var label = Component.translatable("item.unbreakable");
        for (var line : tooltip) {
            if (containsIgnoreStyle(line, label) || line.getString().equals(label.getString())) return;
        }
        tooltip.add(Math.min(1, tooltip.size()), label.copy().withStyle(ChatFormatting.BLUE));
    }

    private void onModifyClientRegistries(ModifyClientRegistriesEvent event) {
        MenuScreens.ScreenConstructor<PenchantmentMenu, PenchantmentScreen> constructor = PenchantmentScreen::new;
        Registry.register(event.getRegistry(ClientRegistries.MENU_SCREEN), Penchant.id("penchantment"), constructor);
    }

    private void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.registerCategory(PENCHANT_CATEGORY);
        event.register(SHOW_PROGRESS_KEYBIND);
    }

    private void onLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
        PenchantmentDefinition.buildCache(event.getPlayer().registryAccess());
        LevelUpNotifications.clear();
    }

    private void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        LevelUpNotifications.clear();
    }

    private void onClientTick(ClientTickEvent.Post event) {
        LevelUpNotifications.tick();
    }

    public static boolean shouldShowProgress() {
        return PenchantClientConfig.ALWAYS_SHOW_TOOLTIP_PROGRESS.get() || SHOW_PROGRESS_KEYBIND.isDownAnywhere();
    }

    public static boolean shouldShowKeyHint() {
        return !shouldShowProgress() && PenchantClientConfig.SHOW_TOOLTIP_KEY_HINT.get();
    }

    public static int getBarWidth() {
        return PenchantClientConfig.BAR_WIDTH.get();
    }

    public static Component getProgressKeyHint() {
        return Component.translatable("penchant.tooltip.progress.key", Component.keybind(SHOW_PROGRESS_KEYBIND.getName()))
                .withStyle(ChatFormatting.DARK_GRAY);
    }

    public static Component getProgressTooltip(EnchantmentProgress progress, Holder<Enchantment> enchantment, int level, DataComponentGetter components) {
        if (level >= PenchantmentHelper.getMaxLevel(enchantment))
            return Component.literal("  ")
                    .append(FontUtils.getBar(getBarWidth(), getBarWidth()))
                    .append(" ")
                    .append(Component.translatable("penchant.tooltip.progress.max"))
                    .withStyle(ChatFormatting.LIGHT_PURPLE);

        var maxProgress = EnchantmentProgress.getMaxProgress(enchantment, level, components);
        var storedProgress = Math.clamp(progress.getProgress(enchantment), 0, Math.max(maxProgress, 0));
        int filled = maxProgress <= 0 ? 0 : (int) ((long) getBarWidth() * storedProgress / maxProgress);

        return Component.literal("  ")
                .append(FontUtils.getBar(getBarWidth(), filled))
                .append(" ")
                .append(Component.translatable("penchant.tooltip.progress",
                        Component.literal(Integer.toString(storedProgress)).withStyle(ChatFormatting.LIGHT_PURPLE),
                        maxProgress
                ).withStyle(ChatFormatting.DARK_GRAY))
                ;
    }
}
