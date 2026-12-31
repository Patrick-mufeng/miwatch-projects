Add-Type -TypeDefinition @"
using System;
using System.Runtime.InteropServices;
using System.Text;
public class FW {
  [DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr h);
  [DllImport("user32.dll")] public static extern bool ShowWindow(IntPtr h, int cmd);
  [DllImport("user32.dll")] public static extern bool BringWindowToTop(IntPtr h);
  [DllImport("user32.dll")] public static extern IntPtr GetForegroundWindow();
  [DllImport("user32.dll")] public static extern uint GetWindowThreadProcessId(IntPtr h, IntPtr pid);
  [DllImport("user32.dll")] public static extern bool AttachThreadInput(uint a, uint b, bool attach);
  [DllImport("kernel32.dll")] public static extern uint GetCurrentThreadId();
  [DllImport("user32.dll")] public static extern int GetWindowText(IntPtr h, StringBuilder s, int n);
}
"@
$p = Get-Process notepad -ErrorAction SilentlyContinue | Where-Object { $_.MainWindowHandle -ne 0 } | Select-Object -First 1
if (-not $p) { Write-Output "FOCUS_NO_NOTEPAD"; exit 0 }
$h = $p.MainWindowHandle
[FW]::ShowWindow($h, 9) | Out-Null
Start-Sleep -Milliseconds 200
# AttachThreadInput trick: borrow the foreground thread's input queue so the
# foreground-lock does not reject our SetForegroundWindow.
$fg = [FW]::GetForegroundWindow()
$fgThread = [FW]::GetWindowThreadProcessId($fg, [IntPtr]::Zero)
$myThread = [FW]::GetCurrentThreadId()
[FW]::AttachThreadInput($myThread, $fgThread, $true) | Out-Null
[FW]::BringWindowToTop($h) | Out-Null
[FW]::SetForegroundWindow($h) | Out-Null
[FW]::AttachThreadInput($myThread, $fgThread, $false) | Out-Null
Start-Sleep -Milliseconds 400
$sb = New-Object System.Text.StringBuilder 256
[FW]::GetWindowText([FW]::GetForegroundWindow(), $sb, 256) | Out-Null
$title = $sb.ToString()
if ($title -like "*记事本*") { Write-Output "FOCUS_OK" } else { Write-Output "FOCUS_BAD" }
Set-Clipboard -Value 'M0-SENTINEL-12345'
