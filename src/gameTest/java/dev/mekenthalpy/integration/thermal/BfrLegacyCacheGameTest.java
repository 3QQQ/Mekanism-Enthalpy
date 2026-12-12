package dev.mekenthalpy.integration.thermal;

import dev.mekenthalpy.Enthalpy;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BfrLegacyCacheGameTest {
    @GameTest(template = "empty")
    public static void bfrCopiesIdentifiableLegacyRecordsWithoutChangingTheOriginal(GameTestHelper test) {
        var vanilla = new CompoundTag();
        vanilla.putUUID("inventoryID", UUID.randomUUID());
        var legacyBfr = new CompoundTag();
        var expectedId = UUID.randomUUID();
        legacyBfr.putUUID("inventoryID", expectedId);
        legacyBfr.putFloat("current_reactivity", .75F);
        legacyBfr.putInt("laser_shoot_countdown", 8);
        var partial = legacyBfr.copy();
        partial.remove("laser_shoot_countdown");
        var caches = new ListTag();
        caches.add(vanilla);
        caches.add(partial);
        caches.add(legacyBfr);
        var source = new CompoundTag();
        source.put("cache", caches);

        var result = BfrCacheStorage.betterFusionRecords(source).getList("cache", Tag.TAG_COMPOUND);
        test.assertTrue(result.size() == 1 && result.getCompound(0).getUUID("inventoryID").equals(expectedId),
                "Select the record bearing both native Better Fusion fields");
        result.getCompound(0).putInt("laser_shoot_countdown", 0);
        test.assertTrue(source.getList("cache", Tag.TAG_COMPOUND).size() == 3 && legacyBfr.getInt("laser_shoot_countdown") == 8,
                "The copy leaves native and incomplete records untouched");
        System.out.println("MKE_BFR_LEGACY_FILTER_OK");
        test.succeed();
    }
}

