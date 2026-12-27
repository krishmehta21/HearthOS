$ErrorActionPreference = "Stop"

$proj = Split-Path -Parent $MyInvocation.MyCommand.Path

# Auto-detect Android SDK
$sdkCandidates = @(@($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT, "$env:LOCALAPPDATA\Android\Sdk") | Where-Object { $_ -and (Test-Path $_) })
if ($sdkCandidates.Count -eq 0) {
  throw "Android SDK not found. Set ANDROID_HOME or ANDROID_SDK_ROOT (or install to $env:LOCALAPPDATA\Android\Sdk)."
}
$sdk = $sdkCandidates[0]

# Pick latest installed build-tools containing aapt2.exe & apksigner.bat
$btDir = Get-ChildItem "$sdk\build-tools" -Directory -ErrorAction SilentlyContinue |
  Where-Object { (Test-Path "$($_.FullName)\aapt2.exe") -and (Test-Path "$($_.FullName)\apksigner.bat") } |
  Sort-Object { try { [version]($_.Name -replace '-.*$','') } catch { [version]"0.0.0" } } -Descending |
  Select-Object -First 1
if (-not $btDir) {
  throw "No valid Android build-tools found under $sdk\build-tools."
}
$bt = $btDir.FullName

# Pick latest installed Android platform >= API 33
$platDir = Get-ChildItem "$sdk\platforms" -Directory -ErrorAction SilentlyContinue |
  Where-Object { ($_.Name -match '^android-(\d+)$') -and ([int]$Matches[1] -ge 33) -and (Test-Path "$($_.FullName)\android.jar") } |
  Sort-Object { [int]($_.Name -replace '^android-','') } -Descending |
  Select-Object -First 1
if (-not $platDir) {
  throw "No Android platform >= API 33 found under $sdk\platforms."
}
$platform = "$($platDir.FullName)\android.jar"

# Auto-detect JDK 17+ (javac.exe & keytool.exe)
$jdkBin = $null
$jdkCandidates = @()
if ($env:JAVA_HOME) { $jdkCandidates += "$env:JAVA_HOME\bin" }
$javacCmd = Get-Command javac.exe -ErrorAction SilentlyContinue
if ($javacCmd) { $jdkCandidates += (Split-Path -Parent $javacCmd.Source) }
$jdkCandidates += (Get-ChildItem "$env:USERPROFILE\.jdks\jdk-17*" -Directory -ErrorAction SilentlyContinue | Sort-Object Name -Descending | ForEach-Object { "$($_.FullName)\bin" })
$jdkCandidates += (Get-ChildItem "C:\Program Files\Eclipse Adoptium\jdk-17*" -Directory -ErrorAction SilentlyContinue | Sort-Object Name -Descending | ForEach-Object { "$($_.FullName)\bin" })
$jdkCandidates += (Get-ChildItem "C:\Program Files\Microsoft\jdk-17*" -Directory -ErrorAction SilentlyContinue | Sort-Object Name -Descending | ForEach-Object { "$($_.FullName)\bin" })
$jdkCandidates += (Get-ChildItem "C:\Program Files\Java\jdk-17*" -Directory -ErrorAction SilentlyContinue | Sort-Object Name -Descending | ForEach-Object { "$($_.FullName)\bin" })

foreach ($cand in $jdkCandidates) {
  if ($cand -and (Test-Path "$cand\javac.exe") -and (Test-Path "$cand\keytool.exe")) {
    $jdkBin = $cand
    break
  }
}
if (-not $jdkBin) {
  throw "JDK 17+ (javac.exe & keytool.exe) not found. Install Temurin JDK 17 or set JAVA_HOME."
}
$javacExe = "$jdkBin\javac.exe"
$keytoolExe = "$jdkBin\keytool.exe"

$out = "$proj\build"
if (Test-Path $out) { Remove-Item $out -Recurse -Force }
New-Item -ItemType Directory -Force -Path "$out\gen", "$out\obj", "$out\compiled_res", "$out\dex" | Out-Null

Write-Host "[1/6] Compiling resources with aapt2 ($($btDir.Name))..."
& "$bt\aapt2.exe" compile --dir "$proj\res" -o "$out\compiled_res\res.zip"
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed" }

Write-Host "[2/6] Linking APK base ($($platDir.Name))..."
& "$bt\aapt2.exe" link -o "$out\base.apk" `
  -I "$platform" `
  --manifest "$proj\AndroidManifest.xml" `
  --java "$out\gen" `
  "$out\compiled_res\res.zip"
if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed" }

Write-Host "[3/6] Compiling Java sources..."
$sources = Get-ChildItem "$proj\src", "$out\gen" -Recurse -Filter "*.java" | ForEach-Object { $_.FullName }
& $javacExe -encoding UTF-8 --release 11 -classpath "$platform" -d "$out\obj" $sources
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

Write-Host "[4/6] Dexing with d8..."
$classes = Get-ChildItem "$out\obj" -Recurse -Filter "*.class" | ForEach-Object { $_.FullName }
& "$bt\d8.bat" --min-api 26 --lib "$platform" --output "$out\dex" $classes
if ($LASTEXITCODE -ne 0) { throw "d8 failed" }

Write-Host "[5/6] Packaging & zipaligning..."
Copy-Item "$out\base.apk" "$out\unaligned.apk" -Force
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::Open("$out\unaligned.apk", 'Update')
[System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, "$out\dex\classes.dex", "classes.dex") | Out-Null
$zip.Dispose()

& "$bt\zipalign.exe" -f 4 "$out\unaligned.apk" "$out\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "zipalign failed" }

Write-Host "[6/6] Signing HearthDock.apk..."
# Set $env:HEARTH_KEYSTORE_PASS to override the default local debug keystore password.
$ksPass = if ($env:HEARTH_KEYSTORE_PASS) { $env:HEARTH_KEYSTORE_PASS } else { "hearthlocal" }
$ks = "$proj\hearthdock.keystore"
if (-not (Test-Path $ks)) {
  & $keytoolExe -genkeypair -v -keystore "$ks" -storepass $ksPass -keypass $ksPass -alias hearthdock -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=HearthDock,O=HearthOS,C=US"
  if ($LASTEXITCODE -ne 0) { throw "keytool failed" }
}
$finalApk = "$proj\HearthDock.apk"
& "$bt\apksigner.bat" sign --ks "$ks" --ks-pass "pass:$ksPass" --key-pass "pass:$ksPass" --out "$finalApk" "$out\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "apksigner failed" }

$sz = (Get-Item $finalApk).Length
Write-Host "SUCCESS! Built $finalApk ($([math]::Round($sz/1024, 1)) KiB)"
