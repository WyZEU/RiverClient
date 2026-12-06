# River's in-game media reader. Prints the Windows media session (Spotify first) as one
# JSON line every 400 ms, with the playback position in milliseconds worked out from the
# session's last update so synced lyrics line up. Also runs media keys the game asks for
# (a command.txt next to this script: next, prev or playpause). Exits on its own once the
# game is gone.
#
# The game may also run this text as a script block instead of a file (when a PC's policy
# blocks script files), so the folder for command.txt is passed as -Dir.
param([int]$GamePid, [string]$Dir = $PSScriptRoot)
$ErrorActionPreference = "Stop"
try { [Console]::OutputEncoding = [System.Text.Encoding]::UTF8 } catch {}
# A locked-down PC (Constrained Language Mode) can't reach the media session at all.
if ($ExecutionContext.SessionState.LanguageMode -ne 'FullLanguage') {
    Write-Output ("PowerShell is restricted on this PC: " + $ExecutionContext.SessionState.LanguageMode)
    Write-Output '{"error":true,"reason":"restricted"}'
    exit 0
}
try {
    Add-Type -AssemblyName System.Runtime.WindowsRuntime
    $asTask = [System.WindowsRuntimeSystemExtensions].GetMethods() |
        Where-Object {
            $_.Name -eq 'AsTask' -and
            $_.GetParameters().Count -eq 1 -and
            $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1'
        } | Select-Object -First 1
    function Await($op, $t, $ms = 1500) {
        $task = $asTask.MakeGenericMethod($t).Invoke($null, @($op))
        if (-not $task.Wait($ms)) { throw "timed out" }
        $task.Result
    }
    $mgrT = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType=WindowsRuntime]
} catch {
    # No media session API on this Windows (older than 1809, or an N edition without the Media Feature Pack).
    Write-Output ("Could not open the media session: " + $_.Exception.Message)
    Write-Output '{"error":true}'
    exit 0
}
# The first time after a boot Windows can take a while to answer; a slow answer is not "unsupported".
$mgr = $null
for ($try = 0; $try -lt 4 -and -not $mgr; $try++) {
    try { $mgr = Await ($mgrT::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]) 10000 }
    catch { Write-Output ("Waiting for the media session: " + $_.Exception.Message) }
}
if (-not $mgr) { exit 0 }

$commandFile = Join-Path $Dir 'command.txt'
$jamFile = Join-Path $Dir 'jam-command.json'
# The last song details read from each app, for when an app is slow to answer (a browser tab
# that went to sleep): the song stays up rather than blinking out.
$propsCache = @{}
$lastTrack = ''
$chosenApp = ''
# For players that report no timeline: how long this song has been playing, as far as can be seen.
$counted = 0.0
$songLength = 0.0
$lastLoop = [DateTimeOffset]::UtcNow
# Only a change seen while running counts; the song playing at start is trusted as reported.
$trackStartedAt = [DateTimeOffset]::MinValue.AddDays(1)

while ($true) {
    if ($GamePid -gt 0 -and -not (Get-Process -Id $GamePid -ErrorAction SilentlyContinue)) { exit 0 }
    $line = '{"playing":false}'
    try {
        # Whatever is playing, Spotify first and then the app already being read, so an open but
        # paused Spotify does not hide YouTube Music in a browser. With nothing playing, stay on
        # the same app so a pause keeps its song.
        $session = $null
        $sessions = @()
        try { $sessions = @($mgr.GetSessions()) } catch {}
        $playingNow = @($sessions | Where-Object {
            try { $_.GetPlaybackInfo().PlaybackStatus.ToString() -eq 'Playing' } catch { $false }
        })
        $session = $playingNow | Where-Object { [string]$_.SourceAppUserModelId -match 'Spotify' } | Select-Object -First 1
        if (-not $session) { $session = $playingNow | Where-Object { [string]$_.SourceAppUserModelId -eq $chosenApp } | Select-Object -First 1 }
        if (-not $session) { $session = $playingNow | Select-Object -First 1 }
        if (-not $session) { $session = $sessions | Where-Object { [string]$_.SourceAppUserModelId -eq $chosenApp } | Select-Object -First 1 }
        if (-not $session) { $session = $mgr.GetCurrentSession() }
        if ($session) { $chosenApp = [string]$session.SourceAppUserModelId }

        if ($session -and (Test-Path $commandFile)) {
            $command = (Get-Content $commandFile -Raw).Trim()
            Remove-Item $commandFile -Force
            try {
                switch ($command) {
                    'next' { [void](Await ($session.TrySkipNextAsync()) ([bool])) }
                    'prev' { [void](Await ($session.TrySkipPreviousAsync()) ([bool])) }
                    'playpause' { [void](Await ($session.TryTogglePlayPauseAsync()) ([bool])) }
                }
            } catch {}
        }

        if ($session) {
            try {
                $props = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
                $propsCache[$chosenApp] = $props
            } catch {
                $props = $propsCache[$chosenApp]
                if (-not $props) { throw }
            }
            $timeline = $session.GetTimelineProperties()
            $playing = $session.GetPlaybackInfo().PlaybackStatus.ToString() -eq 'Playing'
            $now = [DateTimeOffset]::UtcNow
            if (Test-Path $jamFile) {
                try {
                    $jam = Get-Content $jamFile -Raw | ConvertFrom-Json
                    Remove-Item $jamFile -Force
                    if ($chosenApp -match 'Spotify' -and $jam.title -ceq [string]$props.Title -and $jam.artist -ceq [string]$props.Artist -and
                        [Math]::Abs($now.ToUnixTimeMilliseconds() - [int64]$jam.at) -lt 5000 -and $jam.positionMs -ge 0 -and $jam.positionMs -le 86400000) {
                        $currentPosition = $timeline.Position.TotalMilliseconds
                        if ($playing) { $currentPosition += ($now - $timeline.LastUpdatedTime).TotalMilliseconds }
                        if ([Math]::Abs($currentPosition - [int64]$jam.positionMs) -gt 1500) {
                            [void](Await ($session.TryChangePlaybackPositionAsync(([int64]$jam.positionMs * 10000))) ([bool]))
                        }
                        if ($jam.playing -eq $true -and -not $playing) { [void](Await ($session.TryPlayAsync()) ([bool])) }
                        if ($jam.playing -eq $false -and $playing) { [void](Await ($session.TryPauseAsync()) ([bool])) }
                    }
                } catch {}
            }

            # Spotify does not always update its timeline when the next song starts, so for a
            # moment the old song's position is still reported. A position from before the
            # song changed is ignored and the time since the change is used instead.
            $track = [string]$props.Title + '|' + [string]$props.Artist
            if ($track -ne $lastTrack) {
                if ($lastTrack -ne '') { $trackStartedAt = $now }
                $lastTrack = $track
                $counted = 0.0
                $songLength = 0.0
            }
            # Browsers correct the length by a second or so mid-song; that is still the same song.
            $reportedLength = $timeline.EndTime.TotalMilliseconds
            if ($songLength -le 0 -or [Math]::Abs($reportedLength - $songLength) -gt 3000) { $songLength = $reportedLength }
            if ($playing) { $counted += ($now - $lastLoop).TotalMilliseconds }
            $updated = $timeline.LastUpdatedTime
            if ($timeline.EndTime.TotalMilliseconds -le 0 -and $timeline.Position.TotalMilliseconds -le 0) {
                # Some browser players give a song but no timeline at all.
                $position = $counted
            } elseif ($updated.ToUnixTimeMilliseconds() -gt 0 -and $updated -lt $trackStartedAt.AddMilliseconds(-500)) {
                $position = ($now - $trackStartedAt).TotalMilliseconds
            } else {
                $position = $timeline.Position.TotalMilliseconds
                if ($playing -and $updated.ToUnixTimeMilliseconds() -gt 0) {
                    $position += ($now - $updated).TotalMilliseconds
                }
            }

            $line = [ordered]@{
                playing    = $playing
                title      = [string]$props.Title
                artist     = [string]$props.Artist
                album      = [string]$props.AlbumTitle
                source     = $chosenApp
                positionMs = [int64]$position
                durationMs = [int64]$songLength
            } | ConvertTo-Json -Compress
        }

        # Spotify with "Show desktop overlay when using media keys" off reports nothing to Windows,
        # but its window title still says "Artist - Song" while it plays. There is no position to
        # read, so the time is counted from when the song was first seen.
        if (-not $session -or [string]::IsNullOrWhiteSpace([string]$props.Title)) {
            $window = Get-Process Spotify -ErrorAction SilentlyContinue | Where-Object { $_.MainWindowTitle -match ' - ' } | Select-Object -First 1
            if ($window) {
                $parts = $window.MainWindowTitle -split ' - ', 2
                $now = [DateTimeOffset]::UtcNow
                $track = $parts[1] + '|' + $parts[0]
                if ($track -ne $lastTrack) {
                    $lastTrack = $track
                    $counted = 0.0
                }
                $counted += ($now - $lastLoop).TotalMilliseconds
                $line = [ordered]@{
                    playing    = $true
                    title      = $parts[1]
                    artist     = $parts[0]
                    album      = ''
                    positionMs = [int64]$counted
                    durationMs = [int64]0
                } | ConvertTo-Json -Compress
            }
        }
    } catch {}
    $lastLoop = [DateTimeOffset]::UtcNow
    [Console]::Out.WriteLine($line)
    [Console]::Out.Flush()
    Start-Sleep -Milliseconds 400
}
