WITH measure AS (
  SELECT ts, ts + dur AS end_ts
  FROM slice
  WHERE name = 'measureBlock' AND dur > 0
), draws AS (
  SELECT slice.id, slice.ts, slice.dur, thread.utid
  FROM measure
  JOIN slice ON slice.ts >= measure.ts AND slice.ts + slice.dur <= measure.end_ts
  JOIN thread_track ON thread_track.id = slice.track_id
  JOIN thread USING (utid)
  JOIN process USING (upid)
  WHERE process.name = 'dev.learninglab.performance'
    AND thread.name = 'RenderThread'
    AND slice.name GLOB 'DrawFrames *'
    AND slice.dur > 0
), overlaps AS (
  SELECT draws.id, draws.dur, thread_state.state,
         MIN(draws.ts + draws.dur, thread_state.ts + thread_state.dur)
         - MAX(draws.ts, thread_state.ts) AS overlap_ns
  FROM draws
  JOIN thread_state USING (utid)
  WHERE thread_state.dur > 0
    AND thread_state.ts < draws.ts + draws.dur
    AND thread_state.ts + thread_state.dur > draws.ts
), stats AS (
  SELECT id, dur,
         SUM(CASE WHEN state = 'Running' THEN overlap_ns ELSE 0 END) AS running_ns,
         SUM(CASE WHEN state IN ('R', 'R+') THEN overlap_ns ELSE 0 END) AS runnable_ns
  FROM overlaps
  GROUP BY id, dur
)
SELECT COUNT(*) AS frames,
       ROUND(PERCENTILE(dur / 1e6, 95), 2) AS draw_wall_p95_ms,
       ROUND(PERCENTILE(running_ns / 1e6, 95), 2) AS draw_running_p95_ms,
       ROUND(PERCENTILE(runnable_ns / 1e6, 95), 2) AS draw_runnable_p95_ms
FROM stats;
