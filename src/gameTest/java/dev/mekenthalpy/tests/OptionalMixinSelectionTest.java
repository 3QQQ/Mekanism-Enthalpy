package dev.mekenthalpy.tests;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mekenthalpy.loading.OptionalTargetMixinPlugin;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.loading.LoadingModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.util.Annotations;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class OptionalMixinSelectionTest {
    @GameTest(template = "phase2")
    public static void absentSoftTargetsAreFilteredBeforeResolution(GameTestHelper test) throws IOException {
        var mods = LoadingModList.get();
        var file = mods.getModFileById("mekenthalpy").getFile();
        var gate = new OptionalTargetMixinPlugin();
        boolean checkedNativeCube = false;
        for (var entry : file.getMixinConfigs()) {
            if (entry.requiredMods().stream().anyMatch(id -> mods.getModFileById(id) == null)) continue;
            JsonObject config;
            try (var reader = Files.newBufferedReader(file.findResource(entry.config()))) {
                config = JsonParser.parseReader(reader).getAsJsonObject();
            }
            boolean guarded = config.has("plugin") && config.get("plugin").getAsString().equals(gate.getClass().getName());
            for (String side : List.of("mixins", "client", "server")) {
                if (!config.has(side)) continue;
                for (var name : config.getAsJsonArray(side)) {
                    String mixin = config.get("package").getAsString() + "." + name.getAsString();
                    var node = new ClassNode();
                    new ClassReader(Files.readAllBytes(file.findResource(mixin.replace('.', '/') + ".class")))
                          .accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                    if (Annotations.getInvisible(node, Pseudo.class) == null) continue;
                    var annotation = Annotations.getInvisible(node, Mixin.class);
                    var targets = new ArrayList<>(Annotations.<String>getValue(annotation, "targets", true));
                    for (Type type : Annotations.<Type>getValue(annotation, "value", true)) targets.add(type.getClassName());
                    for (String target : targets) {
                        if (mixin.endsWith(".NativeEnergyCubeMixin") && target.equals("mekanism.common.tile.TileEntityEnergyCube")) {
                            checkedNativeCube = guarded && gate.shouldApplyMixin(target, mixin);
                        }
                        if (mods.findResource(target.replace('.', '/') + ".class") == null) {
                            test.assertTrue(guarded && !gate.shouldApplyMixin(target, mixin),
                                  entry.config() + " would ask Mixin to resolve missing target " + target + " for " + mixin);
                        }
                    }
                }
            }
        }
        test.assertTrue(checkedNativeCube, "The mixed native/Extras energy cube must keep its native target");
        test.succeed();
    }
}
