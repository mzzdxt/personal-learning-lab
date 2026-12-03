INCLUDE PERFETTO MODULE android.startup.startups;

SELECT 'startup' AS kind, NULL AS pid, NULL AS tid, startup_type AS name,
       round(dur / 1e6, 2) AS duration_ms
FROM android_startups
WHERE package = 'dev.learninglab.framework'
UNION ALL
SELECT 'app', process.pid, thread.tid, slice.name, round(slice.dur / 1e6, 2)
FROM slice
JOIN thread_track ON thread_track.id = slice.track_id
JOIN thread USING (utid)
JOIN process USING (upid)
WHERE slice.name GLOB 'FrameworkLab/*'
UNION ALL
SELECT 'delay thread state', process.pid, thread.tid, thread_state.state,
       round(sum(min(thread_state.ts + thread_state.dur, slice.ts + slice.dur)
                 - max(thread_state.ts, slice.ts)) / 1e6, 2)
FROM slice
JOIN thread_track ON thread_track.id = slice.track_id
JOIN thread USING (utid)
JOIN process USING (upid)
JOIN thread_state ON thread_state.utid = thread.utid
    AND thread_state.ts < slice.ts + slice.dur
    AND thread_state.ts + thread_state.dur > slice.ts
WHERE slice.name = 'FrameworkLab/controlledDelay'
GROUP BY process.pid, thread.tid, thread_state.state;
