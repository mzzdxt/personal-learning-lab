WITH markers AS (
  SELECT slice.id, slice.ts, slice.dur, slice.name, thread.utid, thread.tid, process.pid
  FROM slice
  JOIN thread_track ON thread_track.id = slice.track_id
  JOIN thread USING (utid)
  JOIN process USING (upid)
  WHERE slice.name GLOB 'FeedProbe/*' AND slice.dur > 0
), ranked_states AS (
  SELECT markers.id, thread_state.state,
         min(markers.ts + markers.dur, thread_state.ts + thread_state.dur)
         - max(markers.ts, thread_state.ts) AS overlap_ns
  FROM markers
  JOIN thread_state ON markers.utid = thread_state.utid
    AND thread_state.ts < markers.ts + markers.dur
    AND thread_state.ts + thread_state.dur > markers.ts
)
SELECT markers.name, markers.id, markers.pid, markers.tid, round(markers.dur / 1e6, 2) AS wall_ms,
       state, round(sum(overlap_ns) / 1e6, 2) AS thread_state_ms
FROM markers
JOIN ranked_states USING (id)
GROUP BY markers.name, markers.id, markers.pid, markers.tid, markers.dur, state
ORDER BY markers.id, thread_state_ms DESC;
