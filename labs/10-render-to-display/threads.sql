WITH application AS (
    SELECT DISTINCT t.upid
    FROM slice s
    JOIN thread_track tt ON tt.id = s.track_id
    JOIN thread t USING (utid)
    WHERE s.name GLOB 'RenderLab/onDraw*'
), animation AS (
    SELECT ts, ts + dur AS end_ts
    FROM slice WHERE name = 'RenderLab/animate' AND dur > 0
), stages AS (
    SELECT
        CASE
            WHEN s.name GLOB 'RenderLab/onDraw*' THEN s.name
            WHEN t.name = 'RenderThread' AND s.name GLOB 'DrawFrame*' THEN 'RenderThread.DrawFrame'
            WHEN t.tid = p.pid AND s.name GLOB 'Choreographer#doFrame*' THEN 'Choreographer.doFrame'
        END AS stage, s.dur
    FROM slice s
    JOIN thread_track tt ON tt.id = s.track_id
    JOIN thread t USING (utid)
    JOIN process p USING (upid)
    JOIN application ON application.upid = t.upid
    JOIN animation ON s.ts >= animation.ts AND s.ts < animation.end_ts
    WHERE s.dur > 0
)
SELECT stage, COUNT(*) AS count, round(max(dur) / 1e6, 3) AS max_ms
FROM stages WHERE stage IS NOT NULL GROUP BY stage ORDER BY stage;
