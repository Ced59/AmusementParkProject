[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)][string]$Serial,
    [ValidateRange(5, 100)][int]$Iterations = 20
)
$ErrorActionPreference = 'Stop'
$package = 'fun.amusementparks.dev'
$component = "$package/com.amusementparks.spike.MainActivity"
function Invoke-Adb {
    param([string[]]$Arguments)
    $result = & adb -s $Serial @Arguments 2>&1
    if ($LASTEXITCODE -ne 0) { throw 'adb command failed; verify connection locally.' }
    return ($result -join "`n")
}
if ((Invoke-Adb -Arguments @('get-state')).Trim() -ne 'device') { throw 'Device unavailable.' }
$metadata = Invoke-Adb -Arguments @('shell', 'dumpsys', 'package', $package)
if ($metadata -notmatch '(?m)^\s*versionCode=10035(?:\s|$)' -or $metadata -notmatch '(?m)^\s*versionName=0\.0\.2\s*$') {
    throw 'Expected signed Dev candidate 0.0.2 build 10035 installed; no changes made.'
}
$model = (Invoke-Adb -Arguments @('shell','getprop','ro.product.model')).Trim()
$os = (Invoke-Adb -Arguments @('shell','getprop','ro.build.version.release')).Trim()
$samples = @()
for ($i = 0; $i -lt $Iterations; $i++) {
    $null = Invoke-Adb -Arguments @('shell','am','force-stop',$package)
    Start-Sleep -Seconds 2
    $launch = Invoke-Adb -Arguments @('shell','am','start','-W','-n',$component)
    if ($launch -notmatch '(?m)^Status:\s*ok\s*$' -or $launch -notmatch '(?m)^TotalTime:\s*(\d+)\s*$') {
        throw 'Launch measurement invalid; check device locally. No result produced.'
    }
    $ms = [int]$Matches[1]
    if ($ms -le 0) { throw 'Non-positive launch time; measurement invalid.' }
    $samples += $ms
    Start-Sleep -Seconds 2
}
$sorted = @($samples | Sort-Object)
function Get-NearestRank([double]$p) { return $sorted[[int][Math]::Ceiling($p * $sorted.Count) - 1] }
$memory = Invoke-Adb -Arguments @('shell','dumpsys','meminfo',$package)
$pss = $null
if ($memory -match '(?m)^\s*TOTAL PSS:\s*(\d+)') { $pss = [long]$Matches[1] }
[ordered]@{
    candidate = '0.0.2-10035'
    sourceSha = '61e03f9ce85972d399b83965e92c9d289c5ed5a3'
    model = $model
    android = $os
    measurement = 'am start -W TotalTime (startup proxy; not TTFD)'
    iterations = $Iterations
    rawMs = $samples
    p50Ms = (Get-NearestRank 0.50)
    p95Ms = (Get-NearestRank 0.95)
    pssAfterLoopKiB = $pss
    note = 'Nearest-rank percentiles. Verify actual signed build separately; no signature check performed by this script. No serial or raw dumps included.'
} | ConvertTo-Json -Depth 4
