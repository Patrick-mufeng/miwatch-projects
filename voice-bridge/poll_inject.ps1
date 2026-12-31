Add-Type -TypeDefinition @"
using System;
using System.Runtime.InteropServices;
using System.Text;
public class FW {
  [DllImport("user32.dll")] public static extern IntPtr GetForegroundWindow();
  [DllImport("user32.dll")] public static extern int GetWindowText(IntPtr h, StringBuilder s, int n);
}
"@
$out = "D:\work_file\android-projects\voice-bridge\inject_result.txt"
"=== poll start $(Get-Date -Format HH:mm:ss) ===" | Out-File $out -Encoding utf8

$deadline = (Get-Date).AddSeconds(300)
$ok = $false
while ((Get-Date) -lt $deadline) {
  $sb = New-Object System.Text.StringBuilder 256
  [FW]::GetWindowText([FW]::GetForegroundWindow(), $sb, 256) | Out-Null
  if ($sb.ToString() -like "*记事本*") { $ok = $true; break }
  Start-Sleep -Milliseconds 500
}

if ($ok) {
  "notepad focused -> running inject test" | Out-File $out -Append -Encoding utf8
  Set-Clipboard -Value 'M0-SENTINEL-12345'
  & D:\work_file\android-projects\voice-bridge\.venv\Scripts\python.exe D:\work_file\android-projects\voice-bridge\app\voice_ime.py --once --wav D:\work_file\android-projects\voice-bridge\watch_test.wav --engine doubao_api --no-ui --no-tray --verbose | Out-Null
  Get-Content D:\work_file\android-projects\voice-bridge\app\logs\voice_ime-2026-12-30.log -Encoding UTF8 | Select-String "inject" | Select-Object -Last 5 | ForEach-Object { $_.Line } | Out-File $out -Append -Encoding utf8
  "--- clipboard ---" | Out-File $out -Append -Encoding utf8
  Get-Clipboard | Out-File $out -Append -Encoding utf8
  Add-Type -AssemblyName System.Windows.Forms,System.Drawing
  $b = New-Object System.Drawing.Bitmap([System.Windows.Forms.Screen]::PrimaryScreen.Bounds.Width, [System.Windows.Forms.Screen]::PrimaryScreen.Bounds.Height)
  $g = [System.Drawing.Graphics]::FromImage($b)
  $g.CopyFromScreen(0,0,0,0,$b.Size)
  $b.Save('D:\work_file\android-projects\miwatch-voice\notepad_shot3.png')
  "shot saved" | Out-File $out -Append -Encoding utf8
} else {
  "TIMEOUT: notepad never became foreground in 90s" | Out-File $out -Append -Encoding utf8
}
