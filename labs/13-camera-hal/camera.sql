SELECT COALESCE(process.name, '') AS process_name, process.pid, thread.tid, slice.name,
       COUNT(*) AS copies
FROM slice
JOIN thread_track ON thread_track.id = slice.track_id
JOIN thread USING (utid)
JOIN process USING (upid)
WHERE process.name GLOB '*cameraserver'
   OR (LOWER(process.name) GLOB '*camera*provider*' AND slice.name NOT GLOB 'madvising*')
   OR slice.name GLOB 'CameraLab/*'
GROUP BY process.upid, thread.utid, slice.name
ORDER BY process_name, slice.name, thread.tid;
