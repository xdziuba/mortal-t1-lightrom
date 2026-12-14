# Mortal T1 LightROM

A cleaned-up, de-bloated, **de-spoofed** Google TV firmware for the cheap
**"Mortal T1"** Android TV box (Rockchip RK3518/RK3528, AIC8800 Wi-Fi/BT).

The stock firmware is slow, **fakes its RAM**, actively **blocks you from
installing apps that would reveal the real specs**, ships a **silent
remote-installer**, and wears the eMMC with permanent logging. This ROM strips
all of that and keeps a clean, fast Google TV with the Play Store working.

> ⚠️ **Flashing replaces your firmware and can brick the box. No warranty.**
> Read the whole README first. Do it only if you understand the risk.

---

## Is this for my box? (read before flashing)

Dozens of visually identical boxes are sold under many names; a wrong-family
ROM **will brick** yours. Only flash if **all** of these match:

| | |
|---|---|
| Marketing name | **Mortal T1** |
| Board / PCB marking | **XR8223518K-V1.0** |
| SoC | **RK3518 / RK3528** (shows as RK3528 in the Rockchip flash tool) |
| Wi-Fi / Bluetooth | **AIC8800** (D40 on this unit; D80 on close relatives) |
| Real RAM | **1.5 GiB** (stock lies and reports ~8 GB) |
| OS | **Google TV** (Android) |
| Stock build id | `DR822.R1.1.1.C1.02.V1.1.1.260528.GTV`, product `rk3518_box_32` |

Confirm the SoC in the Rockchip flash tool (Loader/Maskrom mode) **before**
writing anything. This box family is closely related to the
[sormy/tvbian](https://github.com/sormy/tvbian) R69-1 boards.

---

## Why this ROM exists — what's wrong with the stock firmware

Everything below was observed by dumping and analyzing the original image:

- **Fakes the RAM.** The box has **1.5 GiB** but the stock kernel is patched to
  report ~8 GB (inflated `MemTotal`/`MemFree` in `/proc/meminfo`).
- **Hides the lie.** The framework (`services.jar`) carries a **hardcoded
  blocklist of ~23 diagnostic apps** (AIDA64, CPU-Z, AnTuTu, DevCheck,
  fakedevicetest, …) — the system silently **refuses to install** them, so you
  can't easily measure the real hardware.
- **Silent remote installer.** A privileged app (`ChihiUpdate`) does silent
  installs from remote servers (`api.mexano.cc`, `api.temcin.cc`).
- **Sketchy vendor apps** running with system UID, including a **fake "Netflix"
  shortcut** that just opens a shop, plus assorted launchers/keys.
- **eMMC wear.** Persistent `logcat` is written to internal storage on every
  boot (`logd.logpersistd=logcatd`).
- **Bloat, slow UI, and a flaky Bluetooth remote** that drops key presses.

## What LightROM does better

- **Honest RAM** — kernel spoof removed; `/proc/meminfo` reports the real
  1.5 GiB.
- **Removed** the silent `ChihiUpdate` installer, the sketchy vendor apps and
  the fake-Netflix shortcut, plus store/OTA/junk packages.
- **Stopped** the persistent eMMC logging.
- **Bluetooth remote fix** — connection-parameter limit that stops the
  supervision-timeout disconnects, so the remote stops dropping clicks.
- **Lightweight launcher** (custom, ~37 MB vs ~125 MB for Google TV home; much
  smoother frame times) with only your apps + Play Store.
- **SmartTube** (ad-free YouTube) and **LeanKeyboard** (on-screen keyboard)
  preinstalled; the heavy YouTube and Chrome builds removed.
- **HDMI-CEC** enabled and tuned: the **TV remote controls the box**, and the
  box **sleeps/wakes together with the TV**.
- **Keeps Google TV + Play Store + Widevine L3**, so normal apps still install
  and streaming works (SD/L3 — this box has no L1).

Full technical change log: [CHANGES.md](CHANGES.md).

---

## Download

The flashable image (~2.5 GB) is too large for GitHub and is hosted
externally:

**▶ Download (archive.org): <https://archive.org/details/mortal-t1-lightrom-snapshot-cec>**

- File: `mortal-t1-lightrom-snapshot-cec.zip` (~1.4 GB)
- SHA-256: `3cf829ece15bb575c5e2ea3d4cfeafe468e797b7605c56d9c7f97d3f7c27c80d`

Inside the zip: `config.cfg` + an `Image/` folder (`super.img`, `boot.img`,
`uboot.img`, `recovery.img`, `misc.img`, …) and `SHA256SUMS.txt` to verify each
partition. The same `config.cfg` layout is in this repo under
[`flash/`](flash/). **The zip is firmware only — no flashing tool is bundled;**
see below for where to get it.

---

## How to flash

### Windows — RKDevTool (easiest)

1. Install the Rockchip USB driver (**DriverAssistant**) and **RKDevTool**
   (Rockchip's Windows tool — not redistributed here). Both downloads and the
   install steps are in Radxa's guide:
   <https://docs.radxa.com/en/rock5/rock5b/low-level-dev/install-os/rkdevtool_use>
2. Power off the box. Connect it to the PC with a **USB-A ↔ USB-A (OTG)** cable.
   This box enters **Loader** mode automatically when cabled to a PC.
3. In RKDevTool, open the **Upgrade Firmware** tab or load the included
   `config.cfg`, point each line at the matching file in `Image/`, and confirm
   the SoC shows **RK3528/RK3518**.
4. Click **Run**. When it finishes, **unplug the A–A cable** — the box only
   boots Android once the cable is removed.

> Do **not** flash `userdata.img` or `security.img` even if present — keep the
> box's own data and secure-key partitions.

### Linux / macOS — rkdeveloptool

Install **rkdeveloptool** from Rockchip's repo
(<https://github.com/rockchip-linux/rkdeveloptool>; on macOS: `brew install rkdeveloptool`).

```sh
# box in Loader mode (auto, when A–A cabled); check:
rkdeveloptool ld
# flash per partition by name, e.g.:
rkdeveloptool wlx boot   Image/boot.img
rkdeveloptool wlx super  Image/super.img
# ...then UNPLUG the A–A cable to boot Android.
```

### After flashing
- First boot takes ~1–2 minutes.
- To use the TV remote via CEC, make sure HDMI-CEC is enabled on your TV
  (Bravia Sync / VIERA Link / Anynet+ / SimpLink, etc.).

### Warnings
- The **bootloader is unlocked** — an orange "device can't be checked"
  message on boot is **normal**.
- Flashing can **brick** the box. Back up your current firmware first if you
  can. **No warranty, use at your own risk.**

---

## What's in this repo

| Path | What |
|---|---|
| [`launcher/`](launcher/) | Source of the custom lightweight launcher (`pl.tvhome.launcher`) |
| [`debloat/`](debloat/) | List of removed/disabled packages + a restore script |
| [`flash/`](flash/) | RKDevTool partition config (`config.cfg` / `config.ini`) |
| [`CHANGES.md`](CHANGES.md) | Detailed technical change log |

(The signing keystore and built APKs are intentionally **not** published.)

---

## Credits

- **SmartTube** — ad-free YouTube for TV, by [yuliskov](https://github.com/yuliskov/SmartTube)
- **LeanKeyboard** — TV on-screen keyboard, by [yuliskov](https://github.com/yuliskov/LeanKeyboard)
- **AOSP / Google** — Android & Google TV base
- **Rockchip** — RK3518/RK3528 platform & flashing tools
- **[sormy/tvbian](https://github.com/sormy/tvbian)** — reference for this board family

## Licensing

The **original files in this repo** (launcher source, scripts, config, docs)
are released under the **[MIT License](LICENSE)**.

The **flashable image is not covered by that license.** It is a modified
Android/Google TV build containing proprietary components owned by Google
(Google TV, Play Store, Widevine) and the hardware vendor (bootloader, kernel,
vendor partitions), plus the open-source apps above under their own licenses.
Those are redistributed under their respective terms; nothing here grants
rights to them. If you are a rights holder and want something removed, open an
issue.
