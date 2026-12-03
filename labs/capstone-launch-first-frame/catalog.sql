INCLUDE PERFETTO MODULE android.startup.startups;
INCLUDE PERFETTO MODULE android.binder;

CREATE PERFETTO TABLE catalog_markers AS
SELECT slice.name, slice.ts, slice.dur, thread.utid, thread.tid, thread.upid, process.pid
FROM slice
JOIN thread_track ON thread_track.id = slice.track_id
JOIN thread USING (utid)
JOIN process USING (upid)
WHERE slice.name GLOB 'CatalogStartup/*' AND slice.dur >= 0;

WITH draw_boundary AS (
    SELECT upid, ts, pid FROM catalog_markers WHERE name = 'CatalogStartup/firstContentPreDraw'
),
first_frame AS (
    SELECT frame.ts, frame.dur, draw_boundary.pid
    FROM actual_frame_timeline_slice frame
    JOIN draw_boundary USING (upid)
    WHERE frame.dur > 0 AND frame.ts <= draw_boundary.ts AND frame.ts + frame.dur >= draw_boundary.ts
    ORDER BY frame.ts + frame.dur
    LIMIT 1
),
catalog_ipc AS (
    SELECT catalog_markers.name, server_pid, server_tid, server_ts, server_dur
    FROM catalog_markers
    JOIN android_binder_txns ON client_utid = catalog_markers.utid
    WHERE catalog_markers.name GLOB 'CatalogStartup/client/*'
      AND is_sync = 1 AND client_ts >= catalog_markers.ts
      AND client_ts + client_dur <= catalog_markers.ts + catalog_markers.dur
),
callback_states AS (
    SELECT catalog_markers.name || '/' || thread_state.state AS name,
           catalog_markers.pid, catalog_markers.tid, catalog_markers.ts,
           MIN(thread_state.ts + thread_state.dur, catalog_markers.ts + catalog_markers.dur)
             - MAX(thread_state.ts, catalog_markers.ts) AS overlap_ns
    FROM catalog_markers
    JOIN thread_state USING (utid)
    WHERE catalog_markers.name GLOB 'CatalogStartup/client/*'
      AND thread_state.dur > 0 AND thread_state.ts < catalog_markers.ts + catalog_markers.dur
      AND thread_state.ts + thread_state.dur > catalog_markers.ts
)
SELECT 'startup' AS kind, startup_type AS name, NULL AS pid, NULL AS tid, round(ts / 1e6, 3) AS boot_ms,
       round(dur / 1e6, 3) AS duration_ms
FROM android_startups WHERE package = 'dev.learninglab.framework'
UNION ALL
SELECT 'marker', name, pid, tid, round(ts / 1e6, 3), round(dur / 1e6, 3)
FROM catalog_markers
UNION ALL
SELECT 'state', name, pid, tid, round(ts / 1e6, 3), round(sum(overlap_ns) / 1e6, 3)
FROM callback_states GROUP BY name, pid, tid, ts
UNION ALL
SELECT 'binder', name, server_pid, server_tid, round(server_ts / 1e6, 3), round(server_dur / 1e6, 3)
FROM catalog_ipc
UNION ALL
SELECT 'frame', 'First content frame', pid, NULL, round(ts / 1e6, 3), round(dur / 1e6, 3)
FROM first_frame
ORDER BY boot_ms, kind;
