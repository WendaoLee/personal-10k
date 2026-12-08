[CmdletBinding()]
param(
  [int]$IntervalHours = 6,
  [string]$TaskName = "Personal10K-Ledger-Backup"
)

$ErrorActionPreference = "Stop"
$ProjectRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$SyncScript = Join-Path $ProjectRoot "scripts\sync-ledger.ps1"

$pwsh = (Get-Command pwsh.exe -ErrorAction SilentlyContinue).Source
if (-not $pwsh) { $pwsh = (Get-Command powershell.exe).Source }

$action = New-ScheduledTaskAction `
  -Execute $pwsh `
  -Argument "-NoProfile -NonInteractive -WindowStyle Hidden -ExecutionPolicy Bypass -File `"$SyncScript`" -Mode pull" `
  -WorkingDirectory $ProjectRoot

# Run every N hours (starting 1 minute from now) + also run shortly after user logon
$nowPlus = (Get-Date).AddMinutes(1)
$tInterval = New-ScheduledTaskTrigger `
  -Once `
  -At $nowPlus `
  -RepetitionInterval (New-TimeSpan -Hours $IntervalHours) `
  -RepetitionDuration (New-TimeSpan -Days 3650)

$tLogon = New-ScheduledTaskTrigger -AtLogOn -User $env:USERNAME

$settings = New-ScheduledTaskSettingsSet `
  -StartWhenAvailable `
  -AllowStartIfOnBatteries `
  -DontStopIfGoingOnBatteries `
  -ExecutionTimeLimit (New-TimeSpan -Minutes 5) `
  -MultipleInstances IgnoreNew

Register-ScheduledTask `
  -TaskName $TaskName `
  -Action $action `
  -Trigger @($tInterval, $tLogon) `
  -Settings $settings `
  -Description "Periodically pulls Personal 10-K ledger from remote server over SSH with rustledger anti-ransomware validation and immutable local snapshots." `
  -Force | Out-Null

$t = Get-ScheduledTask -TaskName $TaskName
$info = Get-ScheduledTaskInfo -TaskName $TaskName
Write-Output "Registered task: $($t.TaskName) | State=$($t.State) | Interval=${IntervalHours}h + AtLogOn | NextRun=$($info.NextRunTime)"
