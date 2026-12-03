package com.grandeur5w.activesound;

/**
 * Host-only checks for the CE1 EV sound model. Pure Java: this file compiles and runs
 * without android.jar, so the model can be checked before a full app build.
 *
 * <p>Run on its own with:
 * <pre>
 * javac -d build/hostcheck app/src/com/grandeur5w/activesound/EvGearboxModel.java \
 *       tests/EvGearboxChecks.java
 * java -cp build/hostcheck com.grandeur5w.activesound.EvGearboxChecks
 * </pre>
 */
public final class EvGearboxChecks {
    private static int checks;

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }

    private static final long MS = 1000000L;

    /** Hold a speed and pedal for a while, stepping at the adapter's 20 ms cadence. */
    private static double settle(EvGearboxModel model, double kph, double pedal, long startNs, long forMs) {
        double rpm = 0;
        for (long t = 0; t <= forMs; t += 20) rpm = model.step(kph, pedal, false, startNs + t * MS);
        return rpm;
    }

    private static void parkedAndCreeping() {
        EvGearboxModel model = new EvGearboxModel();
        double idle = model.step(0, 0, false, 1000 * MS);
        check(idle == EvGearboxModel.IDLE_RPM, "A standing car with no pedal idles");
        double revved = model.step(0, 100, false, 1020 * MS);
        check(revved == EvGearboxModel.STALL_RPM, "A standing car on full pedal reaches the stall speed");
        check(model.gear() == 1, "A standing car sits in the first virtual gear");
        double half = model.step(0.5, 50, false, 1040 * MS);
        check(half > idle && half < revved, "Pedal position scales the standing engine speed");
    }

    private static void speedLockedInGear() {
        EvGearboxModel model = new EvGearboxModel();
        double low = settle(model, 10, 10, 1000 * MS, 100);
        int gear = model.gear();
        double high = model.step(14, 10, false, 1200 * MS);
        check(high > low, "Engine speed rises with road speed inside one gear");
        check(model.gear() == gear, "No shift happened for that small change");
    }

    /** Full pedal holds each gear longer, the way a real gearbox does. */
    private static void upshiftsUnderAcceleration() {
        EvGearboxModel model = new EvGearboxModel();
        long now = 1000 * MS;
        // Accelerate 5 to 130 km/h at full pedal, 20 ms per step, 1 km/h per 100 ms.
        for (int decikph = 50; decikph <= 1300; decikph++) {
            for (int n = 0; n < 2; n++) {
                model.step(decikph / 10.0, 100, false, now);
                now += 20 * MS;
            }
        }
        check(model.gear() >= 4, "Full-pedal acceleration to 130 km/h climbs the gears, got " + model.gear());
        check(model.gear() < EvGearboxModel.GEARS, "Full pedal does not reach top gear at 130 km/h");
        check(model.shifts() >= 3, "A shift per gear it climbed, got " + model.shifts());
    }

    /** Easing off at speed walks up to top gear and settles at a cruising engine speed. */
    private static void topGearOnLightPedal() {
        EvGearboxModel model = new EvGearboxModel();
        long now = 1000 * MS;
        for (int decikph = 50; decikph <= 1200; decikph++) {
            model.step(decikph / 10.0, 35, false, now);
            now += 20 * MS;
        }
        double cruise = settle(model, 120, 8, now, 8000);
        check(model.gear() == EvGearboxModel.GEARS,
              "A light pedal reaches top gear by 120 km/h, got " + model.gear());
        check(cruise > 2500 && cruise < 3600, "Top gear cruises at a plausible engine speed, got " + cruise);
        double town = settle(model, 50, 6, now + 9000 * MS, 8000);
        check(town > EvGearboxModel.IDLE_RPM && town < 2600,
              "Light-pedal town speed sits low in the range, got " + town);
    }

    private static void downshiftsWhenSlowing() {
        EvGearboxModel model = new EvGearboxModel();
        long now = 1000 * MS;
        for (int decikph = 50; decikph <= 1200; decikph++) {
            model.step(decikph / 10.0, 40, false, now);
            now += 20 * MS;
        }
        int top = model.gear();
        check(top >= 5, "Reached a high gear before slowing, got " + top);
        for (int decikph = 1200; decikph >= 50; decikph--) {
            model.step(decikph / 10.0, 0, false, now);
            now += 20 * MS;
        }
        check(model.gear() < top, "Coasting down shifts back, from " + top + " to " + model.gear());
        check(model.gear() >= 1 && model.gear() <= EvGearboxModel.GEARS, "Gear stays in range");
    }

    private static void pedalDelaysTheUpshift() {
        EvGearboxModel light = new EvGearboxModel(), heavy = new EvGearboxModel();
        long now = 1000 * MS;
        int lightShifts = 0, heavyShifts = 0;
        for (int decikph = 50; decikph <= 600; decikph++) {
            light.step(decikph / 10.0, 12, false, now);
            heavy.step(decikph / 10.0, 95, false, now);
            now += 20 * MS;
        }
        lightShifts = (int) light.shifts();
        heavyShifts = (int) heavy.shifts();
        check(lightShifts > heavyShifts,
              "A light pedal upshifts earlier and more often (" + lightShifts + " vs " + heavyShifts + ")");
    }

    private static void playbackRange() {
        EvGearboxModel model = new EvGearboxModel();
        long now = 1000 * MS;
        for (int kph = 0; kph <= 300; kph += 1) {
            for (int pedal = 0; pedal <= 100; pedal += 25) {
                double rpm = model.step(kph, pedal, false, now);
                now += 20 * MS;
                check(rpm >= 450 && rpm <= 8000, "Engine speed stays inside the playback range at "
                        + kph + " km/h, " + pedal + "%: " + rpm);
                check(rpm >= EvGearboxModel.IDLE_RPM && rpm <= EvGearboxModel.MAX_RPM, "Model clamp holds");
            }
        }
        check(Double.isNaN(model.step(Double.NaN, Double.NaN, false, now)) == false,
              "Bad inputs never produce a non-finite engine speed");
        double negative = model.step(-50, -20, false, now + 20 * MS);
        check(negative >= EvGearboxModel.IDLE_RPM, "Negative inputs fall back to idle, got " + negative);
    }

    private static void reverseUsesOneRatio() {
        EvGearboxModel model = new EvGearboxModel();
        long now = 1000 * MS;
        double slow = model.step(5, 20, true, now);
        double fast = model.step(15, 20, true, now + 20 * MS);
        check(fast > slow, "Reverse engine speed follows road speed");
        check(model.gear() == 1, "Reverse stays on one ratio");
        check(model.shifts() == 0, "Reverse never shifts");
        check(fast <= EvGearboxModel.MAX_RPM, "Reverse respects the ceiling");
    }

    private static void resetReturnsToIdle() {
        EvGearboxModel model = new EvGearboxModel();
        long now = 1000 * MS;
        for (int decikph = 50; decikph <= 800; decikph++) {
            model.step(decikph / 10.0, 90, false, now);
            now += 20 * MS;
        }
        check(model.gear() > 1, "In a higher gear before the reset");
        model.reset();
        check(model.gear() == 1 && model.rpm() == EvGearboxModel.IDLE_RPM && !model.shifting(),
              "A lost input returns the model to idle in first");
    }

    private static void shiftIsRamped() {
        EvGearboxModel model = new EvGearboxModel();
        long now = 1000 * MS;
        double previous = model.step(5, 100, false, now);
        double worstJump = 0;
        for (int decikph = 50; decikph <= 1300; decikph++) {
            now += 20 * MS;
            double rpm = model.step(decikph / 10.0, 100, false, now);
            worstJump = Math.max(worstJump, Math.abs(rpm - previous));
            previous = rpm;
        }
        // A locked ratio change would step by thousands of RPM in one 20 ms frame.
        check(worstJump < 450, "Shifts are ramped, not stepped; worst 20 ms change was " + worstJump);
    }

    static void run() {
        parkedAndCreeping();
        speedLockedInGear();
        upshiftsUnderAcceleration();
        topGearOnLightPedal();
        downshiftsWhenSlowing();
        pedalDelaysTheUpshift();
        playbackRange();
        reverseUsesOneRatio();
        resetReturnsToIdle();
        shiftIsRamped();
    }

    public static void main(String[] args) {
        run();
        System.out.println("EvGearboxChecks: " + checks + " checks passed");
    }

    private EvGearboxChecks() { }
}
