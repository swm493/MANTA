package dev.manta.collector;

import org.junit.Test;

import java.io.StringWriter;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;

public final class SampleWindowTest {
    @Test
    public void retainsOnlySamplesBetweenTheTwoCuts() throws Exception {
        SampleWindow window = new SampleWindow();
        StringWriter csv = new StringWriter();
        long fiveSeconds = TimeUnit.SECONDS.toNanos(5);
        long stop = TimeUnit.SECONDS.toNanos(16);
        window.add(fiveSeconds - 1, "discard first");
        window.add(stop - fiveSeconds - 1, "last\n");
        window.add(fiveSeconds, "first\n");
        window.add(stop - fiveSeconds, "discard at end boundary");
        window.add(stop - 1, "discard tail");

        window.writeMature(TimeUnit.SECONDS.toNanos(12), csv);
        assertEquals("first\n", csv.toString());
        window.writeMature(stop, csv);
        assertEquals("first\nlast\n", csv.toString());
    }

    @Test
    public void aTenSecondSessionHasNoSampleRows() throws Exception {
        SampleWindow window = new SampleWindow();
        StringWriter csv = new StringWriter();
        window.add(TimeUnit.SECONDS.toNanos(5), "discard");

        window.writeMature(TimeUnit.SECONDS.toNanos(10), csv);

        assertEquals("", csv.toString());
    }
}
