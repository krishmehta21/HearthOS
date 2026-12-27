import io
import math
import os
import shutil
import tarfile
import zipfile
from PIL import Image, ImageDraw, ImageFont

WORK = os.path.expanduser(r"~\Downloads\T515-Flash")
OUT_DIR = os.path.join(WORK, "CyberOS")
os.makedirs(OUT_DIR, exist_ok=True)

# Fonts
FONT_BOLD = r"C:\Windows\Fonts\consolab.ttf"
FONT_REG = r"C:\Windows\Fonts\consola.ttf"
FONT_WIDE = r"C:\Windows\Fonts\bahnschrift.ttf"

def load_font(path, size):
    try:
        return ImageFont.truetype(path, size)
    except Exception:
        return ImageFont.load_default()

BG = (11, 10, 9)             # #0B0A09 deep obsidian black
AMBER = (229, 174, 83)        # #E5AE53 primary warm amber
AMBER_DIM = (118, 86, 40)     # #765628 subtle bronze border/dim accent
AMBER_FAINT = (38, 29, 18)    # #261D12 faint warm divider
EMBER = (204, 118, 56)        # #CC7638 subtle copper-ember inner accent
WHITE = (242, 236, 224)       # #F2ECE0 warm ivory text
MUTED = (142, 128, 108)       # #8E806C warm muted stone text
GRID_COLOR = (18, 15, 12)     # subtle obsidian grid

def draw_corner_brackets(draw, x0, y0, x1, y1, length=36, width=4, color=AMBER):
    # Top-left
    draw.line([(x0, y0), (x0 + length, y0)], fill=color, width=width)
    draw.line([(x0, y0), (x0, y0 + length)], fill=color, width=width)
    # Top-right
    draw.line([(x1 - length, y0), (x1, y0)], fill=color, width=width)
    draw.line([(x1, y0), (x1, y0 + length)], fill=color, width=width)
    # Bottom-left
    draw.line([(x0, y1), (x0 + length, y1)], fill=color, width=width)
    draw.line([(x0, y1 - length), (x0, y1)], fill=color, width=width)
    # Bottom-right
    draw.line([(x1 - length, y1), (x1, y1)], fill=color, width=width)
    draw.line([(x1, y1 - length), (x1, y1)], fill=color, width=width)

def draw_subtle_grid(draw, w, h, step=80, color=GRID_COLOR):
    for x in range(0, w, step):
        draw.line([(x, 0), (x, h)], fill=color, width=1)
    for y in range(0, h, step):
        draw.line([(0, y), (w, y)], fill=color, width=1)

def draw_hex_emblem(draw, cx, cy, r, accent=AMBER, inner=EMBER):
    pts_outer = []
    pts_inner = []
    for i in range(6):
        ang = math.radians(60 * i - 30)
        pts_outer.append((cx + r * math.cos(ang), cy + r * math.sin(ang)))
        pts_inner.append((cx + r * 0.72 * math.cos(ang), cy + r * 0.72 * math.sin(ang)))
    draw.polygon(pts_outer, outline=accent, width=6)
    draw.polygon(pts_inner, outline=AMBER_DIM, width=3)
    # Glowing core diamond
    d = r * 0.34
    draw.polygon([(cx, cy - d), (cx + d, cy), (cx, cy + d), (cx - d, cy)], outline=inner, width=4)
    draw.ellipse((cx - 10, cy - 10, cx + 10, cy + 10), fill=accent)

def draw_centered(draw, w, y, text, font, fill):
    bbox = draw.textbbox((0, 0), text, font=font)
    tw = bbox[2] - bbox[0]
    draw.text(((w - tw) // 2, y), text, font=font, fill=fill)

def make_splash(w=1200, h=1920, title="HearthOS", subtitle="PERSONAL COMMAND DOCK", tag="SYS.INIT · SM-T515", accent=AMBER):
    img = Image.new("RGB", (w, h), BG)
    d = ImageDraw.Draw(img)
    draw_subtle_grid(d, w, h, step=80, color=GRID_COLOR)
    # Outer frame
    pad = 72
    draw_corner_brackets(d, pad, pad, w - pad, h - pad, length=64, width=4, color=AMBER_DIM)
    # Top telemetry bar
    f_sm = load_font(FONT_REG, 24)
    d.text((pad + 26, pad + 24), "NODE · GTA3XL", font=f_sm, fill=MUTED)
    d.text((w - pad - 245, pad + 24), "BOOT · KERNEL 4.4", font=f_sm, fill=MUTED)
    d.line([(pad + 24, pad + 64), (w - pad - 24, pad + 64)], fill=AMBER_FAINT, width=2)

    # Center emblem
    cx, cy = w // 2, h // 2 - 140
    draw_hex_emblem(d, cx, cy, 130, accent=accent, inner=EMBER)

    # Title
    f_title = load_font(FONT_WIDE, 108)
    f_sub = load_font(FONT_BOLD, 30)
    f_tag = load_font(FONT_REG, 24)
    draw_centered(d, w, cy + 190, title, f_title, WHITE)
    draw_centered(d, w, cy + 325, subtitle, f_sub, accent)

    # Thin divider bar
    bw = 420
    d.line([(cx - bw // 2, cy + 390), (cx + bw // 2, cy + 390)], fill=AMBER_DIM, width=2)
    d.rectangle([cx - 56, cy + 386, cx + 56, cy + 394], fill=accent)

    # Bottom status line
    draw_centered(d, w, h - pad - 88, tag, f_tag, MUTED)
    return img

def make_warning_banner(w=840, h=222):
    img = Image.new("RGB", (w, h), BG)
    d = ImageDraw.Draw(img)
    draw_corner_brackets(d, 16, 16, w - 16, h - 16, length=24, width=3, color=AMBER)
    f_main = load_font(FONT_BOLD, 32)
    f_sub = load_font(FONT_REG, 20)
    draw_centered(d, w, 66, "HearthOS  [UNLOCKED]", f_main, AMBER)
    draw_centered(d, w, 122, "CUSTOM KERNEL PIPELINE ACTIVE  ·  BOOTING", f_sub, MUTED)
    return img

def make_lpm(w=1200, h=1920):
    img = Image.new("RGB", (w, h), BG)
    d = ImageDraw.Draw(img)
    draw_corner_brackets(d, 72, 72, w - 72, h - 72, length=56, width=4, color=AMBER_DIM)
    cx, cy = w // 2, h // 2
    d.rectangle([cx - 90, cy - 150, cx + 90, cy + 150], outline=AMBER, width=6)
    d.rectangle([cx - 38, cy - 178, cx + 38, cy - 150], fill=AMBER)
    # Minimal bolt inside
    bolt = [(cx + 12, cy - 72), (cx - 34, cy + 6), (cx + 2, cy + 6), (cx - 12, cy + 72), (cx + 34, cy - 6), (cx - 2, cy - 6)]
    d.polygon(bolt, fill=AMBER)
    draw_centered(d, w, cy + 205, "POWER · CHARGING", load_font(FONT_BOLD, 32), WHITE)
    return img

def img_to_baseline_jpg(img, quality=88):
    buf = io.BytesIO()
    img.convert("RGB").save(buf, format="JPEG", quality=quality, progressive=False, optimize=False, subsampling=0)
    return buf.getvalue()

# ---------------------------------------------------------
# 1. Build Custom_Param_BL.tar (static boot splash logo)
# ---------------------------------------------------------
print("Generating custom static boot splash images...")
logo_img = make_splash(1200, 1920, "HearthOS", "PERSONAL COMMAND DOCK", "STAGE 01 · BOOTLOADER OK", AMBER)
svb_img = make_splash(1200, 1920, "HearthOS", "VERIFIED BY OWNER", "STAGE 01 · BOOTLOADER UNLOCKED", AMBER)
warn_img = make_splash(1200, 1920, "HearthOS", "CUSTOM OS BOOT", "INITIALIZING SYSTEM...", AMBER)
banner_img = make_warning_banner(840, 222)
lpm_img = make_lpm(1200, 1920)

# Save preview for user inspection
logo_img.resize((600, 960), Image.Resampling.LANCZOS).save(os.path.join(OUT_DIR, "preview_boot_logo.png"))

replacements = {
    "logo.jpg": img_to_baseline_jpg(logo_img, 88),
    "svb_orange.jpg": img_to_baseline_jpg(svb_img, 88),
    "warning_SVB.jpg": img_to_baseline_jpg(warn_img, 85),
    "booting_warning.jpg": img_to_baseline_jpg(banner_img, 90),
    "lpm.jpg": img_to_baseline_jpg(lpm_img, 88),
}

stock_param = os.path.join(WORK, "stock", "param.bin")
custom_param = os.path.join(OUT_DIR, "param.bin")

with tarfile.open(stock_param, "r") as tin, tarfile.open(custom_param, "w", format=tarfile.USTAR_FORMAT) as tout:
    for m in tin.getmembers():
        info = tarfile.TarInfo(name=m.name)
        info.mode = m.mode
        info.uid = m.uid
        info.gid = m.gid
        info.uname = m.uname
        info.gname = m.gname
        info.mtime = m.mtime
        info.type = m.type
        if m.name in replacements:
            payload = replacements[m.name]
            info.size = len(payload)
            tout.addfile(info, io.BytesIO(payload))
            print(f"  replaced {m.name}: {m.size:,} -> {len(payload):,} bytes")
        else:
            data = tin.extractfile(m).read()
            info.size = len(data)
            tout.addfile(info, io.BytesIO(data))

param_sz = os.path.getsize(custom_param)
print(f"Custom param.bin: {param_sz:,} bytes (partition mmcblk0p5 = 8,388,608 bytes, fits={param_sz < 8*1024*1024})")

# Wrap into Odin flashable tar (BL or AP slot works for param.bin)
param_tar = os.path.join(WORK, "Custom_BootLogo_Param.tar")
with tarfile.open(param_tar, "w", format=tarfile.USTAR_FORMAT) as tf:
    tf.add(custom_param, arcname="param.bin")
print(f"Created: {param_tar} ({os.path.getsize(param_tar):,} bytes)")

# ---------------------------------------------------------
# 2. Build ultra-fast Cyber bootanimation.zip
#    600x960 frames scaled smoothly to 1200x1920 by SurfaceFlinger
#    Small file size + ZIP_STORED = zero boot slowdown!
# ---------------------------------------------------------
print("Generating HearthOS bootanimation.zip...")
BW, BH = 600, 960
f_title = load_font(FONT_WIDE, 54)
f_sub = load_font(FONT_BOLD, 17)
f_log = load_font(FONT_REG, 13)

boot_lines = [
    "[ OK ] EXYNOS7904 · KERNEL 4.4.177",
    "[ OK ] UNENCRYPTED DATA MOUNTED",
    "[ OK ] LINEAGEOS 20 VANILLA BASE",
    "[ OK ] GOOGLE SERVICES · STRIPPED",
    "[ OK ] SAMSUNG BLOAT   · STRIPPED",
    "[ OK ] IO & VM TUNING  · ACTIVE",
    "[ OK ] HEARTH DOCK     · READY",
]

def render_boot_frame(progress, pulse=0.0, lines_shown=7, is_loop=False):
    img = Image.new("RGB", (BW, BH), BG)
    d = ImageDraw.Draw(img)
    draw_subtle_grid(d, BW, BH, step=40, color=GRID_COLOR)
    draw_corner_brackets(d, 34, 34, BW - 34, BH - 34, length=32, width=2, color=AMBER_DIM)

    # Top tiny status
    d.text((52, 48), "HearthOS v1.0", font=f_log, fill=MUTED)
    d.text((BW - 152, 48), "SM-T515", font=f_log, fill=MUTED)
    d.line([(50, 72), (BW - 50, 72)], fill=AMBER_FAINT, width=1)

    # Center hex emblem with subtle rotation/pulse
    cx, cy = BW // 2, BH // 2 - 110
    outer_r = 68 + int(6 * math.sin(pulse * math.tau))
    pts = []
    pts2 = []
    rot = pulse * 60.0 if is_loop else progress * 30.0
    for i in range(6):
        a = math.radians(60 * i - 30 + rot)
        pts.append((cx + outer_r * math.cos(a), cy + outer_r * math.sin(a)))
        a2 = math.radians(60 * i - 30 - rot * 0.5)
        pts2.append((cx + 46 * math.cos(a2), cy + 46 * math.sin(a2)))
    d.polygon(pts, outline=AMBER, width=3)
    d.polygon(pts2, outline=AMBER_DIM, width=2)
    dd = 20 + int(3 * math.sin(pulse * math.tau))
    d.polygon([(cx, cy - dd), (cx + dd, cy), (cx, cy + dd), (cx - dd, cy)], outline=EMBER, width=2)
    d.ellipse((cx - 5, cy - 5, cx + 5, cy + 5), fill=AMBER)

    # Title
    draw_centered(d, BW, cy + 100, "HearthOS", f_title, WHITE)
    draw_centered(d, BW, cy + 166, "BOOT SEQUENCE", f_sub, AMBER)

    # Progress bar
    bar_w, bar_h = 360, 8
    bx0 = (BW - bar_w) // 2
    by0 = cy + 206
    d.rectangle([bx0, by0, bx0 + bar_w, by0 + bar_h], outline=AMBER_DIM, width=1)
    if not is_loop:
        fill_w = max(4, int(bar_w * progress))
        d.rectangle([bx0 + 1, by0 + 1, bx0 + fill_w - 1, by0 + bar_h - 1], fill=AMBER)
    else:
        # Smooth scanning beam while waiting for home screen
        seg = 110
        pos = int((0.5 - 0.5 * math.cos(pulse * math.tau)) * (bar_w - seg))
        d.rectangle([bx0 + pos + 1, by0 + 1, bx0 + pos + seg - 1, by0 + bar_h - 1], fill=AMBER)

    # Boot log lines
    ly = by0 + 42
    for idx in range(min(lines_shown, len(boot_lines))):
        line = boot_lines[idx]
        d.text((120, ly + idx * 24), line, font=f_log, fill=AMBER if idx == lines_shown - 1 and not is_loop else (196, 168, 122))

    return img

bootanim_path = os.path.join(OUT_DIR, "bootanimation.zip")
with zipfile.ZipFile(bootanim_path, "w", compression=zipfile.ZIP_STORED) as zf:
    # desc.txt: width height fps, then part lines (must end with newline!)
    desc = "1200 1920 24\np 1 0 part0\nc 0 0 part1\n"
    zf.writestr("desc.txt", desc.encode("ascii"))

    # part0: 18 intro frames (0.75s)
    n0 = 18
    for i in range(n0):
        prog = (i + 1) / n0
        shown = max(1, int(math.ceil(prog * len(boot_lines))))
        im = render_boot_frame(prog, pulse=0.0, lines_shown=shown, is_loop=False)
        buf = io.BytesIO()
        im.save(buf, format="PNG", optimize=True)
        zf.writestr(f"part0/{i:03d}.png", buf.getvalue())
        if i == n0 - 1:
            im.save(os.path.join(OUT_DIR, "preview_boot_anim.png"))

    # part1: 24 smooth looping frames (1.0s loop)
    n1 = 24
    for i in range(n1):
        im = render_boot_frame(1.0, pulse=i / n1, lines_shown=len(boot_lines), is_loop=True)
        buf = io.BytesIO()
        im.save(buf, format="PNG", optimize=True)
        zf.writestr(f"part1/{i:03d}.png", buf.getvalue())

print(f"Created: {bootanim_path} ({os.path.getsize(bootanim_path)/1024:.1f} KiB)")

# ---------------------------------------------------------
# 3. Build CyberOS_Magisk_Module.zip
#    Installs bootanimation.zip + boot-time kernel/RAM/I/O tuner
# ---------------------------------------------------------
module_zip = os.path.join(OUT_DIR, "CyberOS_Magisk_Module.zip")

module_prop = """id=cyberos_t515
name=HearthOS T515 Boot & Kernel Pack
version=v1.0
versionCode=1
author=Hearth Dock
description=Custom HearthOS boot animation + safe eMMC/VM/UI tuning for SM-T515 (LineageOS 20).
"""

tune_sh = """#!/system/bin/sh
# HearthOS T515 kernel / VM / I/O tuning (runs after boot via Magisk service.d)
(
  # Wait until boot finishes so settings & props stick
  while [ "$(getprop sys.boot_completed)" != "1" ]; do
    sleep 2
  done
  sleep 3

  # 1. Instant UI animations (0.0x)
  settings put global window_animation_scale 0.0
  settings put global transition_animation_scale 0.0
  settings put global animator_duration_scale 0.0

  # 2. Fast eMMC I/O tuning (mmcblk0)
  if [ -d /sys/block/mmcblk0/queue ]; then
    echo 256 > /sys/block/mmcblk0/queue/read_ahead_kb 2>/dev/null
    echo 0 > /sys/block/mmcblk0/queue/add_random 2>/dev/null
    echo 0 > /sys/block/mmcblk0/queue/iostats 2>/dev/null
    echo 128 > /sys/block/mmcblk0/queue/nr_requests 2>/dev/null
  fi

  # 3. VM memory tuning for 1.8 GB RAM (snappy foreground apps, smooth reclaim)
  echo 60 > /proc/sys/vm/swappiness 2>/dev/null
  echo 100 > /proc/sys/vm/vfs_cache_pressure 2>/dev/null
  echo 5 > /proc/sys/vm/dirty_background_ratio 2>/dev/null
  echo 15 > /proc/sys/vm/dirty_ratio 2>/dev/null
  echo 0 > /proc/sys/vm/page-cluster 2>/dev/null

  # 4. Disable kernel printk spam to reduce wake/CPU overhead
  echo "1 4 1 7" > /proc/sys/kernel/printk 2>/dev/null

  # 5. Disable unused logd persistent buffers
  setprop persist.log.tag "" 2>/dev/null

  # 6. Keep interactive/schedutil responsiveness crisp on available CPU clusters
  for g in /sys/devices/system/cpu/cpu*/cpufreq/interactive; do
    if [ -d "$g" ]; then
      echo 0 > "$g/timer_slack" 2>/dev/null
      echo 20000 > "$g/timer_rate" 2>/dev/null
      echo 70 > "$g/go_hispeed_load" 2>/dev/null
      echo 20000 > "$g/min_sample_time" 2>/dev/null
    fi
  done

  # 7. Write marker so user can confirm tune script ran
  echo "HearthOS tune applied at $(date)" > /data/local/tmp/cyber_tune.log
) &
"""

customize_sh = """#!/system/bin/sh
ui_print "***********************************"
ui_print "  HearthOS T515 BOOT PACK v1.0     "
ui_print "***********************************"
ui_print "- Installing HearthOS boot animation..."
ui_print "- Installing boot-time kernel tuner..."
set_perm_recursive "$MODPATH/system" 0 0 0755 0644
set_perm "$MODPATH/service.sh" 0 0 0755
ui_print "- Done! Reboot to see HearthOS boot."
"""

with zipfile.ZipFile(module_zip, "w", compression=zipfile.ZIP_DEFLATED) as mz:
    mz.writestr("module.prop", module_prop.replace("\r\n", "\n"))
    mz.writestr("customize.sh", customize_sh.replace("\r\n", "\n"))
    # Put bootanimation in both common paths so LineageOS 20 TrebleDroid picks it up
    ba_bytes = open(bootanim_path, "rb").read()
    info1 = zipfile.ZipInfo("system/product/media/bootanimation.zip")
    info1.compress_type = zipfile.ZIP_STORED
    mz.writestr(info1, ba_bytes)
    info2 = zipfile.ZipInfo("system/media/bootanimation.zip")
    info2.compress_type = zipfile.ZIP_STORED
    mz.writestr(info2, ba_bytes)
    # Magisk runs scripts from /data/adb/service.d OR $MODPATH/service.sh
    # Using service.sh inside the module is even cleaner (auto-removed if module disabled!)
    sv_info = zipfile.ZipInfo("service.sh")
    sv_info.external_attr = 0o755 << 16
    mz.writestr(sv_info, tune_sh.replace("\r\n", "\n"))
    # Also include META-INF minimal stub so Magisk recognizes the zip
    mz.writestr("META-INF/com/google/android/update-binary", "#!/sbin/sh\n")
    mz.writestr("META-INF/com/google/android/updater-script", "#MAGISK\n")

print(f"Created: {module_zip} ({os.path.getsize(module_zip)/1024:.1f} KiB)")
print("ALL BOOT ASSETS GENERATED SUCCESSFULLY!")
