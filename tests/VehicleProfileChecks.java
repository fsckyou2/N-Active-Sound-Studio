package com.grandeur5w.activesound;

import com.grandeur5w.systemcompat.FrameworkStateVerifier;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/** Host-only fixtures exercise the same registry and drive values used by the app. */
final class VehicleProfileChecks {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    // This identity is intentionally independent of the platform definition under test.
    private static Map<String, String> referenceUnit() {
        Map<String, String> facts = new HashMap<>();
        facts.put("ro.build.fingerprint", "hyundai/wp_daudioplus_hyundai_kr/wp_daudioplus_hyundai_kr:4.4.2/KVT49L/eng.vmadmin.20260902.183132:user/dev-keys");
        facts.put("ro.product.name", "wp_daudioplus_igpe21_kr");
        facts.put("ro.build.version.incremental", "eng.vmadmin.20260902.183132");
        facts.put("ro.build.version.release", "4.4.2");
        facts.put("ro.hardware", "tcc897x");
        facts.put("ro.build.product", "IGPE21.KOR.0000.V039.001.260902");
        facts.put("sys.product.partnumber", "96560G8JA0");
        return facts;
    }

    // The US Ioniq 6 (CE1 EV) unit, read from the owner's own firmware and running unit.
    private static Map<String, String> ioniq6Unit() {
        Map<String, String> facts = new HashMap<>();
        facts.put("ro.build.fingerprint", "ecohmc/wp_daudioplus_ecohmcse_us/wp_daudioplus_ecohmcse_us:4.4.2/KVT49L/eng.vmadmin.20260507.105522:user/dev-keys");
        facts.put("ro.product.name", "wp_daudioplus_ceev_us");
        facts.put("ro.build.version.incremental", "eng.vmadmin.20260507.105522");
        facts.put("ro.build.version.release", "4.4.2");
        facts.put("ro.hardware", "tcc803x");
        facts.put("ro.build.product", "CEEV.USA.0000.V015.012.260507");
        facts.put("sys.product.partnumber", "96560KL200");
        return facts;
    }

    private static void ioniq6Profile() {
        Map<String, String> facts = ioniq6Unit();
        VehiclePlatforms.Platform car = VehiclePlatforms.resolve(facts, 19);
        check(car != null && car.powertrain == VehiclePlatforms.Powertrain.EV, "CE1 EV identity");
        check(car == VehiclePlatforms.CEEV, "The registry resolves to the registered CE1 profile");
        check(car.actualForwardGears == 0 && car.modeledForwardGears == 6,
              "A single-speed EV reports no measured gears and six modeled ones");
        check("modeled".equals(car.input.rpmSource) && "modeled".equals(car.input.gearSource),
              "CE1 engine speed and gear are both synthesised");
        check("hscan-ceev-ev".equals(car.input.id), "CE1 uses its own input adapter");
        check(car.input != VehiclePlatforms.IGPE.input, "CE1 does not reuse the Grandeur ICE adapter");
        check(car.audioAdapter == VehicleAudioOutput.OEM_MIX_CEEV && car.audioAdapter.pcmStream == 9,
              "CE1 audio output policy");
        check(car.audioAdapter.newRoute(null) instanceof OemMixRoute, "CE1 route factory");
        check(car.performanceAdapter == VehiclePerformance.KITKAT_CPU_V1
                        && car.rootVersions.equals(Collections.singleton("1.17.1")),
              "CE1 scheduling policy and LivePatch version");
        check(car.framework != VehiclePlatforms.IGPE.framework, "CE1 pins its own framework state");

        for (String key : facts.keySet()) {
            Map<String, String> other = new HashMap<>(facts);
            other.remove(key);
            check(VehiclePlatforms.resolve(other, 19) == null, "Incomplete CE1 identity: " + key);
            other.put(key, facts.get(key) + "-different");
            check(VehiclePlatforms.resolve(other, 19) == null, "Wrong CE1 identity: " + key);
        }
        check(VehiclePlatforms.resolve(facts, 19) != VehiclePlatforms.resolve(referenceUnit(), 19),
              "The two registered cars never resolve to one profile");
        check(VehiclePlatforms.family(facts, 19, "armeabi-v7a"), "The CE1 unit is inside the Gen5W family");
        check(!VehiclePlatforms.family(facts, 19, "arm64-v8a"), "A different ABI is outside the family");
    }

    private static SignalState.Clock clock(final long now) {
        return new SignalState.Clock() { public long nowNs() { return now; } };
    }

    private static void referenceProfile() {
        Map<String, String> facts = referenceUnit();
        VehiclePlatforms.Platform car = VehiclePlatforms.resolve(facts, 19);
        check(car != null && car.powertrain == VehiclePlatforms.Powertrain.ICE, "V039 ICE identity");
        check(car.actualForwardGears == 6, "V039 has six measured forward gears");
        check(car.audioAdapter == VehicleAudioOutput.OEM_MIX_V039 && car.audioAdapter.pcmStream == 9,
              "V039 audio output policy");
        check(car.audioAdapter.newRoute(null) instanceof OemMixRoute, "V039 route factory");
        check("measured".equals(car.input.rpmSource) && "measured".equals(car.input.gearSource)
                        && car.modeledForwardGears == 0,
              "V039 uses measured RPM and gears");
        check(car.performanceAdapter == VehiclePerformance.KITKAT_CPU_V1
                        && car.rootVersions.equals(Collections.singleton("1.17.1")),
              "V039 scheduling policy");

        for (String key : facts.keySet()) {
            Map<String, String> other = new HashMap<>(facts);
            other.remove(key);
            check(VehiclePlatforms.resolve(other, 19) == null, "Incomplete V039 identity: " + key);
            other.put(key, facts.get(key) + "-different");
            check(VehiclePlatforms.resolve(other, 19) == null, "Wrong V039 identity: " + key);
        }
        check(VehiclePlatforms.resolve(facts, 20) == null, "Different Android API");
        check(VehiclePlatforms.resolve(Arrays.asList(car, car), facts, 19) == null, "Ambiguous match");
    }

    private static void measuredGearBounds(int gears) {
        LiveModel model = new LiveModel(gears);
        model.stream(1);
        model.selector(LiveModel.Selector.DRIVE, 2);
        model.current(gears, 3);
        AudioMotionState.Reading audio = new AudioMotionState.Reading();
        Integer displayed = model.snapshot(3).currentGear;
        check(displayed != null && displayed == gears, "UI accepts this profile's highest gear");
        check(model.audio.read(audio, 3) && audio.gear == gears, "Audio accepts the same gear");
        model.current(gears + 1, 4);
        check(model.snapshot(4).currentGear == null, "Out-of-range gear is unavailable");
        check(model.audio.read(audio, 4) && audio.gear == 0, "Audio rejects the same gear");

        DriveTransitions changes = new DriveTransitions(gears);
        changes.accept(gears - 1, 1);
        changes.accept(gears, 2);
        changes.accept(gears + 1, 3);
        check(changes.sequence == 1 && changes.previous == null, "No extra shift outside the profile range");
    }

    private static FrameworkStateVerifier.Manifest fixtureManifest() {
        final String pin = "0000000000000000000000000000000000000000000000000000000000000000";
        return new FrameworkStateVerifier.Manifest(
                new FrameworkStateVerifier.Entry[] {
                    new FrameworkStateVerifier.Entry("/system/framework/fixture.jar", pin, 1)
                },
                new FrameworkStateVerifier.Entry("/system/framework/automotive-service.jar", pin, 1),
                new FrameworkStateVerifier.Entry("/system/framework/automotive-service.odex", pin, 1),
                null);
    }

    private static VehicleInputSource.Factory fixtureInput(VehiclePlatforms.Powertrain type) {
        boolean ev = type == VehiclePlatforms.Powertrain.EV;
        String rpmSource = ev ? "modeled" : type == VehiclePlatforms.Powertrain.HEV ? "mixed" : "measured";
        return new VehicleInputSource.Factory("fixture-" + type, type, rpmSource, ev ? "modeled" : "measured") {
            @Override VehicleInputSource create(final VehicleReader reader, VehiclePlatforms.Platform platform) {
                return new VehicleInputSource() {
                    @Override void read() {
                        reader.signals.observeDrive(1800, 10, 24, 11, 12);
                        reader.motion.stream(12);
                        reader.motion.selector(LiveModel.Selector.DRIVE, 12);
                        if ("modeled".equals(gearSource)) reader.motion.modeledGear(6, 12);
                        else reader.motion.current(6, 12);
                    }
                    @Override void close() { }
                };
            }
        };
    }

    private static VehiclePlatforms.Platform fixtureProfile(VehiclePlatforms.Powertrain type,
            Map<String, String> identity, VehicleInputSource.Factory input) {
        boolean ev = type == VehiclePlatforms.Powertrain.EV;
        return new VehiclePlatforms.Platform("test-" + type, "Test " + type, type, 19,
                identity, fixtureManifest(), input, ev ? 0 : 6, ev ? 6 : 0,
                VehicleAudioOutput.OEM_MIX_V039, VehiclePerformance.STANDARD, Collections.<String>emptySet());
    }

    private static void contributions(VehiclePlatforms.Powertrain type) throws Exception {
        Map<String, String> identity = referenceUnit();
        identity.put("ro.build.product", "test-" + type);
        identity.put("sys.product.partnumber", "test-part-" + type);
        VehiclePlatforms.Platform car = fixtureProfile(type, identity, fixtureInput(type));
        check(VehiclePlatforms.resolve(identity, 19) == null, "Fixture excluded from production");
        check(VehiclePlatforms.resolve(Collections.singleton(car), identity, 19) == car,
                "A contributor can register a distinct test-only platform");
        check(car.performanceAdapter == VehiclePerformance.STANDARD && car.rootVersions.isEmpty(),
                "An adapter need not inherit V039 CPU scheduling");
        identity.clear();
        check(!car.properties.isEmpty(), "Profile owns its identification properties");

        VehicleReader reader = new VehicleReader(null, null, car);
        // Invoke only the fixture provider. Opening an Android service requires a real unit.
        VehicleInputSource source = car.input.create(reader, car);
        source.read();
        check(reader.signals.audioReady(clock(12)), "Normalized fresh observations reach audio");
        check(!reader.signals.audioReady(clock(11)), "A future observation cannot activate audio");
        check(!reader.signals.audioReady(clock(11 + SignalState.MAX_AGE_NS)),
                "Audio rejects a stale RPM observation");
        LiveModel.Snapshot data = reader.motion(12);
        boolean ev = type == VehiclePlatforms.Powertrain.EV;
        check(ev ? data.currentGear == null : Integer.valueOf(6).equals(data.currentGear),
                "Measured and modeled gears retain their distinct provenance");
        AudioMotionState.Reading audio = new AudioMotionState.Reading();
        check(data.soundGear == 6 && reader.motion.audio.read(audio, 12) && audio.gear == 6,
                "Modeled and measured sixth gear reach the audio reader");
        if (ev) {
            reader.motion.modeledGear(7, 13);
            check(reader.motion(13).soundGear == 0 && reader.motion.audio.read(audio, 13) && audio.gear == 0,
                    "Modeled gear uses this EV's six-step ceiling even with zero actual gears");
            reader.motion.modeledGear(5, 14);
            reader.motion.selector(LiveModel.Selector.PARK, 15);
            reader.motion.selector(LiveModel.Selector.DRIVE, 16);
            check(reader.motion(16).soundGear == 0, "Re-engaging drive requires a new modeled gear");
        }
        reader.inputGap(17);
        source.read();
        check(!reader.signals.audioReady(clock(18)) && reader.motion(18).soundGear == 0,
                "A delayed sample cannot reopen a closed observation window");
        reader.signals.observeDrive(1800, 20, 24, 20, 20);
        check(reader.signals.audioReady(clock(20)), "Fresh data resumes after a stream gap");
        reader.close();
        reader.signals.observeDrive(1800, 21, 24, 21, 21);
        check(!reader.signals.audioReady(clock(21)), "Late callbacks cannot reactivate a closed reader");
        source.close();
    }

    static void run() throws Exception {
        referenceProfile();
        ioniq6Profile();
        measuredGearBounds(6);
        measuredGearBounds(8);
        for (VehiclePlatforms.Powertrain type : VehiclePlatforms.Powertrain.values()) contributions(type);
        try {
            fixtureProfile(VehiclePlatforms.Powertrain.ICE, referenceUnit(), fixtureInput(VehiclePlatforms.Powertrain.EV));
            throw new AssertionError("A mismatched powertrain adapter must be rejected");
        } catch (IllegalArgumentException expected) { }
    }
}
