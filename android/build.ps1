$ErrorActionPreference = 'Stop'

$root = $PSScriptRoot
$sdk  = 'C:\Users\prt\AppData\Local\Android\Sdk'
$bt   = Join-Path $sdk 'build-tools\36.0.0'
$jar  = Join-Path $sdk 'platforms\android-37.0\android.jar'
$jdk  = 'C:\Program Files\Android\Android Studio\jbr'
$env:JAVA_HOME = $jdk
$env:PATH = (Join-Path $jdk 'bin') + ';' + $env:PATH

$javac   = Join-Path $jdk 'bin\javac.exe'
$keytool = Join-Path $jdk 'bin\keytool.exe'
$ks      = Join-Path $root 'clip-sync.jks'
$out     = Join-Path $root 'build'

Remove-Item -LiteralPath $out -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Path (Join-Path $out 'classes') -Force | Out-Null

Write-Host '[*] javac'
$srcs = Get-ChildItem -LiteralPath (Join-Path $root 'src') -Recurse -Filter *.java | ForEach-Object { $_.FullName }
& $javac -encoding UTF-8 -Xlint:-options -source 17 -target 17 -classpath $jar -d (Join-Path $out 'classes') $srcs
if ($LASTEXITCODE -ne 0) { throw 'javac basarisiz' }

Write-Host '[*] d8'
$classes = Get-ChildItem -LiteralPath (Join-Path $out 'classes') -Recurse -Filter *.class | ForEach-Object { $_.FullName }
& (Join-Path $bt 'd8.bat') --lib $jar --min-api 26 --output $out $classes
if ($LASTEXITCODE -ne 0) { throw 'd8 basarisiz' }

Write-Host '[*] aapt2 compile'
$compiled = Join-Path $out 'res.zip'
& (Join-Path $bt 'aapt2.exe') compile --dir (Join-Path $root 'res') -o $compiled
if ($LASTEXITCODE -ne 0) { throw 'aapt2 compile basarisiz' }

Write-Host '[*] aapt2 link'
$unsigned = Join-Path $out 'unsigned.apk'
& (Join-Path $bt 'aapt2.exe') link -o $unsigned --manifest (Join-Path $root 'AndroidManifest.xml') -I $jar --min-sdk-version 26 --target-sdk-version 36 --version-code 1 --version-name 1.0 $compiled
if ($LASTEXITCODE -ne 0) { throw 'aapt2 basarisiz' }

Write-Host '[*] classes.dex ekleniyor'
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::Open($unsigned, 'Update')
try {
    [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, (Join-Path $out 'classes.dex'), 'classes.dex') | Out-Null
} finally {
    $zip.Dispose()
}

Write-Host '[*] zipalign'
$aligned = Join-Path $out 'aligned.apk'
& (Join-Path $bt 'zipalign.exe') -f -p 4 $unsigned $aligned
if ($LASTEXITCODE -ne 0) { throw 'zipalign basarisiz' }

$ksPass = $env:CLIPSYNC_KEYSTORE_PASSWORD
if (-not $ksPass) { $ksPass = [Environment]::GetEnvironmentVariable('CLIPSYNC_KEYSTORE_PASSWORD', 'User') }
if (-not $ksPass) { throw 'CLIPSYNC_KEYSTORE_PASSWORD tanimli degil. Ornek: [Environment]::SetEnvironmentVariable("CLIPSYNC_KEYSTORE_PASSWORD", "guclu-parola", "User")' }
if (-not (Test-Path -LiteralPath $ks)) {
    Write-Host '[*] keystore olusturuluyor'
    & $keytool -genkeypair -keystore $ks -alias clip-sync -keyalg RSA -keysize 2048 `
        -validity 10000 -storepass $ksPass -keypass $ksPass -dname "CN=Pano Paylas, O=PRT, C=TR"
    if ($LASTEXITCODE -ne 0) { throw 'keytool basarisiz' }
}

Write-Host '[*] apksigner'
$signed = Join-Path $out 'clip-sync.apk'
& (Join-Path $bt 'apksigner.bat') sign --ks $ks --ks-pass "pass:$ksPass" --key-pass "pass:$ksPass" --out $signed $aligned
if ($LASTEXITCODE -ne 0) { throw 'apksigner basarisiz' }

$f = Get-Item -LiteralPath $signed
Write-Host ('[OK] ' + $f.FullName + ' | ' + $f.Length + ' bayt')
Write-Host ('[SHA256] ' + (Get-FileHash -LiteralPath $signed -Algorithm SHA256).Hash)
