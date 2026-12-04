# Screen-wake synthetic controls

These are proposed controls for the capture and dropout analyzer, not measured device results. The tone is 997 Hz and sequence markers are spaced 100 ms apart.

| Control | Synthetic input | Expected finding |
| --- | --- | --- |
| Capture clock discontinuity | Shift packet timestamps by 40 ms from one boundary, without removing PCM samples. | Timestamp discontinuity; no PCM dropout. This needs packet timestamps in addition to the WAV. |
| Playback audio dropout | Hold the capture clock steady; gate a 50 ms carrier-only interval in one slot while keeping the marker schedule unchanged. Repeat at 39 and 41 ms to bracket the 40 ms threshold, using sample counts. | 50 ms should be detected. Document windowing tolerance for the boundary trials; do not classify missing markers alone as a dropout. |
| Playback restart | At a synthetic screen-resume event, splice in the start of the fixture while PCM capture stays continuous. | Slot sequence jumps back; confirm against playback position. A phase change alone cannot prove a restart. |

Keep capture-clock, PCM amplitude, and playback-sequence findings separate. If required evidence is unavailable, report the cause as inconclusive.

## Verified fixed-grid limitation

With 16 synthetic slots and a 50 ms change at the start of slot 8, replacing samples with silence preserved IDs 0–15. Inserting or deleting samples made a continuous scan inconclusive because subsequent marker windows were out of phase. Starting a new scan at an independently known clean boundary recovered IDs 8–15 after insertion and 9–15 after deletion. These are synthetic checks, not device observations.

On a real capture, report packet timing, audible PCM loss, and playback sequence as separate observations. If the capture timeline is interrupted, compare independently aligned clean windows before and after it and corroborate with playback position. If alignment cannot be established, report the sequence as inconclusive rather than concluding that playback restarted or stayed continuous.
