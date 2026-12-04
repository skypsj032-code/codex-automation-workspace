# Screen-wake synthetic controls

These are proposed controls for the capture and dropout analyzer, not measured device results. The tone is 997 Hz and sequence markers are spaced 100 ms apart.

| Control | Synthetic input | Expected finding |
| --- | --- | --- |
| Capture clock discontinuity | Shift packet timestamps by 40 ms from one boundary, without removing PCM samples. | Timestamp discontinuity; no PCM dropout. This needs packet timestamps in addition to the WAV. |
| Playback audio dropout | Hold the capture clock steady; gate a 50 ms carrier-only interval in one slot while keeping the marker schedule unchanged. Repeat at 39 and 41 ms to bracket the 40 ms threshold, using sample counts. | 50 ms should be detected. Document windowing tolerance for the boundary trials; do not classify missing markers alone as a dropout. |
| Playback restart | At a synthetic screen-resume event, splice in the start of the fixture while PCM capture stays continuous. | Slot sequence jumps back; confirm against playback position. A phase change alone cannot prove a restart. |

Keep capture-clock, PCM amplitude, and playback-sequence findings separate. If required evidence is unavailable, report the cause as inconclusive.
