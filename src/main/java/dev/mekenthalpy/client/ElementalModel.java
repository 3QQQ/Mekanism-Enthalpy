package dev.mekenthalpy.client;

import dev.mekenthalpy.elemental.ElementKind;
import dev.mekenthalpy.elemental.ElementalMob;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;

final class ElementalModel extends HierarchicalModel<ElementalMob> {
    private final ModelPart root;
    private final ModelPart center;
    private final ModelPart[] fragments;
    private final ElementKind kind;

    ElementalModel(ModelPart root, ElementKind kind) {
        this.root = root;
        this.kind = kind;
        center = root.getChild("center");
        int count = fragmentCount(kind);
        fragments = new ModelPart[count];
        for (int i = 0; i < count; i++) {
            fragments[i] = root.getChild("fragment" + i);
        }
    }

    static LayerDefinition layer(ElementKind kind) {
        var mesh = new MeshDefinition();
        var root = mesh.getRoot();
        var body = root.addOrReplaceChild("center", core(kind), PartPose.offset(0, 10, 0));
        body.addOrReplaceChild("lens", CubeListBuilder.create().texOffs(0, 27).addBox(-2, -1, -4.6F, 4, 2, 1),
                PartPose.ZERO);
        for (int i = 0; i < fragmentCount(kind); i++) {
            var decoration = switch (kind) {
                case BASALZ -> CubeListBuilder.create().texOffs(0, 38).addBox(-1.1F, -1.4F, -1.1F, 2, 3, 2);
                case BLITZ -> CubeListBuilder.create().texOffs(0, 38).addBox(-1, -4, -.65F, 2, 8, 1);
                case BLIZZ -> CubeListBuilder.create().texOffs(0, 38).addBox(-1.2F, -2, -1, 2, 5, 2)
                        .texOffs(12, 38).addBox(-.5F, -4, -.55F, 1, 3, 1);
            };
            root.addOrReplaceChild("fragment" + i, decoration, PartPose.ZERO);
        }
        return LayerDefinition.create(mesh, 64, 64);
    }

    private static CubeListBuilder core(ElementKind kind) {
        return switch (kind) {
            case BASALZ -> CubeListBuilder.create()
                    .texOffs(0, 0).addBox(-4.5F, -3, -4, 9, 6, 8)
                    .texOffs(0, 15).addBox(-3.5F, -4.2F, -3, 7, 2, 6)
                    .texOffs(29, 0).addBox(-3, 2, -2.5F, 6, 3, 5);
            case BLITZ -> CubeListBuilder.create()
                    .texOffs(0, 0).addBox(-3.6F, -4, -3.6F, 7, 8, 7)
                    .texOffs(0, 16).addBox(-5.5F, 1, -2.5F, 11, 2, 5)
                    .texOffs(29, 0).addBox(-2.5F, -5.8F, -1.5F, 5, 2, 3);
            case BLIZZ -> CubeListBuilder.create()
                    .texOffs(0, 0).addBox(-3.5F, -3.5F, -3.5F, 7, 7, 7)
                    .texOffs(0, 15).addBox(-2, -6.4F, -2, 4, 4, 4)
                    .texOffs(21, 17).addBox(-1.5F, 2.5F, -1.5F, 3, 4, 3);
        };
    }

    private static int fragmentCount(ElementKind kind) {
        return switch (kind) {
            case BASALZ -> ElementalMob.ORBIT_CAPACITY;
            case BLITZ -> 4;
            case BLIZZ -> 5;
        };
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(ElementalMob entity, float limbSwing, float limbSwingAmount, float age, float yaw, float pitch) {
        center.y = 10F + Mth.sin(age * .095F) * (kind == ElementKind.BLIZZ ? 1.2F : .5F);
        center.yRot = yaw * Mth.DEG_TO_RAD;
        center.xRot = pitch * Mth.DEG_TO_RAD * .54F;
        float orbitSpeed = switch (kind) {
            case BASALZ -> .13F;
            case BLITZ -> .20F;
            case BLIZZ -> -.11F;
        };
        float radius = kind == ElementKind.BLITZ ? 8F : 12F;
        for (int i = 0; i < fragments.length; i++) {
            var part = fragments[i];
            part.visible = kind != ElementKind.BASALZ || i < entity.orbitCount();
            float angle = age * orbitSpeed + i * Mth.TWO_PI / fragments.length;
            part.x = Mth.cos(angle) * radius;
            part.z = Mth.sin(angle) * radius;
            part.y = center.y + (kind == ElementKind.BASALZ ? 0 : 2.8F * Mth.sin(angle * 2));
            part.yRot = -angle;
            part.xRot = kind == ElementKind.BASALZ ? .35F : Mth.sin(angle + age * .05F) * .46F;
            part.zRot = kind == ElementKind.BLITZ ? angle * .16F : .18F * Mth.cos(angle);
        }
    }
}
