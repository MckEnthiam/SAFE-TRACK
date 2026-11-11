#!/usr/bin/env python3
"""
Generate Android app icons for SafeTrack from logo.png.
Outputs all required mipmap densities and drawable XML resources.
"""

import os
import shutil
from PIL import Image, ImageDraw

PROJECT_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LOGO_PATH = os.path.join(PROJECT_ROOT, "logo.png")
ICO_PATH = os.path.join(PROJECT_ROOT, "logo.ico")
RES_DIR = os.path.join(PROJECT_ROOT, "app", "src", "main", "res")
PUBLIC_DIR = os.path.join(PROJECT_ROOT, "backend", "public")

BRAND_RED = "#C62828"
BRAND_RED_RGB = (198, 40, 40)

# (density_name, launcher_size, foreground_canvas_size)
DENSITIES = [
    ("mipmap-mdpi",     48,  108),
    ("mipmap-hdpi",     72,  162),
    ("mipmap-xhdpi",    96,  216),
    ("mipmap-xxhdpi",  144,  324),
    ("mipmap-xxxhdpi", 192,  432),
]


def ensure_dir(path):
    os.makedirs(path, exist_ok=True)


def make_circle_mask(size):
    mask = Image.new("L", (size, size), 0)
    draw = ImageDraw.Draw(mask)
    draw.ellipse((0, 0, size - 1, size - 1), fill=255)
    return mask


def make_rounded_rect_mask(size, radius_fraction=0.2):
    """Create a rounded rectangle mask (Android launcher icon shape)."""
    mask = Image.new("L", (size, size), 0)
    draw = ImageDraw.Draw(mask)
    r = int(size * radius_fraction)
    draw.rounded_rectangle((0, 0, size - 1, size - 1), radius=r, fill=255)
    return mask


def center_paste(canvas, layer, offset_x=0, offset_y=0):
    """Paste layer centered on canvas (both RGBA)."""
    x = (canvas.width - layer.width) // 2 + offset_x
    y = (canvas.height - layer.height) // 2 + offset_y
    canvas.paste(layer, (x, y), layer if layer.mode == "RGBA" else None)


def make_foreground(logo, canvas_size):
    """
    Create adaptive icon foreground: logo centered in canvas_size x canvas_size RGBA.
    Logo (300px) is kept at its native size if smaller than canvas, scaled down if larger.
    """
    canvas = Image.new("RGBA", (canvas_size, canvas_size), (0, 0, 0, 0))
    logo_copy = logo.copy()
    max_dim = int(canvas_size * 0.6)  # keep some padding
    if logo_copy.width > max_dim or logo_copy.height > max_dim:
        logo_copy.thumbnail((max_dim, max_dim), Image.LANCZOS)
    center_paste(canvas, logo_copy)
    return canvas


def make_traditional_icon(logo, size):
    """
    Traditional square launcher icon:
    Red rounded-rect background → white circle → logo centered.
    """
    icon = Image.new("RGBA", (size, size), (0, 0, 0, 0))

    # Red rounded-rect background
    bg = Image.new("RGBA", (size, size), BRAND_RED_RGB + (255,))
    rr_mask = make_rounded_rect_mask(size, radius_fraction=0.22)
    icon.paste(bg, (0, 0), rr_mask)

    # White circle
    circle_size = int(size * 0.82)
    circle = Image.new("RGBA", (circle_size, circle_size), (0, 0, 0, 0))
    circ_draw = ImageDraw.Draw(circle)
    circ_draw.ellipse((0, 0, circle_size - 1, circle_size - 1), fill=(255, 255, 255, 255))
    center_paste(icon, circle)

    # Logo centered
    logo_copy = logo.copy()
    max_logo = int(size * 0.58)
    logo_copy.thumbnail((max_logo, max_logo), Image.LANCZOS)
    center_paste(icon, logo_copy)

    return icon


def make_round_icon(logo, size):
    """Round launcher icon: red circle background → logo centered."""
    icon = Image.new("RGBA", (size, size), (0, 0, 0, 0))

    # Red circle
    bg = Image.new("RGBA", (size, size), BRAND_RED_RGB + (255,))
    circ_mask = make_circle_mask(size)
    icon.paste(bg, (0, 0), circ_mask)

    # White circle inner
    inner = int(size * 0.82)
    circle = Image.new("RGBA", (inner, inner), (0, 0, 0, 0))
    circ_draw = ImageDraw.Draw(circle)
    circ_draw.ellipse((0, 0, inner - 1, inner - 1), fill=(255, 255, 255, 255))
    center_paste(icon, circle)

    # Logo
    logo_copy = logo.copy()
    max_logo = int(size * 0.58)
    logo_copy.thumbnail((max_logo, max_logo), Image.LANCZOS)
    center_paste(icon, logo_copy)

    return icon


def write_xml(path, content):
    ensure_dir(os.path.dirname(path))
    with open(path, "w", encoding="utf-8") as f:
        f.write(content)
    print(f"  Created {os.path.relpath(path, PROJECT_ROOT)}")


def main():
    print("SafeTrack icon generation")
    print(f"  Source: {LOGO_PATH}")

    if not os.path.exists(LOGO_PATH):
        raise FileNotFoundError(f"logo.png not found at {LOGO_PATH}")

    logo = Image.open(LOGO_PATH).convert("RGBA")
    print(f"  Logo size: {logo.size}, mode: {logo.mode}")

    # ── Density-specific PNG icons ──────────────────────────────────────────
    for density, launcher_size, fg_canvas in DENSITIES:
        out_dir = os.path.join(RES_DIR, density)
        ensure_dir(out_dir)

        # Foreground layer
        fg = make_foreground(logo, fg_canvas)
        fg_path = os.path.join(out_dir, "ic_launcher_foreground.png")
        fg.save(fg_path, "PNG")
        print(f"  Created {density}/ic_launcher_foreground.png ({fg_canvas}x{fg_canvas})")

        # Traditional square icon
        sq = make_traditional_icon(logo, launcher_size)
        sq_path = os.path.join(out_dir, "ic_launcher.png")
        sq.save(sq_path, "PNG")
        print(f"  Created {density}/ic_launcher.png ({launcher_size}x{launcher_size})")

        # Round icon
        rnd = make_round_icon(logo, launcher_size)
        rnd_path = os.path.join(out_dir, "ic_launcher_round.png")
        rnd.save(rnd_path, "PNG")
        print(f"  Created {density}/ic_launcher_round.png ({launcher_size}x{launcher_size})")

    # ── Adaptive icon XMLs (anydpi-v26) ─────────────────────────────────────
    anydpi_dir = os.path.join(RES_DIR, "mipmap-anydpi-v26")

    adaptive_xml = """\
<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ic_launcher_background"/>
    <foreground android:drawable="@drawable/ic_launcher_foreground"/>
    <monochrome android:drawable="@drawable/ic_launcher_monochrome"/>
</adaptive-icon>
"""
    write_xml(os.path.join(anydpi_dir, "ic_launcher.xml"), adaptive_xml)
    write_xml(os.path.join(anydpi_dir, "ic_launcher_round.xml"), adaptive_xml)

    # ── Color resource for background ────────────────────────────────────────
    values_dir = os.path.join(RES_DIR, "values")
    colors_path = os.path.join(values_dir, "ic_launcher_background.xml")
    # Only write if file doesn't already exist (to avoid overwriting app colors)
    if not os.path.exists(colors_path):
        write_xml(colors_path, """\
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <color name="ic_launcher_background">#C62828</color>
</resources>
""")
    else:
        print(f"  Skipped {os.path.relpath(colors_path, PROJECT_ROOT)} (already exists)")

    # ── Drawable: foreground PNG at xxxhdpi as drawable (for adaptive icon ref) ─
    drawable_dir = os.path.join(RES_DIR, "drawable")
    ensure_dir(drawable_dir)

    # Save a copy of the xxxhdpi foreground as drawable/ic_launcher_foreground.png
    fg_xxxhdpi = make_foreground(logo, 432)
    fg_drawable_path = os.path.join(drawable_dir, "ic_launcher_foreground.png")
    fg_xxxhdpi.save(fg_drawable_path, "PNG")
    print(f"  Created drawable/ic_launcher_foreground.png (432x432)")

    # ── Drawable: monochrome (white silhouette vector placeholder) ───────────
    monochrome_xml = """\
<?xml version="1.0" encoding="utf-8"?>
<!-- Monochrome icon for Android 13+ themed icons.
     Replace with a proper vector silhouette of your logo. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <!-- Person silhouette (head + body) -->
    <path
        android:fillColor="#FFFFFF"
        android:pathData="M54,20
            C47.37,20 42,25.37 42,32
            C42,38.63 47.37,44 54,44
            C60.63,44 66,38.63 66,32
            C66,25.37 60.63,20 54,20Z" />
    <path
        android:fillColor="#FFFFFF"
        android:pathData="M54,50
            C40.75,50 30,60.75 30,74
            L30,88
            L78,88
            L78,74
            C78,60.75 67.25,50 54,50Z" />
</vector>
"""
    write_xml(os.path.join(drawable_dir, "ic_launcher_monochrome.xml"), monochrome_xml)

    # ── Drawable: notification icon (shield / person, white) ─────────────────
    notification_xml = """\
<?xml version="1.0" encoding="utf-8"?>
<!-- Status bar notification icon — must be white on transparent -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <!-- Shield shape -->
    <path
        android:fillColor="#FFFFFF"
        android:pathData="M12,2
            L4,6
            L4,12
            C4,16.41 7.41,20.52 12,22
            C16.59,20.52 20,16.41 20,12
            L20,6
            L12,2Z" />
    <!-- Person silhouette inside shield (cut-out effect via second path) -->
    <path
        android:fillColor="#C62828"
        android:pathData="M12,7
            C10.9,7 10,7.9 10,9
            C10,10.1 10.9,11 12,11
            C13.1,11 14,10.1 14,9
            C14,7.9 13.1,7 12,7Z" />
    <path
        android:fillColor="#C62828"
        android:pathData="M12,12
            C9.79,12 8,13.79 8,16
            L8,17
            L16,17
            L16,16
            C16,13.79 14.21,12 12,12Z" />
</vector>
"""
    write_xml(os.path.join(drawable_dir, "ic_notification.xml"), notification_xml)

    # ── Backend public copies ─────────────────────────────────────────────────
    ensure_dir(PUBLIC_DIR)

    dst_png = os.path.join(PUBLIC_DIR, "logo.png")
    shutil.copy2(LOGO_PATH, dst_png)
    print(f"  Copied logo.png → backend/public/logo.png")

    if os.path.exists(ICO_PATH):
        dst_ico = os.path.join(PUBLIC_DIR, "logo.ico")
        shutil.copy2(ICO_PATH, dst_ico)
        print(f"  Copied logo.ico → backend/public/logo.ico")
    else:
        print(f"  WARNING: logo.ico not found, skipping")

    print("\nDone! All icons generated successfully.")


if __name__ == "__main__":
    main()
