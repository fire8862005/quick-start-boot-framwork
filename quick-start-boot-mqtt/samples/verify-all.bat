@echo off
setlocal

REM 这里直接使用 PowerShell 发 HTTP 请求，方便把 JSON 响应完整打印出来。
REM v3 / v5 sample 均使用版本专属 Paho RawClient，不再包含 Spring Integration 生命周期入口。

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
  "  Start-Sleep -Milliseconds 800;" ^
  "  Write-Host ('==== ' + $sample.Name + ' received ====');" ^
  "  Invoke-RestMethod ($base + '/received') | ConvertTo-Json -Depth 8;" ^
  "  Write-Host ('==== ' + $sample.Name + ' failures ====');" ^
  "  Invoke-RestMethod ($base + '/failures') | ConvertTo-Json -Depth 8;" ^
  "}"
