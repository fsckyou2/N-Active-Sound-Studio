package com.grandeur5w.activesound;

import android.os.IBinder;
import android.os.Parcel;
import android.os.SystemClock;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;

/**
 * Read-only CE1 EV inputs for the US Ioniq 6 Gen5W unit.
 *
 * <p>Differences from the Grandeur ICE adapter, and why:
 *
 * <ul>
 * <li><b>No frame decoding.</b> {@code /system/bin/hscand} is the same binary on both cars,
 *     so the {@code hscan_mux} framing is shared, but the MICOM function codes inside a batch
 *     are not: this firmware publishes the GEN3 CAN matrix, where the Grandeur's 0x20 (EMS11
 *     engine speed) is a battery message and 0x73, 0x5e, 0x5f, 0x30 carry other signals
 *     entirely. The stream is therefore read for liveness only, and its function codes are
 *     counted into the diagnostics so the mapping can be finished from a real capture.
 * <li><b>No transaction 37.</b> On this build {@code tm_hscan_service} code 37 is
 *     {@code setCanSignalValue}, which <em>writes</em> to the car. It is never called. Drive
 *     values come from the read-only getters audited in this firmware's
 *     {@code ITM_HSCANService$Stub}: {@code getAccelPdlVal} (0xbd, float %),
 *     {@code getGearPosition} (0x78, int), {@code getCylPrsrVal} (0xbe, float).
 *     {@code getCarSpeed} is deliberately not used: it is the one getter that enforces
 *     {@code com.hkmc.permission.AUTOMOTIVE_STATE}. Road speed comes from the BCM, whose
 *     {@code getSpeedUnit}/{@code getSpeed_KMHUnit} codes (0x2e/0x2f) are unchanged here.
 * <li><b>Modeled engine speed.</b> The car has no engine and no multi-speed gearbox, so
 *     {@link EvGearboxModel} synthesises both from road speed, pedal and selector.
 * </ul>
 */
final class Ioniq6EvInput extends VehicleInputSource {
    static final Factory FACTORY = new Factory("hscan-ceev-ev", VehiclePlatforms.Powertrain.EV,
            "modeled", "modeled") {
        @Override VehicleInputSource create(VehicleReader reader, VehiclePlatforms.Platform platform) {
            return new Ioniq6EvInput(reader);
        }
    };

    private static final String SERVICE = "tm_hscan_service";
    private static final String DESCRIPTOR = "com.hkmc.telematics.hscan.tm_interface.ITM_HSCANService";
    private static final String BCM_SERVICE = "com.hkmc.micom.bcm", BCM_DESCRIPTOR = "com.hkmc.bcm.IBCMService";

    /** Read-only transaction codes from this firmware's ITM_HSCANService stub. */
    private static final int ACCEL_PEDAL = 0xbd, GEAR_POSITION = 0x78, CYL_PRESSURE = 0xbe;
    /** GEAR_SEL_DISP from TM_HSCANDefine: P=0, B=1, ECO=2, D=5, N=6, R=7, no-display=9. */
    private static final int SEL_PARK = 0, SEL_B = 1, SEL_DRIVE = 5, SEL_NEUTRAL = 6, SEL_REVERSE = 7;

    static final long CAR_POLL_NS = 20000000L;
    static final long SPEED_POLL_MS = 50L;
    /** Gear and brake move far slower than the pedal; read them every fifth car tick. */
    static final int SLOW_DIVIDER = 5;

    // Binder calls cannot be interrupted. One process-wide lease per service bounds a stuck reader.
    private static final AtomicBoolean CAR_LEASE = new AtomicBoolean();
    private static final AtomicBoolean SPEED_LEASE = new AtomicBoolean();

    private final VehicleReader reader;
    private final SoundLog log;
    private final AtomicBoolean active;
    private final SignalState signals;
    private final LiveModel motion;
    private final EvGearboxModel gearbox = new EvGearboxModel();

    private volatile SocketCapture socket;
    private volatile Thread carWorker, speedWorker;
    private volatile long streamArrivalNs = -1;
    private volatile long carPolls, pedalSuccess, gearSuccess, brakeSuccess, modelSteps;
    private volatile long lastPollNs, maxPollNs;
    private volatile double lastRpm = Double.NaN, lastSpeedKph = Double.NaN;
    private volatile int lastSelectorRaw = -1, lastSelectorPublished = -1;
    private volatile long speedPolls, speedSuccess;
    private volatile String speedStatus = "차속 수신 대기", carStatus = "페달 수신 대기";
    /** Function codes seen in the stream, so an owner's report can finish the GEN3 mapping. */
    private final long[] functionCounts = new long[256];
    private volatile long batches, records;

    private Ioniq6EvInput(VehicleReader reader) {
        this.reader = reader;
        this.active = reader.active;
        this.signals = reader.signals;
        this.motion = reader.motion;
        this.log = reader.log;
    }

    private static void inputPriority() {
        try { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DISPLAY); }
        catch (RuntimeException denied) { /* Keep the ordinary priority if this build refuses it. */ }
    }

    @Override void close() {
        Thread car = carWorker;
        if (car != null) car.interrupt();
        Thread speed = speedWorker;
        if (speed != null) speed.interrupt();
        SocketCapture capture = socket;
        if (capture != null) capture.close("sound_session_stopped");
    }

    @Override void read() throws Exception {
        inputPriority();
        HscanFrameDecoder decoder = HscanFrameDecoder.forBatches(new HscanFrameDecoder.BatchSink() {
            public void onBatch(int sender, int receiver, int type, int function, boolean fd,
                                boolean complete, int count, byte[] bytes, int offset, long at) {
                if (!active.get()) return;
                observeStream(complete, count, bytes, offset, at);
            }
        });
        try {
            if (!active.get()) return;
            Class<?> serviceManager = Class.forName("android.os.ServiceManager");
            Method getter = serviceManager.getMethod("getService", String.class);
            Object result = getter.invoke(null, SERVICE);
            if (!(result instanceof IBinder)) throw new IllegalStateException("HSCAN service unavailable");
            IBinder binder = (IBinder) result;
            if (!DESCRIPTOR.equals(binder.getInterfaceDescriptor())) {
                throw new IllegalStateException("HSCAN descriptor mismatch");
            }
            SocketCapture capture = SocketCapture.borrowed(active);
            socket = capture;
            if (!capture.start()) throw new IllegalStateException("Input socket reader unavailable");
            startCarReader(binder);
            startSpeedReader();
            reader.status = "페달·차속 수신 대기";

            while (active.get() && !capture.stopped()) {
                SocketCapture.Chunk chunk;
                int drained = 0;
                while (active.get() && drained++ < SocketCapture.QUEUE_CAPACITY && (chunk = capture.poll()) != null) {
                    try {
                        if (!decoder.feed(chunk.bytes, 0, chunk.length, chunk.arrivalNs)) {
                            throw new IllegalStateException("HSCAN input parse overflow");
                        }
                    } finally { capture.release(chunk); }
                }
                reader.status = signals.audioReady(SignalClock.INSTANCE)
                        ? "실차 모델 RPM·페달 수신" : "페달·차속 유효값 대기";
                Thread.sleep(5);
            }
        } finally {
            active.set(false);
            signals.close();
            motion.stop();
            Thread cw = carWorker;
            if (cw != null) {
                cw.interrupt();
                try { cw.join(250); } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
            }
            Thread sw = speedWorker;
            if (sw != null) {
                sw.interrupt();
                try { sw.join(250); } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
            }
            SocketCapture s = socket;
            if (s != null) {
                s.close("reader_end");
                s.awaitClosed();
                s.discardPending();
                log.event("socket_end", s.stats());
            }
            log.event("hscan_functions", streamSurvey());
            decoder.gap();
        }
    }

    /**
     * Liveness only. The batch is validated by the decoder; its records are counted, never
     * interpreted as signals, because the GEN3 function-code table is not the Grandeur's.
     */
    private void observeStream(boolean complete, int count, byte[] bytes, int offset, long at) {
        if (!complete || at < 0) return;
        streamArrivalNs = at;
        motion.stream(at);
        batches++;
        int p = offset + 3;
        for (int n = 0; n < count; n++) {
            int fn = bytes[p++] & 255;
            int length = bytes[p++] & 255;
            functionCounts[fn]++;
            records++;
            p += length;
        }
    }

    private void startCarReader(final IBinder binder) {
        if (!CAR_LEASE.compareAndSet(false, true)) throw new IllegalStateException("이전 차량 읽기 종료 대기");
        Thread t = new Thread(new Runnable() { public void run() {
            inputPriority();
            int tick = 0;
            try {
                while (active.get()) {
                    long began = SystemClock.elapsedRealtimeNanos();
                    carPolls++;
                    try {
                        double pedal = pedalPercent(binder);
                        pedalSuccess++;
                        if ((tick % SLOW_DIVIDER) == 0) readSelector(binder, began);
                        if ((tick % SLOW_DIVIDER) == 2) readBrake(binder, began);
                        long end = SystemClock.elapsedRealtimeNanos();
                        lastPollNs = end - began;
                        maxPollNs = Math.max(maxPollNs, lastPollNs);
                        if (lastPollNs < 0 || lastPollNs > SignalState.MAX_AGE_NS) {
                            signals.rpmFailed();
                            carStatus = "차량 읽기 지연";
                        } else {
                            publishDrive(pedal, began);
                            carStatus = "페달 수신";
                        }
                    } catch (Exception failure) {
                        signals.rpmFailed();
                        gearbox.reset();
                        carStatus = "페달 미수신 · " + failure.getClass().getSimpleName();
                        if (!binder.isBinderAlive()) throw failure;
                    }
                    tick++;
                    long left = CAR_POLL_NS - (SystemClock.elapsedRealtimeNanos() - began);
                    if (left > 0) Thread.sleep(left / 1000000L, (int) (left % 1000000L));
                }
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            } catch (Exception failure) {
                reader.status = "차량 수신 중지: " + failure.getClass().getSimpleName();
                signals.rpmFailed();
                active.set(false);
                SocketCapture c = socket;
                if (c != null) c.close("car_reader_error");
                log.text("reader_error", reader.status);
            } finally { CAR_LEASE.set(false); }
        }}, "ceev-car-getters");
        carWorker = t;
        try { t.start(); } catch (RuntimeException failure) { CAR_LEASE.set(false); throw failure; }
    }

    /**
     * Step the sound model and publish it. The engine speed is modeled, so it carries the
     * oldest arrival among the inputs it was computed from, as the contract requires.
     */
    private void publishDrive(double pedal, long pedalAt) {
        long stream = streamArrivalNs;
        if (stream < 0) return;
        LiveModel.Snapshot now = motion.snapshot(pedalAt);
        Double speed = now.speedKph;
        if (speed == null) {
            signals.rpmFailed();
            gearbox.reset();
            return;
        }
        // The published code, not the raw one: B is driven as D, and the model's
        // forward test only knows LiveModel's selector codes.
        int selector = lastSelectorPublished;
        boolean reverse = selector == SEL_REVERSE;
        boolean driving = reverse || EvGearboxModel.forward(selector);
        if (!driving) {
            // P or N: hold idle and publish nothing the audio window can act on.
            gearbox.reset();
            signals.rpmFailed();
            return;
        }
        lastSpeedKph = speed.doubleValue();
        double rpm = gearbox.step(speed.doubleValue(), pedal, reverse, pedalAt);
        lastRpm = rpm;
        modelSteps++;
        long oldest = Math.min(pedalAt, stream);
        if (!reverse) motion.modeledGear(gearbox.gear(), pedalAt);
        signals.observeDrive(rpm, oldest, pedal, pedalAt, stream);
    }

    private void readSelector(IBinder binder, long at) throws Exception {
        int raw = transactInt(binder, GEAR_POSITION);
        lastSelectorRaw = raw;
        gearSuccess++;
        // B is a forward driving mode with stronger regen; the sound follows D for it.
        int published = raw == SEL_B ? SEL_DRIVE : raw;
        switch (published) {
            case SEL_PARK: case SEL_DRIVE: case SEL_NEUTRAL: case SEL_REVERSE:
                break;
            default:
                // ECO (2), no-display (9) and anything unexpected: no engagement, no sound.
                // If selector_raw shows one of these while actually driving, map it here.
                published = -1;
                break;
        }
        lastSelectorPublished = published;
        motion.selector(published, at);
    }

    private void readBrake(IBinder binder, long at) throws Exception {
        float value = transactFloat(binder, CYL_PRESSURE);
        if (Float.isNaN(value) || Float.isInfinite(value) || value < 0 || value > 400) return;
        brakeSuccess++;
        // Reference only: the physical unit of getCylPrsrVal is not calibrated on this car.
        motion.brakeBar(value, at);
    }

    private static double pedalPercent(IBinder binder) throws Exception {
        float value = transactFloat(binder, ACCEL_PEDAL);
        if (Float.isNaN(value) || Float.isInfinite(value) || value < 0 || value > 100) {
            throw new IllegalStateException("Pedal outside range");
        }
        return value;
    }

    private static float transactFloat(IBinder binder, int code) throws Exception {
        if (!allowed(code)) throw new IllegalArgumentException("HSCAN read not allowed");
        if (!binder.isBinderAlive()) throw new IllegalStateException("HSCAN binder died");
        Parcel request = Parcel.obtain(), reply = Parcel.obtain();
        try {
            request.writeInterfaceToken(DESCRIPTOR);
            if (!binder.transact(code, request, reply, 0)) throw new IllegalStateException("HSCAN getter unhandled");
            reply.readException();
            if (reply.dataAvail() != 4) throw new IllegalStateException("HSCAN float reply size");
            return reply.readFloat();
        } finally { request.recycle(); reply.recycle(); }
    }

    private static int transactInt(IBinder binder, int code) throws Exception {
        if (!allowed(code)) throw new IllegalArgumentException("HSCAN read not allowed");
        if (!binder.isBinderAlive()) throw new IllegalStateException("HSCAN binder died");
        Parcel request = Parcel.obtain(), reply = Parcel.obtain();
        try {
            request.writeInterfaceToken(DESCRIPTOR);
            if (!binder.transact(code, request, reply, 0)) throw new IllegalStateException("HSCAN getter unhandled");
            reply.readException();
            if (reply.dataAvail() != 4) throw new IllegalStateException("HSCAN int reply size");
            return reply.readInt();
        } finally { request.recycle(); reply.recycle(); }
    }

    /** Whitelist. Nothing outside these three read-only getters is ever transacted. */
    private static boolean allowed(int code) {
        return code == ACCEL_PEDAL || code == GEAR_POSITION || code == CYL_PRESSURE;
    }

    private void startSpeedReader() {
        if (!active.get()) return;
        if (!SPEED_LEASE.compareAndSet(false, true)) { speedStatus = "이전 차속 읽기 종료 대기"; return; }
        Thread t = new Thread(new Runnable() { public void run() {
            try {
                if (!active.get()) return;
                Object service = Class.forName("android.os.ServiceManager")
                        .getMethod("getService", String.class).invoke(null, BCM_SERVICE);
                if (!(service instanceof IBinder)) throw new IllegalStateException("BCM unavailable");
                IBinder binder = (IBinder) service;
                if (!BCM_DESCRIPTOR.equals(binder.getInterfaceDescriptor())) {
                    throw new IllegalStateException("BCM descriptor mismatch");
                }
                while (active.get()) {
                    long began = SystemClock.elapsedRealtimeNanos();
                    speedPolls++;
                    try {
                        // Same whitelist, order and unit-stability guard as the V039 adapter.
                        int before = (int) bcmRead(binder, 46, false);
                        double value = bcmRead(binder, 47, true);
                        int after = (int) bcmRead(binder, 46, false);
                        long end = SystemClock.elapsedRealtimeNanos();
                        if (active.get() && end >= began && end - began < LiveModel.DYNAMIC_TTL_NS) {
                            motion.speed(value, before, after, end);
                            speedSuccess++;
                            speedStatus = "차속 캐시 수신";
                        } else motion.speedFailed();
                    } catch (Exception e) {
                        motion.speedFailed();
                        speedStatus = "차속 미수신 · " + e.getClass().getSimpleName();
                        if (!binder.isBinderAlive()) break;
                    }
                    long waitMs = SPEED_POLL_MS - (SystemClock.elapsedRealtimeNanos() - began) / 1000000L;
                    if (waitMs > 0) Thread.sleep(waitMs);
                }
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                speedStatus = "차속 미수신 · " + e.getClass().getSimpleName();
            } finally {
                motion.speedFailed();
                SPEED_LEASE.set(false);
            }
        }}, "ceev-speed-cache");
        speedWorker = t;
        t.setDaemon(true);
        try { t.start(); } catch (RuntimeException failure) { SPEED_LEASE.set(false); speedStatus = "차속 작업 시작 실패"; }
    }

    private static double bcmRead(IBinder binder, int code, boolean floating) throws Exception {
        if (!((code == 46 && !floating) || (code == 47 && floating))) {
            throw new IllegalArgumentException("BCM read not allowed");
        }
        if (!binder.isBinderAlive()) throw new IllegalStateException("BCM binder died");
        Parcel request = Parcel.obtain(), reply = Parcel.obtain();
        try {
            request.writeInterfaceToken(BCM_DESCRIPTOR);
            if (!binder.transact(code, request, reply, 0)) throw new IllegalStateException("BCM getter unhandled");
            reply.readException();
            if (reply.dataAvail() != 4) throw new IllegalStateException("BCM getter size");
            return floating ? reply.readFloat() : reply.readInt();
        } finally { request.recycle(); reply.recycle(); }
    }

    /** The observed GEN3 function codes, for an owner's compatibility report. */
    private JSONObject streamSurvey() {
        JSONObject out = new JSONObject();
        JSONArray seen = new JSONArray();
        try {
            for (int fn = 0; fn < functionCounts.length; fn++) {
                if (functionCounts[fn] == 0) continue;
                seen.put(new JSONObject().put("fn", fn).put("records", functionCounts[fn]));
            }
            out.put("batches", batches).put("records", records).put("functions", seen);
            out.put("interpreted_as_signals", false);
            out.put("note", "GEN3 CAN function codes; the Grandeur ICE table does not apply here");
        } catch (JSONException ignored) { }
        return out;
    }

    @Override JSONObject diagnostics(SignalState.Snapshot values) {
        JSONObject data = new JSONObject();
        try {
            data.put("pedal_percent", finiteOrNull(values.pedal));
            data.put("pedal_arrival_age_ms", values.pedalArrivalAgeMs);
            data.put("stream_arrival_age_ms", values.streamArrivalAgeMs);
            data.put("inputs_valid", values.inputsValid).put("ready", values.ready);
            data.put("sound_rpm", finiteOrNull(values.rpm));
            data.put("sound_rpm_source", "modeled_ev_gearbox");
            data.put("sound_rpm_measured", false);
            data.put("model_speed_kph", finiteOrNull(lastSpeedKph));
            data.put("model_rpm", finiteOrNull(lastRpm));
            data.put("model_gear", gearbox.gear());
            data.put("model_shifts", gearbox.shifts());
            data.put("model_shifting", gearbox.shifting());
            data.put("model_steps", modelSteps);
            data.put("model_virtual_gears", EvGearboxModel.GEARS);
            data.put("car_polls", carPolls).put("pedal_successful_polls", pedalSuccess);
            data.put("gear_successful_polls", gearSuccess).put("brake_successful_polls", brakeSuccess);
            data.put("car_poll_interval_target_ms", CAR_POLL_NS / 1000000L);
            data.put("last_poll_duration_ns", lastPollNs).put("max_poll_duration_ns", maxPollNs);
            data.put("car_status", carStatus);
            data.put("pedal_source", "ITM_HSCANService.getAccelPdlVal");
            data.put("selector_source", "ITM_HSCANService.getGearPosition");
            data.put("selector_raw", lastSelectorRaw);
            data.put("selector_published", lastSelectorPublished);
            data.put("selector_b_driven_as_d", lastSelectorRaw == SEL_B);
            data.put("brake_source", "ITM_HSCANService.getCylPrsrVal");
            data.put("brake_physical_calibration_verified", false);
            data.put("brake_reference_only", true);
            data.put("speed_source", "BCM.getSpeed_KMHUnit");
            data.put("speed_polls", speedPolls).put("speed_successful_polls", speedSuccess);
            data.put("speed_status", speedStatus);
            data.put("vehicle_writes", 0);
            data.put("set_can_signal_value_calls", 0);
            LiveModel.Snapshot m = reader.motion(SystemClock.elapsedRealtimeNanos());
            data.put("speed_kph", m.speedKph == null ? JSONObject.NULL : m.speedKph);
            data.put("speed_unit_raw", m.speedUnit).put("speed_age_ms", m.speedAgeMs);
            data.put("gear_label", m.gear == null ? JSONObject.NULL : m.gear);
            data.put("current_gear", JSONObject.NULL);
            data.put("sound_gear", m.soundGear);
            data.put("forward_engagement", m.forwardEngagement);
            data.put("shift_progress_source", "modeled");
            data.put("hscan_functions", streamSurvey());
        } catch (Exception ignored) { }
        return data;
    }

    private static Object finiteOrNull(double value) {
        return Double.isNaN(value) || Double.isInfinite(value) ? JSONObject.NULL : value;
    }
}
