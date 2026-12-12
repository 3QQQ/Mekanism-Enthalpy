package dev.mekenthalpy.tests;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.integration.thermal.MachineParts;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import mekanism.api.Upgrade;
import mekanism.api.math.FloatingLong;
import mekanism.api.security.SecurityMode;
import mekanism.common.block.attribute.Attribute;
import mekanism.common.block.attribute.AttributeHasBounding;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.TileEntityBoundingBlock;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.UsernameCache;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AddonGeneratorRouteGameTest {
    private static final BlockPos POS = new BlockPos(1, 1, 1);
    private static final List<String> FAMILIES = List.of("wind", "lunar", "solar");
    private static final List<String> TIERS = List.of("elite", "ultimate", "overclocked", "quantum", "dense", "multiversal");

    private static boolean enabled() {
        return ModList.get().isLoaded("evolvedmekanism") && ModList.get().isLoaded("mekanismgenerators");
    }

    @GameTest(template = "empty", timeoutTicks = 150)
    public static void generatorInstallersKeepNativeStateAndBoundingBlocks(GameTestHelper test) throws ReflectiveOperationException {
        if (enabled()) {
            // The headless GameTest server has no profile cache. Supply one known name for MEK's security sync.
            UUID owner = UUID.randomUUID();
            var register = UsernameCache.class.getDeclaredMethod("setUsername", UUID.class, String.class);
            var unregister = UsernameCache.class.getDeclaredMethod("removeUsername", UUID.class);
            register.setAccessible(true);
            unregister.setAccessible(true);
            register.invoke(null, owner, "GeneratorQA");
            try {
                for (String family : FAMILIES) {
                    verifyInstallers(test, family, true, owner);
                    if (!family.equals("solar")) {
                        verifyInstallers(test, family, false, owner);
                    }
                }
            } finally {
                unregister.invoke(null, owner);
            }
            System.out.println("MKE_GEN_ROUTE_OK ordinary wind/lunar + max wind/lunar/solar, links and region reload");
        }
        test.succeed();
    }

    private static void verifyInstallers(GameTestHelper test, String family, boolean max, UUID owner) {
        var tile = place(test, id("advanced_" + family + "_generator"));
        var parts = MekComponentHostGameTest.install(test, tile, true).serializeNBT();
        tile.setFacing(Direction.EAST);
        tile.getSecurity().setOwnerUUID(owner);
        tile.getSecurity().setMode(SecurityMode.PRIVATE);
        tile.setCustomName(Component.literal("Generator " + family));
        tile.setControlType(RedstoneControl.HIGH);
        tile.getComponent().addUpgrades(Upgrade.MUFFLING, 1);
        var tablet = new ItemStack(MekanismItems.ENERGY_TABLET.get());
        tablet.setHoverName(Component.literal("Generator charge slot"));
        tile.getInventorySlots(null).get(0).setStack(tablet.copy());
        var links = positions(tile);
        test.assertTrue(links.size() == (family.equals("wind") ? 4 : 10), "Check the complete generator footprint");
        var originalLinks = links.stream().map(test.getLevel()::getBlockEntity).toList();
        if (family.equals("solar")) {
            reject(test, tile, ResourceLocation.parse("mekanism:elite_tier_installer"));
        }
        for (String tier : max ? List.of("multiversal") : TIERS) {
            var capacity = tile.getEnergyContainers(null).get(0);
            var charge = capacity.getMaxEnergy().subtract(1);
            capacity.setEnergy(charge);
            var installer = max ? id("max_tier_installer")
                    : ResourceLocation.fromNamespaceAndPath(TIERS.indexOf(tier) < 2 ? "mekanism" : "evolvedmekanism", tier + "_tier_installer");
            var target = id(tier + "_" + family + "_generator");
            var old = tile;
            tile = MekAddonComponentHostGameTest.upgrade(test, tile, installer, target);
            test.assertTrue(tile.getDirection() == Direction.EAST && tile.getControlType() == old.getControlType()
                            && Objects.equals(tile.getCustomName(), old.getCustomName()) && owner.equals(tile.getSecurity().getOwnerUUID())
                            && tile.getSecurity().getMode() == SecurityMode.PRIVATE && tile.getComponent().getUpgrades(Upgrade.MUFFLING) == 1,
                    "Keep direction, redstone, name, security and native upgrades on " + target);
            checkContents(test, tile, parts, charge, tablet);
            checkLinks(test, tile);
            test.assertTrue(originalLinks.equals(links.stream().map(test.getLevel()::getBlockEntity).toList()), "Keep the same linked tiles");
            if (tier.equals("multiversal")) {
                var restored = (TileEntityMekanism) CrossSmelterGameTest.readRegion(test, tile);
                checkContents(test, restored, parts, charge, tablet);
                test.assertTrue(owner.equals(restored.getSecurity().getOwnerUUID()) && restored.getSecurity().getMode() == SecurityMode.PRIVATE,
                        "The owner and security must survive a region reload");
                reject(test, tile, id("creative_tier_installer"));
            }
        }
        if (max) {
            test.getLevel().removeBlock(links.get(0), false);
        } else {
            test.getLevel().removeBlock(tile.getBlockPos(), false);
        }
        test.assertTrue(test.getLevel().isEmptyBlock(tile.getBlockPos()) && links.stream().allMatch(test.getLevel()::isEmptyBlock),
                "Breaking a link or the base still removes the whole generator");
    }

    private static void checkContents(GameTestHelper test, TileEntityMekanism tile, CompoundTag parts, FloatingLong charge, ItemStack tablet) {
        test.assertTrue(MachineParts.get(tile).serializeNBT().equals(parts)
                        && tile.getEnergyContainers(null).get(0).getEnergy().equals(charge)
                        && ItemStack.matches(tile.getInventorySlots(null).get(0).getStack(), tablet),
                "Retain Thermal parts, exact charge and tagged charge item on " + tile.getBlockState());
    }

    @GameTest(template = "empty", timeoutTicks = 150)
    public static void generatorWorkbenchKeepsChargeAndParts(GameTestHelper test) {
        if (enabled()) {
            for (String family : FAMILIES) {
                var start = switch (family) {
                    case "wind" -> ResourceLocation.parse("mekanismgenerators:wind_generator");
                    case "solar" -> ResourceLocation.parse("mekanismgenerators:advanced_solar_generator");
                    default -> id("basic_advanced_lunar_generator");
                };
                var tile = place(test, start);
                var parts = MekComponentHostGameTest.install(test, tile, true).serializeNBT();
                for (String tier : List.of("advanced", "elite", "ultimate", "overclocked", "quantum", "dense", "multiversal")) {
                    var energy = tile.getEnergyContainers(null).get(0);
                    var charge = energy.getMaxEnergy().subtract(1);
                    energy.setEnergy(charge);
                    var tablet = new ItemStack(MekanismItems.ENERGY_TABLET.get());
                    tablet.setHoverName(Component.literal("In transit"));
                    tile.getInventorySlots(null).get(0).setStack(tablet.copy());
                    var donor = MekCarriedPartsGameTest.harvest(test, tile);
                    tile = MekCarriedPartsGameTest.craftAndPlace(test, tile, donor,
                            "evolvedmekanism:" + family + "_generators/" + tier + "_generator");
                    test.assertTrue(tile.getBlockState().is(ForgeRegistries.BLOCKS.getValue(id(tier + "_" + family + "_generator"))),
                            "Craft the next generator tier");
                    checkContents(test, tile, parts, charge, tablet);
                    checkLinks(test, tile);
                }
                test.setBlock(POS, Blocks.AIR);
            }
            System.out.println("MKE_GEN_ROUTE_OK workbench wind/lunar/solar x 7 tiers");
        }
        test.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void incompleteGeneratorCannotReplaceForeignBlocks(GameTestHelper test) {
        if (enabled()) {
            var tile = (TileEntityMekanism) CrossSmelterGameTest.place(test, POS, id("ultimate_wind_generator"));
            MekComponentHostGameTest.install(test, tile, true);
            test.setBlock(POS.above(), Blocks.STONE);
            reject(test, tile, id("overclocked_tier_installer"));
            reject(test, tile, id("max_tier_installer"));
            test.assertBlockPresent(Blocks.STONE, POS.above());
        }
        test.succeed();
    }

    private static void reject(GameTestHelper test, TileEntityMekanism tile, ResourceLocation tool) {
        var player = RedstoneFactoryGameTest.nearby(test);
        var stack = CrossSmelterGameTest.part(tool);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var pos = tile.getBlockPos();
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
        var before = tile.saveWithoutMetadata();
        var result = stack.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        test.assertTrue(!result.consumesAction() && stack.getCount() == 1 && test.getLevel().getBlockEntity(pos) == tile
                        && before.equals(tile.saveWithoutMetadata()), "Reject " + tool + " without modifying the generator");
    }

    private static TileEntityMekanism place(GameTestHelper test, ResourceLocation block) {
        test.setBlock(POS, Blocks.AIR);
        var tile = (TileEntityMekanism) CrossSmelterGameTest.place(test, POS, block);
        var state = tile.getBlockState();
        // The headless GameTest server has no player profile cache for Mekanism's placement broadcast.
        state.getBlock().setPlacedBy(test.getLevel(), tile.getBlockPos(), state, null, new ItemStack(state.getBlock()));
        checkLinks(test, tile);
        return tile;
    }

    private static void checkLinks(GameTestHelper test, TileEntityMekanism tile) {
        for (BlockPos part : positions(tile)) {
            test.assertTrue(test.getLevel().getBlockEntity(part) instanceof TileEntityBoundingBlock link && link.getMainTile() == tile,
                    "Each generator link must resolve the current base at " + part);
        }
    }

    private static List<BlockPos> positions(TileEntityMekanism tile) {
        var state = tile.getBlockState();
        return Attribute.get(state, AttributeHasBounding.class).getPositions(tile.getBlockPos(), state).toList();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("evolvedmekanism", path);
    }
}
