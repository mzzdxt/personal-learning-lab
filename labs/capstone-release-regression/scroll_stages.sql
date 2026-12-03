WITH measure AS (
  SELECT ts, ts + dur AS end_ts
  FROM slice
  WHERE name = 'measureBlock' AND dur > 0
), stages AS (
  SELECT slice.dur,
         CASE
           WHEN slice.name GLOB 'DrawFrames *' THEN 'draw'
           WHEN slice.name = 'flush commands' THEN 'flush'
           WHEN slice.name = 'eglSwapBuffersWithDamageKHR' THEN 'swap'
           WHEN slice.name GLOB 'dequeueBuffer - VRI[[]MainActivity]*' THEN 'dequeue'
         END AS stage
  FROM measure
  JOIN slice ON slice.ts >= measure.ts AND slice.ts + slice.dur <= measure.end_ts
  JOIN thread_track ON thread_track.id = slice.track_id
  JOIN thread USING (utid)
  JOIN process USING (upid)
  WHERE process.name = 'dev.learninglab.performance'
    AND thread.name = 'RenderThread'
    AND slice.dur > 0
)
SELECT stage, COUNT(*) AS observed_blocks, ROUND(PERCENTILE(dur / 1e6, 95), 2) AS p95_ms
FROM stages
WHERE stage IS NOT NULL
GROUP BY stage
ORDER BY stage;
