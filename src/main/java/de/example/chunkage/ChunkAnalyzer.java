package de.example.chunkage;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * Heuristische Bewertung eines Chunks anhand ausschliesslich clientseitig sichtbarer Bloecke.
 *
 * WICHTIG: Das Ergebnis ist eine Wahrscheinlichkeitsabschaetzung, kein Beweis. Ausgewachsene
 * Pflanzen koennen auch durch Spieler, Dorf-Generierung oder Knochenmehl entstehen.
 * Die Indikatoren sind teilweise korreliert, daher sind die Schwellen bewusst hoch.
 */
public final class ChunkAnalyzer {

    /** Mindestpunktzahl, damit ein Chunk als "wahrscheinlich lange geladen" gilt. */
    public static final int MIN_SCORE = 5;
    /** Mindestanzahl verschiedener Indikatoren. */
    public static final int MIN_INDICATORS = 2;
    /** Maximal angezeigte Punktzahl (fuer die Farbintensitaet). */
    public static final int MAX_SCORE = 10;

    public record Result(boolean likely, int score, int indicators, int minY, int maxY) {
        public static final Result NONE = new Result(false, 0, 0, 0, 0);
    }

    private ChunkAnalyzer() {}

    /** Schneller Vorfilter: kommen in einer Section ueberhaupt relevante Bloecke vor? */
    private static boolean isCandidate(BlockState state) {
        return state.is(Blocks.KELP)
                || state.getBlock() instanceof CropBlock
                || state.getBlock() instanceof StemBlock
                || state.getBlock() instanceof NetherWartBlock;
    }

    public static Result analyze(LevelChunk chunk) {
        LevelChunkSection[] sections = chunk.getSections();

        int kelpHeads = 0;
        int kelpHeadsMax = 0;   // Kelp-Kopf mit Age 25: entsteht nicht bei der Weltgenerierung, nur durch Wachstum
        int crops = 0;
        int cropsMature = 0;
        int otherMature = 0;    // Kuerbis-/Melonenstiele, Netherwarzen
        int minY = Integer.MAX_VALUE;
        int maxY = Integer.MIN_VALUE;

        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            // Leere Sections und Sections ohne Kandidaten werden ohne Block-Iteration uebersprungen.
            if (section == null || section.hasOnlyAir() || !section.maybeHas(ChunkAnalyzer::isCandidate)) {
                continue;
            }
            int baseY = chunk.getSectionYFromSectionIndex(i) << 4;

            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        BlockState state = section.getBlockState(x, y, z);
                        if (!isCandidate(state)) continue;

                        boolean evidence = false;

                        if (state.is(Blocks.KELP)) {
                            kelpHeads++;
                            if (state.getValue(BlockStateProperties.AGE_25) >= 25) {
                                kelpHeadsMax++;
                                evidence = true;
                            }
                        } else if (state.getBlock() instanceof CropBlock crop) {
                            crops++;
                            if (crop.isMaxAge(state)) {
                                cropsMature++;
                                evidence = true;
                            }
                        } else if (state.getBlock() instanceof StemBlock) {
                            if (state.getValue(StemBlock.AGE) >= 7) {
                                otherMature++;
                                evidence = true;
                            }
                        } else if (state.getBlock() instanceof NetherWartBlock) {
                            if (state.getValue(NetherWartBlock.AGE) >= 3) {
                                otherMature++;
                                evidence = true;
                            }
                        }

                        if (evidence) {
                            int by = baseY + y;
                            if (by < minY) minY = by;
                            if (by > maxY) maxY = by;
                        }
                    }
                }
            }
        }

        int score = 0;
        int indicators = 0;

        // 1) Viele voll ausgewachsene Kelp-Koepfe
        int p = tier(kelpHeadsMax, 8, 24, 48);
        if (p > 0) { score += p; indicators++; }

        // 2) Fast alle Kelp-Koepfe sind ausgewachsen (Saettigung)
        if (kelpHeads >= 8 && kelpHeadsMax >= kelpHeads * 0.85) { score += 1; indicators++; }

        // 3) Viele voll ausgewachsene Feldfruechte
        p = tier(cropsMature, 24, 64, 160);
        if (p > 0) { score += p; indicators++; }

        // 4) Fast alle Feldfruechte sind ausgewachsen (Saettigung)
        if (crops >= 32 && cropsMature >= crops * 0.9) { score += 1; indicators++; }

        // 5) Viele ausgewachsene Stiele / Netherwarzen
        if (otherMature >= 12) { score += 2; indicators++; }

        if (score > MAX_SCORE) score = MAX_SCORE;

        boolean likely = indicators >= MIN_INDICATORS && score >= MIN_SCORE;
        if (!likely) return Result.NONE;
        return new Result(true, score, indicators, minY, maxY);
    }

    /** Stufenpunkte: 0 / 2 / 3 / 4. */
    private static int tier(int value, int t1, int t2, int t3) {
        if (value >= t3) return 4;
        if (value >= t2) return 3;
        if (value >= t1) return 2;
        return 0;
    }
}
