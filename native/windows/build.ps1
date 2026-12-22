$ErrorActionPreference = 'Stop'
$jdk = Split-Path (Split-Path (Get-Command javac.exe).Source)
$include = Join-Path $jdk 'include'
$jawt = Join-Path $jdk 'lib\jawt.lib'
$source = Join-Path $PSScriptRoot 'caption.c'
$output = Join-Path $PSScriptRoot 'ledger-caption-x64.dll'
if ((gcc -dumpmachine) -notlike 'x86_64-*mingw*') {
    throw 'This component requires MinGW-w64 for x64 Windows.'
}
gcc -std=c11 -Wall -Wextra -Os -s -shared -static-libgcc -I $include -I "$include\win32" $source $jawt -ldwmapi -o $output
if ($LASTEXITCODE -ne 0) { throw 'Unable to build the Windows caption library.' }
