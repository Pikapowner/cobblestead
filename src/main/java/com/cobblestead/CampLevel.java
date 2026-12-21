package com.cobblestead;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.ResourceLocation;

/** One file of data/<namespace>/cobblestead/camp_levels/: what a level costs, which jobs it opens and what it says it improves. */
public record CampLevel(int level, Component name, List<Milestone> advancements, List<Need> buildings, List<Need> supplies,
                        List<String> unlocks, Optional<Component> improves) {
    /** An advancement a member must have, such as a badge. */
    public record Milestone(ResourceLocation id, Optional<Component> name) {
        static final Codec<Milestone> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("id").forGetter(Milestone::id),
            ComponentSerialization.CODEC.optionalFieldOf("name").forGetter(Milestone::name)
        ).apply(i, Milestone::new));
    }

    public static final Codec<CampLevel> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.intRange(1, 100).fieldOf("level").forGetter(CampLevel::level),
        ComponentSerialization.CODEC.fieldOf("name").forGetter(CampLevel::name),
        Milestone.CODEC.listOf().optionalFieldOf("advancements", List.of()).forGetter(CampLevel::advancements),
        Need.codec("block", true).listOf().optionalFieldOf("buildings", List.of()).forGetter(CampLevel::buildings),
        Need.codec("item", false).listOf().optionalFieldOf("supplies", List.of()).forGetter(CampLevel::supplies),
        Codec.STRING.listOf().optionalFieldOf("unlocks", List.of()).forGetter(CampLevel::unlocks),
        ComponentSerialization.CODEC.optionalFieldOf("improves").forGetter(CampLevel::improves)
    ).apply(i, CampLevel::new));
}
