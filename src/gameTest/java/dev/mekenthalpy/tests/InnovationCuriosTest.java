package dev.mekenthalpy.tests;

import com.mojang.authlib.GameProfile;
import dev.mekenthalpy.fluid.PotionFluid;
import dev.mekenthalpy.integration.curios.CuriosEquipment;
import dev.mekenthalpy.item.innovation.InnovationItems;
import dev.mekenthalpy.item.innovation.PotionQuiverItem;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@GameTestHolder("mekenthalpycreateqa")
@PrefixGameTestTemplate(false)
public final class InnovationCuriosTest {
    @GameTest(template = "phase2", batch = "innovationCurios", timeoutTicks = 70)
    public static void wornDevicesChargeRefillInjectAndSupplyNativeAmmo(GameTestHelper test) {
        if (!ModList.get().isLoaded("curios")) {
            test.succeed();
            return;
        }
        var level = test.getLevel();
        var player = connectPlayer(test);
        try {
            var equipped = CuriosEquipment.equipped(player);
            test.assertTrue(equipped != null && equipped.getSlots() >= 4, "The actual Curios entity capability must expose the test slots");

            var capacitor = InnovationItems.CAPACITOR.toStack();
            InnovationEquipmentTest.fill(capacitor, 3_000);
            InnovationEquipmentTest.activate(player, capacitor);
            InnovationEquipmentTest.activate(player, capacitor);
            var wornCapacitor = equip(equipped, capacitor);

            var infuser = InnovationItems.INFUSER.toStack();
            InnovationEquipmentTest.activate(player, infuser);
            var wornInfuser = equip(equipped, infuser);

            var reservoir = InnovationItems.RESERVOIR.toStack();
            reservoir.getCapability(Capabilities.FluidHandler.ITEM).fill(
                    PotionFluid.dose(new PotionContents(Potions.SWIFTNESS), 300), FluidAction.EXECUTE);
            InnovationEquipmentTest.activate(player, reservoir);
            InnovationEquipmentTest.activate(player, reservoir);
            var wornReservoir = equip(equipped, reservoir);

            var quiver = InnovationItems.QUIVER.toStack();
            player.setItemInHand(InteractionHand.MAIN_HAND, quiver);
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.ARROW));
            player.gameMode.useItem(player, level, quiver, InteractionHand.MAIN_HAND);
            equip(equipped, quiver);
            var bow = new ItemStack(Items.BOW);
            player.setItemInHand(InteractionHand.MAIN_HAND, bow);
            test.assertTrue(PotionQuiverItem.isSample(player.getProjectile(bow)), "A worn quiver must supply the vanilla bow preview");
            player.startUsingItem(InteractionHand.MAIN_HAND);
            bow.getItem().releaseUsing(bow, level, player, bow.getUseDuration(player) - 20);
            player.stopUsingItem();
            test.assertTrue(bow.getDamageValue() == 1 && player.getProjectile(bow).isEmpty(), "A native shot must spend the worn quiver's single arrow");
            for (int slot = 0; slot < equipped.getSlots(); slot++) {
                if (equipped.getStackInSlot(slot).is(InnovationItems.QUIVER)) {
                    test.assertTrue(!equipped.extractItem(slot, 1, false).isEmpty(), "Remove the quiver to leave one compatible receiver");
                    break;
                }
            }

            // The embedded connection has no network tick to drive the normal player tick.
            test.onEachTick(player::doTick);
            test.runAfterDelay(28, () -> {
                try {
                    int potion = wornInfuser.getCapability(Capabilities.FluidHandler.ITEM).getFluidInTank(0).getAmount();
                    int stored = InnovationEquipmentTest.energy(wornCapacitor);
                    int received = InnovationEquipmentTest.energy(wornInfuser);
                    int supply = wornReservoir.getCapability(Capabilities.FluidHandler.ITEM).getFluidInTank(0).getAmount();
                    test.assertTrue(stored == 0 && received == 2_950 && potion == 250 && supply == 0 && player.hasEffect(MobEffects.MOVEMENT_SPEED),
                            "Worn equipment must make one exact transfer and injection. Capacitor FE " + stored + ", infuser FE " + received
                                    + ", infuser mB " + potion + ", reservoir mB " + supply);
                    test.succeed();
                } finally {
                    level.getServer().getPlayerList().remove(player);
                }
            });
        } catch (RuntimeException | Error failure) {
            level.getServer().getPlayerList().remove(player);
            throw failure;
        }
    }

    private static ServerPlayer connectPlayer(GameTestHelper test) {
        var level = test.getLevel();
        var profile = new GameProfile(UUID.randomUUID(), "curios-test");
        var cookie = CommonListenerCookie.createInitial(profile, false);
        var player = new ServerPlayer(level.getServer(), level, profile, cookie.clientInformation());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        // Curios sends its slot definitions during login, before GameTest usually configures the mock connection.
        NetworkRegistry.configureMockConnection(connection);
        level.getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(test.absolutePos(InnovationEquipmentTest.CENTER).above()));
        return player;
    }

    private static ItemStack equip(IItemHandler handler, ItemStack stack) {
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            if (handler.getStackInSlot(slot).isEmpty() && handler.isItemValid(slot, stack)
                    && handler.insertItem(slot, stack.copy(), false).isEmpty()) {
                return handler.getStackInSlot(slot);
            }
        }
        throw new IllegalStateException("Missing real Curios slot for " + stack);
    }
}
