#!/system/bin/sh
# Runs as root after services stop and before the APK and tree are removed.
# Leaves /data/data alone, so profiles and presets survive a reinstall.
export PATH=/data/nemesis/bin:/sbin:/vendor/bin:/system/sbin:/system/bin:/system/xbin
rm -f /storage/upgrade/active-sound/packs/studio-*.aspack 2>/dev/null
rm -f /storage/upgrade/active-sound/packs/studio-assets-*.zip 2>/dev/null
exit 0
