WITH application AS (
    SELECT DISTINCT t.upid
    FROM slice s
    JOIN thread_track tt ON tt.id = s.track_id
    JOIN thread t USING (utid)
    WHERE s.name GLOB 'RenderLab/onDraw*'
), animation AS (
    SELECT ts, ts + dur AS end_ts
    FROM slice WHERE name = 'RenderLab/animate' AND dur > 0
), app_frames AS (
    SELECT a.*
    FROM actual_frame_timeline_slice a
    JOIN application USING (upid)
    JOIN animation ON a.ts >= animation.ts AND a.ts < animation.end_ts
    WHERE a.dur > 0
), display_frames AS (
    SELECT a.display_frame_token, a.jank_type, a.ts, a.dur
    FROM actual_frame_timeline_slice a
    JOIN process p ON p.upid = a.upid
    WHERE p.name IN ('surfaceflinger', '/system/bin/surfaceflinger') AND a.dur > 0
)
SELECT a.id, a.surface_frame_token, a.display_frame_token,
       a.jank_type AS app_jank, d.jank_type AS sf_jank,
       round((a.ts + a.dur - e.ts - e.dur) / 1e6, 3) AS app_deadline_delta_ms,
       round(d.dur / 1e6, 3) AS sf_actual_ms
FROM app_frames a
LEFT JOIN expected_frame_timeline_slice e
    ON e.upid = a.upid AND e.surface_frame_token = a.surface_frame_token
LEFT JOIN display_frames d ON d.display_frame_token = a.display_frame_token
ORDER BY a.ts;
