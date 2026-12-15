$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
& "$env:ANDROID_NDK_HOME/ndk-build.cmd" -j4 APP_SUPPORT_FLEXIBLE_PAGE_SIZES=true NDK_LIBS_OUT=hevlibs
if($LASTEXITCODE -ne 0){throw "Tunnel build failed"}
$cc=Join-Path $env:ANDROID_NDK_HOME 'toolchains/llvm/prebuilt/windows-x86_64/bin/clang.exe'
$targets=@{'arm64-v8a'='aarch64';'armeabi-v7a'='armv7a';'x86'='i686';'x86_64'='x86_64'}
$files=(Get-ChildItem native/byedpi/*.c -Exclude win_service.c).FullName
foreach($abi in $targets.Keys){
 $target=$targets[$abi]+'-linux-android'
 if($abi -eq 'armeabi-v7a'){$target+='eabi'}
 $target+='26'
 New-Item -ItemType Directory -Force "lib/$abi" | Out-Null
 Copy-Item "hevlibs/$abi/libhev-socks5-tunnel.so" "lib/$abi/"
 & $cc "--target=$target" -shared -fPIC -O2 -std=c99 -D_XOPEN_SOURCE=500 -DANDROID_APP -Inative/byedpi -fvisibility=hidden -fstack-protector-strong -D_FORTIFY_SOURCE=2 '-Wl,-z,max-page-size=16384,-z,relro,-z,now,--no-undefined' -s @files native/bridge.c native/utils.c -llog -o "lib/$abi/libbyedpi.so"
 if($LASTEXITCODE -ne 0){throw "Native build failed for $abi"}
}
