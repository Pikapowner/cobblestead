package com.cobblestead;

import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Server -> client: what the Camp Hall's screen shows. {@code next} is empty at the last level. */
public record HallView(BlockPos hall, int level, Component name, int lastLevel, Optional<Goal> next) implements CustomPacketPayload {
    /** What a line asks for: an advancement, blocks around the hall, or items to hand in. */
    public enum Kind { MILESTONE, BUILD, DELIVER }

    /** One line of the checklist. {@code target} is a block or item id, or a #tag; {@code icon} is only set for milestones. */
    public record Line(Kind kind, String target, ItemStack icon, Component text, int have, int need) {
        static final StreamCodec<RegistryFriendlyByteBuf, Line> CODEC = StreamCodec.composite(
            ByteBufCodecs.idMapper(i -> Kind.values()[i], Kind::ordinal), Line::kind,
            ByteBufCodecs.STRING_UTF8, Line::target,
            ItemStack.OPTIONAL_STREAM_CODEC, Line::icon,
            ComponentSerialization.STREAM_CODEC, Line::text,
            ByteBufCodecs.VAR_INT, Line::have,
            ByteBufCodecs.VAR_INT, Line::need,
            Line::new);

        public boolean done() {
            return have >= need;
        }
    }

    /** The next level: what it needs, the jobs it opens and what it improves. */
    public record Goal(int level, Component name, List<Line> lines, Optional<Component> opens, Optional<Component> improves) {
        static final StreamCodec<RegistryFriendlyByteBuf, Goal> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Goal::level,
            ComponentSerialization.STREAM_CODEC, Goal::name,
            Line.CODEC.apply(ByteBufCodecs.list()), Goal::lines,
            ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs::optional), Goal::opens,
            ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs::optional), Goal::improves,
            Goal::new);

        public boolean ready() {
            return lines.stream().allMatch(Line::done);
        }
    }

    public static final Type<HallView> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Cobblestead.MOD_ID, "hall"));
    public static final StreamCodec<RegistryFriendlyByteBuf, HallView> CODEC = StreamCodec.composite(
        BlockPos.STREAM_CODEC, HallView::hall,
        ByteBufCodecs.VAR_INT, HallView::level,
        ComponentSerialization.STREAM_CODEC, HallView::name,
        ByteBufCodecs.VAR_INT, HallView::lastLevel,
        Goal.CODEC.apply(ByteBufCodecs::optional), HallView::next,
        HallView::new);

    @Override
    public Type<HallView> type() {
        return TYPE;
    }
}
