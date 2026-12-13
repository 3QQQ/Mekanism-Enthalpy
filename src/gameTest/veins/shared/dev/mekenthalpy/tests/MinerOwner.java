package dev.mekenthalpy.tests;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.common.NeoForgeEventHandler;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

final class MinerOwner {
    private MinerOwner() {}

    static FakePlayer create(GameTestHelper test) {
        var owner = new FakePlayer(test.getLevel(), new GameProfile(UUID.randomUUID(), "MinerTester"));
        // MEK looks up the owner's name. GameTestServer lacks a GameProfileCache, and no real client
        // has negotiated IE's login payload, so prime only NeoForge's username cache.
        new NeoForgeEventHandler().playerLogin(new PlayerEvent.PlayerLoggedInEvent(owner));
        return owner;
    }
}
