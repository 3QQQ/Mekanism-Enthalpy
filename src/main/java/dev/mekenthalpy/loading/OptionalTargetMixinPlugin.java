package dev.mekenthalpy.loading;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.neoforged.fml.loading.LoadingModList;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Select optional targets before Mixin asks ClassInfo to resolve them. */
public final class OptionalTargetMixinPlugin implements IMixinConfigPlugin {
    private static final String CUSTOM_MACHINE_EJECTOR = "dev.mekenthalpy.mixin.compat.CustomMachineEjectorMixin";
    private static final DefaultArtifactVersion TYPED_EJECTORS = new DefaultArtifactVersion("10.7.20");
    // These bridge classes are packaged by their host even without the second mod.
    private static final Map<String, String> COMPANIONS = Map.of(
          "com.jerry.genextras.", "mekanismgenerators",
          "com.jerry.mekextras.common.integration.mekmm.", "mekmm",
          "com.beipuo.mekenergistics.blockentity.compat.eme.", "evolvedmekanism",
          "com.beipuo.mekenergistics.upgrade.EvolvedRecipeUpgradeProfiles", "evolvedmekanism",
          "com.example.mekanismmagic.integration.mekextras.", "mekanism_extras",
          "com.example.mekanismmagic.integration.arsnouveau.", "ars_nouveau",
          "com.example.mekanismmagic.integration.naturesaura.", "naturesaura",
          "com.example.mekanismmagic.integration.mekextras.ExtraImbuementFactoryBlockEntity", "ars_nouveau",
          "com.example.mekanismmagic.integration.mekextras.ExtraNatureAltarFactoryBlockEntity", "naturesaura"
    );
    private final Map<String, Boolean> available = new ConcurrentHashMap<>();

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        // Some integrations extend the same method on a required Mekanism class and several optional subclasses.
        if (targetClassName.startsWith("mekanism.common.") || targetClassName.startsWith("mekanism.api.")
                || targetClassName.startsWith("mekanism.client.") || targetClassName.startsWith("net.minecraft.")) {
            return true;
        }
        if (!available.computeIfAbsent(targetClassName, OptionalTargetMixinPlugin::hasTarget)) return false;
        // Other integrations on these same two machines also apply on 10.7.19.
        if (CUSTOM_MACHINE_EJECTOR.equals(mixinClassName)) {
            return LoadingModList.get().getMods().stream().anyMatch(mod -> mod.getModId().equals("mekanism")
                  && mod.getVersion().compareTo(TYPED_EJECTORS) >= 0);
        }
        return true;
    }

    private static boolean hasTarget(String name) {
        LoadingModList mods = LoadingModList.get();
        for (var companion : COMPANIONS.entrySet()) {
            if (name.startsWith(companion.getKey()) && mods.getModFileById(companion.getValue()) == null) {
                return false;
            }
        }
        // The supported Extras releases refer to this Advanced Factories interface in their bridge.
        if (name.startsWith("com.jerry.mekextras.common.integration.mekaf.")
                && mods.findResource("com/jerry/mekaf/common/content/blocktype/IAdvancedFactoryType.class") == null) {
            return false;
        }
        return mods.findResource(name.replace('.', '/') + ".class") != null;
    }

    @Override public void onLoad(String mixinPackage) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
    @Override public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
