package com.grandeur5w.activesound;

import android.media.AudioManager;

/** Only our allocated stream is configured. Front/rear is a candidate, not a speaker test. */
final class OemMixRoute implements VehicleAudioRoute {
    private static final int FRONT_REAR=6;
    private static final int[] GUIDANCE_IDS={3,13,18,19,25};
    private static final int[] CRITICAL_IDS={2,5,6,7,9,11,12,16,17,20,21,23,24,69,70};
    /**
     * MicomAudioManagerConstant.VolumeGroup.VOLUMEGROUP_NAVI. Both Gen5W firmwares
     * carry the same table, so the navigation group is 6 on the Grandeur and the CE1 EV.
     */
    static final Integer NAVI_VOLUME_GROUP = Integer.valueOf(6);
    /** MicomAudioManagerConstant.StreamType.NAVI: the factory guidance stream. */
    private static final int GUIDANCE_REFERENCE_STREAM = 3;
    private static final int MIN_SPEC_STEP = 55;
    private final SoundLog log;
    /** null: adopt the reference stream's group instead of requiring a known one. */
    private final Integer expectedVolumeGroup;
    private Object manager;
    private Class<?> api;
    private int stream=-1;
    private boolean attempted;
    OemMixRoute(SoundLog log) { this(log, NAVI_VOLUME_GROUP); }
    OemMixRoute(SoundLog log, Integer expectedVolumeGroup) {
        this.log=log; this.expectedVolumeGroup=expectedVolumeGroup;
    }
    private void manager() throws Exception {
        if(api==null)api=Class.forName("com.hkmc.media.MicomAudioManager");
        if(manager==null)manager=api.getConstructor().newInstance();
    }
    private Object call(String name,Class<?>[] types,Object... args)throws Exception {
        return api.getMethod(name,types).invoke(manager,args);
    }
    private static int field(Object value,String name)throws Exception {
        return value.getClass().getField(name).getInt(value);
    }
    /** Read-only stack inspection works before any own stream allocation. */
    @Override public int priorityKind() throws Exception {
        manager();
        Class<?>[] one={int.class};
        // Critical wins, even if a guidance stream is active at the same time.
        for(int id:CRITICAL_IDS)if(Boolean.TRUE.equals(call("hasStreamTypeInAudioStack",one,id))) {
            return CRITICAL;
        }
        for(int id:GUIDANCE_IDS)if(Boolean.TRUE.equals(call("hasStreamTypeInAudioStack",one,id))) {
            return GUIDANCE;
        }
        return NONE;
    }
    private int priorityForOpen(AudioManager audio) throws Exception {
        int current=priorityKind();
        return audio.getMode()==AudioManager.MODE_NORMAL?current:CRITICAL;
    }
    /** Returns the priority that deferred the start, or NONE when our route is open. */
    @Override public int open(AudioManager audio) throws Exception {
        manager();
        int step=Class.forName("com.hkmc.internal.BuildInfo").getField("STEP_OF_SPEC").getInt(null);
        if(step<MIN_SPEC_STEP)throw new IllegalStateException("Front/rear route is unavailable for spec step: "+step);
        int current=priorityForOpen(audio);
        if(current!=NONE)return current;
        Class<?>[] one={int.class};
        stream=((Integer)call("createStreamType",new Class<?>[]{String.class,int.class,int.class},
                "com.grandeur5w.activesound.mixprobe",4,53)).intValue();
        if(stream<77||stream>1076)throw new IllegalStateException("Own stream allocation rejected: "+stream);
        Object stp=call("getStreamTypeParameter",one,stream);
        if(stp==null)throw new IllegalStateException("Missing own stream parameters");
        Class<?> type=stp.getClass();
        if(field(stp,"mChannel")!=4||field(stp,"mType")!=53)
            throw new IllegalStateException("Unexpected own route type");
        // The OEM may return true without applying a new route when this same
        // stream and arguments are already on top. End only our stale activation
        // before changing its definition, then require its stack entry to vanish.
        boolean wasActive=Boolean.TRUE.equals(call("hasStreamTypeInAudioStack",one,stream));
        log.text("oem_mix_reinitialize","own_stream="+stream+"; phase=before; was_active="+wasActive);
        if(wasActive) {
            attempted=true;
            if(!close())throw new IllegalStateException("Own stale route return unconfirmed");
            if(Boolean.TRUE.equals(call("hasStreamTypeInAudioStack",one,stream))) {
                attempted=true;
                throw new IllegalStateException("Own stale route is still active");
            }
            // Refresh after IPC: never apply a pre-return parameter object.
            stp=call("getStreamTypeParameter",one,stream);
            if(stp==null||field(stp,"mChannel")!=4||field(stp,"mType")!=53)
                throw new IllegalStateException("Own route changed during stale return");
            type=stp.getClass();
        }
        log.text("oem_mix_reinitialize","own_stream="+stream+"; phase=after; active=false; returned_stale="+wasActive);
        // Confirm a real public int field before mutating our own object.
        field(stp,"mSoundPosition");
        Object reference=call("getStreamTypeParameter",one,GUIDANCE_REFERENCE_STREAM);
        int group=reference==null?-1:field(reference,"mVolumeGroup");
        log.text("oem_mix_volume_group","reference_stream="+GUIDANCE_REFERENCE_STREAM+"; group="+group
                +"; expected="+(expectedVolumeGroup==null?"any":expectedVolumeGroup.toString()));
        if(expectedVolumeGroup!=null){
            if(group!=expectedVolumeGroup.intValue())throw new IllegalStateException("Unverified volume group: "+group);
        }else if(group<0)throw new IllegalStateException("Guidance volume group unavailable: "+group);
        type.getField("mVolumeGroup").setInt(stp,group);
        type.getField("mNotAdjustVolumeByKnob").setBoolean(stp,true);
        type.getField("mSoundPosition").setInt(stp,FRONT_REAR);
        call("setStreamTypeParameter",new Class<?>[]{int.class,type},stream,stp);
        Object applied=call("getStreamTypeParameter",one,stream);
        if(applied==null||field(applied,"mChannel")!=4||field(applied,"mType")!=53
                ||field(applied,"mVolumeGroup")!=group||field(applied,"mSoundPosition")!=FRONT_REAR
                ||!applied.getClass().getField("mNotAdjustVolumeByKnob").getBoolean(applied))
            throw new IllegalStateException("Own route parameter readback mismatch");
        log.text("oem_mix_config","own_stream="+stream+"; channel=4; type=53; volume_group="+group
                +"; sound_position="+FRONT_REAR+"; spec_step="+step
                +"; readback=true; PCM_stream=9; front_rear_candidate=true; physical_speakers_unverified=true; no group volume setter");
        // Configuration IPC may take time. Never start over a newly active priority stream.
        current=priorityForOpen(audio);
        if(current!=NONE)return current;
        attempted=true; // False/throw may follow insertion into the OEM stack.
        Object result=call("startAudio",new Class<?>[]{int.class,int.class,int.class},stream,0,0);
        log.text("oem_mix_start",String.valueOf(result));
        if(!Boolean.TRUE.equals(result)){
            current=priorityForOpen(audio);
            if(current!=NONE)return current;
            throw new IllegalStateException("OEM mix start rejected");
        }
        return NONE;
    }
    @Override public boolean recover() {
        try {
            manager();
            stream=((Integer)call("createStreamType",new Class<?>[]{String.class,int.class,int.class},
                    "com.grandeur5w.activesound.mixprobe",4,53)).intValue();
            if(stream<77||stream>1076)throw new IllegalStateException("Invalid own stream");
            // Recovery must still work when the new position/spec preflight is unavailable.
            if(Boolean.TRUE.equals(call("hasStreamTypeInAudioStack",new Class<?>[]{int.class},stream))) {
                attempted=true;return close();
            }
            return true;
        } catch(Exception error) {log.text("oem_mix_cleanup_error",error.toString());return false;}
    }
    @Override public boolean close() {
        if(!attempted)return true;
        try {
            Object result=call("endAudio",new Class<?>[]{int.class,int.class},stream,0);
            log.text("oem_mix_end",String.valueOf(result));
            // A priority transition may already have removed our legacy stack entry.
            if(Boolean.FALSE.equals(call("hasStreamTypeInAudioStack",new Class<?>[]{int.class},stream))){
                attempted=false;return true;
            }
            log.text("oem_mix_cleanup_error","Own stack entry removal unconfirmed; return remains pending");return false;
        } catch(Exception failure){log.text("oem_mix_cleanup_error",failure.toString());return false;}
    }
}
