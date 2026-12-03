WITH app_tokens AS (
    SELECT DISTINCT display_frame_token
    FROM actual_frame_timeline_slice
    JOIN process USING (upid)
    WHERE process.name = 'dev.learninglab.performance' AND display_frame_token > 0
    ORDER BY display_frame_token
    LIMIT 8
)
SELECT process.name, actual.display_frame_token, actual.surface_frame_token, actual.jank_type
FROM actual_frame_timeline_slice actual
JOIN process USING (upid)
JOIN app_tokens USING (display_frame_token)
WHERE process.name IN ('dev.learninglab.performance', '/system/bin/surfaceflinger', 'surfaceflinger')
ORDER BY actual.display_frame_token, process.name DESC;
