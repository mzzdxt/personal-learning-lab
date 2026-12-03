WITH app_frames AS (
    SELECT actual.id, actual.ts, actual.dur, actual.jank_type, actual.display_frame_token,
           actual.surface_frame_token, actual.upid
    FROM actual_frame_timeline_slice actual
    JOIN process USING (upid)
    WHERE process.name = 'dev.learninglab.performance' AND actual.dur > 0
)
SELECT app_frames.id, app_frames.surface_frame_token, app_frames.display_frame_token,
       app_frames.jank_type, round(app_frames.dur / 1e6, 3) AS actual_ms,
       round((app_frames.ts + app_frames.dur - expected.ts - expected.dur) / 1e6, 3) AS overrun_ms
FROM app_frames
LEFT JOIN expected_frame_timeline_slice expected
    ON expected.upid = app_frames.upid AND expected.surface_frame_token = app_frames.surface_frame_token
    AND expected.dur > 0
ORDER BY app_frames.ts;
