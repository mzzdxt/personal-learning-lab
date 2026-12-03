INCLUDE PERFETTO MODULE android.binder;

WITH probe_app AS (
    SELECT DISTINCT thread.upid
    FROM slice JOIN thread_track ON thread_track.id = slice.track_id JOIN thread USING (utid)
    WHERE slice.name = 'CameraLab/open'
)
SELECT client_pid, client_process, server_pid, server_process, is_sync, COUNT(*) AS transactions
FROM android_binder_txns JOIN probe_app
WHERE (client_upid = probe_app.upid AND server_process GLOB '*cameraserver')
   OR (server_upid = probe_app.upid AND client_process GLOB '*cameraserver')
   OR (client_process GLOB '*cameraserver' AND lower(server_process) GLOB '*camera*provider*')
   OR (server_process GLOB '*cameraserver' AND lower(client_process) GLOB '*camera*provider*')
GROUP BY 1, 2, 3, 4, 5
ORDER BY 1, 3, 5;
