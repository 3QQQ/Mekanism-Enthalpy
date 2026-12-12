package dev.mekenthalpy.tests;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Variant;
import dev.mekenthalpy.integration.thermal.RedstoneFactoryThermal;
import dev.mekenthalpy.integration.thermal.adaptive.ProcessingReload;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Loaded only for the separate, explicitly selected resource reload test world. */
@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PackReloadGameTest {
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void replaceRejectAndRestoreRulesOnALiveServer(GameTestHelper test) throws Exception {
        var server = test.getLevel().getServer();
        var packs = server.getPackRepository();
        List<String> initial = List.copyOf(packs.getSelectedIds());
        var testPack = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("mke-reload-" + UUID.randomUUID());
        Files.createDirectories(testPack);
        Files.writeString(testPack.resolve("pack.mcmeta"), """
                {"pack":{"pack_format":15,"description":"Local Enthalpy resource reload test"}}
                """);
        var path = testPack.resolve("data/mekenthalpy/mekenthalpy/processing_rules.json");
        Files.createDirectories(path.getParent());
        var ids = new ArrayList<>(initial);
        ids.add("file/" + testPack.getFileName());
        verify(test, 1280, 256);
        int standard = ProcessingReload.generated().size();
        Files.writeString(path, """
                {"rules":{"mekanism_crushing":{"energy":777},"log_sawing":{"enabled":false}},"max_operations_per_tick":7}
                """);
        packs.reload();
        server.reloadResources(ids).join();
        verify(test, 777, 7);
        test.assertTrue(ProcessingReload.generated().stream().noneMatch(r -> r.getId().getPath().startsWith("adaptive/log_sawing/")),
                "No stale sawmill conversions");
        Files.writeString(path, "{\"max_operations_per_tick\":-7}");
        server.reloadResources(ids).join();
        verify(test, 777, 7);
        Files.writeString(path, "{\"excluded_sources\":[\"mekenthalpy:qa_counted_crushing\"]}");
        server.reloadResources(ids).join();
        verify(test, 0, 256);
        Files.writeString(path, "{\"enabled\":false}");
        server.reloadResources(ids).join();
        verify(test, 0, 256);
        test.assertTrue(ProcessingReload.generated().isEmpty(), "Disabling the catalog must remove its generated recipes");
        server.reloadResources(initial).join();
        verify(test, 1280, 256);
        test.assertTrue(standard == ProcessingReload.generated().size(), "Restore the exact original recipe count after five reloads");
        System.out.println("MKE_RULE_RELOAD_OK cycles=5 count=" + standard + " fees=1280,777,777,0,0,1280");
        test.succeed();
    }

    private static void verify(GameTestHelper test, int energy, int operations) {
        var recipes = test.getLevel().getRecipeManager();
        var key = ResourceLocation.parse("mekenthalpy:adaptive/mekanism_crushing/minecraft/structure_void");
        var plan = RedstoneFactoryThermal.find(Variant.BASIC_PULVERIZING, new ItemStack(Items.STRUCTURE_VOID, 2), ItemStack.EMPTY);
        test.assertTrue(recipes.byKey(key).isPresent() == (energy > 0) && (energy == 0 ? plan == null : plan != null && plan.energy() == energy),
                "Server recipe and Thermal index must reflect cost " + energy + " observed " + plan);
        test.assertTrue(ProcessingReload.operationsLimit() == operations, "Apply the server operation cap " + operations);
        var dedicated = RedstoneFactoryThermal.find(Variant.BASIC_PULVERIZING, new ItemStack(Items.BARRIER), ItemStack.EMPTY);
        test.assertTrue(dedicated != null && dedicated.energy() == 750, "Dedicated recipes must remain intact");
    }
}
