WITH render AS (
    SELECT slice.name, slice.ts, slice.dur, thread.upid, thread.utid
    FROM slice
    JOIN thread_track ON thread_track.id = slice.track_id
    JOIN thread USING (utid)
    WHERE slice.name GLOB 'GpuLab/*' AND slice.dur > 0
),
window AS (
    SELECT upid, MIN(ts) AS start_ts, MAX(ts + dur) AS end_ts FROM render GROUP BY upid
),
render_threads AS (SELECT DISTINCT utid FROM render),
egl_swaps AS (
    SELECT slice.ts, slice.ts - LAG(slice.ts) OVER (PARTITION BY utid ORDER BY slice.ts) AS interval_ns
    FROM slice JOIN thread_track ON thread_track.id = slice.track_id
    JOIN render_threads USING (utid)
    WHERE slice.name = 'eglSwapBuffers' AND slice.dur > 0
)
SELECT 'slice_count' AS metric, name AS dimension, COUNT(*) AS value FROM render GROUP BY name
UNION ALL
SELECT 'surface_frame_count', layer_name, COUNT(*)
FROM actual_frame_timeline_slice JOIN window USING (upid)
WHERE dur > 0 AND ts BETWEEN start_ts AND end_ts GROUP BY layer_name
UNION ALL
SELECT 'swap_count', 'GL thread', COUNT(*) FROM egl_swaps
UNION ALL
SELECT 'swap_interval_p95_ms', 'GL thread',
       ROUND(PERCENTILE(interval_ns, 95) / 1e6, 3)
FROM egl_swaps WHERE interval_ns IS NOT NULL
UNION ALL
SELECT 'gpu_render_stage_count', 'trace_total', COUNT(*) FROM gpu_slice;
