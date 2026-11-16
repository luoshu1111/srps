$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$root = Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$output = Join-Path $root 'src/main/resources/assets/srps/textures/block'
$previewDirectory = Join-Path $root 'build/amber-texture-preview'
New-Item -ItemType Directory -Force $output,$previewDirectory | Out-Null
$palette = @('E98610','F79909','FAAB1C','FDC134','FFCE5D','F6DB70','F8E38A','FFF1B8') | ForEach-Object {
    [System.Drawing.ColorTranslator]::FromHtml('#'+$_)
}
function Face($color,$points) {
    $vertices=[System.Drawing.Point[]]@($points | ForEach-Object {[System.Drawing.Point]::new($_[0],$_[1])})
    $brush=[System.Drawing.SolidBrush]::new($palette[$color])
    $graphics.FillPolygon($brush,$vertices)
    $brush.Dispose()
}
function Edge($color,$points) {
    $vertices=[System.Drawing.Point[]]@($points | ForEach-Object {[System.Drawing.Point]::new($_[0],$_[1])})
    $pen=[System.Drawing.Pen]::new($palette[$color],1)
    $graphics.DrawLines($pen,$vertices)
    $pen.Dispose()
}
function Area($color,$x,$y,$width,$height) {
    $brush=[System.Drawing.SolidBrush]::new($palette[$color])
    $graphics.FillRectangle($brush,$x,$y,$width,$height)
    $brush.Dispose()
}
$names=@('amber_crystal_faceted','amber_crystal_bricks','amber_crystal_cracked')
$bitmaps=@()
foreach($name in $names) {
    $bitmap=[System.Drawing.Bitmap]::new(16,16)
    $graphics=[System.Drawing.Graphics]::FromImage($bitmap)
    $graphics.SmoothingMode=[System.Drawing.Drawing2D.SmoothingMode]::None
    $graphics.Clear($palette[3])
    switch($name) {
        'amber_crystal_faceted' {
            Face 2 @(@(6,0),@(16,0),@(16,3),@(10,5))
            Face 3 @(@(0,2),@(6,0),@(10,5),@(6,10),@(0,7))
            Face 5 @(@(0,2),@(6,0),@(4,4),@(0,7))
            Face 4 @(@(4,4),@(7,5),@(6,10),@(0,7))
            Face 2 @(@(6,0),@(10,5),@(6,10),@(7,5))
            Face 4 @(@(10,5),@(16,3),@(16,13),@(11,16),@(6,10))
            Face 3 @(@(16,3),@(16,13),@(13,11))
            Face 2 @(@(6,10),@(11,12),@(16,13),@(11,16))
            Face 2 @(@(0,7),@(0,16),@(3,14),@(6,10))
            Face 3 @(@(11,0),@(14,0),@(12,2),@(10,3))
            Face 4 @(@(0,4),@(2,3),@(3,4),@(1,6))
            Face 3 @(@(3,7),@(5,6),@(6,7),@(5,9))
            Face 5 @(@(12,6),@(14,5),@(13,7),@(11,8))
            Face 3 @(@(9,9),@(11,8),@(12,9),@(10,11))
            Face 4 @(@(3,14),@(5,13),@(6,14),@(4,16))
            Area 3 1 11 1 2
            Edge 6 @(@(1,2),@(3,1))
            Edge 5 @(@(9,6),@(8,7))
            Edge 6 @(@(7,9),@(6,10))
            Edge 4 @(@(0,8),@(2,9))
            Edge 4 @(@(11,13),@(13,14))
            Edge 5 @(@(9,10),@(10,9))
        }
        'amber_crystal_bricks' {
            Area 4 0 0 15 7
            Face 3 @(@(0,3),@(5,3),@(8,1),@(15,1),@(15,7),@(0,7))
            Face 4 @(@(5,4),@(7,3),@(9,3),@(7,5))
            Face 2 @(@(12,5),@(14,5),@(15,7),@(12,7))
            Area 2 15 0 1 8
            Area 2 0 7 16 1
            Edge 5 @(@(1,0),@(4,0))
            Edge 5 @(@(9,0),@(12,0))
            Edge 4 @(@(10,2),@(12,1))
            Area 4 0 8 7 7
            Area 4 8 8 8 7
            Face 3 @(@(0,11),@(3,11),@(5,9),@(7,9),@(7,15),@(0,15))
            Face 3 @(@(8,12),@(12,12),@(14,10),@(16,10),@(16,15),@(8,15))
            Face 4 @(@(1,12),@(3,11),@(5,11),@(3,13))
            Face 2 @(@(4,13),@(6,13),@(7,15),@(4,15))
            Face 4 @(@(11,13),@(13,12),@(15,12),@(13,14))
            Area 2 7 8 1 8
            Area 2 0 15 16 1
            Edge 5 @(@(0,8),@(3,8))
            Edge 5 @(@(10,8),@(13,8))
            Edge 4 @(@(1,10),@(3,9))
            Edge 5 @(@(13,8),@(14,9))
        }
        'amber_crystal_cracked' {
            Face 4 @(@(0,0),@(12,0),@(9,5),@(5,8),@(0,10))
            Face 2 @(@(0,14),@(5,11),@(9,12),@(11,16),@(0,16))
            Face 5 @(@(1,1),@(4,0),@(3,2),@(1,3))
            Face 3 @(@(1,5),@(4,4),@(5,5),@(3,7),@(1,7))
            Face 3 @(@(8,1),@(10,0),@(12,0),@(10,2))
            Face 4 @(@(12,8),@(15,6),@(15,8),@(13,10))
            Face 4 @(@(2,10),@(5,8),@(6,9),@(4,11))
            Face 3 @(@(3,14),@(5,13),@(7,14),@(5,15))
            Face 4 @(@(12,13),@(14,12),@(15,13),@(14,14))
            Edge 1 @(@(4,0),@(5,4),@(9,7),@(8,11),@(11,16))
            Edge 0 @(@(7,6),@(9,7),@(8,9))
            Edge 2 @(@(9,7),@(11,6),@(13,6),@(14,5))
            Edge 2 @(@(8,11),@(5,11),@(3,12))
            Edge 5 @(@(4,3),@(4,4))
            Edge 6 @(@(7,7),@(8,8))
            Edge 4 @(@(8,12),@(9,13))
            Edge 4 @(@(4,12),@(5,12))
        }
    }
    $graphics.Dispose()
    $bitmap.Save((Join-Path $output ($name+'.png')),[System.Drawing.Imaging.ImageFormat]::Png)
    $bitmaps+=$bitmap
}
function Preview($name,$columns,$rows,$scale,$selection) {
    $canvas = [System.Drawing.Bitmap]::new($columns*16*$scale,$rows*16*$scale)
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
    $canvas.Dispose()
}
Preview 'native' 3 1 1 @(0,1,2)
Preview 'preview' 3 1 12 @(0,1,2)
Preview 'preview-4x' 3 1 4 @(0,1,2)
Preview 'crystal-tiled' 3 3 4 @(0,0,0,0,0,0,0,0,0)
Preview 'bricks-tiled' 3 3 4 @(1,1,1,1,1,1,1,1,1)
Preview 'cracked-tiled' 3 3 4 @(2,2,2,2,2,2,2,2,2)
foreach ($bitmap in $bitmaps) { $bitmap.Dispose() }
