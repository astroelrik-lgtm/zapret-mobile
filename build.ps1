param([switch]$JavaOnly)
$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
if(!(Test-Path "$env:ANDROID_NDK_HOME\ndk-build.cmd")){throw 'Set ANDROID_NDK_HOME to NDK r27c'}
if(!$JavaOnly){ & ./native.ps1 }
foreach($abi in 'arm64-v8a','armeabi-v7a','x86','x86_64'){
 foreach($lib in 'libbyedpi.so','libhev-socks5-tunnel.so'){
  if(!(Test-Path "lib/$abi/$lib")){throw "Missing $lib for $abi. Run a full build."}
 }
}
$jdk=$env:JAVA_HOME
$bt=$env:BUILD_TOOLS
$api=$env:ANDROID_JAR
function Invoke-BuildStep($exe){ & $exe @args
 if($LASTEXITCODE -ne 0){throw "$exe failed"} }
$out=Join-Path 'out' ([guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Force "$out/classes","$out/dex" | Out-Null
Invoke-BuildStep "$bt\aapt.exe" package -f -M AndroidManifest.xml -S res -A assets -I $api -F raw.apk
$files=(Get-ChildItem src/*.java).FullName
Invoke-BuildStep "$jdk\bin\javac.exe" -encoding UTF-8 -source 8 -target 8 -bootclasspath "$api;$bt\core-lambda-stubs.jar" -d "$out/classes" @files
Invoke-BuildStep "$jdk\bin\jar.exe" cf code.jar -C "$out/classes" .
Invoke-BuildStep "$jdk\bin\java.exe" -cp "$bt\lib\d8.jar" com.android.tools.r8.D8 --min-api 26 --lib $api --output "$out/dex" code.jar
Invoke-BuildStep "$jdk\bin\jar.exe" uf raw.apk -C "$out/dex" classes.dex lib
Invoke-BuildStep "$bt\zipalign.exe" -f 4 raw.apk aligned.apk
if(!(Test-Path mobile.p12)){
 $env:ZPASS=[Guid]::NewGuid().ToString('N')
 Set-Content signing.txt $env:ZPASS -Encoding ascii
 Invoke-BuildStep "$jdk\bin\keytool.exe" -genkeypair -keystore mobile.p12 -alias mobile -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Zapret Mobile Local" "-storepass:env" ZPASS
}else{$env:ZPASS=Get-Content signing.txt}
try { Invoke-BuildStep "$jdk\bin\java.exe" -jar "$bt\lib\apksigner.jar" sign --ks mobile.p12 --ks-pass env:ZPASS --out Zapret-Mobile.apk aligned.apk } finally { Remove-Item Env:ZPASS -ErrorAction SilentlyContinue }
Invoke-BuildStep "$jdk\bin\java.exe" -jar "$bt\lib\apksigner.jar" verify --verbose Zapret-Mobile.apk
Invoke-BuildStep "$bt\aapt.exe" dump badging Zapret-Mobile.apk


