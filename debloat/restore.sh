#!/usr/bin/env bash
# Przywraca pakiety z debloat_list.txt (i launcher Google TV jako ekran glowny)
# Uzycie: ./restore.sh [adres:port]   domyslnie 192.168.1.100:2025
set -u
DEV="${1:-192.168.1.100:2025}"
cd "$(dirname "$0")"
adb -s "$DEV" shell "pm install-existing --user 0 com.xhsx.agingcheckservice" </dev/null
grep -vE '^\s*(#|$)' debloat_list.txt | awk '{print $1}' | while read -r p; do
  adb -s "$DEV" shell "pm enable --user 0 $p" </dev/null
done
adb -s "$DEV" shell "pm enable --user 0 com.google.android.apps.tv.launcherx" </dev/null
adb -s "$DEV" shell "su 0 pm disable com.google.android.tvlauncher" </dev/null
adb -s "$DEV" shell "cmd package set-home-activity --user 0 com.google.android.apps.tv.launcherx/.home.HomeActivity" </dev/null
adb -s "$DEV" shell "cmd appops set com.android.devicelockcontroller RUN_ANY_IN_BACKGROUND allow" </dev/null
adb -s "$DEV" shell "am set-standby-bucket com.android.devicelockcontroller active" </dev/null
adb -s "$DEV" shell "su 0 setprop persist.bleRemote.open 1" </dev/null
