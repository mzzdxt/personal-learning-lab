WITH markers AS (
  SELECT slice.id, slice.ts, slice.dur, slice.name, thread.utid, thread.tid, process.pid
  FROM slice
  JOIN thread_track ON thread_track.id = slice.track_id
  JOIN thread USING (utid)
  JOIN process USING (upid)
  WHERE slice.name GLOB 'ArtLab/prepare' AND slice.dur > 0
)
SELECT markers.name, markers.pid, markers.tid, round(markers.dur / 1e6, 2) AS wall_ms,
       thread_state.state,
       round(sum(min(markers.ts + markers.dur, thread_state.ts + thread_state.dur)
                 - max(markers.ts, thread_state.ts)) / 1e6, 2) AS overlap_ms
FROM markers
JOIN thread_state ON markers.utid = thread_state.utid
    AND thread_state.ts < markers.ts + markers.dur
    AND thread_state.ts + thread_state.dur > markers.ts
GROUP BY markers.id, markers.name, markers.pid, markers.tid, markers.dur, thread_state.state
ORDER BY markers.id, overlap_ms DESC;
