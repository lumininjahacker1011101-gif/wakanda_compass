package com.wakandacompass;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Fila de varredura distribuida ao longo dos ticks. Chunks sao apenas enfileirados pelos eventos;
 * a varredura acontece na thread do servidor com orcamento de chunks e de tempo por tick.
 * Nunca forca carregamento de chunks.
 */
public final class ChunkScanner {
    private static final int MAX_CHUNKS_PER_TICK = 8;
    private static final long MAX_NANOS_PER_TICK = 1_500_000L; // 1,5 ms por dimensao por tick
    private static final int MAX_PENDING = 30_000;

    private static final Map<ResourceKey<Level>, Queue<Long>> QUEUES = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Set<Long>> PENDING = new ConcurrentHashMap<>();

    private ChunkScanner() {
    }

    public static void enqueue(ResourceKey<Level> dimension, long chunkKey) {
        Set<Long> pending = PENDING.computeIfAbsent(dimension, k -> ConcurrentHashMap.newKeySet());
        if (pending.size() >= MAX_PENDING) {
            return;
        }
        if (pending.add(chunkKey)) {
            QUEUES.computeIfAbsent(dimension, k -> new ConcurrentLinkedQueue<>()).add(chunkKey);
        }
    }

    public static int pendingCount(ResourceKey<Level> dimension) {
        Set<Long> pending = PENDING.get(dimension);
        return pending == null ? 0 : pending.size();
    }

    public static void clear() {
        QUEUES.clear();
        PENDING.clear();
    }

    /** Processa alguns chunks da fila desta dimensao. Chamado uma vez por tick. */
    public static void process(ServerLevel level) {
        Block target = HerbTarget.block();
        if (target == null) {
            return;
        }
        Queue<Long> queue = QUEUES.get(level.dimension());
        if (queue == null || queue.isEmpty()) {
            return;
        }
        Set<Long> pending = PENDING.get(level.dimension());
        HerbRegistryData data = HerbRegistryData.get(level);

        long start = System.nanoTime();
        int processed = 0;
        while (processed < MAX_CHUNKS_PER_TICK && System.nanoTime() - start < MAX_NANOS_PER_TICK) {
            Long key = queue.poll();
            if (key == null) {
                break;
            }
            if (pending != null) {
                pending.remove(key);
            }
            processed++;

            ChunkPos pos = new ChunkPos(key);
            // getChunkNow nao carrega nem gera chunks: retorna null se nao estiver totalmente carregado.
            LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
            if (chunk == null) {
                continue;
            }
            data.replaceChunk(key, scan(chunk, target));
        }
    }

    /** Varre apenas as secoes que (segundo a paleta) podem conter o bloco alvo. */
    public static LongOpenHashSet scan(LevelChunk chunk, Block target) {
        LongOpenHashSet found = new LongOpenHashSet();
        LevelChunkSection[] sections = chunk.getSections();
        int minSection = chunk.getMinSection();
        ChunkPos cp = chunk.getPos();
        int minX = cp.getMinBlockX();
        int minZ = cp.getMinBlockZ();
        net.minecraft.core.BlockPos.MutableBlockPos mutable = new net.minecraft.core.BlockPos.MutableBlockPos();

        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            if (section == null || section.hasOnlyAir()) {
                continue;
            }
            if (!section.maybeHas(state -> state.is(target))) {
                continue;
            }
            int baseY = SectionPos.sectionToBlockCoord(minSection + i);
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        if (section.getBlockState(x, y, z).is(target)) {
                            mutable.set(minX + x, baseY + y, minZ + z);
                            found.add(mutable.asLong());
                        }
                    }
                }
            }
        }
        return found;
    }
}
