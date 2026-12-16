package dev.manta.app;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/** Mutes one conversation for a minute when its notifications arrive in a burst. */
final class BurstLimiter {
    static final int BURST_COUNT = 5;
    static final long BURST_MS = 10_000;
    static final long MUTE_MS = 60_000;

    private static final class Room {
        final ArrayDeque<Long> arrivals = new ArrayDeque<>();
        long mutedUntil = Long.MIN_VALUE;
    }

    private final Map<String, Room> rooms = new HashMap<>();

    /** Counts one notification and returns whether it may alert. The one that completes a burst may not. */
    boolean allow(String conversation, long nowMs) {
        Room room = rooms.computeIfAbsent(conversation, key -> new Room());
        if (nowMs < room.mutedUntil) {
            return false;
        }
        while (!room.arrivals.isEmpty() && room.arrivals.peek() <= nowMs - BURST_MS) {
            room.arrivals.remove();
        }
        room.arrivals.add(nowMs);
        if (room.arrivals.size() < BURST_COUNT) {
            return true;
        }
        room.arrivals.clear();
        room.mutedUntil = nowMs + MUTE_MS;
        return false;
    }
}
