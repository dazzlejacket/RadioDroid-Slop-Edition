$ErrorActionPreference = 'Stop'
$root = 'C:\Users\grego\Documents\Codex Projects\RadioDroid\radiodroid-modern'
$files = @(
  'app\src\main\java\net\programmierecke\radiodroid2\station\live\metadata\discovery\MetadataSourceTier.java',
  'app\src\main\java\net\programmierecke\radiodroid2\station\live\metadata\discovery\MetadataIdentityProof.java',
  'app\src\main\java\net\programmierecke\radiodroid2\station\live\metadata\discovery\StationFacts.java',
  'app\src\main\java\net\programmierecke\radiodroid2\station\live\metadata\discovery\SourceCandidate.java',
  'app\src\main\java\net\programmierecke\radiodroid2\station\live\metadata\discovery\SourceTimeResolver.java',
  'app\src\main\java\net\programmierecke\radiodroid2\station\live\metadata\discovery\DiscoveredSong.java',
  'app\src\main\java\net\programmierecke\radiodroid2\station\live\metadata\discovery\GenericSongParser.java',
  'app\src\main\java\net\programmierecke\radiodroid2\station\live\metadata\discovery\SiteLinkExtractor.java',
  'app\src\main\java\net\programmierecke\radiodroid2\station\live\metadata\discovery\MetadataSourceResolver.java',
  'app\src\main\java\net\programmierecke\radiodroid2\station\live\metadata\discovery\ThirdPartyProvider.java',
  'app\src\main\java\net\programmierecke\radiodroid2\station\live\metadata\discovery\ThirdPartyProviderRegistry.java',
  'app\src\main\java\net\programmierecke\radiodroid2\station\live\metadata\discovery\StationSlugMatcher.java',
  'app\src\main\java\net\programmierecke\radiodroid2\station\live\metadata\discovery\SourceBinding.java',
  'app\src\main\java\net\programmierecke\radiodroid2\station\live\metadata\discovery\SourceBindingStore.java',
  'app\src\main\java\net\programmierecke\radiodroid2\station\live\metadata\discovery\DiscoveryTrack.java',
  'app\src\main\java\net\programmierecke\radiodroid2\station\live\metadata\discovery\MetadataDiscovery.java',
  'app\src\main\java\net\programmierecke\radiodroid2\service\PlayerService.java'
)
foreach ($relative in $files) {
  $path = Join-Path $root $relative
  if (-not (Test-Path $path)) { Write-Output "MISSING $relative"; continue }
  $bytes = [System.IO.File]::ReadAllBytes($path)
  $offset = 0
  if ($bytes.Length -ge 3 -and $bytes[0] -eq 0xEF -and $bytes[1] -eq 0xBB -and $bytes[2] -eq 0xBF) { $offset = 3 }
  $text = [System.Text.Encoding]::UTF8.GetString($bytes, $offset, $bytes.Length - $offset)
  $text = $text -replace "`r`n", "`n"
  $text = $text -replace "`n", "`r`n"
  $out = New-Object byte[] $text.Length
  $bytesOut = [System.Text.Encoding]::UTF8.GetBytes($text)
  [System.IO.File]::WriteAllBytes($path, $bytesOut)
  $b = [System.IO.File]::ReadAllBytes($path)
  $bom = if ($b.Length -ge 3 -and $b[0] -eq 0xEF -and $b[1] -eq 0xBB -and $b[2] -eq 0xBF) { 'BOM' } else { 'no-bom' }
  $crlf = 0; $lf = 0
  for ($i = 0; $i -lt $b.Length; $i++) { if ($b[$i] -eq 10) { $lf++; if ($i -gt 0 -and $b[$i-1] -eq 13) { $crlf++ } } }
  Write-Output ("{0,-28} {1} LF={2} CRLF={3}" -f (Split-Path $relative -Leaf), $bom, $lf, $crlf)
}
