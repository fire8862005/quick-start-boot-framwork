@echo off
setlocal

REM 这里直接使用 PowerShell 发 HTTP 请求，方便把 JSON 响应完整打印出来。
REM 对于 Spring Integration sample，会先显式启动生命周期，再发送消息。

powershell -NoProfile -ExecutionPolicy Bypass -Command ^
  "$ErrorActionPreference='Stop';" ^
  "$samples=@(" ^
  "  @{Name='pv3'; Port=18081; NeedStart=$false}," ^
  "  @{Name='pv5'; Port=18082; NeedStart=$false}," ^
  "  @{Name='siv3'; Port=18083; NeedStart=$true}," ^
  "  @{Name='siv5'; Port=18084; NeedStart=$true}" ^
  ");" ^
  "foreach($sample in $samples){" ^
  "  $base='http://localhost:' + $sample.Port + '/sample';" ^
  "  Write-Host ('==== ' + $sample.Name + ' summary ====');" ^
  "  Invoke-RestMethod ($base + '/summary') | ConvertTo-Json -Depth 8;" ^
  "  if($sample.NeedStart){" ^
  "    Write-Host ('==== ' + $sample.Name + ' lifecycle start ====');" ^
  "    Invoke-RestMethod -Method Post ($base + '/lifecycle/start') | ConvertTo-Json -Depth 8;" ^
  "  }" ^
  "  Write-Host ('==== ' + $sample.Name + ' protocol send ====');" ^
  "  Invoke-RestMethod -Method Post ($base + '/protocol/send?deviceId=demo-' + $sample.Name + '&body=hello-' + $sample.Name) | ConvertTo-Json -Depth 8;" ^
  "  Start-Sleep -Milliseconds 800;" ^
  "  Write-Host ('==== ' + $sample.Name + ' received ====');" ^
  "  Invoke-RestMethod ($base + '/received') | ConvertTo-Json -Depth 8;" ^
  "  Write-Host ('==== ' + $sample.Name + ' failures ====');" ^
  "  Invoke-RestMethod ($base + '/failures') | ConvertTo-Json -Depth 8;" ^
  "}"
