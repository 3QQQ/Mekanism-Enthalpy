package dev.mekenthalpy.explosive;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

public enum Payload implements StringRepresentable {
    ENDER("ender"), GLOWSTONE("glowstone"), REDSTONE("redstone"), SLIME("slime"),
    FIRE("fire"), ICE("ice"), LIGHTNING("lightning"), EARTH("earth"),
    PHYTO("phyto"), NUKE("nuke"), STANDARD("explosive");

    static final Codec<Payload> CODEC = StringRepresentable.fromEnum(Payload::values);
    public final String id;

    Payload(String id) {
        this.id = id;
    }

    @Override
    public String getSerializedName() {
        return id;
    }

    public boolean hasBlock() {
        return this != STANDARD;
    }

}
