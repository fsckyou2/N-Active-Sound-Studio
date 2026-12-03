package com.grandeur5w.activesound;

import com.grandeur5w.systemcompat.FrameworkStateVerifier;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Installation profile for the US Ioniq 6 (HKMC code CE1, EV) Gen5W head unit,
 * part number 96560KL200, firmware CEEV.USA.S5W_M.V015.012.260507.
 *
 * <p>The unit is the same Gen5W "wp_daudioplus" platform as the Grandeur IGPE, on the
 * newer tcc803x board instead of tcc897x. {@code /system/bin/hscand} is byte identical
 * to the Grandeur's build, so the {@code hscan_mux} transport and its 264-byte framing
 * are shared; only the MICOM function-code semantics differ, and this car publishes the
 * GEN3 CAN matrix ({@code ro.daudio.telematics.features} index 3 is {@code 1}) rather
 * than the symbolic Can1B/Can2A families the Grandeur adapter decodes.
 *
 * <p>Because of that, drive inputs here come from the audited {@code tm_hscan_service}
 * and BCM getters rather than from frame payloads. See {@link Ioniq6EvInput}.
 *
 * <p>Every hash below was taken from the owner's own firmware image
 * (G5W_SYSTEM_ECOHMCSE_USA_0001_00_015_012_260507_105936, decrypted system.img),
 * not from a running unit.
 */
public final class Ioniq6CeevV015 {
    /** The CE1 EV drives a single-speed reduction gear: there is no measured gear to read. */
    static final int ACTUAL_FORWARD_GEARS = 0;
    /** Virtual ratios the sound model steps through. See {@link EvGearboxModel}. */
    static final int MODELED_FORWARD_GEARS = 6;

    private Ioniq6CeevV015() { }

    public static final FrameworkStateVerifier.Manifest FRAMEWORK = new FrameworkStateVerifier.Manifest(
        new FrameworkStateVerifier.Entry[]{
            new FrameworkStateVerifier.Entry("/system/framework/automotive.odex","408b426e14b3f8dfdf1926e608e4f02689e89fc386b7f93a97f261ac5b6e4287",5323528L),
            new FrameworkStateVerifier.Entry("/system/framework/com.hkmc.ext.hcan.odex","97ba9d0ad42bce7517734322632fb12bd90b7e596aae571110f066a402317f36",216720L),
            new FrameworkStateVerifier.Entry("/system/framework/com.infobank.odex","4a5f261284caa8e678ebb676c7e62e2c70b6023b28b400645ff09b978ce56391",3337840L),
            new FrameworkStateVerifier.Entry("/system/framework/framework2.odex","8c02d6beba727b88a05489586b8183c4ecb4348404a0899cb4cb746a19c2e6b6",1921072L),
            new FrameworkStateVerifier.Entry("/system/bin/hscand","04ad3867bfc4a7382c5c5fb5430916bcaa1646ab5cb78eacfdef6a3c72116f0f",13584L)
        },
        new FrameworkStateVerifier.Entry("/system/framework/automotive-service.jar","53d472c1f2c1f305ff4ba2430340380e06fb41330fa21bb8b74379d8ed1a4f1a",313L),
        new FrameworkStateVerifier.Entry("/system/framework/automotive-service.odex","afbc60509dd8a8fbac842523bf618424c088685d832a125a84d1d11dc1770bd4",4921208L),
        // No mode-system candidate jar has been built for this firmware yet.
        null
    );

    static VehiclePlatforms.Platform create() {
        Map<String, String> identity = new LinkedHashMap<String, String>();
        identity.put("ro.build.fingerprint", "ecohmc/wp_daudioplus_ecohmcse_us/wp_daudioplus_ecohmcse_us:4.4.2/KVT49L/eng.vmadmin.20260507.105522:user/dev-keys");
        // The onebin overlay renames the running unit from the image's ecohmcse to ceev.
        identity.put("ro.product.name", "wp_daudioplus_ceev_us");
        identity.put("ro.build.version.incremental", "eng.vmadmin.20260507.105522");
        identity.put("ro.build.version.release", "4.4.2");
        identity.put("ro.hardware", "tcc803x");
        identity.put("ro.build.product", "CEEV.USA.0000.V015.012.260507");
        identity.put("sys.product.partnumber", "96560KL200");

        return new VehiclePlatforms.Platform("ceev-usa-v015012-260507", "Ioniq 6 (CE1 EV)",
                VehiclePlatforms.Powertrain.EV, 19, identity, FRAMEWORK, Ioniq6EvInput.FACTORY,
                ACTUAL_FORWARD_GEARS, MODELED_FORWARD_GEARS, VehicleAudioOutput.OEM_MIX_CEEV,
                VehiclePerformance.KITKAT_CPU_V1, Collections.singleton("1.17.1"));
    }
}
