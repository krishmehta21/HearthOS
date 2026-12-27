$ErrorActionPreference = "Stop"

$TaskName = "HearthOS-PCStats"

Write-Host "=== HearthOS PC Stats Uninstaller ===" -ForegroundColor Yellow

# 1. Stop scheduled task if present
$Task = Get-ScheduledTask -TaskName $TaskName -ErrorAction SilentlyContinue
if ($Task) {
    Stop-ScheduledTask -TaskName $TaskName -ErrorAction SilentlyContinue
    Unregister-ScheduledTask -TaskName $TaskName -Confirm:$false
    Write-Host "Removed scheduled task '$TaskName'." -ForegroundColor Green
} else {
    Write-Host "Scheduled task '$TaskName' was not registered."
}

# 2. Terminate any running pc_stats.py python/pythonw process
$Killed = 0
Get-CimInstance Win32_Process -ErrorAction SilentlyContinue |
    Where-Object { $_.CommandLine -like "*pc_stats.py*" } |
    ForEach-Object {
        Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue
        $Killed++
    }
Write-Host "Stopped $Killed running pc_stats.py process(es)." -ForegroundColor Green
