package dev.mekenthalpy.machine;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.menu.UtilityDeviceMenu;
import mekanism.api.security.IBlockSecurityUtils;
import mekanism.common.block.attribute.AttributeGui;
import mekanism.common.block.attribute.AttributeSideConfig;
import mekanism.common.capabilities.Capabilities;
import mekanism.common.content.blocktype.Machine;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registration.impl.BlockDeferredRegister;
import mekanism.common.registration.impl.BlockRegistryObject;
import mekanism.common.registration.impl.ContainerTypeDeferredRegister;
import mekanism.common.registration.impl.ContainerTypeRegistryObject;
import mekanism.common.registration.impl.TileEntityTypeDeferredRegister;
import mekanism.common.registration.impl.TileEntityTypeRegistryObject;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidUtil;

public final class LogisticsDeviceBlocks {
    private static final BlockDeferredRegister BLOCKS = new BlockDeferredRegister(Enthalpy.MOD_ID);
    private static final TileEntityTypeDeferredRegister TILES = new TileEntityTypeDeferredRegister(Enthalpy.MOD_ID);
    private static final ContainerTypeDeferredRegister MENUS = new ContainerTypeDeferredRegister(Enthalpy.MOD_ID);
    public static final ContainerTypeRegistryObject<MekanismTileContainer<CollectorTile>> COLLECTOR_MENU =
            MENUS.register("vacuumulator", CollectorTile.class, UtilityDeviceMenu::collector);
    public static final ContainerTypeRegistryObject<MekanismTileContainer<NullifierTile>> NULLIFIER_MENU =
            MENUS.register("nullifier", NullifierTile.class, UtilityDeviceMenu::nullifier);
    public static final BlockRegistryObject<FluidMachineBlock<CollectorTile>, BlockItem> COLLECTOR =
            BLOCKS.register("vacuumulator", LogisticsDeviceBlocks::collector);
    public static final BlockRegistryObject<FluidMachineBlock<NullifierTile>, BlockItem> NULLIFIER =
            BLOCKS.register("nullifier", LogisticsDeviceBlocks::nullifier);

    private static final TileEntityTypeRegistryObject<CollectorTile> COLLECTOR_TILE =
            TILES.mekBuilder(COLLECTOR, CollectorTile::new).clientTicker(TileEntityMekanism::tickClient)
                    .serverTicker(TileEntityMekanism::tickServer).withSimple(Capabilities.CONFIG_CARD).build();
    private static final TileEntityTypeRegistryObject<NullifierTile> NULLIFIER_TILE =
            TILES.mekBuilder(NULLIFIER, NullifierTile::new).clientTicker(TileEntityMekanism::tickClient)
                    .serverTicker(TileEntityMekanism::tickServer).withSimple(Capabilities.CONFIG_CARD)
                    .without(Capabilities.ITEM.block(), Capabilities.FLUID.block()).build();

    private LogisticsDeviceBlocks() {
    }

    private static FluidMachineBlock<CollectorTile> collector() {
        var type = new Machine<>(() -> COLLECTOR_TILE, () -> "description.mekenthalpy.vacuumulator");
        type.add(AttributeSideConfig.create(TransmissionType.ITEM, TransmissionType.FLUID), new AttributeGui(() -> COLLECTOR_MENU, null));
        return new FluidMachineBlock<>(type);
    }

    private static FluidMachineBlock<NullifierTile> nullifier() {
        var type = new Machine<>(() -> NULLIFIER_TILE, () -> "description.mekenthalpy.nullifier");
        type.add(AttributeSideConfig.create(TransmissionType.ITEM, TransmissionType.FLUID), new AttributeGui(() -> NULLIFIER_MENU, null));
        return new FluidMachineBlock<>(type) {
            @Override
            protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level world, BlockPos pos,
                                                       Player player, InteractionHand hand, BlockHitResult hit) {
                if (!world.isClientSide() && !player.isSecondaryUseActive() && FluidUtil.getFluidHandler(stack).isPresent()
                        && world.getBlockEntity(pos) instanceof NullifierTile terminal) {
                    if (!IBlockSecurityUtils.INSTANCE.canAccessOrDisplayError(player, world, pos)) {
                        return ItemInteractionResult.FAIL;
                    }
                    return FluidUtil.interactWithFluidHandler(player, hand, terminal.stagingPort())
                            ? ItemInteractionResult.CONSUME : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
                }
                return super.useItemOn(stack, state, world, pos, player, hand, hit);
            }
        };
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        TILES.register(bus);
        MENUS.register(bus);
        DeviceFilters.register(bus);
        bus.addListener(LogisticsDeviceBlocks::capabilities);
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ITEM.block(), NULLIFIER_TILE.get(), NullifierTile::itemPort);
        event.registerBlockEntity(Capabilities.FLUID.block(), NULLIFIER_TILE.get(), NullifierTile::fluidPort);
    }
}
