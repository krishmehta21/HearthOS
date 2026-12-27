$ErrorActionPreference = "Stop"

$ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$PyScript = Join-Path $ScriptDir "pc_stats.py"
$ReqFile = Join-Path $ScriptDir "requirements.txt"
$TaskName = "HearthOS-PCStats"

Write-Host "=== HearthOS PC Stats Installer ===" -ForegroundColor Yellow

# 1. Locate python.exe and pythonw.exe
$PythonExe = (Get-Command python -ErrorAction SilentlyContinue).Source
if (-not $PythonExe) {
    Write-Error "Python was not found in PATH. Install Python 3.10+ and re-run."
}
$PythonDir = Split-Path -Parent $PythonExe
$PythonwExe = Join-Path $PythonDir "pythonw.exe"
if (-not (Test-Path $PythonwExe)) {
    Write-Error "pythonw.exe not found next to $PythonExe"
}
Write-Host "Using Python:  $PythonExe"
Write-Host "Using Pythonw: $PythonwExe"

# 2. Ensure psutil is installed
& $PythonExe -c "import psutil" 2>$null
if ($LASTEXITCODE -ne 0) {
    Write-Host "Installing psutil from requirements.txt..." -ForegroundColor Cyan
    & $PythonExe -m pip install -r $ReqFile
    if ($LASTEXITCODE -ne 0) {
        Write-Error "Failed to install psutil."
    }
} else {
    Write-Host "psutil is already installed." -ForegroundColor Green
}

# 3. Stop any existing pc_stats.py process and register Task Scheduler logon task
Get-CimInstance Win32_Process -ErrorAction SilentlyContinue |
    Where-Object { $_.CommandLine -like "*pc_stats.py*" } |
    ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }

$Action = New-ScheduledTaskAction -Execute $PythonwExe -Argument "`"$PyScript`"" -WorkingDirectory $ScriptDir
$Trigger = New-ScheduledTaskTrigger -AtLogOn -User $env:USERNAME
$Settings = New-ScheduledTaskSettingsSet `
    -AllowStartIfOnBatteries `
    -DontStopIfGoingOnBatteries `
    -StartWhenAvailable `
    -RestartCount 3 `
    -RestartInterval (New-TimeSpan -Minutes 1) `
    -ExecutionTimeLimit ([TimeSpan]::Zero)

Register-ScheduledTask -TaskName $TaskName -Action $Action -Trigger $Trigger -Settings $Settings -Force | Out-Null
Start-ScheduledTask -TaskName $TaskName

Write-Host ""
Write-Host "Task '$TaskName' registered and started (hidden via pythonw.exe)." -ForegroundColor Green
Write-Host ""
Write-Host "=== LibreHardwareMonitor Setup (for CPU/GPU Temps & GPU Load) ===" -ForegroundColor Yellow
Write-Host "1. Download LibreHardwareMonitor and run it as Administrator."
Write-Host "2. To auto-start elevated at login:"
Write-Host "   - Either enable Options -> Run on Windows Startup in LHM,"
Write-Host "   - Or create a Task Scheduler task for LibreHardwareMonitor.exe with 'Run with highest privileges'."
Write-Host "3. Enable the local sensor web server:"
Write-Host "   - Options -> Remote Web Server -> Port: 8085 -> Run."
Write-Host "4. Security note on Port 8085:"
Write-Host "   - LibreHardwareMonitor's built-in web server binds to all interfaces (0.0.0.0:8085),"
Write-Host "     not localhost-only. Keep Windows Firewall blocking inbound TCP 8085 (do NOT add"
Write-Host "     an allow rule) so only http://localhost:8085/data.json on this PC can read it."
