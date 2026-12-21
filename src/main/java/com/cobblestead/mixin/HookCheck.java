package com.cobblestead.mixin;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Records whether Cobbleworkers still has the code we hook, so an update that moves the code is reported, not hidden. */
public final class HookCheck implements IMixinConfigPlugin {
    private static final String KEY = "cobblestead.hooked"; // Cobblestead.HOOKED, not loadable this early

    @Override
    public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {
        // Looks for the call our mixin wraps. (After the fact is too late: MixinExtras applies its changes last.)
        for (MethodNode method : node.methods) {
            if (!method.name.equals("tickPokemon")) continue;
            for (var insn : method.instructions) {
                if (insn instanceof MethodInsnNode call && call.name.equals("jobsForPokemon")
                    && call.desc.equals("(Lcom/cobblemon/mod/common/entity/pokemon/PokemonEntity;J)Ljava/util/List;")) {
                    System.setProperty(KEY, "true");
                }
            }
        }
    }

    @Override public void onLoad(String mixinPackage) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public boolean shouldApplyMixin(String target, String mixin) { return true; }
    @Override public void acceptTargets(Set<String> mine, Set<String> others) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
}
