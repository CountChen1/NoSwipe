# 编译 NoSwipe（通知横滑不删除）LSPosed 模块
# 注意：aapt 不支持中文路径，所有打包步骤在 ASCII 临时目录中执行
$ErrorActionPreference = 'Stop'
$root = 'E:\豆包\doubao work\编译root模块环境'
$jdk = "$root\jdk\jdk-17.0.21.1+2"
$bt = "$root\bt\android-14"
$androidJar = "$root\plat\android-36\android.jar"
$xposedJar = "$root\api-82.jar"

$env:JAVA_HOME = $jdk
$env:PATH = "$jdk\bin;$env:PATH"

$src = "$root\src"
$build = "$root\build"
$outDir = "$root\out"
$stage = Join-Path $env:TEMP 'noswipe_build'

Remove-Item -Recurse -Force $build, $stage -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path "$build\classes", "$build\dex", $outDir, $stage | Out-Null

# 1) 编译
$javaFiles = Get-ChildItem -Recurse -Path "$src\java" -Filter *.java | ForEach-Object { $_.FullName }
& "$jdk\bin\javac.exe" --release 8 -encoding UTF-8 -nowarn -d "$build\classes" -classpath "$androidJar;$xposedJar" $javaFiles
if ($LASTEXITCODE -ne 0) { throw 'javac 失败' }
Write-Host 'javac ok'

# 2) dex
& "$bt\d8.bat" --release --min-api 29 --lib $androidJar --classpath $xposedJar --output "$build\dex" (Get-ChildItem -Recurse "$build\classes" -Filter *.class | ForEach-Object { $_.FullName })
if ($LASTEXITCODE -ne 0) { throw 'd8 失败' }
if (-not (Test-Path "$build\dex\classes.dex")) { throw 'd8 未生成 classes.dex' }
Write-Host 'd8 ok'

# 3) 暂存到 ASCII 目录
Copy-Item "$src\AndroidManifest.xml" "$stage\AndroidManifest.xml" -Force
Copy-Item "$src\res" "$stage\res" -Recurse -Force
Copy-Item "$androidJar" "$stage\android.jar" -Force
Copy-Item "$build\dex\classes.dex" "$stage\classes.dex" -Force
New-Item -ItemType Directory -Force -Path "$stage\assets" | Out-Null
Copy-Item "$src\assets\xposed_init" "$stage\assets\xposed_init" -Force

# 4) 打包资源 + manifest
$unsigned = "$stage\unsigned.apk"
Remove-Item $unsigned -ErrorAction SilentlyContinue
& "$bt\aapt.exe" package -f -M "$stage\AndroidManifest.xml" -S "$stage\res" -I "$stage\android.jar" -F $unsigned
if ($LASTEXITCODE -ne 0) { throw 'aapt package 失败' }

# 5) 塞入 dex 与 assets
Push-Location $stage
& "$bt\aapt.exe" add $unsigned classes.dex
Pop-Location

Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::Open($unsigned, 'Update')
$zip.Entries | Where-Object { $_.FullName -like '*xposed_init' } | ForEach-Object { $_.Delete() }
[System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, "$stage\assets\xposed_init", 'assets/xposed_init') | Out-Null
$zip.Dispose()

# 6) 签名
$ks = "$root\doubao.keystore"
if (-not (Test-Path $ks)) {
    & "$jdk\bin\keytool.exe" -genkeypair -keystore $ks -alias doubao -storepass doubao123 -keypass doubao123 -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Doubao, OU=Mod, O=Doubao, L=Fuzhou, S=Fujian, C=CN" | Out-Null
}

$aligned = "$stage\aligned.apk"
& "$bt\zipalign.exe" -f 4 $unsigned $aligned
if ($LASTEXITCODE -ne 0) { throw 'zipalign 失败' }

$final = "$outDir\NoSwipe.apk"
Remove-Item $final -ErrorAction SilentlyContinue
& "$bt\apksigner.bat" sign --ks $ks --ks-pass pass:doubao123 --key-pass pass:doubao123 --ks-key-alias doubao --out $final $aligned
if ($LASTEXITCODE -ne 0) { throw 'apksigner 失败' }

& "$bt\apksigner.bat" verify --print-certs $final | Select-Object -First 2
Write-Host "构建完成: $final"
Write-Host ("大小: {0:N0} 字节" -f (Get-Item $final).Length)