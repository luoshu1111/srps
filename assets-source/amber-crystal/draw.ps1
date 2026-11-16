param(
    [string] $VanillaClientJar = (Join-Path $env:USERPROFILE '.gradle/caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar')
)

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$root = Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$output = Join-Path $root 'src/main/resources/assets/srps/textures/block'
$previewDirectory = Join-Path $root 'build/amber-texture-preview'
New-Item -ItemType Directory -Force $output,$previewDirectory | Out-Null
$palette = @('B85C00','D77B00','E78F00','F5A000','FFB209','FFC21F','FFD13D','FFDF65','FFEB92','FFF4BD') | ForEach-Object {
    [System.Drawing.ColorTranslator]::FromHtml('#'+$_)
}
$textures = @(
    @{ Name='amber_crystal_faceted'; Source='amethyst_block'; Low=1; High=9 },
    @{ Name='amber_crystal_bricks'; Source='stone_bricks'; Low=1; High=7 },
    @{ Name='amber_crystal'; Source='calcite'; Low=3; High=9 },
    @{ Name='amber_crystal_cracked'; Source='budding_amethyst'; Low=0; High=9 }
)
$bitmaps = [System.Collections.Generic.List[System.Drawing.Bitmap]]::new()
$archive = [System.IO.Compression.ZipFile]::OpenRead($VanillaClientJar)
try {
    foreach ($texture in $textures) {
        $entry = $archive.GetEntry('assets/minecraft/textures/block/'+$texture.Source+'.png')
        if ($null -eq $entry) { throw 'missing_vanilla_texture' }
        $stream = $entry.Open()
        try {
            $source = [System.Drawing.Bitmap]::new($stream)
            try {
                if ($source.Width -ne 16 -or $source.Height -ne 16) { throw 'texture_size' }
                $values = @(for ($y=0; $y -lt 16; $y++) {
                    for ($x=0; $x -lt 16; $x++) {
                        $color = $source.GetPixel($x,$y)
                        0.2126*$color.R+0.7152*$color.G+0.0722*$color.B
                    }
                })
                $range = $values | Measure-Object -Minimum -Maximum
                $bitmap = [System.Drawing.Bitmap]::new(16,16)
                for ($y=0; $y -lt 16; $y++) {
                    for ($x=0; $x -lt 16; $x++) {
                        $level = ($values[$y*16+$x]-$range.Minimum)/($range.Maximum-$range.Minimum)
                        $index = [int][math]::Round($texture.Low+$level*($texture.High-$texture.Low))
                        $bitmap.SetPixel($x,$y,$palette[$index])
                    }
                }
                $bitmap.Save((Join-Path $output ($texture.Name+'.png')),[System.Drawing.Imaging.ImageFormat]::Png)
                $bitmaps.Add($bitmap)
            } finally { $source.Dispose() }
        } finally { $stream.Dispose() }
    }
} finally { $archive.Dispose() }

function Preview($name,$columns,$rows,$scale,$selection) {
    $canvas = [System.Drawing.Bitmap]::new($columns*16*$scale,$rows*16*$scale)
    try {
        for ($row=0; $row -lt $rows; $row++) {
            for ($column=0; $column -lt $columns; $column++) {
                $source=$bitmaps[$selection[$row*$columns+$column]]
                for ($y=0; $y -lt 16*$scale; $y++) {
                    for ($x=0; $x -lt 16*$scale; $x++) {
                        $canvas.SetPixel($column*16*$scale+$x,$row*16*$scale+$y,$source.GetPixel([int][math]::Floor($x/$scale),[int][math]::Floor($y/$scale)))
                    }
                }
            }
        }
        $canvas.Save((Join-Path $previewDirectory ($name+'.png')),[System.Drawing.Imaging.ImageFormat]::Png)
    } finally { $canvas.Dispose() }
}
try {
    Preview 'native' 4 1 1 @(0,1,2,3)
    Preview 'preview' 4 1 12 @(0,1,2,3)
    Preview 'preview-4x' 4 1 4 @(0,1,2,3)
    for ($i=0; $i -lt $textures.Count; $i++) {
        Preview ($textures[$i].Source+'-tiled') 3 3 4 @($i,$i,$i,$i,$i,$i,$i,$i,$i)
    }
} finally {
    foreach ($bitmap in $bitmaps) { $bitmap.Dispose() }
}
