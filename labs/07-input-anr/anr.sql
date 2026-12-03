SELECT slice.name, process.pid, thread.tid, round(slice.dur / 1e6, 3) AS wall_ms,
       thread_state.state,
       round(sum(min(slice.ts + slice.dur, thread_state.ts + thread_state.dur)
                 - max(slice.ts, thread_state.ts)) / 1e6, 3) AS overlap_ms
FROM slice
JOIN thread_track ON thread_track.id = slice.track_id
JOIN thread USING (utid)
JOIN process USING (upid)
JOIN thread_state ON thread_state.utid = thread.utid
    AND thread_state.ts < slice.ts + slice.dur
    AND thread_state.ts + thread_state.dur > slice.ts
WHERE slice.name GLOB 'FeedAnr/*' AND slice.dur > 0
GROUP BY slice.id, slice.name, process.pid, thread.tid, slice.dur, thread_state.state
ORDER BY slice.ts, overlap_ms DESC;
