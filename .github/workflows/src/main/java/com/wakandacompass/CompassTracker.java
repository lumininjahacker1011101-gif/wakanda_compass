package com.wakandacompass;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Estado de rastreamento por jogador. Cada jogador tem o proprio alvo, entao cada bussola
 * funciona de forma independente no multiplayer. Tudo roda na thread do servidor.
 */
public final class CompassTracker {
    private static final int UPDATE_INTERVAL_TICKS = 10;
    private static final int RESEARCH_INTERVAL_TICKS = 20;
    private static final int HEADER_TICKS = 30;
    private static final int USE_DEBOUNCE_TICKS = 5;

    private static final class Track {
        final ResourceKey<Level> dimension;
        BlockPos target;
        final long startTick;
        long lastSearchTick;

        Track(ResourceKey<Level> dimension, BlockPos target, long tick) {
            this.dimension = dimension;
            this.target = target;
            this.startTick = tick;
            this.lastSearchTick = tick;
        }
    }

    private static final Map<UUID, Track> TRACKS = new HashMap<>();
    private static final Map<UUID, Long> LAST_USE = new HashMap<>();

    private CompassTracker() {
    }

    public static void clearAll() {
        TRACKS.clear();
        LAST_USE.clear();
    }

    public static void forget(UUID player) {
        TRACKS.remove(player);
        LAST_USE.remove(player);
    }

    /** Chamado quando o jogador clica com o botao direito segurando a bussola. */
    public static void activate(ServerPlayer player) {
        long now = player.server.getTickCount();
        Long last = LAST_USE.get(player.getUUID());
        if (last != null && now - last < USE_DEBOUNCE_TICKS) {
            return; // evita disparar duas vezes (mao principal + secundaria)
        }
        LAST_USE.put(player.getUUID(), now);

        if (HerbTarget.block() == null) {
            TRACKS.remove(player.getUUID());
            send(player, Component.literal("Bloco " + HerbTarget.BLOCK_ID + " n\u00e3o encontrado. O Palladium e o addon do Pantera Negra est\u00e3o instalados?")
                    .withStyle(ChatFormatting.RED));
            return;
        }

        ServerLevel level = player.serverLevel();
        BlockPos nearest = HerbRegistryData.get(level).findNearest(level, player.blockPosition());
        if (nearest == null) {
            TRACKS.remove(player.getUUID());
            send(player, Component.literal("Nenhuma Heart-Shaped Herb catalogada. Explore o mundo para descobrir novas flores.")
                    .withStyle(ChatFormatting.YELLOW));
            return;
        }

        Track track = new Track(level.dimension(), nearest, now);
        TRACKS.put(player.getUUID(), track);
        sendStatus(player, track, now);
    }

    /** Atualiza a direcao/distancia dos jogadores que estao segurando a bussola. */
    public static void tick(MinecraftServer server) {
        long now = server.getTickCount();
        if (TRACKS.isEmpty() || now % UPDATE_INTERVAL_TICKS != 0) {
            return;
        }

        Iterator<Map.Entry<UUID, Track>> it = TRACKS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Track> entry = it.next();
            Track track = entry.getValue();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());

            if (player == null
                    || !(HerbTarget.isCompass(player.getMainHandItem()) || HerbTarget.isCompass(player.getOffhandItem()))
                    || !player.level().dimension().equals(track.dimension)) {
                it.remove(); // soltou a bussola, saiu do servidor ou mudou de dimensao
                continue;
            }

            ServerLevel level = player.serverLevel();
            HerbRegistryData data = HerbRegistryData.get(level);

            boolean needSearch = now - track.lastSearchTick >= RESEARCH_INTERVAL_TICKS
                    || HerbRegistryData.isStale(level, track.target);
            if (needSearch) {
                BlockPos nearest = data.findNearest(level, player.blockPosition());
                track.lastSearchTick = now;
                if (nearest == null) {
                    send(player, Component.literal("Nenhuma Heart-Shaped Herb catalogada. Explore o mundo para descobrir novas flores.")
                            .withStyle(ChatFormatting.YELLOW));
                    it.remove();
                    continue;
                }
                track.target = nearest;
            }

            sendStatus(player, track, now);
        }
    }

    private static void sendStatus(ServerPlayer player, Track track, long now) {
        BlockPos t = track.target;
        double dx = t.getX() + 0.5 - player.getX();
        double dy = t.getY() + 0.5 - player.getY();
        double dz = t.getZ() + 0.5 - player.getZ();
        long distance = Math.round(Math.sqrt(dx * dx + dy * dy + dz * dz));

        if (distance <= 2) {
            send(player, Component.literal("Flor de Wakanda ao seu alcance!").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
            return;
        }

        double angle = DirectionUtil.compassAngle(dx, dz);
        String name = DirectionUtil.cardinalName(angle);
        String arrow = DirectionUtil.relativeArrow(angle, DirectionUtil.headingFromYaw(player.getYRot()));

        MutableComponent msg;
        if (now - track.startTick < HEADER_TICKS) {
            msg = Component.literal("Flor de Wakanda encontrada! ").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)
                    .append(Component.literal(arrow + " " + name).withStyle(ChatFormatting.LIGHT_PURPLE))
                    .append(Component.literal(" | ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(Component.literal(distance + " blocos").withStyle(ChatFormatting.AQUA));
        } else {
            msg = Component.literal(arrow + " " + name).withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD)
                    .append(Component.literal(" | ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(Component.literal(distance + " blocos").withStyle(ChatFormatting.AQUA))
                    .append(Component.literal(" | ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(Component.literal("X: " + t.getX() + " Y: " + t.getY() + " Z: " + t.getZ()).withStyle(ChatFormatting.WHITE));
        }
        send(player, msg);
    }

    private static void send(ServerPlayer player, Component message) {
        player.displayClientMessage(message, true); // true = action bar (nao enche o chat)
    }
}
