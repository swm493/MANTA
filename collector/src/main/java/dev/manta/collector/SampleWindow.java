package dev.manta.collector;

import java.io.IOException;
import java.io.Writer;
import java.util.Comparator;
import java.util.PriorityQueue;
import java.util.concurrent.TimeUnit;

final class SampleWindow {
    static final long TRIM_NS = TimeUnit.SECONDS.toNanos(5);

    private record Sample(long elapsedNs, String row) {}

    private final PriorityQueue<Sample> pending =
            new PriorityQueue<>(Comparator.comparingLong(Sample::elapsedNs));

    void add(long elapsedNs, String row) {
        if (elapsedNs >= TRIM_NS) {
            pending.add(new Sample(elapsedNs, row));
        }
    }

    void writeMature(long elapsedNs, Writer csv) throws IOException {
        long exclusiveEnd = elapsedNs - TRIM_NS;
        while (!pending.isEmpty() && pending.peek().elapsedNs() < exclusiveEnd) {
            csv.write(pending.remove().row());
        }
    }
}
