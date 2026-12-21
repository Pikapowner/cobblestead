package com.cobblestead;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

/** "16 of #cobblemon:berries": blocks to build near the hall, or items to deliver to it. */
public record Need(String target, int count, Map<String, String> properties, Optional<Component> name) {
    static Codec<Need> codec(String field, boolean block) {
        Codec<String> target = Codec.STRING.validate(id -> {
            ResourceLocation key = ResourceLocation.tryParse(id.startsWith("#") ? id.substring(1) : id);
            if (key == null) return DataResult.error(() -> "Not an id: " + id);
            if (id.startsWith("#")) return DataResult.success(id);
            boolean exists = block ? BuiltInRegistries.BLOCK.containsKey(key) : BuiltInRegistries.ITEM.containsKey(key);
            return exists ? DataResult.success(id) : DataResult.error(() -> "Unknown " + field + ": " + id);
        });
        return RecordCodecBuilder.create(i -> i.group(
            target.fieldOf(field).forGetter(Need::target),
            Codec.intRange(1, 100_000).fieldOf("count").forGetter(Need::count),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("properties", Map.of()).forGetter(Need::properties),
            ComponentSerialization.CODEC.optionalFieldOf("name").forGetter(Need::name)
        ).apply(i, Need::new));
    }

    private boolean isTag() {
        return target.startsWith("#");
    }

    private ResourceLocation id() {
        return ResourceLocation.parse(isTag() ? target.substring(1) : target);
    }

    /** Items that stand for a target in the screen: itself, or everything in its tag. */
    public static List<ItemStack> icons(String target, boolean block) {
        ResourceLocation id = ResourceLocation.parse(target.startsWith("#") ? target.substring(1) : target);
        Stream<Item> items;
        if (!target.startsWith("#")) items = Stream.of(block ? BuiltInRegistries.BLOCK.get(id).asItem() : BuiltInRegistries.ITEM.get(id));
        else if (block) items = BuiltInRegistries.BLOCK.getTag(TagKey.create(Registries.BLOCK, id)).stream().flatMap(HolderSet::stream).map(b -> b.value().asItem());
        else items = BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, id)).stream().flatMap(HolderSet::stream).map(Holder::value);
        return items.filter(item -> item != Items.AIR).distinct().map(ItemStack::new).toList();
    }

    public boolean matches(ItemStack stack) {
        return isTag() ? stack.is(TagKey.create(Registries.ITEM, id())) : stack.is(BuiltInRegistries.ITEM.get(id()));
    }

    public boolean matches(BlockState state) {
        if (!(isTag() ? state.is(TagKey.create(Registries.BLOCK, id())) : state.is(BuiltInRegistries.BLOCK.get(id())))) return false;
        for (var wanted : properties.entrySet()) {
            var property = state.getBlock().getStateDefinition().getProperty(wanted.getKey());
            if (property == null || !state.getValue(property).toString().equalsIgnoreCase(wanted.getValue())) return false;
        }
        // A plant two blocks tall counts once
        var half = state.getBlock().getStateDefinition().getProperty("half");
        return half == null || properties.containsKey("half") || !state.getValue(half).toString().equalsIgnoreCase("upper");
    }

    public Component label() {
        if (name.isPresent()) return name.get();
        if (isTag()) return Component.literal(target);
        ResourceLocation id = id();
        return BuiltInRegistries.ITEM.containsKey(id)
            ? BuiltInRegistries.ITEM.get(id).getDescription() : BuiltInRegistries.BLOCK.get(id).getName();
    }
}
