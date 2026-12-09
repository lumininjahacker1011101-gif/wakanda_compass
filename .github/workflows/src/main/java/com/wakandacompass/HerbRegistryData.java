package com.wakandacompass;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;

/**
 * Registro persistente (por dimensao) das posicoes catalogadas da Heart-Shaped Herb.
 * As posicoes ficam agrupadas por chunk para permitir substituir/atualizar um chunk inteiro.
 */
public class HerbRegistryData extends SavedData {
    private static final String DATA_NAME = "wakandacompass_herbs";
    private static final String TAG_CHUNKS = "chunks";
    private static final String TAG_CHUNK = "c";
    private static final String TAG_POSITIONS = "p";

    private final Long2ObjectOpenHashMap<LongOpenHashSet> byChunk = new Long2ObjectOpenHashMap<>();

    public static HerbRegistryData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(HerbRegistryData::load, HerbRegistryData::new, DATA_NAME);
    }

    public static HerbRegistryData load(CompoundTag tag) {
        HerbRegistryData data = new HerbRegistryData();
        ListTag list = tag.getList(TAG_CHUNKS, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            long chunk = entry.getLong(TAG_CHUNK);
            long[] positions = entry.getLongArray(TAG_POSITIONS);
            if (positions.length > 0) {
                data.byChunk.put(chunk, new LongOpenHashSet(positions));
            }
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Long2ObjectMap.Entry<LongOpenHashSet> e : byChunk.long2ObjectEntrySet()) {
            if (e.getValue().isEmpty()) {
                continue;
            }
            CompoundTag entry = new CompoundTag();
            entry.putLong(TAG_CHUNK, e.getLongKey());
            entry.put(TAG_POSITIONS, new LongArrayTag(e.getValue().toLongArray()));
            list.add(entry);
        }
        tag.put(TAG_CHUNKS, list);
        return tag;
    }

    /** Adiciona uma posicao. Retorna true se era nova (sem duplicar). */
    public boolean add(BlockPos pos) {
        long chunk = ChunkPos.asLong(pos);
        LongOpenHashSet set = byChunk.get(chunk);
        if (set == null) {
            set = new LongOpenHashSet();
            byChunk.put(chunk, set);
        }
        boolean added = set.add(pos.asLong());
        if (added) {
            setDirty();
        }
        return added;
    }

    /** Remove uma posicao. Retorna true se existia. */
    public boolean remove(BlockPos pos) {
        long chunk = ChunkPos.asLong(pos);
        LongOpenHashSet set = byChunk.get(chunk);
        if (set == null) {
            return false;
        }
        boolean removed = set.remove(pos.asLong());
        if (removed) {
            if (set.isEmpty()) {
                byChunk.remove(chunk);
            }
            setDirty();
        }
        return removed;
    }

    /** Substitui todas as posicoes de um chunk pelas encontradas em uma varredura. */
    public void replaceChunk(long chunkKey, LongOpenHashSet found) {
        LongOpenHashSet existing = byChunk.get(chunkKey);
        if (found.isEmpty()) {
            if (existing != null) {
                byChunk.remove(chunkKey);
                setDirty();
            }
            return;
        }
        if (existing == null || !existing.equals(found)) {
            byChunk.put(chunkKey, found);
            setDirty();
        }
    }

    public int size() {
        int total = 0;
        for (LongOpenHashSet set : byChunk.values()) {
            total += set.size();
        }
        return total;
    }

    /**
     * Encontra a flor catalogada mais proxima. Se o chunk da candidata estiver carregado e o bloco
     * nao existir mais, remove-a do registro e tenta a proxima. Nunca carrega chunks.
     */
    @Nullable
    public BlockPos findNearest(ServerLevel level, BlockPos origin) {
        for (int attempt = 0; attempt < 256; attempt++) {
            long best = 0L;
            double bestDist = Double.MAX_VALUE;
            boolean found = false;

            for (LongOpenHashSet set : byChunk.values()) {
                LongIterator it = set.iterator();
                while (it.hasNext()) {
                    long packed = it.nextLong();
                    double dx = BlockPos.getX(packed) - origin.getX();
                    double dy = BlockPos.getY(packed) - origin.getY();
                    double dz = BlockPos.getZ(packed) - origin.getZ();
                    double dist = dx * dx + dy * dy + dz * dz;
                    if (dist < bestDist) {
                        bestDist = dist;
                        best = packed;
                        found = true;
                    }
                }
            }

            if (!found) {
                return null;
            }

            BlockPos candidate = BlockPos.of(best);
            if (isStale(level, candidate)) {
                remove(candidate);
                continue;
            }
            return candidate;
        }
        return null;
    }

    /** True somente se o chunk estiver carregado E o bloco alvo nao estiver mais la. */
    public static boolean isStale(ServerLevel level, BlockPos pos) {
        if (HerbTarget.block() == null) {
            return false;
        }
        if (!level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) {
            return false;
        }
        return !HerbTarget.isTarget(level.getBlockState(pos));
    }
}
