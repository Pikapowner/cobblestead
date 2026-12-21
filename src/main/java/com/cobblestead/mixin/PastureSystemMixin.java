package com.cobblestead.mixin;

import accieo.cobbleworkers.job.definition.Job;
import accieo.cobbleworkers.systems.PastureSystem;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblestead.JobGate;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Cobbleworkers asks which jobs a Pokémon can do; we drop the ones its camp hasn't unlocked. */
@Mixin(value = PastureSystem.class, remap = false)
public abstract class PastureSystemMixin {
    @ModifyExpressionValue(
        method = "tickPokemon",
        at = @At(value = "INVOKE", target = "Laccieo/cobbleworkers/systems/PastureSystem;jobsForPokemon(Lcom/cobblemon/mod/common/entity/pokemon/PokemonEntity;J)Ljava/util/List;"),
        remap = false, require = 0)
    private List<Job> cobblestead$onlyUnlocked(List<Job> jobs, Level level, BlockPos pasture, PokemonEntity worker) {
        return JobGate.filter(jobs, level, pasture, worker);
    }
}
