[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)][string]$Serial,
    [Parameter(Mandatory = $true)][ValidatePattern('^\d{1,6}\.\d{1,6}\.\d{1,6}$')][string]$ExpectedVersion,
    [Parameter(Mandatory = $true)][ValidateRange(1, 2100000000)][int]$ExpectedBuild,
    [Parameter(Mandatory = $true)][ValidatePattern('^[0-9a-f]{40}$')][string]$DeclaredSourceSha,
    [ValidateRange(5, 40)][int]$Iterations = 20,
    [switch]$ConfirmOfflineHome
)
$ErrorActionPreference = 'Stop'
$package = 'fun.amusementparks.dev'
$component = "$package/apf.mobile.android.MainActivity"

# The operator must install the verified signed candidate, return to Home, and
# manually enable airplane mode and disable Wi-Fi. Never reset data or change settings.
if (-not $ConfirmOfflineHome) { throw 'Confirm that the verified Dev candidate is on Home, offline, before running.' }

function Invoke-Adb {
    param([string[]]$Arguments)
    $result = & adb -s $Serial @Arguments 2>&1
    if ($LASTEXITCODE -ne 0) { throw 'adb command failed; verify connection locally.' }
    return ($result -join "`n")
}

if ((Invoke-Adb -Arguments @('get-state')).Trim() -ne 'device') { throw 'Device unavailable.' }
$airplane = (Invoke-Adb -Arguments @('shell','settings','get','global','airplane_mode_on')).Trim()
$wifi = (Invoke-Adb -Arguments @('shell','settings','get','global','wifi_on')).Trim()
if ($airplane -ne '1' -or $wifi -ne '0') { throw 'Airplane mode with Wi-Fi off is required; no changes made.' }
$metadata = Invoke-Adb -Arguments @('shell','dumpsys','package',$package)
$version = [regex]::Escape($ExpectedVersion)
if ($metadata -notmatch "(?m)^\s*versionCode=$ExpectedBuild(?:\s|$)" -or $metadata -notmatch "(?m)^\s*versionName=$version\s*$") {
    throw 'Installed Dev candidate version/build mismatch; no app changes made.'
}
$sdk = (Invoke-Adb -Arguments @('shell','getprop','ro.build.version.sdk')).Trim()
if ($sdk -notmatch '^\d{1,3}$') { $sdk = $null }

$samples = @()
for ($i = 0; $i -lt $Iterations; $i++) {
    $null = Invoke-Adb -Arguments @('shell','am','force-stop',$package)
    Start-Sleep -Seconds 2
    $launch = Invoke-Adb -Arguments @('shell','am','start','-W','-n',$component)
    if ($launch -notmatch '(?m)^Status:\s*ok\s*$') { throw 'Launch failed; no result produced.' }
    $match = [regex]::Match($launch, '(?m)^TotalTime:\s*(\d+)\s*$')
    if (-not $match.Success) { throw 'Launch time unavailable; no result produced.' }
    $ms = [int]$match.Groups[1].Value
    if ($ms -le 0) { throw 'Invalid launch time; no result produced.' }
    $samples += $ms
    Start-Sleep -Seconds 2
}
$sorted = @($samples | Sort-Object)
function Get-NearestRank([double]$p) { return $sorted[[int][Math]::Ceiling($p * $sorted.Count) - 1] }
$memory = Invoke-Adb -Arguments @('shell','dumpsys','meminfo',$package)
$pss = $null
if ($memory -match '(?m)^\s*TOTAL PSS:\s*(\d+)') { $pss = [long]$Matches[1] }
[ordered]@{
    reportVersion = 1
    version = $ExpectedVersion
    build = $ExpectedBuild
    declaredSourceSha = $DeclaredSourceSha
    androidSdk = $sdk
    measurement = 'am start -W TotalTime after force-stop; startup proxy, not TTFD'
    iterations = $Iterations
    sampleMs = $samples
    p50Ms = (Get-NearestRank 0.50)
    p95Ms = (Get-NearestRank 0.95)
    processPssAfterLoopKiB = $pss
    note = 'Offline Home confirmed by operator. Artifact SHA/signature provenance must be verified separately. No serial, model, raw dumps or logs exported.'
} | ConvertTo-Json -Depth 4
