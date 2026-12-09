package dev.mekenthalpy.client;

import dev.mekenthalpy.machine.EnthalpyConfigurableTile;
import dev.mekenthalpy.menu.MachineAugmentControl;
import mekanism.client.gui.IGuiWrapper;
import mekanism.client.gui.element.tab.GuiSortingTab;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.neoforged.neoforge.network.PacketDistributor;

public final class FactorySortingTab extends GuiSortingTab {
    private final EnthalpyConfigurableTile factory;
    private final MekanismTileContainer<?> menu;

    FactorySortingTab(IGuiWrapper gui, EnthalpyConfigurableTile factory, MekanismTileContainer<?> menu) {
        // The native widget's click and sorting-state reads are adapted to the actual MKE factory.
        super(gui, null);
        this.factory = factory;
        this.menu = menu;
    }

    public boolean isSorting() {
        return factory.isSorting();
    }

    @Override
    public void onClick(double mouseX, double mouseY, int button) {
        PacketDistributor.sendToServer(new MachineAugmentControl.SortToggle(menu.containerId));
    }
}
