param(
    [string] $VanillaClientJar = (Join-Path $env:USERPROFILE '.gradle/caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar'),
    [int] $Seed = 14711
)

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$root = Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$assets = Join-Path $root 'src/main/resources/assets/srps'
$output = Join-Path $root 'build/amber-texture-preview'
New-Item -ItemType Directory -Force $output | Out-Null
$variants = (Get-Content (Join-Path $assets 'blockstates/amber_crystal.json') -Raw | ConvertFrom-Json -AsHashtable).variants['']
$images = [System.Collections.Generic.List[System.Drawing.Bitmap]]::new()
$weights = [System.Collections.Generic.List[int]]::new()
$archive = [System.IO.Compression.ZipFile]::OpenRead($VanillaClientJar)
try {
    foreach ($variant in $variants) {
        $model = Get-Content (Join-Path $assets ('models/'+$variant.model.Replace('srps:','')+'.json')) -Raw | ConvertFrom-Json
        $texture = $model.textures.all
        if ($texture.StartsWith('minecraft:')) {
            $entry = $archive.GetEntry('assets/minecraft/textures/'+$texture.Replace('minecraft:','')+'.png')
            if ($null -eq $entry) { throw 'missing_vanilla_texture' }
            $stream = $entry.Open()
            try {
                $loaded = [System.Drawing.Bitmap]::new($stream)
                $images.Add([System.Drawing.Bitmap]::new($loaded))
                $loaded.Dispose()
            } finally { $stream.Dispose() }
        } else {
            $path = Join-Path $assets ('textures/'+$texture.Replace('srps:','')+'.png')
            $loaded = [System.Drawing.Bitmap]::new($path)
            $images.Add([System.Drawing.Bitmap]::new($loaded))
            $loaded.Dispose()
        }
        if ($images[$images.Count-1].Width -ne 16 -or $images[$images.Count-1].Height -ne 16) { throw 'texture_size' }
        $weight = if ($variant.ContainsKey('weight')) { [int]$variant.weight } else { 1 }
        for ($i=0; $i -lt $weight; $i++) { $weights.Add($images.Count-1) }
    }
} finally { $archive.Dispose() }
$random = [System.Random]::new($Seed)
$canvas = [System.Drawing.Bitmap]::new(1000,650)
$graphics = [System.Drawing.Graphics]::FromImage($canvas)
$graphics.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::None
$graphics.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::Half
$graphics.Clear([System.Drawing.Color]::FromArgb(31,34,39))
$brushes = @{}
function Brush($color,$shade) {
    $key = [string]$color.ToArgb()+':'+$shade
    if (!$brushes.ContainsKey($key)) {
        $tint = [System.Drawing.Color]::FromArgb([int]($color.R*$shade),[int]($color.G*$shade),[int]($color.B*$shade))
        $brushes[$key] = [System.Drawing.SolidBrush]::new($tint)
    }
    return $brushes[$key]
}
function Select-Texture {
    return $weights[$random.Next($weights.Count)]
}
function Face($ox,$oy,$ux,$uy,$vx,$vy,$blocks,$shade,$selection) {
    for ($v=0; $v -lt 16*$blocks; $v++) {
        for ($u=0; $u -lt 16*$blocks; $u++) {
            $column = [int][math]::Floor($u/16)
            $row = [int][math]::Floor($v/16)
            $texture = $images[$selection[$row*$blocks+$column]]
            $brush = Brush $texture.GetPixel($u%16,$v%16) $shade
            $x = $ox+$u*$ux+$v*$vx
            $y = $oy+$u*$uy+$v*$vy
            $points = [System.Drawing.PointF[]]@(
                [System.Drawing.PointF]::new($x,$y),
                [System.Drawing.PointF]::new($x+$ux,$y+$uy),
                [System.Drawing.PointF]::new($x+$ux+$vx,$y+$uy+$vy),
                [System.Drawing.PointF]::new($x+$vx,$y+$vy)
            )
            $graphics.FillPolygon($brush,$points)
        }
    }
}
function Cube($x,$y,$blocks,$pixelScale,$volume) {
    $top = @(); $front = @(); $side = @()
    for ($row=0; $row -lt $blocks; $row++) {
        for ($column=0; $column -lt $blocks; $column++) {
            $top += $volume[($blocks-1)*$blocks*$blocks+$row*$blocks+$column]
            $front += $volume[($blocks-1-$row)*$blocks*$blocks+($blocks-1)*$blocks+$column]
            $side += $volume[($blocks-1-$row)*$blocks*$blocks+$column*$blocks+($blocks-1)]
        }
    }
    $span = $blocks*16*$pixelScale
    Face $x $y $pixelScale ($pixelScale/2) (-$pixelScale) ($pixelScale/2) $blocks 1.0 $top
    Face ($x-$span) ($y+$span/2) $pixelScale ($pixelScale/2) 0 $pixelScale $blocks 0.9 $front
    Face ($x+$span) ($y+$span/2) (-$pixelScale) ($pixelScale/2) 0 $pixelScale $blocks 0.72 $side
}
$wall = @(for ($i=0; $i -lt 64; $i++) { Select-Texture })
Face 32 32 3 0 0 3 8 1.0 $wall
$volume = @(for ($i=0; $i -lt 64; $i++) { Select-Texture })
Cube 730 32 4 3.2 $volume
for ($i=0; $i -lt $images.Count; $i++) {
    Cube (140+$i*240) 490 1 3.2 @($i)
}
$canvas.Save((Join-Path $output 'assembly.png'),[System.Drawing.Imaging.ImageFormat]::Png)
$graphics.Dispose()
$canvas.Dispose()
foreach ($brush in $brushes.Values) { $brush.Dispose() }
foreach ($bitmap in $images) { $bitmap.Dispose() }
