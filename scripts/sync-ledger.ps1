<#
.SYNOPSIS
  Personal 10-K Local <-> Remote SSH Sync & Anti-Ransomware Snapshot Backup Tool.

.DESCRIPTION
  - Pull mode (default, safe for scheduled tasks):
      Pulls ledger/ and rules/categories.json from the remote server over SSH into a staging folder,
      validates double-entry integrity + anti-ransomware shrink guard via rustledger-wasm,
      commits diffs into an immutable local Git archive (backups/ledger-git),
      saves timestamped .tar.gz + .sha256 snapshots with 30-day + 12-month GFS retention,
      and refreshes the local ledger/ working directory.
  - Push mode:
      Validates local ledger/, takes a safety snapshot on the remote server, and pushes local ledger/ to remote.
  - Restore mode:
      Verifies a local snapshot .tar.gz + .sha256 via rustledger-wasm and restores it to local ledger/
      (add -PushToRemote to also push the restored ledger to a fresh/recovered server).
  - Status mode:
      Shows sync config, latest snapshots, local Git history summary, and Windows Scheduled Task state.
#>
[CmdletBinding()]
param(
  [ValidateSet("pull", "push", "restore", "status")]
  [string]$Mode = "pull",

  [string]$RemoteHost = "",
  [string]$RemoteDir = "",
  [string]$Snapshot = "",
  [switch]$Force,
  [switch]$PushToRemote
)

$ErrorActionPreference = "Stop"

$ProjectRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$BackupsRoot = Join-Path $ProjectRoot "backups"
$SnapshotsDir = Join-Path $BackupsRoot "snapshots"
$GitArchiveDir = Join-Path $BackupsRoot "ledger-git"
$QuarantineDir = Join-Path $BackupsRoot "quarantine"
$LogFile = Join-Path $BackupsRoot "sync.log"
$ConfigPath = Join-Path $BackupsRoot "sync.config.json"
$LocalLedgerDir = Join-Path $ProjectRoot "ledger"
$LocalRulesFile = Join-Path $ProjectRoot "rules\categories.json"

New-Item -ItemType Directory -Force -Path $BackupsRoot, $SnapshotsDir, $GitArchiveDir | Out-Null

function Write-SyncLog([string]$Level, [string]$Message) {
  $ts = (Get-Date).ToString("yyyy-MM-dd HH:mm:ss")
  $line = "[$ts] [$Level] $Message"
  Add-Content -Path $LogFile -Value $line -Encoding UTF8
  if ($Level -eq "ERROR" -or $Level -eq "ALERT") {
    Write-Error $line -ErrorAction Continue
  } else {
    Write-Output $line
  }
  # Keep sync.log bounded to last 400 lines
  if ((Test-Path $LogFile) -and (Get-Item $LogFile).Length -gt 200KB) {
    $tail = Get-Content $LogFile -Tail 300
    Set-Content -Path $LogFile -Value $tail -Encoding UTF8
  }
}

function Load-SyncConfig {
  $cfg = @{ remoteHost = ""; remoteDir = "/home/ubuntu/personal-10k" }
  if (Test-Path $ConfigPath) {
    $raw = Get-Content $ConfigPath -Raw | ConvertFrom-Json
    if ($raw.remoteHost) { $cfg.remoteHost = [string]$raw.remoteHost }
    if ($raw.remoteDir) { $cfg.remoteDir = [string]$raw.remoteDir }
  }
  if ($RemoteHost) { $cfg.remoteHost = $RemoteHost }
  if ($RemoteDir) { $cfg.remoteDir = $RemoteDir }
  return $cfg
}

function Ensure-GitArchive {
  if (-not (Test-Path (Join-Path $GitArchiveDir ".git"))) {
    & git -C $GitArchiveDir init -b main | Out-Null
    & git -C $GitArchiveDir config user.name "Personal10K-Backup" | Out-Null
    & git -C $GitArchiveDir config user.email "backup@local" | Out-Null
  }
}

function Mirror-Directory([string]$Src, [string]$Dst) {
  New-Item -ItemType Directory -Force -Path $Dst | Out-Null
  # Use robocopy /MIR for clean atomic-like mirror while excluding .git
  $rcArgs = @($Src, $Dst, "/MIR", "/XD", ".git", "/R:2", "/W:1", "/NFL", "/NDL", "/NJH", "/NJS", "/NP")
  & robocopy @rcArgs | Out-Null
  if ($LASTEXITCODE -ge 8) {
    throw "robocopy mirror failed ($Src -> $Dst, exit=$LASTEXITCODE)"
  }
}

function Get-TreeHash([string]$Dir) {
  $sha = [System.Security.Cryptography.SHA256]::Create()
  $sb = New-Object System.Text.StringBuilder
  $files = Get-ChildItem -Path $Dir -Recurse -File | Where-Object { $_.FullName -notmatch '\\\.git\\' } | Sort-Object FullName
  foreach ($f in $files) {
    $rel = $f.FullName.Substring($Dir.Length).TrimStart('\', '/').Replace('\', '/')
    $fh = (Get-FileHash -Path $f.FullName -Algorithm SHA256).Hash.ToLower()
    [void]$sb.AppendLine("${rel}:${fh}")
  }
  $bytes = [System.Text.Encoding]::UTF8.GetBytes($sb.ToString())
  $hashBytes = $sha.ComputeHash($bytes)
  $sha.Dispose()
  return ([BitConverter]::ToString($hashBytes)).Replace("-", "").ToLower()
}

function Prune-Snapshots {
  $all = Get-ChildItem -Path $SnapshotsDir -Filter "ledger-*.tar.gz" -File | Sort-Object Name -Descending
  if ($all.Count -le 30) { return }
  $cutoff = (Get-Date).AddDays(-30)
  $keptMonths = @{}

  foreach ($f in $all) {
    if ($f.Name -match '^ledger-(\d{4})(\d{2})(\d{2})-(\d{6})\.tar\.gz$') {
      $dt = [datetime]::ParseExact("$($Matches[1])$($Matches[2])$($Matches[3])", "yyyyMMdd", $null)
      if ($dt -ge $cutoff) { continue }
      $ym = "$($Matches[1])-$($Matches[2])"
      if (-not $keptMonths.ContainsKey($ym) -and $keptMonths.Count -lt 12) {
        $keptMonths[$ym] = $f.Name
        continue
      }
      Remove-Item $f.FullName -Force -ErrorAction SilentlyContinue
      $shaPath = "$($f.FullName).sha256"
      if (Test-Path $shaPath) { Remove-Item $shaPath -Force -ErrorAction SilentlyContinue }
    }
  }
}

function Invoke-BackupGuard([string]$StagedLedger, [string]$CurrentLedger, [switch]$AllowShrink) {
  $guardArgs = @("src/backupGuard.ts", "--staged", $StagedLedger)
  if ($CurrentLedger -and (Test-Path (Join-Path $CurrentLedger "main.beancount"))) {
    $guardArgs += @("--current", $CurrentLedger)
  }
  if ($AllowShrink) {
    $guardArgs += "--allow-shrink"
  }
  Push-Location $ProjectRoot
  try {
    $output = & bun @guardArgs 2>&1
    $code = $LASTEXITCODE
  } finally {
    Pop-Location
  }
  return @{ exitCode = $code; output = ($output -join "`n").Trim() }
}

$cfg = Load-SyncConfig

if ($Mode -eq "status") {
  Write-Output "=== Personal 10-K Sync & Backup Status ==="
  Write-Output "Remote      : $($cfg.remoteHost):$($cfg.remoteDir)"
  $snaps = Get-ChildItem -Path $SnapshotsDir -Filter "ledger-*.tar.gz" -File -ErrorAction SilentlyContinue | Sort-Object Name -Descending
  Write-Output "Snapshots   : $($snaps.Count) archives in $SnapshotsDir"
  if ($snaps.Count -gt 0) {
    $latest = $snaps[0]
    Write-Output "Latest Snap : $($latest.Name) ($($latest.Length) bytes, $($latest.LastWriteTime.ToString('yyyy-MM-dd HH:mm:ss')))"
  }
  if (Test-Path (Join-Path $GitArchiveDir ".git")) {
    $cnt = (& git -C $GitArchiveDir rev-list --count HEAD 2>$null)
    Write-Output "Git Archive : $cnt commits in $GitArchiveDir"
    & git -C $GitArchiveDir log --oneline -n 5
  } else {
    Write-Output "Git Archive : not initialized yet"
  }
  $task = Get-ScheduledTask -TaskName "Personal10K-Ledger-Backup" -ErrorAction SilentlyContinue
  if ($task) {
    $info = Get-ScheduledTaskInfo -TaskName "Personal10K-Ledger-Backup"
    Write-Output "Task State  : $($task.State) | LastRun=$($info.LastRunTime) | LastResult=$($info.LastTaskResult) | NextRun=$($info.NextRunTime)"
  } else {
    Write-Output "Task State  : NOT REGISTERED"
  }
  exit 0
}

if ($Mode -eq "pull") {
  if (-not $cfg.remoteHost) {
    throw "未配置远端主机名，请在 $ConfigPath 设置 remoteHost 或传入 -RemoteHost"
  }

  $stamp = (Get-Date).ToString("yyyyMMdd-HHmmss")
  $todayTag = (Get-Date).ToString("yyyyMMdd")
  $stageDir = Join-Path $BackupsRoot "staging-$stamp"
  $stageTar = Join-Path $stageDir "remote.tar.gz"
  New-Item -ItemType Directory -Force -Path $stageDir | Out-Null

  try {
    Write-SyncLog "INFO" "Pulling ledger snapshot from $($cfg.remoteHost):$($cfg.remoteDir) ..."
    $remoteCmd = "tar -czf - -C '$($cfg.remoteDir)' ledger rules/categories.json"

    # Stream compressed archive over SSH straight into staging file with 1 automatic retry for transient hiccups
    $sshOk = $false
    $lastSshErr = ""
    $lastExit = -1
    for ($attempt = 1; $attempt -le 2; $attempt++) {
      if (Test-Path $stageTar) { Remove-Item $stageTar -Force -ErrorAction SilentlyContinue }
      $psi = New-Object System.Diagnostics.ProcessStartInfo
      $psi.FileName = "ssh"
      $psi.Arguments = "-o BatchMode=yes -o ConnectTimeout=12 -o ServerAliveInterval=5 -o ServerAliveCountMax=2 $($cfg.remoteHost) `"$remoteCmd`""
      $psi.UseShellExecute = $false
      $psi.RedirectStandardOutput = $true
      $psi.RedirectStandardError = $true
      $proc = [System.Diagnostics.Process]::Start($psi)
      $fsOut = [System.IO.File]::Create($stageTar)
      $copyTask = $proc.StandardOutput.BaseStream.CopyToAsync($fsOut)
      $errTask = $proc.StandardError.ReadToEndAsync()
      $proc.WaitForExit()
      $copyTask.Wait()
      $fsOut.Close()
      $lastSshErr = ($errTask.Result).Trim()
      $lastExit = $proc.ExitCode

      if ($lastExit -eq 0 -and (Test-Path $stageTar) -and (Get-Item $stageTar).Length -ge 100) {
        $sshOk = $true
        break
      }
      if ($attempt -lt 2) {
        Write-SyncLog "WARN" "SSH pull attempt $attempt failed (exit=$lastExit): $lastSshErr; retrying..."
        Start-Sleep -Milliseconds 1200
      }
    }

    if (-not $sshOk) {
      throw "SSH 拉取失败 (exit=$lastExit): $lastSshErr"
    }

    & tar -xzf $stageTar -C $stageDir
    if ($LASTEXITCODE -ne 0) {
      throw "解压远端快照失败 (tar exit=$LASTEXITCODE)"
    }

    $stagedLedger = Join-Path $stageDir "ledger"
    $guard = Invoke-BackupGuard -StagedLedger $stagedLedger -CurrentLedger $LocalLedgerDir -AllowShrink:$Force
    if ($guard.exitCode -ne 0) {
      New-Item -ItemType Directory -Force -Path $QuarantineDir | Out-Null
      Copy-Item $stageTar (Join-Path $QuarantineDir "quarantine-$stamp.tar.gz") -Force
      Write-SyncLog "ALERT" "ANTI-RANSOMWARE CIRCUIT BREAKER TRIGGERED! Refused to overwrite local ledger. Details: $($guard.output)"
      exit 1
    }

    $guardInfo = $guard.output | ConvertFrom-Json
    $treeHash = Get-TreeHash $stagedLedger

    # 1. Commit into immutable local Git history archive (records exact diff whenever anything changed)
    Ensure-GitArchive
    Mirror-Directory $stagedLedger (Join-Path $GitArchiveDir "ledger")
    $stagedRules = Join-Path $stageDir "rules\categories.json"
    if (Test-Path $stagedRules) {
      New-Item -ItemType Directory -Force -Path (Join-Path $GitArchiveDir "rules") | Out-Null
      Copy-Item $stagedRules (Join-Path $GitArchiveDir "rules\categories.json") -Force
    }
    & git -C $GitArchiveDir -c core.autocrlf=false -c core.safecrlf=false add -A 2>$null | Out-Null
    $gitChanges = (& git -C $GitArchiveDir status --porcelain)
    $contentChanged = [bool]($gitChanges -and $gitChanges.Length -gt 0)
    if ($contentChanged) {
      $commitMsg = "snapshot $((Get-Date).ToString('yyyy-MM-dd HH:mm:ss')) | txs=$($guardInfo.staged.txs) | files=$($guardInfo.staged.files) | sha=$($treeHash.Substring(0,12))"
      & git -C $GitArchiveDir commit -m $commitMsg 2>$null | Out-Null
    }

    # 2. Save immutable .tar.gz + .sha256 snapshot if content changed OR no snapshot exists today
    $hasTodaySnap = (Get-ChildItem -Path $SnapshotsDir -Filter "ledger-$todayTag-*.tar.gz" -File -ErrorAction SilentlyContinue).Count -gt 0
    if ($contentChanged -or -not $hasTodaySnap) {
      $snapPath = Join-Path $SnapshotsDir "ledger-$stamp.tar.gz"
      Copy-Item $stageTar $snapPath -Force
      $snapSha = (Get-FileHash -Path $snapPath -Algorithm SHA256).Hash.ToLower()
      Set-Content -Path "$snapPath.sha256" -Value "$snapSha  ledger-$stamp.tar.gz" -Encoding UTF8 -NoNewline
      Prune-Snapshots
      Write-SyncLog "INFO" "Saved verified snapshot ledger-$stamp.tar.gz (txs=$($guardInfo.staged.txs), changed=$contentChanged, sha=$($snapSha.Substring(0,12)))"
    } else {
      Write-SyncLog "INFO" "Remote verified unchanged (txs=$($guardInfo.staged.txs)); daily snapshot already exists."
    }

    # 3. Refresh local working ledger/ & rules/categories.json so local 127.0.0.1:4318 stays live-synced
    Mirror-Directory $stagedLedger $LocalLedgerDir
    if (Test-Path $stagedRules) {
      Copy-Item $stagedRules $LocalRulesFile -Force
    }
    Write-SyncLog "INFO" "Local ledger synchronized cleanly (txs=$($guardInfo.staged.txs), accounts=$($guardInfo.staged.accounts))."
  } catch {
    Write-SyncLog "ERROR" "Pull failed: $($_.Exception.Message)"
    throw
  } finally {
    if (Test-Path $stageDir) { Remove-Item $stageDir -Recurse -Force -ErrorAction SilentlyContinue }
  }
  exit 0
}

if ($Mode -eq "push") {
  if (-not $cfg.remoteHost) {
    throw "未配置远端主机名，请在 $ConfigPath 设置 remoteHost 或传入 -RemoteHost"
  }

  $guard = Invoke-BackupGuard -StagedLedger $LocalLedgerDir -AllowShrink
  if ($guard.exitCode -ne 0) {
    throw "本地账本校验未通过，拒绝推送至线上服务器：$($guard.output)"
  }

  $stamp = (Get-Date).ToString("yyyyMMdd-HHmmss")
  $tmpTar = Join-Path $BackupsRoot "push-$stamp.tar.gz"
  try {
    Push-Location $ProjectRoot
    & tar -czf $tmpTar ledger rules/categories.json
    if ($LASTEXITCODE -ne 0) { throw "本地打包失败" }
    Pop-Location

    Write-SyncLog "INFO" "Taking remote safety backup and uploading local ledger to $($cfg.remoteHost) ..."
    $remotePre = "mkdir -p '$($cfg.remoteDir)/data/remote-backups' && tar -czf '$($cfg.remoteDir)/data/remote-backups/pre-push-$stamp.tar.gz' -C '$($cfg.remoteDir)' ledger rules/categories.json && tar --unlink-first -xzf - -C '$($cfg.remoteDir)'"

    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.FileName = "ssh"
    $psi.Arguments = "-o BatchMode=yes -o ConnectTimeout=12 -o ServerAliveInterval=5 -o ServerAliveCountMax=2 $($cfg.remoteHost) `"$remotePre`""
    $psi.UseShellExecute = $false
    $psi.RedirectStandardInput = $true
    $psi.RedirectStandardError = $true
    $proc = [System.Diagnostics.Process]::Start($psi)
    $fsIn = [System.IO.File]::OpenRead($tmpTar)
    $fsIn.CopyTo($proc.StandardInput.BaseStream)
    $fsIn.Close()
    $proc.StandardInput.Close()
    $errOut = ($proc.StandardError.ReadToEnd()).Trim()
    $proc.WaitForExit()
    if ($proc.ExitCode -ne 0) {
      throw "推送至远端失败 (exit=$($proc.ExitCode)): $errOut"
    }
    Write-SyncLog "INFO" "Successfully pushed verified local ledger to $($cfg.remoteHost):$($cfg.remoteDir) (remote backup: pre-push-$stamp.tar.gz)"
  } catch {
    Write-SyncLog "ERROR" "Push failed: $($_.Exception.Message)"
    throw
  } finally {
    if (Test-Path $tmpTar) { Remove-Item $tmpTar -Force -ErrorAction SilentlyContinue }
  }
  exit 0
}

if ($Mode -eq "restore") {
  if (-not $Snapshot) {
    $latest = Get-ChildItem -Path $SnapshotsDir -Filter "ledger-*.tar.gz" -File | Sort-Object Name -Descending | Select-Object -First 1
    if (-not $latest) { throw "未找到任何本地快照文件" }
    $Snapshot = $latest.FullName
  }
  if (-not (Test-Path $Snapshot)) { throw "快照文件不存在: $Snapshot" }

  $shaFile = "$Snapshot.sha256"
  if (Test-Path $shaFile) {
    $expected = ((Get-Content $shaFile -Raw).Trim() -split '\s+')[0].ToLower()
    $actual = (Get-FileHash -Path $Snapshot -Algorithm SHA256).Hash.ToLower()
    if ($expected -ne $actual) {
      throw "快照 SHA-256 校验失败！期望=$expected 实际=$actual"
    }
    Write-SyncLog "INFO" "Snapshot SHA-256 verified ($($actual.Substring(0,12)))."
  }

  $stamp = (Get-Date).ToString("yyyyMMdd-HHmmss")
  $stageDir = Join-Path $BackupsRoot "restore-$stamp"
  New-Item -ItemType Directory -Force -Path $stageDir | Out-Null
  try {
    & tar -xzf $Snapshot -C $stageDir
    if ($LASTEXITCODE -ne 0) { throw "解压快照失败" }
    $stagedLedger = Join-Path $stageDir "ledger"
    $guard = Invoke-BackupGuard -StagedLedger $stagedLedger -AllowShrink
    if ($guard.exitCode -ne 0) { throw "快照内容校验失败：$($guard.output)" }

    Mirror-Directory $stagedLedger $LocalLedgerDir
    $stagedRules = Join-Path $stageDir "rules\categories.json"
    if (Test-Path $stagedRules) { Copy-Item $stagedRules $LocalRulesFile -Force }
    Write-SyncLog "INFO" "Restored local ledger from $Snapshot ($($guard.output))"
  } finally {
    if (Test-Path $stageDir) { Remove-Item $stageDir -Recurse -Force -ErrorAction SilentlyContinue }
  }

  if ($PushToRemote) {
    & $PSCommandPath -Mode push -RemoteHost $cfg.remoteHost -RemoteDir $cfg.remoteDir
  }
  exit 0
}
