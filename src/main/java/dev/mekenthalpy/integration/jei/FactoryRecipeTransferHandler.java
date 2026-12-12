package dev.mekenthalpy.integration.jei;

import cofh.thermal.lib.util.recipes.ThermalRecipe;
import dev.mekenthalpy.integration.thermal.FactoryRecipeTransfer;
import dev.mekenthalpy.integration.thermal.FactoryRecipeTransferPackets;
import dev.mekenthalpy.menu.RedstoneFactoryMenu;
import java.util.Optional;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;

final class FactoryRecipeTransferHandler<R> implements IRecipeTransferHandler<RedstoneFactoryMenu, R> {
    private final RecipeType<R> type;
    private final IRecipeTransferHandlerHelper errors;

    FactoryRecipeTransferHandler(RecipeType<R> type, IRecipeTransferHandlerHelper errors) {
        this.type = type;
        this.errors = errors;
    }

    @Override
    public Class<RedstoneFactoryMenu> getContainerClass() {
        return RedstoneFactoryMenu.class;
    }

    @Override
    public Optional<MenuType<RedstoneFactoryMenu>> getMenuType() {
        return Optional.of(RedstoneFactoryMenu.TYPE.get());
    }

    @Override
    public RecipeType<R> getRecipeType() {
        return type;
    }

    @Override
    public IRecipeTransferError transferRecipe(RedstoneFactoryMenu menu, R recipe, IRecipeSlotsView recipeSlots,
                                                Player player, boolean maxTransfer, boolean doTransfer) {
        if (!(recipe instanceof ThermalRecipe thermal) || !type.getUid().getPath().equals(menu.variant().process().machine())) {
            return errors.createInternalError();
        }
        var connection = Minecraft.getInstance().getConnection();
        if (connection == null || !FactoryRecipeTransferPackets.available(connection.getConnection())) {
            return errors.createUserErrorWithTooltip(Component.translatable("message.mekenthalpy.factory_recipe_transfer.server"));
        }
        boolean allowSharedMove = FactoryRecipeTransferPackets.supportsSharedMove(connection.getConnection());
        var result = FactoryRecipeTransfer.preview(menu, player, thermal, allowSharedMove);
        if (result == FactoryRecipeTransfer.Result.NOT_APPLICABLE) {
            return errors.createInternalError();
        }
        if (result != FactoryRecipeTransfer.Result.OK) {
            return errors.createUserErrorWithTooltip(result.message());
        }
        if (doTransfer) {
            FactoryRecipeTransferPackets.send(menu.containerId, thermal.getId(), FactoryRecipeTransfer.fingerprint(thermal),
                    maxTransfer, allowSharedMove);
        }
        return null;
    }
}

