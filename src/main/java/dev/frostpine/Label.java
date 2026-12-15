package dev.frostpine;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record Label(String message, String sender) {
    public static final Codec<Label> CODEC = RecordCodecBuilder.create(builder -> builder.group(
            Codec.string(0, 64).fieldOf("message").forGetter(Label::message),
            Codec.string(0, 24).fieldOf("sender").forGetter(Label::sender)
    ).apply(builder, Label::new));
}
