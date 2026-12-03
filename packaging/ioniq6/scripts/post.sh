#!/system/bin/sh
# Runs as root after the tree is copied and the APK is installed.
# cwd is /data/nemesis/apps/ioniq6.activesound. Touches nothing under /system.
export PATH=/data/nemesis/bin:/sbin:/vendor/bin:/system/sbin:/system/bin:/system/xbin
export LD_LIBRARY_PATH=/vendor/lib:/system/lib

packs=/storage/upgrade/active-sound/packs
mkdir -p "$packs" 2>/dev/null
if [ -d packs ]; then
  for f in packs/*; do
    [ -f "$f" ] || continue
    cp "$f" "$packs"/ || exit 1
  done
fi
chmod 755 "$packs" 2>/dev/null
for f in "$packs"/*; do
  [ -f "$f" ] && chmod 644 "$f" 2>/dev/null
done
exit 0
