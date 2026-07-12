@echo off
setlocal

REM Use PowerShell to call both sample APIs and print complete JSON responses.

powershell -NoProfile -ExecutionPolicy Bypass -Command ^
  "$ErrorActionPreference='Stop';" ^
  "$samples=@(" ^
  "  @{Name='v3'; Port=18081}," ^
  "  @{Name='v5'; Port=18082}" ^
  ");" ^
  "foreach($sample in $samples){" ^
  "  $base='http://localhost:' + $sample.Port + '/sample';" ^
  "  Write-Host ('==== ' + $sample.Name + ' summary ====');" ^
  "  Invoke-RestMethod ($base + '/summary') | ConvertTo-Json -Depth 8;" ^
  "  Write-Host ('==== ' + $sample.Name + ' protocol send ====');" ^
  "  Invoke-RestMethod -Method Post ($base + '/protocol/send?deviceId=demo-' + $sample.Name + '&body=hello-' + $sample.Name) | ConvertTo-Json -Depth 8;" ^
  "  Write-Host ('==== ' + $sample.Name + ' raw subscribe ====');" ^
  "  Invoke-RestMethod -Method Post ($base + '/raw/subscribe?topic=sample/' + $sample.Name + '/raw&qos=1') | ConvertTo-Json -Depth 8;" ^
  "  Write-Host ('==== ' + $sample.Name + ' raw publish ====');" ^
  "  Invoke-RestMethod -Method Post ($base + '/raw/publish?deviceId=raw-' + $sample.Name + '&body=raw-hello-' + $sample.Name) | ConvertTo-Json -Depth 8;" ^
  "  Start-Sleep -Milliseconds 800;" ^
  "  Write-Host ('==== ' + $sample.Name + ' received ====');" ^
  "  Invoke-RestMethod ($base + '/received') | ConvertTo-Json -Depth 8;" ^
  "  Write-Host ('==== ' + $sample.Name + ' failures ====');" ^
  "  Invoke-RestMethod ($base + '/failures') | ConvertTo-Json -Depth 8;" ^
  "}"

exit /b %errorlevel%
