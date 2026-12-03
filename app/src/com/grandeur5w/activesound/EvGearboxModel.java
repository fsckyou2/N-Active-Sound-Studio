package com.grandeur5w.activesound;

/**
 * Sound-only engine and gearbox model for a single-speed EV.
 *
 * <p>Nothing here is a measured vehicle signal. Road speed, accelerator position and the
 * selector come from the car; the engine speed and the gear this class reports are
 * synthesised so the recorded engine and exhaust samples track the drive. The car has one
 * reduction gear, so the profile declares zero actual forward gears and six modeled ones
 * ({@link Ioniq6CeevV015}), and the result is published through
 * {@link LiveModel#modeledGear(int, long)}, never {@code current()}.
 *
 * <p>Pure: no Android, OEM, I/O or clock access. The caller supplies the observation time.
 */
final class EvGearboxModel {
    /**
     * Engine speed per km/h in each virtual gear: a geometric set with a step of 1.40 and
     * an overall spread of 5.4, so first runs out at about 55 km/h on full pedal and top
     * gear turns roughly 3,050 RPM at 120 km/h.
     */
    private static final double[] RPM_PER_KPH = {0, 105.5, 75.4, 53.8, 38.4, 27.5, 19.6};
    static final int GEARS = 6;

    static final double IDLE_RPM = 700;
    static final double MAX_RPM = 7000;
    /** Engine speed a standing car reaches on full throttle before it starts to roll. */
    static final double STALL_RPM = 2300;
    private static final double UPSHIFT_LIGHT = 2600, UPSHIFT_FULL = 6300;
    private static final double DOWNSHIFT_LIGHT = 1250, DOWNSHIFT_FULL = 3100;
    /** Below this the car is treated as standing, and engine speed comes from the pedal. */
    private static final double CREEP_KPH = 2.0;

    static final long MIN_GEAR_HOLD_NS = 900000000L;
    static final long UPSHIFT_NS = 380000000L;
    static final long DOWNSHIFT_NS = 320000000L;

    private int gear = 1;
    private long lastShiftNs = Long.MIN_VALUE;
    private boolean shifting;
    private long shiftStartedNs, shiftDurationNs;
    private double shiftFrom, shiftTo;
    private double rpm = IDLE_RPM;
    private long shifts;

    /** The selector codes LiveModel treats as a forward engagement: D and manual. */
    static boolean forward(int selector) {
        return selector == 5 || selector == 12;
    }

    int gear() { return gear; }
    double rpm() { return rpm; }
    long shifts() { return shifts; }
    boolean shifting() { return shifting; }

    /** Return to idle in first without claiming a shift happened. */
    void reset() {
        gear = 1;
        shifting = false;
        lastShiftNs = Long.MIN_VALUE;
        rpm = IDLE_RPM;
    }

    /** Engine speed this gear would turn at that road speed, before any ramp. */
    private static double locked(int atGear, double speedKph) {
        return IDLE_RPM + speedKph * RPM_PER_KPH[atGear];
    }

    /**
     * Advance the model.
     *
     * @param speedKph  measured road speed, km/h
     * @param pedal     measured accelerator position, 0-100 %
     * @param reverse   the selector is in R
     * @param nowNs     the oldest arrival time of the inputs above, monotonic
     * @return sound engine speed, within the 450-8000 RPM playback range
     */
    double step(double speedKph, double pedal, boolean reverse, long nowNs) {
        double speed = speedKph < 0 ? 0 : speedKph > 300 ? 300 : speedKph;
        double load = pedal < 0 ? 0 : pedal > 100 ? 100 : pedal;

        if (reverse) {
            // One fixed short ratio, the way the car itself reverses on the reduction gear.
            shifting = false;
            gear = 1;
            rpm = clamp(IDLE_RPM + speed * RPM_PER_KPH[1] * 0.75 + load * 4.0);
            return rpm;
        }

        if (speed < CREEP_KPH) {
            // Standing: the pedal alone decides, so a stationary rev still makes a sound.
            shifting = false;
            gear = 1;
            lastShiftNs = Long.MIN_VALUE;
            rpm = clamp(IDLE_RPM + (STALL_RPM - IDLE_RPM) * (load / 100.0));
            return rpm;
        }

        if (shifting) {
            long elapsed = nowNs - shiftStartedNs;
            if (elapsed < 0) elapsed = 0;
            double t = shiftDurationNs <= 0 ? 1 : (double) elapsed / shiftDurationNs;
            // Follow the road while the ramp runs, so its end meets the locked speed.
            shiftTo = clamp(locked(gear, speed));
            if (t >= 1) {
                shifting = false;
                lastShiftNs = nowNs;
                rpm = clamp(locked(gear, speed));
            } else {
                // Smoothstep between the two locked speeds, as the audition model ramps.
                double shaped = t * t * (3 - 2 * t);
                rpm = clamp(shiftFrom + (shiftTo - shiftFrom) * shaped);
            }
            return rpm;
        }

        rpm = clamp(locked(gear, speed));

        boolean held = lastShiftNs != Long.MIN_VALUE && nowNs >= lastShiftNs
                && nowNs - lastShiftNs < MIN_GEAR_HOLD_NS;
        if (held) return rpm;

        double up = UPSHIFT_LIGHT + (UPSHIFT_FULL - UPSHIFT_LIGHT) * (load / 100.0);
        double down = DOWNSHIFT_LIGHT + (DOWNSHIFT_FULL - DOWNSHIFT_LIGHT) * (load / 100.0);

        if (gear < GEARS && rpm >= up) {
            startShift(nowNs, gear + 1, speed, UPSHIFT_NS);
        } else if (gear > 1 && rpm <= down && locked(gear - 1, speed) <= MAX_RPM) {
            startShift(nowNs, gear - 1, speed, DOWNSHIFT_NS);
        }
        return rpm;
    }

    private void startShift(long nowNs, int target, double speedKph, long durationNs) {
        shiftFrom = rpm;
        gear = target;
        shiftTo = clamp(locked(target, speedKph));
        shifting = true;
        shiftStartedNs = nowNs;
        shiftDurationNs = durationNs;
        shifts++;
    }

    private static double clamp(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) return IDLE_RPM;
        return value < IDLE_RPM ? IDLE_RPM : value > MAX_RPM ? MAX_RPM : value;
    }
}
