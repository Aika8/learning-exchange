package bots;

/**
 * Where a moment falls in the sim day (ADR-0041). The day is the bank day ({@code dayMillis} of simulation time) counted
 * from the economy's {@code epoch}, the same two numbers the economy schedule uses, so dawn agrees with report days.
 */
public final class DayPhase {

    /** Dawn is the first 1/{@value} of a day. */
    public static final int DAWN_PARTS = 4;

    private DayPhase() {
    }

    /** {@code (t − epoch) mod dayMillis < dayMillis / 4}; never dawn for a day of zero length. */
    public static boolean isDawn(long t, long epoch, long dayMillis) {
        return dayMillis > 0 && Math.floorMod(t - epoch, dayMillis) < dayMillis / DAWN_PARTS;
    }
}
