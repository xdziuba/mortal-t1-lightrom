# Device tree

`rk-kernel.dtb` — the stock kernel device tree, carved from the original Android boot
image of the MORTAL T1 (board XR8223518K-V1.0, RK3528). There is no separate `resource`
partition on this unit; the DTB is appended to the kernel inside `boot`.

Useful for porting Linux/Armbian: it holds the real SDIO controller + clock, pin drive
settings and the Wi-Fi/BT enable + reset GPIO.
