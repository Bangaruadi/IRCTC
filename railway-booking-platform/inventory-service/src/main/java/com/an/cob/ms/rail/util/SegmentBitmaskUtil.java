package com.an.cob.ms.rail.util;

/**
 * Bitwise route-segment occupancy utility for intermediate station seat allocation.
 * <p>Example: A train with stops A (0) -> B (1) -> C (2) -> D (3) has 3 segments:
 * <ul>
 *   <li>Segment 0 (A->B): bit 0 (0b001 = 1)</li>
 *   <li>Segment 1 (B->C): bit 1 (0b010 = 2)</li>
 *   <li>Segment 2 (C->D): bit 2 (0b100 = 4)</li>
 * </ul>
 * A journey from A (0) to C (2) requires mask {@code 0b011} (segments 0 and 1).
 * A journey from C (2) to D (3) requires mask {@code 0b100} (segment 2).
 * Since {@code (0b011 & 0b100) == 0}, both passengers can safely occupy the same physical seat!
 */
public final class SegmentBitmaskUtil {

    private static final int MAX_SEGMENTS = 62;

    private SegmentBitmaskUtil() {
    }

    /**
     * Builds a bitmask with bits set for every segment in {@code [fromStopOrder, toStopOrder)}.
     */
    public static long buildSegmentMask(int fromStopOrder, int toStopOrder) {
        if (fromStopOrder < 0 || toStopOrder <= fromStopOrder) {
            throw new IllegalArgumentException(
                    "Invalid stop order range: fromStopOrder=" + fromStopOrder + ", toStopOrder=" + toStopOrder
            );
        }
        if (toStopOrder > MAX_SEGMENTS) {
            throw new IllegalArgumentException(
                    "Route exceeds maximum supported bitmask segments (" + MAX_SEGMENTS + ")"
            );
        }
        long mask = 0L;
        for (int i = fromStopOrder; i < toStopOrder; i++) {
            mask |= (1L << i);
        }
        return mask;
    }

    /**
     * Returns {@code true} if the requested segment mask does NOT overlap with existing occupied segments.
     */
    public static boolean isAvailableForSegments(long currentOccupiedMask, long requestedMask) {
        return (currentOccupiedMask & requestedMask) == 0L;
    }

    /**
     * Marks requested segments as occupied using bitwise OR.
     */
    public static long occupySegments(long currentOccupiedMask, long requestedMask) {
        return currentOccupiedMask | requestedMask;
    }

    /**
     * Releases requested segments using bitwise AND-NOT.
     */
    public static long releaseSegments(long currentOccupiedMask, long releasedMask) {
        return currentOccupiedMask & ~releasedMask;
    }
}
