package de.example.chunkage;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ChunkAgeHighlighterClient implements ClientModInitializer {
    public static final String MOD_ID = "chunkage";

    /** Zeitbudget pro Tick fuer Chunk-Analysen (verhindert FPS-Einbrueche). */
    private static final long BUDGET_NANOS = 1_500_000L; // 1,5 ms
    /** Alle N Ticks wird nach neuen/zu pruefenden Chunks gesucht. */
    private static final int SCHEDULE_INTERVAL_TICKS = 20;
    /** Ein Chunk wird hoechstens alle N Ticks erneut analysiert (Echtzeit-Aktualisierung). */
    private static final int RESCAN_INTERVAL_TICKS = 100; // 5 s
    private static final int MAX_RADIUS = 16;

    public static boolean enabled = true;

    /** Ergebnisse (nur "wahrscheinlich lange geladene" Chunks), Key = Chunk-Koordinaten als long. */
    private static final Map<Long, ChunkAnalyzer.Result> RESULTS = new HashMap<>();
    private static final Map<Long, Integer> LAST_SCAN = new HashMap<>();
    private static final Deque<Long> QUEUE = new ArrayDeque<>();
    private static final Set<Long> QUEUED = new HashSet<>();

    private static KeyMapping toggleKey;
    private static ClientLevel lastLevel;
    private static int tick = 0;

    public static Map<Long, ChunkAnalyzer.Result> results() {
        return RESULTS;
    }

    public static long key(int cx, int cz) {
        return ((long) cx & 0xFFFFFFFFL) | ((long) cz << 32);
    }

    public static int keyX(long key) {
        return (int) key;
    }

    public static int keyZ(long key) {
        return (int) (key >> 32);
    }

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath(MOD_ID, "main"));

        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.chunkage.toggle",
                InputConstants.Type.KEYSYM,
                InputConstants.KEY_K,
                category));

        ClientTickEvents.END_CLIENT_TICK.register(ChunkAgeHighlighterClient::onTick);
        ChunkRenderer.register();
    }

    private static void onTick(Minecraft mc) {
        while (toggleKey.consumeClick()) {
            enabled = !enabled;
            if (enabled) tick = SCHEDULE_INTERVAL_TICKS; // sofort neu bewerten
            if (mc.player != null) {
                mc.player.displayClientMessage(
                        Component.translatable(enabled ? "chunkage.message.on" : "chunkage.message.off")
                                .withStyle(enabled ? ChatFormatting.GREEN : ChatFormatting.RED),
                        true);
            }
        }

        ClientLevel level = mc.level;
        if (level != lastLevel) { // Welt-/Dimensionswechsel oder Disconnect
            reset();
            lastLevel = level;
        }
        if (!enabled || level == null || mc.player == null) return;

        tick++;
        if (tick % SCHEDULE_INTERVAL_TICKS == 0) {
            schedule(mc, level);
        }
        process(level);
    }

    private static void schedule(Minecraft mc, ClientLevel level) {
        int radius = Math.min(mc.options.renderDistance().get(), MAX_RADIUS);
        int pcx = mc.player.blockPosition().getX() >> 4;
        int pcz = mc.player.blockPosition().getZ() >> 4;

        List<Long> candidates = new ArrayList<>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                int cx = pcx + dx;
                int cz = pcz + dz;
                long k = key(cx, cz);
                if (level.getChunkSource().getChunkNow(cx, cz) == null) {
                    RESULTS.remove(k);
                    LAST_SCAN.remove(k);
                    continue;
                }
                Integer last = LAST_SCAN.get(k);
                if ((last == null || tick - last >= RESCAN_INTERVAL_TICKS) && !QUEUED.contains(k)) {
                    candidates.add(k);
                }
            }
        }

        // Naechste Chunks zuerst
        candidates.sort((a, b) -> Integer.compare(dist2(a, pcx, pcz), dist2(b, pcx, pcz)));
        for (long k : candidates) {
            QUEUE.addLast(k);
            QUEUED.add(k);
        }

        // Alte Eintraege ausserhalb der Reichweite entfernen
        int limit = radius + 2;
        RESULTS.keySet().removeIf(k -> Math.abs(keyX(k) - pcx) > limit || Math.abs(keyZ(k) - pcz) > limit);
        LAST_SCAN.keySet().removeIf(k -> Math.abs(keyX(k) - pcx) > limit || Math.abs(keyZ(k) - pcz) > limit);
    }

    private static int dist2(long k, int pcx, int pcz) {
        int dx = keyX(k) - pcx;
        int dz = keyZ(k) - pcz;
        return dx * dx + dz * dz;
    }

    private static void process(ClientLevel level) {
        long deadline = System.nanoTime() + BUDGET_NANOS;
        while (!QUEUE.isEmpty() && System.nanoTime() < deadline) {
            long k = QUEUE.pollFirst();
            QUEUED.remove(k);

            LevelChunk chunk = level.getChunkSource().getChunkNow(keyX(k), keyZ(k));
            if (chunk == null) {
                RESULTS.remove(k);
                LAST_SCAN.remove(k);
                continue;
            }
            ChunkAnalyzer.Result r = ChunkAnalyzer.analyze(chunk);
            if (r.likely()) RESULTS.put(k, r);
            else RESULTS.remove(k);
            LAST_SCAN.put(k, tick);
        }
    }

    private static void reset() {
        RESULTS.clear();
        LAST_SCAN.clear();
        QUEUE.clear();
        QUEUED.clear();
    }
}
