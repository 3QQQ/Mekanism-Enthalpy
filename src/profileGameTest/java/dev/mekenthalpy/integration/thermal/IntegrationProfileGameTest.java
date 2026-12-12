package dev.mekenthalpy.integration.thermal;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Variant;
import dev.mekenthalpy.factory.RedstoneFactoryTile;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class IntegrationProfileGameTest {
    private static final TagKey<Block> PROCESSORS = tag("addon_component_processors");
    private static final TagKey<Block> GENERATORS = tag("addon_component_generators");
    private static final TagKey<Block> COOLANT = tag("addon_component_coolant");
    private static final TagKey<Block> FLUID = tag("component_fluid_buffers");
    private static final TagKey<Block> CHEMICAL = tag("component_chemical_buffers");

    @GameTest(template = "empty", timeoutTicks = 90)
    public static void profileMatchesLiveMachines(GameTestHelper test) {
        var profile = System.getProperty("mekenthalpy.testProfile", "");
        boolean bare = profile.equals("bare");
        boolean expansion = !bare && !profile.equals("foundation");
        test.assertTrue(ModList.get().isLoaded("thermal") == !bare && ThermalEndpoints.available() == expansion,
                "Expected the requested combination of Forge dependencies: " + profile);
        for (var variant : Variant.values()) {
            var block = variant.block();
            var tile = block.newBlockEntity(BlockPos.ZERO, block.defaultBlockState());
            test.assertTrue(tile instanceof RedstoneFactoryTile && tile.getType() == variant.tileType()
                            && MachineParts.get(tile) != null, "All saved factory IDs must still load: " + variant);
        }
        var smelter = (EntityBlock) ForgeRegistries.BLOCKS.getValue(ThermalEndpoints.ENERGIZED_SMELTER);
        var machine = smelter.newBlockEntity(BlockPos.ZERO, ((Block) smelter).defaultBlockState());
        test.assertTrue((MachineParts.get(machine) != null) == expansion, "Only expose component slots with Thermal Expansion");
        Map<String, Integer> devices = expansion ? countDevices(test) : Map.of();
        if (profile.equals("addons") || profile.equals("magic")) {
            for (String mod : new String[]{"evolvedmekanism", "mekanism_extras", "mekmm", "compactmekanismmachines",
                    "compactmekanismmachinesplus"}) {
                test.assertTrue(devices.containsKey(mod), "Expected active component hosts in " + mod);
            }
        }
        if (profile.equals("magic")) {
            test.assertTrue(ModList.get().isLoaded("occultism") && devices.containsKey("mekanism_magic"),
                    "Magic machines must be active for this profile");
        }
        System.out.println("MKE_FORGE_PROFILE_OK profile=" + profile + " savedFactoryIds=" + Variant.values().length
                + " expansion=" + expansion + " taggedComponentHosts=" + devices);
        test.succeed();
    }

    private static Map<String, Integer> countDevices(GameTestHelper test) {
        Map<String, Integer> counts = new TreeMap<>();
        for (var entry : ForgeRegistries.BLOCKS.getEntries()) {
            var id = entry.getKey().location();
            var state = entry.getValue().defaultBlockState();
            if (!state.is(PROCESSORS) && !state.is(GENERATORS) && !state.is(COOLANT) && !state.is(FLUID) && !state.is(CHEMICAL)
                    && MekComponentHost.storageKind(id) == null && !id.toString().equals("compactmekanismmachinesplus:compact_fusion_reactor")) {
                continue;
            }
            if (entry.getValue() instanceof EntityBlock block) {
                var tile = block.newBlockEntity(BlockPos.ZERO, state);
                if (MachineParts.get(tile) != null) {
                    counts.merge(id.getNamespace(), 1, Integer::sum);
                }
            }
        }
        test.assertTrue(counts.getOrDefault("mekanism", 0) >= 36, "Expect all finite storage tiers and native working tanks");
        return counts;
    }

    private static TagKey<Block> tag(String path) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, path));
    }
}
