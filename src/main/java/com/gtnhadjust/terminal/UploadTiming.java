package com.gtnhadjust.terminal;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.StringJoiner;

import net.minecraft.inventory.IInventory;

import com.gtnhadjust.GTNHAdjust;

import appeng.util.Platform;

/** Records nested GTNR calls for one native automatic placement. */
public final class UploadTiming {

    private static final ThreadLocal<UploadTiming> ACTIVE = new ThreadLocal<>();

    private final Map<String, Long> phases = new LinkedHashMap<>();
    private final long started = System.nanoTime();
    private final UploadTiming previous = ACTIVE.get();

    private UploadTiming() {
        ACTIVE.set(this);
    }

    public static UploadTiming begin() {
        return GTNHAdjust.terminalDebug && Platform.isServer() ? new UploadTiming() : null;
    }

    public static long startPhase() {
        return GTNHAdjust.terminalDebug && ACTIVE.get() != null ? System.nanoTime() : 0;
    }

    public static void endPhase(String name, long started) {
        if (started != 0) ACTIVE.get().phases.merge(name, System.nanoTime() - started, Long::sum);
    }

    public void finish(long id, int slot, IInventory inventory, boolean placed) {
        long elapsed = System.nanoTime() - started;
        if (previous == null) ACTIVE.remove();
        else ACTIVE.set(previous);
        if (!placed && elapsed < 10_000_000) return;
        StringJoiner summary = new StringJoiner(", ");
        phases.forEach((phase, nanos) -> summary.add(phase + "=" + nanos / 1000 + " µs"));
        GTNHAdjust.LOG.info(
            "Quick terminal: native placement for interface {} slot {} ({}), placed={}, total={} µs; {}",
            id,
            slot + 1,
            inventory.getClass()
                .getSimpleName(),
            placed,
            elapsed / 1000,
            summary);
    }
}
