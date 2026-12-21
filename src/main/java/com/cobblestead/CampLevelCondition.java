package com.cobblestead;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;

/** Loot condition "cobblestead:camp_level": the camp here has reached at least this level. */
public record CampLevelCondition(int level) implements LootItemCondition {
    public static final MapCodec<CampLevelCondition> CODEC =
        Codec.intRange(1, 100).fieldOf("level").xmap(CampLevelCondition::new, CampLevelCondition::level);

    @Override
    public LootItemConditionType getType() {
        return Cobblestead.CAMP_LEVEL.get();
    }

    @Override
    public boolean test(LootContext context) {
        // A worker belongs to its Pasture's camp, even when it wanders past the edge.
        if (context.getParamOrNull(LootContextParams.THIS_ENTITY) instanceof PokemonEntity pokemon && pokemon.getTethering() != null) {
            return Halls.levelAt(context.getLevel(), pokemon.getTethering().getPasturePos()) >= level;
        }
        var origin = context.getParamOrNull(LootContextParams.ORIGIN);
        return (origin == null ? 1 : Halls.levelAt(context.getLevel(), BlockPos.containing(origin))) >= level;
    }
}
