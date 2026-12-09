package dev.mekenthalpy.tests;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.elemental.EnthalpyElementals;
import dev.mekenthalpy.item.innovation.InnovationItems;
import java.util.List;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.TileEntityEnergyCube;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class FieldEquipmentTest {
    private static final List<ArmorItem.Type> TYPES = List.of(ArmorItem.Type.HELMET, ArmorItem.Type.CHESTPLATE,
            ArmorItem.Type.LEGGINGS, ArmorItem.Type.BOOTS);

    @GameTest(template = "phase2", batch = "fieldEquipment")
    public static void apiaryArmorBlocksRealBeeStingsAndWears(GameTestHelper test) {
        var level = test.getLevel();
        var player = combatReadyPlayer(test);
        try {
            equip(test, player, "beekeeper");
            player.doTick();
            var bee = test.spawn(EntityType.BEE, new BlockPos(1, 1, 1));
            float health = player.getHealth();
            boolean stung = bee.doHurtTarget(player);
            int wear = totalWear(player);
            test.assertTrue(stung && player.getHealth() == health && !player.hasEffect(MobEffects.POISON) && wear > 0,
                    "A real bee must expend its sting without costing health or applying venom. Stung=" + stung
                            + ", health=" + player.getHealth() + ", poison=" + player.hasEffect(MobEffects.POISON) + ", wear=" + wear);
            player.invulnerableTime = 0;
            player.hurt(level.damageSources().cactus(), 4);
            test.assertTrue(player.getHealth() == health && totalWear(player) > wear,
                    "Cactus damage must also wear the full suit without reaching health");
            player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            player.invulnerableTime = 0;
            player.hurt(level.damageSources().sweetBerryBush(), 4);
            test.assertTrue(player.getHealth() < health && player.getHealth() > health - 2,
                    "An incomplete suit must still reduce thorn damage while admitting a fraction");
            test.succeed();
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
    }

    @GameTest(template = "phase2", batch = "fieldEquipment")
    public static void environmentalArmorProtectsOnlyItsHazardsAndDivingAddsNativeAttributes(GameTestHelper test) {
        var level = test.getLevel();
        var player = combatReadyPlayer(test);
        try {
            equip(test, player, "hazmat");
            player.doTick();
            float health = player.getHealth();
            double oxygen = player.getAttributeValue(Attributes.OXYGEN_BONUS);
            double fallDistance = player.getAttributeValue(Attributes.SAFE_FALL_DISTANCE);
            test.assertTrue(near(oxygen, 2) && near(fallDistance, 9),
                    "Normal equipment updates must apply head and feet modifiers: " + oxygen + ", " + fallDistance);
            player.causeFallDamage(8, 1, level.damageSources().fall());
            test.assertTrue(player.getHealth() == health, "An eight-block fall must be cushioned");
            var damage = level.damageSources();
            for (var source : List.of(damage.inFire(), damage.freeze(), damage.lightningBolt())) {
                player.invulnerableTime = 0;
                player.hurt(source, 4);
            }
            test.assertTrue(player.getHealth() == health && totalWear(player) >= 3,
                    "Heat, cold and lightning must be mitigated and wear the equipment");
            int wear = totalWear(player);
            for (var effect : List.of(MobEffects.POISON, MobEffects.WITHER, EnthalpyElementals.CHILLED, EnthalpyElementals.SHOCKED)) {
                test.assertTrue(!player.addEffect(new MobEffectInstance(effect, 100)) && !player.hasEffect(effect),
                        "The full suit must reject a tagged effect " + effect);
            }
            test.assertTrue(totalWear(player) == wear + 4
                            && player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 100)),
                    "Rejected effects each wear one piece, while unrelated effects are applied normally");
            player.invulnerableTime = 0;
            player.hurt(damage.generic(), 4);
            test.assertTrue(player.getHealth() < health, "Ordinary damage must still apply");
            equip(test, player, "diving");
            player.doTick();
            test.assertTrue(near(player.getAttributeValue(Attributes.OXYGEN_BONUS), 4)
                            && near(player.getAttributeValue(NeoForgeMod.SWIM_SPEED), 2)
                            && near(player.getAttributeValue(Attributes.SUBMERGED_MINING_SPEED), 1)
                            && near(player.getAttributeValue(Attributes.SAFE_FALL_DISTANCE), 3),
                    "The actual player must gain air, swimming and submerged mining modifiers only while the suit is equipped");
            player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            player.doTick();
            test.assertTrue(near(player.getAttributeValue(Attributes.OXYGEN_BONUS), 0)
                            && near(player.getAttributeValue(NeoForgeMod.SWIM_SPEED), 2),
                    "Removing the helmet must clear only its air bonus");
            test.succeed();
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
    }

    @GameTest(template = "phase2", batch = "fieldEquipment")
    public static void capacitatoStoresConservedEnergyThroughBothNativeCubeSlots(GameTestHelper test) {
        var level = test.getLevel();
        var pos = new BlockPos(1, 1, 1);
        test.setBlock(pos, MekanismBlocks.BASIC_ENERGY_CUBE.get());
        TileEntityEnergyCube cube = test.getBlockEntity(pos);
        var storage = cube.getEnergyContainer();
        var dischargeSlot = cube.getInventorySlots(null).getFirst();
        var chargeSlot = cube.getInventorySlots(null).get(1);
        var potato = InnovationItems.CAPACITATO.toStack();
        var energy = potato.getCapability(Capabilities.EnergyStorage.ITEM);
        assertRecipe(test, "capacitato");
        test.assertTrue(energy.getMaxEnergyStored() == 100_000 && energy.receiveEnergy(1_000, true) == 40
                        && energy.getEnergyStored() == 0,
                "The passive store must simulate its own input rate without adding charge");
        storage.setEnergy(200);
        chargeSlot.setStack(potato);
        test.runAfterDelay(5, () -> {
            var charged = InnovationEquipmentTest.reload(test, chargeSlot.getStack());
            var restored = charged.getCapability(Capabilities.EnergyStorage.ITEM);
            test.assertTrue(restored.getEnergyStored() == 80 && restored.extractEnergy(1_000, true) == 40
                            && restored.getEnergyStored() == 80 && storage.getEnergy() == 0,
                    "The cube must charge 80 FE from 200 J and save them on the stack without changing on simulation");
            var player = InnovationEquipmentTest.player(test);
            try {
                var tablet = MekanismItems.ENERGY_TABLET.asStack();
                player.setItemInHand(InteractionHand.MAIN_HAND, tablet);
                charged.inventoryTick(level, player, 4, false);
                test.assertTrue(restored.getEnergyStored() == 80 && InnovationEquipmentTest.energy(tablet) == 0,
                        "Carrying a charged Capacitato cannot recharge held tools");
            } finally {
                level.getServer().getPlayerList().remove(player);
            }
            chargeSlot.setEmpty();
            dischargeSlot.setStack(charged);
            test.runAfterDelay(5, () -> {
                test.assertTrue(storage.getEnergy() == 200 && InnovationEquipmentTest.energy(dischargeSlot.getStack()) == 0,
                        "The native discharge slot must return all and only the original 200 J");
                test.succeed();
            });
        });
    }

    private static void equip(GameTestHelper test, Player player, String suit) {
        var fabric = assertRecipe(test, suit + "_fabric");
        for (var type : TYPES) {
            var stack = assertRecipe(test, suit + "_" + type.getName());
            test.assertTrue(stack.isDamageableItem() && stack.getItem().isValidRepairItem(stack, fabric),
                    "Each piece must be durable and repairable with its own material");
            player.setItemSlot(type.getSlot(), stack);
        }
    }

    private static ServerPlayer combatReadyPlayer(GameTestHelper test) {
        var player = InnovationEquipmentTest.player(test);
        // Embedded players still need to clear the vanilla post-login damage grace period.
        for (int tick = 0; tick < 61; tick++) {
            player.tick();
        }
        return player;
    }

    private static ItemStack assertRecipe(GameTestHelper test, String name) {
        var recipe = test.getLevel().getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "field_equipment/" + name));
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, name));
        test.assertTrue(recipe.isPresent() && recipe.get().value().getResultItem(test.getLevel().registryAccess()).is(item),
                "The survival recipe must resolve to " + name);
        return new ItemStack(item);
    }

    private static int totalWear(Player player) {
        return TYPES.stream().mapToInt(type -> player.getItemBySlot(type.getSlot()).getDamageValue()).sum();
    }

    private static boolean near(double actual, double expected) {
        return Math.abs(actual - expected) < 0.0001;
    }
}
