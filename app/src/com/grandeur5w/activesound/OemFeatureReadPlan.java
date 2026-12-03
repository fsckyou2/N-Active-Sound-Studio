package com.grandeur5w.activesound;

import java.io.File;
import java.io.FileInputStream;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;

/** Audited fixed OEM feature reads; no OEM helper/runner initialization.
 * Run once on the probe worker after the existing exact-device gate.
 * The caller may serialize the returned map; this class does not write files.
 */
public final class OemFeatureReadPlan {
    /**
     * One entry per firmware whose framework2.odex was read before trusting its
     * com.hkmc.Feature. V039 (Grandeur IGPE) first, then CEEV V015.012.260507 (Ioniq 6).
     */
    private static final String[] FRAMEWORK2_SHA256 = {
        "2a0d079b9a8c5b4477b0c1bc7c3c25b9f3eabe5d45ab101ee34f24163c799350",
        "8c02d6beba727b88a05489586b8183c4ecb4348404a0899cb4cb746a19c2e6b6"
    };

    private static boolean verifiedFramework2(Object observed) {
        if (!(observed instanceof String)) return false;
        for (String known : FRAMEWORK2_SHA256) if (known.equals(observed)) return true;
        return false;
    }
    private static final String[] KEYS = {
        "com.hkmc.software.telematics.can_type.1A.1G_1C",
        "com.hkmc.software.telematics.can_type.1B.1G_2C",
        "com.hkmc.software.telematics.can_type.2A.2G_2C",
        "com.hkmc.software.telematics.can_type.2B.2G_1C",
        "com.hkmc.software.vcrm",
        "com.hkmc.hardware.hev", "com.hkmc.hardware.phev",
        "com.hkmc.hardware.ev", "com.hkmc.hardware.ev2",
        "com.hkmc.software.can_support.only_support_mm_can"
    };
    private OemFeatureReadPlan() { }

    public static String[] fixedFeatureKeys() { return KEYS.clone(); }

    public static Map<String, Object> read(boolean existingDeviceGatePassed) {
        Map<String, Object> out = map();
        out.put("source", "V039_OEMFeature_read_init_audit");
        out.put("runtime_CarInfo_or_parser_state", Boolean.FALSE);
        if (!existingDeviceGatePassed) {
            out.put("status", "skipped_existing_device_gate");
            return out;
        }
        Map<String, Object> properties = map();
        String[] names = {"ro.mobis.targetdir", "ro.daudio.telematics.features", "ro.b.f.EMOBIN"};
        for (String name : names) properties.put(name, property(name));
        out.put("properties", properties);
        out.put("derived_gen3can", deriveGen3FromRaw(raw(properties.get(names[1]))));
        String targetDir = raw(properties.get(names[0]));
        if (targetDir != null && targetDir.startsWith("/system/")) {
            try {
                File cfg = new File(targetDir, "featurexml.cfg");
                if (cfg.getCanonicalPath().startsWith("/system/"))
                    out.put("featurexml_cfg", hashFile(cfg, 256 * 1024));
                else out.put("featurexml_cfg_status", "skipped_outside_system");
            } catch (Exception e) { out.put("featurexml_cfg_error", errorType(e)); }
        } else out.put("featurexml_cfg_status", "skipped_missing_or_outside_system_targetdir");

        Map<String, Object> framework = hashFile(new File("/system/framework/framework2.odex"), 2 * 1024 * 1024);
        out.put("framework2", framework);
        if (!verifiedFramework2(framework.get("sha256"))) {
            out.put("status", "skipped_OEM_reflection_framework2_unverified");
            return out;
        }
        Map<String, Object> values = map();
        out.put("oem_features", values);
        try {
            Class<?> feature = Class.forName("com.hkmc.Feature", false,
                OemFeatureReadPlan.class.getClassLoader());
            Method hasFeature = feature.getMethod("hasFeature", String.class);
            if (!Modifier.isStatic(hasFeature.getModifiers()) || hasFeature.getReturnType() != Boolean.TYPE)
                throw new NoSuchMethodException("hasFeature_static_boolean_signature");
            if (!"com.hkmc.Feature".equals(hasFeature.getDeclaringClass().getName()))
                throw new NoSuchMethodException("unexpected_declaring_class");
            out.put("declaring_class", hasFeature.getDeclaringClass().getName());
            ClassLoader loader = feature.getClassLoader();
            out.put("feature_class_loader", loader == null ? "bootstrap_null" : loader.getClass().getName());
            out.put("cache_scope", "process_or_preloaded; initialization_time_unknown");
            boolean anySuccess = false;
            for (String name : KEYS) {
                Map<String, Object> value = map();
                value.put("source", "com.hkmc.Feature.hasFeature");
                value.put("call_start_ns", Long.valueOf(System.nanoTime()));
                try {
                    Object result = hasFeature.invoke(null, name);
                    if (!(result instanceof Boolean)) throw new IllegalStateException("non_boolean");
                    value.put("ok", Boolean.TRUE);
                    value.put("value", result);
                    anySuccess = true;
                } catch (Exception e) { value.put("ok", Boolean.FALSE); value.put("error_type", errorType(e)); }
                  catch (LinkageError e) { value.put("ok", Boolean.FALSE); value.put("error_type", errorType(e)); }
                value.put("call_end_ns", Long.valueOf(System.nanoTime()));
                values.put(name, value);
            }
            if (anySuccess) {
                Map<String, Object> emobin = map();
                try {
                    Class<?> mobis = Class.forName("com.mobis.config.MobisBuildFeature", false,
                        OemFeatureReadPlan.class.getClassLoader());
                    Field field = mobis.getField("EMOBIN");
                    if (!Modifier.isStatic(field.getModifiers()) || field.getType() != Boolean.TYPE)
                        throw new NoSuchFieldException("EMOBIN_static_boolean_signature");
                    emobin.put("value", Boolean.valueOf(field.getBoolean(null)));
                    emobin.put("ok", Boolean.TRUE);
                } catch (Exception e) { emobin.put("ok", Boolean.FALSE); emobin.put("error_type", errorType(e)); }
                  catch (LinkageError e) { emobin.put("ok", Boolean.FALSE); emobin.put("error_type", errorType(e)); }
                out.put("mobis_emobin_field", emobin);
            }
            out.put("status", anySuccess ? "OEM_values_observed_not_vehicle_support_proof" : "OEM_calls_failed");
        } catch (Exception e) { out.put("status", "OEM_reflection_error"); out.put("error_type", errorType(e)); }
          catch (LinkageError e) { out.put("status", "OEM_reflection_error"); out.put("error_type", errorType(e)); }
        return out;
    }

    /** Mirrors BuildInfo charAt(3)-0x30 with ASCII '0' padding, not CarInfo state. */
    public static Map<String, Object> deriveGen3FromRaw(String raw) {
        Map<String, Object> out = map();
        out.put("source", "raw_property_derivation_not_BuildInfo_reflection");
        out.put("index_zero_based", Integer.valueOf(3));
        if (raw == null) { out.put("status", "property_unavailable"); return out; }
        out.put("raw_property", raw);
        out.put("input_length", Integer.valueOf(raw.length()));
        boolean padded = raw.length() <= 3;
        char code = padded ? '0' : raw.charAt(3);
        out.put("padded_or_empty", Boolean.valueOf(padded));
        out.put("utf16_code_unit", Integer.valueOf(code));
        out.put("value", Integer.valueOf(((int) code) - 0x30));
        out.put("status", "derived");
        return out;
    }

    private static Map<String, Object> property(String name) {
        Map<String, Object> out = map();
        try {
            Class<?> properties = Class.forName("android.os.SystemProperties");
            Method get = properties.getMethod("get", String.class);
            Object value = get.invoke(null, name);
            if (!(value instanceof String)) throw new IllegalStateException("non_string");
            out.put("ok", Boolean.TRUE); out.put("value", value);
        } catch (Exception e) { out.put("ok", Boolean.FALSE); out.put("error_type", errorType(e)); }
          catch (LinkageError e) { out.put("ok", Boolean.FALSE); out.put("error_type", errorType(e)); }
        return out;
    }

    private static String raw(Object record) {
        if (!(record instanceof Map)) return null;
        Map<?, ?> value = (Map<?, ?>) record;
        return Boolean.TRUE.equals(value.get("ok")) && value.get("value") instanceof String
            ? (String) value.get("value") : null;
    }

    private static Map<String, Object> hashFile(File file, int cap) {
        Map<String, Object> out = map();
        out.put("requested_path", file.getPath());
        FileInputStream input = null;
        try {
            if (!file.isFile() || !file.canRead()) throw new java.io.IOException("not_readable_regular_file");
            if (file.length() > cap) throw new java.io.IOException("file_size_cap");
            input = new FileInputStream(file);
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] block = new byte[4096]; int total = 0; int count;
            while ((count = input.read(block)) != -1) {
                total += count;
                if (total > cap) throw new java.io.IOException("stream_size_cap");
                md.update(block, 0, count);
            }
            StringBuilder hex = new StringBuilder();
            for (byte value : md.digest()) {
                int unsigned = value & 255;
                if (unsigned < 16) hex.append('0');
                hex.append(Integer.toHexString(unsigned));
            }
            out.put("bytes", Integer.valueOf(total)); out.put("sha256", hex.toString()); out.put("ok", Boolean.TRUE);
        } catch (Exception e) { out.put("ok", Boolean.FALSE); out.put("error_type", errorType(e)); }
        finally { if (input != null) try { input.close(); } catch (Exception ignored) { } }
        return out;
    }
    private static Map<String, Object> map() { return new LinkedHashMap<String, Object>(); }
    private static String errorType(Throwable error) {
        Throwable value = error instanceof InvocationTargetException
            && ((InvocationTargetException) error).getCause() != null ? error.getCause() : error;
        return value.getClass().getName();
    }
}
