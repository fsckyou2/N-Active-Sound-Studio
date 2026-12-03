package com.grandeur5w.activesound;

import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Set;
import java.util.Map;

/** Runs the production ID, ordering, preference lookup and REV logic on a host JDK. */
public final class RuntimeChecks {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static final Set<String> CHOICES = new HashSet<String>(Arrays.asList(
            "coupe:studio-original", "coupe:studio-type-01", "coupe:studio-type-02", "coupe:extension"));

    private static CatalogIds historical() {
        Map<String,String> configurations = new HashMap<String,String>();
        configurations.put(CatalogIds.fingerprint("coupe:previous-default"), "coupe:studio-original");
        configurations.put(CatalogIds.fingerprint("coupe:older-default"), "coupe:studio-original");
        configurations.put(CatalogIds.fingerprint("coupe:parallel-default"), "coupe:studio-original");
        configurations.put(CatalogIds.fingerprint("coupe:older-second"), "coupe:studio-type-02");
        configurations.put(CatalogIds.fingerprint("coupe:extension"), "coupe:studio-type-01");
        configurations.put(CatalogIds.fingerprint("coupe:wrong-car"), "sedan:studio-original");
        configurations.put(CatalogIds.fingerprint("coupe:unavailable"), "coupe:missing");
        return new CatalogIds(configurations, new HashMap<String,String>(), new HashMap<String,String>(),
                java.util.Collections.singleton(CatalogIds.fingerprint("coupe:older-default")));
    }

    private static void optionOrder() {
        check(ConfigurationOrder.rank("coupe:studio-original") == 0, "Default first");
        check(ConfigurationOrder.rank("coupe:studio-type-01") == 1, "Type one second");
        check(ConfigurationOrder.rank("coupe:studio-type-02") == 2, "Type two third");
        check(ConfigurationOrder.rank("coupe:extension") == 3, "Custom types follow");
        check(ConfigurationOrder.rank(null) == 3, "Missing type sorts after known types");
        check("사운드 타입 01".equals(ConfigurationOrder.label("coupe:studio-type-01","")), "Type one label");
        check("사운드 타입 02".equals(ConfigurationOrder.label("coupe:studio-type-02","")), "Type two label");
        check("Studio XL".equals(ConfigurationOrder.label("coupe:extension","Studio XL")), "Custom label");
        CatalogIds ids = historical();
        check("coupe:studio-type-02".equals(ids.configuration("coupe:older-second","coupe",CHOICES)), "Catalog upgrade");
        for (String id : Arrays.asList("coupe:older-second-extra","coupe:extension","coupe:wrong-car",
                "coupe:unavailable","coupe:custom-restored","sedan:older-second")) {
            check(id.equals(ids.configuration(id, "coupe", CHOICES)), "Unexpected remap of " + id);
        }
    }

    private static String savedKey(Map<String, Object> keys) throws IOException {
        return PreferenceSchema.storedKey(keys, "coupe", "default", "coupe:studio-original", false, historical(), CHOICES);
    }

    private static void savedSelection() throws IOException {
        Map<String, Object> keys = new HashMap<>();
        String original = "coupe|default|coupe:previous-default|false";
        String current = "coupe|default|coupe:studio-original|false";
        keys.put("sedan|default|sedan:previous-default|false", "{}");
        keys.put("coupe|custom1|coupe:previous-default|false", "{}");
        keys.put("coupe|default|coupe:previous-default|true", "{}");
        keys.put(original + "|masterVolume", .31f);
        check(savedKey(keys) == null, "Vehicle, slot, option mode and field must match");
        keys.put(original, "{}");
        check(original.equals(savedKey(keys)), "Saved profile and paired gain use the same key");
        keys.put("coupe|default|coupe:older-default|false", "{}");
        check(original.equals(savedKey(keys)), "The preceding release's updated profile wins over its archived key");
        keys.put("coupe|default|coupe:parallel-default|false", "{}");
        try {
            savedKey(keys);
            throw new AssertionError("Ambiguous aliases need a user decision");
        } catch (IOException expected) { }
        keys.put(current, "{}");
        check(current.equals(savedKey(keys)), "Current profile has priority over legacy aliases");
        keys.put(current, 3);
        try {
            savedKey(keys);
            throw new AssertionError("Malformed current profile must be detected");
        } catch (IOException expected) { }
    }

    private static void revPedals() {
        RevInput input = new RevInput();
        input.enable(0, 900, false);
        check(input.rpm == 680 && !input.accelerating, "Idle mode");
        input.accelerate(8, 0);
        for (int t = 20; t <= 10000; t += 20) {
            input.hold(8, t);
            input.step(t, 900, 7000);
        }
        check(input.gear > 1 && Math.abs(input.pedal - .6) < 1e-6, "Held REV pedal and automatic shift");
        input.release(9, 10010);
        check(input.held, "An old touch must not release the active pedal");
        input.release(8, 10020);
        input.brake(10, 10020);
        input.step(10040, 900, 7000);
        check(input.braking && !input.accelerating, "REV brake");
        input.cancel();
        check(!input.active && !input.held && !input.brakeHeld, "OFF releases both pedals");
    }

    public static void main(String[] args) throws Exception {
        optionOrder();
        savedSelection();
        revPedals();
        VehicleProfileChecks.run();
        EvGearboxChecks.run();
        System.out.println("Passed option order, saved selection, REV, vehicle profile and EV model checks.");
    }
}
