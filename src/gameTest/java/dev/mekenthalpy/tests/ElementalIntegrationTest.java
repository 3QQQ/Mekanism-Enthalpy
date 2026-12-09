package dev.mekenthalpy.tests;

import dev.mekenthalpy.elemental.ElementKind;
import dev.mekenthalpy.elemental.ElementalBolt;
import dev.mekenthalpy.elemental.ElementalMob;
import dev.mekenthalpy.elemental.EnthalpyElementals;
import dev.mekenthalpy.explosive.EnthalpyExplosives;
import dev.mekenthalpy.explosive.Payload;
import dev.mekenthalpy.recipe.MetalReclaimingRecipe;
import java.util.ArrayList;
import java.util.List;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tile.prefab.TileEntityElectricMachine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class ElementalIntegrationTest {
    private static final BlockPos SITE = new BlockPos(1, 1, 1);

    @GameTest(template = "phase2", templateNamespace = "mekenthalpycreateqa", batch = "chargeCrafting")
    public static void elementalChargeCraftsConserveIngredientsAndReturnBuckets(GameTestHelper test) {
        var manager = test.getLevel().getRecipeManager();
        var ae2Dust = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("ae2:ender_dust"));
        var earth = item("earth_charge");
        var ice = item("ice_charge");
        var lightning = item("lightning_charge");
        var crafts = List.of(
                charge(earth, item("apatite"), item("apatite_dust"), 1),
                charge(earth, item("cinnabar"), item("cinnabar_dust"), 1),
                charge(earth, item("niter"), item("niter_dust"), 1),
                charge(earth, item("sulfur_crystal"), registered("mekanism:dust_sulfur"), 1),
                charge(earth, Items.DIAMOND, registered("mekanism:dust_diamond"), 1),
                charge(earth, Items.EMERALD, registered("mekanism:dust_emerald"), 1),
                charge(earth, Items.LAPIS_LAZULI, registered("mekanism:dust_lapis_lazuli"), 1),
                charge(earth, Items.QUARTZ, registered("mekanism:dust_quartz"), 1),
                charge(earth, Items.ENDER_PEARL, ae2Dust.orElseGet(() -> item("ender_pearl_dust")), 1),
                charge(earth, Items.PRISMARINE, Items.PRISMARINE_SHARD, 4),
                charge(earth, Items.PRISMARINE_BRICKS, Items.PRISMARINE_SHARD, 9),
                charge(earth, Items.QUARTZ_BLOCK, Items.QUARTZ, 4),
                new ChargeCraft(List.of(Items.WATER_BUCKET, ice), new ItemStack(Items.ICE), true),
                new ChargeCraft(List.of(Items.LAVA_BUCKET, ice), new ItemStack(Items.OBSIDIAN), true),
                charge(lightning, Items.VILLAGER_SPAWN_EGG, Items.WITCH_SPAWN_EGG, 1),
                charge(lightning, Items.PIG_SPAWN_EGG, Items.ZOMBIFIED_PIGLIN_SPAWN_EGG, 1),
                new ChargeCraft(List.of(Items.COPPER_INGOT, Items.COPPER_INGOT, registered("mekanism:dust_copper"),
                        registered("mekanism:ingot_tin"), Items.FIRE_CHARGE), new ItemStack(registered("mekanism:ingot_bronze"), 4), false),
                new ChargeCraft(List.of(Items.COPPER_INGOT, item("nickel_dust"), Items.FIRE_CHARGE),
                        new ItemStack(item("constantan_ingot"), 2), false),
                new ChargeCraft(List.of(Items.GOLD_INGOT, item("silver_dust"), Items.FIRE_CHARGE),
                        new ItemStack(item("electrum_ingot"), 2), false),
                new ChargeCraft(List.of(Items.IRON_INGOT, registered("mekanism:dust_iron"), item("nickel_ingot"), Items.FIRE_CHARGE),
                        new ItemStack(item("invar_ingot"), 3), false),
                new ChargeCraft(List.of(Items.COPPER_INGOT, Items.COPPER_INGOT, Items.COPPER_INGOT, item("silver_ingot"),
                        Items.REDSTONE, Items.REDSTONE, Items.REDSTONE, Items.REDSTONE, Items.FIRE_CHARGE),
                        new ItemStack(item("signalum_ingot"), 4), false),
                new ChargeCraft(List.of(registered("mekanism:ingot_tin"), registered("mekanism:dust_tin"), registered("mekanism:ingot_tin"),
                        item("silver_dust"), Items.GLOWSTONE_DUST, Items.GLOWSTONE_DUST, Items.FIRE_CHARGE),
                        new ItemStack(item("lumium_ingot"), 4), false),
                new ChargeCraft(List.of(registered("mekanism:ingot_lead"), registered("mekanism:dust_lead"), registered("mekanism:ingot_lead"),
                        registered("mekanism:dust_diamond"), Items.ENDER_PEARL, ae2Dust.orElseGet(() -> item("ender_pearl_dust")), Items.FIRE_CHARGE),
                        new ItemStack(item("enderium_ingot"), 2), false));
        var catalog = manager.getAllRecipesFor(RecipeType.CRAFTING).stream()
                .filter(holder -> holder.id().getPath().startsWith("charge_crafting/")).toList();
        test.assertTrue(catalog.size() == crafts.size(), "Every charge craft must be active once in this mod set");
        for (var craft : crafts) {
            verifyChargeCraft(test, craft);
        }
        test.succeed();
    }

    private static ChargeCraft charge(Item charge, Item ingredient, Item output, int count) {
        return new ChargeCraft(List.of(ingredient, charge), new ItemStack(output, count), false);
    }

    private static void verifyChargeCraft(GameTestHelper test, ChargeCraft craft) {
        var level = test.getLevel();
        var stacks = new ArrayList<>(craft.ingredients().stream().map(ItemStack::new).toList());
        int width = Math.min(3, stacks.size());
        int height = Math.ceilDiv(stacks.size(), width);
        while (stacks.size() < width * height) {
            stacks.add(ItemStack.EMPTY);
        }
        var grid = CraftingInput.of(width, height, stacks);
        var selected = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow();
        var remainder = selected.value().getRemainingItems(grid).stream().filter(stack -> !stack.isEmpty()).toList();
        test.assertTrue(selected.id().getPath().startsWith("charge_crafting/")
                        && ItemStack.matches(selected.value().assemble(grid, level.registryAccess()), craft.output())
                        && (craft.bucket() ? remainder.size() == 1 && ItemStack.matches(remainder.getFirst(), new ItemStack(Items.BUCKET))
                            : remainder.isEmpty()),
                "The craft must produce only the configured material and an empty bucket when required: " + selected.id());
    }

    private record ChargeCraft(List<Item> ingredients, ItemStack output, boolean bucket) {
    }

    @GameTest(template = "phase2")
    public static void allEcologiesAndSpawnEggsAreRegistered(GameTestHelper test) {
        expectSpawn(test, "basalt_deltas", ElementKind.BASALZ, 50, 2, 4);
        expectSpawn(test, "dripstone_caves", ElementKind.BASALZ, 25, 1, 3);
        expectSpawn(test, "lush_caves", ElementKind.BASALZ, 25, 1, 3);
        expectSpawn(test, "stony_peaks", ElementKind.BASALZ, 35, 1, 3);
        expectSpawn(test, "desert", ElementKind.BLITZ, 25, 1, 3);
        expectSpawn(test, "badlands", ElementKind.BLITZ, 35, 1, 3);
        expectSpawn(test, "savanna", ElementKind.BLITZ, 50, 2, 4);
        expectSpawn(test, "snowy_plains", ElementKind.BLIZZ, 50, 1, 4);
        for (var kind : ElementKind.values()) {
            test.assertTrue(SpawnPlacements.getPlacementType(EnthalpyElementals.mob(kind)) == SpawnPlacementTypes.ON_GROUND
                            && item(kind.id + "_spawn_egg") instanceof net.minecraft.world.item.SpawnEggItem,
                    "A native registered creature must have both spawn placement and a matching egg");
        }
        test.succeed();
    }

    @GameTest(template = "phase2", batch = "elementalImpact", timeoutTicks = 50)
    public static void actualBoltsDamageAndApplyThreeDifferentNativeAttributes(GameTestHelper test) {
        var world = test.getLevel();
        var pos = arena(test);
        // Nearby batched fixtures can leave frame blocks at projectile height.
        for (var at : BlockPos.betweenClosed(pos.offset(-5, 0, -1), pos.offset(1, 2, 7))) {
            if (!world.isEmptyBlock(at)) {
                world.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        var kinds = ElementKind.values();
        var targets = new Husk[kinds.length];
        var owners = new ElementalMob[kinds.length];
        var projectiles = new ElementalBolt[kinds.length];
        for (int i = 0; i < kinds.length; i++) {
            var kind = kinds[i];
            var at = pos.offset(0, 0, i * 3);
            var target = husk(world, at);
            target.getAttribute(Attributes.ARMOR).setBaseValue(12);
            target.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(10);
            target.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(.30);
            targets[i] = target;

            var owner = elemental(world, kind, at.west(4));
            owner.setNoAi(true);
            owners[i] = owner;
            var bolt = EnthalpyElementals.bolt(kind).create(world);
            projectiles[i] = bolt;
            bolt.setOwner(owner);
            bolt.setPos(Vec3.atBottomCenterOf(at.west(2)).add(0, .96, 0));
            bolt.setDeltaMovement(1.05, 0, 0);
            world.addFreshEntity(bolt);
        }
        test.runAfterDelay(12, () -> {
            for (int i = 0; i < kinds.length; i++) {
                var target = targets[i];
                var kind = kinds[i];
                test.assertTrue(target.hasEffect(EnthalpyElementals.effect(kind)) && target.getHealth() < target.getMaxHealth(),
                        "An actual collision must deal damage and apply " + kind.id
                                + ", health=" + target.getHealth() + ", target=" + target.position()
                                + ", bolt=" + projectiles[i].position() + ", removed=" + projectiles[i].isRemoved());
            }
            test.assertTrue(close(targets[0].getAttributeValue(Attributes.ARMOR), 9)
                            && close(targets[1].getAttributeValue(Attributes.ATTACK_DAMAGE), 4)
                            && close(targets[2].getAttributeValue(Attributes.MOVEMENT_SPEED), .21),
                    "Each status must update its own vanilla attribute");
            for (int i = 0; i < kinds.length; i++) {
                projectiles[i].discard();
                owners[i].discard();
                targets[i].discard();
            }
            test.succeed();
        });
    }

    @GameTest(template = "phase2", batch = "basalzOrbit", timeoutTicks = 220)
    public static void eightBasalzOrbsAreConsumedAndRechargeSurvivesReadback(GameTestHelper test) {
        var level = test.getLevel();
        var at = arena(test);
        var basalz = elemental(level, ElementKind.BASALZ, at.west());
        var target = husk(level, at.east());
        basalz.setTarget(target);
        test.assertTrue(basalz.orbitCount() == 8, "Basalz must begin with eight orbs");
        test.runAfterDelay(68, () -> {
            var tag = basalz.saveWithoutId(new CompoundTag());
            int remaining = tag.getInt("Recharge");
            test.assertTrue(basalz.orbitCount() == 0 && remaining > 10
                            && target.hasEffect(EnthalpyElementals.SUNDERED),
                    "All eight attacks must deplete the ring and start its cooldown, orbs=" + basalz.orbitCount()
                            + ", caster=" + basalz.position() + ", active target=" + basalz.getTarget());
            basalz.discard();
            var restored = EnthalpyElementals.mob(ElementKind.BASALZ).create(level);
            restored.load(tag);
            restored.setPersistenceRequired();
            level.addFreshEntity(restored);
            test.runAfterDelay(10, () -> {
                test.assertTrue(restored.orbitCount() == 0, "Reading the entity must not grant a new set of orbs early");
                test.runAfterDelay(remaining, () -> {
                    test.assertTrue(restored.orbitCount() == 8, "The saved recharge must eventually restore exactly eight orbs");
                    restored.discard();
                    target.discard();
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2", batch = "blitzArc", timeoutTicks = 115)
    public static void blitzAIUsesAnArcAndAttemptsToKeepItsDistance(GameTestHelper test) {
        var level = test.getLevel();
        var at = arena(test);
        var blitz = elemental(level, ElementKind.BLITZ, at);
        var target = husk(level, at.east(14));
        blitz.getRandom().setSeed(31713);
        blitz.setTarget(target);
        boolean[] observed = new boolean[2];
        test.succeedWhen(() -> {
            var shots = level.getEntitiesOfClass(ElementalBolt.class, new AABB(at).inflate(18),
                    projectile -> projectile.kind() == ElementKind.BLITZ && projectile.getOwner() == blitz);
            observed[0] |= shots.stream().anyMatch(projectile -> projectile.getDeltaMovement().y > .08);
            observed[1] |= !blitz.getNavigation().isDone();
            test.assertTrue(observed[0],
                    "Within its attack band Blitz must fire upward, caster=" + blitz.position()
                            + ", target=" + target.position() + ", shots=" + shots.size());
            test.assertTrue(observed[1], "Blitz should navigate away from a target inside the 20-block retreat band");
            shots.forEach(ElementalBolt::discard);
            blitz.discard();
            target.discard();
        });
    }

    @GameTest(template = "phase2", batch = "blizzHail", timeoutTicks = 155)
    public static void blizzAIClimbsAndRainsProjectilesAboveItsTarget(GameTestHelper test) {
        var level = test.getLevel();
        var at = arena(test);
        var blizz = elemental(level, ElementKind.BLIZZ, at);
        var target = husk(level, at.east(4));
        blizz.setTarget(target);
        test.succeedWhen(() -> {
            var bolts = level.getEntitiesOfClass(ElementalBolt.class, new AABB(at).inflate(12),
                    projectile -> projectile.kind() == ElementKind.BLIZZ && projectile.getOwner() == blizz);
            test.assertTrue(blizz.getY() > target.getY() + 2 && bolts.size() >= 3
                            && bolts.stream().allMatch(projectile -> projectile.getDeltaMovement().y < 0),
                    "A ground-level Blizz must climb and fire a falling burst, height=" + blizz.getY()
                            + ", target=" + target.position() + ", shots=" + bolts.size() + ", assigned=" + blizz.getTarget()
                            + ", sees=" + blizz.hasLineOfSight(target) + ", distance=" + blizz.distanceToSqr(target));
            bolts.forEach(ElementalBolt::discard);
            blizz.discard();
            target.discard();
        });
    }

    @GameTest(template = "phase2")
    public static void lootTablesDistinguishPlayerKillsFromEnvironmentalKills(GameTestHelper test) {
        var level = test.getLevel();
        var at = test.absolutePos(SITE);
        var player = InnovationEquipmentTest.player(test);
        try {
            for (var kind : ElementKind.values()) {
                var mob = EnthalpyElementals.mob(kind).create(level);
                var id = ResourceLocation.fromNamespaceAndPath("mekenthalpy", "entities/" + kind.id);
                var table = level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, id));
                var environment = lootParams(level, mob, level.damageSources().generic(), at).create(LootContextParamSets.ENTITY);
                var credited = lootParams(level, mob, level.damageSources().playerAttack(player), at)
                        .withParameter(LootContextParams.ATTACKING_ENTITY, player)
                        .withParameter(LootContextParams.DIRECT_ATTACKING_ENTITY, player)
                        .withParameter(LootContextParams.LAST_DAMAGE_PLAYER, player)
                        .create(LootContextParamSets.ENTITY);
                int playerDrops = 0;
                var rod = item(kind.id + "_rod");
                var seeds = RandomSource.create(2057);
                for (int roll = 0; roll < 32; roll++) {
                    long seed = seeds.nextLong();
                    test.assertTrue(table.getRandomItems(environment, seed).isEmpty(), "Environment must not grant a credited rod");
                    playerDrops += table.getRandomItems(credited, seed).stream()
                            .filter(stack -> stack.is(rod)).mapToInt(ItemStack::getCount).sum();
                }
                test.assertTrue(playerDrops > 0 && playerDrops < 32, "A player kill must have a nontrivial drop chance for " + kind.id);
            }
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
        test.succeed();
    }

    @GameTest(template = "phase2", timeoutTicks = 228)
    public static void nativeMekCrushersSettleAllThreeRodsAndPowderHasAGameplayUse(GameTestHelper test) {
        var level = test.getLevel();
        var recipes = level.getRecipeManager();
        var kinds = ElementKind.values();
        var machines = new TileEntityElectricMachine[kinds.length];
        for (int i = 0; i < kinds.length; i++) {
            var kind = kinds[i];
            var pos = SITE.offset(i - 1, 0, 0);
            test.setBlock(pos, MekanismBlocks.CRUSHER.get());
            var tile = (TileEntityElectricMachine) level.getBlockEntity(test.absolutePos(pos));
            machines[i] = tile;
            tile.getEnergyContainer().setEnergy(tile.getEnergyContainer().getMaxEnergy());
            tile.getInventorySlots(null).getFirst().setStack(new ItemStack(item(kind.id + "_rod")));
            var recover = (MetalReclaimingRecipe) recipes.byKey(ResourceLocation.parse("mekenthalpy:elementals/recover_" + kind.id))
                    .orElseThrow().value();
            test.assertTrue(recover.byproduct().orElseThrow().chance() == 2500 && recover.result().getCount() == 3,
                    "The existing machine may recover the accompanying byproduct");
            var powder = new ItemStack(item(kind.id + "_powder"));
            var grid = CraftingInput.of(2, 1, List.of(new ItemStack(Items.TNT), powder));
            var selected = recipes.getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow();
            var charge = switch (kind) {
                case BASALZ -> Payload.EARTH;
                case BLITZ -> Payload.LIGHTNING;
                case BLIZZ -> Payload.ICE;
            };
            test.assertTrue(selected.value().assemble(grid, level.registryAccess()).is(EnthalpyExplosives.block(charge).asItem()),
                    "Every powder must be usable for its own elemental charge");
        }
        test.runAfterDelay(209, () -> {
            for (int i = 0; i < kinds.length; i++) {
                var slots = machines[i].getInventorySlots(null);
                var powder = item(kinds[i].id + "_powder");
                test.assertTrue(slots.getFirst().isEmpty() && ItemStack.matches(slots.get(1).getStack(), new ItemStack(powder, 3)),
                        "Actual Mek crushing must consume a rod and deliver exactly three matching powder");
            }
            test.succeed();
        });
    }

    private static void expectSpawn(GameTestHelper test, String biome, ElementKind kind, int weight, int min, int max) {
        var entry = test.getLevel().registryAccess().registryOrThrow(Registries.BIOME).get(ResourceLocation.withDefaultNamespace(biome));
        test.assertTrue(entry.getMobSettings().getMobs(MobCategory.MONSTER).unwrap().stream().anyMatch(spawn ->
                spawn.type == EnthalpyElementals.mob(kind) && spawn.getWeight().asInt() == weight
                        && spawn.minCount == min && spawn.maxCount == max),
                "The live biome must contain the configured elemental spawn group for " + biome);
    }

    private static LootParams.Builder lootParams(ServerLevel level, ElementalMob mob, DamageSource source, BlockPos position) {
        return new LootParams.Builder(level).withParameter(LootContextParams.THIS_ENTITY, mob)
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(position))
                .withParameter(LootContextParams.DAMAGE_SOURCE, source);
    }

    private static boolean close(double left, double right) {
        return Math.abs(left - right) < .0001;
    }

    private static Item item(String id) {
        return registered("mekenthalpy:" + id);
    }

    private static Item registered(String id) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow();
    }

    private static ElementalMob elemental(ServerLevel level, ElementKind kind, BlockPos at) {
        var entity = EnthalpyElementals.mob(kind).create(level);
        entity.setPos(Vec3.atBottomCenterOf(at));
        entity.setPersistenceRequired();
        level.addFreshEntity(entity);
        return entity;
    }

    private static Husk husk(ServerLevel level, BlockPos at) {
        var entity = EntityType.HUSK.create(level);
        entity.setPos(Vec3.atBottomCenterOf(at));
        entity.setNoAi(true);
        entity.setPersistenceRequired();
        entity.getAttribute(Attributes.MAX_HEALTH).setBaseValue(240);
        entity.setHealth(240);
        level.addFreshEntity(entity);
        return entity;
    }

    private static BlockPos arena(GameTestHelper test) {
        var anchor = test.absolutePos(SITE.above(5));
        // Keep the short projectile tests and all three stationary targets in the same ticking chunk.
        var center = new BlockPos((anchor.getX() & ~15) + 7, anchor.getY(), (anchor.getZ() & ~15) + 4);
        var level = test.getLevel();
        for (int x = (center.getX() - 16) >> 4; x <= ((center.getX() + 22) >> 4); x++) {
            for (int z = (center.getZ() - 7) >> 4; z <= ((center.getZ() + 10) >> 4); z++) {
                level.setChunkForced(x, z, true);
            }
        }
        for (var pos : BlockPos.betweenClosed(center.offset(-16, -1, -7), center.offset(22, -1, 10))) {
            level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        return center;
    }

}
