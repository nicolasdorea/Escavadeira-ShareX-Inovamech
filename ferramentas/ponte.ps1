# Ponte serial -> rede SEM instalar nada (PowerShell do Windows). Roda no PC onde o ESP32 esta no USB.
# Liga PARA o PC que vai ler (conexao de saida: nao precisa de administrador nem de regra de firewall aqui).
# Uso (no cmd, na pasta do arquivo):
#   powershell -ExecutionPolicy Bypass -File ponte.ps1
#   powershell -ExecutionPolicy Bypass -File ponte.ps1 -Com COM5
param([string]$Ip = '26.237.233.79', [int]$Porta = 5000, [string]$Com = '')

if (-not $Com) {
  $dev = Get-CimInstance Win32_PnPEntity | Where-Object { $_.Name -match 'CP210|CH340|CH910|USB-SERIAL|USB Serial' -and $_.Name -match '\(COM\d+\)' } | Select-Object -First 1
  if ($dev) { $Com = [regex]::Match($dev.Name, 'COM\d+').Value }
  else {
    Write-Host ('Portas: ' + ([System.IO.Ports.SerialPort]::GetPortNames() -join ', '))
    Write-Host 'Nao achei o ESP32. Rode de novo com -Com COMx'; exit 1
  }
}
$sp = New-Object System.IO.Ports.SerialPort $Com, 115200
$sp.DtrEnable = $false; $sp.RtsEnable = $false      # abrir a porta nao reinicia o ESP32
$sp.Open()
Write-Host "Serial $Com aberta. Ligando em ${Ip}:$Porta ... (Ctrl+C para sair)"

while ($true) {
  try {
    $c = New-Object System.Net.Sockets.TcpClient; $c.Connect($Ip, $Porta); $ns = $c.GetStream()
    Write-Host 'Conectado.'
    while ($true) {
      if ($sp.BytesToRead -gt 0) {
        $b = New-Object byte[] $sp.BytesToRead; $n = $sp.Read($b, 0, $b.Length)
        $ns.Write($b, 0, $n); [Console]::Write([Text.Encoding]::UTF8.GetString($b, 0, $n))
      }
      if ($c.Client.Poll(0, [System.Net.Sockets.SelectMode]::SelectRead)) {
        if ($c.Client.Available -eq 0) { break }        # o outro lado fechou
        $b = New-Object byte[] 1024; $n = $ns.Read($b, 0, 1024); $sp.Write($b, 0, $n)
      }
      Start-Sleep -Milliseconds 10
    }
  } catch { Write-Host ('Sem conexao: ' + $_.Exception.Message) }
  try { $c.Close() } catch {}
  Write-Host 'Tentando de novo em 3 s...'; Start-Sleep -Seconds 3
}
