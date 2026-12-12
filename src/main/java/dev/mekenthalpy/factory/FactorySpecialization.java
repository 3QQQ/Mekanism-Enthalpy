package dev.mekenthalpy.factory;

import dev.mekenthalpy.factory.RedstoneFactoryBlock.Process;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Variant;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.fluids.FluidStack;

/** These single-slot augments are only accepted by matching factories in the CoFH augment panel. */
public enum FactorySpecialization {
    WASH("wash_water_recovery_augment", Process.WET_SIEVING),
    HEAT("heat_recovery_augment", Process.MELTING),
    METER("metered_infusion_augment", Process.BOTTLING),
    SLAG("slag_sorting_augment", Process.INDUCTION),
    SEED("seed_recovery_augment", Process.INSOLATING);

    private static final TagKey<Item> SLAGS = TagKey.create(Registries.ITEM, ResourceLocation.parse("mekenthalpy:sortable_slag"));
    private static final TagKey<Item> SEEDS = TagKey.create(Registries.ITEM, ResourceLocation.parse("mekenthalpy:recoverable_seeds"));
    private final String name;
    private final Process process;

    FactorySpecialization(String name, Process process) {
        this.name = name;
        this.process = process;
    }

    public String itemName() { return name; }
    public Item createItem() { return new Augment(this); }
    public boolean supports(Variant variant) { return process == variant.process(); }

    public static FactorySpecialization type(ItemStack stack) {
        return stack.getItem() instanceof Augment augment ? augment.effect : null;
    }

    public static boolean recoverSeed(ItemStack feed) {
        return !feed.isEmpty() && !feed.hasTag() && !feed.isDamageableItem() && feed.is(SEEDS);
    }

    public static float slagChance(ItemStack output, float chance) {
        return chance > 0 && chance < 1 && output.is(SLAGS) ? Math.min(1, chance + 0.25F) : chance;
    }

    public static int meteredWater(FluidStack liquid, ItemStack result, int dose) {
        // The 1.21 recipe treats four dirt at a time. Here Thermal treats one. Never discount bottled fluids.
        return result.is(Items.MUD) && liquid.getFluid().is(net.minecraft.tags.FluidTags.WATER) && !liquid.hasTag()
                ? Math.min(dose, Math.max(150, (int) ((dose * 4L + 4) / 5))) : dose;
    }

    public static boolean supportsCycle(Variant variant) {
        return switch (variant.process()) {
            case INSOLATING, CENTRIFUGING, PYROLYZING, PRESSING, CRYSTALLIZING, BOTTLING -> true;
            default -> false;
        };
    }

    public static boolean supportsOverflow(Variant variant) {
        return switch (variant.process()) {
            case REFINING, CENTRIFUGING, PYROLYZING, INDUCTION, PULVERIZING -> true;
            default -> false;
        };
    }

    private static final class Augment extends Item {
        private final FactorySpecialization effect;

        private Augment(FactorySpecialization effect) {
            super(new Properties());
            this.effect = effect;
        }

        @Override
        public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("tooltip.mekenthalpy." + effect.name).withStyle(ChatFormatting.GRAY));
        }
    }
}
