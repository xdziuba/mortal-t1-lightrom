# Technical change log

What LightROM changes versus the stock `DR822.…260528.GTV` image, and how.
For tinkerers who want to reproduce or verify the work.

## Hardware (as dumped)

- Board PCB `XR8223518K-V1.0`; SoC reports as **RK3528** in RKDevTool (PCB name
  suggests RK3518); Wi-Fi/BT **AIC8800D40** over UART.
- **1.5 GiB** RAM (per DDR init and `/proc/iomem`); stock kernel fakes ~8 GB.
- Bootloader unlocked; `vbmeta` has verification disabled (flags=2), no AVB in
  fstab, plain ext4 — so in-place edits and rebuilding `super.img` are feasible
  without re-signing.

## RAM de-spoof

The 32-bit ARM kernel `Image` (LZ4-compressed) was patched (3 bytes):
- `si_meminfo`: skip the `+512 MB` added to `totalram`/`freeram` and the flag
  that also inflates `si_mem_available`.
- `meminfo_proc_show`: `MemTotal`/`MemFree` shift `lsl #4` → `lsl #2`.

Result: `MemTotal` now ≈ **1 523 416 kB** (truthful). The LZ4 chunk was
re-encoded at the exact original size so the boot image layout is unchanged.

## Removed / disabled packages

Silent installer and sketchy vendor apps removed:
`ChihiUpdate` (silent remote installs from `api.mexano.cc` / `api.temcin.cc`),
`com.liajt.otaapk` (OTA), AppStore/AppStor-LG, StressTest, preinstalled
Xuper / aptoidetv / kora / airscreen, `com.liajt.setkey`,
`com.xhsx.launcherstart` (system uid), `com.example.urlindexshop` (the fake
"Netflix" shortcut, system uid).

General bloat disabled (full list in [`debloat/debloat_list.txt`](debloat/debloat_list.txt),
undo with [`debloat/restore.sh`](debloat/restore.sh)); the heavy
`com.google.android.youtube.tv` and Chrome builds removed.

## eMMC wear

`product/etc/build.prop`: `logd.logpersistd=logcatd` commented out — stops
persistent `logcat -b all` being written to internal storage every boot.

## Bluetooth remote drops

Root cause: the BLE remotes request an aggressive connection-parameter update
(≈20 ms interval, latency 49, 4 s supervision timeout); after the AIC8800
controller applies it the link dies on supervision timeout ~4 s later → lost /
repeated clicks.

Fix: `bluetooth.core.gap.le.conn.min.limit=3201` in `product/etc/build.prop`,
which makes the stack reject those requests (link stays 15 ms / latency 0).

> Do **not** read `/proc/bluetooth/sleep/{btwrite,lpm}` on this box — the
> vendor driver does a bad `memcpy` to a user pointer and panics the kernel.
> Writing is fine.

## Launcher

Custom launcher `pl.tvhome.launcher` ([source](launcher/)) set as HOME;
`com.google.android.apps.tv.launcherx` and `com.google.android.tvrecommendations`
disabled. Measured vs Google TV home: ~37 MB vs ~125 MB PSS; median frame
~20 ms vs ~38 ms; p99 ~40 ms vs ~600 ms.

## Preinstalled apps

SmartTube (`org.smarttube.stable`, self-updating) and LeanKeyboard
(`org.liskovsoft.androidtv.rukeyboard`) are dropped into `/system/preinstall/`
and installed on first boot by the stock `preinstall.sh` mechanism.

## HDMI-CEC

Enabled and tuned at runtime via global settings (baked into `preinstall.sh`):
- `hdmi_control_enabled=1` (stock sets it to 0) — this legacy global is the
  effective master on this ROM.
- `hdmi_control_auto_wakeup_enabled=1` — box wakes when the TV turns on.
- `hdmi_control_auto_device_off_enabled=1` — box sleeps when the TV turns off.

Note: if CEC shows `physical_address: 0xFFFF` / `mIsCecAvailable: false` after
replugging the HDMI cable, reboot the box **with the TV on and on the box's
input** so the driver re-reads EDID.

## How the image is built

No root and no re-signing needed (verification is disabled on this box):

1. `lpunpack super.img` → per-partition images.
2. Grow `system.img` with `e2fsck` + `resize2fs`; edit files in place with
   `debugfs` (`write` / `rm` / `sif` for mode/gid / `ea_set` for the SELinux
   xattr). SELinux is permissive on this build, so context mismatches are
   non-fatal.
3. Repack with `lpmake` (8 read-only dynamic partitions in group
   `rockchip_dynamic_partitions`, super device 2 516 582 400 bytes,
   metadata-size 65536, metadata-slots 2). "Invalid sparse" warnings from
   lpmake are harmless — it falls back to raw.

The `boot.img` is the RAM-fix build; `super.img` carries everything else.
Never flash the dump's `userdata.img` or `security.img`.
