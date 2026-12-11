param([switch]$LAN)
$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot
if ($LAN) { $env:HOST = '0.0.0.0' } else { $env:HOST = '127.0.0.1' }
$env:PORT = '8787'
Write-Host 'Ledgerly local test server. Press Ctrl+C to stop.'
Write-Host 'Browser: http://127.0.0.1:8787'
if ($LAN) { Write-Host 'For a phone on the same Wi-Fi, connect to http://YOUR-COMPUTER-LAN-IP:8787. Use only demo data over local HTTP.' }
node server/index.mjs
