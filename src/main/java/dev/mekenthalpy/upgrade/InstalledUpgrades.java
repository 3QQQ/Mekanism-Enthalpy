package dev.mekenthalpy.upgrade;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.world.item.ItemStack;

// The stacks are owned by this attachment. Callers receive copies through MachineUpgrades.
record InstalledUpgrades(Optional<ItemStack> component, List<Socket> augments) {
    static final InstalledUpgrades EMPTY = new InstalledUpgrades(Optional.empty(), List.of());
    private static final int FORMAT_VERSION = 2;
    static final Codec<InstalledUpgrades> CODEC = RecordCodecBuilder.create(builder -> builder.group(
            Codec.intRange(1, FORMAT_VERSION).fieldOf("version").forGetter(state -> FORMAT_VERSION),
            ItemStack.SINGLE_ITEM_CODEC.optionalFieldOf("component").forGetter(InstalledUpgrades::component),
            Socket.CODEC.listOf(0, MachineUpgrades.AUGMENT_SLOT_COUNT)
                    .validate(sockets -> sockets.stream().map(Socket::index).distinct().count() == sockets.size()
                            ? DataResult.success(sockets) : DataResult.error(() -> "Duplicate augment slot indices"))
                    .fieldOf("augments").forGetter(InstalledUpgrades::augments)
    ).apply(builder, InstalledUpgrades::read));

    private static InstalledUpgrades read(int version, Optional<ItemStack> component, List<Socket> augments) {
        var installed = new InstalledUpgrades(component, augments);
        if (version != 1 || !installed.augmentAt(MachineUpgrades.EJECTION_SOCKET).isEmpty()) {
            return installed;
        }
        // Keep the original stack, including any custom item data. Extra legacy copies remain recoverable.
        for (var socket : installed.augments()) {
            if (MachineUpgrades.isBulkEjectionAugment(socket.stack())) {
                var migrated = new ArrayList<>(installed.augments());
                migrated.remove(socket);
                migrated.add(new Socket(MachineUpgrades.EJECTION_SOCKET, socket.stack()));
                return new InstalledUpgrades(component, migrated);
            }
        }
        return installed;
    }

    InstalledUpgrades {
        augments = augments.stream().sorted(Comparator.comparingInt(Socket::index)).toList();
    }

    boolean isEmpty() {
        return component.isEmpty() && augments.isEmpty();
    }

    ItemStack augmentAt(int slot) {
        return augments.stream().filter(socket -> socket.index == slot).map(Socket::stack).findFirst().orElse(ItemStack.EMPTY);
    }

    record Socket(int index, ItemStack stack) {
        static final Codec<Socket> CODEC = RecordCodecBuilder.create(builder -> builder.group(
                Codec.intRange(0, MachineUpgrades.AUGMENT_SLOT_COUNT - 1).fieldOf("slot").forGetter(Socket::index),
                ItemStack.SINGLE_ITEM_CODEC.fieldOf("stack").forGetter(Socket::stack)
        ).apply(builder, Socket::new));
    }
}
