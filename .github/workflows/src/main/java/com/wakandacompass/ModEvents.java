package com.wakandacompass;

import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

/** Todos os handlers do Forge event bus (somente servidor logico). */
public final class ModEvents {
    /** Intervalo (ticks) para reenfileirar chunks proximos dos jogadores. */
    private static final int NEARBY_RESCAN_INTERVAL = 200;
    private static final int NEARBY_RESCAN_RADIUS = 4;

    private ModEvents() {
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        HerbTarget.resetCache();
        if (HerbTarget.block() == null) {
            WakandaCompassMod.LOGGER.warn("[WakandaCompass] Bloco {} nao encontrado: catalogacao desativada ate o Palladium/addon estar instalado.", HerbTarget.BLOCK_ID);
        } else {
            WakandaCompassMod.LOGGER.info("[WakandaCompass] Rastreando o bloco {}.", HerbTarget.BLOCK_ID);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ChunkScanner.clear();
        CompassTracker.clearAll();
        HerbTarget.resetCache();
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        CompassTracker.forget(event.getEntity().getUUID());
    }

    // ---------------------------------------------------------------- catalogacao

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || HerbTarget.block() == null) {
            return;
        }
        // Apenas enfileira; a varredura real e distribuida em onServerTick.
        ChunkScanner.enqueue(level.dimension(), event.getChunk().getPos().toLong());
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }

        if (HerbTarget.block() != null) {
            if (server.getTickCount() % NEARBY_RESCAN_INTERVAL == 0) {
                for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                    enqueueAround(player.serverLevel(), player.chunkPosition(), NEARBY_RESCAN_RADIUS);
                }
            }
            for (ServerLevel level : server.getAllLevels()) {
                ChunkScanner.process(level);
            }
        }

        CompassTracker.tick(server);
    }

    private static void enqueueAround(ServerLevel level, ChunkPos center, int radius) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                int cx = center.x + dx;
                int cz = center.z + dz;
                if (level.hasChunk(cx, cz)) {
                    ChunkScanner.enqueue(level.dimension(), ChunkPos.asLong(cx, cz));
                }
            }
        }
    }

    @SubscribeEvent
    public static void onBlockPlaced(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof ServerLevel level && HerbTarget.isTarget(event.getPlacedBlock())) {
            HerbRegistryData.get(level).add(event.getPos().immutable());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBlockBroken(BlockEvent.BreakEvent event) {
        if (event.isCanceled()) {
            return;
        }
        if (event.getLevel() instanceof ServerLevel level && HerbTarget.isTarget(event.getState())) {
            HerbRegistryData.get(level).remove(event.getPos());
        }
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level) || HerbTarget.block() == null) {
            return;
        }
        HerbRegistryData data = null;
        for (BlockPos pos : event.getAffectedBlocks()) {
            if (HerbTarget.isTarget(level.getBlockState(pos))) {
                if (data == null) {
                    data = HerbRegistryData.get(level);
                }
                data.remove(pos);
            }
        }
    }

    // ---------------------------------------------------------------- bussola

    @SubscribeEvent
    public static void onUseCompass(PlayerInteractEvent.RightClickItem event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!HerbTarget.isCompass(event.getItemStack())) {
            return;
        }
        CompassTracker.activate(player);
    }

    // ---------------------------------------------------------------- comandos de diagnostico

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("wakandacompass")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("info").executes(ctx -> {
                    ServerLevel level = ctx.getSource().getLevel();
                    final String dimName = level.dimension().location().toString();
                    int herbs = HerbRegistryData.get(level).size();
                    int pending = ChunkScanner.pendingCount(level.dimension());
                    boolean present = HerbTarget.block() != null;
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            "Wakanda Compass | dimens\u00e3o " + dimName + ": " + herbs
                                    + " flor(es) catalogada(s), " + pending + " chunk(s) na fila. Bloco alvo "
                                    + (present ? "presente" : "AUSENTE") + "."), false);
                    return herbs;
                }))
                .then(Commands.literal("rescan").executes(ctx -> {
                    ServerLevel level = ctx.getSource().getLevel();
                    ChunkPos center = new ChunkPos(BlockPos.containing(ctx.getSource().getPosition()));
                    enqueueAround(level, center, 8);
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            "Wakanda Compass | chunks carregados num raio de 8 chunks foram enfileirados para varredura."), false);
                    return 1;
                })));
    }
}
