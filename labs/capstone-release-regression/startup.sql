INCLUDE PERFETTO MODULE android.startup.startups;

WITH snapshot AS (
    SELECT slice.ts, slice.dur, slice.track_id, thread.utid, thread.upid, thread.tid
    FROM slice
    JOIN thread_track ON thread_track.id = slice.track_id
    JOIN thread USING (utid)
    WHERE slice.name = 'Feed.release/snapshot' AND slice.dur > 0
),
decode AS (
    SELECT slice.dur FROM slice JOIN snapshot USING (track_id)
    WHERE slice.name = 'Feed.release/decode'
      AND slice.ts >= snapshot.ts AND slice.ts + slice.dur <= snapshot.ts + snapshot.dur
),
thread_overlap AS (
    SELECT state, MIN(snapshot.ts + snapshot.dur, thread_state.ts + thread_state.dur)
                    - MAX(snapshot.ts, thread_state.ts) AS elapsed_ns
    FROM thread_state JOIN snapshot USING (utid)
    WHERE thread_state.dur > 0 AND thread_state.ts < snapshot.ts + snapshot.dur
      AND thread_state.ts + thread_state.dur > snapshot.ts
)
SELECT 'startup' AS metric, startup_type AS dimension, ROUND(dur / 1e6, 3) AS value
FROM android_startups WHERE package = 'dev.learninglab.performance'
UNION ALL
SELECT 'snapshot_ms', 'thread:' || tid, ROUND(dur / 1e6, 3) FROM snapshot
UNION ALL
SELECT 'decode_count', 'snapshot', COUNT(*) FROM decode
UNION ALL
SELECT 'decode_ms', 'snapshot', ROUND(SUM(dur) / 1e6, 3) FROM decode
UNION ALL
SELECT 'state_ms', state, ROUND(SUM(elapsed_ns) / 1e6, 3) FROM thread_overlap GROUP BY state
UNION ALL
SELECT 'app_frames', 'snapshot_upid', COUNT(*) FROM actual_frame_timeline_slice JOIN snapshot USING (upid)
WHERE actual_frame_timeline_slice.dur > 0 AND actual_frame_timeline_slice.ts >= snapshot.ts + snapshot.dur;
