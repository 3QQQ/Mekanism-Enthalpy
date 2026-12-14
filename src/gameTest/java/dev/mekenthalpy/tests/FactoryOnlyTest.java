package dev.mekenthalpy.tests;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Dedicated namespace so disabled generators are never instantiated as power fixtures. */
@GameTestHolder("mekenthalpyfactoryqa")
@PrefixGameTestTemplate(false)
public final class FactoryOnlyTest {
    @GameTest(template = "power")
    public static void factoryRegistrationsWithoutGenerators(GameTestHelper test) {
        HigherFactoryTest.availableTiersFollowInstalledMods(test);
    }

    @GameTest(template = "power", batch = "factoryOnlyInstall")
    public static void upgradesWithoutGenerators(GameTestHelper test) {
        HigherFactoryTest.installEachTierInWorld(test);
    }

    @GameTest(template = "power", batch = "factoryOnlyCraft")
    public static void workbenchWithoutGenerators(GameTestHelper test) {
        HigherFactoryTest.craftEveryUpgradeAndReplace(test);
    }

    @GameTest(template = "power", batch = "factoryOnlyProcess")
    public static void processingWithoutGenerators(GameTestHelper test) {
        HigherFactoryTest.advancedLinesCanProcessEveryFamily(test);
    }

    @GameTest(template = "power", batch = "factoryOnlyMelting")
    public static void meltingWithoutGenerators(GameTestHelper test) {
        HigherFactoryTest.everyLaneMeltsAndPaysForItsOwnBatch(test);
    }
}
