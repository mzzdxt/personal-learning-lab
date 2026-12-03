SELECT CASE
           WHEN slice.name = 'FeedRow.prepare' THEN 'FeedRow.prepare'
           WHEN thread.name = 'RenderThread' THEN 'RenderThread DrawFrame'
           ELSE 'UI Choreographer doFrame'
       END AS stage,
       count(*) AS slices, round(sum(slice.dur) / 1e6, 3) AS total_ms
FROM slice
JOIN thread_track ON thread_track.id = slice.track_id
JOIN thread USING (utid)
JOIN process USING (upid)
WHERE process.name = 'dev.learninglab.performance'
    AND slice.dur > 0
    AND (slice.name = 'FeedRow.prepare'
         OR (thread.name = 'RenderThread' AND slice.name GLOB 'DrawFrame*')
         OR (thread.tid = process.pid AND slice.name GLOB 'Choreographer#doFrame*'))
GROUP BY stage ORDER BY stage;
