from pathlib import Path
from PIL import Image, ImageDraw

folder = Path(__file__).resolve().parent
root = folder.parents[1]
source = Image.open(folder / "source.png").convert("L")
alpha = source.point(lambda value: 0 if value >= 250 else 255 - value)
icon = Image.new("RGBA", source.size, "white")
icon.putalpha(alpha)
icon = icon.crop(alpha.getbbox())
icon.thumbnail((600, 600), Image.Resampling.LANCZOS)
canvas = Image.new("RGBA", (600, 600))
canvas.alpha_composite(icon, ((600 - icon.width) // 2, (600 - icon.height) // 2))
destination = root / "src/main/resources/assets/srps/textures/path_logo"
canvas.save(destination / "erudition.png")

names = ["trailblaze", "abundance", "erudition", "hunt", "preservation"]
preview = Image.new("RGB", (1000, 270), "#0B1117")
draw = ImageDraw.Draw(preview)
for index, name in enumerate(names):
    art = Image.open(destination / f"{name}.png").convert("RGBA")
    mask = art.getchannel("A")
    light = any(a > 128 and min(r, g, b) > 192 for r, g, b, a in art.getdata())
    if light:
        mask.putdata([a * max(0, (r + g + b) // 3 - 64) // 191 for r, g, b, a in art.getdata()])
    white = Image.new("RGBA", art.size, "white")
    white.putalpha(mask)
    for size, top in [(128, 32), (32, 210)]:
        rendered_size = round(size * (1.35 if name == "erudition" else 1))
        scaled = white.resize((rendered_size, rendered_size), Image.Resampling.LANCZOS)
        preview.paste(scaled, (index * 200 + (200 - rendered_size) // 2, top + (size - rendered_size) // 2), scaled)
    draw.text((index * 200 + 40, 180), name, fill="white")
preview.save(folder / "preview.png")
print(f"Saved 600x600 canvas with {icon.width}x{icon.height} subject, preserving aspect ratio and grayscale opacity")
