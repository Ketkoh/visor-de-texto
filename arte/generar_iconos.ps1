# K-53: genera los recursos de imagen de la app a partir de las imágenes originales de arte/fuentes.
# Uso (desde la raíz del repo, Windows PowerShell 5.1): powershell -ExecutionPolicy Bypass -File arte\generar_iconos.ps1
# No descarga nada ni usa herramientas externas: solo System.Drawing de .NET (requiere Windows; no funciona en PowerShell 7 sobre Linux o macOS).
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing

$raiz = Split-Path -Parent $PSScriptRoot
$fuentes = Join-Path $PSScriptRoot 'fuentes'
$res = Join-Path $raiz 'app\src\main\res'

# Fracción del ancho del ícono adaptativo que ocupan las gafas. Con 0,56 todo píxel visible queda a menos
# de 33/108 del lado desde el centro (la zona que Android nunca recorta); lo comprueba K53ImagenesTest.
$FRACCION_ICONO = 0.56
# En el ícono de Android 7 (sin máscara del sistema) las gafas pueden ser algo más grandes.
$FRACCION_LEGADO = 0.66
$LADO_CAPA = 432          # 108 dp a xxxhdpi
$ANCHO_LOGO = 512         # el logo se muestra a 128 dp de ancho: 512 px = 128 dp a xxxhdpi

function Leer-Imagen([string]$nombre) { [Drawing.Bitmap]::FromFile((Join-Path $fuentes $nombre)) }

function Caja-Visible([Drawing.Bitmap]$b, [int]$umbral = 16) {
    $minX = $b.Width; $minY = $b.Height; $maxX = -1; $maxY = -1
    $datos = $b.LockBits((New-Object Drawing.Rectangle 0, 0, $b.Width, $b.Height), 'ReadOnly', 'Format32bppArgb')
    $bytes = New-Object byte[] ($datos.Stride * $b.Height)
    [Runtime.InteropServices.Marshal]::Copy($datos.Scan0, $bytes, 0, $bytes.Length)
    $b.UnlockBits($datos)
    for ($y = 0; $y -lt $b.Height; $y++) {
        $fila = $y * $datos.Stride
        for ($x = 0; $x -lt $b.Width; $x++) {
            if ($bytes[$fila + $x * 4 + 3] -gt $umbral) {
                if ($x -lt $minX) { $minX = $x }; if ($x -gt $maxX) { $maxX = $x }
                if ($y -lt $minY) { $minY = $y }; if ($y -gt $maxY) { $maxY = $y }
            }
        }
    }
    New-Object Drawing.Rectangle $minX, $minY, ($maxX - $minX + 1), ($maxY - $minY + 1)
}

function Nuevo-Lienzo([int]$ancho, [int]$alto) {
    $b = New-Object Drawing.Bitmap $ancho, $alto, ([Drawing.Imaging.PixelFormat]::Format32bppArgb)
    $g = [Drawing.Graphics]::FromImage($b)
    $g.InterpolationMode = 'HighQualityBicubic'; $g.SmoothingMode = 'AntiAlias'
    $g.PixelOffsetMode = 'HighQuality'; $g.CompositingQuality = 'HighQuality'
    $g.Clear([Drawing.Color]::Transparent)
    @($b, $g)
}

function Guardar([Drawing.Bitmap]$b, [string]$ruta) {
    New-Item -ItemType Directory -Force (Split-Path -Parent $ruta) | Out-Null
    $b.Save($ruta, [Drawing.Imaging.ImageFormat]::Png)
}

# Dibuja la parte visible de $img centrada en ($cx,$cy) con un ancho de $ancho px.
function Dibujar-Centrado($g, [Drawing.Bitmap]$img, [double]$cx, [double]$cy, [double]$ancho) {
    $caja = Caja-Visible $img
    $alto = $ancho * $caja.Height / $caja.Width
    $destino = New-Object Drawing.RectangleF ($cx - $ancho / 2), ($cy - $alto / 2), $ancho, $alto
    $g.DrawImage($img, $destino, (New-Object Drawing.RectangleF $caja.X, $caja.Y, $caja.Width, $caja.Height), 'Pixel')
}

# Dibuja el fondo cubriendo todo el lienzo; el modo espejo evita que el reescalado deje el borde semitransparente.
function Dibujar-Fondo($g, [Drawing.Bitmap]$img, [int]$lado) {
    $atr = New-Object Drawing.Imaging.ImageAttributes
    $atr.SetWrapMode([Drawing.Drawing2D.WrapMode]::TileFlipXY)
    $g.DrawImage($img, (New-Object Drawing.Rectangle 0, 0, $lado, $lado), 0, 0, $img.Width, $img.Height, 'Pixel', $atr)
    $atr.Dispose()
}

$gafasIcono = Leer-Imagen 'gafas_crema.png'
$silueta = Leer-Imagen 'silueta.png'
$fondo = Leer-Imagen 'fondo_cafe.png'

# 1) Capas del ícono adaptativo (Android 8+).
$l = Nuevo-Lienzo $LADO_CAPA $LADO_CAPA
Dibujar-Centrado $l[1] $gafasIcono ($LADO_CAPA / 2) ($LADO_CAPA / 2) ($LADO_CAPA * $FRACCION_ICONO)
Guardar $l[0] "$res\drawable-nodpi\ic_launcher_foreground.png"; $l[1].Dispose(); $l[0].Dispose()

$l = Nuevo-Lienzo $LADO_CAPA $LADO_CAPA
Dibujar-Centrado $l[1] $silueta ($LADO_CAPA / 2) ($LADO_CAPA / 2) ($LADO_CAPA * $FRACCION_ICONO)
Guardar $l[0] "$res\drawable-nodpi\ic_launcher_monochrome.png"; $l[1].Dispose(); $l[0].Dispose()

$l = Nuevo-Lienzo $LADO_CAPA $LADO_CAPA
Dibujar-Fondo $l[1] $fondo $LADO_CAPA
Guardar $l[0] "$res\drawable-nodpi\ic_launcher_background.png"; $l[1].Dispose(); $l[0].Dispose()

# 2) Ícono de Android 7.0 y 7.1 (sin íconos adaptativos): fondo + gafas, recortado en cuadrado redondeado
#    (ic_launcher) y en círculo (ic_launcher_round), con borde suavizado.
$densidades = [ordered]@{ 'mdpi' = 48; 'hdpi' = 72; 'xhdpi' = 96; 'xxhdpi' = 144; 'xxxhdpi' = 192 }
foreach ($d in $densidades.Keys) {
    $lado = $densidades[$d]
    $c = Nuevo-Lienzo $lado $lado
    Dibujar-Fondo $c[1] $fondo $lado
    Dibujar-Centrado $c[1] $gafasIcono ($lado / 2) ($lado / 2) ($lado * $FRACCION_LEGADO)
    foreach ($forma in 'cuadrado', 'circulo') {
        $s = Nuevo-Lienzo $lado $lado
        $pincel = New-Object Drawing.TextureBrush $c[0]
        $m = $lado * 0.04; $t = $lado - 2 * $m
        if ($forma -eq 'circulo') {
            $s[1].FillEllipse($pincel, $m, $m, $t, $t); $nombre = 'ic_launcher_round.png'
        } else {
            $r = $t * 0.2; $p = New-Object Drawing.Drawing2D.GraphicsPath
            $p.AddArc($m, $m, 2 * $r, 2 * $r, 180, 90); $p.AddArc($m + $t - 2 * $r, $m, 2 * $r, 2 * $r, 270, 90)
            $p.AddArc($m + $t - 2 * $r, $m + $t - 2 * $r, 2 * $r, 2 * $r, 0, 90); $p.AddArc($m, $m + $t - 2 * $r, 2 * $r, 2 * $r, 90, 90)
            $p.CloseFigure(); $s[1].FillPath($pincel, $p); $nombre = 'ic_launcher.png'
        }
        Guardar $s[0] "$res\mipmap-$d\$nombre"; $pincel.Dispose(); $s[1].Dispose(); $s[0].Dispose()
    }
    $c[1].Dispose(); $c[0].Dispose()
}

# 3) Logo del inicio y de "Acerca de", uno por apariencia: recorte a la parte visible + margen y ancho de 512 px.
foreach ($tema in 'cafe', 'claro', 'oscuro', 'negro') {
    $img = Leer-Imagen "logo_$tema.png"
    $caja = Caja-Visible $img
    $margen = [int]($caja.Width * 0.02)
    $ancho = $ANCHO_LOGO; $alto = [int][Math]::Round(($caja.Height + 2 * $margen) * $ANCHO_LOGO / ($caja.Width + 2 * $margen))
    $l = Nuevo-Lienzo $ancho $alto
    $escala = $ANCHO_LOGO / ($caja.Width + 2 * $margen)
    $destino = New-Object Drawing.RectangleF ($margen * $escala), ($margen * $escala), ($caja.Width * $escala), ($caja.Height * $escala)
    $l[1].DrawImage($img, $destino, (New-Object Drawing.RectangleF $caja.X, $caja.Y, $caja.Width, $caja.Height), 'Pixel')
    Guardar $l[0] "$res\drawable-nodpi\logo_gafas_$tema.png"; $l[1].Dispose(); $l[0].Dispose(); $img.Dispose()
}

$gafasIcono.Dispose(); $silueta.Dispose(); $fondo.Dispose()
Write-Output 'Recursos generados.'
