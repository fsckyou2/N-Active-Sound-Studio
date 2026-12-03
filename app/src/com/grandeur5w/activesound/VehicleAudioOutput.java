package com.grandeur5w.activesound;

/** Couples an Android PCM stream with the matching head-unit routing and priority protocol. */
enum VehicleAudioOutput {
    OEM_MIX_V039("oem-mix-v039", 9) {
        @Override VehicleAudioRoute newRoute(SoundLog log) {
            return new OemMixRoute(log, OemMixRoute.NAVI_VOLUME_GROUP);
        }
    },
    /**
     * The CE1 EV unit exposes the same MicomAudioManager, StreamTypeParameter fields,
     * TYPE_TTS_MIXING (53), CHANNEL_TTS (4) and POSITION_FRONT_REAR (6); its
     * StreamType.NAVI is 3 and VolumeGroup.VOLUMEGROUP_NAVI is 6, the same as the
     * Grandeur's; and ro.product.opt.stepofspec is 105, past the front/rear gate. The
     * route therefore applies unchanged, and is registered separately so that what was
     * checked for this car stays recorded and can diverge later.
     */
    OEM_MIX_CEEV("oem-mix-ceev", 9) {
        @Override VehicleAudioRoute newRoute(SoundLog log) {
            return new OemMixRoute(log, OemMixRoute.NAVI_VOLUME_GROUP);
        }
    };

    final String id;
    final int pcmStream;

    VehicleAudioOutput(String id, int pcmStream) {
        this.id = id;
        this.pcmStream = pcmStream;
    }

    abstract VehicleAudioRoute newRoute(SoundLog log);
}
