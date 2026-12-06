$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$csc = 'C:\Windows\Microsoft.NET\Framework64\v4.0.30319\csc.exe'
$out = Join-Path $root 'ClipSyncPc.exe'
& $csc /nologo /target:winexe /codepage:65001 /out:$out `
  /r:System.Windows.Forms.dll /r:System.Drawing.dll `
  (Join-Path $root 'ClipSyncPc.cs')
if ($LASTEXITCODE -ne 0) { throw 'csc basarisiz' }
$f = Get-Item -LiteralPath $out
Write-Host ('[OK] ' + $f.FullName + ' | ' + $f.Length + ' bayt')
Write-Host ('[SHA256] ' + (Get-FileHash -LiteralPath $out -Algorithm SHA256).Hash)
